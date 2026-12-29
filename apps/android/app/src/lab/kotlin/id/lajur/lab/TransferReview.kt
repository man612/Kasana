package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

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
import kotlinx.serialization.encodeToString

@Composable private fun TransferSide(label:String,account:Account) {
    Row(Modifier.fillMaxWidth().semantics(mergeDescendants=true){}.padding(vertical=LajurSpacing.caption),
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item),verticalAlignment=Alignment.CenterVertically) {
        AccountMark(account,36.dp)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
            Label(label,12,color=style.muted)
            Label(account.name,15,true)
        }
    }
}

@Composable private fun TransferPath(from:Account,to:Account,amount:Long) {
    val s=style
    if(LocalDensity.current.fontScale>1.15f) {
        Card {
            FittedRollingMoney(amount,26,modifier=Modifier.testTag("proof-amount"))
            SheetRule()
            listOf(s("Dari","From") to from,s("Ke","To") to to).forEach { (label,account) ->
                Row(Modifier.fillMaxWidth().semantics(mergeDescendants=true){}.padding(vertical=LajurSpacing.space(3)),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
                    Label(label,12,color=s.muted,modifier=Modifier.widthIn(min=52.dp))
                    Label(account.name,14,true,modifier=Modifier.weight(1f))
                }
            }
        }
        return
    }
    Card {
        Label(s("Nominal transfer","Transfer amount"),13,color=s.muted)
        FittedRollingMoney(amount,30)
        Spacer(Modifier.height(LajurSpacing.space(2)))
        SheetRule()
        TransferSide(s("Dari","From"),from)
        SheetRule()
        TransferSide(s("Ke","To"),to)
    }
}

@Composable private fun RecordMoment(label:String,time:LocalTime,note:String,current:Boolean) {
    val s=style
    val stamp=time.format(DateTimeFormatter.ofPattern("HH:mm"))
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants=true){}.padding(vertical=LajurSpacing.space(3)),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
            Label(label,13,true,if(current)s.blue else s.muted,Modifier.weight(1f))
            Label(stamp,14,true)
        }
        if(note.isNotBlank())Label(note,14)
    }
}

@Composable private fun MultipleTransferMatches(review:SimilarEntry,ledger:Ledger){
    val s=style
    val draft=review.draft
    var index by remember(review){mutableIntStateOf(0)}
    val row=review.matches[index]
    val total=review.matches.size
    val day=s.day(row.date)+" "+row.date.year
    val stamp=remember{DateTimeFormatter.ofPattern("HH:mm",java.util.Locale.ROOT)}
    val exact=!draft.reference.isNullOrBlank() && draft.reference?.trim()==row.reference?.trim()
    Card{
        Label(day,13,true,color=s.muted)
        FittedRollingMoney(requireNotNull(draft.amount),28)
        Label(draft.from.name+" → "+requireNotNull(draft.to).name,14,true)
    }
    Card{
        ValuePair((index+1).toString()+" / "+total){
            Label(s("Perbandingan","Comparison"),14,true,modifier=Modifier.semantics{heading()})
        }
        SheetRule()
        Column(Modifier.fillMaxWidth().testTag("match-record").semantics(mergeDescendants=true){liveRegion=LiveRegionMode.Polite},
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
            ValuePair(row.time.format(stamp)){
                Label(if(draft.isPlanned)s("Terjadwal","Scheduled") else s("Tercatat","Recorded"),13,true,color=s.muted)
            }
            ValuePair((draft.time?:ledger.asOfTime).format(stamp),ink=s.blue){
                Label(s("Draf ini","Draft"),13,true,color=s.blue)
            }
            if(exact)Label(s("Nomor referensi sama","Same reference number"),13,true,color=symbolColor(LajurGlyph.Clock),
                modifier=Modifier.testTag("match-reference"))
            if(row.note==draft.note && row.note.isNotBlank())Label(row.note,14)
            else if(row.note!=draft.note){
                Label(s("Catatan lama · ","Recorded note · ")+row.note.ifBlank{"—"},13,color=s.muted)
                Label(s("Draf · ","Draft · ")+draft.note.ifBlank{"—"},13)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top=6.dp),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
            Action(s("Sebelumnya","Previous"),Modifier.weight(1f).testTag("match-prev"),enabled=index>0){if(index>0)index--}
            Action(s("Berikutnya","Next"),Modifier.weight(1f).testTag("match-next"),enabled=index<total-1){if(index<total-1)index++}
        }
    }
}

