package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BudgetNativeTest {
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun Ledger.plan()=requireNotNull(catalog.budget)
    private fun category(id:String,parent:String?=null)=CategoryChange.Save(id,id,"#4384ce","food-20-filled",parent,emptySet(),false,true)

    @Test fun originalGroupsAndProjectionMatchTheFixture(){
        val plan=ledger.plan()
        assertEquals(8,plan.lines.size)
        assertEquals(2,plan.groups.size)
        assertEquals("00000000-0000-4000-8000-000000000800",plan.id)
        assertEquals(5850000L,plan.lines.sumOf{it.assigned})
        assertTrue(plan.lines.all{line->plan.groups.any{it.id==line.groupId}})
        plan.lines.forEach{line->
            val expected=ledger.entries.filter{it.isCashFlow&&it.date>=plan.start&&it.date<plan.end&&it.category.id in line.categoryIds}.sumOf{it.signed}
            assertEquals(expected,ledger.budgetNet(line,plan))
        }
    }
    @Test fun addEditAssignZeroRenameDeleteNeverTouchCash(){
        val base=ledger.changeCategory(category("new"))
        val group=base.plan().groups.first()
        val created=base.changeBudget(BudgetChange.SaveLine("extra","Extra",setOf("new"),group.id,true))
        assertEquals(0L,created.plan().lines.last().assigned)
        val assigned=created.changeBudget(BudgetChange.Assign("extra",450000))
        assertEquals(450000L,assigned.plan().lines.last().assigned)
        val changed=assigned.changeBudget(BudgetChange.SaveLine("extra","New name",setOf("new"),null,false))
        assertEquals(450000L,changed.plan().lines.last().assigned)
        assertNull(changed.plan().lines.last().groupId)
        val reset=changed.changeBudget(BudgetChange.Assign("extra",0))
        assertEquals(0L,reset.plan().lines.last().assigned)
        assertThrows(BudgetFailure::class.java){reset.changeBudget(BudgetChange.Assign("extra",-1))}
        val renamed=reset.changeBudget(BudgetChange.Rename("Anggaran baru"))
        val deleted=renamed.changeBudget(BudgetChange.DeleteLine("extra"))
        assertEquals("Anggaran baru",deleted.plan().name)
        assertEquals(base.plan().lines,deleted.plan().lines)
        assertEquals(base.entries,deleted.entries)
        assertEquals(base.planned,deleted.planned)
        assertEquals(base.balances,deleted.balances)
    }
    @Test fun separateLinesCannotTakeSameCategoryOrOverlappingBranch(){
        val l=ledger.changeCategory(category("root")).changeCategory(category("child","root"))
        val created=l.changeBudget(BudgetChange.SaveLine("r","Root",setOf("root","child"),null,true))
        assertEquals(setOf("root"),created.plan().lines.last().categoryIds)
        assertThrows(BudgetFailure::class.java){created.changeBudget(BudgetChange.SaveLine("childline","Child",setOf("child"),null,true))}
        val child=l.changeBudget(BudgetChange.SaveLine("c","Child",setOf("child"),null,true))
        assertThrows(BudgetFailure::class.java){child.changeBudget(BudgetChange.SaveLine("rootline","Root",setOf("root"),null,true))}
        val existing=ledger.plan().lines.first()
        assertThrows(BudgetFailure::class.java){ledger.changeBudget(BudgetChange.SaveLine("copy","Copy",existing.categoryIds,null,true))}
    }
    @Test fun splitDetailsUseOnlyAllocatedAmountsAndExcludeTransfers(){
        val a=ledger.plan().lines.first()
        val b=ledger.plan().lines[1]
        val ca=ledger.categories.single{it.id in a.categoryIds}
        val cb=ledger.categories.single{it.id in b.categoryIds}
        val row=ledger.entries.first{it.isCashFlow&&it.signed < -1000 && it.date>=ledger.plan().start}
        val split=row.copy(category=ca,splits=listOf(SplitAllocation(cb,1000)))
        val modified=ledger.copy(entries=ledger.entries.map{if(it.id==row.id)split else it})
        val plan=modified.plan()
        val aa=modified.budgetAllocations(a,plan).single{it.first.id==row.id}.second
        val bb=modified.budgetAllocations(b,plan).single{it.first.id==row.id}.second
        assertEquals(-1000L,bb)
        assertEquals(row.signed,aa+bb)
        assertTrue(plan.lines.flatMap{modified.budgetAllocations(it,plan).map{r->r.first}.toList()}.all{it.isCashFlow})
    }

    @Test fun paceUsesSplitSharesAndDoesNotAdvanceFutureIncomeOrCountTransfers(){
        val first=ledger.categories.first{!it.protected}
        val second=ledger.categories.first{!it.protected && it.id!=first.id}
        val a=BudgetLine("a","A",setOf(first.id),10000L)
        val b=BudgetLine("b","B",setOf(second.id),20000L)
        val base=initialBudget(java.time.YearMonth.from(ledger.asOf)).copy(lines=listOf(a,b))
        val row=ledger.planned.first().copy(id="split",category=first,date=ledger.asOf,signed=-9000,
            transfer=null,isPlanned=true,splits=listOf(SplitAllocation(second,3000)))
        val inflow=row.copy(id="in",signed=15000,date=base.end.minusDays(1),splits=emptyList())
        val book=ledger.copy(planned=listOf(inflow,row,row.copy(id="outside",date=base.end),
            row.copy(id="previous",date=base.start.minusDays(1)),row.copy(id="transfer",transfer="pair",splits=emptyList())))
        val one=book.budgetOutlook(base,a,a.assigned,-1000)
        val two=book.budgetOutlook(base,b,b.assigned,0)
        val all=book.budgetOutlook(base,null,a.assigned+b.assigned,-1000)
        assertEquals(6000.toBigInteger(),one.outgoing)
        assertEquals(3000.toBigInteger(),two.outgoing)
        assertEquals(15000.toBigInteger(),one.incoming)
        assertEquals(18000.toBigInteger(),one.balance)
        assertEquals(3000.toBigInteger()/one.daysIncludingToday.toBigInteger(),one.daily)
        assertEquals(one.balance+two.balance,all.balance)
        assertEquals(listOf("split","in"),all.scheduled.map{it.first.id})
        assertEquals(ledger.asOf.dayOfMonth.toLong(),one.elapsed)
        assertEquals(one.days+1,one.elapsed+one.daysIncludingToday)
        assertNull(book.copy(asOf=base.end).budgetOutlook(base,null,0,0).daily)
        assertEquals(ledger.balances,book.balances)
    }

    @Test fun postingAnOverdueExpenseUsesTheReserveExactlyOnce(){
        val period=initialBudget(java.time.YearMonth.from(ledger.asOf))
        val category=ledger.categories.first{!it.protected}
        val line=BudgetLine("line","Test",setOf(category.id),8000L)
        val plan=period.copy(lines=listOf(line))
        val pending=ledger.planned.first().copy(id="forecast",category=category,date=period.start,
            signed=-9000,isPlanned=true,splits=emptyList(),transfer=null)
        val today=period.end.minusDays(1)
        val base=ledger.copy(asOf=today,planned=listOf(pending))
        val before=base.budgetOutlook(plan,line,line.assigned,0)
        assertEquals(1L,before.daysIncludingToday)
        assertEquals((-1000).toBigInteger(),before.balance)
        assertEquals(0.toBigInteger(),before.daily)
        val posted=pending.copy(isPlanned=false)
        val updated=base.copy(planned=emptyList(),entries=base.entries+posted)
        val amount=updated.budgetAllocations(line,plan).single{it.first.id==posted.id}.second
        val after=updated.budgetOutlook(plan,line,line.assigned,amount)
        assertTrue(after.scheduled.isEmpty())
        assertEquals(before.balance,after.balance)
        assertEquals(before.daily,after.daily)
        assertEquals(9000.toBigInteger(),after.spent)
        val future=base.copy(asOf=period.start.minusDays(1)).budgetOutlook(plan,null,0,0)
        assertEquals(0L,future.elapsed)
        assertEquals(future.days,future.daysIncludingToday)
    }
}
