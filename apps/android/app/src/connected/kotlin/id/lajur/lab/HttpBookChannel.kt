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
        require(path.length <= 4096 && path.startsWith('/'))
        val endpoint = path.substringBefore('?')
        val query = path.substringAfter('?', "")
        val allowed = when {
            endpoint == "/auth/get-session" -> setOf("disableCookieCache")
            endpoint == "/account-group" -> setOf("includeArchived")
            endpoint == "/transactions" -> setOf("limit", "offset", "from", "to", "isPlanned")
            endpoint == "/transactions/summary" -> setOf("from", "to", "isPlanned")
            endpoint == "/transactions/by-ids" -> setOf("ids")
            endpoint in setOf("/categories", "/tags", "/payees") -> setOf("limit", "offset")
            else -> {
                require(routes.any { it.matches(endpoint) })
                emptySet()
            }
        }
        val seen = mutableSetOf<String>()
        val builder = base.newBuilder().addPathSegments("api/v1")
        endpoint.drop(1).split('/').forEach { builder.addPathSegment(it) }
        if ('?' in path) for (param in query.split('&')) {
            val key = param.substringBefore('=')
            require(key in allowed && seen.add(key) && '=' in param)
            val value = java.net.URLDecoder.decode(param.substringAfter('='), "UTF-8")
            when (key) {
                "limit" -> require(value.toIntOrNull()?.let { it in 1..1000 && it.toString() == value } == true)
                "offset" -> require(value.toIntOrNull()?.let { it >= 0 && it.toString() == value } == true)
                "from", "to" -> require(value.endsWith("Z") && runCatching { java.time.Instant.parse(value) }.isSuccess)
                "ids" -> {
                    val ids = value.split(',')
                    require(ids.size in 1..50 && ids.distinct().size == ids.size &&
                        ids.all { java.util.UUID.fromString(it).toString() == it })
                }
                "isPlanned" -> require(value == "true" || value == "false")
                else -> require(value == "true")
            }
            builder.addQueryParameter(key, value)
        }
        if (endpoint == "/transactions/by-ids") require("ids" in seen)
        return builder.build().also { check(it.scheme == base.scheme && it.host == base.host && it.port == base.port) }
    }

    companion object {
        private const val id = "[A-Za-z0-9_-]{1,128}"
        private val routes = listOf(
            "/auth/(sign-in/email|sign-up/email|features|signups-open|list-accounts|sign-out|change-password|revoke-other-sessions)",
            "/user/(currencies/base|sessions|delete|settings)",
            "/accounts(/$id(/balance-adjustment)?)?",
            "/transactions/(trash(/(delete|restore))?|reviewed(/(receipt|settle|transfer))?|transfer-receipt|bulk-delete)",
            "/account-group/$id(/(accounts|add-account/$id))?",
            "/tags/$id(/(transactions|reminders(/$id)?))?",
            "/categories/$id(/transaction-count)?",
            "/payees/$id(/(aliases(/$id)?|apply-tags|merge))?", "/payees/ignored-names/$id"
        ).map { Regex(it) }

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
) : SessionChannel, CashCommandChannel, ReviewedWire {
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

    override fun receipt(key: String): String {
        require(java.util.UUID.fromString(key).toString() == key)
        return send("GET", "/transactions/reviewed/receipt", null, key)
    }

    override fun command(key: String, payload: JSONObject?): String {
        require(java.util.UUID.fromString(key).toString() == key)
        return if (payload == null) send("GET", "/transactions/transfer-receipt", null, key)
            else send("POST", "/transactions/reviewed/transfer", payload, key)
    }

    private fun send(method: String, path: String, body: JSONObject?, key: String?): String {
        require(method in setOf("GET", "POST", "PATCH", "PUT", "DELETE"))
        val url = target.resolve(path)
        val request = Request.Builder().url(url)
            .header("Origin", target.origin).header("Content-Type", "application/json")
            .method(method, body?.toString()?.toRequestBody())
        if (path.startsWith("/transactions")) request.header("X-Lajur-Review", "1")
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
            trace(method, path.substringBefore('?'), "start")
            if (call.isCanceled()) throw BookRequestFailure(ServerProblem.Expired)
            return call.execute().use { response ->
                trace(method, path.substringBefore('?'), response.code.toString())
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
