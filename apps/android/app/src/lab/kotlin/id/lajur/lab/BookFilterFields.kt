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
    val s=style
    val format=remember(s.english){
        if(s.english)java.time.format.DateTimeFormatter.ISO_LOCAL_DATE
        else java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu",java.util.Locale.ROOT)
    }
    val first=today.withDayOfMonth(1).format(format)
    val last=today.withDayOfMonth(today.lengthOfMonth()).format(format)
    val recent=today.minusDays(29).format(format)
    val through=today.format(format)
    var choseRecent by remember(data,trashed,today){mutableStateOf(false)}
    val matchesMonth=value.start==first && value.end==last
    val matchesRecent=value.start==recent && value.end==through
    val recentDays=matchesRecent && (!matchesMonth || choseRecent)
    val currentMonth=matchesMonth && !recentDays
    val dates=when{
        currentMonth -> s("Bulan ini","This month")
        recentDays -> s("30 hari terakhir","Last 30 days")
        value.start.isNotBlank() || value.end.isNotBlank() -> s("Tanggal khusus","Custom dates")
        else -> null
    }
    val summary=if(!active)"" else listOfNotNull(dates,
        when(value.type) {
            "in" -> s("Uang masuk","Income")
            "out" -> s("Uang keluar","Expenses")
            "pair" -> s("Transfer","Transfers")
            "split" -> s("Transaksi terbagi","Split entries")
            "refund" -> s("Pengembalian","Refunds")
            else -> null
        },paymentKinds[value.method],data.tags.find{it.id==value.tag}?.name,
        data.categories.find{it.id==value.category}?.name).joinToString(" · ")
    CatalogGroup {
        CatalogRow(s("Filter transaksi","Filter entries"),
            if(active)summary.ifBlank{s("Filter aktif","Filters applied")} else s("Semua tanggal dan jenis","All dates and types"),
            glyph=LajurGlyph.Sliders,modifier=full.testTag("period-toggle"),mode=RowMode.Disclosure(show),open={show=!show})
        if(active)BareAction(s("Hapus filter","Clear filters"),full.testTag("period-clear")){choseRecent=false;change(BookFilter())}
    }
    if(!value.valid)Label(s("Periksa tanggal mulai dan akhir. Contoh 01/02/2026.","Check the dates. Use YYYY-MM-DD."),14,color=s.red)
    androidx.activity.compose.BackHandler(show){show=false}
    if(!show)return
    Label(s("Rentang tanggal","Date range"),14,true)
    CatalogGroup(picker=true, radioGroup=true){
        CatalogRow(s("Bulan ini","This month"),mode=RowMode.Radio(currentMonth),modifier=full.testTag("period-month")){
            choseRecent=false
            change(value.copy(start=first,end=last))
        }
        CatalogRow(s("30 hari terakhir","Last 30 days"),mode=RowMode.Radio(recentDays),modifier=full.testTag("period-recent")){
            choseRecent=true
            change(value.copy(start=recent,end=through))
        }
    }
    Label(s("Mulai tanggal","From"),14,true)
    Field(value.start,s("Contoh 01/02/2026","YYYY-MM-DD"),"period-from"){change(value.copy(start=it))}
    Label(s("Sampai dengan","Through"),14,true)
    Field(value.end,s("Contoh 28/02/2026","YYYY-MM-DD"),"period-to"){change(value.copy(end=it))}
    val picker = rememberFormPicker()
    BookChoice(s("Jenis transaksi","Entry type"), "period-type", mapOf("" to s("Semua","All"), "in" to s("Pemasukan","Income"),
        "out" to s("Pengeluaran","Expenses"), "pair" to s("Transfer","Transfers"), "split" to s("Transaksi terbagi","Split entries"), "refund" to s("Terkait pengembalian","Refunds")),
        value.type, picker) { change(value.copy(type = it)) }
    BookChoice(s("Pembayaran","Payment"), "period-payment", mapOf("" to s("Semua","All")) + paymentKinds, value.method, picker) {
        change(value.copy(method = it))
    }
    if (!trashed && data.tags.isNotEmpty()) PickMetadata(s("Tag","Tags"), "period-tag", data.tags, value.tag, picker) {
        change(value.copy(tag = it))
    }
    PickMetadata(s("Kategori utama","Main category"), "period-category", data.categories, value.category, picker) {
        change(value.copy(category = it))
    }
}

@Composable
private fun PickMetadata(title: String, key: String, rows: List<ServerItem>, id: String?, picker: MutableState<String?>, choose: (String?) -> Unit) {
    val open = picker.value == key
    val selected = rows.find { it.id == id }
    val full = Modifier.fillMaxWidth()
    DetailChoice(title, selected?.name ?: style("Semua","All"), full.testTag(key), expanded=open) { picker.value = if(open)null else key }
    if (!open) return
    var search by remember { mutableStateOf("") }
    SearchEntry(search, style("Cari","Search"), key + "-search") { search = it }
    val matches = rows.filter { it.name.contains(search.trim(), true) }
    var limit by remember(search) { mutableIntStateOf(12) }
    CatalogGroup(picker=true, radioGroup=true){
        CatalogRow(style("Semua","All"), mode=RowMode.Radio(id == null)) { choose(null); picker.value = null }
        for (item in matches.take(limit)) CatalogRow(item.name, mode=RowMode.Radio(item.id == id),
            modifier = Modifier.testTag(key + "-" + item.id)) { choose(item.id); picker.value = null }
    }
    if(matches.isEmpty() && search.isNotBlank())Label(style("Tidak ada yang cocok.","No matches."),13,color=style.muted)
    if (matches.size > limit) Action(style("Lainnya","More"), full) { limit += 12 }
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
