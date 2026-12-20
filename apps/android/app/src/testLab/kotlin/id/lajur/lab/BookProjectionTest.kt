package id.lajur.lab

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.*
import org.junit.Test

class BookProjectionTest {
    private val zone = ZoneId.of("Asia/Jakarta")
    private val entry = CashRecord("r", "a", "c", -2000L, "", Instant.parse("2026-02-28T17:00:00Z"),
        tags = setOf("x"), payment = "qris")

    @Test fun filterIncludesLocalStartAndEndAndRejectsInvalidInput() {
        val filter = BookFilter("2026-03-01", "2026-03-01")
        assertTrue(filter.accepts(entry, zone))
        assertFalse(filter.accepts(entry.copy(time = entry.time.minusMillis(1)), zone))
        assertTrue(filter.accepts(entry.copy(time = entry.time.plusMillis(86_399_999)), zone))
        assertFalse(filter.accepts(entry.copy(time = entry.time.plusSeconds(86400)), zone))
        assertFalse(filter.copy(start = "2026-02-29").valid)
        assertFalse(filter.copy(start = "2026-03-02").valid)
        assertFalse(filter.copy(end = "2026-02-28").accepts(entry, zone))
        assertTrue(filter.copy(start = "").valid)
        assertTrue(filter.copy(end = "").valid)
    }

    @Test fun transferIsNotExpenseAndLabelMatchesIntersectOtherFilters() {
        val filter = BookFilter(type = "out", method = "qris", tag = "x", category = "c")
        assertTrue(filter.accepts(entry, zone))
        assertFalse(filter.accepts(entry.copy(payment = "cash"), zone))
        assertFalse(filter.accepts(entry.copy(category = "other"), zone))
        assertFalse(filter.accepts(entry.copy(tags = emptySet()), zone))
        assertFalse(filter.accepts(entry.copy(pair = "pair"), zone))
        assertTrue(filter.copy(type = "pair").accepts(entry.copy(pair = "pair"), zone))
        assertTrue(filter.copy(type = "refund").accepts(entry.copy(linked = true), zone))
        assertTrue(filter.copy(type = "split").accepts(entry.copy(split = true), zone))
    }

    @Test fun plannedTimeKeepsLocalDayIncludingLeapDayAndRejectsSkippedDates() {
        assertEquals(Instant.parse("2028-02-29T05:00:00Z"), plannedTime("2028-02-29", zone))
        assertNull(plannedTime("2026-02-29", zone))
        assertNull(plannedTime("2011-12-30", ZoneId.of("Pacific/Apia")))
    }

    @Test fun manualLocationAllowsDecimalCommaButNeverPartialOrNonFiniteValues() {
        assertEquals(PayeePoint(-7.25, 110.5), PayeePoint.read("-7,25", "110.5"))
        assertEquals(PayeePoint(-90.0, 180.0), PayeePoint.read("-90", "180"))
        for (bad in listOf("91", "-91", "Infinity", "NaN", "", " ", "--"))
            assertNull(PayeePoint.read(bad, "1"))
        assertNull(PayeePoint.read("0", "181"))
        assertNull(PayeePoint.read("1", ""))
    }

    @Test fun staleAndDuplicateListsCannotDeleteOrApplyModes() {
        val payee = ServerItem("p", "Toko")
        val manager = PayeeManagement { method, path, _ ->
            assertEquals("GET", method)
            assertEquals("/payees", path)
            """{"response":[{"id":"p","name":"Toko"}]}"""
        }
        val stale = payee.copy(name = "Lama")
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            manager.apply(listOf(stale), PayeeBatch.Modes("off"))
        }.problem)
        assertThrows(IllegalArgumentException::class.java) {
            manager.apply(listOf(payee), PayeeBatch.Delete(listOf(payee, payee), false))
        }
        assertThrows(IllegalArgumentException::class.java) {
            manager.apply(listOf(payee), PayeeBatch.Delete(listOf(stale), true))
        }
    }

    @Test fun addingIgnoredNameNeverForcesDeletionOrRetriesOnUnknownAcknowledgement() {
        var attempts = 0
        val manager = PayeeManagement { method, path, body ->
            if (method == "GET") """{"response":[]}"""
            else {
                assertEquals("POST", method)
                assertEquals("/payees/ignored-names", path)
                assertFalse(requireNotNull(body).getBoolean("force"))
                attempts++
                throw java.io.IOException("lost")
            }
        }
        assertEquals(ServerProblem.Unconfirmed, assertThrows(BookRequestFailure::class.java) {
            manager.apply(emptyList(), PayeeBatch.Ignore("Kios"))
        }.problem)
        assertEquals(1, attempts)
    }

    @Test fun statisticsCannotBeReadUnderDifferentPayee() {
        val catalog = ServerCatalog { _, _, _ ->
            """{"response":{"id":"a","name":"Kios","stats":{"payeeId":"b","transactionCount":0,"netFlowRef":0}}}"""
        }
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            catalog.totals(ServerItem("a","Kios"))
        }.problem)
    }
}
