package id.lajur.lab

import id.lajur.mobile.BalanceTrial
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.window.SecureFlagPolicy
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private fun Style.title(panel: Panel): String = when (panel) {
    Panel.Directory -> "Lajur. Lab"
    Panel.Trend -> invoke("Detail tren", "Explore trend")
    Panel.Bills -> invoke("Jadwal pembayaran", "Payment schedule")
    Panel.Receipt -> invoke("Detail transaksi", "Transaction details")
    Panel.Editor -> invoke("Tambah transaksi", "Add transaction")
    Panel.Source -> invoke("Akun", "Account")
    Panel.Destination -> invoke("Tujuan", "Destination")
    Panel.Category -> invoke("Kategori", "Category")
    Panel.Payment -> invoke("Pembayaran", "Payment")
    Panel.Discard -> invoke("Buang draf?", "Discard draft?")
    Panel.Lab -> "Design Lab"
    Panel.Trial -> invoke("Simulasi saldo", "Balance trial")
}

@Composable
internal fun Overlay(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val panel = requireNotNull(session.panel)
    val settings = session.tuning
    val exit = { model.update { back() } }
    val opaque = settings.solid || Build.VERSION.SDK_INT < 31
    val title = s.title(panel)
    // Only panel changes nudge the visual layer; typing and IME layout never start a resize spring.
    val reveal = remember { Animatable(0f) }
    LaunchedEffect(panel) {
        reveal.snapTo(0f)
        reveal.animateTo(1f, spring(dampingRatio = .95f, stiffness = 560f))
    }
    // One platform dialog owns IME, focus and Back. Pickers replace content, never nest windows.
    Dialog(onDismissRequest = exit, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, securePolicy = SecureFlagPolicy.SecureOn
    )) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND) }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .25f)).testTag("backdrop"),
            contentAlignment = Alignment.BottomCenter) {
            Box(Modifier.matchParentSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = exit)
                .clearAndSetSemantics { })
            Column(Modifier.safeDrawingPadding().imePadding().padding(8.dp).widthIn(max = 560.dp).fillMaxWidth()
                .graphicsLayer {
                    translationY = (1f - reveal.value).coerceIn(0f, 1f) * 10.dp.toPx()
                }
                .clip(RoundedCornerShape(settings.radius.dp))
                .background(s.popup.copy(alpha = if (opaque) 1f else settings.opacity / 100f))
                .drawWithContent {
                    drawContent()
                    if (!opaque) drawLine(Color.White.copy(.28f), Offset(0f, .5f), Offset(size.width * .72f, .5f), 1.dp.toPx())
                }
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .testTag("sheet").semantics { paneTitle = title }
                .padding(horizontal = 16.dp, vertical = 12.dp)
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Label(title, 19, true, modifier = Modifier.weight(1f).semantics { heading() })
                    val close = s("Tutup", "Close")
                    Action("×", Modifier.width(48.dp).testTag("close").semantics { contentDescription = close },
                        enabled = !session.saving, onClick = exit)
                }
                Spacer(Modifier.height(8.dp))
                key(panel) {
                    Column(Modifier.weight(1f, fill = false)
                        .then(if (panel == Panel.Trial) Modifier else Modifier.verticalScroll(rememberScrollState()))
                        .padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (panel) {
                            Panel.Directory -> {
                                Label(s("Data simulasi · tanpa koneksi", "Synthetic data · offline"), color = s.muted)
                                Tab.entries.forEach { tab ->
                                    Action(s.tab(tab), Modifier.fillMaxWidth(), tab == session.tab) {
                                        model.update { copy(tab = tab, panel = null, saved = false) }
                                    }
                                }
                                Action(s("Ganti tema", "Switch theme"), Modifier.fillMaxWidth().testTag("theme")) {
                                    model.update { copy(dark = !s.dark) }
                                }
                                Action("Design Lab", Modifier.fillMaxWidth().testTag("lab")) {
                                    model.update { copy(panel = Panel.Lab) }
                                }
                                Action(s.title(Panel.Trial), Modifier.fillMaxWidth().testTag("trial")) {
                                    model.update { copy(panel = Panel.Trial) }
                                }
                            }
                            Panel.Trial -> BalanceTrial(s.dark, s.english)
                            Panel.Editor -> Editor(requireNotNull(session.draft), ledger, model, session.saving)
                            Panel.Discard -> {
                                Label(s("Perubahan ini belum disimpan.", "Your changes have not been saved."))
                                Action(s("Lanjut mengisi", "Keep editing"), Modifier.fillMaxWidth(), true, onClick = exit)
                                Action(s("Buang draf", "Discard draft"), Modifier.fillMaxWidth().testTag("discard")) {
                                    model.update { copy(panel = null, draft = null, original = null) }
                                }
                            }
                            Panel.Trend -> Explorer(ledger, session.offset)
                            Panel.Bills -> ledger.bills.forEach { bill ->
                                Card {
                                    Label(s.day(bill.due) + " " + bill.due.year, color = s.muted)
                                    Label(bill.name, 15, true)
                                    Label(s.money(bill.amount), 20, true)
                                }
                            }
                            Panel.Receipt -> requireNotNull(session.receipt).let { e ->
                                Label(e.note.ifEmpty { e.category.name }, 18, true)
                                Label(s.money(e.signed, true), 28, true)
                                Label(s.day(e.date) + " " + e.date.year)
                                Label(e.account.name + " · " + s.payment(e.payment))
                                Label(e.category.name, color = s.muted)
                            }
                            Panel.Lab -> Lab(settings, model)
                            else -> Picker(panel, requireNotNull(session.draft), ledger, model)
                        }
                    }
                }
                if (panel == Panel.Editor) {
                    if (session.saveFailed) Label(s("Gagal menyimpan. Draf tetap ada.", "Save failed. Draft kept."), color = s.red)
                    Action(if (session.saving) s("Menyimpan…", "Saving…") else s("Simpan simulasi", "Save simulation"),
                        Modifier.fillMaxWidth().testTag("save"), true, session.draft?.valid == true && !session.saving,
                        model::save)
                }
            }
        }
    }
}

