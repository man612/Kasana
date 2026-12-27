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
    var links by mutableStateOf(false)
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
    if(task.links) {
        ReceiptLinks(entry,ledger,model,task)
        return
    }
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
        if(entry.transfer!=null) {
            val pair=remember(ledger,entry) {
                (if(entry.isPlanned)ledger.planned else ledger.entries)
                    .filter{ it.transfer==entry.transfer }
            }
            pair.firstOrNull{it.signed<0}?.let { ReceiptField(s("Dari rekening","From account"),it.account.name) }
            Hairline()
            pair.firstOrNull{it.signed>0}?.let { ReceiptField(s("Ke rekening","To account"),it.account.name) }
            Hairline()
            Label(if(entry.signed<0)s("Sisi keluar · kedua rekening terhubung.","Outgoing side · both accounts are linked.")
                else s("Sisi masuk · kedua rekening terhubung.","Incoming side · both accounts are linked."),13,color=s.muted,
                modifier=Modifier.testTag("receipt-pair"))
        } else {
            ReceiptField(s("Rekening","Account"),entry.account.name)
            Hairline()
            ReceiptField(s("Kategori","Category"),if(entry.balanceAdjustment)s("Penyesuaian saldo","Balance adjustment")
                else ledger.categoryPath(entry.category.id))
            Hairline()
            if(entry.balanceAdjustment) ReceiptField(s("Jenis","Type"),s("Koreksi saldo · bukan arus kas","Balance correction · not cash flow"))
            else if(entry.outsideWallet)ReceiptField(s("Jenis","Type"),s("Transfer luar buku","Outside-wallet transfer"))
            else ReceiptField(s("Pembayaran","Payment"),s.payment(entry.payment))
        }
        ledger.catalog.payee(entry.payeeId)?.let { Hairline(); ReceiptField(s("Mitra", "Payee / payer"), it.name) }
        val tags = ledger.catalog.tags(entry.tagIds)
        if (tags.isNotEmpty()) { Hairline(); ReceiptField(s("Tag", "Tags"), tags.joinToString(", ") { it.name }) }
        entry.reference?.let { Hairline(); ReceiptField(s("Referensi", "Reference"), it) }
        entry.url?.let { Hairline(); ReceiptField(s("Tautan","Link"), it) }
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
    val linkedLoan=ledger.isLinkedLoanPayment(entry)
    val mutable=!(entry.balanceAdjustment && (ledger.loan(entry.account.id)!=null || ledger.vehicle(entry.account.id)!=null)) &&
        ledger.paymentLoan(entry)?.archived!=true && !linkedLoan
    if(mutable && !entry.balanceAdjustment && !entry.outsideWallet && !ledger.refundIndex.linked(entry.id)) {
        Action(if(entry.transfer!=null)s("Ubah kedua sisi transfer","Edit both transfer entries") else s("Ubah transaksi","Edit transaction"),
            Modifier.fillMaxWidth().testTag("receipt-edit"),primary=true,enabled=!session.saving,onClick=model::editReceipt)
    }
    ReceiptLinks(entry,ledger,model,task)
    if(refund || duplicate || outside) RevealItem(3) {
        CatalogGroup {
            if(refund) key(entry.id, ledger.refunds) {
                RefundPreview(entry, ledger, session, model, task)
            }
            if(duplicate) {
                if(refund) SheetRule()
                CatalogRow(s("Buat salinan","Make a copy"),s("Periksa sebelum disimpan","Review before saving"),glyph=LajurGlyph.Layers,
                    modifier=Modifier.testTag("receipt-duplicate"),open=model::duplicateReceipt)
            }
            if(outside) {
                if(duplicate || refund) SheetRule()
                OutsideWallet(entry,ledger,model,task,session.saving)
            }
        }
    }
    if(linkedLoan) RevealItem(3) {
        Action(s("Kelola pembayaran","Manage payment"),Modifier.fillMaxWidth().testTag("receipt-loan")) {
            val profile=ledger.paymentLoan(entry)
            val payment=profile?.let{p->ledger.loanPayments(p.id).firstOrNull{it.transfer==entry.transfer}}
            if(profile!=null&&payment!=null)model.update{copy(panel=Panel.LoanPaymentDetail,selectedLoanId=profile.id,selectedLoanPaymentId=payment.id,loanIssue=null,receipt=null,receiptOrigin=null)}
        }
    }
    if(mutable) RevealItem(4) {
        IntentAction(if(entry.transfer==null)s("Pindahkan ke sampah","Move to trash")
            else s("Pindahkan kedua sisi ke sampah","Move both entries to trash"),
            Modifier.fillMaxWidth().testTag("receipt-delete"),ActionIntent.Destructive,!session.saving) {
            model.update { if (panel == Panel.Receipt) copy(panel = Panel.Delete) else this }
        }
    }
}
