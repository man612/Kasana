package id.lajur.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import java.time.LocalDate

@Composable
internal fun BookFilterFields(data: CashSnapshot, trashed: Boolean, value: BookFilter, change: (BookFilter) -> Unit) {
    val full = Modifier.fillMaxWidth()
    var show by remember(data, trashed) { mutableStateOf(false) }
    val active = value != BookFilter()
    Action("Filter mutasi" + if (active) " · Aktif" else "", full.testTag("period-toggle")) { show = !show }
    if (active) Action("Hapus filter mutasi", full.testTag("period-clear")) { change(BookFilter()) }
    if (!value.valid) Label("Periksa tanggal awal dan akhir. Gunakan format TTTT-BB-HH.", 14, color = style.red)
    if (!show) return
    val today = LocalDate.now()
    Action("Bulan ini", full.testTag("period-month")) {
        change(value.copy(start = today.withDayOfMonth(1).toString(), end = today.withDayOfMonth(today.lengthOfMonth()).toString()))
    }
    Action("30 hari terakhir", full.testTag("period-recent")) {
        change(value.copy(start = today.minusDays(29).toString(), end = today.toString()))
    }
    Field(value.start, "Dari · TTTT-BB-HH", "period-from") { change(value.copy(start = it)) }
    Field(value.end, "Sampai · TTTT-BB-HH", "period-to") { change(value.copy(end = it)) }
    BookChoice("Jenis mutasi", "period-type", mapOf("" to "Semua", "in" to "Pemasukan",
        "out" to "Pengeluaran", "pair" to "Transfer", "split" to "Pecahan", "refund" to "Terkait pengembalian"),
        value.type) { change(value.copy(type = it)) }
    BookChoice("Pembayaran", "period-payment", mapOf("" to "Semua") + paymentKinds, value.method) {
        change(value.copy(method = it))
    }
    if (!trashed && data.tags.isNotEmpty()) PickMetadata("Label", "period-tag", data.tags, value.tag) {
        change(value.copy(tag = it))
    }
    PickMetadata("Kategori utama", "period-category", data.categories, value.category) {
        change(value.copy(category = it))
    }
}

@Composable
private fun PickMetadata(title: String, key: String, rows: List<ServerItem>, id: String?, choose: (String?) -> Unit) {
    var open by remember(key) { mutableStateOf(false) }
    val selected = rows.find { it.id == id }
    val full = Modifier.fillMaxWidth()
    Action(title + " · " + (selected?.name ?: "Semua"), full.testTag(key)) { open = !open }
    if (!open) return
    var search by remember { mutableStateOf("") }
    Field(search, "Cari", key + "-search") { search = it }
    val matches = rows.filter { it.name.contains(search.trim(), true) }
    var limit by remember(search) { mutableIntStateOf(12) }
    CatalogGroup {
        CatalogRow("Semua", selected = id == null) { choose(null); open = false }
        for (item in matches.take(limit)) CatalogRow(item.name, selected = item.id == id,
            modifier = Modifier.testTag(key + "-" + item.id)) { choose(item.id); open = false }
    }
    if (matches.size > limit) Action("Lainnya", full) { limit += 12 }
}
