package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
internal fun Receipt(entry: Entry, ledger: Ledger, model: LabModel, session: Session) {
    val s = style
    BookReceipt(JournalItem(entry.note.ifBlank { entry.category.name }, entry.signed, entry.isCashFlow),
        s.day(entry.date) + " " + entry.date.year + " · " + entry.time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
        mark = { Entity(entry.category) }) {
        @Composable fun AccountDetail(label: String, account: Account) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccountMark(account, 32.dp)
                Column(Modifier.weight(1f)) {
                    Label(label,12,color=s.muted)
                    Label(account.name,14,true)
                }
            }
        }
        AccountDetail(s("Rekening", "Account"), entry.account)
        Hairline()
        ReceiptField(s("Kategori", "Category"), if(entry.balanceAdjustment) s("Penyesuaian saldo","Balance adjustment") else entry.category.name)
        Hairline()
        if(entry.balanceAdjustment) ReceiptField(s("Jenis", "Type"), s("Koreksi saldo · bukan arus kas","Balance correction · not cash flow"))
        else if(entry.outsideWallet)ReceiptField(s("Jenis","Type"),s("Transfer luar buku","Outside-wallet transfer"))
        else if (entry.transfer == null) ReceiptField(s("Pembayaran", "Payment"), s.payment(entry.payment))
        else {
            val other = (ledger.entries + ledger.planned).firstOrNull { it.transfer == entry.transfer && it.id != entry.id }
            if (other != null) AccountDetail(s("Akun lawan", "Other account"), other.account)
        }
        ledger.catalog.payee(entry.payeeId)?.let { Hairline(); ReceiptField(s("Mitra", "Payee / payer"), it.name) }
        val tags = ledger.catalog.tags(entry.tagIds)
        if (tags.isNotEmpty()) { Hairline(); ReceiptField(s("Tag", "Tags"), tags.joinToString(", ") { it.name }) }
        entry.reference?.let { Hairline(); ReceiptField(s("Referensi", "Reference"), it) }
        entry.url?.let { Hairline(); ReceiptField("URL", it) }
        if (entry.isPlanned) { Hairline(); ReceiptField(s("Status", "Status"), s("Terencana", "Planned")) }
        if (entry.splits.isNotEmpty()) {
            Hairline()
            Label(s("Pembagian kategori", "Category allocations"), 13, true, s.muted)
            entry.categoryAllocations().forEach { (category, value) -> ReceiptField(category.name, s.money(value, true)) }
        }
    }
    ReceiptLinks(entry, ledger, model)
    if (entry.refundable() && (entry.signed < 0 || entry.splits.isEmpty())) {
        key(entry.id, ledger.refunds) { RefundPreview(entry, ledger, session, model) }
    }
    if(ledger.canDuplicateReceipt(entry)) RevealItem(3) {
        Action(s("Duplikat transaksi", "Duplicate transaction"), Modifier.fillMaxWidth().testTag("receipt-duplicate"), onClick = model::duplicateReceipt)
    }
    if(ledger.isLinkedLoanPayment(entry)) RevealItem(3) {
        Action(s("Kelola pembayaran","Manage payment"),Modifier.fillMaxWidth().testTag("receipt-loan")) {
            val profile=ledger.paymentLoan(entry)
            val payment=profile?.let{p->ledger.loanPayments(p.id).firstOrNull{it.transfer==entry.transfer}}
            if(profile!=null&&payment!=null)model.update{copy(panel=Panel.LoanPaymentDetail,selectedLoanId=profile.id,selectedLoanPaymentId=payment.id,loanIssue=null,receipt=null,receiptOrigin=null)}
        }
    }
    if(!(entry.balanceAdjustment&&(ledger.loan(entry.account.id)!=null||ledger.vehicle(entry.account.id)!=null))&&ledger.paymentLoan(entry)?.archived!=true&&!ledger.isLinkedLoanPayment(entry)) RevealItem(4) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
            if(!entry.balanceAdjustment && !entry.outsideWallet && !ledger.refundIndex.linked(entry.id)) Action(s("Ubah", "Edit"), Modifier.fillMaxWidth().testTag("receipt-edit"), primary = true, onClick = model::editReceipt)
            Hairline()
            IntentAction(s("Hapus", "Delete"), Modifier.fillMaxWidth().testTag("receipt-delete"),
                ActionIntent.Destructive, !session.saving) {
                model.update { if (panel == Panel.Receipt) copy(panel = Panel.Delete) else this }
            }
        }
    }
    OutsideWallet(entry,ledger,model)
}