@Composable internal fun TransferMatch(review:SimilarEntry,ledger:Ledger) {
    val s=style
    val draft=review.draft
    val row=review.existing
    val day=s.day(row.date)+" "+row.date.year
    if(review.matches.size>1)MultipleTransferMatches(review,ledger)
    else if(LocalDensity.current.fontScale>1.15f) {
        // Make both timestamps visible before the fixed confirmation footer.
        Card {
            Label(day,13,true,color=s.muted)
            FittedRollingMoney(requireNotNull(draft.amount),27)
            SheetRule()
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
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
            if(row.note==draft.note) {
                Row(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.space(5)),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.content)) {
                    @Composable fun Moment(label:String,time:LocalTime,ink:androidx.compose.ui.graphics.Color) {
                        Column(Modifier.weight(1f).semantics(mergeDescendants=true){},
                            verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
                            Label(label,12,true,ink)
                            Label(time.format(DateTimeFormatter.ofPattern("HH:mm")),20,true)
                        }
                    }
                    Moment(s("Tercatat","Recorded"),row.time,s.muted)
                    Moment(s("Draf ini","Draft"),draft.time?:ledger.asOfTime,s.blue)
                }
                if(row.note.isNotBlank()) {
                    SheetRule()
                    Label(s("Catatan sama","Same note"),12,color=s.muted)
                    Label(row.note,14,true)
                }
            } else {
                RecordMoment(s("Sudah dicatat","Already recorded"),row.time,row.note,false)
                SheetRule()
                RecordMoment(s("Draf ini","Current draft"),draft.time?:ledger.asOfTime,draft.note,true)
            }
        }
    }
    if(review.matches.size==1 && !draft.reference.isNullOrBlank() && row.reference?.trim()==draft.reference?.trim())
        Label(s("Nomor referensi sama","Same reference number"),13,true,color=symbolColor(LajurGlyph.Clock),
            modifier=Modifier.testTag("match-reference"))
    Label(if(draft.editingId!=null)s("Periksa sebelum mengubah transfer ini.","Review before updating this transfer.")
        else s("Catat lagi hanya jika ini transfer yang berbeda.",
        "Record again only if this is a separate transfer."),13,color=s.muted,
        modifier=Modifier.padding(horizontal=LajurSpacing.space(5)).semantics { liveRegion=LiveRegionMode.Polite })
}

@Composable internal fun TransferMatchActions(review:SimilarEntry,model:LabModel,enabled:Boolean,exit:()->Unit): Unit = LajurSlot(UiPart.Footer) {
    val s=style
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
        val label=when{
            review.draft.editingId!=null->s("Simpan perubahan","Save changes")
            review.draft.isPlanned->s("Tetap jadwalkan","Schedule anyway")
            review.matches.size>1->s("Catat transfer baru","Record new transfer")
            else->s("Catat transfer kedua","Record a second transfer")
        }
        Action(label,Modifier.fillMaxWidth().testTag("review-continue"),
            enabled=enabled){model.confirmSimilar(review)}
        Action(s("Kembali ke draf","Back to draft"),Modifier.fillMaxWidth().testTag("review-back"),true,enabled,exit)
    }
}

// This exercise never reads a user's book, activates the network or enrolls
// a device. It drives the same command/receipt verifier as the disk adapter.
internal enum class ProofScenario { Match, Missing, Conflict, Expired, Revoked, SignedOut, Timeout, Damaged, AccessChanged }

