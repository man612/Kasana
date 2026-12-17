package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Host geometry/semantics witness at 320 logical dp, not an OEM gesture inset test. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
class PreviewNarrowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()

    @Test fun narrowLocalizedShellKeepsEachDestinationAndDirectAdd() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
        ui.onNodeWithTag("balance").assertIsDisplayed()
        ui.onNodeWithText("Rp101.288.000").assertExists()
        ui.onNodeWithTag("Dashboard").assertIsSelected()
        val tabs = Tab.entries.map { tab ->
            ui.onNodeWithTag(tab.name).assertIsDisplayed().assertHasClickAction()
                .fetchSemanticsNode().boundsInRoot
        }
        val add = ui.onNodeWithTag("add").assertIsDisplayed().assertHasClickAction()
            .fetchSemanticsNode().boundsInRoot
        (tabs + add).forEach {
            assertTrue("Touch zone too small or clipped: $it", it.width >= 47f && it.height >= 47f)
        }
        tabs.zipWithNext().forEach { (first, second) -> assertTrue(first.right <= second.left + 1f) }
        assertTrue("Add must remain separate from navigation", tabs.last().right < add.left)
        capture("dashboard-dark-id-320")
        ui.onNodeWithTag("Journal").performTouchInput { click() }.assertIsSelected()
        ui.onNodeWithTag("search").assertIsDisplayed()
        capture("journal-dark-id-320")
        ui.onNodeWithTag("add").performTouchInput { click() }
        ui.onNodeWithTag("amount").assertIsDisplayed()
        ui.onNodeWithTag("save").assertIsNotEnabled()
    }

    private fun capture(name: String) {
        val image = ui.runOnIdle {
            val root = ui.activity.window.decorView
            assertEquals(320, root.width)
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        try {
            val file = File(requireNotNull(System.getProperty("lajur.previews")), "$name.png")
            file.parentFile?.mkdirs()
            file.outputStream().use { assertTrue(image.compress(Bitmap.CompressFormat.PNG, 100, it)) }
        } finally {
            image.recycle()
        }
    }
}
