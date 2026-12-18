package id.lajur.lab

import java.io.IOException
import java.time.LocalDateTime
import java.time.ZoneId
import javax.crypto.KeyGenerator
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class ContinuityTest {
    private val midnight = LocalDateTime.of(2027, 1, 1, 0, 0)
    private val fresh = emptySession(midnight.minusMinutes(1))
    private val ledger = requireNotNull(fresh.ledger)
    private val expense = ledger.begin().copy(digits = "12500")
    private val posted = fresh.copy(ledger = ledger.simulate(expense), undoLedger = ledger)

    @Test fun yearBoundaryKeepsPostingsPreferencesAndUndoOnTheirOwnDay() {
        val next = posted.copy(general = GeneralPrefs(lightweight = true)).atLocalTime(midnight)
        val now = next.ledger!!
        assertEquals(midnight.toLocalDate(), now.asOf)
        assertEquals(midnight.toLocalTime(), now.asOfTime)
        assertEquals(ledger.asOf, now.entries.single().date)
        assertEquals(12500L, now.months[1].expense)
        assertEquals(0L, now.months.first().expense)
        assertEquals(-12500L, now.months.first().closing)
        assertEquals(0L, next.undoLedger!!.months.first().closing)
        assertEquals(now.asOf, next.undoLedger!!.asOf)
        assertTrue(next.general.lightweight)
        assertEquals(2, posted.copy(offset = 1).atLocalTime(midnight).offset)
        now.verifyBalances()
    }

    @Test fun correctedClockAndTimeZoneCanRewindOnlyTheObservation() {
        val wrong = posted.atLocalTime(midnight.plusYears(9))
        val jakarta = midnight.atZone(ZoneId.of("Asia/Jakarta"))
        val previousDay = jakarta.withZoneSameInstant(ZoneId.of("Europe/London")).toLocalDateTime()
        val corrected = wrong.atLocalTime(previousDay)
        assertEquals(previousDay.toLocalDate(), corrected.ledger!!.asOf)
        assertFalse(corrected.clockConflict)
        assertEquals(posted.ledger!!.entries, corrected.ledger!!.entries)
        val conflict = corrected.atLocalTime(previousDay.minusDays(1))
        assertTrue(conflict.clockConflict)
        assertSame(corrected.ledger, conflict.ledger)
        assertFalse(conflict.atLocalTime(midnight).clockConflict)
        val trashed = posted.copy(ledger = posted.ledger!!.trash(expense.key))
        assertTrue(trashed.atLocalTime(midnight.minusDays(2)).clockConflict)
        val editing = fresh.copy(panel = Panel.Editor, draft = expense)
        assertSame(editing, editing.atLocalTime(midnight))
    }

    @Test fun plansAndBalancePreviewsNeverPostMoney() {
        val plan = expense.copy(date = midnight.toLocalDate(), isPlanned = true)
        assertNull(ledger.balanceAfterEntry(plan))
        assertNull(ledger.balanceAfterEntry(expense.copy(editingId = "prior")))
        assertEquals(-12500L, ledger.balanceAfterEntry(expense)!!)
        assertEquals(12500L, ledger.balanceAfterEntry(expense.copy(kind = Kind.Income))!!)
        val day = fresh.copy(ledger = ledger.simulate(plan)).atLocalTime(midnight).ledger!!
        assertEquals(plan.key, day.planned.single().id)
        assertEquals(0L, day.balances.values.single())
        assertTrue(day.entries.isEmpty())
    }

    @Test fun invalidRefundAndOverflowingMonthlyFlowCannotReplaceAReadableBook() {
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val good = posted.committedBook()!!
        val row = good.entries.single()
        val bad = good.copy(refunds = listOf(RefundShare("missing", row.id, 1L)))
        val overflow = good.copy(entries = listOf(row.copy(id = "a", signed = Long.MAX_VALUE),
            row.copy(id = "b", signed = -1L), row.copy(id = "c", signed = 1L)))
        for (candidate in listOf(bad, overflow)) {
            candidate.validate()
            assertTrue(runCatching { BookCodec.seal(candidate, key) }.isFailure)
        }
        assertEquals(good, BookCodec.open(BookCodec.seal(good, key), key))
    }

    @Test fun encryptedYearBoundaryPreservesTransferRefundPreferencesAndBillHistory() {
        val cash = ledger.accounts.single()
        val second = cash.copy(id = "bank", name = "Bank")
        val initial = posted.ledger!!.copy(accounts = listOf(cash, second))
        val credit = initial.begin().copy(kind = Kind.Income, digits = "2500")
        val credited = initial.simulate(credit)
        val link = RefundShare(credit.key, expense.key, 2500L)
        assertTrue(runCatching { credited.changeRefund(link.copy(amount = null), false) }.isFailure)
        val refunded = credited.changeRefund(link, false)
        val move = refunded.begin().copy(kind = Kind.Transfer, to = second, digits = "7000")
        assertEquals(-17000L, refunded.balanceAfterEntry(move)!!)
        val due = midnight.toLocalDate()
        val bill = Bill("bill", "Air", due, 4000L, BillType.Bill, BillFrequency.Monthly, Kind.Expense,
            true, ledger.asOf, null, 1, cash.id, ledger.defaultCategoryId)
        val transferred = refunded.simulate(move).copy(bills = listOf(bill))
        val view = JournalView("Tunai", JournalFilter(accountId = cash.id))
        val state = fresh.copy(ledger = transferred, journalViews = listOf(view), dark = true,
            general = GeneralPrefs(defaultAccountId = second.id, lightweight = true))
        val key = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        fun reopen(s: Session) = BookCodec.open(BookCodec.seal(s.committedBook()!!, key), key).session()
        val tomorrow = reopen(state).atLocalTime(midnight)
        assertEquals(state.journalViews, tomorrow.journalViews)
        assertEquals(state.general, tomorrow.general)
        assertEquals(true, tomorrow.dark)
        val book = tomorrow.ledger!!
        assertEquals(4, book.entries.size)
        assertEquals(2, book.entries.count { it.transfer == move.key })
        assertEquals(mapOf(cash to -17000L, second to 7000L), book.balances)
        assertEquals(refunded.refunds, book.refunds)
        assertEquals(10000L, book.months[1].expense)
        assertEquals(0L, book.months[1].income)
        assertEquals(-10000L, book.months.first().opening)
        assertEquals(bill, book.bills.single())
        assertSame(book, book.simulate(move))
        val pay = BillChange.Pay(bill.id, due, true, "bill-posting")
        val paid = book.changeBill(pay)
        val loaded = reopen(tomorrow.copy(ledger = paid)).ledger!!
        assertEquals(5, loaded.entries.size)
        assertEquals(mapOf(cash to -21000L, second to 7000L), loaded.balances)
        assertEquals(due.plusMonths(1), loaded.bills.single().due)
        assertEquals("bill-posting", loaded.bills.single().periods.single().transactionId)
        assertTrue(runCatching { loaded.changeBill(pay) }.isFailure)
        loaded.verifyBalances()
    }

    private class Disk(var copy: LocalBook?) : BookStore {
        var writes = 0
        var deletes = 0
        var unreadable = false
        var write: (LocalBook) -> Unit = { copy = it }
        override fun read(): LocalBook? { if (unreadable) throw IOException(); return copy }
        override fun save(book: LocalBook) { writes++; write(book) }
        override fun remove() { deletes++; copy = null }
    }

    @Test fun unreadableOrUnexpectedDataCannotBeDeletedOrOverwritten() = runBlocking {
        val disk = Disk(fresh.committedBook()).apply { unreadable = true }
        val gate = BookGate().connect(disk)
        val owner = BookPersistence(gate)
        assertNull(owner.open())
        owner.remove()
        owner.enable()
        assertEquals(DiskStatus.ReadFailed, owner.state.value)
        assertTrue(runCatching { gate.remove() }.isFailure)
        disk.unreadable = false
        val stream = MutableStateFlow(requireNotNull(owner.open()))
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            disk.copy = fresh.copy(english = true).committedBook()
            owner.start(scope, stream)
            owner.resumeRestored()
            stream.value = posted
            withTimeout(8000L) { owner.state.first { it == DiskStatus.Changed } }
            owner.remove()
            assertEquals(0, disk.writes)
            assertEquals(0, disk.deletes)
            assertEquals(true, disk.copy!!.english)
        } finally { scope.cancel() }
    }

    @Test fun lostAcknowledgementRequiresExactReadbackAndNeverResends() = runBlocking {
        for (scenario in 0..3) {
            val disk = Disk(null)
            disk.write = { book ->
                if (scenario != 0) disk.copy = book
                if (scenario == 2) disk.unreadable = true
                if (scenario == 3) disk.copy = book.copy(english = true)
                if (scenario == 1 || scenario == 2) throw IOException()
            }
            val owner = BookPersistence(disk)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            try {
                assertNull(owner.open())
                val stream = MutableStateFlow(posted)
                owner.start(scope, stream)
                owner.enable()
                val expected = when (scenario) {
                    0 -> DiskStatus.WriteFailed
                    1 -> DiskStatus.Saved
                    else -> DiskStatus.Changed
                }
                withTimeout(8000L) { owner.state.first { it == expected } }
                assertEquals(scenario == 1, owner.includes(posted))
                if (scenario >= 2) {
                    owner.remove()
                    owner.enable()
                    assertEquals(DiskStatus.Changed, owner.state.value)
                }
                assertEquals(1, disk.writes)
                assertEquals(0, disk.deletes)
            } finally { scope.cancel() }
        }
    }

    @Test fun suspendedWritesNeverAcknowledgeANewerSnapshot() = runBlocking {
        val disk = Disk(null)
        val started = java.util.concurrent.CountDownLatch(1)
        val release = java.util.concurrent.CountDownLatch(1)
        disk.write = { book ->
            started.countDown()
            check(release.await(10, java.util.concurrent.TimeUnit.SECONDS))
            disk.copy = book
        }
        val owner = BookPersistence(disk)
        val stream = MutableStateFlow(fresh)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        try {
            owner.open()
            owner.start(scope, stream)
            owner.enable()
            assertTrue(started.await(8, java.util.concurrent.TimeUnit.SECONDS))
            stream.value = posted
            assertFalse(owner.includes(fresh))
            assertFalse(owner.includes(posted))
            assertNull(disk.copy)
            release.countDown()
            withTimeout(8000L) { while (!owner.includes(posted)) delay(5) }
            assertEquals(posted.committedBook(), disk.copy)
            assertEquals(2, disk.writes)
        } finally { release.countDown(); scope.cancel() }
    }
}
