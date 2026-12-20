package id.lajur.lab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class BookReadTest {
    private open class Synthetic(val size: Int) : BookTransport {
        var calls = 0
        var bytes = 0
        var revision = "v"
        override fun exchange(method: String, path: String, body: JSONObject?): String {
            check(method == "GET")
            calls++
            val rows = when {
                path == "/accounts" -> """{"id":"a","type":"system","currencyCode":"IDR","status":"active","accountCategory":"cash","name":"Kas","currentBalance":4711}"""
                path.startsWith("/transactions?") -> {
                    val params = path.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=').toInt() }
                    val start = params["offset"] ?: 0
                    (start until minOf(size, start + params.getValue("limit"))).joinToString(",") { i ->
                        """{"id":"r$i","reviewVersion":"$revision$i","accountId":"a","categoryId":"c","currencyCode":"IDR","transferNature":"not_transfer","transactionType":"expense","paymentType":"cash","amount":1,"time":"2026-12-20T02:00:00.000Z"}"""
                    }
                }
                else -> ""
            }
            return """{"response":[$rows]}""".also { bytes += it.length }
        }
    }
    private class Window(size: Int) : Synthetic(size), ReviewedWire {
        override fun receipt(key: String): String = error("no pending commands")
    }

    @Test fun initialReadKeepsAuthoritativeBalanceAndBoundsWork() {
        val bean = Class.forName("java.lang.management.ManagementFactory").getMethod("getThreadMXBean").invoke(null)
        val counter = Class.forName("com.sun.management.ThreadMXBean").getMethod("getCurrentThreadAllocatedBytes")
        fun allocated() = counter.invoke(bean) as Long
        for (n in listOf(100, 1000, 10000)) {
            for (mode in 0..1) {
                val wire = if (mode == 0) Synthetic(n) else Window(n)
                val service = ServerCash(wire, mode == 1)
                val before = allocated()
                val start = System.nanoTime()
                val data = service.load()
                val micros = (System.nanoTime() - start) / 1000
                val delta = allocated() - before
                println("LAJUR_METRIC $n $mode ${wire.calls} $micros $delta ${wire.bytes}")
                assertEquals(if (mode == 0) minOf(n / 100 + 1, 100) + 5 else 6, wire.calls)
                assertEquals(if (mode == 0) n else minOf(250, n), data.posted.size)
                assertEquals(4711L, data.accounts.single().balance)
                assertEquals(n == 10000 || mode == 1 && n > 250, data.truncated)
            }
        }
    }

    @Test fun continuationRequiresSameOwnerAndUnchangedBoundary() {
        val wire = Window(1000)
        val api = ServerCash(wire, true)
        var data = api.load()
        val other = Window(1000)
        assertThrows(BookRequestFailure::class.java) { ServerCash(other, true).load(data) }
        assertEquals(0, other.calls)
        wire.revision = "x"
        assertThrows(BookRequestFailure::class.java) { api.load(data) }
        wire.revision = "v"
        while (data.cursor != null) data = api.load(data)
        assertFalse(data.truncated)
        assertEquals((0 until 1000).map { "r$it" }, data.posted.map { it.id })
    }

    @Test fun restartChecksOnlyAnOwnedReceiptAndNeverResendsTheCommand() {
        val dir = java.nio.file.Files.createTempDirectory("review").toFile()
        try {
            val actor = CashAccount("a", "Kas", 10)
            val data = CashSnapshot(listOf(actor), emptyList(), emptyList(), emptyList(), false)
            val wire = object : ReviewedWire {
                var offline = true
                var reads = 0
                var writes = 0
                override fun receipt(key: String): String {
                    reads++
                    if (offline) throw java.io.IOException()
                    return """{"response":{"command":"$key","operation":"adjust","ids":["${java.util.UUID.randomUUID()}"]}}"""
                }
                override fun exchange(method: String, path: String, body: JSONObject?): String {
                    writes++
                    throw java.io.IOException()
                }
            }
            val first = ReviewedCommands(wire).apply { journal = TransferRecovery(dir); retain = true }
            val request = first.request("adjust", data, emptyList(), actor, JSONObject().put("targetBalance", 20))
            assertEquals(ServerProblem.Unconfirmed, assertThrows(BookRequestFailure::class.java) { first.send(request) }.problem)
            val second = ReviewedCommands(wire).apply { journal = TransferRecovery(dir) }
            assertEquals(request.getString("command"), dir.listFiles()!!.single().readText())
            second.resume(listOf(actor.copy(id = "b")))
            assertEquals(1, wire.reads)
            wire.offline = false
            second.resume(data.accounts)
            assertEquals(2, wire.reads)
            assertEquals(1, wire.writes)
            assertTrue(dir.listFiles()!!.isEmpty())
        } finally { dir.deleteRecursively() }
    }
}
