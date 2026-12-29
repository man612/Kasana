package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import java.time.LocalTime
import java.time.format.DateTimeFormatter

// A suspicion is transient. Never merge, discard, or persist a user's draft.
internal class SimilarEntry(val draft: Draft, val existing: Entry, val matches:List<Entry> = listOf(existing)) {
    fun covers(rows:List<Entry>)=matches.size==rows.size && matches.indices.all{matches[it]===rows[it]}
}

private val spaces = Regex("\\s+")
private fun String.noteKey() = trim().replace(spaces, " ").lowercase()

// Manual entry only. Compare planned and posted entries in separate pools.
// A matching amount alone is weak evidence, especially for daily cash purchases.
internal fun Ledger.similarEntry(draft: Draft): Entry? = similarEntries(draft).firstOrNull()

internal fun Ledger.similarEntries(draft:Draft):List<Entry> {
    if ((draft.editingId != null && draft.kind!=Kind.Transfer) || draft.key in appliedDrafts) return emptyList()
    val amount = draft.amount ?: return emptyList()
    val signed = if (draft.kind == Kind.Income) amount else -amount
    val transfer = draft.kind == Kind.Transfer
    val day = draft.date ?: asOf
    val rows = (if (draft.isPlanned) plannedByDay else postedByDay)[day] ?: return emptyList()
    val reference = draft.reference?.trim().orEmpty()
    val note = draft.note.noteKey()
    val time = draft.time ?: asOfTime
    val candidates = rows.filter { row ->
        row.account.id == draft.from.id &&
            row.id != draft.key && row.id != draft.editingId && row.signed == signed && !row.balanceAdjustment && !row.outsideWallet &&
            (row.transfer != null) == transfer
    }
    if (candidates.isEmpty()) return emptyList()
    val destinations = if (transfer) rows.asSequence().filter {
        it.transfer != null && it.account.id == draft.to?.id && it.signed == amount
    }.mapNotNull { it.transfer }.toSet() else emptySet()
    val matched = candidates.filter { row ->
        if (transfer && row.transfer !in destinations) return@filter false
        val oldRef = row.reference?.trim().orEmpty()
        if (reference.isNotBlank() && oldRef.isNotBlank()) return@filter reference == oldRef
        if (!transfer && (row.category.id != draft.category.id || row.payeeId != draft.payeeId)) return@filter false
        if (row.note.noteKey() != note) return@filter false
        note.isNotEmpty() || (!transfer && draft.payeeId != null) ||
            (time.hour == row.time.hour && time.minute == row.time.minute)
    }
    // Prioritize an exact reference over weaker note evidence. For transfers
    // expose every matching debit, never the reciprocal credit or the edited row.
    if(matched.size<2)return matched
    val exact=matched.filter{reference.isNotBlank() && it.reference?.trim()==reference}
    if(!transfer)return listOf(exact.firstOrNull()?:matched.first())
    if(exact.isEmpty() || exact.size==matched.size)return matched
    return exact+matched.filter{it.reference?.trim()!=reference}
}

private val clockFormat = DateTimeFormatter.ofPattern("HH:mm", java.util.Locale.ROOT)

