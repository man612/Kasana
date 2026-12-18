package id.lajur.lab

import java.security.MessageDigest
import java.time.LocalDate
import java.util.Locale
import java.math.BigDecimal

internal data class PortfolioImportMap(val symbol:String?,val date:String?,val side:String?,val quantity:String?,val price:String?,
    val fee:String?=null,val currency:String?=null,val dateOrder:CsvDateOrder?=null){
    fun valid(t:CsvTable):Boolean{
        val required=listOf(symbol,date,side,quantity,price)
        val all=required+listOf(fee,currency).filterNotNull()
        return required.all{it in t.headers}&&all.filterNotNull().distinct().size==all.size&&all.all{it in t.headers}&&
            (dateOrder!=null||!requiresDateOrder(t))
    }
    fun requiresDateOrder(t:CsvTable):Boolean{
        val pos=t.headers.indexOf(date)
        return pos>=0&&t.rows.any{it.getOrNull(pos)?.trim()?.matches(Regex("[0-9]{1,2}[/.-][0-9]{1,2}[/.-][0-9]{4}"))==true}
    }
}
internal fun defaultPortfolioImportMap(t:CsvTable):PortfolioImportMap{
    fun find(vararg alternatives:String)=t.headers.firstOrNull{h->alternatives.any{h.equals(it,true)}}
    return PortfolioImportMap(find("symbol","ticker","kode","asset","security"),find("date","tanggal","trade date","transaction_date"),
        find("side","type","action","jenis"),find("quantity","qty","units","jumlah"),find("price","unit price","harga","price_per_unit"),
        find("fee","fees","biaya","commission"),find("currency","mata uang","currency_code"))
}
internal enum class PortfolioImportIssue{Width,Date,Side,Symbol,Quantity,Price,Fee,Currency,Duplicate}
internal data class PortfolioImportRow(val index:Int,val event:PortfolioEvent?,val issue:PortfolioImportIssue?)
internal data class PortfolioImportPreview(val rows:List<PortfolioImportRow>){
    val recommended get()=rows.filter{it.issue==null&&it.event!=null}.map{it.index}.toSet()
}
internal data class PortfolioImportResult(val count:Int,val skipped:Int,val beforeCash:Long,val afterCash:Long)
internal data class PortfolioImportWizard(val stage:CsvStage=CsvStage.Upload,val table:CsvTable?=null,val mapping:PortfolioImportMap?=null,
    val preview:PortfolioImportPreview?=null,val selected:Set<Int> = emptySet(),val issue:CsvIssue?=null,val result:PortfolioImportResult?=null,val review:TradeReview?=null)