@Composable
private fun Editor(draft: Draft, ledger: Ledger, model: LabModel, saving: Boolean) {
    val s = style
    fun edit(next: Draft) = model.update { copy(draft = next, saveFailed = false) }
    fun choose(target: Panel) = model.update { copy(panel = target) }
    Label(s.day(ledger.asOf) + " " + ledger.asOf.year + s(" · sementara", " · session only"), color = s.muted)
    Field(draft.digits, s("Jumlah rupiah", "Amount in rupiah"), "amount", true) {
        edit(draft.copy(digits = it))
    }
    if (draft.digits.isNotEmpty() && draft.amount == null)
        Label(s("Masukkan 1–12 digit, lebih dari nol.", "Enter 1–12 digits, above zero."), 13, color = s.red)
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Kind.entries.forEach { kind ->
            Action(s.kind(kind), Modifier.testTag(kind.name).semantics { selected = kind == draft.kind },
                draft.kind == kind, !saving) { edit(draft.copy(kind = kind)) }
        }
    }
    val transfer = draft.kind == Kind.Transfer
    @Composable fun Source(modifier: Modifier) {
        Action(draft.from.name, modifier.testTag("source"), enabled = !saving) { choose(Panel.Source) }
    }
    @Composable fun Other(modifier: Modifier) {
        Action(if (transfer) draft.to?.name ?: s("Pilih tujuan", "Destination") else draft.category.name,
            modifier.testTag("other"), enabled = !saving) { choose(if (transfer) Panel.Destination else Panel.Category) }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        if (maxWidth >= 312.dp) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Source(Modifier.weight(1f)); Other(Modifier.weight(1f))
        } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Source(Modifier.fillMaxWidth()); Other(Modifier.fillMaxWidth())
        }
    }
    Action(s.payment(draft.payment), Modifier.fillMaxWidth().testTag("payment"), enabled = !saving) { choose(Panel.Payment) }
    Field(draft.note, s("Catatan opsional", "Optional note"), "note") { if (it.length <= 160) edit(draft.copy(note = it)) }
}

