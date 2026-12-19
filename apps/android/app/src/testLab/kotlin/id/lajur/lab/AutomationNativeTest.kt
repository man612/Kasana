package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AutomationNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private val table by lazy{parseCsv("date,amount,note\n2026-12-01,-8731,Kopi otomasi unik")}
    private val mapping by lazy{defaultCsvMap(table,ledger,GeneralPrefs(ledger.manualAccounts().first().id))}
    private fun rule(id:String="coffee",action:AutoAction=AutoAction(AutoActionKind.Note,note="Klasifikasi kopi",mode=AutoNoteMode.Append))=
        AutoRule(id,"Aturan kopi",conditions=listOf(AutoCondition(text="kopi otomasi")),actions=listOf(action))
    @Test fun liveFirstEffectiveRulePreservesBalanceAndDuplicateOrigin(){
        val original=ledger.saveRule(rule()).saveRule(rule("second",AutoAction(AutoActionKind.Note,note="Tidak boleh muncul")))
        val plain=ledger.importCsv(table,mapping,setOf(1),"plain").first
        val (next,batch)=original.importCsv(table,mapping,setOf(1),"auto")
        val row=next.entries.single{it.id in batch.rowIds}
        assertEquals("Kopi otomasi unik Klasifikasi kopi",row.note)
        assertEquals(1,next.rule("coffee")!!.matchCount)
        assertEquals(0,next.rule("second")!!.matchCount)
        assertEquals(plain.balances,next.balances)
        assertEquals(-8731L,row.signed)
        assertEquals(mapping.accountId,row.account.id)
        assertTrue(next.previewCsv(table,mapping).rows.single().duplicate)
        assertTrue(next.entries.filterNot{it.id in batch.rowIds}.all{e->original.entries.any{it.id==e.id&&it.note==e.note&&it.signed==e.signed}})
        assertSame(next,next.applyLiveRules(emptySet()))
    }
    @Test fun protectedCategoryFallsThroughAndOptInChangesOnlyCategory(){
        val target=ledger.categories.first{!it.protected&&it.id!=mapping.categoryId}
        val categoryRule=rule("category",AutoAction(AutoActionKind.Category,ids=setOf(target.id)))
        val base=ledger.saveRule(categoryRule).saveRule(rule())
        val locked=base.importCsv(table,mapping,setOf(1),"locked")
        val row=locked.first.entries.single{it.id in locked.second.rowIds}
        assertEquals(mapping.categoryId,row.category.id)
        assertEquals(0,locked.first.rule("category")!!.matchCount)
        assertEquals(1,locked.first.rule("coffee")!!.matchCount)
        val unlocked=base.importCsv(table,mapping.copy(allowAutoCategory=true),setOf(1),"unlocked")
        assertEquals(target.id,unlocked.first.entries.single{it.id in unlocked.second.rowIds}.category.id)
        assertEquals(locked.first.balances,unlocked.first.balances)
        assertEquals(0,unlocked.first.rule("coffee")!!.matchCount)
    }
    @Test fun historyRechecksIdsExcludesSettledAndDoesNotIncreaseLiveHits(){
        val imported=ledger.importCsv(table,mapping,setOf(1),"history")
        val base=imported.first.saveRule(rule())
        val id=imported.second.rowIds.single()
        val other=base.entries.first{it.id!=id}.id
        assertEquals(listOf(id),base.previewRule(rule(),true).matches.map{it.id})
        val result=base.applyHistory("coffee",setOf(id,other,"stale"))
        assertEquals(1,result.applied);assertEquals(2,result.skipped)
        assertEquals(base.balances,result.ledger.balances)
        assertEquals(0,result.ledger.rule("coffee")!!.matchCount)
        assertEquals(emptyList<Entry>(),result.ledger.previewRule(rule(),true).matches)
        assertEquals(1,result.ledger.previewRule(rule(),true).settled)
        assertEquals(0,result.ledger.applyHistory("coffee",setOf(id)).applied)
    }
    @Test fun groupedConditionsAndEligibilityAreConservative(){
        val imported=ledger.importCsv(table,mapping,setOf(1),"conditions")
        val base=imported.first;val row=base.entries.single{it.id in imported.second.rowIds}
        val amount=AutoCondition(AutoField.Amount,AutoOp.Between,lower="8000",upper="9000")
        val direction=AutoCondition(AutoField.Direction,AutoOp.Equals,direction=Kind.Income)
        val r=rule().copy(conditions=listOf(amount,direction))
        assertFalse(base.matchesRule(row,r));assertTrue(base.matchesRule(row,r.copy(all=false)))
        assertFalse(base.matchesRule(row.copy(importedForAutomation=false),r.copy(all=false)))
        assertFalse(base.matchesRule(row.copy(transfer="linked"),r.copy(all=false)))
        assertFalse(base.matchesRule(row.copy(balanceAdjustment=true),r.copy(all=false)))
        assertFalse(base.matchesRule(row.copy(isPlanned=true),r.copy(all=false)))
        assertFalse(base.validRule(rule().copy(conditions=listOf(amount.copy(lower="9001",upper="8000")))))
        assertFalse(base.validRule(rule().copy(actions=listOf(AutoAction(AutoActionKind.Tags,ids=setOf("missing"))))))
        val ordered=base.saveRule(rule()).saveRule(rule("second")).moveRule("second",-1)
        assertEquals(listOf("second","coffee"),ordered.catalog.automations.map{it.id})
        assertEquals(listOf("coffee"),ordered.removeRule("second").catalog.automations.map{it.id})
    }

    @Test fun reviewIsBoundToItsBookAndRuleAndUndoCannotOverwriteLaterChanges(){
        val (loaded,batch)=ledger.importCsv(table,mapping,setOf(1),"review")
        val base=loaded.saveRule(rule())
        val id=batch.rowIds.single()
        val preview=base.previewRule(rule(),true)
        val state=Session(ledger=base,panel=Panel.AutomationHistory,autoId="coffee",
            autoPreview=preview,autoSelected=setOf(id))
        assertTrue(state.historyStillCurrent())
        assertFalse(state.copy(autoId="other").historyStillCurrent())
        assertFalse(state.copy(autoSelected=setOf(id,"not-reviewed")).historyStillCurrent())
        assertFalse(state.copy(ledger=base.saveRule(rule().copy(name="Changed"))).historyStillCurrent())
        assertFalse(state.copy(autoPreview=base.previewRule(rule())).historyStillCurrent())
        val after=base.applyHistory("coffee",state.autoSelected).ledger
        assertEquals(preview.review!!.proposed.getValue(id),after.entries.single{it.id==id})
        val result=Session(ledger=after,autoAppliedBook=after,undoLedger=base,panel=Panel.Automations,autoResult=1 to 0)
        assertSame(base,result.revertHistory().ledger)
        val later=result.copy(ledger=after.saveRule(rule("second")))
        assertSame(later,later.revertHistory())
    }
    @Test fun previewAccountsForHiddenChangesAndNeverSelectsMoreThanFiveHundred(){
        val (loaded,batch)=ledger.importCsv(table,mapping,setOf(1),"limit")
        val row=loaded.entries.single{it.id in batch.rowIds}
        val more=List(520){ row.copy(id="copy-$it") }
        val base=loaded.copy(entries=loaded.entries+more).saveRule(rule())
        val view=base.previewRule(rule(),true)
        assertEquals(500,view.matches.size)
        assertEquals(21,view.hidden)
        assertEquals(view.matches.map{it.id}.toSet(),view.review!!.proposed.keys)
        assertNull(base.previewRule(rule()).review)
    }
}
