package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class PeriodReportsTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    @Test fun everyDayMatchesIndependentBalanceForAllTwelvePeriods() {
        for (view in ledger.months) for (point in view.points) {
            val expected = ledger.accounts.filter { it.openingDate == null || it.openingDate <= point.date }
                .sumOf { it.opening } + ledger.entries.filter { it.date <= point.date }.sumOf { it.signed }
            assertEquals(expected,point.value)
            assertEquals(expected,ledger.accountValuesAt(point.date).values.sum())
        }
        assertEquals(ledger.balances,ledger.accountValuesAt(ledger.asOf))
    }

    @Test fun allAxesReconcileAfterSplitRefundAndTransfer() {
        val today=ledger.asOf
        val purchase=ledger.entries.first { it.refundable() && it.signed < -1000 && it.date.month!=today.month }
        val credit=ledger.entries.first { it.refundable() && it.signed>1000 && it.date.month==today.month }
        val other=ledger.categories.first { it.id!=purchase.category.id && !it.protected }
        val parts=listOf(SplitAllocation(other,1000L))
        val changed=ledger.copy(entries=ledger.entries.map { if(it.id==purchase.id) it.copy(splits=parts) else it })
            .changeRefund(RefundShare(credit.id,purchase.id,600L,other.id),false)
        for (month in changed.months) {
            val drivers=changed.balanceChanges(month)
            assertEquals(month.closing,month.opening+month.income-month.expense+drivers.openings+
                drivers.transfers+drivers.adjustments+drivers.timing)
            for (axis in PivotAxis.entries) {
                val rows=changed.pivot(month,axis)
                assertEquals(month.income,rows.sumOf { it.income })
                assertEquals(month.expense,rows.sumOf { it.expense })
            }
        }
        assertEquals(600L,changed.balanceChanges(changed.months.first()).timing)
        assertEquals(ledger.balances,changed.balances)
        val full=changed.exportBundle(ExportSpec())
        assertEquals(600L,full.tables.single { it.name=="refund_links" }.rows.single().last())
        val narrow=changed.exportBundle(ExportSpec(from=credit.date))
        assertFalse(narrow.tables.any { it.name=="refund_links" })
    }

    @Test fun selectedPeriodExcludesLaterAccountsAndComparesOnlyMatchedDays() {
        val later=ledger.accounts.first().copy(id="new",opening=100L,openingDate=ledger.asOf)
        val changed=ledger.copy(accounts=ledger.accounts+later)
        val older=changed.months[1]
        assertFalse(changed.accountValuesAt(older.points.last().date).containsKey(later))
        assertEquals(100L,changed.balanceChanges(changed.months[0]).openings)
        val aligned=changed.periodFlow(older,15)
        assertEquals(older.entries.filter { it.date.dayOfMonth<=15 && it.isCashFlow }.sumOf { it.signed },
            aligned.income-aligned.expense)
    }
}
