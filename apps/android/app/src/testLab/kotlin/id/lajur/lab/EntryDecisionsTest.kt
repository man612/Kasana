package id.lajur.lab

import org.junit.Test
import org.junit.Assert.*
import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import java.math.BigInteger

class EntryDecisionsTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun reopen(session:Session):Session{
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(session.committedBook()!!,key),key).session()
    }

    private val a get()=book.activeManual().first()
    private val b get()=book.activeManual().last()
    private val c get()=book.categories.first{!it.protected}
    private fun row(id:String,amount:Long)=Entry(id,book.asOf,a,c,"Tea",amount,"cash",null,importedForAutomation=true)
    private val clean get()=book.copy(entries=listOf(row("out",-300),row("in",300).copy(account=b)),planned=emptyList(),
        catalog=book.catalog.copy(groups=emptyList(),automations=emptyList()))
    private fun rule(id:String,note:String)=AutoRule(id,id,conditions=listOf(AutoCondition(text="tea")),
        actions=listOf(AutoAction(AutoActionKind.Note,note=note)))

    @Test fun journalSelectionShowsOpposingAccountsEvenIfNetIsZero(){
        val totals=clean.selectionTotals(clean.entries)
        assertEquals(300.toBigInteger(),totals.getValue(a).second)
        assertEquals(300.toBigInteger(),totals.getValue(b).first)
        assertEquals(BigInteger.ZERO,totals.values.sumOf{it.first-it.second})
    }
    @Test fun binPreviewUsesBothSidesAndRejectsStaleBatch(){
        val linked=clean.linkTransfer("out","in")
        val trash=linked.trash("out")
        val batch=trash.deleted.last()
        val impact=trash.restoreImpact(batch)!!
        assertEquals(2,impact.size)
        for((key,pair) in impact)assertEquals(linked.balances.getValue(key),pair.second)
        assertNull(trash.restoreImpact(batch.copy()))
        assertTrue(trash.entries.isEmpty())
    }
    @Test fun groupSymbolSurvivesRenameAndDoesNotRewriteMembers(){
        val initial=book.copy(catalog=book.catalog.copy(groups=emptyList()))
        val ids=initial.entries.filter{it.isCashFlow}.take(2).map{it.id}.toSet()
        val created=initial.changeGroup(GroupChange.Create("new","Trip","",null,ids,GroupSymbol.Trip))
        val renamed=created.changeGroup(GroupChange.Edit("new","Train","",null))
        val result=reopen(Session(ledger=renamed)).ledger!!.catalog.groups.single()
        assertEquals(GroupSymbol.Trip,result.symbol)
        assertEquals(ids,result.transactionIds)
    }
    @Test fun transferScopeChecksBothDirectionsAndDoesNotLinkWithoutApproval(){
        val ledger=clean
        assertEquals("out",ledger.transferCandidates(a.id,b.id).single().outgoing.id)
        assertTrue(ledger.transferCandidates(b.id,a.id).isEmpty())
        assertTrue(runCatching{ledger.transferCandidates(a.id,a.id)}.isFailure)
        assertTrue(ledger.entries.all{it.transfer==null})
    }
    @Test fun reconcilePreviewEqualsAppliedBalancesAndRetainsWholeIdr(){
        val l=clean.copy(entries=listOf(row("one",-300),row("two",-300)))
        val delta=l.reconciliationImpact(listOf(l.entries.last())).getValue(a)
        assertEquals(300.toBigInteger(),delta.first)
        val changed=l.reconcileRows(setOf("one","two"),"one","event")
        assertEquals(changed.balances.getValue(a).toBigInteger(),delta.second)
        assertEquals(l.balances,changed.restoreReconcile("event").balances)
    }
    @Test fun rulePriorityAllowsNoopToFallThroughAndTracksPreemption(){
        val l=clean.saveRule(rule("skip","Tea")).saveRule(rule("first","Coffee")).saveRule(rule("last","Cafe"))
        val result=l.ruleReach()
        assertEquals(listOf(0,2,0),result.map{it.first})
        assertEquals(listOf(0,0,2),result.map{it.shadowed})
        assertTrue(l.applyLiveRules(setOf("in","out")).entries.all{it.note=="Coffee"})
        assertTrue(l.entries.all{it.note=="Tea"})
    }
    @Test fun starterScopesExactImportAndWillNotBroadenCommaKeywords(){
        val l=clean
        val first=l.entries.first()
        val starter=l.ruleStarter(first)!!
        assertTrue(l.matchesRule(first,starter))
        assertFalse(l.matchesRule(l.entries.last(),starter))
        val altered=first.copy(note="Tea, Cake")
        assertNull(l.copy(entries=listOf(altered)).ruleStarter(altered))
        assertTrue(l.catalog.automations.isEmpty())
    }
    @Test fun revisionReportsGainedLostAndRevisedWithoutExecuting(){
        val r=rule("id","Coffee")
        val l=clean.saveRule(r)
        assertEquals(RuleDifference(0,0,2),l.ruleDifference(rule("id","Cafe")))
        assertEquals(RuleDifference(0,2,0),l.ruleDifference(r.copy(enabled=false)))
        assertEquals(RuleDifference(2,0,0),l.saveRule(r.copy(enabled=false)).ruleDifference(r))
        assertEquals(clean.entries,l.entries)
    }


    @Test fun importDraftsRespectAccountScopeRemoveDuplicatesAndStopAfterTen(){
        val repeated=List(30){row("same"+it,-10)}
        val extras=List(14){row("other"+it,-10).copy(note="Tea "+it)}
        val l=clean.copy(entries=repeated+clean.entries+extras)
        val drafts=l.importDrafts()
        assertEquals(10,drafts.size)
        assertEquals(listOf(a.id,b.id),drafts.take(2).map{it.conditions.last().ids.single()})
        assertEquals(10,drafts.map{it.conditions}.distinct().size)
        assertNull(l.ruleStarter(row("absent",-10)))
    }

}
