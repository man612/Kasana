package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.parseLabAmount
import kotlin.math.abs

// A null share consumes the whole refund. A null original denotes an external purchase.
internal data class RefundShare(val refund:String,val original:String?,val amount:Long?=null,val splitCategory:String?=null)

internal fun Entry.refundable() = isCashFlow && !isPlanned && signed != 0L && signed != Long.MIN_VALUE

// Validate the full proposed graph before exposing any net amounts. Whole IDR only.
internal fun refundRemainders(rows:List<Entry>, links:List<RefundShare>):Map<String,Long>? {
    val index=rows.associateBy { it.id }
    if(index.size!=rows.size)return null
    val refunds=links.mapTo(mutableSetOf()){it.refund}
    val remaining=mutableMapOf<String,Long>()
    val splits=mutableMapOf<Pair<String,String>,Long>()
    val pairs=mutableSetOf<Pair<String,String?>>()
    for((id,group) in links.groupBy{it.refund}){
        val source=index[id]?.takeIf{it.refundable()}?:return null
        if(group.size>1 && group.any{it.amount==null||it.original==null})return null
        var available=abs(source.signed)
        for(link in group){
            if(!pairs.add(id to link.original))return null
            val amount=link.amount?:available
            if(amount<=0 || amount>available)return null
            available-=amount
            val target=link.original
            if(target==null){
                if(link.amount!=null||link.splitCategory!=null)return null
                continue
            }
            val purchase=index[target]?.takeIf{it.refundable()}?:return null
            if(target in refunds || (source.signed<0)==(purchase.signed<0))return null
            val cap=remaining[target]?:abs(purchase.signed)
            if(amount>cap)return null
            remaining[target]=cap-amount
            val category=link.splitCategory?:continue
            val key=target to category
            val limit=splits[key]?:purchase.splits.singleOrNull{it.category.id==category}?.amount?:return null
            if(amount>limit)return null
            splits[key]=limit-amount
        }
        remaining[id]=available
    }
    return remaining.mapValues{(id,value)->if(index.getValue(id).signed<0)-value else value}
}

@Composable
internal fun RefundPreview(entry:Entry,ledger:Ledger){
    val s=style
    var open by remember(entry,ledger){mutableStateOf(false)}
    var digits by remember(entry,ledger){mutableStateOf("")}
    var selected by remember(entry,ledger){mutableStateOf<Entry?>(null)}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)){
        Action(if(open)s("Tutup simulasi","Close preview")else s("Simulasi pengembalian","Refund preview"),
            Modifier.fillMaxWidth().testTag("refund-preview")){
            open=!open
            selected=null
            digits=""
        }
        if(open){
            Label(s("Pilih dana masuk. Saldo dan laporan tetap sama.","Choose a credit. Balances and reports stay unchanged."),13,color=s.muted)
            val candidates=remember(entry,ledger){ledger.entries.filter{it.refundable()&&it.signed>0&&it.date>=entry.date}
                .sortedByDescending{it.date}}
            val credit=selected
            if(credit==null){
                var page by remember{mutableStateOf(0)}
                if(candidates.isEmpty())Label(s("Belum ada dana masuk sejak tanggal ini.","No credits since this date."),14)
                candidates.drop(page*4).take(4).forEach{row->
                    Action(s.day(row.date)+" · "+s.money(row.signed,true)+" · "+row.note.ifBlank{row.account.name},
                        Modifier.fillMaxWidth().testTag("refund-row-"+row.id)){
                        selected=row
                        digits=minOf(abs(entry.signed),row.signed).toString()
                    }
                }
                if(page>0)Action(s("Sebelumnya","Previous"),Modifier.fillMaxWidth()){page--}
                if((page+1)*4<candidates.size)Action(s("Berikutnya","Next"),Modifier.fillMaxWidth()){page++}
            }else{
                Action(s("Ganti dana masuk","Change credit")+" · "+s.money(credit.signed,true),Modifier.fillMaxWidth()){selected=null}
                Field(digits,s("Nominal pengembalian","Refund amount"),"refund-amount",numeric=true){digits=it}
                val amount=parseLabAmount(digits)
                val net=amount?.let{refundRemainders(listOf(entry,credit),listOf(RefundShare(credit.id,entry.id,it)))}
                if(net==null)Label(s("Isi nominal positif hingga ","Enter a positive amount up to ")+s.money(minOf(abs(entry.signed),credit.signed),false),14)
                else Column(Modifier.testTag("refund-result")){
                    Label(s("Pengeluaran bersih","Net expense")+" · "+s.money(abs(net.getValue(entry.id)),false),15,true)
                    Label(s("Sisa pemasukan","Remaining income")+" · "+s.money(net.getValue(credit.id),false),14)
                }
            }
        }
    }
}
