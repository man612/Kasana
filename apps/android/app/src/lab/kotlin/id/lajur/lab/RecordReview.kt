package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Canvas
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import java.time.LocalDate

internal data class RecordPeriod(val day:LocalDate,val last:LocalDate,val total:BigInteger,val count:Int)
internal fun JournalResult.periods(period:GridPeriod)=groups.keys.groupBy{period.floor(it)}.entries.sortedByDescending{it.key}
    .map{(start,days)->
        val rows=days.flatMap{groups.getValue(it)}
        RecordPeriod(start,period.next(start).minusDays(1),rows.sumOf{contributions.getValue(it.id).toBigInteger()},rows.size)
    }

// Narrow the actual query, including its relative/month scope. Preserve the
// text, allocation source and all other filters when following a period.
internal fun JournalQuery.restrict(day:LocalDate,row:RecordPeriod):JournalFilter?{
    val start=when{
        filters.monthOnly->month.atDay(1)
        filters.window!=null->filters.window.start(day)
        else->filters.from
    }
    val end=when{
        filters.monthOnly->month.atEndOfMonth()
        filters.window!=null->day
        else->filters.until
    }
    val lower=maxOf(row.day,start?:row.day)
    val upper=minOf(row.last,end?:row.last)
    if(lower>upper)return null
    return filters.copy(monthOnly=false,window=null,from=lower,until=upper)
}

@Composable internal fun JournalPeriods(query:JournalQuery,book:Ledger,summary:JournalResult,model:LabModel){
    val s=style
    var expanded by rememberReading("fold.journal-periods","journal-periods"){mutableStateOf(false)}
    val all = !query.filters.active && query.text.isBlank()
    val title = if (all) s(" catatan · semua bulan"," entries · all months") else s(" catatan"," entries")
    val description = s("Kelompokkan menurut waktu","Group by time")
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp),
                verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                Label(summary.count.toString()+title,12,color=s.muted,
                    modifier=Modifier.weight(1f,fill=false).testTag("journal-count"))
                val rotation = androidx.compose.animation.core.animateFloatAsState(
                    if (expanded) -90f else 90f, if (LocalReducedMotion.current)
                        androidx.compose.animation.core.snap() else Motion.choiceSpec(), label="Period disclosure")
                Box(Modifier.graphicsLayer { rotationZ = rotation.value }) { ChoiceChevron() }
            }
            Box(Modifier.matchParentSize().testTag("journal-periods").semantics {
                contentDescription = description
                stateDescription = if(expanded)s("Terbuka","Expanded")else s("Tertutup","Collapsed")
            }.motionClick { expanded = !expanded })
        }
        Box(Modifier.size(48.dp).testTag("journal-export").semantics { contentDescription=s("Ekspor","Export") }
            .motionIconClick { model.update { copy(panel=Panel.DataExportConfigure,journalExport=true,exportStatus=null) } },
            contentAlignment=Alignment.Center) {
            Canvas(Modifier.size(20.dp)) {
                val u=size.width/20f
                fun bar(a:Int,b:Int,c:Int,d:Int)=drawLine(s.muted,Offset(a*u,b*u),Offset(c*u,d*u),1.7f*u,StrokeCap.Round)
                bar(10,2,10,12)
                bar(6,6,10,2)
                bar(10,2,14,6)
                bar(3,11,3,17)
                bar(3,17,17,17)
                bar(17,17,17,11)
            }
        }
        if(!query.filters.refundsOnly) BareAction(s("Pilih","Select"),Modifier.testTag("journal-select")) {
            model.update { copy(panel=Panel.Batch,saveFailed=false,saved=false) }
        }
    }
    if (expanded) Column(Modifier.fillMaxWidth().revealAt(rememberReveal(query,Motion.ExpansionDuration),0),
        verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Label(description,14,true)
        var period by rememberReading("RecordReview.period"){mutableStateOf(GridPeriod.Month)}
        PeriodPicker(period,"journal-bucket"){period=it}
        var count by remember(period,query){mutableIntStateOf(6)}
        val groups=remember(summary,period){summary.periods(period)}
        for((index,row) in groups.take(count).withIndex()){
            val scope=query.restrict(book.asOf,row)?:continue
            CatalogRow(scope.from.toString()+" – "+scope.until,row.count.toString()+s(" catatan · "," records · ")+s.grossMoney(row.total),
                modifier=Modifier.testTag("journal-bucket-row-"+index),open={
                    model.update{if(ledger!==book || panel!=null || tab!=Tab.Journal || journalQuery(book)!=query || !sectionReady())this
                        else copy(filters=scope)}
                })
        }
        if(count<groups.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){count+=6}
    }
}

internal fun Ledger.pendingPayeeTags(payee:Payee):List<Entry>{
    if(payee.defaultTags.isEmpty() || catalog.payee(payee.id)!=payee ||
        payee.defaultTags.any{id->catalog.tags.none{it.id==id}})return emptyList()
    return entries.filter{it.payeeId==payee.id && it.isCashFlow && !it.isPlanned && !it.tagIds.containsAll(payee.defaultTags)}
}
internal fun Session.attachPayeeTags(source:Ledger,payee:Payee,review:Set<String>):Session{
    if(panel!=Panel.PayeeDetail || selectedEntityId!=payee.id || ledger!==source || !sectionReady() ||
        review.isEmpty() || source.pendingPayeeTags(payee).map{it.id}.toSet()!=review)return this
    val updated=source.copy(entries=source.entries.map{e->
        if(e.id in review)e.copy(tagIds=e.tagIds+payee.defaultTags)else e
    }).reconcileTrackers()
    check(updated.balances==source.balances)
    return openJournal(JournalFilter(payeeId=payee.id)).copy(ledger=updated,undoLedger=source,
        correctionUndoAccountId=null,saved=true,selectedEntityId=null)
}

@Composable internal fun ExistingPayeeTags(book:Ledger,payee:Payee,model:LabModel){
    if(payee.defaultTags.isEmpty())return
    val s=style
    InsightFold("existing-payee-tags",s("Tag bawaan pada transaksi lama","Default tags on past transactions")){
        val rows=remember(book,payee){book.pendingPayeeTags(payee)}
        var review by remember(book,payee){mutableStateOf<Set<String>?>(null)}
        val checked=review
        var limit by remember(book){mutableIntStateOf(10)}
        if(rows.isEmpty())Label(s("Tidak ada tag yang perlu ditambahkan.","No missing tags."),14)
        else{
            Label(book.catalog.tags.filter{it.id in payee.defaultTags}.joinToString{it.name},15,true)
            Label(s("Tag lama tetap dipertahankan. Aturan pelacak akan dihitung ulang. Tindakan ini mengganti urungkan sebelumnya.",
                "Existing tags are kept. Tracker rules will refresh. This replaces the previous undo."),13,color=s.muted)
            if(checked==null)Action(s("Tinjau ","Review ")+rows.size,Modifier.fillMaxWidth().testTag("existing-review")){
                review=rows.map{it.id}.toSet()
            }else{
                for(e in rows.take(limit))CatalogRow(e.note.ifBlank{e.category.name},e.date.toString()+" · "+e.account.name,e.signed)
                if(rows.size>limit)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=10}
                Action(s("Tambahkan tag ke ","Add tags to ")+checked.size+s(" catatan"," records"),
                    Modifier.fillMaxWidth().testTag("existing-confirm"),true){model.update{attachPayeeTags(book,payee,checked)}}
                Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("existing-cancel")){review=null}
            }
        }
    }
}
