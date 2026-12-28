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

    @Test fun cp42MatchedDaysIncludeDisappearingCategoriesAndExcludeUnmatchedDays(){
        val day=java.time.LocalDate.of(2028,3,31)
        val account=ledger.activeManual().first()
        val (one,two)=ledger.categories.filter{!it.protected}
        fun spending(id:String,date:java.time.LocalDate,category:Category,amount:Long)=
            Entry(id,date,account,category,id,-amount,"cash",null)
        val sample=ledger.copy(asOf=day,refunds=emptyList(),entries=listOf(
            spending("jan",day.minusMonths(2),one,300),
            spending("before",day.minusMonths(1),two,200),
            spending("now",day.minusDays(2),one,800),
            spending("outside",day,one,5000)))
        val compared=sample.compareSpending(sample.months.first())!!
        assertEquals(29L,compared.now.days)
        assertEquals(29L,compared.before.days)
        assertEquals(listOf(800L,-200L),compared.rows.map{it.delta})
        assertEquals(600L,compared.rows.sumOf{it.delta})
        assertEquals(200L,sample.compareSpending(sample.months[1])!!.rows.single().delta)
        assertNull(sample.compareSpending(sample.months.last()))
        for(row in compared.rows)for(now in listOf(true,false)){
            val query=JournalQuery("",compared.criteria(row.category,now),sample.months.first().month)
            assertEquals(if(now)row.current else row.previous,sample.journalResult(query).expense)
        }
    }

    @Test fun cp42EveryMetricCountsUniqueRowsAndReconcilesScopedExports(){
        val today=ledger.asOf
        val purchase=ledger.entries.first{it.refundable() && it.signed< -1000 && it.date.month!=today.month}
        val credit=ledger.entries.first{it.refundable() && it.signed>1000 && it.date.month==today.month}
        val other=ledger.categories.first{it.id!=purchase.category.id && !it.protected}
        val sample=ledger.copy(entries=ledger.entries.map{
            if(it==purchase)it.copy(splits=listOf(SplitAllocation(other,1000L)))else it
        }).changeRefund(RefundShare(credit.id,purchase.id,600L,other.id),false)
        for(month in sample.months){
            val change=sample.compareSpending(month)
            if(change!=null){
                for(row in change.rows)for(now in listOf(true,false)){
                    val q=JournalQuery("",change.criteria(row.category,now),month.month)
                    assertEquals(if(now)row.current else row.previous,sample.journalResult(q).expense)
                }
                assertEquals(sample.periodFlow(month,change.now.days.toInt()).expense,change.rows.sumOf{it.current})
            }
        }
        for(id in listOf(null,purchase.account.id,credit.account.id)){
            val span=ReportSpan(purchase.date.withDayOfMonth(1),today,id)
            for(axis in PivotAxis.entries){
                val r=sample.rangeReport(span,axis)
                for(metric in FlowMetric.entries){
                    val query=JournalQuery("",metric.scope(span.filter()),sample.months.first().month)
                    val j=sample.journalResult(query)
                    assertEquals(j.count,r.countFor(metric))
                    assertEquals(when(metric){
                        FlowMetric.Expense->j.expense
                        FlowMetric.Income->j.income
                        FlowMetric.Net->j.net
                    },r.amountFor(metric))
                    if(j.count==0)continue
                    val bundle=sample.exportBundle(ExportSpec(ExportFormat.Csv,setOf(ExportGroup.Transactions),journal=query))
                    val rows=bundle.tables.single{it.name=="journal"}.rows
                    assertEquals(j.count,rows.size)
                    assertEquals(j.net,rows.sumOf{it[7] as Long})
                    assertTrue(rows.all{it[8]=="cash_flow"})
                    assertEquals(listOf(j.count,j.income,j.expense,j.net),bundle.tables.first().rows.single())
                }
            }
        }
    }

    @Test fun cp42ReturnRestoresOnlyNavigationAndNeverReinstatesAReplacedBook(){
        val from=Session(ledger=ledger,tab=Tab.Analysis,panel=Panel.Report,report=ReportKind.CashFlow,
            filter="awal",offset=1,directoryReturn=Panel.Report)
        val link=from.openJournal(JournalFilter(monthOnly=true,cashOnly=true))
        val back=link.copy(walletHidden=true).back()
        assertTrue(back.walletHidden)
        assertEquals(from.copy(walletHidden=true),back)
        assertEquals(Panel.Directory,back.back().panel)
        val other=ledger.copy()
        val unrelated=link.copy(ledger=other).back()
        assertNull(unrelated.panel)
        assertSame(other,unrelated.ledger)
        assertNull(unrelated.reportReturn)
        val budget=from.copy(panel=Panel.Budget,directoryReturn=Panel.Budget)
        assertEquals(budget,budget.openJournal(JournalFilter()).back())
        assertNull(from.copy(panel=Panel.BudgetLineEdit).openJournal(JournalFilter()).reportReturn)
    }
}
