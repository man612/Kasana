package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigInteger

internal enum class BinFilter{All,Posted,Planned,Transfers,Income,Expense}
internal fun Ledger.findDeleted(term:String,kind:BinFilter,oldest:Boolean):List<DeletedBatch>{
    val q=term.trim()
    val matches=deleted.asReversed().filter{batch->
        val head=batch.entries.first()
        val applies=when(kind){
            BinFilter.All->true
            BinFilter.Posted->!batch.planned
            BinFilter.Planned->batch.planned
            BinFilter.Transfers->head.isTransfer
            BinFilter.Income->head.isCashFlow && head.signed>0
            BinFilter.Expense->head.isCashFlow && head.signed<0
        }
        applies && (q.isEmpty() || batch.entries.any{row->
            row.note.contains(q,true) || row.account.name.contains(q,true) || row.category.name.contains(q,true) ||
                row.reference?.contains(q,true)==true || row.date.toString().contains(q) ||
                catalog.payee(row.payeeId)?.name?.contains(q,true)==true ||
                row.splits.any{it.category.name.contains(q,true) || it.note.contains(q,true)} ||
                row.signed.toBigInteger().abs().toString()==q
        })
    }
    return if(oldest)matches.sortedBy{it.entries.first().date} else matches
}
internal fun List<DeletedBatch>.restoreDeltas():Map<Account,BigInteger> =
    filterNot{it.planned}.flatMap{it.entries}.groupBy{it.account}.mapValues{(_,rows)->rows.sumOf{it.signed.toBigInteger()}}

private fun Style.binName(kind:BinFilter)=when(kind){
    BinFilter.All->invoke("Semua","All")
    BinFilter.Posted->invoke("Tercatat","Posted")
    BinFilter.Planned->invoke("Terencana","Planned")
    BinFilter.Transfers->invoke("Transfer","Transfers")
    BinFilter.Income->invoke("Pemasukan","Income")
    BinFilter.Expense->invoke("Pengeluaran","Expenses")
}

@Composable internal fun TrashSelection(book:Ledger,session:Session,model:LabModel,close:()->Unit){
    val s=style
    key(book){
        var query by rememberReading("TrashSelection.query"){mutableStateOf("")}
        var kind by rememberReading("TrashSelection.kind"){mutableStateOf(BinFilter.All)}
        var oldest by rememberReading("TrashSelection.oldest"){mutableStateOf(false)}
        var ids by remember(query,kind){mutableStateOf(emptySet<String>())}
        var review by remember(ids){mutableStateOf<TrashAction?>(null)}
        var limit by remember(query,kind,oldest){mutableIntStateOf(10)}
        val matches=remember(query,kind,oldest){book.findDeleted(query,kind,oldest)}
        val selected=remember(matches,ids){matches.filter{it.key in ids}}
        val action=review
        BackHandler{if(!session.saving){if(review!=null)review=null else close()}}
        if(action==null){
            Card{
                SearchEntry(query,s("Catatan, rekening, tanggal, nominal","Note, account, date, amount"),"bin-search"){query=it.take(100)}
                InsightFold("bin-filter",s.binName(kind)){
                    for(k in BinFilter.entries)CatalogRow(s.binName(k),mode=RowMode.Radio(k==kind),
                        modifier=Modifier.testTag("bin-kind-"+k.name),open={kind=k})
                }
                Action(if(oldest)s("Urutan penghapusan terbaru","Recently deleted")else s("Tanggal transaksi terlama","Oldest transaction first"),
                    Modifier.fillMaxWidth().testTag("bin-sort")){oldest=!oldest}
                Label(matches.size.toString()+s(" hasil · "," matches · ")+ids.size+s(" dipilih"," selected"),14,true)
                Label(s("Mengubah pencarian atau filter membatalkan pilihan.","Changing the search or filter clears selection."),12,color=s.muted)
                if(matches.size in 1..100)Action(s("Pilih semua hasil","Select all matches"),Modifier.fillMaxWidth().testTag("bin-all")){
                    ids=matches.mapTo(mutableSetOf()){it.key}
                }
                if(ids.isNotEmpty())Action(s("Lepas semua","Clear selection"),Modifier.fillMaxWidth()){ids=emptySet()}
                Action(s("Tutup pencarian","Close search"),Modifier.fillMaxWidth().testTag("bin-close")){close()}
            }
            for(batch in matches.take(limit)){
                val picked=batch.key in ids
                BinRow(batch,picked,if(picked || ids.size<100)({ids=if(picked)ids-batch.key else ids+batch.key})else null)
            }
            if(limit<matches.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=10}
            if(selected.isNotEmpty()){
                Action(s("Tinjau pemulihan","Review restore"),Modifier.fillMaxWidth().testTag("bin-restore")){review=TrashAction.RestoreSelected}
                IntentAction(s("Tinjau penghapusan","Review deletion"),Modifier.fillMaxWidth().testTag("bin-purge"),
                    ActionIntent.Destructive,true){review=TrashAction.PurgeSelected}
            }
        }else{
            val restore=action==TrashAction.RestoreSelected
            val allowed=remember(book,selected,restore){
                !restore || book.canRestoreRows(selected.flatMap{it.entries})
            }
            Card{
                Label(if(restore)s("Pulihkan pilihan?","Restore selection?")else s("Hapus permanen?","Delete permanently?"),18,true)
                Label(ids.size.toString()+s(" item · "," items · ")+selected.count{it.planned}+s(" terencana"," planned"),14)
                if(!allowed)RestoreBlocked()
                else if(restore){
                    Label(s("Perkiraan saldo setelah dipulihkan. Rencana tidak memengaruhi saldo.",
                        "Expected balances after restore. Plans do not affect balances."),13,color=s.muted)
                    for((account,delta) in remember(selected){ selected.restoreDeltas() })CatalogRow(account.name,
                        s.grossMoney(book.balances.getValue(account).toBigInteger()+delta))
                }else Label(s("Tidak dapat dibatalkan. Saldo tetap. Tautan terkait akan dilepas.",
                    "Permanent. Balances stay the same. Related links will be removed."),14,true,s.red)
            }
            for(batch in selected)BinRow(batch,null,null)
            if(session.trashFailed)Label(s("Gagal. Tidak ada yang berubah.","Failed. Nothing changed."),14,color=s.red)
            Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("bin-cancel"),enabled=!session.saving){review=null}
            IntentAction(if(restore)s("Pulihkan pilihan","Restore selection")else s("Hapus permanen","Delete permanently"),
                Modifier.fillMaxWidth().testTag("bin-confirm"),if(restore)ActionIntent.Primary else ActionIntent.Destructive,
                !session.saving && allowed && selected.size==ids.size && ids.isNotEmpty()){
                model.applyTrash(TrashChange(action,keys=ids.toSet()),book)
            }
        }
    }
}

@Composable private fun BinRow(batch:DeletedBatch,checked:Boolean?,pick:(()->Unit)?){
    val s=style
    val row=batch.entries.first()
    val title=when{
        row.outsideWallet->s("Transfer luar buku","Outside-wallet transfer")
        row.transfer!=null->s("Transfer","Transfer")
        else->row.note.ifBlank{row.category.name}
    }
    CatalogRow(title,row.date.toString()+" · "+batch.entries.joinToString(" / "){it.account.name}+
        if(batch.planned)s(" · Terencana"," · Planned")else "",if(row.transfer!=null)kotlin.math.abs(row.signed)else row.signed,
        modifier=Modifier.testTag("bin-item-"+batch.key),mode=checked?.let { RowMode.Check(it) } ?: RowMode.Plain,open=pick)
}
