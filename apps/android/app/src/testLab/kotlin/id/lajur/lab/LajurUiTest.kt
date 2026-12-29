package id.lajur.lab

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = RenderBookApplication::class, sdk = [35],
    qualifiers = "in-rID-w390dp-h844dp-port-night-mdpi")
class LajurUiTest {
    @get:Rule val ui = motionComposeRule()

    // One fake library, no edits to either feature and no second clickable.
    @Test fun scopedAdapterReplacesBothButtonFamiliesAndPreservesEvents() {
        val events = mutableListOf<String>()
        val kit = object : LajurUi() {
            @Composable override fun Action(
                title: String, modifier: Modifier, intent: ButtonIntent, variant: ButtonVariant,
                enabled: Boolean, onClick: () -> Unit, icon: (@Composable () -> Unit)?,
                original: @Composable () -> Unit
            ) {
                Box(modifier.height(64.dp).motionClick(enabled, onClick = onClick)) {
                    Label("kit-$title")
                }
            }
        }
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides Style(true, false), LocalReducedMotion provides true) {
                    Column {
                        CompositionLocalProvider(LocalLajurUi provides kit) {
                            Action("Buku", Modifier.testTag("book")) { events.add("book") }
                            GarageAction("Mobil", "garage") { events.add("car") }
                            GarageAction("Motor", "off", enabled = false) { events.add("bad") }
                        }
                        Action("Asli", Modifier.testTag("base")) { events.add("base") }
                    }
                }
            }
        }
        ui.onNodeWithText("kit-Buku").assertExists()
        ui.onNodeWithText("kit-Mobil").assertExists()
        ui.onNodeWithTag("book").assertHeightIsEqualTo(64.dp).performClick()
        ui.onNodeWithTag("garage").assertHeightIsEqualTo(64.dp).performClick()
        ui.onNodeWithTag("off").assertIsNotEnabled()
        ui.onNodeWithText("Asli").assertExists()
        ui.onNodeWithTag("base").assertHeightIsEqualTo(48.dp)
        ui.runOnIdle { assertEquals(listOf("book", "car"), events) }
    }

    @Test fun metricsAndSlotsReachSeparateEditors() {
        val kit = object : LajurUi(metrics = UiMetrics(fieldHeight = 70.dp, prominentHeight = 70.dp)) {
            @Composable override fun Content(part: UiPart, content: @Composable () -> Unit) {
                if (part == UiPart.TextField) Column(Modifier.testTag("text-slot")) { content() }
                else content()
            }
        }
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides Style(true, false),
                    LocalReducedMotion provides true, LocalLajurUi provides kit) {
                    Column {
                        TextEntry("", "Nama", "account") {}
                        GarageInput("Nama kendaraan", "Motor", "Nama", "vehicle") {}
                    }
                }
            }
        }
        ui.onAllNodesWithTag("text-slot", useUnmergedTree = true).assertCountEquals(2)
        ui.onNodeWithTag("vehicle").assertHeightIsAtLeast(70.dp)
        ui.onNodeWithTag("account").assertHeightIsAtLeast(70.dp)
    }

    @Test fun motionScaleIsAppliedOnceAndCannotUndoReducedMotion() {
        val clock = MotionClock()
        clock.animator = 1f
        clock.preferences.profile = MotionProfile.System
        clock.designScale = .75f
        assertEquals(.75f, clock.scaleFactor, .0001f)
        clock.preferences.profile = MotionProfile.Quick
        assertEquals(Motion.QuickScale * .75f, clock.scaleFactor, .0001f)
        clock.preferences.profile = MotionProfile.Reduced
        assertEquals(0f, clock.scaleFactor, .0001f)
        clock.preferences.profile = MotionProfile.System
        clock.animator = 0f
        assertEquals(0f, clock.scaleFactor, .0001f)
    }
}
