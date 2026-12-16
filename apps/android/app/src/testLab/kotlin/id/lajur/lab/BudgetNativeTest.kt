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
}
