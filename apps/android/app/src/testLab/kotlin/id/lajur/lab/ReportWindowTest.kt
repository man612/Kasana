package id.lajur.lab

import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class ReportWindowTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun day(value:String)=LocalDate.parse(value)

    @Test fun trendsCompareCalendarMonthsButCashFlowUsesEqualDays(){
        val feb=ReportSpan(day("2024-02-01"),day("2024-02-29"),"example")
        assertEquals(ReportSpan(day("2024-01-01"),day("2024-01-31"),"example"),feb.comparison(ReportKind.Trends))
        assertEquals(ReportSpan(day("2024-01-03"),day("2024-01-31"),"example"),feb.comparison(ReportKind.CashFlow))
        val partial=feb.copy(from=day("2024-02-15"))
        assertEquals(partial.prior(),partial.comparison(ReportKind.Trends))
        val limit=ReportSpan(day("0001-01-01"),day("0001-01-31"))
        assertNull(limit.comparison(ReportKind.Trends))
        assertNull(limit.comparison(ReportKind.CashFlow))
    }

    @Test fun paydayWindowsRoundTripDespiteShortMonthsAndClippedCurrentDates(){
        for(day in 1..28)for(month in 1..12){
            val today=LocalDate.of(2024,month,14)
            val prefs=GeneralPrefs(payday=day)
            val sample=book.copy(asOf=today,entries=emptyList(),refunds=emptyList())
            for(preset in listOf(ReportPreset.Current,ReportPreset.Three,ReportPreset.Six,ReportPreset.Twelve)){
                val current=preset.select(sample,prefs,null)!!
                assertEquals(day,current.start.dayOfMonth)
                assertEquals(day,current.end.plusDays(1).dayOfMonth)
                assertEquals(today,current.observed(today,null)!!.through)
                assertNull(current.shift(true,today))
                val previous=current.shift(false,today)!!
                assertEquals(current.start,previous.end.plusDays(1))
                assertEquals(current,previous.shift(true,today))
                assertEquals(previous,previous.observed(today,"a")!!.window(day))
                assertEquals(current.start.minusMonths(preset.periods.toLong()),previous.start)
            }
        }
    }

    @Test fun previousYearAndEarliestDateStayInsideTheChosenBookAndAccount(){
        val date=day("2025-01-04")
        val a=book.accounts.first()
        val b=book.accounts.last()
        val e=book.entries.first()
        val l=book.copy(asOf=date,entries=listOf(e.copy(account=a,date=day("2022-04-01")),
            e.copy(id="new",account=b,date=day("2024-12-28"))),refunds=emptyList())
        val prefs=GeneralPrefs(payday=25)
        assertEquals(ReportWindow(day("2024-01-01"),day("2024-12-31"),12),ReportPreset.PreviousYear.select(l,prefs,null))
        assertEquals(day("2022-04-01"),ReportPreset.All.select(l,prefs,null)!!.start)
        assertEquals(day("2024-12-28"),ReportPreset.All.select(l,prefs,b.id)!!.start)
        assertNull(ReportPreset.All.select(l,prefs,"absent"))
        val short=ReportSpan(day("2024-12-28"),day("2025-01-02")).window(25)
        val next=short.shift(true,date)!!
        assertEquals(2L,next.observed(date,null)!!.days)
        assertEquals(short,next.shift(false,date))
    }

    @Test fun priorOnlyGroupsRemainVisibleEvenWhenTheCurrentReportIsEmpty(){
        val date=book.asOf
        val account=book.accounts.first()
        val c=book.categories.first{!it.protected}
        val l=book.copy(entries=listOf(Entry("old",date.minusDays(1),account,c,"",-2500,"cash",null)),refunds=emptyList())
        val r=l.rangeReport(ReportSpan(date,date),PivotAxis.Payee)
        val p=l.rangeReport(r.span.prior()!!,PivotAxis.Payee)
        val row=r.changesSince(p,FlowMetric.Expense).single()
        assertEquals((-2500L).toBigInteger(),row.amount)
        assertNull(row.key)
        assertNull(row.criteria(r))
        assertTrue(row.criteria(p)!!.noPayee)
        assertEquals(Kind.Expense,row.criteria(p)!!.kind)
        assertTrue(r.changesSince(p,FlowMetric.Income).isEmpty())
        assertTrue(runCatching{r.changesSince(p.copy(axis=PivotAxis.Payment),FlowMetric.Net)}.isFailure)
        assertTrue(runCatching{r.changesSince(p.copy(span=p.span.copy(account=account.id)),FlowMetric.Net)}.isFailure)
    }

    @Test fun everyMetricReconcilesWithDrillDownsAcrossAccountsAndDimensions(){
        val today=book.asOf
        for(account in listOf(null)+book.accounts.map{it.id})for(axis in PivotAxis.entries){
            val span=ReportSpan(today.minusMonths(4),today,account)
            val r=book.rangeReport(span,axis)
            val p=book.rangeReport(span.prior()!!,axis)
            fun total(report:RangeReport,metric:FlowMetric)=metric.value(PivotLine(null,report.income,report.expense,report.count))
            for(metric in FlowMetric.entries){
                val rows=r.changesSince(p,metric)
                assertEquals(total(r,metric).toBigInteger()-total(p,metric).toBigInteger(),rows.sumOf{it.amount})
                for(diff in rows)for(report in listOf(r,p)){
                    val criteria=diff.criteria(report) ?:continue
                    val journal=book.journalResult(JournalQuery("",criteria,YearMonth.from(today)))
                    val expected=metric.value(if(report===r)diff.current else diff.earlier)
                    assertEquals(expected,metric.value(PivotLine(null,journal.income,journal.expense,journal.count)))
                    if(metric==FlowMetric.Income)assertEquals(0L,journal.expense)
                    if(metric==FlowMetric.Expense)assertEquals(0L,journal.income)
                }
            }
        }
    }
}
