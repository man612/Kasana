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
            // Discard a warm-up for each mode. Alternate execution order, use
            // fresh transports on every read and report medians, never minima.
            val times = Array(2) { mutableListOf<Long>() }
            val allocations = Array(2) { mutableListOf<Long>() }
            val requests = IntArray(2)
            val lengths = IntArray(2)
            for (round in 0..5) for (slot in 0..1) {
                val mode = (slot + round) % 2
                val wire = if (mode == 0) Synthetic(n) else Window(n)
                val service = ServerCash(wire, mode == 1)
                val before = allocated()
                val start = System.nanoTime()
                val data = service.load()
                val micros = (System.nanoTime() - start) / 1000
                val delta = allocated() - before
                assertEquals(if (mode == 0) minOf(n / 100 + 1, 100) + 5 else 6, wire.calls)
                assertEquals(if (mode == 0) n else minOf(250, n), data.posted.size)
                assertEquals(4711L, data.accounts.single().balance)
                assertEquals(n == 10000 || mode == 1 && n > 250, data.truncated)
                if (round == 0) {
                    requests[mode] = wire.calls
                    lengths[mode] = wire.bytes
                } else {
                    assertEquals(requests[mode], wire.calls)
                    assertEquals(lengths[mode], wire.bytes)
                    times[mode].add(micros)
                    allocations[mode].add(delta)
                }
            }
            for (mode in 0..1) {
                val micros = times[mode].sorted()[2]
                val delta = allocations[mode].sorted()[2]
                println("LAJUR_METRIC $n $mode ${requests[mode]} $micros $delta ${lengths[mode]}")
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

    @Test fun missingReceiptRequiresDefinitiveSettlementBeforeUnlocking() {
        val dir = java.nio.file.Files.createTempDirectory("settle").toFile()
        try {
            val account = CashAccount("a", "Kas", 10)
            val recovery = TransferRecovery(dir)
            val key = java.util.UUID.randomUUID().toString()
            recovery.reserveKey(account.id, key)
            val wire = object : ReviewedWire {
                var offline = true
                var stale = true
                var attempts = 0
                override fun receipt(key: String): String =
                    throw BookRequestFailure(if (offline) ServerProblem.Unavailable else ServerProblem.Missing)
                override fun exchange(method: String, path: String, body: JSONObject?): String {
                    assertEquals("POST", method)
                    assertEquals("/transactions/reviewed/settle", path)
                    assertEquals(key, requireNotNull(body).getString("command"))
                    assertEquals(account.id, body.getString("source"))
                    assertEquals(2, body.length())
                    attempts++
                    val source = if (stale) "other" else account.id
                    return """{"response":{"command":"$key","operation":"cancelled","source":"$source","ids":[]}}"""
                }
            }
            val client = ReviewedCommands(wire).apply { journal = recovery }
            assertThrows(BookRequestFailure::class.java) { client.resume(listOf(account)) }
            assertEquals(0, wire.attempts)
            wire.offline = false
            assertThrows(BookRequestFailure::class.java) { client.resume(listOf(account)) }
            assertEquals(key, recovery.find(account.id))
            wire.stale = false
            assertTrue(client.resume(listOf(account)))
            assertEquals(0 to 1, client.takeOutcome())
            assertFalse(client.resume(listOf(account)))
            assertEquals(0 to 0, client.takeOutcome())
            assertEquals(2, wire.attempts)
            assertNull(recovery.find(account.id))
        } finally { dir.deleteRecursively() }
    }

    @Test fun restoringOldRowsChecksExactIdsOutsideThePageWithoutChangingTheFeed() {
        val id = java.util.UUID.randomUUID().toString()
        val before = CashAccount("a", "Kas", 4712)
        val date = java.time.Instant.parse("2024-01-01T02:00:00Z")
        val old = CashRecord(id, "a", "c", -1, "", date)
        val shown = CashSnapshot(listOf(before), emptyList(), listOf(old), emptyList(), true,
            versions = mapOf(id to java.util.UUID.randomUUID().toString()))
        for (mode in listOf("ok", "other", "missing", "duplicate", "wrong-owner")) {
            val wire = object : Synthetic(10000), ReviewedWire {
                var reads = 0
                var writes = 0
                var proof = ""
                override fun receipt(key: String): String {
                    assertEquals(proof, key)
                    return """{"response":{"operation":"restore","command":"$key","ids":["$id"]}}"""
                }
                override fun exchange(method: String, path: String, body: JSONObject?): String {
                    if (path == "/transactions/reviewed") {
                        writes++
                        assertEquals("POST", method)
                        val command = requireNotNull(body).getString("command")
                        proof = command
                        assertEquals("restore", body.getString("operation"))
                        return """{"response":{"operation":"restore","command":"$command","ids":["$id"]}}"""
                    }
                    if (path.startsWith("/transactions/by-ids")) {
                        assertEquals("/transactions/by-ids?ids=$id", path)
                        assertEquals("GET", method)
                        reads++
                        val key = if (mode == "other") "different" else id
                        val owner = if (mode == "wrong-owner") "b" else "a"
                        val entry = """{"id":"$key","accountId":"$owner","currencyCode":"IDR","categoryId":"c","transferNature":"not_transfer","paymentType":"cash","transactionType":"expense","amount":1,"time":"$date"}"""
                        val rows = when (mode) {
                            "duplicate" -> "$entry,$entry"
                            "missing" -> ""
                            else -> entry
                        }
                        return """{"response":[$rows]}"""
                    }
                    return super<Synthetic>.exchange(method, path, body)
                }
            }
            val server = ServerCash(wire, true)
            val commands = requireNotNull(server.reviewed)
            if (mode == "ok") {
                var feed = server.load()
                while (feed.cursor != null) feed = server.load(feed)
                assertEquals(10000, feed.posted.size)
                wire.calls = 0
                val result = server.resolveTrash(shown, listOf(old), false)
                assertEquals(250, result.posted.size)
                assertTrue(result.truncated)
                assertFalse(result.posted.contains(old))
                assertEquals(4711L, result.accounts.single().balance)
                assertEquals(250, result.cursor!!.ids.size)
                assertFalse(commands.resume(result.accounts))
                assertEquals(0 to 0, commands.takeOutcome())
            } else {
                assertEquals(ServerProblem.Unconfirmed, assertThrows(BookRequestFailure::class.java) {
                    server.resolveTrash(shown, listOf(old), false)
                }.problem)
                // The server acknowledged a write but the readback was invalid.
                // Retain the key until receipt-only recovery explicitly succeeds.
                assertTrue(commands.resume(shown.accounts))
                assertEquals(1 to 0, commands.takeOutcome())
                assertFalse(commands.resume(shown.accounts))
            }
            assertEquals(1, wire.reads)
            assertEquals(1, wire.writes)
            assertEquals(6, wire.calls)
        }
    }
}
