package id.lajur.lab

import java.io.File
import javax.crypto.KeyGenerator
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import org.junit.Assert.*
import org.junit.Test

class LocalBookTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private fun key()=KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
    @Test fun startingCashSurvivesEncryptedReopenWithoutPostingIncome() {
        val now = java.time.LocalDateTime.of(2026,12,20,10,15)
        val initial = emptySession(now, 125000L)
        val secret = key()
        val saved = requireNotNull(initial.committedBook())
        val reopened = requireNotNull(BookCodec.open(BookCodec.seal(saved,secret),secret).session().ledger)
        assertEquals(now.toLocalDate(), reopened.accounts.single().openingDate)
        assertEquals(125000L, reopened.balances.values.single())
        assertTrue(reopened.entries.isEmpty())
        reopened.verifyBalances()
        fun cycle(book: Ledger, expected: Long): Ledger {
            val committed = requireNotNull(initial.copy(ledger = book).committedBook())
            val current = requireNotNull(BookCodec.open(BookCodec.seal(committed,secret),secret).session().ledger)
            current.verifyBalances()
            assertEquals(expected, current.balances.values.single())
            assertEquals(expected, current.months.first().closing)
            assertEquals(0L, current.months.first().income)
            return current
        }
        val draft = reopened.begin().copy(digits = "12500", note = "Makan")
        val posted = cycle(reopened.simulate(draft), 112500L)
        val removed = cycle(posted.trash(posted.entries.single().id), 125000L)
        assertTrue(removed.entries.isEmpty())
        val restored = cycle(removed.restore(removed.deleted.single()), 112500L)
        assertEquals(posted.entries, restored.entries)
        assertSame(restored, restored.simulate(draft))
    }

    @Test fun startingCashRejectsAmbiguousAndOutOfRangeInput() {
        assertEquals(0L, firstCashAmount(""))
        assertEquals(ACCOUNT_INPUT_LIMIT, firstCashAmount("999999999999"))
        for (input in listOf(" ", "-1", "1e3", "1.25", "1000000000000"))
            assertNull(firstCashAmount(input))
        assertThrows(IllegalArgumentException::class.java) {
            emptySession(java.time.LocalDateTime.now(), -1L)
        }
    }

    @Test fun explicitlySavedFiltersSurviveEncryptedRestartWithoutTransientSearchAndSource() {
        val prefs=JournalFilter(kind=Kind.Expense,minimum=50000,window=JournalWindow.Quarter)
        val before=Session(ledger=ledger,panel=Panel.Filters,filter="private query")
        val changed=before.rememberView("  Belanja  ",prefs)
        assertEquals(1,changed.journalViews.size)
        assertSame(changed,changed.rememberView("belanja",prefs))
        assertSame(changed,changed.rememberView("Batch",prefs.copy(source=JournalSource.Import("x"))))
        assertSame(changed,changed.rememberView("X",prefs.copy(accountId="unknown")))
        val secret=key()
        val restored=BookCodec.open(BookCodec.seal(changed.committedBook()!!,secret),secret).session()
        assertEquals(listOf(JournalView("Belanja",prefs)),restored.journalViews)
        assertEquals("",restored.filter)
        assertFalse(restored.filters.active)
        assertNull(restored.panel)
        val day=java.time.LocalDate.of(2024,5,31)
        assertEquals(java.time.LocalDate.of(2024,2,29),JournalWindow.Quarter.start(day))
        for(window in JournalWindow.entries) {
            val range=JournalFilter(from=window.start(ledger.asOf),until=ledger.asOf)
            val month=ledger.months.first().month
            assertEquals(ledger.journalResult(JournalQuery("",range,month)),
                ledger.journalResult(JournalQuery("",JournalFilter(window=window),month)))
        }
    }

    @Test fun restartRebuildsReportsAndOmitsTransientEditorAndIdentity() {
        val credit=ledger.entries.filter { it.refundable() && it.signed>0 }.maxBy { it.date }
        val row=ledger.refundCandidates(credit).first()
        val linked=ledger.changeRefund(RefundShare(credit.id,row.id,1L),false)
        val trashed=linked.trash(row.id)
        val draft=trashed.begin().copy(note="NEVER_WRITE_DRAFT")
        val before=Session(ledger=trashed,draft=draft,original=draft,panel=Panel.Editor,
            widgets=defaultWidgets.reversed(),general=GeneralPrefs(defaultPayment="cash"),
            undoLedger=ledger,filter="transient",dark=true)
        val book=before.committedBook()!!
        val secret=key()
        val bytes=BookCodec.seal(book,secret)
        assertFalse(bytes.contentEquals(BookCodec.seal(book,secret)))
        val restarted=BookCodec.open(bytes,secret).session()
        assertEquals(book,restarted.committedBook())
        assertNull(restarted.draft)
        assertNull(restarted.panel)
        assertNull(restarted.undoLedger)
        assertEquals("",restarted.filter)
        val recovered=restarted.ledger!!.restore(trashed.deleted.single())
        assertEquals(linked.balances,recovered.balances)
        assertEquals(linked.months.map { it.expense },recovered.months.map { it.expense })
        assertEquals(linked.refunds,recovered.refunds)
    }
    @Test fun rejectsInvalidCiphertextOrWrongKeyAndInvalidVersion() {
        val book=Session(ledger=ledger).committedBook()!!
        val secret=key()
        val data=BookCodec.seal(book,secret)
        assertTrue(runCatching { BookCodec.open(data,key()) }.isFailure)
        assertTrue(runCatching { BookCodec.open(data.copyOf(25),secret) }.isFailure)
        data[data.lastIndex]=(data.last().toInt() xor 1).toByte()
        assertTrue(runCatching { BookCodec.open(data,secret) }.isFailure)
        assertTrue(runCatching { book.copy(version=2).session() }.isFailure)
        assertTrue(runCatching { BookCodec.seal(book.copy(version=2),secret) }.isFailure)
        assertTrue(runCatching { book.copy(entries=book.entries+book.entries.first()).session() }.isFailure)
    }
    @Test fun restartSkipsInitialWriteAndReadFailuresCannotEnableAutosave() = runBlocking {
        val before=Session(ledger=ledger)
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        val sessions=MutableStateFlow(before)
        val written=CompletableDeferred<LocalBook>()
        var fail=false
        val store=object:BookStore {
            override fun read(): LocalBook? { check(!fail); return before.committedBook() }
            override fun save(book:LocalBook){ written.complete(book) }
            override fun remove() {}
        }
        try {
            val owner=BookPersistence(store)
            owner.start(scope,sessions)
            assertEquals(ledger,owner.open()!!.ledger)
            owner.resumeRestored()
            sessions.value=before.copy(draft=ledger.begin())
            sessions.value=before.copy(dark=true)
            assertEquals(sessions.value.committedBook(),withTimeout(8000L){ written.await() })
            fail=true
            val blocked=BookPersistence(store)
            assertNull(blocked.open())
            blocked.enable()
            assertEquals(DiskStatus.ReadFailed,blocked.state.value)
        } finally { scope.cancel() }
    }

    @Test fun optInAndDeleteAreOrderedAndFailuresAreVisible() = runBlocking {
        val sessions=MutableStateFlow(Session(ledger=ledger))
        var disk: LocalBook?=null
        var refuse=true
        val store=object:BookStore {
            override fun save(book:LocalBook){ check(!refuse); disk=book }
            override fun read()=disk
            override fun remove(){ disk=null }
        }
        val scope=CoroutineScope(SupervisorJob()+Dispatchers.Default)
        try {
            val owner=BookPersistence(store)
            owner.start(scope,sessions)
            suspend fun await(status: DiskStatus) = withTimeout(8000L){owner.state.first { it==status }}
            assertNull(owner.open())
            assertEquals(DiskStatus.Off,owner.state.value)
            owner.enable()
            await(DiskStatus.WriteFailed)
            assertNull(disk)
            refuse=false
            owner.enable()
            await(DiskStatus.Saved)
            assertEquals(sessions.value.committedBook(),disk)
            assertEquals(ledger,BookPersistence(store).open()!!.ledger)
            sessions.value=sessions.value.copy(dark=true)
            owner.remove()
            await(DiskStatus.Off)
            assertNull(disk)
        } finally { scope.cancel() }
    }

    @Test fun languageChangeKeepsTheActiveDraftAndReopensTheSameWholeAmounts() {
        val secret = key()
        val draft = ledger.begin().copy(note = "Pending only")
        val editing = Session(ledger = ledger, draft = draft, original = draft, panel = Panel.Editor)
        for (en in listOf(false, true)) {
            val next = editing.copy(english = en)
            assertSame(draft, next.draft)
            val reopened = BookCodec.open(BookCodec.seal(requireNotNull(next.committedBook()), secret), secret).session()
            assertEquals(en, reopened.english)
            assertNull(reopened.draft)
            assertEquals(ledger.entries, requireNotNull(reopened.ledger).entries)
            val format = Style(false, requireNotNull(reopened.english))
            assertEquals(if (en) "−Rp1,234,567" else "−Rp1.234.567", format.money(-1234567L))
            assertEquals(if (en) "17 Aug" else "17 Agu", format.day(java.time.LocalDate.of(2026, 8, 17)))
        }
    }

    @Test fun displayPreferencesRespectExplicitChoicesAndDefaultToInkAndGlass() {
        val old=kotlinx.serialization.json.Json.decodeFromString(GeneralPrefs.serializer(),"""{"lightweight":true}""")
        assertEquals(SurfaceTone.Ink,old.surfaceTone)
        assertEquals(SheetCorners.Soft,old.sheetCorners)
        assertEquals(NavigationStyle.Clear,old.navigationStyle)
        assertEquals(GeneralPrefs().surfaceTone,old.surfaceTone)
        assertEquals(GeneralPrefs().navigationStyle,old.navigationStyle)
        val secret=key()
        for(tone in SurfaceTone.entries) for(nav in NavigationStyle.entries) {
            val legacy=kotlinx.serialization.json.Json.decodeFromString(GeneralPrefs.serializer(),
                """{"surfaceTone":"${tone.name}"}""")
            assertEquals(tone,legacy.surfaceTone)
            assertEquals(NavigationStyle.Clear,legacy.navigationStyle)
            val corners = SheetCorners.entries[tone.ordinal % SheetCorners.entries.size]
            val session=Session(ledger=ledger,general=legacy.copy(navigationStyle=nav,accent=InterfaceAccent.Purple,sheetCorners=corners))
            val restored=BookCodec.open(BookCodec.seal(session.committedBook()!!,secret),secret).session()
            assertEquals(tone,restored.shell().surfaceTone)
            assertEquals(nav,restored.shell().navigationStyle)
            assertEquals(corners,restored.general.sheetCorners)
            assertEquals(session.general,restored.general)
            assertEquals(ledger.entries,restored.ledger!!.entries)
        }
    }

    @Test fun displayChoicesRoundTripWithoutChangingFinancialData() {
        val secret=key()
        for(accent in InterfaceAccent.entries) for(mode in listOf(null,false,true)) {
            val prefs=GeneralPrefs(defaultPayment="cash",swipeTabs=false,accent=accent,payday=28)
            val before=Session(ledger=ledger,panel=Panel.Appearance,dark=mode,english=mode,general=prefs)
            val restored=BookCodec.open(BookCodec.seal(before.committedBook()!!,secret),secret).session()
            assertEquals(before.general,restored.general)
            assertEquals(mode,restored.dark)
            assertEquals(mode,restored.english)
            assertFalse(restored.shell().swipeTabs)
            assertEquals(accent,restored.shell().accent)
            assertEquals(ledger.entries,restored.ledger!!.entries)
            assertNull(restored.panel)
        }
        val previous=kotlinx.serialization.json.Json.decodeFromString(GeneralPrefs.serializer(),"""{"lightweight":true}""")
        assertEquals(InterfaceAccent.Blue,previous.accent)
        assertTrue(previous.swipeTabs && previous.lightweight)
    }

    @Test fun onlyCommittedBookDataSurvivesSectionAndIdentityRestarts(){
        val secret=key()
        val base=Session(ledger=ledger,english=false)
        val expected=requireNotNull(base.committedBook())
        for(path in listOf("/planned","/settings/payees","/settings/security","/settings/data-management","/settings/ai")){
            val entered=base.openInternalPath(path)
            val active=entered.switchSection(requireNotNull(entered.panel),sectionLinks(entered.panel).last().target,ledger)
                .copy(settingsIndex=true,reportRailCollapsed=true,settingsRailCollapsed=true)
            assertTrue(active.sectionTrail.isNotEmpty())
            assertEquals(expected,active.committedBook())
            val next=BookCodec.open(BookCodec.seal(requireNotNull(active.committedBook()),secret),secret).session()
            assertEquals(expected,next.committedBook())
            assertNull(next.panel)
            assertTrue(next.sectionTrail.isEmpty())
            assertFalse(next.settingsIndex || next.settingsRailCollapsed || next.reportRailCollapsed)
            assertNull(next.importRequest)
            assertNull(next.exportRequest)
            assertNull(next.identityLab)
            assertEquals(entered.panel,next.openInternalPath(path).panel)
        }
        val menu=base.copy(panel=Panel.Directory)
        val guest=menu.openInternalPath("/auth").copy(identityEnglish=true)
        val missing=menu.openInternalPath("/loans/privateKey")
        for(state in listOf(guest,missing)){
            assertEquals(expected,state.committedBook())
            val restored=BookCodec.open(BookCodec.seal(expected,secret),secret).session()
            assertNull(restored.identityReturn)
            assertNull(restored.identityEnglish)
            assertNull(restored.missingRoute)
            assertNull(restored.identityLab)
            assertEquals(false,restored.english)
        }
    }
}
