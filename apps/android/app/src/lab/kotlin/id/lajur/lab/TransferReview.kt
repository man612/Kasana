package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import id.lajur.mobile.BookSync
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.UUID

@Composable private fun TransferSide(label:String,account:Account) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants=true){}.padding(vertical=4.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
        AccountMark(account,36.dp)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(2.dp)) {
            Label(label,12,color=style.muted)
            Label(account.name,15,true)
        }
    }
}

@Composable private fun TransferPath(from:Account,to:Account,amount:Long) {
    val s=style
    Card {
        Label(s("Nominal transfer","Transfer amount"),13,color=s.muted)
        FittedRollingMoney(amount,30)
        Spacer(Modifier.height(2.dp))
        SheetRule()
        TransferSide(s("Dari","From"),from)
        SheetRule()
        TransferSide(s("Ke","To"),to)
    }
}

@Composable private fun RecordMoment(label:String,time:LocalTime,note:String,current:Boolean) {
    val s=style
    val stamp=time.format(DateTimeFormatter.ofPattern("HH:mm"))
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants=true){}.padding(vertical=3.dp),
        verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Label(label,13,true,if(current)s.blue else s.muted,Modifier.weight(1f))
            Label(stamp,14,true)
        }
        if(note.isNotBlank())Label(note,14)
    }
}

@Composable internal fun TransferMatch(review:SimilarEntry,ledger:Ledger) {
    val s=style
    val draft=review.draft
    val row=review.existing
    val day=s.day(row.date)+" "+row.date.year
    if(LocalDensity.current.fontScale>1.15f) {
        // Make both timestamps visible before the fixed confirmation footer.
        Card {
            Label(day,13,true,color=s.muted)
            FittedRollingMoney(requireNotNull(draft.amount),27)
            SheetRule()
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                @Composable fun Moment(label:String,time:LocalTime,active:Boolean) {
                    Column(Modifier.weight(1f).semantics(mergeDescendants=true){}) {
                        Label(label,12,true,color=if(active)s.blue else s.muted)
                        Label(time.format(DateTimeFormatter.ofPattern("HH:mm")),17,true)
                    }
                }
                Moment(s("Tercatat","Recorded"),row.time,false)
                Moment(s("Draf ini","Draft"),draft.time?:ledger.asOfTime,true)
            }
        }
        Card {
            TransferSide(s("Dari","From"),draft.from)
            SheetRule()
            TransferSide(s("Ke","To"),requireNotNull(draft.to))
        }
        if(row.note!=draft.note || row.note.isNotBlank())Card {
            if(row.note==draft.note) {
                Label(s("Catatan sama","Same note"),13,color=s.muted)
                Label(row.note,14,true)
            } else {
                Label(s("Tercatat","Recorded"),13,color=s.muted)
                Label(row.note.ifBlank{"—"},14)
                SheetRule()
                Label(s("Draf ini","Draft"),13,color=s.muted)
                Label(draft.note.ifBlank{"—"},14)
            }
        }
    } else {
        TransferPath(draft.from,requireNotNull(draft.to),requireNotNull(draft.amount))
        Card {
            Label(day,14,true)
            RecordMoment(s("Sudah dicatat","Already recorded"),row.time,row.note,false)
            SheetRule()
            RecordMoment(s("Draf ini","Current draft"),draft.time?:ledger.asOfTime,draft.note,true)
        }
    }
    Label(s("Catat lagi hanya jika ini transfer yang berbeda.",
        "Record again only if this is a separate transfer."),13,color=s.muted,
        modifier=Modifier.padding(horizontal=5.dp).semantics { liveRegion=LiveRegionMode.Polite })
}

@Composable internal fun TransferMatchActions(review:SimilarEntry,model:LabModel,enabled:Boolean,exit:()->Unit) {
    val s=style
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Action(s("Catat transfer kedua","Record a second transfer"),Modifier.fillMaxWidth().testTag("review-continue"),
            enabled=enabled){model.confirmSimilar(review)}
        Action(s("Kembali ke draf","Back to draft"),Modifier.fillMaxWidth().testTag("review-back"),true,enabled,exit)
    }
}

// This exercise never reads a user's book, activates the network or enrolls
// a device. It drives the same command/receipt verifier as the disk adapter.
internal class TransferExercise {
    private fun id()=UUID.randomUUID().toString()
    val source=Account(id(),"Tunai","#277359","TN",250000L)
    val target=Account(id(),"Tabungan","#426bb9","TB",0L)
    private val desk=TransferDesk(BookSync<Long>())
    private val scope=requireNotNull(desk.authorize("7",source.id,setOf(target.id),source.opening))
    private val posting=requireNotNull(desk.prepare(scope,id(),target.id,12500L))
    private val pair=id()
    private val debit=id()
    private val credit=id()
    var verified by mutableStateOf(false)
        private set
    fun checkReceipt() {
        if(verified)return
        val ticket=desk.lookup(scope)?:return
        val evidence="""{"actor":"7","command":"${posting.id}","legs":[{"row":"$debit","account":"${source.id}","signedRupiah":-12500,"pair":"$pair"},{"row":"$credit","account":"${target.id}","signedRupiah":12500,"pair":"$pair"}]}"""
        verified=desk.receive(ticket,evidence)
    }
}

@Composable internal fun TransferExerciseContent(exercise:TransferExercise,exit:()->Unit) {
    val s=style
    val verified=exercise.verified
    Card(Modifier.testTag(if(verified)"proof-matched" else "proof-pending").semantics{liveRegion=LiveRegionMode.Polite}) {
        PanelHeading(if(verified)LajurGlyph.Shield else LajurGlyph.Clock,
            if(verified)s("Transfer tercatat","Transfer recorded") else s("Status belum pasti","Status unknown"),
            if(verified)s("Nominal dan kedua rekening cocok.","The amount and both accounts match.")
            else s("Respons terputus. Periksa bukti sebelum mencatat lagi.",
                "The response was lost. Check the receipt before recording again."))
    }
    TransferPath(exercise.source,exercise.target,12500L)
    Label(s("Simulasi lokal · Saldo buku tetap","Local exercise · Book balance unchanged"),13,
        color=s.muted,modifier=Modifier.padding(horizontal=5.dp))
    if(!verified)Action(s("Periksa bukti","Check receipt"),Modifier.fillMaxWidth().testTag("proof-check"),true) {
        exercise.checkReceipt()
    }
    Action(if(verified)s("Selesai","Done") else s("Kembali","Back"),
        Modifier.fillMaxWidth().testTag("proof-close"),verified,onClick=exit)
}
