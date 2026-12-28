package id.lajur.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

// Keep wire values in sync with packages/shared/src/types. Loans and vehicles
// require a separate creation flow and cannot be generic manual accounts.
internal val manualKinds = linkedMapOf(
    "cash" to "Tunai", "saving" to "Tabungan", "digital-wallet" to "Dompet digital",
    "current-account" to "Giro", "credit-card" to "Kartu kredit", "general" to "Umum",
    "bonus" to "Bonus", "insurance" to "Asuransi", "investment" to "Investasi",
    "overdraft" to "Cerukan", "crypto" to "Kripto"
)
internal val paymentKinds = linkedMapOf(
    "cash" to "Tunai", "qris" to "QRIS", "eWallet" to "Dompet digital",
    "bankTransfer" to "Transfer bank", "debitCard" to "Kartu debit", "creditCard" to "Kartu kredit",
    "virtualAccount" to "Virtual account", "emoneyCard" to "Kartu uang elektronik",
    "autoDebit" to "Autodebet", "payLater" to "Paylater", "mobilePayment" to "Pembayaran seluler",
    "voucher" to "Voucher", "webPayment" to "Pembayaran web"
)

internal data class AccountSettings(val kind: String, val payment: String?, val credit: Long, val opening: Long)

@Composable
internal fun BookChoice(title: String, key: String, choices: Map<String, String>, value: String,
    picker: MutableState<String?> = rememberFormPicker(), choose: (String) -> Unit) {
    val open = picker.value == key
    DetailChoice(title, choices[value].orEmpty(), Modifier.fillMaxWidth().testTag(key), expanded=open) { picker.value = if(open)null else key }
    MotionVisibility(open,follow=true) { CatalogGroup(picker=true, radioGroup=true){
        for ((id, name) in choices) CatalogRow(name, mode=RowMode.Radio(id == value),
            modifier = Modifier.testTag(key + "-" + id)) {
            choose(id)
            picker.value = null
        }
    } }
}

@Composable
internal fun AccountFields(editor: CashEditor, account: CashAccount, initial: Long) {
    val full = Modifier.fillMaxWidth()
    var show by remember(account, initial) { mutableStateOf(false) }
    var opening by remember(account, initial) { mutableStateOf(initial.toString().removePrefix("-")) }
    var negative by remember(account, initial) { mutableStateOf(initial < 0) }
    var limit by remember(account) { mutableStateOf(account.credit.toString()) }
    var kind by remember(account) { mutableStateOf(account.kind) }
    var method by remember(account) { mutableStateOf(account.payment.orEmpty()) }
    CatalogRow(style("Rincian rekening","Account details"),manualKinds.getValue(kind),
        modifier=full.testTag("account-options"),mode=RowMode.Disclosure(show),open={show=!show})
    androidx.activity.compose.BackHandler(show){show=false}
    if(!show)return
    val picker = rememberFormPicker()
    BookChoice("Jenis", "account-kind", manualKinds, kind, picker) { kind = it }
    BookChoice("Metode bawaan", "account-method", mapOf("" to "Tidak diatur") + paymentKinds, method, picker) { method = it }
    Label("Saldo awal (Rp)", 14)
    Field(opening, "0", "account-opening", numeric = true) { opening = it }
    ChoiceCheck(style("Saldo negatif","Negative balance"),negative,full.testTag("account-sign")){negative=!negative}
    Label("Batas kredit (Rp)", 14)
    Field(limit, "0", "account-credit", numeric = true) { limit = it }
    val credit = limit.toLongOrNull()?.takeIf { it in 0..999_999_999_999L }
    val magnitude = opening.toLongOrNull()?.takeIf { it in 0..999_999_999_999L }
    val update = if (credit != null && magnitude != null) AccountSettings(kind, method.takeIf { it.isNotEmpty() },
        credit, if (negative) -magnitude else magnitude) else null
    val original = AccountSettings(account.kind, account.payment, account.credit, initial)
    if (update == null) Label("Masukkan angka hingga 12 digit.", 14, color = style.red)
    else if (initial != update.opening)
        Label("Saldo akhir ikut berubah sebesar selisih saldo awal. Riwayat transaksi tetap.", 14)
    Action("Tinjau perubahan", full.testTag("account-review"), true, update != null && update != original) {
        if (update != null) editor.preview(CashAction.Configure(account, initial, update))
    }
}

internal data class AccountAdjustment(val id: String, val account: String, val signed: Long,
    val note: String, val time: java.time.Instant)

@Composable
internal fun BalanceAdjustmentFields(editor: CashEditor, account: CashAccount, data: CashSnapshot) {
    val s = style
    val full = Modifier.fillMaxWidth()
    var show by remember(account) { mutableStateOf(false) }
    var target by remember(account) { mutableStateOf("") }
    var negative by remember(account) { mutableStateOf(false) }
    var note by remember(account) { mutableStateOf("") }
    var day by remember(account) { mutableStateOf("") }
    CatalogRow(s("Sesuaikan saldo","Adjust balance"),modifier=full.testTag("adjust-open"),
        mode=RowMode.Disclosure(show),open={show=!show})
    androidx.activity.compose.BackHandler(show){show=false}
    if (!show) return
    val history = data.adjustments.filter { it.account == account.id }
    if (history.isNotEmpty()) {
        Label(s("Riwayat penyesuaian", "Adjustment history"), 15, true)
        var limit by remember(history) { mutableIntStateOf(5) }
        CatalogGroup {
            for (row in history.take(limit)) CatalogRow(row.note, row.time.atZone(java.time.ZoneId.systemDefault())
                .toLocalDate().toString(), row.signed, modifier = Modifier.testTag("adjust-record-" + row.id))
        }
        if (history.size > limit) Action(s("Lainnya", "More"), full) { limit += 5 }
    }
    if (data.truncated) {
        if (editor.commands == null) {
            Label("Riwayat tidak lengkap. Penyesuaian belum tersedia.", 14)
            return
        }
        Label(s("Riwayat yang tampil sebagian. Penyesuaian memakai saldo rekening yang diperiksa server.",
            "History is partial. Adjustments use the account balance checked by the server."), 14)
    }
    Label("Saldo sebenarnya (Rp). Selisih dicatat terpisah dari belanja dan pemasukan.", 14)
    Field(target, "0", "adjust-amount", numeric = true) { target = it }
    ChoiceCheck(style("Saldo negatif","Negative balance"),negative,full.testTag("adjust-sign")){negative=!negative}
    Field(note, "Alasan penyesuaian", "adjust-note") { note = it }
    Field(day, "Tanggal opsional · TTTT-BB-HH", "adjust-date") { day = it }
    val date = bookDay(day)
    val today = java.time.LocalDate.now()
    val valid = day.isBlank() || (date != null && date <= today &&
        plannedTime(day, java.time.ZoneId.systemDefault()) != null)
    if (!valid) Label("Gunakan tanggal hari ini atau sebelumnya.", 14, color = s.red)
    val value = target.toLongOrNull()?.takeIf { it in 0..999_999_999_999L }?.let { if (negative) -it else it }
    if (value == account.balance) Label("Saldo sudah sesuai.", 14)
    Action("Tinjau penyesuaian", full.testTag("adjust-review"), true,
        valid && value != null && value != account.balance && note.trim().length <= 1000) {
        if (value != null) editor.preview(CashAction.Adjust(account, value, note.trim(), date))
    }
}
