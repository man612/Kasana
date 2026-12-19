package id.lajur.lab

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.exp
import kotlin.math.expm1
import kotlin.math.ln

internal data class PortfolioReturn(
    val first:LocalDate?,val last:LocalDate?,val cumulative:Double?,val annual:Double?,
    val gap:LocalDate?,val value:Long?,val oldestPrice:LocalDate?
)

// Deposits arrive before the day's return, withdrawals leave at close.
// No-event days carry the last manual price. Trades, fees and dividends
// already change book value and never count as external contributions.
internal fun Portfolio.performance(day:LocalDate):PortfolioReturn{
    val rows=events.filter{it.date<=day}
    val daily=rows.groupBy{it.date}
    val quotes=mutableMapOf<String,LocalDate>()
    var previous=0L
    var first:LocalDate?=null
    var last:LocalDate?=null
    var gap:LocalDate?=null
    var logFactor=0.0
    val balance=copy(events=rows).replayPrices(day){date,market->
        val group=daily.getValue(date)
        for(e in group)if(e.kind==PortfolioEventKind.Price)quotes[e.symbol]=date
        if(gap==null){
            val start=group.fold(previous.toBigInteger()){n,e->
                if(e.kind==PortfolioEventKind.Deposit)n+e.amount.toBigInteger() else n
            }
            val end=group.fold((market?:0L).toBigInteger()){n,e->
                if(e.kind==PortfolioEventKind.Withdraw)n+e.amount.toBigInteger() else n
            }
            if(market==null || (start.signum()==0 && end.signum()!=0))gap=date
            else if(start.signum()>0){
                if(first==null)first=date
                last=date
                logFactor+=ln(end.toDouble()/start.toDouble())
            }
            previous=market?:0L
        }
    }
    // Include quiet days through the requested cutoff while capital remains invested.
    if(previous>0 && gap==null && first!=null)last=day
    val days=if(first!=null && last!=null)ChronoUnit.DAYS.between(first,last) else 0L
    fun result(log:Double)=expm1(log).takeIf{first!=null && gap==null && (it*100).isFinite()}
    return PortfolioReturn(first,last,result(logFactor),if(days>=365)result(logFactor*365/days)else null,
        gap,balance.total,balance.holdings.mapNotNull{quotes[it.symbol]}.minOrNull())
}

internal data class CapitalFlow(val day:LocalDate,val amount:Long)

// XIRR on actual days / 365. A single negative-to-positive change in net
// dated flows makes the root unique. Scale exponents to avoid overflow.
internal fun datedYield(flows:List<CapitalFlow>):Double?{
    val dated=flows.groupBy{it.day}.toSortedMap().mapValues{(_,list)->
        list.fold(java.math.BigInteger.ZERO){sum,f->sum+f.amount.toBigInteger()}
    }.filterValues{it.signum()!=0}
    if(dated.isEmpty() || dated.values.first().signum()>0 || dated.values.last().signum()<0)return null
    var positive=false
    for(amount in dated.values){
        if(amount.signum()>0)positive=true else if(positive)return null
    }
    val start=dated.keys.first()
    val times=dated.keys.map{ChronoUnit.DAYS.between(start,it)/365.0}
    val amounts=dated.values.map{it.toDouble()}
    fun net(x:Double):Double{
        val offset=if(x<0)times.last() else 0.0
        return times.indices.sumOf{amounts[it]*exp((offset-times[it])*x)}
    }
    var lo=ln(1e-9)
    var hi=ln(1e6)
    if(net(lo)<0 || net(hi)>0)return null
    repeat(70){
        val mid=(lo+hi)/2
        if(net(mid)>0)lo=mid else hi=mid
    }
    return expm1((lo+hi)/2)
}

internal data class VentureReturn(val flows:List<CapitalFlow>,val marked:Long?,val annual:Double?,val funded:Int)
internal fun List<VentureDeal>.ventureReturn(day:LocalDate):VentureReturn{
    val receipts=mutableListOf<CapitalFlow>()
    var nav=0L
    var complete=true
    var funded=0
    for(deal in this){
        if(deal.investmentDate>day)continue
        val rows=deal.events.filter{it.date<=day}
        if(rows.isEmpty())continue
        val metrics=deal.copy(events=rows).metrics(day)
        funded++
        for(e in rows){
            val amount=when(e.kind){
                VentureEventKind.Initial -> -Math.addExact(deal.principal,deal.actualEntryFee)
                VentureEventKind.CapitalCall,VentureEventKind.FeePayment -> -e.gross
                VentureEventKind.CapitalRefund -> e.gross
                VentureEventKind.Distribution,VentureEventKind.Exit -> e.gross-e.carry
                else -> 0L
            }
            if(amount!=0L)receipts+=CapitalFlow(e.date,amount)
        }
        if(metrics.status !in setOf(VentureStatus.FullyExited,VentureStatus.WrittenOff)){
            // An opening principal is not an independent market quote.
            if(metrics.nav==null || metrics.navDate!=day || rows.none{it.date==day && it.nav!=null})complete=false
            else nav=Math.addExact(nav,metrics.nav)
        }
    }
    val annual=if(complete)datedYield(receipts+CapitalFlow(day,nav))else null
    return VentureReturn(receipts.sortedBy{it.day},nav.takeIf{complete},annual,funded)
}

internal data class FundingRow(val portfolio:Portfolio,val event:PortfolioEvent){
    val amount get()=if(event.kind==PortfolioEventKind.Deposit)event.amount else -event.amount
}
internal fun List<Portfolio>.fundingRows(from:LocalDate,through:LocalDate):List<FundingRow>{
    require(from<=through)
    return filter{it.enabled}.flatMap{p->p.events.filter{it.date in from..through &&
        (it.kind==PortfolioEventKind.Deposit || it.kind==PortfolioEventKind.Withdraw)}.map{FundingRow(p,it)}}
        .sortedByDescending{it.event.date}
}
