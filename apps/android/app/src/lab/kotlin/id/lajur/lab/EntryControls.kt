package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Accept a pasted whole rupiah amount, never round a decimal or truncate a
// large value into a different valid transaction. Keep mistakes editable.
private val groupedIdr = Regex("""(?:Rp\s*)?([0-9]{1,3}(?:\.[0-9]{3})+|[0-9]+)""", RegexOption.IGNORE_CASE)
private val groupedEn = Regex("""(?:Rp\s*)?([0-9]{1,3}(?:,[0-9]{3})+|[0-9]+)""", RegexOption.IGNORE_CASE)

internal fun entryDigits(raw: String, english: Boolean): String {
    if (raw.length > 64) return raw
    if (raw.all { it in '0'..'9' }) return raw
    val match = (if (english) groupedEn else groupedIdr).matchEntire(raw.trim()) ?: return raw
    return match.groupValues[1].filter { it in '0'..'9' }
}

internal fun String.wholeInput(maxDigits: Int = 12) =
    length in 1..maxDigits && all { it in '0'..'9' }

internal fun Ledger.reverseTransfer(draft: Draft): Draft? {
    val destination = draft.to ?: return null
    if (draft.kind != Kind.Transfer || destination == draft.from ||
        destination !in manualAccounts() || draft.from !in manualAccounts()) return null
    val next = draft.copy(from = destination, to = draft.from,
        payment = catalog.accounts[destination.id]?.defaultPayment ?: draft.payment)
    return next.takeIf { accepts(it) }
}

@Composable
internal fun TemplateShortcut(focus: FocusRequester, enabled: Boolean, open: () -> Unit) {
    val s = style
    val name = s("Templat", "Templates")
    Box(Modifier.size(48.dp).testTag("template-open")
        .focusRequester(focus).motionClick(enabled, onClick = open)
        .semantics { contentDescription = name }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(32.dp).background(s.field, androidx.compose.foundation.shape.CircleShape),
            contentAlignment = Alignment.Center) {
            val appear = rememberReveal(Unit, Motion.EntryControlDuration)
            CompositionLocalProvider(LocalIconProgress provides appear) {
                LajurIcon(LajurGlyph.Layers, s.text, Modifier.size(18.dp))
            }
        }
    }
}

// A new posting changes only the indicated source by this signed magnitude.
// Edits also reverse the original legs, so they never use this shortcut.
internal fun Ledger.balanceAfterEntry(draft: Draft): Long? {
    if (draft.editingId != null || draft.isPlanned) return null
    val amount = draft.amount ?: return null
    val before = balances[draft.from] ?: return null
    return try {
        Math.addExact(before, if (draft.kind == Kind.Income) amount else -amount)
    } catch (_: ArithmeticException) { null }
}

@Composable
internal fun EntryFooter(session: Session, ledger: Ledger, model: LabModel, closing: Boolean, transferPending: Boolean) {
    val s = style
    val draft = session.draft ?: return
    val ready = !session.saving && !closing && !transferPending
    val retry = session.saveFailed
    if (session.saved && session.createMore && draft.digits.isEmpty()) {
        val status = rememberCommitStatus(model)
        Label(s("Dicatat · ", "Recorded · ") + s.commitMessage(status), 12, true,
            if (status == DiskStatus.Saved) s.green else s.muted,
            Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(bottom = 6.dp))
    }
    if (retry) Label(s("Gagal menyimpan. Draf tetap ada.", "Save failed. Draft kept."), 13, color = s.red,
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }.padding(bottom = 6.dp))
    val title = when {
        session.saving -> s("Menyimpan…", "Saving…")
        retry -> s("Coba lagi", "Retry")
        draft.editingId != null -> s("Simpan perubahan", "Save changes")
        draft.isPlanned -> s("Jadwalkan", "Schedule")
        draft.kind == Kind.Transfer -> s("Catat transfer", "Record transfer")
        draft.kind == Kind.Income -> s("Catat pemasukan", "Record income")
        else -> s("Catat pengeluaran", "Record expense")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        if (draft.editingId == null) {
            val label = s("Buat lagi", "Create another")
            val active = session.createMore
            val compact = LocalDensity.current.fontScale > 1.15f ||
                (s.english && LocalConfiguration.current.screenWidthDp < 365)
            val ink = if (active) s.blue else s.text
            Row(Modifier.heightIn(min = 52.dp).widthIn(min = 52.dp).testTag("create-more")
                .semantics { contentDescription = label }
                .motionToggle(active, ready) {
                    model.update {
                        if (panel == Panel.Editor && this.draft?.key == draft.key)
                            copy(createMore = !createMore) else this
                    }
                }.background(if (active) s.blue.copy(.16f) else s.field, RoundedCornerShape(LajurSpacing.buttonRadius))
                .padding(horizontal = if (compact) 6.dp else 12.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center) {
                if (active) SelectionGlyph(true, Modifier.size(20.dp))
                else LajurIcon(LajurGlyph.Repeat, ink, Modifier.size(20.dp))
                if (!compact) Label(label, 12, true, ink, Modifier.padding(start = 6.dp).clearAndSetSemantics { })
            }
        }
        Action(title, Modifier.weight(1f).testTag("save"), true, ready && ledger.accepts(draft), model::save)
    }
}

@Composable
internal fun fitsEntryRow(labels: List<String>, size: Int, available: Float): Boolean {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(labels, size, available, density, measurer) {
        val font = TextStyle(fontSize = typeSize(size).sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum")
        labels.all { measurer.measure(it, font, softWrap = false, maxLines = 1).size.width <= available * density.density }
    }
}

internal fun Style.entrySummary(draft: Draft, ledger: Ledger): String = buildList {
    if (draft.isPlanned) add(invoke("Terencana", "Planned"))
    if (draft.splits.isNotEmpty()) add(draft.splits.size.toString() + invoke(" pembagian", " splits"))
    ledger.catalog.payee(draft.payeeId)?.let { add(it.name) }
    if (draft.tagIds.isNotEmpty()) add(draft.tagIds.size.toString() + invoke(" tag", " tags"))
    if (draft.reference != null) add(invoke("Referensi", "Reference"))
    if (draft.url != null) add(invoke("Tautan", "Link"))
}.joinToString(" · ")
