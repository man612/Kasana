package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class LedgerTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    @Test fun netCanBeZeroWithNonzeroSharesAndLargeOpposingBalances() {
        val a=ledger.accounts
        val mix=AccountMix(mapOf(a[0] to 1L,a[1] to 3L,a[2] to -4L,a[3] to 0L))
        assertEquals(java.math.BigInteger.ZERO,mix.net)
        assertEquals(listOf(a[1],a[0]),mix.positive.map { it.key })
        assertEquals(0.75,mix.share(3),0.0)
        assertEquals(1.0,mix.share(-4),0.0)
        assertEquals(0.0,mix.share(0),0.0)
        assertEquals(0.0,AccountMix(emptyMap()).share(0),0.0)
        val big=AccountMix(mapOf(a[0] to Long.MAX_VALUE,a[1] to 1L,a[2] to Long.MIN_VALUE))
        assertEquals("9223372036854775808",big.assets.toString())
        assertEquals(java.math.BigInteger.ZERO,big.net)
        assertEquals(1.0,big.share(Long.MIN_VALUE),0.0)
        assertEquals("−Rp9.223.372.036.854.775.808",Style(true,false).money(Long.MIN_VALUE))
    }

    @Test fun spendingUsesEqualDayCountsForTheSelectedPairOfMonths() {
        for (index in listOf(0,1,4,9)) {
            val view=ledger.months[index]
            val prior=ledger.months[index+1]
            val days=minOf(view.points.size,prior.points.size)
            fun expense(m:MonthView)= -m.entries.filter {
                it.date.dayOfMonth<=days && it.isCashFlow && it.signed<0
            }.sumOf { it.signed }
            assertEquals(expense(view) to expense(prior), ledger.spendingComparison(view))
            assertEquals(expense(view),ledger.widget(WidgetPlacement(WidgetId.Pace),view,false).amount)
        }
        assertNull(ledger.spendingComparison(ledger.months.last()))
    }

    @Test fun monthEndProjectionUsesOnlyUnobservedDaysOfThisMonth() {
        val original=ledger.months.first()
        val end=original.month.atEndOfMonth()
        val seed=ledger.planned.first()
        val copy=ledger.copy(planned=listOf(
            seed.copy(id="before",date=ledger.asOf.minusDays(1),signed=11L),
            seed.copy(id="posted-day",date=ledger.asOf,signed=22L),
            seed.copy(id="remaining",date=ledger.asOf.plusDays(1),signed=-45000L),
            seed.copy(id="last",date=end,signed=75000L),
            seed.copy(id="next",date=end.plusDays(1),signed=990000L)
        ))
        assertEquals(MonthProjection(2,original.closing+30000L),copy.monthEndProjection(copy.months.first()))
        assertNull(copy.monthEndProjection(copy.months[1]))
        assertEquals(ledger.balances,copy.balances)
        assertNull(ledger.copy(planned=emptyList()).monthEndProjection(original))
        val overflow=ledger.copy(planned=listOf(seed.copy(date=end,signed=Long.MAX_VALUE)))
        assertEquals(MonthProjection(1,null),overflow.monthEndProjection(original))
    }

    @Test fun originalProjectionAndPerAccountBalances() {
        assertEquals(572, ledger.entries.size)
        assertEquals(6, ledger.accounts.size)
        assertEquals(listOf(46623000L, 32500000L, 10161000L, 5244000L, 2578000L, 4182000L),
            ledger.balances.values.toList())
        assertEquals(101288000L, ledger.balances.values.sum())
        assertEquals(128500000L, ledger.months.sumOf { it.income })
        assertEquals(56462000L, ledger.months.sumOf { it.expense })
        assertEquals(1525000L, ledger.planned.sumOf { it.signed })
        assertEquals(573000L, ledger.bills.sumOf { it.amount })
    }

    @Test fun noGapsInTheSyntheticObservationWindow() {
        assertEquals(12, ledger.months.size)
        ledger.months.zipWithNext().forEach { (recent, previous) -> assertEquals(previous.closing, recent.opening) }
        ledger.months.forEach {
            assertEquals(it.closing - it.opening, it.income - it.expense)
            assertEquals(it.expense, it.spending.sumOf { row -> row.second })
        }
        assertEquals(15, ledger.months.first().points.size)
        assertEquals(11250000L, ledger.months.first().income)
        assertEquals(3452000L, ledger.months.first().expense)
    }

    @Test fun simulatedTransferIsAtomicAndExcludedFromFlow() {
        val before = ledger.months.first()
        val draft = ledger.begin().copy(digits = "125000", kind = Kind.Transfer, to = ledger.accounts[1])
        val after = ledger.simulate(draft)
        assertEquals(574, after.entries.size)
        assertEquals(listOf(-125000L, 125000L), after.entries.take(2).map { it.signed })
        assertEquals(46498000L, after.balances[draft.from])
        assertEquals(32625000L, after.balances[draft.to])
        assertEquals(before.closing, after.months.first().closing)
        assertEquals(before.income, after.months.first().income)
        assertEquals(before.expense, after.months.first().expense)
        assertSame(after, after.simulate(draft))
    }

    @Test fun noPartialWriteToSameOrInvalidAccount() {
        val draft = ledger.begin().copy(kind = Kind.Transfer, digits = "1")
        for (target in listOf(null, draft.from, draft.from.copy(id = "other"))) {
            assertThrows(IllegalArgumentException::class.java) { ledger.simulate(draft.copy(to = target)) }
        }
        assertEquals(572, ledger.entries.size)
    }

    @Test fun incomeExpenseAndReplay() {
        for ((kind, signed) in listOf(Kind.Income to 12500L, Kind.Expense to -12500L)) {
            val draft = ledger.begin().copy(digits = "12500", kind = kind, note = "Unit", payment = "qris")
            val after = ledger.simulate(draft)
            assertSame(after, after.simulate(draft))
            assertEquals(101288000L + signed, after.balances.values.sum())
            assertEquals("qris", after.entries.first().payment)
            assertEquals("Unit", after.entries.first().note)
        }
    }

    @Test fun unsupportedInputDoesNotBecomeMoney() {
        val draft = ledger.begin()
        for (input in listOf("", "0", "-7", "1e3", "0.2", "123,", "1.000", "1234567890123", "NaN")) {
            assertNull(draft.copy(digits = input).amount)
        }
        assertEquals(999999999999L, draft.copy(digits = "999999999999").amount)
    }

    @Test fun pickerAndDiscardReturnToSameUnsavedDraft() {
        val original = ledger.begin()
        val draft = original.copy(digits = "89500")
        val picker = Session(ledger, panel = Panel.Source, draft = draft, original = original)
        val editor = picker.back()
        assertEquals(Panel.Editor, editor.panel)
        assertSame(draft, editor.draft)
        assertEquals(Panel.Discard, editor.back().panel)
        assertEquals(editor, editor.back().back())
        val pending = editor.copy(saving = true)
        assertSame(pending, pending.back())
    }

    @Test fun tuningRoundTripAndStrictSchema() {
        val tuning = Tuning(92, 24, 6, true)
        assertEquals(tuning, Tuning.decode(tuning.encode()))
        for (bad in listOf("{}", "123", "not-json", tuning.encode().replace("92", "12"), tuning.encode().replace("24", "40"),
            tuning.encode().replace("6", "90"), tuning.encode().replace("true", "1"),
            tuning.encode().replace("}", ",\"other\":1}"), tuning.encode().replace("version\":1", "version\":2"))) {
            assertTrue(runCatching { Tuning.decode(bad) }.isFailure)
        }
    }
}
