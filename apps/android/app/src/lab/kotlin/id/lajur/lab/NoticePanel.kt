package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

private enum class NoticeFilter { Current, Unread, Hidden }

@Composable internal fun NoticePanel(model:LabModel,list:NoticeList,marks:Map<NoticeId,NoticeMark>,close:()->Unit){
    val s=style
    var filter by remember{mutableStateOf(NoticeFilter.Current)}
    val rows=remember(list,marks,filter){
        list.items.filter{
            val state=list.status(it,marks)
            when(filter){
                NoticeFilter.Current->state!=NoticeState.Hidden
                NoticeFilter.Unread->state==NoticeState.Unread
                NoticeFilter.Hidden->state==NoticeState.Hidden
            }
        }
    }
    BackHandler(onBack=close)
    Action(s("Kembali ke menu","Back to menu"),Modifier.fillMaxWidth().testTag("notice-back")){close()}
    LazyColumn(Modifier.fillMaxSize().testTag("notice-list"),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item("controls"){
            Label(s("Pemberitahuan","Notifications"),18,true,modifier=Modifier.semantics{heading()})
            Label(s("Berdasarkan buku per ","Based on this book through ")+list.source.asOf+
                s(". Diperiksa di aplikasi, tanpa pengiriman latar belakang.",". Checked in app, no background delivery."),13,color=s.muted)
            CatalogGroup(radioGroup=true){
                for(option in NoticeFilter.entries)CatalogRow(when(option){
                    NoticeFilter.Current->s("Semua aktif","Current")
                    NoticeFilter.Unread->s("Belum dibaca","Unread")
                    NoticeFilter.Hidden->s("Disembunyikan","Hidden")
                },mode=RowMode.Radio(filter==option),modifier=Modifier.testTag("notice-filter-"+option.name),open={filter=option})
            }
            if(filter!=NoticeFilter.Hidden && rows.any{list.status(it,marks)==NoticeState.Unread}){
                Action(s("Tandai semua dibaca","Mark all read"),Modifier.fillMaxWidth().testTag("notice-read-all")){
                    model.update{changeNotices(list,null,NoticeState.Read)}
                }
            }
        }
        if(rows.isEmpty())item("empty"){
            Label(s("Tidak ada pemberitahuan di sini.","No notifications here."),14,
                modifier=Modifier.testTag("notice-empty").semantics{liveRegion=LiveRegionMode.Polite})
        }
        itemsIndexed(rows){index,item->
            val state=list.status(item,marks)
            val description=when(item.id.kind){
                NoticeKind.Goal->s("Tujuan tercapai","Goal reached")
                NoticeKind.Tracker->if(item.target)s("Target pelacak tercapai","Tracker target reached")else s("Batas pelacak terlampaui","Tracker limit exceeded")
                NoticeKind.Bill->s("Jatuh tempo","Due")
                NoticeKind.Tag->s("Pengingat tag","Tag reminder")
            }
            Card(Modifier.testTag("notice-row-"+index)){
                Label(description,13,true,color=s.muted)
                Label(item.title,16,true)
                item.date?.let{Label(it,13,color=s.muted)}
                item.amount?.let{Label(s.grossMoney(it),17,true)}
                if(state==NoticeState.Hidden){
                    Action(s("Tampilkan lagi","Show again"),Modifier.fillMaxWidth().testTag("notice-restore-"+index)){
                        model.update{changeNotices(list,item,NoticeState.Unread)}
                    }
                }else{
                    val unread=state==NoticeState.Unread
                    Label(if(unread)s("Belum dibaca","Unread")else s("Sudah dibaca","Read"),13,true,if(unread)s.blue else s.muted)
                    Action(if(item.range!=null)s("Lihat transaksi","View transactions")else s("Lihat rincian","View details"),
                        Modifier.fillMaxWidth().testTag("notice-open-"+index),true){
                        model.update{changeNotices(list,item,NoticeState.Read,open=true)}
                    }
                    Action(if(unread)s("Tandai dibaca","Mark read")else s("Tandai belum dibaca","Mark unread"),
                        Modifier.fillMaxWidth().testTag("notice-toggle-"+index)){
                        model.update{changeNotices(list,item,if(unread)NoticeState.Read else NoticeState.Unread)}
                    }
                    Action(s("Sembunyikan","Hide"),Modifier.fillMaxWidth().testTag("notice-hide-"+index)){
                        model.update{changeNotices(list,item,NoticeState.Hidden)}
                    }
                }
            }
        }
    }
}