private fun tradeDate(text:String,order:CsvDateOrder?):LocalDate?{
    if(text.matches(Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}")))return runCatching{LocalDate.parse(text)}.getOrNull()
    if(order==null||!text.matches(Regex("[0-9]{1,2}[/.-][0-9]{1,2}[/.-][0-9]{4}")))return null
    val p=text.split('/','.','-').map{it.toInt()}
    return runCatching{if(order==CsvDateOrder.DayFirst)LocalDate.of(p[2],p[1],p[0])else LocalDate.of(p[2],p[0],p[1])}.getOrNull()
}
private fun wholeTradeNumber(s:String,limit:Long):Long?{
    // Permit broker decimal formatting only if fractional part is exactly zero.
    if(!s.matches(Regex("[0-9]{1,15}(\\.0{1,8})?")))return null
    return runCatching{BigDecimal(s).longValueExact()}.getOrNull()?.takeIf{it in 0..limit}
}
private fun PortfolioEvent.tradeKey()=listOf(kind.name,date.toString(),symbol,units.toString(),price.toString(),fee.toString()).joinToString("|")
private fun ref(key:String)=MessageDigest.getInstance("SHA-256").digest(key.toByteArray(Charsets.UTF_8)).joinToString(""){"%02x".format(it)}
internal fun Ledger.previewPortfolioImport(portfolioId:String,t:CsvTable,m:PortfolioImportMap):PortfolioImportPreview{
    require(m.valid(t)&&t.format==ImportFormat.Csv)
    val p=requireNotNull(portfolio(portfolioId));require(p.enabled)
    // An edited imported event still owns its original fingerprint even
    // when the operator changes the event kind to a cash movement.
    val refs=p.events.mapNotNullTo(mutableSetOf()){it.sourceRef}
    for(e in p.events)if(e.kind==PortfolioEventKind.Buy||e.kind==PortfolioEventKind.Sell)refs.add(ref(e.tradeKey()))
    val cols=t.headers.withIndex().associate{it.value to it.index}
    val rows=t.rows.mapIndexed{i,row->
        fun bad(issue:PortfolioImportIssue)=PortfolioImportRow(i+1,null,issue)
        if(row.size!=t.headers.size)return@mapIndexed bad(PortfolioImportIssue.Width)
        fun cell(h:String?)=h?.let{row[cols.getValue(it)].trim()}.orEmpty()
        val day=tradeDate(cell(m.date),m.dateOrder)?.takeIf{it.year>=1900&&it<=asOf}?:return@mapIndexed bad(PortfolioImportIssue.Date)
        val kind=when(cell(m.side).lowercase(Locale.ROOT)){
            "buy","beli","b"->PortfolioEventKind.Buy
            "sell","jual","s"->PortfolioEventKind.Sell
            else->return@mapIndexed bad(PortfolioImportIssue.Side)
        }
        val symbol=cell(m.symbol).uppercase(Locale.ROOT)
        if(!symbol.matches(Regex("[A-Z0-9][A-Z0-9._-]{0,29}")))return@mapIndexed bad(PortfolioImportIssue.Symbol)
        val quantity=wholeTradeNumber(cell(m.quantity),1_000_000_000)?.takeIf{it>0}?:return@mapIndexed bad(PortfolioImportIssue.Quantity)
        val price=wholeTradeNumber(cell(m.price),ACCOUNT_INPUT_LIMIT)?.takeIf{it>0}?:return@mapIndexed bad(PortfolioImportIssue.Price)
        val fee=if(m.fee==null||cell(m.fee).isBlank())0L else wholeTradeNumber(cell(m.fee),ACCOUNT_INPUT_LIMIT)?:return@mapIndexed bad(PortfolioImportIssue.Fee)
        if(m.currency!=null&&!cell(m.currency).equals("IDR",true))return@mapIndexed bad(PortfolioImportIssue.Currency)
        val e=PortfolioEvent("import-temp-"+i,kind,day,symbol=symbol,units=quantity,price=price,fee=fee,note="CSV")
        val identity=ref(e.tradeKey())
        if(!refs.add(identity))return@mapIndexed bad(PortfolioImportIssue.Duplicate)
        PortfolioImportRow(i+1,e.copy(sourceRef=identity),null)
    }
    return PortfolioImportPreview(rows)
}
// Reuse the full chronological ledger fold. Checking only the final cash
// would allow an unfunded purchase followed by a later sale or deposit.
internal class TradeReview(
    val book:Ledger,val portfolioId:String,val table:CsvTable,val mapping:PortfolioImportMap,
    val preview:PortfolioImportPreview,val selected:Set<Int>,val before:Long,val after:Long?,
    val fees:Long,val problem:TradeProblem?=null,val row:Int?=null,val shortage:Long=0L,
    val existing:PortfolioEvent?=null
){
    fun matches(ledger:Ledger,id:String,w:PortfolioImportWizard)=book===ledger && portfolioId==id &&
        table===w.table && mapping==w.mapping && preview===w.preview && selected==w.selected
}

internal fun Ledger.projectTrades(id:String,w:PortfolioImportWizard):TradeReview {
    val fund=requireNotNull(portfolio(id))
    val preview=requireNotNull(w.preview)
    val selected=w.selected.toSet()
    val chosen=preview.rows.filter{it.index in selected && it.issue==null && it.event!=null}
    require(fund.enabled && chosen.size==selected.size)
    val before=fund.balance(asOf).cash
    val fees=chosen.sumOf{requireNotNull(it.event).fee}
    fun result(after:Long?,problem:TradeProblem?=null,index:Int?=null,shortage:Long=0L,existing:PortfolioEvent?=null)=
        TradeReview(this,id,requireNotNull(w.table),requireNotNull(w.mapping),preview,selected,before,after,fees,problem,index,shortage,existing)
    if(selected.isEmpty())return result(null)
    if(fund.events.size+chosen.size>2000)return result(null,TradeProblem.Limit)
    val batch=java.util.UUID.randomUUID().toString()
    val pending=chosen.associate{row->"trade-"+batch+"-"+row.index to row.index}
    val events=chosen.map{row->requireNotNull(row.event).copy(id="trade-"+batch+"-"+row.index)}
    return try {
        result(fund.copy(events=fund.events+events).balance(asOf).cash)
    } catch(e:TradeRejected) {
        result(null,e.problem,pending[e.eventId],e.shortage,fund.events.singleOrNull{it.id==e.eventId})
    } catch(_:ArithmeticException) {
        result(null,TradeProblem.Limit)
    } catch(_:IllegalArgumentException) {
        result(null,TradeProblem.Limit)
    }
}

internal fun Ledger.importPortfolioTrades(portfolioId:String,t:CsvTable,m:PortfolioImportMap,selected:Set<Int>,batch:String,
    review:TradeReview?=null):Pair<Ledger,PortfolioImportResult>{
    require(batch.matches(Regex("[A-Za-z0-9-]{1,100}")))
    val p=requireNotNull(portfolio(portfolioId));require(p.enabled)
    val preview=previewPortfolioImport(portfolioId,t,m)
    if(review!=null)require(review.book===this && review.portfolioId==portfolioId && review.table===t &&
        review.mapping==m && review.preview==preview && review.selected==selected && review.after!=null)
    val rows=preview.rows.filter{it.index in selected&&it.issue==null&&it.event!=null}
    require(rows.isNotEmpty()&&rows.size==selected.size)
    val events=rows.map{r->r.event!!.copy(id="trade-"+batch+"-"+r.index)}
    require(events.none{e->p.events.any{it.id==e.id}})
    val before=p.balance(asOf)
    val next=savePortfolio(p.copy(events=p.events+events))
    val after=next.portfolio(portfolioId)!!.balance(asOf)
    if(review!=null)require(review.before==before.cash && review.after==after.cash)
    return next to PortfolioImportResult(events.size,preview.rows.size-events.size,before.cash,after.cash)
}
