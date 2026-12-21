package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ServerCashTest {
    private val owned = """{"id":"a","name":"Tunai","type":"system","currencyCode":"IDR","accountCategory":"cash","status":"active","currentBalance":50000}"""
    private val tagless = """{"id":"c","name":"Food","type":"custom","color":"#4384ce"}"""
    private val before = CashAccount("a", "Tunai", 50000)
    private val category = ServerItem("c", "Food", "#4384ce")
    private fun list(json: String = "") = """{"response":[$json]}"""
    private fun only(json: String) = """{"response":$json}"""

    @Test fun recipientBalanceIsReadAfreshAndNeverBecomesOwnedOrEditable() {
        val row = owned.replace("\"a\"", "\"b\"").dropLast(1) +
            ""","share":{"isOwner":false,"permission":"read","accessSource":"share"}}"""
        var detail = row
        val server = ServerCash { method, path, _ ->
            assertEquals("GET", method)
            when (path) {
                "/accounts" -> list(owned + "," + row)
                "/accounts/b" -> only(detail)
                else -> list()
            }
        }
        val data = server.load()
        val grant = data.received.single()
        assertEquals(50000L.toBigInteger(), data.serverBalance(null))
        assertEquals(listOf(before), data.accounts)
        assertNull(HomeDisplay(grant.id).scoped(data))
        assertEquals(50000L, server.readReceived(grant))
        for (changed in listOf("null", row.replace("read", "write"), owned)) {
            detail = changed
            assertEquals(ServerProblem.Forbidden, assertThrows(BookRequestFailure::class.java) {
                server.readReceived(grant)
            }.problem)
        }
    }

    @Test fun ownerFilterExcludesSharesOtherCurrenciesAndArchivedAccounts() {
        val shared = owned.dropLast(1) + ""","share":{"isOwner":false}}"""
        val server = ServerCash { method, path, _ ->
            assertEquals("GET", method)
            if (path == "/accounts") list(listOf(owned, shared, owned.replace("IDR", "USD"),
                owned.replace("active", "archived").replace("\"a\"", "\"old\""), owned.replace("cash", "saving")).joinToString())
            else list()
        }
        val shown = server.load()
        assertEquals(listOf(before), shown.accounts)
        assertEquals(4, shown.excludedAccounts)
        assertEquals(50000L.toBigInteger(), shown.serverBalance(null))
    }

    @Test fun ambiguousOwnershipAndDuplicateAccountStatesNeverEnterTheBalance() {
        for (bad in listOf("false", "[]", "{}", """{"isOwner":"true"}""")) {
            val row = owned.dropLast(1) + ""","share":$bad}"""
            val book = ServerCash { _, path, _ -> if (path == "/accounts") list(row) else list() }.load()
            assertTrue(book.accounts.isEmpty())
            assertEquals(1, book.excludedAccounts)
        }
        val duplicate = ServerCash { _, path, _ ->
            if (path == "/accounts") list(owned + "," + owned.replace("active", "archived")) else list()
        }
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            duplicate.load()
        }.problem)
    }

    @Test fun roundedFloatingAmountsCannotPassAsExactMoney() {
        val amount = org.json.JSONObject()
        amount.put("money", "9007199254740993.00")
        assertEquals(9007199254740993L, amount.exactRupiah("money"))
        amount.put("money", 9007199254740993L.toDouble())
        assertThrows(ArithmeticException::class.java) { amount.exactRupiah("money") }
        amount.put("money", "9223372036854775808")
        assertThrows(ArithmeticException::class.java) { amount.exactRupiah("money") }
    }

    @Test fun exactBalanceIgnoresJournalProjectionAndRejectsStaleSelection() {
        val first = before.copy(balance = Long.MAX_VALUE)
        val next = first.copy(id = "next")
        val book = CashSnapshot(listOf(first, next), emptyList(), emptyList(), emptyList(), true)
        assertEquals(Long.MAX_VALUE.toBigInteger() * 2.toBigInteger(), book.serverBalance(null))
        assertEquals(Long.MAX_VALUE.toBigInteger(), book.serverBalance(first))
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            book.serverBalance(before)
        }.problem)
    }

    @Test fun fractionIsNeverRoundedToWholeRupiah() {
        val server = ServerCash { _, _, _ -> list(owned.replace("50000", "50000.5")) }
        assertThrows(ArithmeticException::class.java) { server.load() }
    }

    @Test fun missingBalanceChangeCannotReportSuccessEvenWhenPostReturnsAnId() {
        var posts = 0
        val server = ServerCash { method, path, body ->
            when (path) {
                "/accounts/a" -> only(owned)
                "/accounts" -> list(owned)
                "/categories" -> list(tagless)
                "/transactions" -> {
                    assertEquals("POST", method)
                    assertEquals(12500L, requireNotNull(body).getLong("amount"))
                    assertEquals("expense", body.getString("transactionType"))
                    posts++
                    list("""{"id":"r"}""")
                }
                "/transactions?limit=100" -> list("""{"id":"r","accountId":"a","categoryId":"c","currencyCode":"IDR",
                    "transferNature":"not_transfer","transactionType":"expense","paymentType":"cash","amount":12500,
                    "time":"2026-12-20T02:00:00.000Z","note":"Makan"}""")
                else -> list()
            }
        }
        assertEquals(ServerProblem.Unconfirmed, assertThrows(BookRequestFailure::class.java) {
            server.post(before, category, -12500, "Makan")
        }.problem)
        assertEquals(1, posts)
    }

    @Test fun staleBalanceStopsBeforeSendingAndNetworkLossIsNotRetried() {
        val changed = ServerCash { method, path, _ ->
            assertEquals("GET", method)
            assertEquals("/accounts/a", path)
            only(owned.replace("50000", "52000"))
        }
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            changed.post(before, category, 2500, "")
        }.problem)
        var requests = 0
        val offline = ServerCash { method, _, _ ->
            assertEquals("POST", method)
            requests++
            throw IOException("closed")
        }
        assertEquals(ServerProblem.Unconfirmed, assertThrows(BookRequestFailure::class.java) {
            offline.create("Tunai", 0)
        }.problem)
        assertEquals(1, requests)
    }
}
