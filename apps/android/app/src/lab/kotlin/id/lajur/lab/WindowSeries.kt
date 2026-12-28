package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import java.math.RoundingMode
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal data class CapitalClose(val value:BigInteger?,val external:BigInteger)
internal data class CapitalPoint(val close:BigInteger?,val flow:BigInteger,val gain:BigInteger?,val growth:BigInteger?)

// Each book is replayed once. In particular a later quote never repairs a
// missing earlier close. A deposit or withdrawal is not investment growth.
internal fun List<Portfolio>.capitalCloses(days:List<LocalDate>):List<CapitalClose>{
    require(days.isNotEmpty() && days.zipWithNext().all{it.first<it.second})
    val total=MutableList<BigInteger?>(days.size){BigInteger.ZERO}
    val net=MutableList(days.size){BigInteger.ZERO}
    for(p in this){
        val events=p.events.filter{it.date<=days.last()}
        val flow=events.groupBy{it.date}.mapValues{(_,items)->items.sumOf{
            when(it.kind){
                PortfolioEventKind.Deposit->it.amount.toBigInteger()
                PortfolioEventKind.Withdraw-> -it.amount.toBigInteger()
                else->BigInteger.ZERO
            }
        }}
        var i=0
        var amount:BigInteger?=BigInteger.ZERO
        var external=BigInteger.ZERO
        fun record(){
            val current=amount
            total[i]=if(current==null)null else total[i]?.plus(current)
            net[i]+=external
            i++
        }
        p.copy(events=events).replayPrices(days.last()){day,value->
            while(i<days.size && days[i]<day)record()
            amount=value?.toBigInteger()
            external+=flow.getValue(day)
        }
        while(i<days.size)record()
    }
    return days.indices.map{CapitalClose(total[it],net[it])}
}
internal fun List<Portfolio>.capitalSeries(spans:List<ReportSpan>):List<CapitalPoint>{
    require(spans.isNotEmpty() && spans.zipWithNext().all{it.first.through.plusDays(1)==it.second.from})
    val closes=capitalCloses(listOf(spans.first().from.minusDays(1))+spans.map{it.through})
    return closes.zipWithNext{a,b->
        fun growth(start:CapitalClose)=if(start.value==null || b.value==null)null
            else b.value-start.value-(b.external-start.external)
        CapitalPoint(b.value,b.external-a.external,growth(a),growth(closes.first()))
    }
}

internal data class WindowPoint(val span:ReportSpan,val incoming:BigInteger,val outgoing:BigInteger,
    val saved:BigInteger,val average:BigInteger,val assets:BigInteger,val liabilities:BigInteger,
    val capital:CapitalPoint){
    val net get()=incoming-outgoing
}

internal fun Ledger.windowSeries(span:ReportSpan,period:GridPeriod,portfolios:List<Portfolio>,
    category:String?=null):List<WindowPoint>?{
    val columns=span.columns(period)?:return null
    val capital=portfolios.capitalSeries(columns)
    val accountsInScope=accounts.filter{span.account==null || it.id==span.account}
    val balances=accountsInScope.associateWith{BigInteger.ZERO}.toMutableMap()
    val opened=accountsInScope.sortedBy{it.openingDate}
    val posted=entries.filter{it.account in balances && it.date<=span.through}.sortedBy{it.date}
    val included=category?.let{key->categories.filter{it.id==key || key in categoryAncestors(it.id)}.toSet()}
    var entry=0
    var account=0
    var saved=BigInteger.ZERO
    val recent=ArrayDeque<BigInteger>()
    return columns.mapIndexed{i,column->
        while(account<opened.size && (opened[account].openingDate?:LocalDate.MIN)<=column.through){
            val a=opened[account++]
            balances[a]=balances.getValue(a)+a.opening.toBigInteger()
        }
        var plus=BigInteger.ZERO
        var minus=BigInteger.ZERO
        while(entry<posted.size && posted[entry].date<=column.through){
            val e=posted[entry++]
            balances[e.account]=balances.getValue(e.account)+e.signed.toBigInteger()
            if(!e.isCashFlow || e.date<column.from)continue
            val row=refundIndex.net(e)
            val n=if(included==null)row.signed else row.categoryAllocations().filter{it.first in included}.sumOf{it.second}
            if(n>0)plus+=n.toBigInteger() else minus-=n.toBigInteger()
        }
        saved+=plus-minus
        recent.addLast(plus-minus)
        if(recent.size>3)recent.removeFirst()
        val mean=recent.sumOf{it}.toBigDecimal().divide(recent.size.toBigDecimal(),0,RoundingMode.HALF_UP).toBigIntegerExact()
        WindowPoint(column,plus,minus,saved,mean,balances.values.sumOf{it.max(BigInteger.ZERO)},
            balances.values.sumOf{it.min(BigInteger.ZERO)}.negate(),capital[i])
    }
}

