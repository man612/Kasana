package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.dp
import java.io.File
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** A static catalogue of real composables. Only synthetic data, no live book or remote services. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class,sdk=[35],qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
class ComponentSheetTest {
    @get:Rule val ui = motionComposeRule()

    @Test fun examples() {
        val model = ui.activity.model
        ui.waitUntil(20000) { model.state.value.firstRun }
        val book = ui.activity.assets.open("ledger.json").bufferedReader().use { parseLedger(it.readText()) }
        ui.runOnIdle { model.update { copy(ledger=book,firstRun=false,english=false) } }
        val month = book.months.first()
        val account = book.activeBalances().keys.first()
        val entry = book.entries.first()
        val output = File(requireNotNull(System.getProperty("lajur.previews")), "sheet")
        output.mkdirs()
        val current = mutableStateOf<@Composable ColumnScope.() -> Unit>({})
        val dark = mutableStateOf(true)
        val page = mutableStateOf("")
        ui.runOnIdle {
            ui.activity.setContent {
                val theme = Style(dark.value, false, tone = SurfaceTone.Graphite)
                CompositionLocalProvider(LocalStyle provides theme, LocalReducedMotion provides true) {
                    Box(Modifier.fillMaxSize()) {
                        key(page.value, dark.value) {
                            Column(Modifier.fillMaxWidth().testTag("specimen").background(theme.canvas)
                                .padding(LajurSpacing.inset),
                                verticalArrangement = Arrangement.spacedBy(LajurSpacing.item), content = current.value)
                        }
                    }
                }
            }
        }
        fun example(name: String, graphiteOnly: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
            for (night in if (graphiteOnly) listOf(true) else listOf(true, false)) {
                ui.runOnIdle { page.value = name; dark.value = night; current.value = content }
                val node = ui.onNodeWithTag("specimen").assertIsDisplayed()
                val bounds = node.fetchSemanticsNode().boundsInRoot
                ui.runOnIdle {
                    val view = ui.activity.window.decorView
                    assertTrue(name, bounds.height > 32 && bounds.bottom < view.height)
                    val bitmap = Bitmap.createBitmap(bounds.width.toInt(), bounds.height.toInt(), Bitmap.Config.ARGB_8888)
                    val canvas = Canvas(bitmap)
                    canvas.translate(-bounds.left, -bounds.top)
                    view.draw(canvas)
                    val mode = if (night) "dark" else "light"
                    File(output, "$name-$mode.png").outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    bitmap.recycle()
                }
            }
        }
        example("actions") {
            Action("Simpan perubahan", Modifier.fillMaxWidth().testTag("save"), primary = true) {}
            Action("Batalkan", Modifier.fillMaxWidth()) {}
            IntentAction("Hapus transaksi", Modifier.fillMaxWidth(), ActionIntent.Destructive, true) {}
            Action("Simpan perubahan", Modifier.fillMaxWidth().testTag("disabled"), primary = true, enabled = false) {}
        }
        ui.onNodeWithTag("save").assertHeightIsAtLeast(48.dp).assertHasClickAction()
        ui.onNodeWithTag("disabled").assertIsNotEnabled()
        example("inputs") {
            TextEntry("", "Nama rekening", "account-name") {}
            TextEntry("Tabungan utama", "Nama rekening", "account-filled") {}
            Field("A", "Nama kategori", "name", caption = true, issue = "Masukkan minimal dua huruf.") {}
        }
        ui.onNodeWithTag("account-name").assertHeightIsAtLeast(52.dp)
        example("note") { MultilineField("Servis motor\nGanti oli dan kampas rem", "Catatan", "note") {} }
        example("amount") { Field("1250000", "Nominal", "amount", numeric = true) {} }
        example("choices") {
            ChoiceSegments(listOf("Minggu", "Bulan", "Tahun"), 1, { "segment-$it" }) {}
            KindTrack(Kind.Expense, includeAll = true) {}
        }
        ui.onNodeWithTag("segment-1").assertIsSelected().assertHeightIsAtLeast(LajurSpacing.touchTarget)
        example("toggles") {
            CatalogGroup {
                CatalogRow("Harian", mode = RowMode.Check(true), open = {})
                SheetRule()
                CatalogRow("Pribadi", mode = RowMode.Check(false), open = {})
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label("Pengingat", modifier = Modifier.weight(1f))
                SmallToggle(true, true, "toggle", "Pengingat") {}
            }
        }
        example("icons") {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (icon in listOf(LajurGlyph.Wallet, LajurGlyph.Banknote, LajurGlyph.Chart, LajurGlyph.Vehicle, LajurGlyph.Gear)) {
                    LajurIconButton(icon.name, {}) { LajurIcon(icon, style.text, Modifier.size(22.dp)) }
                }
            }
        }
        example("type") {
            Card {
                Label("Pengeluaran", 22, true)
                Label("Ringkasan bulan ini", 15, true)
                ValuePair("Rp350.000") { Label("Transportasi", 14) }
                Label("Terakhir diperbarui hari ini", 13, color = style.muted)
            }
        }
        example("money") {
            BookBalanceAmount(18350000L.toBigInteger(), 32)
            FittedRollingMoney(-35000L, 20, style.red)
            FittedRollingMoney(1250000L, 20, style.green, signed = true)
        }
        example("account") {
            BookAccountLine(account.name, "Tabungan", 1250000L, "account", {}) { AccountMark(account) }
            BookJournalRow(JournalItem("Makan siang", -35000L, true), "row",
                { Entity(entry.category) }, {}) { Label("Hari ini", 13, color = style.muted) }
        }
        example("journal") {
            JournalDayHeading(entry.date, book.asOf, entry.signed.toBigInteger(), 1, false)
            EntryLine(entry, model)
        }
        example("layers") { AccountLayers(AccountMix(book.activeBalances()), Modifier.fillMaxWidth()) }
        example("wallet") { WalletDeck(book, AccountSort.Auto, model, false) }
        example("privacy") { WalletVisibility(false) {}; WalletVisibility(true) {} }
        example("stamps") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                repeat(3) { DueStamp(book.asOf.plusDays(it.toLong()), listOf(style.blue, style.green, style.red)[it], Modifier) }
            }
        }
        example("bars") {
            Meter(675000, 1000000, style.blue)
            RatioRail(listOf(.45 to style.blue, .3 to style.green, .25 to style.chartAmber), Modifier.fillMaxWidth().height(12.dp))
        }
        example("trend") { Trend(month, Modifier.fillMaxWidth().height(156.dp)) }
        example("flow") { CashFlow(month, book, model) }
        example("folio") { BalanceFolio(month, book, AccountSort.Auto, model) }
        example("recent") { RecentActivity(month, book, model, 3) }
        example("activity") { ActivityMap(book.journalResult(model.state.value.journalQuery(book)), book, book.asOf, false, {}, {}) }
        example("empty") { EmptyPanel(LajurGlyph.Wallet, "Belum ada rekening", "Tambahkan rekening pertama.", scene = BookScene.Pocket) }
        example("confirmation") { Confirmation("Hapus transaksi?", "Periksa transaksi yang dipilih.",
            "Batal", "Hapus", "remove", true, false, {}, subject = "Makan siang") {} }
        example("garage-actions", true) {
            GarageAction("Simpan kendaraan", "garage-save", R.drawable.garage_check) {}
            GarageAction("Simpan kendaraan", "garage-disabled", R.drawable.garage_check, false) {}
            GarageAction("Hapus kendaraan", "garage-delete", R.drawable.garage_trash_2, intent = ActionIntent.Destructive) {}
        }
        ui.onNodeWithTag("garage-save").assertHeightIsAtLeast(56.dp)
        ui.onNodeWithTag("garage-disabled").assertIsNotEnabled()
        example("garage-type", true) { GarageKinds(VehicleType.Motorcycle) {} }
        example("garage-input", true) {
            GarageInput("Nama kendaraan", "Motor pagi", "Nama", "name") {}
            GarageFormCard {
                GarageMenuRow("Metode nilai", "Nilai manual", "method", false) {}
                GarageHairline()
                GarageLine("Harga beli", "22000000", "Rp0", "cost", money = true) {}
            }
        }
        example("garage-filter", true) { GaragePillTabs(listOf("Nilai kini", "Sejak beli"), 0, "basis") {} }
        assertSame(book, model.state.value.ledger)
    }
}
