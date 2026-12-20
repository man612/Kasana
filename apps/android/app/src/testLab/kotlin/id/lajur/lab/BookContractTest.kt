package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class BookContractTest {
    private val a = CashAccount("a", "Kas", 2000L)
    private val b = CashAccount("b", "Tunai", 3000L)
    private val first = CashRecord("r", a.id, "c", -500, "belanja", Instant.EPOCH)
    private val debit = first.copy(pair = "p")
    private val credit = debit.copy(id = "s", account = b.id, signed = 500)
    private val snapshot = CashSnapshot(listOf(a,b), listOf(debit, credit), emptyList(), emptyList(), false)

    @Test fun planWindowHonorsLocalMidnightAndNeverIncludesTransfer() {
        val date = LocalDate.parse("2026-12-29")
        val zone = ZoneId.of("Asia/Jakarta")
        val begin = date.atStartOfDay(zone).toInstant()
        val end = date.plusDays(7).atStartOfDay(zone).toInstant()
        val today = first.copy(id = "1", time = begin)
        val sixth = first.copy(id = "2", time = end.minusMillis(1))
        val wrapped = snapshot.copy(plans = listOf(sixth, debit.copy(time = begin),
            first.copy(time = begin.minusMillis(1)), first.copy(time = end), today))
        assertEquals(listOf(today, sixth), wrapped.upcoming(date, zone))
        assertEquals(listOf(debit, credit), wrapped.posted)
    }

    @Test fun malformedPairsCannotMoveEvenIfAmountsCancel() {
        val old = snapshot.copy(posted = emptyList(), trash = listOf(credit, debit))
        assertEquals(listOf(debit, credit), old.moveGroup(debit, true))
        for (rows in listOf(listOf(debit), listOf(debit, credit.copy(account = a.id)),
            listOf(debit, credit.copy(signed = 501)), listOf(debit, credit.copy(pair = "other")),
            listOf(debit, credit, credit.copy(id = "third")))) {
            assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
                snapshot.copy(posted = rows).moveGroup(debit, false)
            }.problem)
        }
        assertThrows(BookRequestFailure::class.java) { old.moveGroup(debit, false) }
    }

    @Test fun lookupContinuesAfterDefaultFirstFiftyAndRejectsPageOverlap() {
        var repeat = false
        val api = ServerCatalog { method, path, _ ->
            assertEquals("GET", method)
            val ids = when (path) {
                "/payees" -> 1..50
                "/payees?limit=200&offset=50" -> if (repeat) 50..51 else 51..250
                "/payees?limit=200&offset=250" -> 251..251
                else -> error("unexpected path")
            }
            ids.joinToString(",", """{"response":[""", "]}") { """{"id":"p$it","name":"Nama $it"}""" }
        }
        assertEquals("p251", api.list(ServerDirectory.Payee).last().id)
        repeat = true
        assertThrows(IllegalStateException::class.java) { api.list(ServerDirectory.Payee) }
    }

    @Test fun tagEditsRefuseConflictingOrDuplicateTargets() {
        val reviewed = snapshot.copy(posted = listOf(first))
        val tag = ServerItem("tag", "Kantor")
        val server = ServerCash { method, _, _ ->
            check(method == "GET")
            """{"response":[]}"""
        }
        assertThrows(IllegalArgumentException::class.java) { server.tagSelection(listOf(first, first), tag, false, reviewed) }
        assertThrows(IllegalArgumentException::class.java) { server.tagSelection(listOf(debit), tag, true, reviewed) }
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            server.tagSelection(listOf(first), tag, true, reviewed)
        }.problem)
    }

    @Test fun aliasOwnershipAndNameAreValidatedBeforeMutation() {
        val item = ServerItem("p", "Toko")
        var foreign = false
        val api = ServerCatalog { method, path, _ ->
            check(method == "GET" && path == "/payees/p")
            if (foreign) """{"response":{"id":"p","name":"Toko","aliases":[{"id":"alias","payeeId":"q","rawName":"X","isCanonical":false}]}}"""
            else """{"response":{"id":"p","name":"Toko"}}"""
        }
        assertThrows(IllegalArgumentException::class.java) { api.changePayee(item, PayeeAction.DropAlias("other")) }
        assertThrows(IllegalArgumentException::class.java) { api.changePayee(item, PayeeAction.AddAlias(" ")) }
        foreign = true
        assertThrows(IllegalStateException::class.java) { api.detail(ServerDirectory.Payee, "p") }
    }

    @Test fun removingDescriptionOnlySendsAnExplicitNullAndPreservesIcon() {
        val kind = ServerDirectory.Tag
        val old = """{"id":"t","name":"Jajan","icon":"star","color":"#4384ce","description":"Lama"}"""
        var writes = 0
        val catalog = ServerCatalog { method, path, body ->
            when (method to path) {
                "GET" to "/tags/t" -> """{"response":$old}"""
                "PUT" to "/tags/t" -> {
                    val fields = requireNotNull(body)
                    assertTrue(fields.has("description") && fields.isNull("description"))
                    assertFalse(fields.has("icon"))
                    writes++
                    "{}"
                }
                "GET" to "/tags" -> """{"response":[{"id":"t","name":"Jajan","icon":"star","color":"#4384ce","description":null}]}"""
                else -> error("Unexpected request")
            }
        }
        val before = catalog.detail(kind, "t")
        val info = before.info.copy(description = null)
        assertEquals(before.copy(info = info), catalog.save(kind, before, before.name, info = info).single())
        assertEquals(1, writes)
    }

    @Test fun invalidDirectoryChangesCannotReachTheServer() {
        val catalog = ServerCatalog { _, _, _ -> error("Unexpected request") }
        for ((kind, info) in listOf(ServerDirectory.Tag to DirectoryInfo(description = "a".repeat(501)),
            ServerDirectory.Category to DirectoryInfo(icon = "arrow-swap"),
            ServerDirectory.Payee to DirectoryInfo(mode = "wrong"),
            ServerDirectory.Payee to DirectoryInfo(category = "../unknown"))) {
            val problem = assertThrows(BookRequestFailure::class.java) { catalog.save(kind, null, "X", info = info) }
            assertEquals(ServerProblem.Invalid, problem.problem)
        }
    }
}
