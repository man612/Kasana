package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable internal fun TrashPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val selected=ledger.deleted.firstOrNull{it.key==session.selectedTrashId}
    fun title(batch:DeletedBatch)=if(batch.entries.size>1)s("Transfer internal","Internal transfer")
        else batch.entries.first().note.ifBlank{batch.entries.first().category.name}
    when(session.panel){
        Panel.Trash->{
            if(ledger.deleted.isEmpty())RevealItem(0){Card{
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    LajurIcon(LajurGlyph.Trash,s.muted)
                    Column{Label(s("Sampah kosong","Trash is empty"),18,true);Label(s("Transaksi yang dihapus akan muncul di sini.","Deleted transactions appear here."),13,color=s.muted)}
                }
            }}else{
                var choosing by rememberReading("TrashPanel.choosing",ledger){mutableStateOf(false)}
                if(choosing){
                    TrashSelection(ledger,session,model){choosing=false}
                    return
                }
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Trash,ledger.deleted.size.toString()+" "+s("item di sampah","items in trash"),
                        ledger.deleted.count{it.entries.size>1}.toString()+s(" transfer berpasangan"," paired transfers"))
                    Label(s("Pulihkan atau hapus permanen data sesi ini.","Restore or permanently remove records in this session."),13,color=s.muted)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Action(s("Pulihkan semua","Restore all"),Modifier.weight(1f).testTag("trash-restore-all"),true){
                            model.update{copy(panel=Panel.TrashRestoreAll,trashFailed=false)}
                        }
                        IntentAction(s("Kosongkan","Empty trash"),Modifier.weight(1f).testTag("trash-purge-all"),ActionIntent.Destructive,true){
                            model.update{copy(panel=Panel.TrashPurgeAll,trashFailed=false)}
                        }
                    }
                }}
                Action(s("Cari dan pilih transaksi","Search and select"),Modifier.fillMaxWidth().testTag("bin-start")){choosing=true}
                ledger.deleted.asReversed().forEachIndexed{i,batch->
                    val row=batch.entries.first()
                    RevealItem(i+1){CatalogGroup{
                        CatalogRow(title(batch),s.day(row.date)+" · "+if(batch.entries.size>1)
                            batch.entries.joinToString(" / "){it.account.name}else row.account.name,
                            if(batch.entries.size>1)kotlin.math.abs(row.signed)else row.signed,pigment(row.category.color),
                            modifier=Modifier.testTag("trash-row-"+batch.key),open={
                                model.update{copy(panel=Panel.TrashDetail,selectedTrashId=batch.key,trashFailed=false)}
                            })
                    }}
                }
            }
        }
        Panel.TrashDetail->{
            if(selected==null)return
            val row=selected.entries.first()
            RevealItem(0){Card{
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Entity(row.category)
                    Column(Modifier.weight(1f)){Label(title(selected),18,true);Label(s.day(row.date)+" "+row.date.year,12,color=s.muted)}
                }
                FittedRollingMoney(if(selected.entries.size>1)kotlin.math.abs(row.signed)else row.signed,30)
                Label(if(selected.planned)s("Transaksi terencana","Planned record")else s("Tidak termasuk saldo aktual","Excluded from actual balance"),12,color=s.muted)
            }}
            RevealItem(1){CatalogGroup{
                selected.entries.forEachIndexed{i,e->
                    if(i>0)SheetRule()
                    CatalogRow(e.account.name,if(selected.entries.size==1)e.category.name
                        else if(e.signed<0)s("Asal transfer","Transfer source") else s("Tujuan transfer","Transfer destination"),
                        e.signed,glyph=LajurGlyph.Wallet)
                    if(e.note.isNotBlank())CatalogRow(s("Catatan","Note"),e.note)
                    e.payeeId?.let{ledger.catalog.payee(it)?.let{p->CatalogRow(s("Penerima / pengirim","Payee / payer"),p.name)}}
                    if(e.tagIds.isNotEmpty())CatalogRow(s("Tag","Tags"),ledger.catalog.tags(e.tagIds).joinToString(", "){it.name})
                    e.splits.forEach{split->CatalogRow(split.category.name,split.note.ifBlank{null},split.amount)}
                }
            }}
            InsightFold("trash-impact",s("Saldo jika dipulihkan","Balances after restore")){
                val impact=remember(ledger,selected){ledger.restoreImpact(selected)}
                if(impact==null)Label(s("Pemulihan tidak tersedia.","Cannot restore this item."),14,color=s.red)
                else if(impact.isEmpty())Label(s("Saldo tetap.","Balances unchanged."),14)
                else for((a,n) in impact)CatalogRow(a.name,s.money(n.first)+" → "+s.money(n.second))
            }
            RevealItem(2){Action(s("Pulihkan transaksi","Restore transaction"),Modifier.fillMaxWidth().testTag("trash-restore"),true,!session.saving){
                model.applyTrash(TrashChange(TrashAction.Restore,selected.key))
            }}
            RevealItem(3){IntentAction(s("Hapus permanen","Delete permanently"),Modifier.fillMaxWidth().testTag("trash-purge"),ActionIntent.Destructive,!session.saving){
                model.update{copy(panel=Panel.TrashPurge,trashFailed=false)}
            }}
            if(session.trashFailed)Label(s("Tidak dapat memulihkan transaksi.","Could not restore record."),13,color=s.red)
        }
        Panel.TrashPurge,Panel.TrashRestoreAll,Panel.TrashPurgeAll->{
            val restore=session.panel==Panel.TrashRestoreAll
            val all=session.panel!=Panel.TrashPurge
            val count=if(all)ledger.deleted.size else 1
            val action=if(restore)TrashAction.RestoreAll else if(all)TrashAction.PurgeAll else TrashAction.Purge
            val headline=if(restore)s("Pulihkan semua?","Restore all?")else if(all)s("Kosongkan sampah?","Empty trash?")else s("Hapus permanen?","Delete permanently?")
            val entries=if(all)ledger.deleted.flatMap{it.entries} else selected?.entries.orEmpty()
            val planned=entries.count{it.isPlanned}
            val subject=if(all) s("${entries.size-planned} baris aktual · $planned terencana",
                "${entries.size-planned} posted rows · $planned planned")
                else entries.joinToString("\n"){s.entrySubject(it)}
            val description=if(restore)s("$count item dipulihkan ke status awal; saldo aktual dihitung kembali.",
                "$count items return to their original state; actual balances are recalculated.")
                else s("$count item dihapus permanen. Tindakan ini tidak dapat dibatalkan dan tidak mengubah saldo aktual.",
                    "$count items will be permanently deleted. This cannot be undone and does not change actual balances.")
            Confirmation(headline,description,s("Batal","Cancel"),
                if(restore)s("Pulihkan","Restore") else s("Hapus permanen","Delete permanently"),
                "trash-confirm",!session.saving&&count>0&&(all||selected!=null),session.trashFailed,{model.update{back()}},
                intent=if(restore)ActionIntent.Primary else ActionIntent.Destructive,subject=subject,
                symbol=if(restore)LajurGlyph.Clock else null) {
                model.applyTrash(TrashChange(action,if(all)null else selected?.key))
            }
        }
        else->Unit
    }
}
