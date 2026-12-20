package id.lajur.lab

import okhttp3.Call
import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.Proxy
import java.util.concurrent.TimeUnit

/** Build-time origin, never read from forms, deep links or server responses. */
internal class BookOrigin private constructor(
    private val base: HttpUrl, val origin: String, val cookieName: String
) {
    fun resolve(path: String): HttpUrl {
        require(path.length <= 4096 && path.matches(route))
        return requireNotNull(base.resolve("/api/v1$path")).also {
            require(it.scheme == base.scheme && it.host == base.host && it.port == base.port &&
                it.encodedPath.startsWith("/api/v1/"))
        }
    }

    companion object {
        private val route = Regex("""(/[a-zA-Z0-9_-]+)+(\?[a-zA-Z0-9_=&,-]+)?""")

        fun fixture(port: Int): BookOrigin {
            require(port in 1024..65535)
            return BookOrigin("http://127.0.0.1:$port".toHttpUrl(),
                "https://localhost:8100", "bt_auth.session_token")
        }

        // No approved host is shipped. A future variant must provide its own
        // reviewed HTTPS origin and confirm its Better Auth cookie configuration.
        fun staging(approved: String): BookOrigin {
            val url = approved.toHttpUrl()
            require(url.isHttps && url.port == 443 && approved == "https://" + url.host &&
                url.host.contains('.') && url.host.last().isLetter() &&
                !url.host.endsWith(".localhost"))
            return BookOrigin(url, approved, "__Secure-bt_auth.session_token")
        }
    }
}

/** One transport and one memory-only credential per actor. */
internal class HttpBookChannel(
    private val target: BookOrigin,
    independentRequests: Boolean = false,
    private val trace: (String, String, String) -> Unit = { _, _, _ -> }
) : SessionChannel, CashCommandChannel {
    private val client = OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
        .connectTimeout(5, TimeUnit.SECONDS).callTimeout(15, TimeUnit.SECONDS)
        .apply { if (independentRequests) connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS)) }
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
    private var token: Cookie? = null
    private var disposed = false
    // Include calls not yet visible to the dispatcher, even during sign-out.
    private val active = mutableSetOf<Call>()

    @Synchronized override fun clear() {
        disposed = true
        token = null
        active.forEach { it.cancel() }
        client.connectionPool.evictAll()
    }

    override fun exchange(method: String, path: String, body: JSONObject?) =
        send(method, path, body, null)

    override fun command(key: String, payload: JSONObject?): String {
        require(java.util.UUID.fromString(key).toString() == key)
        return if (payload == null) send("GET", "/transactions/transfer-receipt", null, key)
            else send("POST", "/transactions", payload, key)
    }

    private fun send(method: String, path: String, body: JSONObject?, key: String?): String {
        require(method in setOf("GET", "POST", "PATCH", "PUT", "DELETE"))
        val url = target.resolve(path)
        val request = Request.Builder().url(url)
            .header("Origin", target.origin).header("Content-Type", "application/json")
            .method(method, body?.toString()?.toRequestBody())
        key?.let { request.header("Idempotency-Key", it) }
        val call = synchronized(this) {
            if (disposed) throw BookRequestFailure(ServerProblem.Expired)
            token?.let {
                if (it.expiresAt <= System.currentTimeMillis() || !it.matches(url))
                    throw BookRequestFailure(ServerProblem.Expired)
                request.header("Cookie", it.name + "=" + it.value)
            }
            client.newCall(request.build()).also { active.add(it) }
        }
        try {
            trace(method, path, "start")
            if (call.isCanceled()) throw BookRequestFailure(ServerProblem.Expired)
            return call.execute().use { response ->
                trace(method, path, response.code.toString())
                if (!response.isSuccessful) throw httpFailure(response.code)
                val source = requireNotNull(response.body).source()
                check(!source.request(2_000_001L))
                val text = source.readUtf8()
                val cookies = Cookie.parseAll(url, response.headers).filter { it.name == target.cookieName }
                synchronized(this) {
                    if (disposed) throw BookRequestFailure(ServerProblem.Expired)
                    for (cookie in cookies) {
                        check(cookie.matches(url) && (!url.isHttps || (cookie.secure && cookie.httpOnly)))
                        token = cookie.takeIf { it.value.isNotEmpty() && it.expiresAt > System.currentTimeMillis() }
                    }
                }
                text
            }
        } finally {
            synchronized(this) { active.remove(call) }
        }
    }
}
