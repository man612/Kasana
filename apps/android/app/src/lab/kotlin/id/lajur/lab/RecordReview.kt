package id.lajur.lab

import androidx.compose.foundation.layout.*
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

@Composable internal fun JournalPeriods(query:JournalQuery,book:Ledger,summary:JournalResult,model:LabModel,onScope:(JournalFilter)->Unit){
    val s=style
    var period by rememberReading("RecordReview.period"){mutableStateOf(GridPeriod.Month)}
    Column(Modifier.fillMaxWidth().resizeForContent().padding(bottom=8.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        SlipSeam()
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(s("Ringkasan periode","Period summary"),15,true)
                val scope=if(query.filters.active || query.text.isNotBlank())s(" hasil filter"," matches") else s(" catatan"," entries")
                Label(summary.count.toString()+scope,12,color=s.muted,rollCount=true)
            }
            LajurIconAction(s("Ekspor","Export"),LajurGlyph.Export,Modifier.testTag("journal-export")) {
                model.update { copy(panel=Panel.DataExportConfigure,journalExport=true,exportStatus=null) }
            }
        }
        JournalSegments(GridPeriod.entries,period,"journal-bucket-", { when(it) {
            GridPeriod.Week -> s("Minggu","Week")
            GridPeriod.Month -> s("Bulan","Month")
            GridPeriod.Quarter -> s("Triwulan","Quarter")
            GridPeriod.Year -> s("Tahun","Year")
        } }) { period=it }
        var count by remember(period,query){mutableIntStateOf(6)}
        val groups=remember(summary,period){summary.periods(period)}
        val phase=changePhase(groups,Motion.FilterChipDuration)
        val transfers=query.filters.kind==Kind.Transfer || query.filters.detail==RecordDetail.OutsideWallet
        val measure=when {
            transfers -> s("Transfer","Transfers")
            query.filters.kind==Kind.Income -> s("Pemasukan","Income")
            query.filters.kind==Kind.Expense -> s("Pengeluaran","Spending")
            else -> s("Arus kas bersih","Net cash flow")
        }
        Label(measure+s(" · pilih periode untuk rincian"," · select a period for details"),12,color=s.muted)
        CatalogGroup {
        for((index,row) in groups.take(count).withIndex()){
            val scope=query.restrict(book.asOf,row)?:continue
            if(index>0) SheetRule()
            val start=requireNotNull(scope.from)
            val end=requireNotNull(scope.until)
            val range=if(start==end)s.day(start)+" "+start.year else
                s.day(start)+(if(start.year==end.year)"" else " "+start.year)+" – "+s.day(end)+" "+end.year
            val title=when {
                period==GridPeriod.Month && start==row.day && end==row.last -> s.month(java.time.YearMonth.from(start))
                period==GridPeriod.Year && start==row.day && end==row.last -> start.year.toString()
                else -> range
            }
            val records=row.count.toString()+s(" catatan"," entries")
            val amount=if(transfers || row.total.bitLength()>63) null else row.total.toLong()
            CatalogRow(title,if(!transfers && amount==null) records+" · "+s.grossMoney(row.total) else records,
                amount=amount,glyph=LajurGlyph.Calendar,modifier=Modifier.testTag("journal-bucket-row-"+index).reform(phase,index),open={
                    model.update{if(ledger!==book || panel!=null || tab!=Tab.Journal || journalQuery(book)!=query || !sectionReady())this
                        else copy(filters=scope)}
                    if(model.state.value.filters==scope) onScope(scope)
                })
        }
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
