package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowDialog
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w390dp-h844dp-port-night-mdpi")
class LabRenderTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    private fun start() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        ui.onNodeWithTag("balance").assertIsDisplayed()
        ui.onNodeWithText("Rp101,288,000").assertExists()
    }

    // Software capture of the actual activity content. Not physical pixels or an optical shader test.
    private fun capture(name: String, dialog: Boolean = false) {
        ui.waitForIdle()
        val bitmap = ui.runOnIdle {
            val root = if (dialog) {
                val current = requireNotNull(ShadowDialog.getLatestDialog())
                check(current.isShowing)
                requireNotNull(current.window).decorView
            } else ui.activity.window.decorView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        val colors = mutableSetOf<Int>()
        for (y in 0 until bitmap.height step 4) for (x in 0 until bitmap.width step 4) colors.add(bitmap.getPixel(x, y))
        assertTrue("Empty render: $name", colors.size >= 16)
        val target = File(requireNotNull(System.getProperty("lajur.previews")), "$name.png")
        target.parentFile?.mkdirs()
        target.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        bitmap.recycle()
    }

    @Test fun actualDestinationsAndTheme() {
        start()
        ui.runOnIdle { ui.activity.model.update { copy(dark = true) } }
        capture("dashboard-dark-390")
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("theme").performClick()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("balance").assertIsDisplayed()
        assertEquals(false, ui.activity.model.state.value.dark)
        capture("dashboard-light-390")
        for (tab in listOf(Tab.Accounts, Tab.Journal, Tab.Analysis)) {
            ui.onNodeWithTag(tab.name).performClick().assertIsSelected()
            capture(tab.name + "-light-390")
        }
    }

    @Test fun sharedBalanceExerciseIsIsolated() {
        start()
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("trial").performScrollTo().performClick()
        ui.onNodeWithTag("trial-balance").assertTextEquals("Rp1.250.000")
        ui.onNodeWithTag("trial-apply").assertIsNotEnabled()
        capture("lajur-shared-before", dialog = true)
        ui.onNodeWithTag("trial-amount").performTextInput("12500")
        ui.onNodeWithTag("trial-apply").assertIsEnabled().performClick()
        ui.onNodeWithTag("trial-balance").assertTextEquals("Rp1.237.500")
        capture("lajur-shared-after", dialog = true)
        ui.onNodeWithTag("trial-apply").assertIsNotEnabled()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithText("Rp101,288,000").assertExists()
    }

    @Test fun pickerPreservesAmountAndSavePublishesOnce() {
        start()
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("save").assertIsNotEnabled()
        capture("editor-amount", dialog = true)
        ui.onNodeWithTag("amount").performTextInput("12500")
        ui.onNodeWithTag("source").performClick()
        ui.onNodeWithTag("pickerSearch").performTextInput("Jago")
        capture("account-picker", dialog = true)
        ui.onNodeWithText("Jago - Dana darurat").performClick()
        ui.onNodeWithTag("amount").assertTextContains("12500")
        ui.onNodeWithTag("save").assertIsEnabled().performClick()
        ui.waitUntil(20_000) { ui.activity.model.state.value.saved }
        val ledger = requireNotNull(ui.activity.model.state.value.ledger)
        assertEquals(573, ledger.entries.size)
        assertEquals(101275500L, ledger.balances.values.sum())
        assertEquals(32487500L, ledger.balances[ledger.accounts[1]])
        ui.onNodeWithTag("saved").assertIsDisplayed()
    }
}
