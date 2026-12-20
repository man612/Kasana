package id.lajur.lab

import okhttp3.ConnectionPool
import okhttp3.Cookie
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.net.Proxy
import java.util.concurrent.TimeUnit

/** The temporary process binds to loopback. Never retain a session-data cache cookie. */
internal class LoopbackLogin(private val port: Int, independentRequests: Boolean = false) : SessionChannel, CashCommandChannel {
    companion object {
        // Whitelist only endpoint families and status codes in public CI diagnostics.
        @Volatile var lastStep = "unset"
            private set
    }
    private val client = OkHttpClient.Builder().proxy(Proxy.NO_PROXY)
        .connectTimeout(5, TimeUnit.SECONDS).callTimeout(15, TimeUnit.SECONDS)
        .apply {
            // A peer can remain idle while the primary client renders a long UI
            // sequence. Never replay a write to recover a stale keep-alive.
            if (independentRequests) connectionPool(ConnectionPool(0, 1, TimeUnit.SECONDS))
        }
        .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false).build()
    private var credential: String? = null
    private var disposed = false
    init { require(port in 1024..65535) }

    @Synchronized override fun clear() {
        disposed = true
        credential = null
        client.dispatcher.cancelAll()
        client.connectionPool.evictAll()
    }

    override fun exchange(method: String, path: String, body: JSONObject?): String =
        send(method, path, body, null)

    // Test-only fault after the actual server completed the write. The next
    // receipt read is unavailable too, so the UI must resolve an uncertain result.
    @Volatile var interruptAcknowledgement = false
    @Volatile var transferWrites = 0
        private set
    @Volatile var lostReply = false
        private set
    override fun command(key: String, payload: JSONObject?): String {
        if (payload == null) {
            if (interruptAcknowledgement) throw java.io.IOException("offline")
            return send("GET", "/transactions/transfer-receipt", null, key)
        }
        transferWrites++
        val result = send("POST", "/transactions", payload, key)
        if (interruptAcknowledgement) {
            lostReply = true
            throw java.io.IOException("receipt unavailable")
        }
        return result
    }

    private fun send(method: String, path: String, body: JSONObject?, key: String?): String {
        require(path.startsWith("/") && !path.contains(".."))
        val request = Request.Builder().url("http://127.0.0.1:$port/api/v1$path")
            .header("Origin", "https://localhost:8100").header("Content-Type", "application/json")
            .method(method, body?.toString()?.toRequestBody())
        key?.let { request.header("Idempotency-Key", it) }
        synchronized(this) {
            if (disposed) throw BookRequestFailure(ServerProblem.Expired)
            credential?.let { request.header("Cookie", it) }
        }
        val endpoint = when {
                path.startsWith("/auth/") -> path.substringBefore('?').substringAfter("/auth/").substringBefore('/')
                path == "/user/currencies/base" -> "currency"
                else -> path.substringBefore('?').removePrefix("/").substringBefore('/')
            }
        lastStep = "$method-$endpoint-start"
        return client.newCall(request.build()).execute().use { response ->
            lastStep = "$method-$endpoint-" + response.code
            if (!response.isSuccessful) throw httpFailure(response.code)
            val cookies = Cookie.parseAll(response.request.url, response.headers)
            synchronized(this) {
                if (disposed) throw BookRequestFailure(ServerProblem.Expired)
                for (cookie in cookies) {
                    if (cookie.name == "bt_auth.session_token" && cookie.matches(response.request.url)) {
                        credential = if (cookie.value.isEmpty() || cookie.expiresAt <= System.currentTimeMillis()) null
                            else cookie.name + "=" + cookie.value
                    }
                }
            }
            val source = requireNotNull(response.body).source()
            check(!source.request(2_000_001L))
            source.readUtf8()
        }
    }
}
