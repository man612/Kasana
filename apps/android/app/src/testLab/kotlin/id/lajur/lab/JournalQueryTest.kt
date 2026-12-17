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
}