internal class TransferExercise(private val scenario:ProofScenario=ProofScenario.Match) {
    private fun id()=UUID.randomUUID().toString()
    val source=Account(id(),"Tunai","#277359","TN",250000L)
    val target=Account(id(),"Tabungan","#426bb9","TB",0L)
    private val authority=SyntheticGrantSource { android.os.SystemClock.elapsedRealtime() }.apply {
        connectProjection(GrantBinding("7","demo",mapOf("cash" to source.id,"savings" to target.id),"cash")){
            val rows=listOf(source,target).map{GrantAccount(it.id,7,"IDR",it.opening,"active",GrantRole(true))}
            val wire=kotlinx.serialization.json.Json.encodeToString(rows)
            """{"status":"success","response":$wire}"""
        }
    }
    private val gate=LinkedTransfers(TransferDesk(BookSync<Long>()),authority)
    private val link=BookLink("demo","7",mapOf("cash" to source.id,"savings" to target.id))
    private fun open():Boolean {
        val request=gate.begin("demo","cash","savings",link)?:return false
        return gate.complete(request,authority.answer(request))
    }
    private val posting=run {
        check(open())
        requireNotNull(gate.prepare(id(),12500L))
    }
    private val pair=id()
    private val debit=id()
    private val credit=id()
    var state by mutableStateOf(ProofState.Pending)
        private set
    val privateState:Boolean get()=state in setOf(ProofState.Expired,ProofState.Revoked,ProofState.SignedOut,ProofState.Stale)
    fun checkReceipt() {
        if(state!=ProofState.Pending && state!=ProofState.Unavailable && state!=ProofState.Missing)return
        if(!open()) { state=ProofState.Revoked; return }
        val ticket=gate.lookup()?:run { state=ProofState.Unconfirmed; return }
        if(scenario==ProofScenario.SignedOut) {
            gate.close()
            state=ProofState.SignedOut
            return
        }
        val evidence="""{"status":"success","response":{"actor":"7","command":"${posting.id}","legs":[{"row":"$debit","account":"${source.id}","signedRupiah":-12500,"pair":"$pair"},{"row":"$credit","account":"${target.id}","signedRupiah":12500,"pair":"$pair"}]}}"""
        val success=ReceiptReply(200,"application/json","private, no-store",evidence)
        val reply=when(scenario) {
            ProofScenario.Missing -> ReceiptReply(404)
            ProofScenario.Conflict -> ReceiptReply(409)
            ProofScenario.Expired -> ReceiptReply(401)
            ProofScenario.Revoked -> ReceiptReply(403)
            ProofScenario.Damaged -> success.copy(body=evidence.dropLast(1))
            ProofScenario.Timeout -> if(state==ProofState.Pending)null else success
            else -> success
        }
        // A structurally correct reply is already in flight at revocation.
        if(scenario==ProofScenario.AccessChanged)authority.replace(null)
        state=gate.inspect(ticket,reply)
    }
}

@Composable internal fun ExerciseMenu(start:(ProofScenario)->Unit) {
    val s=style
    var expanded by remember { mutableStateOf(false) }
    Action(s("Simulasi transfer","Transfer exercise"),Modifier.fillMaxWidth().testTag("lab-transfer-proof")) {
        start(ProofScenario.Match)
    }
    CatalogGroup {
        CatalogRow(s("Uji kendala transfer","Transfer issues"),glyph=LajurGlyph.Shield,
            modifier=Modifier.testTag("proof-options"),open={expanded=!expanded})
        if(expanded) {
            for(case in ProofScenario.entries.drop(1)) {
                SheetRule()
                val name=when(case) {
                    ProofScenario.Missing -> s("Bukti belum ada","No receipt yet")
                    ProofScenario.Conflict -> s("Catatan berubah","Record changed")
                    ProofScenario.Expired -> s("Sesi berakhir","Session expired")
                    ProofScenario.Revoked -> s("Akses dicabut","Access revoked")
                    ProofScenario.SignedOut -> s("Keluar akun","Signed out")
                    ProofScenario.Timeout -> s("Koneksi terputus","Interrupted connection")
                    ProofScenario.AccessChanged -> s("Izin berubah saat menunggu","Access changed while waiting")
                    ProofScenario.Damaged -> s("Bukti rusak","Invalid receipt")
                    else -> error("Unexpected scenario")
                }
                CatalogRow(name,modifier=Modifier.testTag("scenario-"+case.name),open={start(case)})
            }
        }
    }
}

