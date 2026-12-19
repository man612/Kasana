package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class JournalQueryTest {
    private val book by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private fun Ledger.filtered(filter:JournalFilter,text:String="") =
        journalResult(JournalQuery(text,filter,months.first().month))

    @Test fun everyPivotGroupMatchesTheJournalAcrossAllPeriodsAndAxes() {
        for(month in book.months) {
            for(axis in PivotAxis.entries) for(line in book.pivot(month,axis)) {
                val result=book.journalResult(JournalQuery("",pivotFilter(axis,line.key),month.month))
                assertEquals(line.income,result.income)
                assertEquals(line.expense,result.expense)
                assertEquals(line.count,result.count)
            }
        }
    }

    @Test fun splitRefundCountsOnlyTheSelectedShareAndNeverChangesTheReceipt() {
        val row=book.entries.first { it.refundable() && it.signed < -1000L && it.date.month!=book.asOf.month }
        val credit=book.entries.first { it.refundable() && it.signed>1000 && it.date.month==book.asOf.month }
        val cat=book.categories.first { !it.protected && it!=row.category }
        val original=row.copy(splits=listOf(SplitAllocation(cat,1000,"portionXYZ")))
        val changed=book.copy(entries=book.entries.map { if(it==row) original else it })
            .changeRefund(RefundShare(credit.id,row.id,650,cat.id),false)
        val filter=JournalFilter(kind=Kind.Expense,categoryId=cat.id,cashOnly=true)
        val result=changed.filtered(filter,"portionXYZ")
        assertEquals(350L,result.expense)
        assertEquals(original,result.groups.values.flatten().single())
        assertEquals(-350L,result.contributions[row.id])
        val only=changed.filtered(JournalFilter(refundsOnly=true))
        assertEquals(setOf(row.id,credit.id),only.contributions.keys)
        assertEquals(row.signed+credit.signed,only.net)
        val allSplit=original.copy(splits=listOf(SplitAllocation(cat,-row.signed)))
        assertFalse(filter.copy(categoryId=row.category.id).accepts(allSplit,book.months.first().month))
    }

    @Test fun rangesAndMetadataSearchIntersectAndDoNotIncludePlannedRows() {
        val e=book.entries.first { it.isCashFlow && it.signed<0 }
        val test=book.copy(entries=book.entries.map { if(it==e) e.copy(reference="uniqueABC") else it })
        val f=JournalFilter(from=e.date,until=e.date,minimum=-e.signed,maximum=-e.signed,payment=e.payment)
        assertEquals(setOf(e.id),test.filtered(f,"uniqueabc").contributions.keys)
        assertEquals(0,test.filtered(f.copy(minimum=null,maximum=-e.signed-1),"uniqueabc").count)
        assertTrue(e.id in test.filtered(f,"Rp"+(-e.signed)).contributions)
        assertFalse(f.copy(from=e.date.plusDays(1)).valid)
        assertFalse(f.copy(minimum=-e.signed+1).valid)
        assertTrue(test.filtered(JournalFilter()).groups.values.flatten().none { it.isPlanned })
        assertEquals(book.entries.size,test.filtered(JournalFilter()).count)
    }

    @Test fun scopedExportExcludesUnrelatedTablesAndNeverFallsBackToFullExport() {
        val q=JournalQuery("",JournalFilter(kind=Kind.Expense,monthOnly=true),book.months.first().month)
        val spec=ExportSpec(groups=setOf(ExportGroup.Transactions),journal=q)
        val result=book.journalResult(q)
        val tables=book.exportBundle(spec).tables
        assertEquals(listOf("summary","journal"),tables.map { it.name })
        assertEquals(result.count,tables.last().rows.size)
        assertEquals(result.net,tables.last().rows.sumOf { it[7] as Long })
        assertFalse(spec.copy(groups=ExportGroup.entries.toSet()).valid(book))
        for(src in listOf(JournalSource.Import("?"),JournalSource.Tracker("?"),JournalSource.Budget("?"))) {
            val missing=q.copy(filters=JournalFilter(source=src))
            assertEquals(0,book.journalResult(missing).count)
            assertTrue(runCatching { book.exportBundle(spec.copy(journal=missing)) }.isFailure)
        }
    }

    @Test fun everyBudgetAndTrackerUsesItsOwnRecognitionRules() {
        val plan=requireNotNull(book.catalog.budget)
        assertTrue(plan.lines.isNotEmpty())
        for(line in plan.lines) {
            val visible=book.filtered(JournalFilter(source=JournalSource.Budget(line.id)))
            assertEquals(book.budgetAllocations(line,plan).associate { it.first.id to it.second },visible.contributions)
        }
        for(t in book.catalog.trackers) {
            val visible=book.filtered(JournalFilter(source=JournalSource.Tracker(t.id)))
            assertEquals(book.trackerActualNet(t),visible.net)
        }
    }
    @Test fun scopedTrackerLineMatchesLinkedRefundsAndPreservesOriginalExportAmounts(){
        val original=book.entries.first{it.signed< -1200 && book.optimizationEligible(it)}
        val other=book.categories.first{!it.protected && it!=original.category}
        val t=book.catalog.trackers.first().copy(kind=TrackerKind.Spending,rulesEnabled=false,
            ruleLinks=emptySet(),manualLinks=setOf("buy","refund","later"),
            lines=listOf(TrackerLine("meals","Meals",null,setOf(other.id))))
        val row=original.copy(id="buy",date=book.asOf,signed=-12500,splits=listOf(SplitAllocation(other,4000)))
        val credit=original.copy(id="refund",date=book.asOf,signed=1000)
        val l=book.copy(entries=listOf(row,credit),planned=listOf(row.copy(id="later",isPlanned=true)),
            catalog=book.catalog.copy(trackers=listOf(t)),refunds=listOf(RefundShare("refund","buy",1000,other.id)))
        val ref=JournalSource.Line(t.id,"meals")
        val f=JournalFilter(source=ref,cashOnly=true)
        assertEquals(mapOf("buy" to -3000L),l.filtered(f).contributions)
        assertEquals(8500L,l.filtered(f.copy(source=ref.copy(line=null))).expense)
        assertEquals(3000L,l.lineTotals(t)["meals"])
        assertEquals(0,l.filtered(f.copy(source=ref.copy(line="missing"))).count)
        assertEquals(0,l.filtered(f.copy(source=ref.copy(tracker="missing"))).count)
        assertFalse(f.copy(categoryId=other.id).valid)
        val spec=ExportSpec(groups=setOf(ExportGroup.Transactions),journal=JournalQuery("",f,l.months.first().month))
        val exported=l.exportBundle(spec).tables.last().rows.single()
        assertEquals(-12500L,exported[6])
        assertEquals(-3000L,exported[7])
        assertTrue(runCatching{JournalView("Temporary",f)}.isFailure)
    }

    @Test fun recordDetailsCanBeSavedAndIntersectDateTextAndAccountFilters(){
        val source=book.entries.first{book.optimizationEligible(it) && it.signed< -1000L}
        val other=book.categories.first{!it.protected && it!=source.category}
        val a=source.copy(id="a",note="",reference="ABC",tagIds=emptySet(),url=null,splits=listOf(SplitAllocation(other,100)))
        val b=source.copy(id="b",note="Example",reference=null,tagIds=setOf("label"),url="https://example.invalid",
            csvOrigin=CsvOrigin(source.account.id,source.date,source.signed,"Example"))
        val c=source.copy(id="c",balanceAdjustment=true,note="Correction",reference=null,tagIds=setOf("label"),url=null)
        val l=book.copy(entries=listOf(a,b,c),refunds=emptyList())
        val mapping=mapOf(RecordDetail.Split to "a",RecordDetail.NoTags to "a",RecordDetail.NoNote to "a",
            RecordDetail.Reference to "a",RecordDetail.Link to "b",RecordDetail.Imported to "b",RecordDetail.Correction to "c")
        val views=mapping.keys.map{JournalView(it.name,JournalFilter(detail=it,accountId=source.account.id,from=source.date))}
        val local=Session(ledger=l,journalViews=views).committedBook()!!
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val reopened=BookCodec.open(BookCodec.seal(local,key),key).session()
        assertEquals(views,reopened.journalViews)
        for(view in reopened.journalViews){
            assertEquals(setOf(mapping.getValue(view.criteria.detail!!)),reopened.ledger!!.filtered(view.criteria).contributions.keys)
            assertEquals(0,l.filtered(view.criteria.copy(from=source.date.plusDays(1))).count)
            assertEquals(0,l.filtered(view.criteria,"NotInEitherNote").count)
        }
        assertEquals(0L,l.filtered(JournalFilter(detail=RecordDetail.Correction)).net)
    }

    @Test fun loanTransfersAreNeutralAndBillFilterFollowsReopening(){
        val a=book.manualAccounts().first()
        val c=book.categories.first{!it.protected}
        val b=Bill("bill","Bill",book.asOf,1000,BillType.Bill,BillFrequency.Monthly,Kind.Expense,true,book.asOf,null,1,a.id,c.id)
        val row=Entry("expense",book.asOf,a,c,"Service",-1000,"cash",null)
        val l=book.copy(entries=listOf(row),bills=listOf(b),refunds=emptyList())
            .changeBill(BillChange.Match(b.id,book.asOf,row.id))
            .changeLoan(LoanChange.Save("debt","Test",LoanKind.Other,20000,20000,0.0,12,book.asOf,null,null,1,"","",true))
            .changeLoan(LoanChange.Pay("debt",a.id,1000,"installment"))
        val filter=JournalFilter(detail=RecordDetail.Bill)
        assertEquals(setOf(row.id),l.filtered(filter).contributions.keys)
        val loan=l.filtered(JournalFilter(detail=RecordDetail.Loan))
        assertEquals(2,loan.count)
        assertEquals(0L,loan.net)
        val undone=l.changeBill(BillChange.Reopen(b.id,l.bills.single().periods.single()))
        assertEquals(0,undone.filtered(filter).count)
        assertEquals(l.balances,undone.balances)
    }

    @Test fun savedViewRenameReorderAndReplaceRejectStaleOrUnavailableValues(){
        val first=JournalView("Bill",JournalFilter(detail=RecordDetail.Bill))
        val second=JournalView("Split",JournalFilter(detail=RecordDetail.Split))
        val s=Session(ledger=book,panel=Panel.Filters,journalViews=listOf(first,second))
        val renamed=s.reviseView(book,1,second,"  Split items ")
        val item=renamed.journalViews.last()
        assertEquals("Split items",item.name)
        assertEquals(second.criteria,item.criteria)
        assertSame(s,s.reviseView(book,1,second,"BILL"))
        assertSame(s,s.reviseView(book,1,second,""))
        assertSame(s,s.reviseView(book.copy(),1,second,"Renamed"))
        assertSame(s,s.reviseView(book,1,second,"New",JournalFilter(accountId="not-an-account")))
        assertSame(s,s.reviseView(book,1,second,"New",JournalFilter(source=JournalSource.Tracker("temporary"))))
        val moved=renamed.reviseView(book,1,item,item.name,first=true)
        assertSame(moved,moved.reviseView(book,1,item,"Stale"))
        val criteria=JournalFilter(detail=RecordDetail.NoTags,window=JournalWindow.Quarter)
        val updated=moved.reviseView(book,0,item,item.name,criteria)
        assertEquals(listOf(JournalView(item.name,criteria),first),updated.committedBook()!!.session().journalViews)
        assertSame(book,updated.ledger)
        assertFalse(updated.filters.active)
    }
}
