package id.lajur.lab

import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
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
// Same isolated sample store as the other render suites. Running this class
// first on a JVM must not ask the platform for AndroidKeyStore.
@Config(application = RenderBookApplication::class, sdk = [35], qualifiers = "in-rID-w320dp-h740dp-port-night-mdpi")
class PreviewNarrowTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    @get:Rule val scenarioName = org.junit.rules.TestName()
    @org.junit.Before fun trackSamplePanels() {
        if (System.getenv("LAJUR_AUDIT_DIR") != null)
            ui.runOnUiThread { ui.activity.recordPanelVisits(javaClass.simpleName+"."+scenarioName.methodName) }
    }

    private fun bounds(tag: String) = ui.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun openSample() {
        ui.waitUntil(20_000) { ui.activity.model.state.value.firstRun }
        ui.runOnIdle { ui.activity.model.exploreSample(includeExamples=false) }
        ui.waitUntil(20_000) { ui.activity.model.state.value.ledger != null }
    }

    @Test fun emblemAndLabelKeepTheirTravelScaleStaggerAndReducedMotion() {
        openSample()
        val progress = mutableFloatStateOf(0f)
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalIconProgress provides progress, LocalBeat provides 2,
                    LocalDensity provides Density(1f), LocalReducedMotion provides false) {
                    Column(Modifier.fillMaxSize().padding(24.dp)) {
                        Spacer(Modifier.size(50.dp).componentEntrance(0, emblem = true).testTag("emblem"))
                        Spacer(Modifier.size(50.dp).componentEntrance(3).testTag("label"))
                        CompositionLocalProvider(LocalReducedMotion provides true) {
                            Spacer(Modifier.size(50.dp).componentEntrance(0, emblem = true).testTag("still"))
                        }
                    }
                }
            }
        }
        for (t in listOf(0f, .18f, .55f, .79f, 1f)) {
            ui.runOnIdle { progress.floatValue = t }
            ui.waitForIdle()
            val icon = Motion.revealGeometry(componentPhase(t, 2), 0)
            val label = Motion.revealGeometry(componentPhase(t, 5), 0)
            assertEquals(50f * (.68f + .32f * icon), bounds("emblem").width, .1f)
            assertEquals(49f + 13f * (1f - icon), bounds("emblem").center.y, .1f)
            assertEquals(99f + 8f * (1f - label), bounds("label").center.y, .1f)
            assertEquals(149f, bounds("still").center.y, .1f)
            assertEquals(50f, bounds("still").width, .1f)
        }
    }

    @Test fun portfolioWeaveKeepsBothDiagonalsAtFractionalDensity() {
        openSample()
        val theme = Style(dark = false, english = false)
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1.75f)) {
                    Box(Modifier.fillMaxSize()) {
                        Spacer(Modifier.size(120.dp, 80.dp).testTag("weave")
                            .background(theme.card).portfolioWeave(theme))
                    }
                }
            }
        }
        val origin = bounds("weave").topLeft
        val bitmap = ui.runOnIdle {
            val root = ui.activity.window.decorView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        try {
            // 5 dp is 8.75 px here. Four pitches land exactly 35 px apart.
            // Sample away from the rim and crossings, including the far edge.
            fun ink(x: Int, y: Int) =
                bitmap.getPixel(origin.x.toInt() + x, origin.y.toInt() + y) != theme.card.toArgb()
            for (x in 20..195 step 35) {
                assertTrue("downstroke at $x", ink(x, 20))
                assertTrue("upstroke at $x", ink(x, 49))
                assertTrue("gap at $x", !ink(x, 25))
            }
        } finally {
            bitmap.recycle()
        }
    }

    @Test fun narrowPortfolioSeparatesEqualPositiveAndNegativeSubtotals() {
        openSample()
        val book=ui.activity.model.state.value.ledger!!
        val sample=book.copy(entries=emptyList(),planned=emptyList(),bills=emptyList(),accounts=listOf(
            book.accounts[0].copy(name="BCA · Cadangan operasional",opening=123456789012L),
            book.accounts[1].copy(name="Kartu kredit",opening=-123456789012L)
        ))
        val theme=Style(dark=false,english=false)
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides theme,LocalDensity provides Density(1f,1.3f)) {
                    Column(Modifier.fillMaxSize().background(theme.canvas).padding(14.dp)) {
                        AccountPortfolio(sample) {}
                    }
                }
            }
        }
        ui.onNodeWithTag("portfolio-summary").performClick()
        val first=bounds("share-"+sample.accounts.first().id)
        val last=bounds("share-"+sample.accounts.last().id)
        assertTrue(first.height>=48f && last.height>=48f && first.bottom<last.top)
        assertTrue(last.bottom<740f && last.right<=306f)
        // The rolling amount provides one accessible value over a painted
        // BasicText. Query the user-facing tree, not both implementation nodes.
        ui.onAllNodesWithText("Rp0").assertCountEquals(1)
        // Balance is readable outside the smaller, independent breakdown target.
        ui.onNodeWithText("Rp0").assertIsDisplayed()
        ui.onNodeWithTag("portfolio-summary").assertHasClickAction().assertIsDisplayed()
            .assert(hasText("Porsi saldo positif"))
        ui.onNodeWithTag("share-"+sample.accounts.first().id).assert(hasText("Rp123.456.789.012"))
        ui.onNodeWithTag("share-"+sample.accounts.last().id).assert(hasText("−Rp123.456.789.012"))
        capture("accounts-mixed-id-320")
    }

    @Test fun compactMenuAndClockKeepDistinctTouchTargets() {
        openSample()
        val model=ui.activity.model
        val today=model.state.value.ledger!!.asOf
        ui.onNodeWithTag("directory").performClick()
        ui.onNodeWithTag("menu-search").assertIsDisplayed()
        capture("directory-dark-id-320")
        ui.onNodeWithTag("menu-list").performScrollToNode(hasTestTag("feature-Categories"))
        ui.onNodeWithTag("feature-Categories").assertIsDisplayed()
        ui.onNodeWithTag("menu-search").assertIsDisplayed()
        ui.onNodeWithTag("close").performClick()
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("entry-date").performClick()
        val one=bounds("date-"+today.withDayOfMonth(1))
        val two=bounds("date-"+today.withDayOfMonth(2))
        assertTrue(one.width>=48f && one.height>=48f && one.right<=two.left)
        ui.onNodeWithTag("date-$today").assertIsSelected()
        ui.onNodeWithTag("date-apply").assertIsDisplayed()
        capture("calendar-compact-id-320")
    }

    @Test fun longRowsStackBeforeSqueezingNamesOrLosingDigits() {
        openSample()
        val model = ui.activity.model
        val row = model.state.value.ledger!!.entries.first { it.isCashFlow }
        val note = "Pembayaran biaya pemeliharaan kendaraan operasional untuk bulan Desember"
        val sample = row.copy(note=note, signed=-123456789012L)
        val theme = Style(dark=true,english=false)
        ui.runOnIdle {
            ui.activity.setContent {
                CompositionLocalProvider(LocalStyle provides theme, LocalDensity provides Density(1f,1.5f)) {
                    Column(Modifier.fillMaxSize().background(theme.canvas).padding(16.dp)) {
                        Label("Transaksi",17,true)
                        EntryLine(sample,model)
                        Hairline()
                        CatalogRow("Rekening operasional", "Tabungan", 123456789012L, glyph=LajurGlyph.Group)
                    }
                }
            }
        }
        val label = ui.onNodeWithText(note,useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        val money = ui.onNodeWithText("−Rp123.456.789.012",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        assertTrue(label.bottom <= money.top)
        assertTrue(money.right <= 304f && money.left >= 16f)
        assertTrue(money.height <= 36f)
        ui.onNodeWithText("Rp123.456.789.012").assertIsDisplayed()
        capture("rows-long-id-320")
    }

    @Test fun enlargedTextKeepsEditorChoicesAndFooterSeparate() {
        openSample()
        ui.runOnIdle {
            val model = ui.activity.model
            ui.activity.setContent {
                CompositionLocalProvider(LocalDensity provides Density(1f,1.5f)) { LabApp(model) }
            }
        }
        ui.onNodeWithTag("add").performClick()
        ui.onNodeWithTag("amount").performTextInput("125000")
        ui.onNodeWithTag("save").assertIsDisplayed().assertIsEnabled()
        capture("editor-large-text-id-320")
        ui.onNodeWithTag("other").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("source").bottom <= bounds("other").top)
        assertTrue(bounds("other").bottom <= bounds("save").top)
        ui.onNodeWithTag("note").performScrollTo().performTextInput("Pembayaran rekening rumah")
        ui.onNodeWithTag("save").assertIsDisplayed()
        assertEquals("125000", ui.activity.model.state.value.draft!!.digits)
        assertEquals("Pembayaran rekening rumah", ui.activity.model.state.value.draft!!.note)
        ui.waitForIdle()
        val gap = bounds("save").top - bounds("note").bottom
        assertTrue("Keep note and Save separate after wrapping: $gap", gap >= 11f)
        val key = ui.onNodeWithText("Pembayaran",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        val value = ui.onNodeWithText("Transfer bank",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        assertTrue(key.bottom <= value.top)
        capture("editor-note-large-id-320")
    }

    @Test fun narrowLocalizedShellKeepsEachDestinationAndDirectAdd() {
        openSample()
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
        assertTrue(bounds("toolbar").height <= 60f)
        assertTrue(bounds("period-picker").right <= bounds("directory").left)
        assertTrue(bounds("toolbar").bottom <= bounds("balance").top)
        capture("dashboard-dark-id-320")
        ui.onNodeWithTag("Journal").performTouchInput { click() }.assertIsSelected()
        ui.onNodeWithTag("search").assertIsDisplayed()
        ui.onNodeWithTag("journal-kinds").performTouchInput { click() }
        val chips = listOf("quick-all","quick-Expense","quick-Income","quick-Transfer").map { bounds(it) }
        chips.forEach { assertTrue(it.width >= 48f && it.height >= 48f) }
        chips.zipWithNext().forEach { (a,b) -> assertTrue(a.right <= b.left) }
        assertTrue(bounds("search").right <= bounds("journal-filters").left)
        assertTrue(ui.onNodeWithTag("journal-count",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot.bottom < 360f)
        capture("journal-dark-id-320")
        ui.onNodeWithTag("workspace").performScrollToIndex(8)
        ui.onNodeWithTag("directory").assertIsDisplayed().assertHasClickAction()
        capture("journal-scroll-id-320")
        ui.onNodeWithTag("add").performTouchInput { click() }
        ui.onNodeWithTag("amount").assertIsDisplayed()
        ui.onNodeWithTag("save").assertIsNotEnabled()
        ui.onNodeWithTag("amount").performTextInput("123456789012")
        val run = ui.onNodeWithTag("amount-run",useUnmergedTree=true).fetchSemanticsNode().boundsInRoot
        assertEquals(bounds("amount").center.x, run.center.x, 2f)
        assertTrue(bounds("source").right <= bounds("other").left)
        assertEquals(bounds("source").height,bounds("other").height,1f)
        assertTrue(bounds("note").bottom <= bounds("save").top)
        assertTrue(bounds("create-more").right <= bounds("save").left)
        ui.onNodeWithTag("more-options").performScrollTo().performClick()
        ui.onNodeWithTag("planned-toggle").performScrollTo().assertIsDisplayed()
        assertTrue(bounds("planned-toggle").bottom <= bounds("create-more").top)
        ui.onNodeWithTag("planned-toggle").assertContentDescriptionEquals("Terencana")
        ui.onNodeWithTag("more-options").performScrollTo().performClick()
        ui.onNodeWithTag("amount").performScrollTo()
        ui.onNodeWithTag("create-more").assertContentDescriptionEquals("Buat lagi").performClick()
        assertTrue(ui.activity.model.state.value.createMore)
        capture("editor-long-id-320")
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
            image.writeCapture(file)
            assertTrue(file.length()>0)
        } finally {
            image.recycle()
        }
    }
}
