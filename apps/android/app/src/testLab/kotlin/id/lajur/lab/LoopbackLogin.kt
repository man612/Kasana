package id.lajur.lab

import org.json.JSONObject

/** The temporary process binds to loopback. Never retain a session-data cache cookie. */
internal class LoopbackLogin(private val port: Int, independentRequests: Boolean = false) : SessionChannel, CashCommandChannel {
    companion object {
        // Whitelist only endpoint families and status codes in public CI diagnostics.
        @Volatile var lastStep = "unset"
            private set
    }
    private val channel = HttpBookChannel(
        BookOrigin.fixture(port), independentRequests
    ) { method, path, status ->
        val endpoint = when {
            path.startsWith("/auth/") -> path.substringBefore('?').substringAfter("/auth/").substringBefore('/')
            path == "/user/currencies/base" -> "currency"
            else -> path.substringBefore('?').removePrefix("/").substringBefore('/')
        }
        lastStep = "$method-$endpoint-$status"
    }

    override fun clear() = channel.clear()
    override fun exchange(method: String, path: String, body: JSONObject?): String =
        channel.exchange(method, path, body)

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
            return channel.command(key, null)
        }
        transferWrites++
        val result = channel.command(key, payload)
        if (interruptAcknowledgement) {
            lostReply = true
            throw java.io.IOException("receipt unavailable")
        }
        return result
    }

}
