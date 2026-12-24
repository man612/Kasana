package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class, sdk=[35], qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
class TactileDemoTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun motion() {
        Settings.Global.putFloat(ui.activity.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        ui.runOnIdle { ui.activity.model.exploreSample() }
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        ui.runOnIdle { ui.activity.model.update { copy(english=false,dark=true) } }
        ui.waitForIdle()
        var frame = 0
        val cards = ui.onNodeWithTag("folio-cards")
        val centerCard = ui.onNodeWithTag("folio-front")
        fun record(count:Int) {
            repeat(count) {
                ui.mainClock.advanceTimeBy(32)
                ui.waitForIdle()
                val image = ui.runOnIdle {
                    val root=ui.activity.window.decorView
                    Bitmap.createBitmap(root.width,root.height,Bitmap.Config.ARGB_8888).also { bitmap ->
                        val canvas=Canvas(bitmap)
                        root.draw(canvas)
                        org.robolectric.shadows.ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.let { modal ->
                            canvas.drawColor(0x88000000.toInt())
                            modal.draw(canvas)
                        }
                     }
                }
                File(requireNotNull(System.getProperty("lajur.previews")), "${frame++}.png").outputStream().use {
                    image.compress(Bitmap.CompressFormat.PNG,100,it)
                }
                image.recycle()
            }
        }
        ui.mainClock.autoAdvance=false
        try {
            fun changed() = androidx.compose.runtime.Recomposer.runningRecomposers.value.sumOf { it.changeCount }
            fun tap(tag:String) { ui.onNodeWithTag(tag).performClick() }
            fun openFan(deck:SemanticsNodeInteraction) {
                deck.performTouchInput {
                    down(0,Offset(width*.37f,center.y))
                    down(1,Offset(width*.63f,center.y))
                }
                repeat(16) { i ->
                    deck.performTouchInput {
                        moveBy(0,Offset(-width*.0115f,-1.25f),16)
                        moveBy(1,Offset(width*.0115f,1.25f),16)
                    }
                    record(1)
                }
                record(8)
                repeat(12) {
                    deck.performTouchInput {
                        moveBy(0,Offset(1.5f,3.5f),16)
                        moveBy(1,Offset(-1.5f,-3.5f),16)
                    }
                    record(1)
                }
                deck.performTouchInput { up(0);up(1) }
                record(15)
            }
            record(12)
            openFan(cards)
            cards.performTouchInput { down(Offset(width*.74f, height/2f)) }
            repeat(4) { cards.performTouchInput { moveBy(Offset(-width*.032f, 0f),32) }; record(1) }
            val before = changed()
            repeat(10) {
                cards.performTouchInput { moveBy(Offset(-width*.019f, 0f),32) }
                record(1)
            }
            File(requireNotNull(System.getProperty("lajur.previews")), "counter").writeText("active="+androidx.compose.runtime.Recomposer.runningRecomposers.value.size + " before=" + before + " after=" + changed())
            cards.performTouchInput { up() }
            record(23)
            tap("folio-front")
            record(25)
            tap("folio-enlarge")
            record(31)
            val inspected=ui.onNodeWithTag("inspect-card")
            inspected.performTouchInput { down(Offset(width*.8f,height*.44f)) }
            repeat(12) {
                inspected.performTouchInput { moveBy(Offset(-width*.023f, height*.017f),32) }
                record(1)
            }
            inspected.performTouchInput { up() }
            record(21)
            tap("inspect-card")
            record(30)
            tap("inspect-next")
            record(24)
            val book=requireNotNull(ui.activity.model.state.value.ledger)
            val sequence=book.sortedAccounts(ui.activity.model.state.value.accountSort)
            for (i in sequence.indices) {
                if(ui.onAllNodesWithTag("cash-fan").fetchSemanticsNodes().isNotEmpty()) {
                    tap("cash-fan")
                    record(24)
                    tap("cash-fan")
                    record(16)
                    break
                }
                tap("inspect-next")
                record(18)
            }
            tap("inspect-close")
            record(16)
            tap("Accounts")
            record(35)
            tap("portfolio-summary")
            record(32)
            tap("wallet-toggle")
            record(25)
            openFan(ui.onNodeWithTag("wallet-deck"))
            tap("Journal")
            record(35)
            tap("journal-kinds")
            record(18)
            tap("quick-Expense")
            record(24)
            tap("journal-summary")
            record(33)
            tap("Analysis")
            record(35)
            tap("period-picker-back")
            record(30)
            tap("add")
            record(28)
            tap("Income")
            record(21)
            tap("Transfer")
            record(21)
            tap("Expense")
            record(18)
            for (digit in "1234500") {
                ui.onNodeWithTag("amount").performTextInput(digit.toString())
                record(6)
            }
            record(18)
            tap("close")
            record(35)
        } finally { ui.mainClock.autoAdvance=true }
    }
}
