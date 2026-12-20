package id.lajur.lab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class AccountAdjustmentTest {
    private val account = CashAccount("a", "Kas", 10000L)
    private val book = CashSnapshot(listOf(account), emptyList(), emptyList(), emptyList(), false,
        opening = mapOf(account.id to account.balance))

    private class BalanceWire(val balance: Long) : CashCommandChannel {
        var writes = 0
        override fun command(key: String, payload: JSONObject?): String = error("unexpected transfer")
        override fun exchange(method: String, path: String, body: JSONObject?): String {
            val row = """{"id":"a","name":"Kas","type":"system","accountCategory":"cash","status":"active",
                "currencyCode":"IDR","initialBalance":10000,"currentBalance":$balance}"""
            if (method == "GET") return when (path) {
                "/accounts" -> """{"response":[$row]}"""
                "/accounts/a" -> """{"response":$row}"""
                else -> """{"response":[]}"""
            }
            assertEquals("POST", method)
            assertEquals("/accounts/a/balance-adjustment", path)
            assertEquals(9500L, requireNotNull(body).getLong("targetBalance"))
            assertFalse(body.has("initialBalance"))
            writes++
            throw java.io.IOException("reply lost")
        }
    }

    @Test fun unchangedFutureOrIncompleteCorrectionsNeverWrite() {
        val wire = BalanceWire(10000L)
        val api = ServerCash(wire)
        assertThrows(IllegalArgumentException::class.java) { api.adjust(book, account, 10000, "", null) }
        assertThrows(IllegalArgumentException::class.java) {
            api.adjust(book, account, 9500, "", java.time.LocalDate.now().plusDays(1))
        }
        assertThrows(IllegalArgumentException::class.java) {
            api.adjust(book.copy(truncated = true), account, 9500, "", null)
        }
        assertEquals(0, wire.writes)
    }

    @Test fun staleBalanceDoesNotOverwriteANewerAccount() {
        val wire = BalanceWire(9000L)
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            ServerCash(wire).adjust(book, account, 9500, "", null)
        }.problem)
        assertEquals(0, wire.writes)
    }

    @Test fun lostAdjustmentReplyCannotCreateAnAutomaticSecondWrite() {
        val wire = BalanceWire(10000L)
        assertEquals(ServerProblem.Unconfirmed, assertThrows(BookRequestFailure::class.java) {
            ServerCash(wire).adjust(book, account, 9500, "", null)
        }.problem)
        assertEquals(1, wire.writes)
    }
}
