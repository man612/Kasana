@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth

internal enum class PortfolioKind{Investment,Retirement,Savings,Other}
internal enum class PortfolioEventKind{Deposit,Withdraw,Buy,Sell,Dividend,Fee,Price}
@kotlinx.serialization.Serializable
internal data class PortfolioEvent(val id:String,val kind:PortfolioEventKind,val date:LocalDate,val amount:Long=0,
    val symbol:String="",val units:Long=0,val price:Long=0,val fee:Long=0,val note:String="",val sourceRef:String?=null)
@kotlinx.serialization.Serializable
internal data class Portfolio(val id:String,val name:String,val kind:PortfolioKind=PortfolioKind.Investment,
    val description:String="",val enabled:Boolean=true,val events:List<PortfolioEvent> = emptyList())
internal data class HoldingPosition(val symbol:String,val units:Long,val basis:Long,val price:Long?=null,val priceDate:LocalDate?=null){
    val market get()=price?.let{portfolioExact(units,it)}
}
internal data class PortfolioBalance(val cash:Long,val holdings:List<HoldingPosition>,val contributions:Long,val realized:Long,
    val dividends:Long,val fees:Long){
    val missingPrices get()=holdings.count{it.price==null}
    val knownMarket get()=holdings.mapNotNull{it.market}.fold(0L,::portfolioSum)
    val total get()=if(missingPrices==0)portfolioSum(cash,knownMarket)else null
    val basis get()=holdings.map{it.basis}.fold(0L,::portfolioSum)
    val unrealized get()=if(missingPrices==0)portfolioSum(knownMarket,-basis)else null
}
private const val PORTFOLIO_LIMIT=9_000_000_000_000_000L
private fun portfolioSum(a:Long,b:Long)=Math.addExact(a,b).also{require(it in -PORTFOLIO_LIMIT..PORTFOLIO_LIMIT)}
private fun portfolioExact(a:Long,b:Long)=Math.multiplyExact(a,b).also{require(it in 0..PORTFOLIO_LIMIT)}
private fun PortfolioEvent.valid(asOf:LocalDate):Boolean{
    if((sourceRef!=null&&!sourceRef.matches(Regex("[a-f0-9]{64}")))||id.isBlank()||date>asOf||date.year<1900||note.length>500||amount !in 0..ACCOUNT_INPUT_LIMIT||
        units !in 0..1_000_000_000L||price !in 0..ACCOUNT_INPUT_LIMIT||fee !in 0..ACCOUNT_INPUT_LIMIT)return false
    val symbolValid=symbol.matches(Regex("[A-Z0-9][A-Z0-9._-]{0,29}"))
    return when(kind){
        PortfolioEventKind.Buy,PortfolioEventKind.Sell->symbolValid&&units>0&&price>0&&amount==0L
        PortfolioEventKind.Price->symbolValid&&price>0&&units==0L&&amount==0L&&fee==0L
        else->amount>0&&symbol.isEmpty()&&units==0L&&price==0L&&fee==0L
    }
}
internal enum class TradeProblem { Cash,Units,Fee,PriceHistory,Limit }
internal class TradeRejected(val problem:TradeProblem,val eventId:String,val shortage:Long=0L):IllegalArgumentException()

