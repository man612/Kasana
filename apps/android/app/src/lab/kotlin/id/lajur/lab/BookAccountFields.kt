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
    choose: (String) -> Unit) {
    var open by remember(key) { mutableStateOf(false) }
    Action(title + " · " + choices[value].orEmpty(), Modifier.fillMaxWidth().testTag(key)) { open = !open }
    if (open) CatalogGroup {
        for ((id, name) in choices) CatalogRow(name, selected = id == value,
            modifier = Modifier.testTag(key + "-" + id)) {
            choose(id)
            open = false
        }
    }
}

@Composable
internal fun AccountFields(editor: CashEditor, account: CashAccount, initial: Long) {
    val full = Modifier.fillMaxWidth()
    var show by remember(account, initial) { mutableStateOf(false) }
    Action("Rincian · " + manualKinds.getValue(account.kind), full.testTag("account-options")) { show = !show }
    if (!show) return
    var opening by remember(account, initial) { mutableStateOf(initial.toString().removePrefix("-")) }
    var negative by remember(account, initial) { mutableStateOf(initial < 0) }
    var limit by remember(account) { mutableStateOf(account.credit.toString()) }
    var kind by remember(account) { mutableStateOf(account.kind) }
    var method by remember(account) { mutableStateOf(account.payment.orEmpty()) }
    BookChoice("Jenis", "account-kind", manualKinds, kind) { kind = it }
    BookChoice("Metode bawaan", "account-method", mapOf("" to "Tidak diatur") + paymentKinds, method) { method = it }
    Label("Saldo awal (Rp)", 14)
    Field(opening, "0", "account-opening", numeric = true) { opening = it }
    Action(if (negative) "Saldo negatif" else "Saldo positif", full.testTag("account-sign")) { negative = !negative }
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
