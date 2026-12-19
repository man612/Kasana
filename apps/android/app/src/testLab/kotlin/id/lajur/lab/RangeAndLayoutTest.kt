package id.lajur.lab

import java.io.File
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.YearMonth
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class RangeAndLayoutTest{
    private val book by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private fun reopen(value:Ledger):Ledger {
        val key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val saved=requireNotNull(Session(ledger=value).committedBook())
        return requireNotNull(BookCodec.open(BookCodec.seal(saved,key),key).session().ledger)
    }

    @Test fun allTwelveMonthsAndEveryAccountReconcileWithTheJournal(){
        val l=reopen(book)
        for(m in l.months)for(id in listOf(null)+l.accounts.map{it.id}){
            val span=ReportSpan(m.month.atDay(1),m.points.last().date,id)
            val expected=l.journalResult(JournalQuery("",span.filter(),m.month))
            val closing=l.accountValuesAt(span.through).filterKeys{id==null||it.id==id}.values.sum()
            for(axis in PivotAxis.entries){
                val result=l.rangeReport(span,axis)
                assertEquals(expected.count,result.count)
                assertEquals(expected.income,result.income)
                assertEquals(expected.expense,result.expense)
                assertEquals(closing.toBigInteger(),result.closing)
                if(id==null){
                    assertEquals(l.pivot(m,axis),result.rows)
                    assertEquals(m.opening.toBigInteger(),result.opening)
                }
            }
        }
    }

    @Test fun arbitraryDatesAndEveryDimensionDrillDownToExactNetContributions(){
        for(id in listOf(null)+book.accounts.map{it.id}){
            val span=ReportSpan(book.asOf.minusMonths(4).minusDays(4),book.asOf.minusDays(3),id)
            for(axis in PivotAxis.entries){
                val r=book.rangeReport(span,axis)
                for(row in r.rows){
                    val query=JournalQuery("",span.filterBy(axis,row.key),YearMonth.from(book.asOf))
                    val match=book.journalResult(query)
                    assertEquals(row.count,match.count)
                    assertEquals(row.income,match.income)
                    assertEquals(row.expense,match.expense)
                }
                for((part,row) in r.months){
                    assertEquals(span.account,part.account)
                    assertTrue(part.from>=span.from && part.through<=span.through)
                    assertEquals(row.net,book.journalResult(JournalQuery("",part.filter(),YearMonth.from(part.from))).net)
                }
            }
        }
    }

    @Test fun transfersAndAdjustmentsAffectBankBalanceWithoutInventingIncome(){
        val day=book.asOf
        val a=book.accounts[0]
        val b=book.accounts[1]
        val c=book.categories.first()
        val rows=listOf(Entry("out",day,a,c,"",-85000,"cash","pair"),Entry("in",day,b,c,"",85000,"cash","pair"),
            Entry("fix",day,a,c,"",-6000,"cash",null,balanceAdjustment=true))
        val l=book.copy(entries=rows,planned=listOf(rows[2].copy(id="future",isPlanned=true,balanceAdjustment=false)))
        val span=ReportSpan(day,day)
        val single=l.rangeReport(span.copy(account=a.id),PivotAxis.Account)
        assertEquals((-85000L).toBigInteger(),single.transfers)
        assertEquals((-6000L).toBigInteger(),single.corrections)
        assertEquals(0L,single.net)
        assertEquals(0,l.rangeReport(span,PivotAxis.Payee).count)
        assertEquals(0L.toBigInteger(),l.rangeReport(span,PivotAxis.Payment).transfers)
    }

    @Test fun crossMonthPartialRefundChangesTheOriginalSplitAndExplainsCashTiming(){
        val day=book.asOf
        val a=book.accounts.first()
        val c=book.categories.filterNot{it.protected}
        val purchase=Entry("buy",day.minusMonths(1),a,c.first(),"",-9000,"cash",null,splits=listOf(SplitAllocation(c[1],4000)))
        val credit=Entry("return",day,a,c.first(),"",1500,"cash",null)
        val l=book.copy(entries=listOf(purchase,credit),refunds=listOf(RefundShare("return","buy",1500,c[1].id)))
        val original=l.rangeReport(ReportSpan(purchase.date,purchase.date),PivotAxis.Category)
        assertEquals(2500L,original.rows.single{it.key==c[1].id}.expense)
        assertEquals((-1500L).toBigInteger(),original.timing)
        assertEquals(1500L.toBigInteger(),l.rangeReport(ReportSpan(day,day),PivotAxis.Account).timing)
        assertEquals(0L.toBigInteger(),l.rangeReport(ReportSpan(purchase.date,day),PivotAxis.Payment).timing)
    }

    @Test fun dateValidationDoesNotWidenTheScope(){
        val d=LocalDate.of(2024,2,29)
        val r=ReportSpan(d,d.plusDays(1))
        assertEquals(2L,r.days)
        assertEquals(ReportSpan(d.minusDays(2),d.minusDays(1)),r.prior())
        assertNull(ReportSpan(LocalDate.of(1,1,1),d).prior())
        for(invalid in listOf("2024-02-30","2023-02-29","0000-01-01","","2026-1-01","2026-01-01x"))
            assertNull(parseReportSpan(invalid,book.asOf.toString(),null,book))
        assertNull(parseReportSpan(d.toString(),book.asOf.plusDays(1).toString(),null,book))
        assertNull(parseReportSpan(d.toString(),d.toString(),"missing",book))
        assertNull(parseReportSpan(d.plusDays(1).toString(),d.toString(),null,book))
        assertThrows(IllegalArgumentException::class.java){r.copy(account="a").filterBy(PivotAxis.Account,"b")}
    }

    @Test fun scopedExportRoundTripsThroughTheThreeDocumentWriters(){
        val row=book.entries.first{it.isCashFlow}
        val span=ReportSpan(row.date,row.date,row.account.id)
        val report=book.rangeReport(span,PivotAxis.Category)
        val bundle=book.exportBundle(ExportSpec(groups=setOf(ExportGroup.Transactions),
            journal=JournalQuery("",span.filter(),YearMonth.from(row.date))))
        assertEquals(listOf("summary","journal"),bundle.tables.map{it.name})
        assertEquals(report.net,bundle.tables.first().rows.single().last())
        assertEquals(report.count,bundle.tables.last().rows.size)
        for(format in ExportFormat.entries){
            val stream=ByteArrayOutputStream()
            assertEquals(ExportStatus.Saved,verifiedExport(bundle,format,{stream},{stream.toByteArray().inputStream()}))
            assertTrue(stream.size()>0)
        }
    }

    @Test fun budgetLayoutChangesOrderGroupsAndAmountsInOneEncryptedCommit(){
        val plan=book.catalog.budget!!
        val source=plan.lines.first{it.movable(book.budgetNet(it,plan))>100}
        val target=plan.lines.first{it!=source}
        val group=BudgetGroup("food","Meals",0)
        val next=plan.withGroups(plan.groups.reversed()+group).placeLine(source.id,group.id)
            .placeLine(target.id,group.id).placeLine(target.id,group.id,-1)
            .reallocate(source.id,target.id,100,book.budgetNet(source,plan))
        val changed=reopen(book.changeBudget(BudgetChange.Layout(plan,next)))
        assertEquals(book.entries,changed.entries)
        assertEquals(book.balances,changed.balances)
        assertEquals(next,changed.catalog.budget)
        assertEquals(listOf(target.id,source.id),next.lines.filter{it.groupId==group.id}.map{it.id})
        assertEquals(plan.lines.sumOf{it.assigned},next.lines.sumOf{it.assigned})
        assertEquals(source.assigned-100,next.lines.single{it.id==source.id}.assigned)
        assertEquals(target.assigned+100,next.lines.single{it.id==target.id}.assigned)
        val drop=next.withGroups(next.groups.dropLast(1))
        assertEquals(2,drop.lines.count{it.groupId==null})
        assertEquals(next.lines.map{it.id},drop.lines.map{it.id})
        assertEquals(next.lines.map{it.assigned},drop.lines.map{it.assigned})
    }

    @Test fun rejectedBudgetMovesCannotChangeTransactionsOrCreateMoney(){
        val p=book.catalog.budget!!
        val a=p.lines.first()
        val b=p.lines.last()
        val original=book.balances
        fun reject(action:()->Unit){assertTrue(runCatching(action).isFailure)}
        reject{p.reallocate(a.id,b.id,1,-a.assigned)}
        reject{p.reallocate(a.id,a.id,1,0)}
        reject{p.reallocate(a.id,b.id,-1,0)}
        reject{p.reallocate(a.id,b.id,a.assigned+1,1000)}
        reject{p.withGroups(p.groups+p.groups.first().copy(id="another"))}
        reject{p.placeLine(a.id,"none")}
        reject{book.changeBudget(BudgetChange.Layout(p.copy(),p.copy(lines=p.lines.reversed())))}
        for(forged in listOf(a.copy(assigned=a.assigned+1),a.copy(name="edited"),a.copy(groupId="missing"),b)){
            reject{book.changeBudget(BudgetChange.Layout(p,p.copy(lines=listOf(forged)+p.lines.drop(1))))}
        }
        assertEquals(original,book.balances)
    }
}
