package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class EntryProtectionsTest {
    private val seed by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    @Test fun indexedProtectionMatchesPairGroupLoanAndTrackerRules() {
        val manual=seed.manualAccounts()
        for (e in seed.entries+seed.planned) {
            val original=!seed.refundIndex.linked(e.id)&&e.isCashFlow&&!e.isPlanned&&e.splits.isEmpty()&&!e.category.protected&&
                e.account in manual&&seed.paymentLoan(e)==null&&!seed.isLinkedLoanPayment(e)&&
                seed.catalog.loans.none { e.id in it.linkedCategories }&&
                seed.catalog.groups.none { e.id in it.transactionIds }&&seed.catalog.trackers.none { e.id in it.manualLinks }&&
                seed.bills.none { b->b.periods.any { it.transactionId==e.id } }
            assertEquals(e.id,original,seed.optimizationEligible(e))
        }
    }

    @Test fun liveRulesAndHistoryCannotTouchEitherSideOfReservedRefund() {
        val cash=seed.entries.first { seed.optimizationEligible(it) }
        val purchase=cash.copy(id="purchase-example",date=seed.asOf,signed=-2000L,note="uji otomatis",importedForAutomation=true)
        val credit=purchase.copy(id="credit-example",signed=500L)
        val ids=setOf(purchase.id,credit.id)
        val rule=AutoRule("rule-example","Aturan uji",conditions=listOf(AutoCondition(text="uji otomatis")),
            actions=listOf(AutoAction(AutoActionKind.Note,note="Berubah")))
        val base=seed.copy(entries=listOf(credit,purchase)+seed.entries).saveRule(rule)
        assertEquals(2,base.applyHistory(rule.id,ids).applied)
        val share=RefundShare(credit.id,purchase.id,500L)
        val linked=base.changeRefund(share,false)
        assertTrue(linked.previewRule(rule,true).matches.none { it.id in ids })
        assertEquals(0,linked.applyHistory(rule.id,ids).applied)
        assertEquals(linked,linked.applyLiveRules(ids))
        assertEquals(0,linked.trash(credit.id).applyHistory(rule.id,setOf(purchase.id)).applied)
        assertEquals(0,linked.trash(purchase.id).applyHistory(rule.id,setOf(credit.id)).applied)
        assertEquals(2,linked.changeRefund(share,true).applyHistory(rule.id,ids).applied)
    }

    @Test fun reducingEffectsKeepsTheOriginalGlassPresetAndSurvivesOptInRestore() {
        val original=Session(ledger=seed,panel=Panel.General,tuning=Tuning(blur=6))
        val low=original.copy(general=original.general.copy(lightweight=true))
        assertTrue(low.shell().opaqueDock)
        assertTrue(low.shell().lightweight)
        assertEquals(0,low.shell().backdropBlur)
        val restored=low.committedBook()!!.session()
        assertTrue(restored.general.lightweight)
        assertEquals(original.tuning,restored.tuning)
        assertEquals(original.shell(),low.copy(general=original.general).shell())
    }
}
