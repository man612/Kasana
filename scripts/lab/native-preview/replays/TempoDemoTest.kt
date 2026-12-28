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
class TempoDemoTest {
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
            fun tap(tag:String) { ui.onNodeWithTag(tag).performClick() }
            record(20)
            tap("Accounts")
            record(58)
            tap("portfolio-summary")
            record(46)
            tap("Journal")
            record(58)
            tap("journal-kinds")
            record(18)
            tap("quick-Expense")
            record(45)
            tap("Analysis")
            record(62)
            tap("period-picker-back")
            record(55)
            tap("directory")
            record(57)
            tap("close")
            record(36)
            tap("add")
            record(59)
            tap("Income")
            record(38)
            tap("Transfer")
            record(38)
            tap("Expense")
            record(38)
            for (digit in "125000") {
                ui.onNodeWithTag("amount").performTextInput(digit.toString())
                record(9)
            }
            record(26)
            tap("close")
            record(55)
            tap("close")
            record(54)
        } finally { ui.mainClock.autoAdvance=true }
    }
}
