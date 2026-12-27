package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class GeneralPrefsTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    @Test fun displaySettingsRoundTripIndependentlyOfThemeAndLedger(){
        val json=kotlinx.serialization.json.Json
        val defaults=json.decodeFromString(GeneralPrefs.serializer(),"{}")
        assertTrue(defaults.insightTint)
        assertEquals(SurfaceTone.Classic,defaults.leather)
        assertEquals(FlowView.Summary,defaults.analysisView)
        for(tone in SurfaceTone.entries)for(view in FlowView.entries){
            val prefs=defaults.copy(insightTint=false,leather=tone,analysisView=view)
            val restored=json.decodeFromString(GeneralPrefs.serializer(),json.encodeToString(GeneralPrefs.serializer(),prefs))
            assertEquals(prefs,restored)
            val session=Session(ledger=ledger,general=restored)
            assertEquals(defaults.surfaceTone,session.shell().surfaceTone)
            assertEquals(tone,session.workspace().leather)
            assertFalse(session.workspace().insightTint)
            assertEquals(view,session.workspace().analysisView)
            assertSame(ledger,session.ledger)
        }
    }
    @Test fun defaultsAffectNewDraftsOnly(){
        val account=ledger.manualAccounts().last()
        val prefs=GeneralPrefs(account.id,"cash",false)
        val draft=prefs.draft(ledger)
        assertEquals(account,draft.from)
        assertEquals("cash",draft.payment)
        assertEquals(ledger.defaultCategory,draft.category)
        val other=ledger.manualAccounts().first()
        assertEquals(other,prefs.draft(ledger,other).from)
        val configured=ledger.copy(catalog=ledger.catalog.copy(accounts=ledger.catalog.accounts+
            (account.id to requireNotNull(ledger.catalog.accounts[account.id]).copy(defaultPayment="qris"))))
        assertEquals("qris",prefs.draft(configured).payment)
        assertEquals(other,GeneralPrefs("missing","cash").draft(ledger).from)
        assertEquals(ledger.entries,configured.entries)
    }
    @Test fun upcomingToggleDoesNotRemovePlannedLedgerOrChangeJournalTotals(){
        val rows=upcomingRows(ledger,true,"",JournalFilter())
        assertTrue(rows.isNotEmpty())
        assertTrue(rows.all{it.isPlanned&&it.date>ledger.asOf})
        assertEquals(emptyList<Entry>(),upcomingRows(ledger,false,"",JournalFilter()))
        assertEquals(emptyList<Entry>(),upcomingRows(ledger,true,"search",JournalFilter()))
        assertEquals(emptyList<Entry>(),upcomingRows(ledger,true,"",JournalFilter(kind=Kind.Income)))
        val base=Session(ledger=ledger)
        val changed=base.copy(general=GeneralPrefs(showUpcoming=false))
        assertNotEquals(base.workspace(),changed.workspace())
        assertEquals(base.ledger,changed.ledger)
        assertEquals(base.shell(),changed.shell())
    }
}
