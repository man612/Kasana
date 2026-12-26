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
class PrismDemoTest {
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
            repeat(count*2) {
                ui.mainClock.advanceTimeBy(16)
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
            record(12)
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
            tap("inspect-close")
            record(16)
            tap("Accounts")
            record(35)
            tap("portfolio-summary")
            record(32)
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
