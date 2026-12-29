package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import id.lajur.mobile.parseLabAmount
import kotlin.math.abs

@Composable
internal fun RefundPreview(entry: Entry, ledger: Ledger, session: Session, model: LabModel, task:ReceiptTask) {
    val s = style
    val index = ledger.refundIndex
    val links = remember(ledger, entry) { ledger.refunds.filter { it.original == entry.id || it.refund == entry.id } }
    var open by task::open
    var editing by task::editing
    var removing by task::removing
    val enabled = !session.saving
    fun cancel(){
        if(!enabled)return
        open=false
        editing=null
        removing=null
    }
    androidx.activity.compose.BackHandler(task.refund){cancel()}
    val inset=if(!task.refund && links.isNotEmpty())Modifier.padding(LajurSpacing.inset) else Modifier
    Column(Modifier.fillMaxWidth().then(inset), verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
        if (links.isNotEmpty() && !open) {
            Label(s("Pengembalian","Refunds"), 15, true,
                modifier = Modifier.testTag("refund-saved"))
            ValuePair(s.money(index.net(entry).signed,true),Modifier.fillMaxWidth(),size=15) {
                Label(s("Nilai bersih","Net amount"),13,true)
            }
            Label(s("Lepas tautan sebelum mengubah transaksi. Saldo tetap sama.",
                "Unlink refunds before editing. Balances stay unchanged."),12,color=s.muted)
            for (link in links) {
                val other = index.counterpart(link, entry.id)
                val active = index.active(link)
                val original = if (entry.signed < 0) entry else other
                val category = original.splits.firstOrNull { it.category.id == link.splitCategory }?.category ?: original.category
                Hairline()
                ValuePair(s.money(requireNotNull(link.amount)),Modifier.fillMaxWidth()) {
                    Label(other.note.ifBlank { other.account.name },13,true)
                }
                Label(s.day(other.date)+" · "+other.account.name+" · "+category.name, 13, color=s.muted)
                if (!active) Label(s("Ditangguhkan selama transaksi pasangan di sampah.",
                    "Paused while the other transaction is in trash."), 13, color=s.muted)
                if (removing == link) {
                    Label(s("Lepas tautan ini? Kedua transaksi tetap ada.",
                        "Unlink this refund? Both records are retained."),14)
                    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                        Action(s("Batal","Cancel"),Modifier.weight(1f).testTag("refund-cancel"),enabled=enabled){ removing=null }
                        IntentAction(s("Lepas tautan","Unlink"),Modifier.weight(1f).testTag("refund-confirm"),
                            ActionIntent.Destructive,enabled){ model.saveRefund(ledger,entry.id,link,null) }
                    }
                } else if (!open && removing == null) {
                    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                        if (active) Action(s("Ubah bagian","Edit share"),Modifier.weight(1f).testTag("refund-edit-"+other.id),
                            enabled=enabled){ editing=link; open=true }
                        Action(s("Lepas","Unlink"),Modifier.weight(1f).testTag("refund-unlink-"+other.id),
                            enabled=enabled){ removing=link }
                    }
                }
            }
        }
        if (open) {
            DetailHeading(if(editing==null)s("Tautkan pengembalian","Link refund") else s("Ubah pengembalian","Edit refund"),
                "refund-close",enabled=enabled,back=::cancel)
            Card {
                ValuePair(s.money(entry.signed,true),Modifier.fillMaxWidth(),size=16){
                    Label(entry.note.ifBlank{entry.category.name},14,true)
                }
                Label(entry.account.name+" · "+s.day(entry.date)+" "+entry.date.year,13,color=s.muted)
            }
            val old = editing
            val fromCredit = entry.signed > 0
            var other by remember { mutableStateOf(old?.let { index.counterpart(it,entry.id) }) }
            val selected = other
            androidx.activity.compose.BackHandler(selected!=null && old==null){if(enabled)other=null}
            if (selected == null) {
                RefundPicker(entry,ledger) { other=it }
            } else {
                val purchase = if (fromCredit) selected else entry
                val credit = if (fromCredit) entry else selected
                RefundAmount(purchase,credit,ledger,old,enabled,fromCredit,
                    changeCredit={other=null},save={model.saveRefund(ledger,entry.id,old,it)})
            }
        } else if (removing == null && index.remainingRoom(entry)>0) {
            CatalogRow(if (links.isEmpty()) s("Tautkan pengembalian","Link refund") else s("Tambah pengembalian","Add refund"),
                glyph=LajurGlyph.Link,modifier=Modifier.testTag("refund-preview"),open=if(enabled) ({ open=true }) else null)
        }
        if (session.saveFailed) Label(s("Tautan gagal diperbarui. Periksa nominal dan coba lagi.",
            "Could not update link. Check the amount and retry."),14,color=s.red)
    }
}

