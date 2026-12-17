package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SplitPanel(draft: Draft, ledger: Ledger, model: LabModel) {
    val s = style
    val reduced = LocalReducedMotion.current
    val total = draft.amount
    val assigned = draft.splits.sumOf { it.amount ?: 0L }
    val remaining = total?.minus(assigned)
    var categoryPicker by remember { mutableStateOf<String?>(null) }
    fun edit(change: (List<SplitDraft>) -> List<SplitDraft>) = model.update {
        val active = this.draft
        if (panel != Panel.Split || active?.key != draft.key) this
        else copy(draft = active.copy(splits = change(active.splits)))
    }
    fun editRow(key: String, change: (SplitDraft) -> SplitDraft) = edit { rows ->
        rows.map { if (it.key == key) change(it) else it }
    }
    RevealItem(0) {
        Column(Modifier.fillMaxWidth().background(s.field, RoundedCornerShape(18.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Label(s("Total transaksi", "Transaction total"), 12, color = s.muted)
            if (total != null) RollingMoney(total, 26) else Label(s("Masukkan nominal terlebih dahulu", "Enter an amount first"))
            Label(s("Sisa untuk ", "Remaining for ") + draft.category.name, 12, color = s.muted)
            if (remaining != null) RollingMoney(remaining, 18, color = if (remaining < 0) s.red else s.text)
        }
    }
    draft.splits.forEachIndexed { index, row ->
        key(row.key) {
            RevealItem(index + 1) {
                Column(Modifier.fillMaxWidth().background(s.field, RoundedCornerShape(18.dp)).padding(10.dp),
                    verticalArrangement = Arrangement.spacedBy(7.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label(s("Pembagian", "Split") + " " + (index + 1), 13, true, modifier = Modifier.weight(1f))
                        Action(s("Hapus", "Remove"), Modifier.testTag("remove-split-${index}")) {
                            edit { it.filterNot { r -> r.key == row.key } }
                        }
                    }
                    DetailChoice(s("Kategori", "Category"), row.category?.name ?: s("Pilih", "Choose"),
                        Modifier.testTag("split-category-${index}")) {
                        categoryPicker = if (categoryPicker == row.key) null else row.key
                    }
                    AnimatedVisibility(categoryPicker == row.key,
                        enter = if (reduced) androidx.compose.animation.EnterTransition.None else androidx.compose.animation.expandVertically(),
                        exit = if (reduced) androidx.compose.animation.ExitTransition.None else androidx.compose.animation.shrinkVertically()) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        var search by remember { mutableStateOf("") }
                        SearchEntry(search, s("Cari kategori", "Find category"), "split-search") { search = it }
                        val matches = ledger.orderedCategories().filter { !it.protected && ledger.categoryPath(it.id).contains(search.trim(), true) }
                        if (matches.isEmpty()) Label(s("Kategori tidak ditemukan", "No matching category"), 13, color = s.muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            matches.forEach { category ->
                                val allowed = draft.splits.none { it.key != row.key && it.category == category }
                                Action(category.name, primary = row.category == category, enabled = allowed) {
                                    editRow(row.key) { it.copy(category = category) }
                                    categoryPicker = null
                                }
                            }
                        }
                    }
                    }
                    Field(row.digits, s("Nominal", "Amount"), "split-amount-${index}", numeric = true) {
                        editRow(row.key) { old -> old.copy(digits = entryDigits(it, s.english)) }
                    }
                    if (remaining != null && remaining > 0L && (row.digits.isEmpty() || row.amount != null)) {
                        val fill = remaining + (row.amount ?: 0L)
                        Action(s("Gunakan sisa · ", "Fill remaining · ") + s.money(fill),
                            Modifier.fillMaxWidth().testTag("split-fill-$index")) {
                            editRow(row.key) { it.copy(digits = fill.toString()) }
                        }
                    }
                    Field(row.note, s("Catatan", "Note"), "split-note-${index}") {
                        editRow(row.key) { old -> old.copy(note = it.take(100)) }
                    }
                }
            }
        }
    }
    Action(s("Tambah pembagian", "Add split"), Modifier.fillMaxWidth().testTag("add-split"), enabled = draft.splits.size < 10) {
        edit { it + SplitDraft() }
    }
    if (!draft.validSplits(ledger.categories)) Label(s("Pilih kategori berbeda, isi nominal positif, dan jangan melebihi total.",
        "Use distinct categories and positive amounts not exceeding the total."), 12, color = s.red)
    Action(s("Selesai", "Done"), Modifier.fillMaxWidth().testTag("split-done"), primary = true,
        enabled = draft.validSplits(ledger.categories)) {
        model.update { if (panel == Panel.Split && this.draft == draft && this.ledger === ledger && draft.validSplits(ledger.categories)) copy(panel = Panel.Editor, pickerBaseline = null, saveFailed = false) else this }
    }
}
