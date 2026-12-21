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

    @Test fun postedFlowIgnoresTransferAndPlansAndKeepsRefundOnSettlementDay() {
        val previous = entry.copy(id = "old", time = entry.time.minusMillis(1))
        val next = entry.copy(id = "later", time = entry.time.plusSeconds(86400))
        val refund = entry.copy(id = "partial", linked = true, signed = 500, time = entry.time.plusSeconds(12))
        val transfer = entry.copy(id = "leg", pair = "p", signed = -5000)
        val cash = CashSnapshot(listOf(CashAccount("a", "Tunai", 50000)),
            listOf(previous, entry, next, transfer, refund), emptyList(), emptyList(), false,
            plans = listOf(entry.copy(id = "plan", signed = 70000)))
        val today = java.time.LocalDate.of(2026, 3, 1)
        val flow = cash.monthToDate(today, zone)
        assertEquals(500L.toBigInteger(), flow.incoming)
        assertEquals(2000L.toBigInteger(), flow.outgoing)
        assertEquals((-1500L).toBigInteger(), flow.net)
        val days = cash.posted.byBookDay(zone)
        assertEquals(listOf(today.plusDays(1), today, today.minusDays(1)), days.keys.toList())
        assertEquals(listOf(refund, entry, transfer), days.getValue(today))
        assertEquals(flow, days.getValue(today).postedFlow())
        assertEquals(50000L.toBigInteger(), cash.serverBalance(null))
    }

    @Test fun homeFlowPeriodsPreservePaydayAndStopAtToday() {
        val today = java.time.LocalDate.parse("2024-03-01")
        val selected = FlowPeriod(FlowRange.Three, 25)
        val span = requireNotNull(selected.window(today).observed(today, null))
        assertEquals("2023-12-25", span.from.toString())
        assertEquals(today, span.through)
        assertNull(selected.shift(true, today))
        val back = requireNotNull(selected.shift(false, today))
        assertEquals("2023-09-25", back.window(today).start.toString())
        assertEquals("2023-12-24", back.window(today).end.toString())
        assertEquals(selected.window(today), requireNotNull(back.shift(true, today)).window(today))
        assertEquals("2024-01-01", FlowPeriod(FlowRange.Year).window(today).start.toString())
        assertEquals("2023-12-31", FlowPeriod(FlowRange.PreviousYear).window(today).end.toString())
        for (range in listOf(FlowRange.Current, FlowRange.Three, FlowRange.Six, FlowRange.Twelve)) {
            val cycle = FlowPeriod(range, 28).window(today)
            assertEquals(28, cycle.start.dayOfMonth)
            assertEquals(cycle.end.plusDays(1), cycle.start.plusMonths(range.months))
        }
        assertNull(selected.custom("2024-02-30", "2024-03-01", today))
        assertNull(selected.custom("2024-02-29", "2024-03-02", today))
        assertNull(selected.custom("2024-03-01", "2024-02-29", today))
        val fixed = requireNotNull(selected.custom("2024-02-29", "2024-03-01", today))
        assertEquals(2L, fixed.window(today).observed(today, null)?.days)
        assertEquals(fixed.window(today), fixed.window(today.plusMonths(1)))
        assertEquals("2024-02-27", requireNotNull(fixed.shift(false, today)).window(today).start.toString())
    }

    @Test fun flowPeriodIsLocalScopedAndCannotChangeBalancesOrPlans() {
        val today = java.time.LocalDate.parse("2026-03-01")
        val first = CashAccount("a", "Kas", 3000L)
        val second = CashAccount("b", "Voucher", 7500L)
        val rows = listOf(entry, entry.copy(id = "b1", account = "b", signed = -900),
            entry.copy(id = "earlier", time = entry.time.minusMillis(1), signed = 500),
            entry.copy(id = "next", time = entry.time.plusSeconds(86400), signed = 12000),
            entry.copy(id = "leg", pair = "paired", signed = 50000))
        val cash = CashSnapshot(listOf(first, second), rows, emptyList(), emptyList(), false,
            plans = listOf(entry.copy(id = "plan", signed = 71000)))
        val span = requireNotNull(FlowPeriod().window(today).observed(today, first.id))
        assertEquals((-2000L).toBigInteger(), cash.flowFor(span, zone).net)
        assertEquals((-2900L).toBigInteger(), cash.flowFor(span.copy(account = null), zone).net)
        assertEquals(500L.toBigInteger(), cash.flowFor(span.copy(from = today.minusDays(1),
            through = today.minusDays(1)), zone).net)
        assertEquals(10500L.toBigInteger(), cash.serverBalance(null))
        assertEquals(listOf("plan"), cash.upcoming(today, zone).map { it.id })
    }

    @Test fun flowHandlesValuesBeyondLongAndFilteredTransferLegs() {
        val max = entry.copy(signed = Long.MAX_VALUE)
        val totals = listOf(max, max.copy(id = "b"), entry.copy(id = "c", signed = Long.MIN_VALUE),
            entry.copy(id = "leg", pair = "out")).postedFlow()
        assertEquals(Long.MAX_VALUE.toBigInteger() * 2.toBigInteger(), totals.incoming)
        assertEquals(Long.MIN_VALUE.toBigInteger().abs(), totals.outgoing)
        assertEquals((Long.MAX_VALUE - 1).toBigInteger(), totals.net)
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