@Composable internal fun TransferExerciseContent(exercise:TransferExercise,exit:()->Unit) {
    val s=style
    val state=exercise.state
    val verified=state==ProofState.Verified
    val privateState=exercise.privateState
    val canRead=state in setOf(ProofState.Pending,ProofState.Missing,ProofState.Unavailable)
    val (title,detail)=when(state) {
        ProofState.Pending -> s("Status belum pasti","Status unknown") to
            s("Periksa bukti tanpa mengirim ulang transfer.","Check the receipt without sending again.")
        ProofState.Verified -> s("Transfer tercatat","Transfer recorded") to
            s("Nominal dan kedua rekening cocok.","Amount and both accounts match.")
        ProofState.Missing -> s("Bukti belum tersedia","No receipt yet") to
            s("Transfer mungkin sudah tercatat. Periksa lagi nanti.","The transfer may already be recorded. Check later.")
        ProofState.Conflict -> s("Catatan berubah","Record changed") to
            s("Cocokkan kedua mutasi di jurnal. Jangan transfer lagi.","Review both journal entries. Do not send again.")
        ProofState.Expired -> s("Sesi berakhir","Session expired") to
            s("Masuk lagi dengan akun yang sama untuk memeriksa bukti.","Sign in with the same account to check the receipt.")
        ProofState.Revoked -> s("Akses dicabut","Access revoked") to
            s("Periksa izin rekening sebelum melihat bukti.","Check account access before viewing the receipt.")
        ProofState.Stale -> s("Izin berubah","Access changed") to
            s("Detail disembunyikan. Periksa akses rekening sebelum mencoba lagi.",
                "Details hidden. Check account access before trying again.")
        ProofState.SignedOut -> s("Anda sudah keluar","Signed out") to
            s("Pemeriksaan berhenti. Detail transfer disembunyikan.","Check stopped. Transfer details are hidden.")
        ProofState.Unavailable -> s("Koneksi terputus","Connection lost") to
            s("Cek lagi saat tersambung. Jangan kirim ulang.","Check when online. Do not resend.")
        ProofState.Invalid -> s("Bukti tidak terbaca","Unreadable receipt") to
            s("Periksa mutasi di jurnal sebelum bertindak.","Check the journal before taking any action.")
        ProofState.Unconfirmed -> s("Bukti belum cocok","Receipt not verified") to
            s("Periksa catatan kedua rekening. Jangan transfer lagi.","Check both accounts. Do not send again.")
    }
    val tag=when(state) {
        ProofState.Verified -> "proof-matched"
        ProofState.Pending -> "proof-pending"
        else -> "proof-"+state.name
    }
    key(state) {
        FormWithPinnedAction(body={
            Card(Modifier.testTag(tag).semantics(mergeDescendants=true){liveRegion=LiveRegionMode.Polite}) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                    val icon=if(verified || privateState)LajurGlyph.Shield else if(canRead)LajurGlyph.Clock else LajurGlyph.Activity
                    Badge(icon,if(verified)s.green else if(canRead)symbolColor(icon) else s.red)
                    Label(title,17,true,modifier=Modifier.weight(1f).semantics{heading()})
                }
                Label(detail,13,color=s.muted,modifier=Modifier.padding(top=3.dp))
            }
            if(!privateState)TransferPath(exercise.source,exercise.target,12500L)
            Label(s("Simulasi lokal · Saldo buku tetap","Offline exercise · Balance unchanged"),12,
                color=s.muted,modifier=Modifier.padding(horizontal=6.dp,vertical=4.dp))
        },footer={
            if(canRead)Action(if(state==ProofState.Pending)s("Periksa bukti","Check receipt") else s("Periksa lagi","Check again"),
                Modifier.fillMaxWidth().testTag("proof-check"),true,onClick=exercise::checkReceipt)
            Action(if(verified)s("Selesai","Done") else s("Kembali","Back"),
                Modifier.fillMaxWidth().testTag("proof-close"),!canRead,onClick=exit)
        })
    }
}
