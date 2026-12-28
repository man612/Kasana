package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import id.lajur.mobile.parseLabAmount

private fun Style.interval(value:TagCadence)=when(value){
    TagCadence.Immediate->invoke("Saat buku berubah","On book changes")
    TagCadence.Daily->invoke("Harian","Daily")
    TagCadence.Weekly->invoke("Senin","Mondays")
    TagCadence.Monthly->invoke("Bulanan","Monthly")
    TagCadence.Quarterly->invoke("Triwulan","Quarterly")
    TagCadence.Yearly->invoke("Tahunan","Yearly")
}

@Composable internal fun TagAlertPanel(session:Session,book:Ledger,tag:TxTag,model:LabModel){
    val s=style
    val rules=session.tagAlerts.filter{it.tag==tag.id}
    InsightFold("tag-alerts",s("Pengingat tag","Tag reminders")+" · "+rules.size){
        Label(s("Aturan ikut tersimpan jika penyimpanan buku aktif. Menghitung nominal asli tanpa tanda, termasuk koreksi. Rencana tidak dihitung. Tidak ada notifikasi latar belakang.",
            "Rules are saved with an opted-in book. Uses absolute posted amounts including adjustments, excludes plans. No background notifications."),13,color=s.muted)
        var editing by remember(tag.id){mutableStateOf<Int?>(null)}
        var deleting by remember(tag.id){mutableStateOf<TagAlert?>(null)}
        val index=editing
        if(index==null){
            Action(s("Tambah pengingat","Add reminder"),Modifier.fillMaxWidth().testTag("tag-alert-add")){editing=-1}
            rules.forEachIndexed{i,rule->
                val result=remember(book,rule){book.evaluateTag(rule)}
                Card{
                    Label(s.interval(rule.cadence)+" · "+(rule.threshold?.let{"> "+s.money(it)}
                        ?:s("Transaksi baru","New records")),15,true)
                    Label(when{
                        !rule.enabled->s("Dijeda","Paused")
                        result.triggered->s("Perlu diperiksa","Review due")
                        else->s("Jadwal pemeriksaan · ","Check date · ")+result.next
                    },14,true,if(result.triggered)s.red else s.muted,Modifier.testTag("tag-alert-status-"+i))
                    CatalogRow(result.from.toString()+" – "+book.asOf,result.ids.size.toString()+s(" transaksi · "," records · ")+s.grossMoney(result.amount))
                    if(result.ids.isNotEmpty())Action(s("Lihat transaksi","Review records"),Modifier.fillMaxWidth().testTag("tag-alert-journal-"+i)){
                        model.update{if(ledger!==book || selectedEntityId!=tag.id || panel!=Panel.TagDetail || rule !in tagAlerts)this
                            else openJournal(JournalFilter(tagId=tag.id,from=result.from,until=book.asOf))}
                    }
                    if(rule.threshold==null && result.triggered)Action(s("Tandai diperiksa","Mark reviewed"),Modifier.fillMaxWidth().testTag("tag-alert-read-"+i)){
                        model.update{setTagAlert(book,rule,rule.copy(reviewed=rule.reviewed+result.ids))}
                    }
                    if(deleting===rule){
                        Label(s("Hapus pengingat ini? Transaksi tetap ada.","Delete this reminder? Records will remain."),14,true)
                        IntentAction(s("Hapus","Delete"),Modifier.fillMaxWidth().testTag("tag-alert-confirm"),ActionIntent.Destructive,true){
                            model.update{setTagAlert(book,rule,null)};deleting=null
                        }
                        Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){deleting=null}
                    }else{
                        Action(if(rule.enabled)s("Jeda","Pause")else s("Aktifkan","Resume"),Modifier.fillMaxWidth().testTag("tag-alert-toggle-"+i)){
                            model.update{setTagAlert(book,rule,rule.copy(enabled=!rule.enabled))}
                        }
                        Action(s("Ubah","Edit"),Modifier.fillMaxWidth().testTag("tag-alert-edit-"+i)){deleting=null;editing=i}
                        Action(s("Hapus pengingat","Delete reminder"),Modifier.fillMaxWidth().testTag("tag-alert-delete-"+i)){deleting=rule}
                    }
                }
            }
        }else key(index,tag.id){
            val old=rules.getOrNull(index)
            var period by remember{mutableStateOf(old?.cadence?:TagCadence.Immediate)}
            var amount by remember{mutableStateOf(old?.threshold?.toString().orEmpty())}
            var day by remember{mutableStateOf((old?.day?:1).toString())}
            var checkAmount by remember{mutableStateOf(old?.threshold!=null)}
            Card{
                for(c in TagCadence.entries)CatalogRow(s.interval(c),mode=RowMode.Radio(period==c),
                    modifier=Modifier.testTag("tag-period-"+c.name),open={period=c})
                if(period.span!=0)Field(day,s("Tanggal 1–31","Day 1–31"),"tag-alert-day",true){day=it.take(2)}
                CatalogRow(s("Transaksi baru","New records"),mode=RowMode.Radio(!checkAmount),open={checkAmount=false})
                CatalogRow(s("Total melebihi batas","Total exceeds threshold"),mode=RowMode.Radio(checkAmount),
                    modifier=Modifier.testTag("tag-alert-amount"),open={checkAmount=true})
                if(checkAmount)Field(amount,s("Batas rupiah","Limit in IDR"),"tag-alert-limit",true){amount=it}
                val value=if(checkAmount)parseLabAmount(amount) else null
                val proposed=TagAlert(tag.id,period,if(period.span==0)1 else day.toIntOrNull()?:0,value,old?.enabled?:true)
                val valid=proposed.valid && (!checkAmount || value!=null)
                val duplicate=rules.any{it!==old && it.sameRule(proposed)}
                if(duplicate)Label(s("Aturan ini sudah ada.","This rule already exists."),13,color=s.red)
                if(valid)Label(s("Jadwal terdekat · ","Next check · ")+period.next(book.asOf,proposed.day),13)
                Action(s("Simpan pengingat","Save reminder"),Modifier.fillMaxWidth().testTag("tag-alert-save"),true,
                    valid && !duplicate && old?.sameRule(proposed)!=true){
                    model.update{setTagAlert(book,old,proposed)};editing=null
                }
                Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){editing=null}
            }
        }
    }
}