@Composable
private fun RefundPicker(anchor: Entry, ledger: Ledger, select: (Entry)->Unit) {
    val s=style
    var query by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(0) }
    val candidates=remember(ledger,anchor) { ledger.refundCandidates(anchor) }
    Label(if (anchor.signed>0) s("Pilih pengeluaran asal","Choose original expense")
        else s("Pilih dana masuk","Choose a credit"),14,true)
    if(candidates.isEmpty()){
        Label(if(anchor.signed>0)s("Belum ada pengeluaran yang bisa ditautkan.","No eligible expense yet.")
            else s("Belum ada dana masuk yang bisa ditautkan.","No eligible credit yet."),14,color=s.muted)
        return
    }
    val rows=remember(candidates,query) {
        val q=query.trim()
        if (q.isEmpty()) candidates else candidates.filter {
            it.note.contains(q,true) || it.account.name.contains(q,true) || abs(it.signed).toString().contains(q) || it.category.name.contains(q,true)
        }
    }
    SearchEntry(query,s("Cari catatan, rekening, nominal","Find note, account, amount"),"refund-search") {
        query=it.take(100)
        page=0
    }
    if (rows.isEmpty()) {
        Label(s("Tidak ada hasil pencarian.","No search results."),14)
        BareAction(s("Hapus pencarian","Clear search"),Modifier.testTag("refund-clear")){query="";page=0}
    } else CatalogGroup(picker=true) {
        rows.drop(page*4).take(4).forEachIndexed { i,row ->
            if(i>0) SheetRule()
            CatalogRow(row.note.ifBlank { row.account.name },s.day(row.date)+" · "+row.account.name,
                amount=ledger.refundIndex.remainingRoom(row),modifier=Modifier.testTag("refund-row-"+row.id),
                open={ select(row) })
        }
    }
    if (page>0) Action(s("Sebelumnya","Previous"),Modifier.fillMaxWidth()){page--}
    if ((page+1)*4<rows.size) Action(s("Berikutnya","Next"),Modifier.fillMaxWidth()){page++}
}

@Composable
private fun RefundAmount(purchase: Entry, credit: Entry, ledger: Ledger, old: RefundShare?, enabled: Boolean, fromCredit: Boolean,
    changeCredit: ()->Unit, save: (RefundShare)->Unit) {
    val s=style
    val index=ledger.refundIndex
    val oldAmount=old?.amount ?: 0L
    fun room(split:String?) = index.available(purchase,split) + if (old?.splitCategory==split) oldAmount else 0L
    val creditRoom=index.available(credit)+oldAmount
    val options=(listOf(null)+purchase.splits.map { it.category.id }).filter { room(it)>0 }
    var target by remember { mutableStateOf(if(old!=null) old.splitCategory else options.first()) }
    val cap=minOf(room(target),creditRoom)
    var digits by remember { mutableStateOf((old?.amount ?: cap).toString()) }
    if (fromCredit) {
        Label(purchase.note.ifBlank { purchase.category.name }+" · "+s.money(purchase.signed,true),15,true)
        Label(purchase.account.name+" · "+s.day(purchase.date),13,color=s.muted)
    } else {
        Label(credit.note.ifBlank { credit.account.name }+" · "+s.money(credit.signed,true),15,true)
        Label(credit.account.name+" · "+s.day(credit.date),13,color=s.muted)
    }
    if (old==null) Action(if(fromCredit) s("Ganti pengeluaran","Change expense") else s("Ganti dana masuk","Change credit"),Modifier.fillMaxWidth(),enabled=enabled,onClick=changeCredit)
    if (purchase.splits.isNotEmpty()) {
        Label(s("Bagian pembelian","Purchase allocation"),14,true)
        val labels = options.map { id ->
            val name = if (id == null) purchase.category.name+s(" (utama)"," (primary)")
                else purchase.splits.single { it.category.id==id }.category.name
            name+" · "+s.money(room(id))
        }
        ChoiceSegments(labels, options.indexOf(target), { "refund-part-${options[it]}" },
            enabled = { enabled }, inverse=true, separated=true, vertical=true) { target=options[it] }
    }
    Label(s("Maksimal ","Maximum ")+s.money(cap),13,color=s.muted)
    Field(digits,s("Nominal pengembalian","Refund amount"),"refund-amount",numeric=true){ if(enabled) digits=it }
    val amount=parseLabAmount(digits)
    val valid=amount!=null && amount in 1L..cap
    val proposal=RefundShare(credit.id,purchase.id,amount,target)
    if (!valid) Label(s("Masukkan nilai positif hingga ","Enter a positive value up to ")+s.money(cap),14,color=s.red)
    else Column(Modifier.testTag("refund-result").semantics { liveRegion=LiveRegionMode.Polite }) {
        val value=requireNotNull(amount)
        Label(s("Pengeluaran bersih","Net expense")+" · "+s.money(abs(index.net(purchase).signed)+oldAmount-value),15,true)
        Label(s("Sisa pemasukan","Remaining income")+" · "+s.money(index.net(credit).signed+oldAmount-value),14)
    }
    Label(s("Laporan berubah, saldo tetap.",
        "Reports change, balances stay the same."),13,color=s.muted)
    Action(if(enabled) s("Simpan tautan","Save link") else s("Menyimpan…","Saving…"),
        Modifier.fillMaxWidth().testTag("refund-save"),primary=true,enabled=enabled && valid && proposal!=old){ save(proposal) }
}