@Composable
private fun Picker(panel: Panel, draft: Draft, ledger: Ledger, model: LabModel) {
    val s = style
    var filter by remember { mutableStateOf("") }
    val options = when (panel) {
        Panel.Source -> ledger.accounts.map { it.name to draft.copy(from = it, to = draft.to?.takeUnless { target -> target == it }) }
        Panel.Destination -> ledger.accounts.filterNot { it == draft.from }.map { it.name to draft.copy(to = it) }
        Panel.Category -> ledger.categories.filterNot { it.icon.startsWith("arrow-swap") }.map { it.name to draft.copy(category = it) }
        else -> payments.map { s.payment(it) to draft.copy(payment = it) }
    }.filter { it.first.contains(filter.trim(), true) }
    Field(filter, s("Cari", "Search"), "pickerSearch") { filter = it.take(100) }
    if (options.isEmpty()) Label(s("Tidak ada hasil", "No matches"), color = s.muted)
    options.forEach { (title, next) ->
        Action(title, Modifier.fillMaxWidth().semantics { selected = draft == next }, draft == next) {
            model.update { copy(draft = next, panel = Panel.Editor) }
        }
    }
}

@Composable
private fun Explorer(ledger: Ledger, offset: Int) {
    val s = style
    val month = ledger.months[offset]
    var selected by remember { mutableIntStateOf(month.points.lastIndex) }
    val point = month.points[selected]
    Label(s("Saldo akun · ", "Account balance · ") + s.day(point.date), color = s.muted)
    Label(s.money(point.value), 27, true)
    Trend(month, Modifier.fillMaxWidth().height(180.dp), selected)
    if (month.points.size > 1) Slider(selected.toFloat(), { selected = it.roundToInt() },
        valueRange = 0f..month.points.lastIndex.toFloat(), steps = month.points.size - 2,
        modifier = Modifier.semantics { contentDescription = s.day(point.date) })
    if (offset == 0 && ledger.planned.isNotEmpty()) {
        Label(s("Proyeksi akhir bulan", "Projected month end"), color = s.muted)
        Label(s.money(month.closing + ledger.planned.sumOf { it.signed }), 19, true)
    }
    Label(s("Awal bulan: ", "Opening balance: ") + s.money(month.opening))
    Label(s("Perubahan: ", "Change: ") + s.money(month.closing - month.opening, true))
    month.points.forEachIndexed { index, day ->
        Action(s.day(day.date) + "    " + s.money(day.value), Modifier.fillMaxWidth(), selected == index) { selected = index }
    }
}

@Composable
private fun Lab(tuning: Tuning, model: LabModel) {
    val s = style
    var paste by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    fun apply(next: Tuning) { model.update { copy(tuning = next) }; invalid = false }
    @Composable fun Adjust(name: String, value: Int, range: IntRange, change: (Int) -> Unit) {
        Label("$name  $value", 14, true)
        Slider(value.toFloat(), { change(it.roundToInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1, modifier = Modifier.semantics { contentDescription = name })
    }
    Label(s("Pengaturan sesi · skema 1", "Session settings · schema 1"), color = s.muted)
    Adjust(s("Opasitas (%)", "Opacity (%)"), tuning.opacity, 86..100) { apply(tuning.copy(opacity = it)) }
    Adjust(s("Sudut (dp)", "Radius (dp)"), tuning.radius, 20..32) { apply(tuning.copy(radius = it)) }
    Adjust(s("Fokus latar (dp)", "Background blur (dp)"), tuning.blur, 0..6) { apply(tuning.copy(blur = it)) }
    Action(s("A · Bawaan", "A · Default"), Modifier.fillMaxWidth()) { apply(Tuning()) }
    Action(s("B · Solid", "B · Opaque"), Modifier.fillMaxWidth()) { apply(Tuning(solid = true)) }
    androidx.compose.foundation.text.selection.SelectionContainer { Label(tuning.encode(), 13) }
    Field(paste, s("Tempel JSON", "Paste JSON"), "preset") { paste = it.take(257) }
    Action(s("Terapkan", "Apply"), Modifier.fillMaxWidth()) {
        runCatching { Tuning.decode(paste) }.onSuccess { apply(it) }.onFailure { invalid = true }
    }
    if (invalid) Label(s("Format atau nilai tidak valid", "Invalid schema or value"), color = s.red)
}