internal fun Portfolio.balance(asOf:LocalDate):PortfolioBalance = replayPrices(asOf,null)
internal fun Portfolio.replayPrices(asOf:LocalDate, close:((LocalDate,Long?)->Unit)?):PortfolioBalance{
    require(events.size<=2000&&events.map{it.id}.distinct().size==events.size&&events.all{it.valid(asOf)})
    var cash=0L;var contrib=0L;var realized=0L;var dividends=0L;var fees=0L
    val positions=linkedMapOf<String,HoldingPosition>()
    val ordered=events.sortedBy{it.date}
    for((index,e) in ordered.withIndex()){
        val old=positions[e.symbol]?:HoldingPosition(e.symbol,0L,0L)
        when(e.kind){
            PortfolioEventKind.Deposit->{cash=portfolioSum(cash,e.amount);contrib=portfolioSum(contrib,e.amount)}
            PortfolioEventKind.Withdraw->{cash=portfolioSum(cash,-e.amount);contrib=portfolioSum(contrib,-e.amount)}
            PortfolioEventKind.Dividend->{cash=portfolioSum(cash,e.amount);dividends=portfolioSum(dividends,e.amount)}
            PortfolioEventKind.Fee->{cash=portfolioSum(cash,-e.amount);fees=portfolioSum(fees,e.amount)}
            PortfolioEventKind.Buy->{
                val cost=portfolioSum(portfolioExact(e.units,e.price),e.fee)
                cash=portfolioSum(cash,-cost);fees=portfolioSum(fees,e.fee)
                positions[e.symbol]=old.copy(units=portfolioSum(old.units,e.units).also{require(it<=1_000_000_000)},basis=portfolioSum(old.basis,cost))
            }
            PortfolioEventKind.Sell->{
                if(e.units>old.units)throw TradeRejected(TradeProblem.Units,e.id,e.units-old.units)
                val net=portfolioSum(portfolioExact(e.units,e.price),-e.fee)
                if(net<0)throw TradeRejected(TradeProblem.Fee,e.id,-net)
                // Allocate remaining cost basis proportionally in whole IDR, assigning any
                // rounding residual to the final disposal. Never invent market prices.
                val basis=if(e.units==old.units)old.basis else BigDecimal.valueOf(old.basis)
                    .multiply(BigDecimal.valueOf(e.units)).divide(BigDecimal.valueOf(old.units),0,RoundingMode.DOWN).longValueExact()
                cash=portfolioSum(cash,net);fees=portfolioSum(fees,e.fee);realized=portfolioSum(realized,portfolioSum(net,-basis))
                if(e.units==old.units)positions.remove(e.symbol)else positions[e.symbol]=old.copy(units=old.units-e.units,basis=old.basis-basis)
            }
            PortfolioEventKind.Price->{if(old.units<=0)throw TradeRejected(TradeProblem.PriceHistory,e.id);positions[e.symbol]=old.copy(price=e.price,priceDate=e.date)}
        }
        if(cash<0)throw TradeRejected(TradeProblem.Cash,e.id,-cash)
        if(close!=null && ordered.getOrNull(index+1)?.date!=e.date){
            val mark=runCatching {
                positions.values.fold(cash){sum,pos->portfolioSum(sum,requireNotNull(pos.market))}
            }.getOrNull()
            close(e.date,mark)
        }
    }
    val balance=PortfolioBalance(cash,positions.values.sortedBy{it.symbol},contrib,realized,dividends,fees)
    // Refuse unrepresentable marks/totals before any commit.
    balance.knownMarket;balance.basis;balance.total;balance.unrealized
    return balance
}
internal data class HoldingAction(val portfolioId:String,val symbol:String,val kind:PortfolioEventKind)

// A complete sale closes the position. Do not carry an old quote into a
// later repurchase, even when both trades happened on the same date.
internal fun Portfolio.positionHistory(symbol:String,asOf:LocalDate):List<PortfolioEvent>{
    val active=mutableListOf<PortfolioEvent>()
    var units=0L
    for(e in events.filter{it.symbol==symbol && it.date<=asOf}.sortedBy{it.date}){
        when(e.kind){
            PortfolioEventKind.Buy->units+=e.units
            PortfolioEventKind.Sell->units-=e.units
            PortfolioEventKind.Price->Unit
            else->continue
        }
        if(units==0L)active.clear() else active.add(e)
    }
    return active
}

internal fun Ledger.portfolio(id:String?)=catalog.portfolios.firstOrNull{it.id==id}
internal fun Ledger.savePortfolio(p:Portfolio):Ledger{
    require(p.id.isNotBlank()&&p.name.trim().length in 1..100&&p.description.length<=500&&
        (portfolio(p.id)!=null||catalog.portfolios.size<100))
    require(catalog.portfolios.none{it.id!=p.id&&it.name.equals(p.name.trim(),true)})
    p.balance(asOf)
    val saved=p.copy(name=p.name.trim(),description=p.description.trim())
    val updated=if(portfolio(p.id)==null)catalog.portfolios+saved else catalog.portfolios.map{if(it.id==p.id)saved else it}
    return copy(catalog=catalog.copy(portfolios=updated))
}
internal fun Ledger.deletePortfolio(id:String):Ledger{
    require(portfolio(id)!=null)
    return copy(catalog=catalog.copy(portfolios=catalog.portfolios.filterNot{it.id==id}))
}
internal fun Portfolio.withEvent(e:PortfolioEvent):Portfolio{
    require(enabled)
    val old=events.find{it.id==e.id}
    val saved=e.copy(sourceRef=old?.sourceRef)
    return copy(events=if(old==null)events+saved else events.map{if(it.id==e.id)saved else it})
}
internal fun Ledger.savePortfolioEvent(id:String,e:PortfolioEvent):Ledger{
    return savePortfolio(requireNotNull(portfolio(id)).withEvent(e))
}
internal fun Ledger.removePortfolioEvent(id:String,eventId:String):Ledger{
    val p=requireNotNull(portfolio(id));require(p.enabled&&p.events.any{it.id==eventId})
    return savePortfolio(p.copy(events=p.events.filterNot{it.id==eventId}))
}
internal fun Ledger.portfolioContributions(ids:Set<String>,months:Int):List<Pair<YearMonth,Long>>{
    require(months in 1..12&&ids.all{portfolio(it)!=null})
    val events=catalog.portfolios.filter{it.enabled&&(ids.isEmpty()||it.id in ids)}.flatMap{it.events}
    return (months-1 downTo 0).map{offset->
        val month=YearMonth.from(asOf).minusMonths(offset.toLong())
        val amount=events.filter{YearMonth.from(it.date)==month}.fold(0L){sum,e->portfolioSum(sum,when(e.kind){
            PortfolioEventKind.Deposit->e.amount;PortfolioEventKind.Withdraw->-e.amount;else->0L})}
        month to amount
    }
}
