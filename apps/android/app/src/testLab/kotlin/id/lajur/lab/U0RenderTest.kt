package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.cancel
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class, sdk=[35], qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
class U0RenderTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @get:Rule val scenarioName = org.junit.rules.TestName()
    @org.junit.Before fun trackSamplePanels() {
        if (System.getenv("LAJUR_AUDIT_DIR") != null)
            ui.runOnUiThread { ui.activity.recordPanelVisits(javaClass.simpleName+"."+scenarioName.methodName) }
    }

    private fun start() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun || ui.activity.model.state.value.failed }
        assertTrue(ui.activity.model.state.value.firstRun)
        ui.runOnIdle { ui.activity.model.exploreSample(includeExamples=false) }
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        ui.runOnIdle { ui.activity.model.update { copy(english=false,dark=true) } }
        ui.onNodeWithTag("balance").assertIsDisplayed()
    }

    private fun capture(name:String) {
        ui.waitForIdle()
        val bitmap=ui.runOnIdle {
            val root=ui.activity.window.decorView
            Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        val file=File(requireNotNull(System.getProperty("lajur.previews")),"$name.png")
        file.parentFile?.mkdirs()
        bitmap.writeCapture(file)
        bitmap.recycle()
    }

    @Test fun demoAndWorkspaceTouchJourneyKeepsTheSameLedger() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        ui.onNodeWithTag("start-empty").performScrollTo().performTouchInput { click() }
        ui.onNodeWithTag("start-back").performScrollTo().performTouchInput { click() }
        ui.onNodeWithTag("start-demo").performScrollTo().performTouchInput { click() }
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        assertFalse(model.state.value.startedEmpty)
        for (tab in listOf(Tab.Accounts, Tab.Journal, Tab.Analysis, Tab.Dashboard)) {
            ui.onNodeWithTag(tab.name).performTouchInput { click() }
            ui.waitForIdle()
            assertEquals(tab, model.state.value.tab)
            assertSame(book, model.state.value.ledger)
        }
        ui.onNodeWithTag("add").performTouchInput { click() }
        ui.onNodeWithTag("amount").assertIsDisplayed()
        ui.onNodeWithTag("close").performTouchInput { click() }
        ui.waitForIdle()
        assertNull(model.state.value.draft)
        assertSame(book, model.state.value.ledger)
        assertEquals(DiskStatus.Off, model.storage.state.value)
    }

    @Test fun emptyTemporaryBookOpensByTouchWithoutWriting() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        ui.onNodeWithTag("start-empty").performScrollTo().performTouchInput { click() }
        ui.onNodeWithTag("start-once").performScrollTo().performTouchInput { click() }
        ui.onNodeWithTag("first-zero").assertTextEquals("Rp0")
        val model = ui.activity.model
        assertTrue(model.state.value.startedEmpty)
        assertEquals(0L, requireNotNull(model.state.value.ledger).balances.values.single())
        assertEquals(DiskStatus.Off, model.storage.state.value)
        ui.onNodeWithTag("Journal").performTouchInput { click() }
        ui.onNodeWithTag("journal-empty").assertIsDisplayed()
    }

    @Test fun firstEncryptedBookCanBeCreatedByTouchWithExactOpeningCash() {
        // A persistent-book journey must not use the Activity's shared default
        // test disk: subsequent U0 tests require a separate first-run fixture.
        val path = File(ui.activity.cacheDir, "u0-touch-" + java.util.UUID.randomUUID())
        val secret = javax.crypto.KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val disk = AtomicBookStore(android.util.AtomicFile(path), { secret }, {})
        val gate = BookGate()
        val host = ui.activity
        val fresh = ui.runOnIdle {
            val model = LabModel(host.application, gate.connect(disk))
            host.setContent { androidx.compose.runtime.key(model) { LabApp(model) } }
            model
        }
        try {
            ui.waitUntil(20_000) { ui.runOnIdle { fresh.state.value.firstRun } }
            ui.onNodeWithTag("start-empty").performScrollTo().performTouchInput { click() }
            ui.onNodeWithTag("start-opening").performTextReplacement("125000")
            ui.onNodeWithTag("start-save").performScrollTo().performTouchInput { click() }
            ui.waitUntil(20_000) { ui.runOnIdle {
                val state = fresh.state.value
                state.ledger != null && fresh.storage.state.value == DiskStatus.Saved && fresh.storage.includes(state)
            } }
            val book = requireNotNull(fresh.state.value.ledger)
            assertEquals(125000L, book.balances.values.single())
            assertEquals(0L, book.months.first().income)
            assertTrue(book.entries.isEmpty())
            assertEquals(fresh.state.value.committedBook(), disk.read())
            ui.onNodeWithTag("home-closing", useUnmergedTree = true).assertTextEquals("Rp125.000")
        } finally {
            ui.runOnIdle { fresh.viewModelScope.cancel() }
            android.util.AtomicFile(path).delete()
        }
    }

    @Test fun accountTransferStartsFromTheRealSelectedAccountAndDoesNotPostOnCancel() {
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val account=book.activeManual().last()
        ui.runOnIdle {
            model.update { copy(tab=Tab.Accounts,panel=Panel.AccountDetail,selectedAccountId=account.id) }
        }
        ui.onNodeWithTag("account-transfer").performScrollTo().assertIsDisplayed().performClick()
        ui.onNodeWithTag("Transfer").assertIsSelected()
        val track=ui.onNodeWithTag("Transfer").fetchSemanticsNode().boundsInRoot
        val field=ui.onNodeWithTag("amount").fetchSemanticsNode().boundsInRoot
        assertTrue("Select transaction kind before the amount",track.bottom<=field.top)
        assertEquals(account.id,model.state.value.draft!!.from.id)
        assertSame(book,model.state.value.ledger)
        ui.onNodeWithTag("save").assertIsNotEnabled()
        capture("u0-account-transfer-id-390")
        ui.onNodeWithTag("close").performClick()
        ui.waitForIdle()
        assertSame(book,model.state.value.ledger)
        assertNull(model.state.value.draft)
    }

    @Test fun balancePocketKeepsThePeriodAndOpensOnlyTheChosenAccount() {
        start()
        val model = ui.activity.model
        val book = requireNotNull(model.state.value.ledger)
        val accounts = book.sortedAccounts(model.state.value.accountSort)
        val cards = ui.onNodeWithTag("folio-cards")
        val front = ui.onNodeWithTag("folio-front")
        val closing = ui.onNodeWithTag("home-closing", useUnmergedTree = true)
        val total = Style(true, false).money(book.months.first().closing)
        closing.assertTextEquals(total)
        front.assertContentDescriptionEquals(accounts.last().name)
        // Default mdpi fixture. Leave room for the leather above and below the figures.
        val balance = ui.onNodeWithTag("balance").fetchSemanticsNode().boundsInRoot
        assertTrue("Balance area: ${balance.height}", balance.height in 144f..166f)
        for (tag in listOf("period-picker-back", "period-picker-next")) {
            val arrow = ui.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            assertTrue(arrow.width >= 48f && arrow.height >= 48f)
        }
        capture("folio-rest-id-390")
        cards.performTouchInput {
            down(center)
            moveBy(Offset(-100f, 0f))
            cancel()
        }
        front.assertContentDescriptionEquals(accounts.last().name)
        cards.performTouchInput { swipeLeft() }
        front.assertContentDescriptionEquals(accounts.first().name)
        assertEquals(Tab.Dashboard, model.state.value.tab)
        ui.onNodeWithTag("folio-previous").performClick()
        front.assertContentDescriptionEquals(accounts.last().name)
        ui.onNodeWithTag("folio-next").performClick()
        front.performTouchInput { click() }
        val details = ui.onNodeWithTag("folio-details")
        details.assertIsDisplayed()
        closing.assertTextEquals(total)
        capture("folio-lift-id-390")
        details.performClick()
        ui.waitForIdle()
        assertEquals(Panel.AccountDetail, model.state.value.panel)
        assertEquals(accounts.first().id, model.state.value.selectedAccountId)
        ui.onNodeWithTag("close").performClick()
        front.performClick()
        details.assertDoesNotExist()
        ui.runOnIdle { model.update { copy(general = general.copy(lightweight = true)) } }
        ui.onNodeWithTag("folio-next").performClick()
        front.assertContentDescriptionEquals(accounts[1].name)
        front.performClick()
        details.assertIsDisplayed()
        closing.assertTextEquals(total)
        assertEquals(0, model.state.value.offset)
        assertNull(model.state.value.draft)
        assertSame(book, model.state.value.ledger)
    }

    @Test fun inspectAndFlipCardsInBothDecksWithoutChangingTheBook() {
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val accounts=book.sortedAccounts(model.state.value.accountSort)
        ui.onNodeWithTag("folio-front").performTouchInput { longClick() }
        val enlarged=ui.onNodeWithTag("inspect-card")
        enlarged.assertIsDisplayed().performClick()
        enlarged.assert(hasStateDescription("Sisi belakang"))
        enlarged.performTouchInput { swipeLeft() }
        enlarged.assert(hasStateDescription("Sisi depan"))
        ui.onNodeWithTag("inspect-next").performClick()
        ui.onNodeWithTag("inspect-details").performClick()
        ui.waitForIdle()
        assertEquals(accounts.first().id, model.state.value.selectedAccountId)
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("folio-front").assertContentDescriptionEquals(accounts.last().name)
        ui.onNodeWithTag("Accounts").performClick()
        ui.onNodeWithTag("wallet-toggle").performClick()
        val tag="wallet-inspect-"+accounts.last().id
        ui.onNodeWithTag("workspace").performScrollToNode(hasTestTag(tag))
        ui.onNodeWithTag(tag).performClick()
        enlarged.assertIsDisplayed()
        ui.onNodeWithTag("inspect-close").performClick()
        enlarged.assertDoesNotExist()
        assertSame(book,model.state.value.ledger)
        assertNull(model.state.value.draft)
    }

    @Test fun flowSplitUsesTheLargerBaseAndHandlesAnEmptyMonth() {
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val income=book.entries.first { it.isCashFlow && it.signed>0L && it.splits.isEmpty() }
        val expense=book.entries.first { it.isCashFlow && it.signed<0L && it.splits.isEmpty() }
        fun month(incoming:Long,spending:Long) {
            val rows=buildList {
                if(incoming>0L) add(income.copy(date=book.asOf,signed=incoming))
                if(spending>0L) add(expense.copy(date=book.asOf,signed=-spending))
            }
            ui.runOnIdle {
                model.update { copy(tab=Tab.Analysis,offset=0,ledger=book.copy(entries=rows,refunds=emptyList())) }
            }
            ui.waitForIdle()
        }
        month(1000,300)
        ui.onNodeWithTag("analysis-view-Summary").assertIsSelected()
        ui.onNodeWithTag("analysis-view-Distribution").assertIsDisplayed().performClick().assertIsSelected()
        ui.onNodeWithContentDescription("Pemasukan. Terpakai 30%. Tersisa 70%").assertIsDisplayed()
        month(300,1000)
        ui.onNodeWithContentDescription("Pengeluaran. Terbayar dari pemasukan 30%. Defisit 70%").assertIsDisplayed()
        capture("flow-deficit")
        month(0,1000)
        ui.onNodeWithContentDescription("Defisit 100%",substring=true).assertIsDisplayed()
        month(1000,1000)
        ui.onNodeWithContentDescription("Tersisa 0%",substring=true).assertIsDisplayed()
        month(0,0)
        ui.onNodeWithText("Belum ada arus kas bulan ini").assertIsDisplayed()
    }

    @Test fun twoFingerFanPullAndCashAreTemporary() {
        Settings.Global.putFloat(ui.activity.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val accounts=book.sortedAccounts(model.state.value.accountSort)
        val deck=ui.onNodeWithTag("folio-cards")
        fun fan(node:SemanticsNodeInteraction) {
            node.performTouchInput {
                down(0,Offset(width*.37f,center.y))
                down(1,Offset(width*.63f,center.y))
                moveTo(0,Offset(width*.18f,center.y-22f))
                moveTo(1,Offset(width*.82f,center.y+22f))
            }
            ui.waitForIdle()
        }
        fan(deck)
        ui.onAllNodesWithTag("pocket-fan",useUnmergedTree=true).assertCountEquals(accounts.size-3)
        capture("fan-pocket")
        deck.performTouchInput { up(1); up(0) }
        ui.onAllNodesWithTag("pocket-fan",useUnmergedTree=true).assertCountEquals(0)
        ui.onNodeWithTag("folio-front").assertContentDescriptionEquals(accounts.last().name)
        val before=ui.onNodeWithTag("balance").fetchSemanticsNode().boundsInRoot.top
        deck.performTouchInput { down(center); moveBy(Offset(0f,-60f)) }
        ui.waitForIdle()
        assertTrue(ui.onNodeWithTag("balance").fetchSemanticsNode().boundsInRoot.top>before+10f)
        capture("pull-pocket")
        deck.performTouchInput { cancel() }
        ui.waitForIdle()
        assertEquals(before, ui.onNodeWithTag("balance").fetchSemanticsNode().boundsInRoot.top,1f)
        ui.onNodeWithTag("folio-front").performTouchInput { longClick() }
        repeat(accounts.indexOfFirst { it.markKey()==CASH_MARK }+1) { ui.onNodeWithTag("inspect-next").performClick() }
        ui.onNodeWithTag("cash-fan").performClick().assertIsSelected()
        ui.onNodeWithTag("inspect-close").performClick()
        ui.onNodeWithTag("Accounts").performClick()
        ui.onNodeWithTag("wallet-toggle").performClick()
        val stack=ui.onNodeWithTag("wallet-deck")
        fan(stack)
        capture("fan-accounts")
        stack.performTouchInput { up(0); up(1) }
        ui.waitForIdle()
        ui.onNodeWithTag("wallet-record-"+accounts.last().id).assertExists()
        assertNull(model.state.value.draft)
        assertNull(model.state.value.panel)
        assertSame(book,model.state.value.ledger)
    }

    @Test fun walletSwipeMovesOnlyPresentationAndNeverCreatesARecord() {
        Settings.Global.putFloat(ui.activity.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val accounts=book.sortedAccounts(AccountSort.Auto)
        assertTrue(accounts.size>1)
        ui.runOnIdle { model.update { copy(tab=Tab.Accounts,walletMode=true) } }
        val front=accounts.last()
        val frontNode=ui.onNodeWithTag("wallet-"+front.id)
        frontNode.performScrollTo().assertIsDisplayed()
        ui.mainClock.autoAdvance=false
        try {
            capture("motion-u0-deck-start")
            frontNode.performTouchInput {
                down(Offset(width*.78f,height/2f))
                moveTo(Offset(width*.24f,height/2f))
            }
            ui.mainClock.advanceTimeBy(64)
            ui.onNodeWithTag("wallet-detail-"+front.id).assertExists()
            assertSame(book,model.state.value.ledger)
            capture("motion-u0-deck-held")
            frontNode.performTouchInput { up() }
            ui.mainClock.advanceTimeBy(128)
            capture("motion-u0-deck-release")
            ui.mainClock.advanceTimeBy(650)
        } finally { ui.mainClock.autoAdvance=true }
        ui.waitForIdle()
        ui.onNodeWithTag("wallet-detail-"+accounts.first().id).assertIsDisplayed()
        assertEquals(Tab.Accounts,model.state.value.tab)
        assertNull(model.state.value.panel)
        assertNull(model.state.value.draft)
        assertSame(book,model.state.value.ledger)
        capture("u0-wallet-swipe-id-390")
    }

    @Test fun hideBalancesKeepsAccountsAndRedactsFinancialViewsUntilExplicitReveal() {
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        fun noMoney() {
            ui.onAllNodes(hasText("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
            ui.onAllNodes(hasContentDescription("Rp",substring=true),useUnmergedTree=true).assertCountEquals(0)
            assertTrue(model.state.value.walletHidden)
            assertSame(book,model.state.value.ledger)
        }
        ui.runOnIdle { model.update { copy(tab=Tab.Accounts,walletMode=true) } }
        ui.onNodeWithTag("wallet-visibility").performClick()
        noMoney()
        ui.onNodeWithTag("wallet-toggle").performClick()
        ui.onNodeWithTag("portfolio-summary").assertIsDisplayed()
        val accounts = book.sortedAccounts(AccountSort.Auto)
        for (account in accounts) {
            ui.onNodeWithTag("account-"+account.id).assertExists()
            ui.onAllNodes(hasText(account.name),useUnmergedTree=true).assertCountEquals(1)
        }
        ui.onNodeWithTag("portfolio-summary").performClick()
        noMoney()
        ui.onNodeWithTag("portfolio-summary").performClick()
        noMoney()
        capture("u0-private-list-id-390")
        for(tab in listOf(Tab.Journal,Tab.Analysis,Tab.Dashboard)) {
            ui.onNodeWithTag(tab.name).performClick()
            ui.onNodeWithTag("workspace").assertIsDisplayed()
            ui.onNodeWithTag("add").assertIsEnabled()
            ui.onNodeWithTag(when(tab) {
                Tab.Journal -> "journal-summary"
                Tab.Analysis -> "analysis-net"
                else -> "balance"
            }).assertIsDisplayed()
            noMoney()
            capture("u0-private-"+tab.name+"-id-390")
        }
        ui.runOnIdle { model.update { copy(panel=Panel.Appearance) } }
        ui.onNodeWithTag("navigation-Water").performScrollTo().performClick().assertIsSelected()
        noMoney()
        ui.onNodeWithTag("close").performClick()
        noMoney()
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("guide-open").assertExists()
        noMoney()
        capture("u0-private-modal-id-390")
        ui.runOnIdle { model.update { copy(panel=null,clockConflict=true) } }
        ui.onNodeWithTag("clock-conflict").assertIsDisplayed()
        noMoney()
        ui.runOnIdle { model.update { copy(clockConflict=false) } }
        ui.onNodeWithTag("Accounts").performClick()
        ui.onNodeWithTag("wallet-visibility").performClick()
        ui.onNodeWithTag("Dashboard").performClick()
        assertFalse(model.state.value.walletHidden)
        ui.onNodeWithTag("balance").assertIsDisplayed()
        assertSame(book,model.state.value.ledger)
    }

    @Test fun expandAndReverseAccountBreakdownWithoutChangingTheBook() {
        Settings.Global.putFloat(ui.activity.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val account=AccountMix(book.activeBalances()).positive.first().key
        ui.runOnIdle { model.update { copy(tab=Tab.Accounts,walletMode=false) } }
        val summary=ui.onNodeWithTag("portfolio-summary").assertIsDisplayed()
        val share=ui.onNodeWithTag("share-"+account.id)
        ui.mainClock.autoAdvance=false
        try {
            capture("motion-u0-portfolio-start")
            summary.performClick()
            ui.mainClock.advanceTimeBy(64)
            share.assertExists()
            capture("motion-u0-portfolio-quarter")
            ui.mainClock.advanceTimeBy(64)
            capture("motion-u0-portfolio-mid")
            summary.performClick()
            ui.mainClock.advanceTimeBy(96)
            capture("motion-u0-portfolio-reverse")
            ui.mainClock.advanceTimeBy(400)
            share.assertDoesNotExist()
            assertSame(book,model.state.value.ledger)
        } finally { ui.mainClock.autoAdvance=true }
    }

    @Test fun exactPostedAmountAtEveryClockSampleIncludingRapidRetarget() {
        Settings.Global.putFloat(ui.activity.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val theme=Style(true,false)
        val month=book.months.first().month
        val income=book.journalResult(JournalQuery("",JournalFilter(kind=Kind.Income),month)).income
        val expense=book.journalResult(JournalQuery("",JournalFilter(kind=Kind.Expense),month)).expense
        val original=theme.money(book.allJournalRows.net)
        assertNotEquals(theme.money(income),theme.money(expense))
        assertNotEquals(original,theme.money(income))
        ui.runOnIdle { model.update { copy(tab=Tab.Journal) } }
        val node=ui.onNodeWithTag("journal-net",useUnmergedTree=true)
        node.assertTextEquals(original)
        val underAmount=hasAnyAncestor(hasTestTag("journal-net"))
        fun exact(current:String,previous:String) {
            node.assertTextEquals(current)
            ui.onAllNodes(underAmount and hasText(previous),useUnmergedTree=true).assertCountEquals(0)
            ui.onAllNodes(underAmount and hasText(current),useUnmergedTree=true).assertCountEquals(1)
            assertSame(book,model.state.value.ledger)
        }
        ui.onNodeWithTag("journal-kinds").performClick()
        ui.waitForIdle()
        // Drive the actual journal and its lifecycle-collected state rather
        // than replacing Activity content (detached custom test-clock root).
        ui.mainClock.autoAdvance=false
        try {
            capture("motion-u0-exact-000")
            ui.onNodeWithTag("quick-Income").assertIsDisplayed().performTouchInput { click() }
            ui.mainClock.advanceTimeBy(96)
            ui.onNodeWithTag("quick-Income").assertIsSelected()
            exact(theme.money(income),original)
            capture("motion-u0-exact-096")
            ui.mainClock.advanceTimeBy(48)
            exact(theme.money(income),original)
            capture("motion-u0-exact-144")
            // Retarget before the 260ms emphasis can settle.
            ui.onNodeWithTag("quick-Expense").assertIsDisplayed().performTouchInput { click() }
            ui.mainClock.advanceTimeBy(96)
            ui.onNodeWithTag("quick-Expense").assertIsSelected()
            exact(theme.money(expense),theme.money(income))
            capture("motion-u0-exact-retarget-096")
            ui.mainClock.advanceTimeBy(320)
            exact(theme.money(expense),theme.money(income))
            capture("motion-u0-exact-end")
        } finally { ui.mainClock.autoAdvance=true }
    }
}
