package id.lajur.lab

import org.json.JSONObject

/** The temporary process binds to loopback. Never retain a session-data cache cookie. */
internal class LoopbackLogin(port: Int) : SessionChannel, CashCommandChannel, ReviewedWire {
    companion object {
        // Whitelist only endpoint families and status codes in public CI diagnostics.
        @Volatile var lastStep = "unset"
            private set
    }
    private val channel = HttpBookChannel(
        BookOrigin.fixture(port), independentRequests = true
    ) { method, path, status ->
        val endpoint = when {
            path.startsWith("/auth/") -> path.substringBefore('?').substringAfter("/auth/").substringBefore('/')
            path == "/user/currencies/base" -> "currency"
            else -> path.substringBefore('?').removePrefix("/").substringBefore('/')
        }
        lastStep = "$method-$endpoint-$status"
    }

    @Volatile var interruptBeforeDelivery = false
    @Volatile var settlements = 0
    @Volatile var loseReviewedReply = false
    @Volatile var accountReads = 0
    @Volatile var reviewedPosts = 0
    @Volatile var proofReads = 0
    override fun receipt(key: String): String {
        proofReads++
        return channel.receipt(key)
    }
    override fun clear() = channel.clear()
    override fun exchange(method: String, path: String, body: JSONObject?): String {
        if (method == "GET" && path == "/accounts") accountReads++
        if (method == "POST" && path == "/transactions/reviewed" && interruptBeforeDelivery) {
            interruptBeforeDelivery = false
            throw java.io.IOException("interrupted before dispatch")
        }
        if (method == "POST" && path == "/transactions/reviewed/settle") settlements++
        val result = channel.exchange(method, path, body)
        if (method == "POST" && path == "/transactions/reviewed") {
            reviewedPosts++
            if (loseReviewedReply) {
                loseReviewedReply = false
                throw java.io.IOException("lost acknowledgement")
            }
        }
        return result
    }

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
