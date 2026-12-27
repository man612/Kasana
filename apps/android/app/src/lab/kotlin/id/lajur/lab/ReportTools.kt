package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.InvestmentProjectionParams
import id.lajur.mobile.projectInvestment
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth

@kotlinx.serialization.Serializable
internal data class PivotBookmark(val name:String,val from:String,val to:String,val account:String?,val dimension:String,val grid:GridOptions=GridOptions()){
    fun matches(owners:Set<String>,day:LocalDate)=name.isNotBlank() && name==name.trim() &&
        name.length<=48 && name.none{it.isISOControl()} && (account==null || account in owners) &&
        PivotAxis.entries.any{it.name==dimension} && runCatching{
            val window=ReportSpan(LocalDate.parse(from),LocalDate.parse(to),account)
            window.through<=day
        }.getOrDefault(false)
}

internal fun Session.editBookmark(book:Ledger,item:PivotBookmark,remove:Boolean):Session{
    if(ledger!==book || panel!=Panel.Report || report!=ReportKind.Pivot || !sectionReady())return this
    if(remove)return copy(pivotBookmarks=pivotBookmarks-item)
    if(pivotBookmarks.size>=25 || pivotBookmarks.any{it.name.equals(item.name,true)} ||
        !item.matches(book.accounts.map{it.id}.toSet(),book.asOf))return this
    return copy(pivotBookmarks=pivotBookmarks+item)
}

// Calendar groups are clipped to the actual selected range. Do not expand
// the first and last bar beyond the dates represented by the numbers.
internal fun RangeReport.trendGroups(width:Int):List<Pair<ReportSpan,PivotLine>>{
    require(width in setOf(1,3,12))
    return months.groupBy{(period,_)->period.from.withDayOfMonth(1)
        .minusMonths(((period.from.monthValue-1)%width).toLong())}.map{(first,rows)->
        span.copy(from=maxOf(span.from,first),through=minOf(span.through,first.plusMonths(width.toLong()).minusDays(1))) to
            PivotLine(first.toString(),rows.sumOf{it.second.income},rows.sumOf{it.second.expense},rows.sumOf{it.second.count})
    }
}

internal fun RangeReport.flowParts(incoming:Boolean):List<Pair<PivotLine,BigInteger>>{
    val total=(if(incoming)income else expense).toBigInteger()
    val metric=if(incoming)FlowMetric.Income else FlowMetric.Expense
    return rows.filter{metric.value(it)>0}.sortedByDescending{metric.value(it)}.map{
        it to requireNotNull(contributionPercent(metric.value(it).toBigInteger(),total))
    }
}

internal data class BalanceTrail(val ends:List<Pair<LocalDate,BigInteger>>,val accounts:List<Pair<Account,BigInteger>>)
internal fun Ledger.balanceTrail(report:RangeReport):BalanceTrail{
    val span=report.span
    val selected=accounts.filter{span.account==null || it.id==span.account}
    val changes=selected.associateWith{BigInteger.ZERO}.toMutableMap()
    val calendar=sortedMapOf<YearMonth,BigInteger>()
    fun add(a:Account,d:LocalDate,n:Long){
        if(d !in span.from..span.through || a !in changes)return
        val month=YearMonth.from(d)
        changes[a]=changes.getValue(a)+n.toBigInteger()
        calendar[month]=(calendar[month]?:BigInteger.ZERO)+n.toBigInteger()
    }
    for(a in selected)a.openingDate?.let{add(a,it,a.opening)}
    for(e in entries)add(e.account,e.date,e.signed)
    var sum=report.opening
    calendar.putIfAbsent(YearMonth.from(span.through),BigInteger.ZERO)
    val ends=calendar.map{(month,delta)->sum+=delta;minOf(span.through,month.atEndOfMonth()) to sum}
    check(sum==report.closing)
    return BalanceTrail(ends,changes.toList().sortedByDescending{it.second.abs()})
}

