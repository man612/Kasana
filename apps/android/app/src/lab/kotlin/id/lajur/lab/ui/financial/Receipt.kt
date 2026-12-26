package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal class ReceiptTask {
    var outside by mutableStateOf(false)
    var open by mutableStateOf(false)
    var editing by mutableStateOf<RefundShare?>(null)
    var removing by mutableStateOf<RefundShare?>(null)
    val refund get()=open || removing!=null
}

@Composable
internal fun Receipt(entry: Entry, ledger: Ledger, model: LabModel, session: Session) {
    val s = style
    val task=remember(entry,ledger.refunds){ReceiptTask()}
    if(task.outside) {
        OutsideWallet(entry,ledger,model,task,session.saving)
        return
    }
    if(task.refund) {
        RefundPreview(entry,ledger,session,model,task)
        return
    }
    BookReceipt(JournalItem(entry.note.ifBlank { entry.category.name }, entry.signed, entry.isCashFlow),
        s.day(entry.date) + " " + entry.date.year + " · " + entry.time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
        mark = { Entity(entry.category) }) {
        @Composable fun AccountDetail(label: String, account: Account) {
            ReceiptField(label,account.name)
        }
        AccountDetail(s("Rekening", "Account"), entry.account)
        Hairline()
        ReceiptField(s("Kategori", "Category"), if(entry.balanceAdjustment) s("Penyesuaian saldo","Balance adjustment") else ledger.categoryPath(entry.category.id))
        Hairline()
        if(entry.balanceAdjustment) ReceiptField(s("Jenis", "Type"), s("Koreksi saldo · bukan arus kas","Balance correction · not cash flow"))
        else if(entry.outsideWallet)ReceiptField(s("Jenis","Type"),s("Transfer luar buku","Outside-wallet transfer"))
        else if (entry.transfer == null) ReceiptField(s("Pembayaran", "Payment"), s.payment(entry.payment))
        else {
            val other = (ledger.entries + ledger.planned).firstOrNull { it.transfer == entry.transfer && it.id != entry.id }
            if (other != null) AccountDetail(if(entry.signed<0)s("Ke rekening", "To account") else s("Dari rekening","From account"), other.account)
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
    // A review replaces the other commands, including the destructive footer.
    val refund=entry.refundable() && (entry.signed < 0 || entry.splits.isEmpty())
    val duplicate=ledger.canDuplicateReceipt(entry)
    val outside=remember(ledger,entry){ledger.canClassifyOutside(entry)}
    ReceiptLinks(entry, ledger, model)
    if(refund || duplicate || outside) RevealItem(3) {
        CatalogGroup {
            if(refund) key(entry.id, ledger.refunds) {
                RefundPreview(entry, ledger, session, model, task)
            }
            if(duplicate) {
                if(refund)SheetRule()
                CatalogRow(s("Duplikat transaksi", "Duplicate transaction"),glyph=LajurGlyph.Layers,
                    modifier=Modifier.testTag("receipt-duplicate"),open=model::duplicateReceipt)
            }
            if(outside) {
                if(refund || duplicate)SheetRule()
                OutsideWallet(entry,ledger,model,task,session.saving)
            }
        }
    }
    if(ledger.isLinkedLoanPayment(entry)) RevealItem(3) {
        Action(s("Kelola pembayaran","Manage payment"),Modifier.fillMaxWidth().testTag("receipt-loan")) {
            val profile=ledger.paymentLoan(entry)
            val payment=profile?.let{p->ledger.loanPayments(p.id).firstOrNull{it.transfer==entry.transfer}}
            if(profile!=null&&payment!=null)model.update{copy(panel=Panel.LoanPaymentDetail,selectedLoanId=profile.id,selectedLoanPaymentId=payment.id,loanIssue=null,receipt=null,receiptOrigin=null)}
        }
    }
    if(!(entry.balanceAdjustment&&(ledger.loan(entry.account.id)!=null||ledger.vehicle(entry.account.id)!=null))&&ledger.paymentLoan(entry)?.archived!=true&&!ledger.isLinkedLoanPayment(entry)) RevealItem(4) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
            if(!entry.balanceAdjustment && !entry.outsideWallet && !ledger.refundIndex.linked(entry.id)) Action(s("Ubah", "Edit"), Modifier.weight(1f).testTag("receipt-edit"), primary = true, onClick = model::editReceipt)
            IntentAction(s("Hapus", "Delete"), Modifier.weight(1f).testTag("receipt-delete"),
                ActionIntent.Destructive, !session.saving) {
                model.update { if (panel == Panel.Receipt) copy(panel = Panel.Delete) else this }
            }
        }
    }
}
