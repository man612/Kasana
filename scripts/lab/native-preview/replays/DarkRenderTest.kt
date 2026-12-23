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
class DarkRenderTest {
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

    @Test fun surfaces() {
        start()
        fun tap(id:String) { ui.onNodeWithTag(id).performClick(); ui.waitForIdle() }
        fun panel(id:Panel) {
            ui.runOnIdle { ui.activity.model.update {
                val book=requireNotNull(ledger)
                copy(panel=id,selectedAccountId=book.accounts.first().id,receipt=if(id==Panel.Receipt)book.entries.first() else null)
            } }
            capture("sheet-"+id)
            ui.runOnIdle { ui.activity.model.update {copy(panel=null,receipt=null)} }
            ui.waitForIdle()
        }
        for(id in listOf(Panel.Trend,Panel.Planned,Panel.AccountDetail,Panel.Receipt,Panel.Filters)) panel(id)
        capture("dark-dashboard")
        ui.onNodeWithTag("workspace").performTouchInput { swipeUp() }
        capture("dark-schedule")
        for (tab in listOf("Accounts","Journal","Analysis")) {
            tap(tab)
            capture("dark-"+tab)
            if(tab=="Accounts") { ui.onNodeWithTag("workspace").performTouchInput { swipeUp() }; capture("fluid-assets"); ui.onNodeWithTag("workspace").performScrollToIndex(0) }
            if(tab=="Accounts") { tap("portfolio-summary"); capture("dark-breakdown") }
            if(tab=="Journal") { tap("journal-summary"); capture("dark-cash") }
            if(tab=="Analysis") { tap("period-picker-back"); capture("dark-month") }
        }
        tap("directory")
        capture("dark-menu")
        tap("close")
        tap("add")
        capture("dark-template")
        ui.onNodeWithTag("amount").performTextInput("1234500")
        capture("fluid-amount")
        tap("close")
        capture("fluid-confirm")
    }
}