@Composable internal fun WindowHistory(book:Ledger,span:ReportSpan,kind:ReportKind,show:(JournalFilter)->Unit){
    val s=style
    val tag="series-"+kind.name
    val title=when(kind){
        ReportKind.Trends->s("Tren per kategori","Category trends")
        ReportKind.CashFlow->s("Arus dan rata-rata bergerak","Flows and moving average")
        ReportKind.Drivers->s("Tabungan dan pertumbuhan investasi","Savings and investment growth")
        ReportKind.NetWorth->s("Aset dan kewajiban tiap periode","Assets and liabilities by period")
        else->return
    }
    InsightFold(tag,title){
        var period by rememberReading("WindowSeries.period"+tag){mutableStateOf(GridPeriod.Month)}
        var selected by rememberReading("WindowSeries.selected"+tag,book){mutableStateOf(emptySet<String>())}
        var category by rememberReading("WindowSeries.category"+tag,book){mutableStateOf<String?>(null)}
        val choices=book.catalog.portfolios.filter{it.enabled}
        val wealth=kind==ReportKind.NetWorth
        val drivers=kind==ReportKind.Drivers
        PeriodPicker(period,tag){period=it}
        if(wealth || drivers){
            if(choices.isNotEmpty()){
                Label(s("Pilih buku investasi terpisah. Hindari menghitung aset yang sama dua kali.",
                    "Select separate investment books. Avoid counting assets twice."),13,color=s.muted)
                for(p in choices)CatalogRow(p.name,mode=RowMode.Check(p.id in selected),
                    modifier=Modifier.testTag(tag+"-include-"+p.id),open={selected=if(p.id in selected)selected-p.id else selected+p.id})
            }else if(drivers)Label(s("Belum ada portofolio aktif.","No active portfolios."),13)
        }
        if(kind==ReportKind.Trends) {
            var choosing by remember { mutableStateOf(false) }
            androidx.activity.compose.BackHandler(choosing){choosing=false}
            if(choosing) {
                Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically) {
                    Label(s("Pilih kategori","Choose category"),15,true,modifier=Modifier.weight(1f))
                    BareAction(s("Batal","Cancel"),Modifier.testTag("series-back")){choosing=false}
                }
                CatalogGroup(picker=true, radioGroup=true){
                    CatalogRow(s("Semua kategori","All categories"),mode=RowMode.Radio(category==null),open={category=null;choosing=false})
                    for(c in book.orderedCategories().filter{!it.protected && it.parentId==null})
                        CatalogRow(c.name,mode=RowMode.Radio(c.id==category),modifier=Modifier.testTag("series-filter-"+c.id),open={category=c.id;choosing=false})
                }
                return@InsightFold
            }
            CatalogRow(s("Kategori","Category"),category?.let{book.categoryPath(it)}?:s("Semua kategori","All categories"),
                glyph=LajurGlyph.Tiles,modifier=Modifier.testTag("series-categories"),open={choosing=true})
        }
        val scope=category
        key(book,span,period,selected,scope){
            val result by produceState<Result<List<WindowPoint>?>?>(null){
                value=withContext(Dispatchers.Default){runCatching{book.windowSeries(span,period,choices.filter{it.id in selected},scope)}}
            }
            val loaded=result
            val rows=loaded?.getOrNull()
            var size by remember{mutableIntStateOf(12)}
            if(loaded==null)Label(s("Menghitung…","Calculating…"),14)
            else if(loaded.isFailure)Label(s("Riwayat tidak dapat dihitung.","Could not calculate history."),14,color=s.red)
            else if(rows==null)Label(s("Pilih maksimal 520 periode.","Choose up to 520 periods."),14)
            else {
                val peak=rows.maxOf{it.net.abs()}.max(BigInteger.ONE).toDouble()
                for((i,row) in rows.asReversed().take(size).withIndex()){
                    val window=row.span
                    val cap=row.capital
                    fun amount(n:BigInteger?)=n?.let{s.grossMoney(it)}?:s("Harga belum lengkap","Missing prices")
                    Card{
                        Label(s.reportDates(window),14,true)
                        when{
                            wealth->{
                                Label(s("Aset ","Assets ")+amount(cap.close?.plus(row.assets)),14)
                                Label(s("Kewajiban ","Liabilities ")+amount(row.liabilities),14)
                                Label(s("Bersih ","Net ")+amount(cap.close?.plus(row.assets-row.liabilities)),15,true)
                            }
                            drivers->{
                                Label(s("Tabungan kumulatif ","Cumulative savings ")+amount(row.saved),15,true)
                                if(selected.isNotEmpty()){
                                    Label(s("Setoran bersih ","Net deposits ")+amount(cap.flow),14)
                                    Label(s("Hasil periode ","Period growth ")+amount(cap.gain),14)
                                    Label(s("Hasil kumulatif ","Cumulative growth ")+amount(cap.growth),14)
                                }
                            }
                            else->{
                                Label(s("Masuk ","In ")+amount(row.incoming),14)
                                Label(s("Keluar ","Out ")+amount(row.outgoing),14)
                                Label(s("Bersih ","Net ")+amount(row.net),15,true)
                                val n=row.net.abs().toDouble()
                                if(!s.masked)RatioRail(listOf(n to if(row.net.signum()<0)s.red else s.green,(peak-n) to s.field))
                                if(kind==ReportKind.CashFlow)Label(s("Rata-rata hingga 3 periode ","Mean of up to 3 periods ")+amount(row.average),13)
                            }
                        }
                        Action(if(wealth)s("Mutasi rekening","Account activity")else s("Lihat transaksi","View transactions"),
                            Modifier.fillMaxWidth().testTag(tag+"-open-"+i)){
                            show(if(wealth)JournalFilter(accountId=span.account,from=window.from,until=window.through)
                                else window.filter().copy(source=scope?.let{JournalSource.Grid(GridBy.Parent,it)}))
                        }
                    }
                }
                if(rows.size>size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=12}
            }
        }
    }
}

