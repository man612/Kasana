package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class CategoryNativeTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private fun save(id:String,parent:String?=null,tags:Set<String> = emptySet(),create:Boolean=true)=
        CategoryChange.Save(id,id,"#4384ce","food-20-filled",parent,tags,false,create)
    private fun assertIssue(issue:CategoryIssue,action:()->Unit) {
        try { action();fail("Expected "+issue.name) } catch(e:CategoryFailure){assertEquals(issue,e.issue)}
    }
    @Test fun categoryHierarchyRejectsCyclesDepthSystemParentsAndNonleafDelete() {
        val l=ledger.changeCategory(save("root")).changeCategory(save("child","root")).changeCategory(save("leaf","child"))
        assertEquals(listOf("child","root"),l.categoryAncestors("leaf"))
        assertEquals("root / child / leaf",l.categoryPath("leaf"))
        assertIssue(CategoryIssue.Hierarchy){l.changeCategory(save("fourth","leaf"))}
        assertIssue(CategoryIssue.Hierarchy){l.changeCategory(save("root","leaf",create=false))}
        val system=l.categories.first{it.protected}
        assertIssue(CategoryIssue.Hierarchy){l.changeCategory(save("invalid",system.id))}
        assertIssue(CategoryIssue.Protected){l.changeCategory(CategoryChange.Delete(system.id,null))}
        assertIssue(CategoryIssue.Hierarchy){l.changeCategory(CategoryChange.Delete("root",null))}
        val moved=l.changeCategory(save("leaf",create=false))
        assertTrue(moved.categoryAncestors("leaf").isEmpty())
        assertEquals(ledger.balances,moved.balances)
    }
    @Test fun categoryMetadataAndReplacementPreserveWholeLedgerAndSplitAmounts() {
        val l=ledger.changeCategory(save("source")).changeCategory(save("target"))
        val source=l.categories.single{it.id=="source"}
        val target=l.categories.single{it.id=="target"}
        val original=l.entries.first{it.isCashFlow && kotlin.math.abs(it.signed)>=300}
        val edited=original.copy(category=source,splits=listOf(SplitAllocation(source,100,"source"),SplitAllocation(target,200,"target")))
        val seeded=l.copy(entries=l.entries.map{if(it.id==original.id)edited else it},
            planned=l.planned.mapIndexed{i,e->if(i==0)e.copy(category=source)else e},
            deleted=listOf(DeletedBatch(listOf(edited.copy(id="deleted")),false)))
        val renamed=seeded.changeCategory(save("source",create=false).copy(name="renamed"))
        assertEquals("renamed",renamed.entries.single{it.id==edited.id}.category.name)
        assertEquals("renamed",renamed.planned.first().category.name)
        assertEquals("renamed",renamed.deleted.first().entries.first().category.name)
        assertIssue(CategoryIssue.Replacement){renamed.changeCategory(CategoryChange.Delete("source",null))}
        val replaced=renamed.changeCategory(CategoryChange.Delete("source","target"))
        val row=replaced.entries.single{it.id==edited.id}
        assertEquals(target,row.category)
        assertEquals(SplitAllocation(target,300,"target"),row.splits.single())
        assertEquals(target,replaced.planned.first().category)
        assertEquals(target,replaced.deleted.first().entries.first().category)
        assertEquals(seeded.balances,replaced.balances)
        assertEquals(seeded.months.map{it.income to it.expense},replaced.months.map{it.income to it.expense})
        assertEquals(seeded.entries.map{it.id to it.signed},replaced.entries.map{it.id to it.signed})
    }
    @Test fun categoryReplacementMergesCurrentBudgetAllocationAndRepointsTrackerWithoutDuplication() {
        val l=ledger.changeCategory(save("source")).changeCategory(save("target"))
        val plan=BudgetPlan("test",l.asOf.withDayOfMonth(1),l.asOf.plusDays(2),listOf(
            BudgetLine("a","A",setOf("source"),50000),BudgetLine("b","B",setOf("target"),150000)))
        val tracker=Tracker("x","test",l.asOf,l.asOf.plusDays(2),100000,setOf("source","target"),"#4384ce")
        val base=l.copy(catalog=l.catalog.copy(budget=plan,trackers=listOf(tracker)))
        assertIssue(CategoryIssue.Replacement){base.changeCategory(CategoryChange.Delete("source",null))}
        val after=base.changeCategory(CategoryChange.Delete("source","target"))
        assertEquals(BudgetLine("b","B",setOf("target"),200000),after.catalog.budget!!.lines.single())
        assertEquals(tracker.copy(categoryIds=setOf("target")),after.catalog.trackers.single())
        assertEquals(base.balances,after.balances)
        val defaultAfter=after.changeCategory(CategoryChange.Delete(after.defaultCategoryId,"target"))
        assertEquals("target",defaultAfter.begin().category.id)
    }
    @Test fun budgetHierarchyAttributesToNearestLineAndTrackersCountOnce() {
        val l=ledger.changeCategory(save("root")).changeCategory(save("child","root"))
        val selected=l.entries.first{it.isCashFlow && it.date.year==l.asOf.year}
        val cat=l.categories.single{it.id=="child"}
        val plan=BudgetPlan("test",selected.date,selected.date.plusDays(1),listOf(
            BudgetLine("r","Root",setOf("root"),100),BudgetLine("c","Child",setOf("child"),100)))
        val projected=l.copy(entries=l.entries.map{if(it.id==selected.id)it.copy(category=cat)else it})
        assertEquals(0L,projected.budgetNet(plan.lines.first(),plan))
        assertEquals(selected.signed,projected.budgetNet(plan.lines.last(),plan))
        assertEquals(selected.signed,projected.netForCategories(setOf("root","child"),selected.date,selected.date))
    }
    @Test fun defaultCategoryTagsOnlyRetractAutoAppliedTagsAndDeletionRemovesRule() {
        val manual=ledger.catalog.tags.first().id
        val automatic=ledger.catalog.tags.last().id
        val l=ledger.changeCategory(save("source",tags=setOf(manual,automatic))).changeCategory(save("target"))
        val source=l.categories.single{it.id=="source"}
        val target=l.categories.single{it.id=="target"}
        val d=l.begin().copy(tagIds=setOf(manual)).chooseCategory(source)
        assertEquals(setOf(manual,automatic),d.tagIds)
        assertEquals(setOf(automatic),d.autoCategoryTags)
        assertEquals(setOf(manual),d.chooseCategory(target).tagIds)
        val removable=l.catalog.tags.firstOrNull{!coreTag(it.name)}
        if(removable!=null) {
            val configured=l.changeCategory(save("source",tags=setOf(removable.id),create=false))
            val after=configured.changeMetadata(MetadataChange.DeleteTag(removable.id))
            assertTrue(after.categories.single{it.id=="source"}.defaultTagIds.isEmpty())
        }
    }
}
