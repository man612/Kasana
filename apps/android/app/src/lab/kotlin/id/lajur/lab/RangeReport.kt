package id.lajur.lab

import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import id.lajur.mobile.checkedSum

internal data class ReportSpan(val from:LocalDate,val through:LocalDate,val account:String?=null){
    init { require(from.year>=1 && through.year<=9999 && from<=through) }
    val days get()=ChronoUnit.DAYS.between(from,through)+1
    fun prior():ReportSpan? = if(from.minusDays(days).year<1)null
        else copy(from=from.minusDays(days),through=from.minusDays(1))
    fun filter()=JournalFilter(from=from,until=through,accountId=account,cashOnly=true)
    fun movements(detail:RecordDetail?=null):JournalFilter{
        require(detail==null || detail==RecordDetail.OutsideWallet || detail==RecordDetail.Correction)
        return JournalFilter(from=from,until=through,accountId=account,detail=detail,
            kind=if(detail==RecordDetail.Correction)null else Kind.Transfer)
    }
    fun filterBy(axis:PivotAxis,id:String?):JournalFilter {
        require(axis!=PivotAxis.Account || account==null || id==account)
        val target=pivotFilter(axis,id)
        return target.copy(monthOnly=false,from=from,until=through,accountId=target.accountId?:account)
    }
}
internal fun parseReportSpan(from:String,to:String,account:String?,book:Ledger):ReportSpan?{
    if(from.length!=10 || to.length!=10)return null
    return runCatching{ReportSpan(LocalDate.parse(from),LocalDate.parse(to),account)}
        .getOrNull()?.takeIf{it.through<=book.asOf && (account==null || book.accounts.any{a->a.id==account})}
}

internal data class RangeReport(val span:ReportSpan,val axis:PivotAxis,val opening:BigInteger,
    val opened:BigInteger,val corrections:BigInteger,val transfers:BigInteger,val timing:BigInteger,
    val closing:BigInteger,val income:Long,val expense:Long,val rows:List<PivotLine>,
    val months:List<Pair<ReportSpan,PivotLine>>,val count:Int,val incomingCount:Int,
    val transferCount:Int,val correctionCount:Int,val outsideCount:Int,
    val outsideIn:BigInteger,val outsideOut:BigInteger){
    fun countFor(metric:FlowMetric)=when(metric){
        FlowMetric.Net->count
        FlowMetric.Income->incomingCount
        FlowMetric.Expense->count-incomingCount
    }
    fun amountFor(metric:FlowMetric)=when(metric){
        FlowMetric.Net->net
        FlowMetric.Income->income
        FlowMetric.Expense->expense
    }
    val net get()=Math.subtractExact(income,expense)
    val change get()=closing-opening
    init{
        check(change==opened+corrections+transfers+timing+net.toBigInteger())
        for(group in listOf(rows,months.map{it.second})){
            check(group.fold(0L){a,b->checkedSum(a,b.income)}==income)
            check(group.fold(0L){a,b->checkedSum(a,b.expense)}==expense)
        }
    }
}
private class ActivityTotal{
    private var plus=0L
    private var minus=0L
    private var count=0
    fun add(amount:Long){
        if(amount==0L)return
        if(amount>0)plus=checkedSum(plus,amount) else minus=checkedSum(minus,Math.negateExact(amount))
        count++
    }
    fun line(key:String?)=PivotLine(key,plus,minus,count)
}

// Posted balance movement follows the bank date. Category reports follow
// the linked purchase. The timing line makes that difference explicit.
internal fun Ledger.rangeReport(span:ReportSpan,axis:PivotAxis):RangeReport {
    require(span.through<=asOf)
    val selected=accounts.filter{span.account==null || it.id==span.account}
    require(selected.isNotEmpty())
    val ids=selected.mapTo(hashSetOf()){it.id}
    var opening=BigInteger.ZERO
    var opened=BigInteger.ZERO
    var adjustments=BigInteger.ZERO
    var transfers=BigInteger.ZERO
    var transferCount=0
    var correctionCount=0
    var outsideCount=0
    var outsideIn=BigInteger.ZERO
    var outsideOut=BigInteger.ZERO
    var posted=BigInteger.ZERO
    var incomingCount=0
    for(a in selected){
        val date=a.openingDate
        if(date==null || date<span.from)opening+=a.opening.toBigInteger()
        else if(date<=span.through)opened+=a.opening.toBigInteger()
    }
    val groups=mutableMapOf<String?,ActivityTotal>()
    val calendar=sortedMapOf<YearMonth,ActivityTotal>()
    val total=ActivityTotal()
    for(raw in entries){
        if(raw.account.id !in ids || raw.date>span.through)continue
        val amount=raw.signed.toBigInteger()
        when{
            raw.date<span.from->opening+=amount
            raw.balanceAdjustment->{
                correctionCount++
                adjustments+=amount
            }
            raw.isTransfer->{
                transferCount++
                transfers+=amount
                if(raw.outsideWallet){
                    outsideCount++
                    if(raw.signed>0)outsideIn+=amount else outsideOut-=amount
                }
            }
            else->{
                posted+=amount
                val row=refundIndex.net(raw)
                if(row.signed==0L)continue
                total.add(row.signed)
                if(row.signed>0L)incomingCount++
                calendar.getOrPut(YearMonth.from(raw.date)){ActivityTotal()}.add(row.signed)
                fun put(key:String?,value:Long){
                    if(value!=0L)groups.getOrPut(key){ActivityTotal()}.add(value)
                }
                when(axis){
                    PivotAxis.Category->row.categoryAllocations().groupBy{it.first.id}.forEach{(id,parts)->
                        put(id,parts.fold(0L){sum,p->checkedSum(sum,p.second)})
                    }
                    PivotAxis.Account->put(row.account.id,row.signed)
                    PivotAxis.Payee->put(row.payeeId,row.signed)
                    PivotAxis.Payment->put(row.payment,row.signed)
                }
            }
        }
    }
    val result=total.line(null)
    val rows=groups.map{it.value.line(it.key)}.sortedWith(compareByDescending<PivotLine>{it.expense}
        .thenByDescending{it.income}.thenBy{it.key})
    val months=calendar.map{(month,item)->
        span.copy(from=maxOf(month.atDay(1),span.from),through=minOf(month.atEndOfMonth(),span.through)) to item.line(month.toString())
    }
    return RangeReport(span,axis,opening,opened,adjustments,transfers,posted-result.net.toBigInteger(),
        opening+opened+posted+adjustments+transfers,result.income,result.expense,rows,months,result.count,incomingCount,
        transferCount,correctionCount,outsideCount,outsideIn,outsideOut)
}