@Composable internal fun CapitalHistory(book:Ledger,list:List<Portfolio>,tag:String){
    if(list.isEmpty())return
    val s=style
    InsightFold(tag,s("Riwayat setoran dan hasil","Deposit and growth history")){
        var start by rememberReading("WindowSeries.start"+tag,book){mutableStateOf(book.asOf.withDayOfYear(1).toString())}
        var end by rememberReading("WindowSeries.end"+tag,book){mutableStateOf(book.asOf.toString())}
        var period by rememberReading("WindowSeries.period.2"+tag){mutableStateOf(GridPeriod.Month)}
        Field(start,s("Dari tanggal","From date"),tag+"-from"){start=it.take(10)}
        Field(end,s("Sampai tanggal","Through date"),tag+"-to"){end=it.take(10)}
        PeriodPicker(period,tag){period=it}
        val span=parseReportSpan(start,end,null,book)
        val columns=remember(span,period){span?.columns(period)}
        if(columns==null)Label(s("Periksa tanggal dan batas 520 periode.","Check dates and the 520-period limit."),14,color=s.red)
        else key(list,columns){
            val series by produceState<List<CapitalPoint>?>(null){
                value=withContext(Dispatchers.Default){list.capitalSeries(columns)}
            }
            val rows=series
            var count by remember{mutableIntStateOf(12)}
            if(rows==null)Label(s("Menghitung…","Calculating…"),13)
            else{
                Label(s("Setoran bersih ","Net deposits ")+s.grossMoney(rows.sumOf{it.flow}),15,true,modifier=Modifier.testTag(tag+"-sum"))
                for(i in rows.indices.reversed().take(count)){
                    val r=rows[i]
                    Card{
                        Label(columns[i].from.toString()+" – "+columns[i].through,14,true)
                        Label(s("Setoran bersih ","Net deposits ")+s.grossMoney(r.flow),14)
                        Label(s("Hasil ","Growth ")+(r.gain?.let{s.grossMoney(it)}?:s("Belum diketahui","Unknown")),14)
                        Label(s("Saldo akhir ","Closing value ")+(r.close?.let{s.grossMoney(it)}?:s("Harga belum lengkap","Missing prices")),14)
                    }
                }
                if(rows.size>count)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){count+=12}
            }
        }
    }
}
