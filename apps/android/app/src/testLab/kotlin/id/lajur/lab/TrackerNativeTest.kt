package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class TrackerNativeTest {
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun save(id:String,category:Set<String>,tags:Set<String> = emptySet(),create:Boolean=true,cleanup:Boolean=true)=
        TrackerChange.Save(id,id,ledger.asOf.minusYears(1),null,500000,"#4384ce",TrackerKind.Spending,true,cleanup,category,tags,create)
    private fun Ledger.find(id:String)=catalog.trackers.single{it.id==id}
    @Test fun fixtureLinkedTrackerRowsMatchWebRuleProjection(){
        ledger.catalog.trackers.forEach{t->
            assertEquals(t.ruleLinks,ledger.trackerRuleMatches(t))
            assertEquals(t.ruleLinks,ledger.trackerRows(t).map{it.id}.toSet())
            assertEquals(-ledger.netForCategories(t.categoryIds,t.start!!,t.end!!),ledger.trackerValue(t))
        }
    }
    @Test fun rulesLinkWholeSplitRowOnceAndRespectManualRejection(){
        val selected=ledger.entries.first{it.isCashFlow&&kotlin.math.abs(it.signed)>1000}
        val splitCategory=ledger.categories.first{!it.protected&&it.id!=selected.category.id}
        val tag=ledger.catalog.tags.first().id
        val row=selected.copy(splits=listOf(SplitAllocation(splitCategory,1000)),tagIds=setOf(tag))
        val base=ledger.copy(entries=ledger.entries.map{if(it.id==row.id)row else it},catalog=ledger.catalog.copy(trackers=emptyList()))
        val l=base.changeTracker(save("x",setOf(splitCategory.id),setOf(tag)))
        val t=l.find("x")
        assertEquals(1,l.trackerRows(t).count{it.id==row.id})
        assertTrue(row.id in t.ruleLinks)
        val expected=l.trackerRows(t).sumOf{it.signed}
        assertEquals(-expected,l.trackerValue(t))
        val removed=l.changeTracker(TrackerChange.Unlink("x",setOf(row.id)))
        assertFalse(row.id in removed.find("x").ruleLinks)
        assertTrue(row.id in removed.find("x").rejected)
        assertFalse(row.id in removed.reconcileTrackers().find("x").ruleLinks)
        val attached=removed.changeTracker(TrackerChange.Link("x",setOf(row.id)))
        assertTrue(row.id in attached.find("x").manualLinks)
        assertFalse(row.id in attached.find("x").rejected)
        assertEquals(base.balances,attached.balances)
    }
    @Test fun cleanupOnlyRemovesRuleLinksAndTrashRestoresExistingMembership(){
        val category=ledger.categories.first{!it.protected && ledger.entries.any{e->e.isCashFlow&&e.category.id==it.id}}
        val other=ledger.categories.first{!it.protected&&it.id!=category.id}
        val l=ledger.changeTracker(save("x",setOf(category.id)))
        val t=l.find("x")
        val selected=l.trackerRows(t).first()
        val held=l.changeTracker(TrackerChange.Link("x",setOf(selected.id)))
        val changed=held.changeTracker(save("x",setOf(other.id),create=false))
        assertTrue(selected.id in changed.find("x").manualLinks)
        assertFalse(selected.id in changed.find("x").ruleLinks)
        val trash=changed.trash(selected.id)
        assertFalse(trash.trackerRows(trash.find("x")).any{it.id==selected.id})
        val restored=trash.restore(trash.deleted.last())
        assertTrue(restored.trackerRows(restored.find("x")).any{it.id==selected.id})
        val frozen=l.changeTracker(save("x",setOf(other.id),create=false,cleanup=false))
        assertTrue(frozen.find("x").ruleLinks.containsAll(t.ruleLinks))
        assertEquals(l.balances,restored.balances)
    }
    @Test fun trackerArchiveAndDuplicateDoNotModifyLedger(){
        val t=ledger.catalog.trackers.first()
        val archived=ledger.changeTracker(TrackerChange.Status(t.id,TrackerStatus.Archived))
        assertEquals(t.ruleLinks,archived.find(t.id).ruleLinks)
        val duplicate=archived.changeTracker(TrackerChange.Duplicate(t.id,"copy"))
        val copied=duplicate.find("copy")
        assertNull(copied.start);assertNull(copied.end)
        assertEquals(TrackerStatus.Active,copied.status)
        assertTrue(copied.manualLinks.isEmpty())
        val deleted=duplicate.changeTracker(TrackerChange.Delete("copy"))
        assertEquals(ledger.entries,deleted.entries)
        assertEquals(ledger.balances,deleted.balances)
    }
}
