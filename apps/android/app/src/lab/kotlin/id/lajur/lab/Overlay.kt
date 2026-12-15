package id.lajur.lab

import id.lajur.mobile.BalanceTrial
import android.os.Build
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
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
    val exit = { model.update { if (this.panel == panel) back() else this } }
    val opaque = settings.solid || Build.VERSION.SDK_INT < 31
    val title = s.title(panel)
    val reduced = animationsDisabled()
    val picker = panel == Panel.Source || panel == Panel.Destination ||
        panel == Panel.Category || panel == Panel.Payment
    val editorScroll = rememberScrollState()
    var opener by remember { mutableStateOf<Panel?>(null) }
    val returning = remember(panel) { if (panel == Panel.Editor) opener else null }
    // Keep gesture, presentation and model lifecycles separate. No animation of measured
    // content/keyboard heights and no frame reads above the layer.
    val reveal = remember(panel) { Animatable(if (reduced) 1f else 0f) }
    val recoil = remember(panel) { Animatable(0f) }
    var drag by remember(panel) { mutableFloatStateOf(0f) }
    LaunchedEffect(panel, reduced) {
        if (reduced) reveal.snapTo(1f)
        else reveal.animateTo(1f, spring(dampingRatio = .95f, stiffness = 560f))
    }
    // Restrict dismissal to the header. A list scroll, slider scrub or text selection
    // must never move the window. Cancellation springs home, not through a dirty guard.
    val handle = Modifier.testTag("sheet-handle").pointerInput(panel, session.saving, reduced) {
        if (session.saving) return@pointerInput
        coroutineScope {
            fun restore() {
                val distance = drag
                drag = 0f
                if (!reduced) launch {
                    recoil.snapTo(distance)
                    recoil.animateTo(0f, spring(.91f, 570f))
                }
            }
            detectVerticalDragGestures(
                onDragStart = { drag = recoil.value; launch { recoil.snapTo(0f) } },
                onDragCancel = { restore() },
                onDragEnd = { if (drag >= 64.dp.toPx()) exit() else restore() },
                onVerticalDrag = { change, dy ->
                    change.consume()
                    drag = (drag + dy).coerceIn(0f, 124.dp.toPx())
                }
            )
        }
    }
    // One platform dialog owns IME, focus and Back. Pickers replace content, never nest windows.
    Dialog(onDismissRequest = exit, properties = DialogProperties(
        usePlatformDefaultWidth = false, decorFitsSystemWindows = false, securePolicy = SecureFlagPolicy.SecureOn
    )) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect { window?.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND) }
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .25f)).testTag("backdrop"),
            contentAlignment = if (panel == Panel.Discard) Alignment.Center else Alignment.BottomCenter) {
            Box(Modifier.matchParentSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = exit)
                .clearAndSetSemantics { })
            Column(Modifier.safeDrawingPadding().imePadding().padding(8.dp).widthIn(max = 560.dp).fillMaxWidth()
                .graphicsLayer {
                    val remaining = (1f - reveal.value).coerceIn(0f, 1f)
                    val direction = when { picker -> 1; returning != null -> -1; else -> 0 }
                    translationX = direction * 18.dp.toPx() * remaining
                    translationY = drag + recoil.value + if (direction == 0) remaining * 14.dp.toPx() else 0f
                }
                .clip(RoundedCornerShape(settings.radius.dp))
                .background(s.popup.copy(alpha = if (opaque) 1f else settings.opacity / 100f))
                .drawWithContent {
                    drawContent()
                    if (!opaque) drawLine(Color.White.copy(.28f), Offset(0f, .5f), Offset(size.width * .72f, .5f), 1.dp.toPx())
                }
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .testTag("sheet").semantics { paneTitle = title }
                .padding(horizontal = 16.dp).padding(bottom = 14.dp)
            ) {
                if (panel != Panel.Discard) {
                    Column(handle.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.size(36.dp, 4.dp).background(s.muted.copy(.48f), CircleShape))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Label(title, 17, true, modifier = Modifier.weight(1f).semantics { heading() })
                            val close = s("Tutup", "Close")
                            Box(Modifier.testTag("close").size(48.dp).clip(CircleShape)
                                .clickable(enabled = !session.saving, role = Role.Button, onClick = exit)
                                .semantics { contentDescription = close }, contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(32.dp).background(s.field, CircleShape)) {
                                    val arm = size.width * .16f
                                    for (side in listOf(-1f, 1f)) {
                                        val line = Offset(arm, arm * side)
                                        drawLine(s.text, center - line, center + line, 1.5.dp.toPx(), StrokeCap.Round)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                key(panel) {
                    val scroll = when {
                        picker || panel == Panel.Trial -> Modifier
                        panel == Panel.Editor -> Modifier.verticalScroll(editorScroll)
                        else -> Modifier.verticalScroll(rememberScrollState())
                    }
                    Column(Modifier.weight(1f, fill = false).then(scroll).padding(bottom = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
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
                            Panel.Editor -> Editor(requireNotNull(session.draft), ledger, model,
                                session.saving, reduced, returning) { target ->
                                opener = target
                                model.update { if (this.panel == Panel.Editor) copy(panel = target) else this }
                            }
                            Panel.Discard -> Discard(title, exit) {
                                model.update {
                                    if (this.panel == Panel.Discard)
                                        copy(panel = null, draft = null, original = null) else this
                                }
                            }
                            Panel.Trend -> Explorer(ledger, session.offset)
                            Panel.Bills -> ledger.bills.forEachIndexed { index, bill ->
                                if (index > 0) Hairline()
                                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Label(bill.name, 15, true)
                                        Label(s.day(bill.due) + " " + bill.due.year, 13, color = s.muted)
                                    }
                                    Label(s.money(bill.amount), 15, true,
                                        modifier = Modifier.weight(1f), align = TextAlign.End)
                                }
                            }
                            Panel.Receipt -> Receipt(requireNotNull(session.receipt))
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
private fun Discard(title: String, exit: () -> Unit, confirm: () -> Unit) {
    val s = style
    val large = LocalDensity.current.fontScale > 1.2f
    Column(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Canvas(Modifier.size(64.dp).background(s.red.copy(.06f), RoundedCornerShape(20.dp)).padding(15.dp)) {
            fun line(x: Int, y: Int, x2: Int, y2: Int) = drawLine(s.red,
                Offset(size.width * x / 24, size.height * y / 24),
                Offset(size.width * x2 / 24, size.height * y2 / 24), size.width * 1.15f / 24, StrokeCap.Round)
            line(4, 6, 20, 6); line(9, 3, 15, 3)
            line(6, 9, 7, 21); line(7, 21, 17, 21); line(17, 21, 18, 9)
            line(10, 10, 10, 17); line(14, 10, 14, 17)
        }
        Label(title, 18, true, modifier = Modifier.semantics { heading() }, align = TextAlign.Center)
        Label(s("Perubahan ini belum disimpan.", "Your changes have not been saved."),
            color = s.muted, align = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        @Composable fun Continue(modifier: Modifier) {
            Action(s("Lanjut mengisi", "Keep editing"), modifier.testTag("close"), onClick = exit)
        }
        @Composable fun Remove(modifier: Modifier) {
            Box(modifier.heightIn(min = 48.dp).testTag("discard").clip(RoundedCornerShape(24.dp))
                .background(s.red).clickable(role = Role.Button, onClick = confirm)
                .padding(8.dp), contentAlignment = Alignment.Center) {
                Label(s("Buang draf", "Discard draft"), 14, true, s.canvas, align = TextAlign.Center)
            }
        }
        if (large) {
            Continue(Modifier.fillMaxWidth())
            Remove(Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Continue(Modifier.weight(1f))
            Remove(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Receipt(entry: Entry) {
    val s = style
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Entity(entry.category)
        Label(entry.note.ifEmpty { entry.category.name }, 16, true, align = TextAlign.Center)
        Label(s.money(entry.signed, true), 27, true, align = TextAlign.Center)
        Label(s.day(entry.date) + " " + entry.date.year, 13, color = s.muted)
        Spacer(Modifier.height(8.dp))
    }
    Column(Modifier.fillMaxWidth().background(s.field, RoundedCornerShape(17.dp)).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        @Composable fun Detail(label: String, value: String) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(label, 13, color = s.muted, modifier = Modifier.weight(1f))
                Label(value, 14, true, modifier = Modifier.weight(1.5f), align = TextAlign.End)
            }
        }
        Detail(s("Rekening", "Account"), entry.account.name)
        Hairline()
        Detail(s("Kategori", "Category"), entry.category.name)
        Hairline()
        Detail(s("Pembayaran", "Payment"), s.payment(entry.payment))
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
