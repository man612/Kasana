package id.lajur.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import java.time.LocalDate

@Composable
internal fun BookFilterFields(data: CashSnapshot, trashed: Boolean, value: BookFilter, today: LocalDate, change: (BookFilter) -> Unit) {
    val full = Modifier.fillMaxWidth()
    var show by remember(data, trashed) { mutableStateOf(false) }
    val active = value != BookFilter()
    Action("Filter mutasi" + if (active) " · Aktif" else "", full.testTag("period-toggle")) { show = !show }
    if (active) Action("Hapus filter mutasi", full.testTag("period-clear")) { change(BookFilter()) }
    if (!value.valid) Label("Periksa tanggal awal dan akhir. Gunakan format TTTT-BB-HH.", 14, color = style.red)
    if (!show) return
    Action("Bulan ini", full.testTag("period-month")) {
        change(value.copy(start = today.withDayOfMonth(1).toString(), end = today.withDayOfMonth(today.lengthOfMonth()).toString()))
    }
    Action("30 hari terakhir", full.testTag("period-recent")) {
        change(value.copy(start = today.minusDays(29).toString(), end = today.toString()))
    }
    Field(value.start, "Dari · TTTT-BB-HH", "period-from") { change(value.copy(start = it)) }
    Field(value.end, "Sampai · TTTT-BB-HH", "period-to") { change(value.copy(end = it)) }
    val picker = rememberFormPicker()
    BookChoice("Jenis mutasi", "period-type", mapOf("" to "Semua", "in" to "Pemasukan",
        "out" to "Pengeluaran", "pair" to "Transfer", "split" to "Pecahan", "refund" to "Terkait pengembalian"),
        value.type, picker) { change(value.copy(type = it)) }
    BookChoice("Pembayaran", "period-payment", mapOf("" to "Semua") + paymentKinds, value.method, picker) {
        change(value.copy(method = it))
    }
    if (!trashed && data.tags.isNotEmpty()) PickMetadata("Label", "period-tag", data.tags, value.tag, picker) {
        change(value.copy(tag = it))
    }
    PickMetadata("Kategori utama", "period-category", data.categories, value.category, picker) {
        change(value.copy(category = it))
    }
}

@Composable
private fun PickMetadata(title: String, key: String, rows: List<ServerItem>, id: String?, picker: MutableState<String?>, choose: (String?) -> Unit) {
    val open = picker.value == key
    val selected = rows.find { it.id == id }
    val full = Modifier.fillMaxWidth()
    DetailChoice(title, selected?.name ?: "Semua", full.testTag(key), expanded=open) { picker.value = if(open)null else key }
    if (!open) return
    var search by remember { mutableStateOf("") }
    Field(search, "Cari", key + "-search") { search = it }
    val matches = rows.filter { it.name.contains(search.trim(), true) }
    var limit by remember(search) { mutableIntStateOf(12) }
    CatalogGroup(picker=true) {
        CatalogRow("Semua", selected = id == null) { choose(null); picker.value = null }
        for (item in matches.take(limit)) CatalogRow(item.name, selected = item.id == id,
            modifier = Modifier.testTag(key + "-" + item.id)) { choose(item.id); picker.value = null }
    }
    if (matches.size > limit) Action("Lainnya", full) { limit += 12 }
}

@Composable
internal fun AccountPlanSummary(data: CashSnapshot, account: CashAccount?, calendar: BookCalendar, open: (CashAccount) -> Unit) {
    if (data.plans.isEmpty()) return
    if (data.truncated) {
        Label("Riwayat tidak lengkap. Perkiraan saldo disembunyikan.", 14)
        return
    }
    val s = style
    val zone = calendar.zone
    val today = calendar.today
    if (account == null) {
        for (a in data.accounts) {
            val negative = remember(data, a, zone, today) {
                data.planDays(a, today, 30, zone).firstOrNull { it.closing.signum() < 0 }
            }
            if (negative != null) Action(a.name + " · Perkiraan negatif " + negative.date + " · " +
                s.grossMoney(negative.closing), Modifier.fillMaxWidth().testTag("negative-" + a.id)) { open(a) }
        }
        return
    }
    if (data.plans.none { it.account == account.id }) return
    var days by remember(account) { mutableIntStateOf(30) }
    val upcoming = remember(data, account, today, zone, days) { data.planDays(account, today, days, zone) }
    val estimate = upcoming.lastOrNull()?.closing ?: account.balance.toBigInteger()
    Card {
        Label("Perkiraan saldo · " + days + " hari", 16, true)
        Label(s.grossMoney(estimate), 22, true, modifier = Modifier.testTag("account-forecast"))
        Label("Hanya rencana yang didukung mulai hari ini. Saldo aktual tetap.", 13, color = s.muted)
        BookChoice("Periode", "account-days", mapOf("7" to "7 hari", "30" to "30 hari", "90" to "90 hari"),
            days.toString()) { days = it.toInt() }
        if (upcoming.isEmpty()) Label("Belum ada rencana pada periode ini.", 14)
        var shown by remember(upcoming) { mutableIntStateOf(7) }
        for (day in upcoming.take(shown)) {
            Label(day.date.toString() + " · " + s.grossMoney(day.closing), 14, true,
                color = if (day.closing.signum() < 0) s.red else s.text)
            for (entry in day.entries) {
                var expanded by key(entry.id) { remember { mutableStateOf(false) } }
                CatalogRow(entry.note.ifBlank { "Rencana" }, amount = entry.signed,
                    modifier = Modifier.testTag("account-plan-" + entry.id)) { expanded = !expanded }
                if (expanded) {
                    val category = data.categories.find { it.id == entry.category }
                    Label((category?.name ?: "Rencana") + " · " + (paymentKinds[entry.payment] ?: entry.payment), 14)
                }
            }
        }
        if (shown < upcoming.size) Action("Hari lainnya", Modifier.fillMaxWidth()) { shown += 7 }
    }
}