// The existing simulator defines rounding and display bounds. Search whole
// rupiah, including the case where the starting capital already suffices.
internal fun InvestmentProjectionParams.requiredMonthly(target:Long,real:Boolean):Long?{
    if(target !in 1..ACCOUNT_INPUT_LIMIT)return null
    fun result(n:Long):Double?=projectInvestment(copy(monthlyContribution=n.toDouble()))?.final?.let{if(real)it.real else it.nominal}
    if(result(0)==null)return null
    var low=0L
    var high=ACCOUNT_INPUT_LIMIT
    while(low<high){
        val mid=(low+high)/2
        val amount=result(mid)
        if(amount==null || amount>=target)high=mid else low=mid+1
    }
    return low.takeIf{(result(it)?:return null)>=target}
}

@Composable internal fun ProjectionTarget(params:InvestmentProjectionParams,apply:(String)->Unit){
    val s=style
    InsightFold("target-solver",s("Hitung setoran untuk target","Find required monthly contribution")){
        var raw by rememberReading("projection.goal"){mutableStateOf("")}
        var real by rememberReading("projection.realGoal"){mutableStateOf(false)}
        Label(s("Target akhir (Rp) · ","Goal (IDR) · ")+params.years+s(" tahun"," years"),14,true)
        Label(s("Modal awal ","Starting with ")+s.money(params.initialBalance.toLong())+" · "+params.annualReturn+
            s("% per tahun. Pakai setoran mengubah simulasi saja.","% a year. Applying changes only the estimate."),13,color=s.muted)
        Field(raw,s("Target rupiah","Target in IDR"),"target-value",true,18){raw=it}
        CatalogRow(s("Daya beli hari ini","Today's purchasing power"),selected=real,multiple=true,open={real=!real})
        val amount=remember(raw,params,real){raw.toLongOrNull()?.let{params.requiredMonthly(it,real)}}
        if(params.years==0)Label(s("Pilih durasi minimal satu tahun di Asumsi.","Choose at least one year under Rates."),13,color=s.muted)
        else if(amount!=null && raw.wholeInput(12))Action(s("Pakai ","Use ")+s.money(amount)+s(" / bulan"," / month"),
            Modifier.fillMaxWidth().testTag("target-use")){apply(amount.toString())}
        else if(raw.isNotBlank())Label(s("Target di luar jangkauan simulasi.","Target outside simulation range."),13,color=s.red)
    }
}

@Composable internal fun PivotBookmarks(model:LabModel,book:Ledger,period:ReportSpan?,axis:PivotAxis,grid:GridOptions,load:(ReportSpan,PivotAxis,GridOptions)->Unit){
    val s=style
    val session by model.state.collectAsState()
    val list=session.pivotBookmarks
    InsightFold("pivot-bookmarks",s("Tampilan tersimpan","Saved views")){
        var name by remember{mutableStateOf("")}
        var pending by remember{mutableStateOf<PivotBookmark?>(null)}
        Field(name,s("Nama tampilan","View name"),"pivot-name"){name=it.take(48)}
        val candidate=period?.let{PivotBookmark(name.trim(),it.from.toString(),it.through.toString(),it.account,axis.name,grid)}
        val duplicate=list.any{it.name.equals(name.trim(),true)}
        if(duplicate || list.size>=25)Label(if(duplicate)s("Nama sudah dipakai.","Name already used.")else s("Maksimal 25 tampilan.","Up to 25 views."),13,color=s.red)
        Action(s("Simpan rentang dan dimensi","Save range and dimension"),Modifier.fillMaxWidth().testTag("pivot-save"),
            enabled=candidate!=null && name.isNotBlank() && !duplicate && list.size<25 && session.sectionReady()){
            model.update{editBookmark(book,requireNotNull(candidate),false)}
            name=""
        }
        for((index,item) in list.withIndex()){
            Card{
                CatalogRow(item.name,item.from+" – "+item.to,modifier=Modifier.testTag("pivot-view-"+index),open={
                    parseReportSpan(item.from,item.to,item.account,book)?.let{load(it,PivotAxis.valueOf(item.dimension),item.grid)}
                })
                if(pending==item){
                    Action(s("Konfirmasi hapus","Confirm removal"),Modifier.fillMaxWidth().testTag("pivot-confirm-"+index)){
                        model.update{editBookmark(book,item,true)}
                        pending=null
                    }
                    Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){pending=null}
                }else Action(s("Hapus tampilan","Remove view"),Modifier.fillMaxWidth().testTag("pivot-delete-"+index)){pending=item}
            }
        }
    }
}
