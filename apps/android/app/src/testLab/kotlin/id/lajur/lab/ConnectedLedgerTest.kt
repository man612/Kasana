package id.lajur.lab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ConnectedLedgerTest {
    @Test fun logoutCannotHidePrimaryFailureOrPassOnItsOwnFailure() {
        val original = IllegalStateException()
        val logout = IOException()
        val both = assertThrows(IllegalStateException::class.java) {
            withPeerLogout({ throw logout }) { throw original }
        }
        assertSame(original, both)
        assertSame(logout, both.suppressed.single())
        assertSame(logout, assertThrows(IOException::class.java) {
            withPeerLogout({ throw logout }) {}
        })
    }

    private val a = CashAccount("a", "A", 45000)
    private val b = CashAccount("b", "B", 0)
    private fun account(row: CashAccount) =
        """{"id":"${row.id}","name":"${row.name}","type":"system","currencyCode":"IDR","accountCategory":"cash","status":"active","currentBalance":${row.balance}}"""
    private fun rows(records: String = "") = """{"response":[$records]}"""
    private fun entry(id: String) =
        """{"id":"$id","accountId":"a","categoryId":"c","currencyCode":"IDR","transferNature":"not_transfer",
            "transactionType":"expense","paymentType":"cash","amount":12000,"time":"2026-12-20T02:00:00.000Z"}"""

    @Test fun changedRevisionWithIdenticalVisibleDataStopsCorrectionAndDeletion() {
        var stamp = "2026-12-20T02:00:00Z"
        val api = ServerCash { method, path, _ ->
            assertEquals("GET", method)
            when (path) {
                "/accounts" -> rows(account(a))
                "/transactions?limit=100" -> rows(entry("t").dropLast(1) + ""","updatedAt":"$stamp"}""")
                else -> rows()
            }
        }
        val shown = api.load()
        val original = shown.posted.single()
        stamp = "2026-12-20T02:00:01Z"
        assertEquals(shown.posted, api.load().posted)
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            api.correct(a, original, -10000L, "Koreksi", shown)
        }.problem)
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            api.moveSelection(shown, listOf(original), false)
        }.problem)
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            api.tagSelection(listOf(original), ServerItem("work", "Kerja"), true, shown)
        }.problem)
    }

    @Test fun oldTrashSelectionCannotRestoreASecondDeletionOfTheSameRecord() {
        var expiry = "2027-01-15T00:00:00Z"
        val api = ServerCash { method, path, _ ->
            assertEquals("GET", method)
            when (path) {
                "/accounts" -> rows(account(a))
                "/transactions/trash" -> rows("""{"expiresAt":"$expiry","transactions":[${entry("t")}]}""")
                else -> rows()
            }
        }
        val shown = api.load()
        assertEquals("t", shown.trash.single().id)
        expiry = "2027-01-16T00:00:00Z"
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            api.moveSelection(shown, shown.trash, true)
        }.problem)
    }

    @Test fun pagesAdvanceAcrossUnsupportedRowsAndStopOnShortPage() {
        val paths = mutableListOf<String>()
        val api = ServerCash { method, path, _ ->
            assertEquals("GET", method)
            when {
                path == "/accounts" -> rows(account(a))
                path.startsWith("/transactions?") -> {
                    paths.add(path)
                    if (paths.size == 1) rows((1..100).joinToString(",") {
                        if (it == 2) entry("t2") else """{"id":"t$it","accountId":"shared"}"""
                    }) else rows(entry("t101"))
                }
                else -> rows()
            }
        }
        val snapshot = api.load()
        assertEquals(listOf("/transactions?limit=100", "/transactions?limit=100&offset=100"), paths)
        assertEquals(listOf("t2", "t101"), snapshot.posted.map { it.id })
        assertFalse(snapshot.truncated)
    }

    @Test fun repeatedPagesFailInsteadOfCountingRowsTwice() {
        val api = ServerCash { _, path, _ ->
            if (path.startsWith("/transactions?")) rows((1..100).joinToString(",") { entry("t$it") })
            else rows()
        }
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) { api.load() }.problem)
    }

    private fun receipt(key: String) = """{"response":{"command":"$key","legs":[
        {"row":"d","account":"a","pair":"p","signedRupiah":-5000},
        {"row":"c","account":"b","pair":"p","signedRupiah":5000}]}}"""

    @Test fun receiptBindsBothLegsAccountsAmountAndCommand() {
        val order = TransferOrder(a, b, 5000, "")
        val valid = receipt(order.key)
        assertEquals("p", verifyTransferReceipt(valid, order))
        for (wrong in listOf(valid.replace("5000", "6000"), valid.replace(order.key, "other"),
            valid.replace("\"b\"", "\"a\""), valid.replace("\"c\"", "\"d\""),
            valid.replaceFirst("\"p\"", "\"q\""))) {
            assertThrows(IllegalStateException::class.java) { verifyTransferReceipt(wrong, order) }
        }
        assertThrows(IllegalArgumentException::class.java) { TransferOrder(a, a, 1, "") }
    }

    @Test fun lostResponseOnlyReadsReceiptAndNeverPostsAgain() {
        val order = TransferOrder(a, b, 5000, "Pindah")
        var posts = 0
        var reads = 0
        val api = ServerCash(object : CashCommandChannel {
            override fun command(key: String, payload: JSONObject?): String {
                assertEquals(order.key, key)
                if (payload != null) {
                    assertEquals("transfer_between_user_accounts", payload.getString("transferNature"))
                    posts++
                    throw IOException("lost")
                }
                reads++
                if (reads == 1) throw httpFailure(404)
                return receipt(key)
            }
            override fun exchange(method: String, path: String, body: JSONObject?): String {
                assertEquals("GET", method)
                return when (path) {
                    "/accounts/a" -> """{"response":${account(a)}}"""
                    "/accounts/b" -> """{"response":${account(b)}}"""
                    "/accounts" -> rows(account(a.copy(balance = 40000)) + "," + account(b.copy(balance = 5000)))
                    "/transactions?limit=100" -> {
                        val debit = entry("d").replace("not_transfer", "transfer_between_user_accounts").replace("12000", "5000")
                            .replace("\"categoryId\"", "\"transferId\":\"p\",\"categoryId\"")
                        val credit = debit.replace("\"d\"", "\"c\"").replace("\"a\"", "\"b\"").replace("expense", "income")
                        rows("$debit,$credit")
                    }
                    else -> rows()
                }
            }
        })
        assertEquals(ServerProblem.Unconfirmed, assertThrows(BookRequestFailure::class.java) { api.transfer(order) }.problem)
        assertEquals(45000L, api.transfer(order, true).accounts.sumOf { it.balance })
        assertEquals(1, posts)
        assertEquals(2, reads)
    }

    @Test fun mismatchedIdentityOrRotatedSessionDoesNotOpenAnotherBook() {
        var id = "original"
        val channel = object : SessionChannel {
            override fun clear() {}
            override fun exchange(method: String, path: String, body: JSONObject?) = when (path) {
                "/auth/sign-in/email" -> """{"user":{"id":"u","email":"a@example.test"}}"""
                "/auth/get-session?disableCookieCache=true" -> """{"session":{"id":"$id","userId":"u"},"user":{"id":"u"}}"""
                else -> error("Unexpected session endpoint")
            }
        }
        val login = BookLogin(channel)
        login.enter("a@example.test", "synthetic", false)
        id = "other"
        assertEquals(ServerProblem.Expired, assertThrows(BookRequestFailure::class.java) { login.devices() }.problem)
    }

    @Test fun movingCategoryRechecksDescendantsDepthAndLockedNodes() {
        val root = ServerItem("r", "Utama")
        val sub = ServerItem("s", "Anak", parent = "r")
        val leaf = ServerItem("l", "Cucu", parent = "s")
        val rows = listOf(root, sub, leaf, ServerItem("x", "Lain"), ServerItem("sys", "Internal", locked = true))
        assertFalse(allowedParent(rows, "r", "s"))
        assertFalse(allowedParent(rows, "r", "r"))
        assertFalse(allowedParent(rows, "r", "x"))
        assertFalse(allowedParent(rows, "s", "sys"))
        assertFalse(allowedParent(rows, null, "l"))
        assertFalse(allowedParent(rows, "x", "missing"))
        assertTrue(allowedParent(rows, "s", "x"))
        assertTrue(allowedParent(rows, "l", null))
        assertTrue(allowedParent(rows, null, "s"))
    }

    @Test fun batchRefusesDuplicateOrLinkedRowsBeforeSending() {
        val api = ServerCash { _, _, _ -> error("unexpected request") }
        val row = CashRecord("r", a.id, "c", -1000, "", java.time.Instant.EPOCH)
        for (selection in listOf(emptyList(), listOf(row, row), listOf(row.copy(linked = true)),
                listOf(row.copy(pair = "pair")), listOf(row.copy(split = true)),
                List(21) { row.copy(id = "row-$it") })) {
            assertThrows(IllegalArgumentException::class.java) { api.moveSelection(CashSnapshot(listOf(a), selection, emptyList(), emptyList(), false), selection, false) }
        }
    }
}
