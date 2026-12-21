package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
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

    private fun start() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun || ui.activity.model.state.value.failed }
        assertTrue(ui.activity.model.state.value.firstRun)
        ui.runOnIdle { ui.activity.model.exploreSample() }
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

    @Test fun walletSwipeMovesOnlyPresentationAndNeverCreatesARecord() {
        start()
        val model=ui.activity.model
        val book=requireNotNull(model.state.value.ledger)
        val accounts=book.sortedAccounts(AccountSort.Auto)
        assertTrue(accounts.size>1)
        ui.runOnIdle { model.update { copy(tab=Tab.Accounts,walletMode=true) } }
        val front=accounts.last()
        ui.onNodeWithTag("wallet-"+front.id).performTouchInput { swipeLeft() }
        ui.waitForIdle()
        ui.onNodeWithTag("wallet-detail-"+accounts.first().id).assertIsDisplayed()
        assertEquals(Tab.Accounts,model.state.value.tab)
        assertNull(model.state.value.panel)
        assertNull(model.state.value.draft)
        assertSame(book,model.state.value.ledger)
        capture("u0-wallet-swipe-id-390")
    }

    @Test fun exactPostedAmountAtEveryClockSampleIncludingRapidRetarget() {
        Settings.Global.putFloat(ui.activity.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)
        var amount by mutableLongStateOf(1250000L)
        val theme=Style(true,false)
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides theme,LocalReducedMotion provides false) {
                    Column(Modifier.fillMaxSize().background(theme.canvas)) {
                        Card {
                            Label("Saldo aktual",14,true)
                            RollingMoney(amount,36,modifier=Modifier.testTag("u0-exact-money"))
                        }
                    }
                }
            }
        }
        ui.waitForIdle()
        val node=ui.onNodeWithTag("u0-exact-money")
        node.assertTextEquals(theme.money(amount))
        ui.mainClock.autoAdvance=false
        try {
            capture("motion-u0-exact-000")
            ui.runOnIdle { amount=1237500L }
            for(frame in 1..8) {
                ui.mainClock.advanceTimeBy(32)
                if(frame==3) ui.runOnIdle { amount=123456789012L }
                ui.mainClock.advanceTimeByFrame()
                node.assertTextEquals(theme.money(amount))
                capture("motion-u0-exact-"+(frame*32).toString().padStart(3,'0'))
            }
            ui.mainClock.advanceTimeBy(500)
            node.assertTextEquals("Rp123.456.789.012")
            capture("motion-u0-exact-end")
        } finally { ui.mainClock.autoAdvance=true }
    }
}
