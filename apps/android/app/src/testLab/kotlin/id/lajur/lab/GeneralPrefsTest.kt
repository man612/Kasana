package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class GeneralPrefsTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    @Test fun undoOnlyChangesTheEightDisplayOptions(){
        val base=Session(ledger=ledger,dark=null)
        val changed=base.copy(dark=true,english=true,general=base.general.copy(
            insightTint=false,swipeTabs=false,surfaceTone=SurfaceTone.Slate,accent=InterfaceAccent.Green,
            navigationStyle=NavigationStyle.Water,leather=SurfaceTone.Slate,
            sheetCorners=SheetCorners.entries.first{it!=base.general.sheetCorners},
            lightweight=true,payday=17,defaultPayment="cash"))
        assertEquals(base.copy(english=true,general=base.general.copy(lightweight=true,payday=17,defaultPayment="cash")),
            base.displayChoices().applyTo(changed))
    }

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
    @Test fun completeExampleKeepsTheSourceIntactAndRecordsOnlyDemoHistory(){
        val before=ledger.entries
        val demo=ledger.exampleSession()
        val book=requireNotNull(demo.ledger)
        assertEquals(before,ledger.entries)
        assertTrue(book.bills.any{it.periods.isNotEmpty()})
        for(bill in book.bills){
            val original=ledger.bills.single{it.id==bill.id}
            assertEquals(original.historicalPaid,bill.historicalPaid+bill.periods.size)
            assertEquals(original.due,bill.due)
            assertTrue(book.paymentTimeline(bill).all{it.entry!=null && it.offset==0L})
        }
        assertTrue(book.catalog.trackers.any{it.lines.isNotEmpty()})
        assertTrue(book.catalog.trackers.all{validTrackerLines(it.lines,book.categories)})
        val batch=book.catalog.csvBatches.single()
        assertEquals(2,batch.rowIds.size)
        assertEquals(60_000L,batch.openingOffset)
        assertEquals(batch.before,batch.after)
        val restored=book.removeCsvBatch(batch.id)
        assertEquals(before,restored.entries.filterNot{it.id.startsWith("demo-")})
        assertTrue(book.canRemoveCsvBatch("demo-meals"))
        assertEquals(1,book.previewRule(book.catalog.automations.single(),history=true).matches.size)
        assertEquals(1,book.loanPayments("demo-loan").size)
        assertEquals(18_000_000L,book.outstanding("demo-loan"))
        assertEquals(17_250_000L,book.vehicleBalance("demo-bike"))
        assertTrue(ledger.catalog.portfolios.isEmpty())
        assertEquals(2,book.catalog.portfolios.size)
        assertTrue(book.catalog.portfolios.first().balance(book.asOf).unrealized!=null)
        assertEquals(14750000L,book.catalog.ventureDeals.single().metrics(book.asOf).nav)
        assertEquals(ledger.activeManual().sumOf{ledger.balances.getValue(it)}-1_000_000L,
            book.activeManual().sumOf{book.balances.getValue(it)})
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