@Composable
internal fun SimilarEntryBody(review: SimilarEntry, ledger: Ledger) {
    val s = style
    val draft = review.draft
    val row = review.existing
    val day = s.day(row.date) + " " + row.date.year
    val destination = if (draft.kind == Kind.Transfer) draft.to?.name else null
    val path = if (destination != null) draft.from.name + " → " + destination else draft.from.name
    val referenceMatch = !row.reference.isNullOrBlank() && row.reference.trim() == draft.reference?.trim()
    val message = when {
        referenceMatch -> s("Nomor referensi, rekening, tanggal, dan nominal sama.",
            "The reference, account, date and amount match.")
        draft.isPlanned -> s("Sudah ada rencana serupa pada tanggal ini.", "A similar entry is already scheduled for this date.")
        else -> s("Ada catatan dengan rekening, tanggal, dan nominal yang sama.",
            "An entry already has this account, date and amount.")
    }
    val tone = when (draft.kind) { Kind.Transfer -> s.blue; Kind.Expense -> s.red; Kind.Income -> s.green }
    Card(Modifier.testTag("review-summary")) {
        PanelHeading(if (destination != null) LajurGlyph.Transfer else LajurGlyph.Wallet, path, day)
        FittedRollingMoney(row.signed, 27, tone, signed = true)
        Label(message, 13, color = s.muted, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    @Composable fun Comparison(label: String, time: LocalTime, note: String, category: Category, payment: String, current: Boolean) {
        Column(verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
            ValuePair(time.format(clockFormat)) {
                Label(label, 12, true, if (current) s.blue else s.muted)
            }
            if (note.isNotBlank()) Label(note.trim(), 14, true)
            val kind = if (destination == null) category.name else s("Transfer", "Transfer")
            Label(kind + " · " + s.payment(payment), 12, color = s.muted)
        }
    }
    Card {
        Comparison(s("Sudah dicatat", "Already recorded"), row.time, row.note, row.category, row.payment, false)
        Hairline()
        Comparison(s("Draf ini", "This draft"), draft.time ?: ledger.asOfTime, draft.note, draft.category, draft.payment, true)
    }
    Label(if (draft.isPlanned) s("Jika dilanjutkan, keduanya akan masuk daftar rencana.", "Continuing will keep both scheduled entries.")
        else s("Lanjutkan hanya jika ini dua transaksi berbeda.", "Continue only if these are two separate transactions."),
        13, color = s.muted)
}

@Composable
internal fun SimilarEntryActions(review: SimilarEntry, model: LabModel, enabled: Boolean, back: () -> Unit): Unit = LajurSlot(UiPart.Footer) {
    val s = style
    Column(verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
        // Keep the affirmative action away from the previous Save target.
        Action(if (review.draft.isPlanned) s("Tetap jadwalkan", "Schedule anyway") else s("Tetap catat", "Record anyway"),
            Modifier.fillMaxWidth().testTag("review-continue"), enabled = enabled) { model.confirmSimilar(review) }
        Action(s("Kembali ke draf", "Back to draft"), Modifier.fillMaxWidth().testTag("review-back"), true, enabled, back)
    }
}

internal fun Style.commitMessage(status: DiskStatus) = when (status) {
    DiskStatus.Changed -> invoke("Salinan belum terverifikasi", "Device copy unverified")
    DiskStatus.Off -> invoke("Hanya di sesi ini", "This session only")
    DiskStatus.Saving -> invoke("Menyimpan ke perangkat…", "Saving to device…")
    DiskStatus.Saved -> invoke("Tersimpan di perangkat", "Saved on device")
    DiskStatus.ReadFailed -> invoke("Sesi sementara · Gagal membaca data", "Temporary session · Read failed")
    DiskStatus.WriteFailed -> invoke("Belum tersimpan di perangkat", "Not saved on device")
    DiskStatus.Removing -> invoke("Menghapus salinan lokal…", "Removing local copy…")
    DiskStatus.DeleteFailed -> invoke("Gagal menghapus salinan lokal", "Could not remove local copy")
}

@Composable
internal fun rememberCommitStatus(model: LabModel): DiskStatus {
    val status by model.storage.state.collectAsStateWithLifecycle()
    val current by model.state.collectAsStateWithLifecycle()
    // The previous write can still show Saved before the collector sees a new ledger.
    return if (status == DiskStatus.Saved && !model.storage.includes(current)) DiskStatus.Saving else status
}

@Composable
internal fun JournalChange(model: LabModel, saved: Boolean, canUndo: Boolean) {
    val s = style
    val status = rememberCommitStatus(model)
    val tone = when (status) {
        DiskStatus.Saved -> s.green
        DiskStatus.ReadFailed, DiskStatus.WriteFailed, DiskStatus.DeleteFailed, DiskStatus.Changed -> s.red
        else -> s.blue
    }
    Row(Modifier.fillMaxWidth().padding(top = LajurSpacing.item)
        .background(tone.copy(.09f), RoundedCornerShape(16.dp)).padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(LajurSpacing.control), verticalAlignment = Alignment.CenterVertically) {
        LajurIcon(if (status == DiskStatus.Saved) LajurGlyph.Shield else LajurGlyph.Clock, tone, Modifier.size(20.dp))
        Column(Modifier.weight(1f).testTag("saved").semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalArrangement = Arrangement.spacedBy(LajurSpacing.space(3))) {
            Label(if (saved) s("Perubahan diterapkan", "Changes applied") else s("Perubahan terakhir", "Last change"), 13, true)
            Label(s.commitMessage(status), 12, color = s.muted)
        }
        if (canUndo) Action(s("Urungkan", "Undo"), Modifier.testTag("undo")) { model.undo() }
    }
}
