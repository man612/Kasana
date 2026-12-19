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

    @Test fun timeGroupsFiltersAndArchiveUseInclusiveBookDay(){
        val today=ledger.asOf
        val t=ledger.catalog.trackers.first().copy(start=null,end=null,name="July",status=TrackerStatus.Active,rulesEnabled=true)
        val old=listOf(5L,2L,4L,1L,3L).map{t.copy(id="old-$it",end=today.minusDays(it))}
        val rows=old+listOf(t.copy(id="manual",rulesEnabled=false),t.copy(id="future",start=today.plusDays(1)),
            t.copy(id="today",start=today,end=today),t.copy(id="saved",end=today.minusDays(99),status=TrackerStatus.Archived))
        val book=ledger.copy(catalog=ledger.catalog.copy(trackers=rows))
        fun groups(mode:TrackerMode,all:Boolean=false)=book.trackerSections(" JUL ",mode,all,all)
        val list=groups(TrackerMode.All)
        assertEquals(TrackerPeriod.entries.toList(),list.map{it.period})
        assertEquals(5,list[3].total)
        assertEquals(listOf("today","future","manual","old-1","old-2","old-3"),list.flatMap{it.rows}.map{it.id})
        assertEquals(listOf("manual"),groups(TrackerMode.Manual,true).flatMap{it.rows}.map{it.id})
        assertEquals(listOf("today","future","old-1","old-2","old-3","old-4","old-5","saved"),
            groups(TrackerMode.Automatic,true).flatMap{it.rows}.map{it.id})
        assertTrue(book.trackerSections("other",TrackerMode.All,true,true).isEmpty())
        assertEquals(TrackerPeriod.Active,t.copy(start=today).periodOn(today))
        assertFalse(rows.last().suggestArchive(today))
    }

    @Test fun endPromptIsOptOutAtThirtyDaysAndNeverArchivesOrChangesValue(){
        val t=ledger.catalog.trackers.first().copy(start=null,end=ledger.asOf.minusDays(30),status=TrackerStatus.Active)
        assertFalse(t.suggestArchive(ledger.asOf.minusDays(1)))
        assertTrue(t.suggestArchive(ledger.asOf))
        val initial=ledger.copy(catalog=ledger.catalog.copy(trackers=listOf(t)))
        val dismiss=TrackerChange.DismissArchive(t.id)
        val next=initial.changeTracker(dismiss)
        assertEquals(t.copy(archivePromptDismissed=true),next.find(t.id))
        assertFalse(next.find(t.id).suggestArchive(ledger.asOf))
        assertEquals(initial.trackerValue(t),next.trackerValue(next.find(t.id)))
        assertTrue(runCatching{next.changeTracker(dismiss)}.isFailure)
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val reopened=BookCodec.open(BookCodec.seal(Session(ledger=next).committedBook()!!,key),key).session().ledger!!
        assertTrue(reopened.find(t.id).archivePromptDismissed)
        val reset=reopened.changeTracker(save(t.id,setOf(ledger.categories.first{!it.protected}.id),create=false))
        assertFalse(reset.find(t.id).archivePromptDismissed)
    }

    @Test fun allowAgainRechecksCurrentRulesAndRejectsMissingAndArchivedRecords(){
        val selected=ledger.entries.first{it.isCashFlow && !it.category.protected}
        val id=selected.id
        val key="exclusions"
        val start=ledger.changeTracker(save(key,setOf(selected.category.id)).copy(start=null))
        val excluded=start.changeTracker(TrackerChange.Unlink(key,setOf(id)))
        val allow=TrackerChange.AllowAgain(key,id)
        val next=excluded.changeTracker(allow)
        assertTrue(id in next.find(key).ruleLinks)
        assertFalse(id in next.find(key).manualLinks)
        assertFalse(id in next.find(key).rejected)
        assertTrue(runCatching{next.changeTracker(allow)}.isFailure)
        val manual=excluded.changeTracker(save(key,emptySet(),create=false).copy(enabled=false)).changeTracker(allow)
        assertFalse(id in manual.find(key).rejected)
        assertFalse(id in manual.find(key).ruleLinks+manual.find(key).manualLinks)
        val hidden=excluded.changeTracker(TrackerChange.Status(key,TrackerStatus.Archived))
        assertTrue(runCatching{hidden.changeTracker(allow)}.isFailure)
        assertTrue(runCatching{excluded.copy(entries=excluded.entries.filterNot{it.id==id}).changeTracker(allow)}.isFailure)
        assertEquals(start.balances,next.balances)
        assertEquals(start.entries,manual.entries)
    }
}
