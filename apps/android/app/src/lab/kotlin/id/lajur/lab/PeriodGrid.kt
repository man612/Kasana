package id.lajur.lab

import androidx.compose.foundation.background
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

@kotlinx.serialization.Serializable
internal enum class GridBy(val idLabel:String,val enLabel:String){
    Parent("Kategori induk","Parent category"),Leaf("Subkategori","Subcategory"),
    Payee("Penerima","Payee"),Tag("Tag","Tag")
}

@kotlinx.serialization.Serializable
internal enum class GridPeriod(val idLabel:String,val enLabel:String,val months:Int){
    Week("Mingguan","Weekly",0),Month("Bulanan","Monthly",1),
    Quarter("Triwulanan","Quarterly",3),Year("Tahunan","Yearly",12);

    fun floor(d:LocalDate):LocalDate=if(months==0)d.minusDays(d.dayOfWeek.value-1L)
        else d.withDayOfMonth(1).minusMonths(((d.monthValue-1)%months).toLong())
    fun next(d:LocalDate)=if(months==0)d.plusWeeks(1)else d.plusMonths(months.toLong())
}

@kotlinx.serialization.Serializable
internal data class GridOptions(val by:GridBy=GridBy.Parent,val period:GridPeriod=GridPeriod.Month,
    val income:Boolean=false,val ascending:Boolean=false,val heat:Boolean=true,val delta:Boolean=true)

internal fun ReportSpan.columns(period:GridPeriod):List<ReportSpan>?{
    var start=period.floor(from)
    val result=mutableListOf<ReportSpan>()
    while(start<=through){
        if(result.size>=520)return null
        val next=period.next(start)
        result.add(copy(from=maxOf(from,start),through=minOf(through,next.minusDays(1))))
        start=next
    }
    return result
}

private fun Ledger.gridParts(by:GridBy): (Entry)->Map<String?,Long>{
    val parents=if(by==GridBy.Parent)categories.associate{it.id to (categoryAncestors(it.id).lastOrNull()?:it.id)}
        else emptyMap()
    return {raw->
        val e=refundIndex.net(raw)
        when(by){
            GridBy.Payee->mapOf(e.payeeId to e.signed)
            GridBy.Tag->if(e.tagIds.isEmpty())mapOf(null to e.signed) else e.tagIds.associate{(it as String?) to e.signed}
            else->e.categoryAllocations().groupBy{(c,_)->parents[c.id]?:c.id}
                .map { (id,parts)->(id as String?) to parts.sumOf{it.second} }.toMap()
        }
    }
}

internal fun Ledger.gridContributions(src:JournalSource.Grid):Map<String,Long>{
    val parts=gridParts(src.by)
    return entries.asSequence().filter{it.isCashFlow}.mapNotNull{e->
        parts(e)[src.key]?.takeIf{it!=0L}?.let{e.id to it}
    }.toMap()
}

internal data class GridSeries(val key:String?,val cells:Map<Int,BigInteger>){
    val total=cells.values.sumOf{it}
    fun value(index:Int?)=if(index==null)total else cells[index]?:BigInteger.ZERO
    fun change(i:Int):BigInteger?{
        val prev=value(i-1).abs()
        if(i==0 || prev.signum()==0)return null
        return (value(i).abs()-prev).toBigDecimal().movePointRight(2)
            .divide(prev.toBigDecimal(),0,RoundingMode.HALF_UP).toBigIntegerExact()
    }
}
internal data class PeriodGrid(val columns:List<ReportSpan>,val rows:List<GridSeries>,val unique:BigInteger)
internal fun Ledger.periodGrid(span:ReportSpan,opt:GridOptions):PeriodGrid?{
    val columns=span.columns(opt.period)?:return null
    val index=columns.mapIndexed{i,c->opt.period.floor(c.from) to i}.toMap()
    val parts=gridParts(opt.by)
    val sums=linkedMapOf<String?,MutableMap<Int,BigInteger>>()
    var unique=BigInteger.ZERO
    for(e in entries){
        if(!e.isCashFlow || e.date !in span.from..span.through || (span.account!=null && span.account!=e.account.id))continue
        val n=refundIndex.net(e).signed
        if(n==0L || (n>0)!=opt.income)continue
        unique+=n.toBigInteger().abs()
        val i=index.getValue(opt.period.floor(e.date))
        for((key,amount) in parts(e)){
            if(amount==0L)continue
            val cells=sums.getOrPut(key){mutableMapOf()}
            cells[i]=(cells[i]?:BigInteger.ZERO)+amount.toBigInteger().abs()
        }
    }
    val rows=sums.map{GridSeries(it.key,it.value)}
    if(opt.by!=GridBy.Tag)check(rows.sumOf{it.total}==unique)
    return PeriodGrid(columns,rows,unique)
}
internal fun Style.gridLabel(book:Ledger,by:GridBy,id:String?):String=when(by){
    GridBy.Payee->book.catalog.payee(id)?.name?:invoke("Tanpa penerima","No payee")
    GridBy.Tag->book.catalog.tags.find{it.id==id}?.name?:invoke("Tanpa tag","Untagged")
    else->book.categories.find{it.id==id}?.let{book.categoryPath(it.id)}?:invoke("Tidak tersedia","Unavailable")
}

@Composable internal fun PeriodPicker(period:GridPeriod,tag:String,pick:(GridPeriod)->Unit){
    val s=style
    for(p in GridPeriod.entries)CatalogRow(s(p.idLabel,p.enLabel),modifier=Modifier.testTag(tag+"-"+p.name),
        mode=RowMode.Radio(p==period),open={pick(p)})
}

@Composable internal fun GridSettings(opt:GridOptions,change:(GridOptions)->Unit){
    val s=style
    InsightFold("grid-settings",s("Baris, periode dan ukuran","Rows, periods and measure")){
        for(b in GridBy.entries)CatalogRow(s(b.idLabel,b.enLabel),mode=RowMode.Radio(b==opt.by),
            modifier=Modifier.testTag("grid-by-"+b.name),open={change(opt.copy(by=b))})
        SheetRule()
        PeriodPicker(opt.period,"grid-period"){change(opt.copy(period=it))}
        SheetRule()
        for(income in listOf(false,true))CatalogRow(if(income)s("Pemasukan","Income")else s("Pengeluaran","Spending"),
            mode=RowMode.Radio(opt.income==income),modifier=Modifier.testTag("grid-income-"+income),open={change(opt.copy(income=income))})
        CatalogRow(s("Sorot nilai besar","Highlight larger values"),mode=RowMode.Check(opt.heat),open={change(opt.copy(heat=!opt.heat))})
        CatalogRow(s("Selisih dengan periode sebelumnya","Change from previous period"),mode=RowMode.Check(opt.delta),open={change(opt.copy(delta=!opt.delta))})
        CatalogRow(s("Urut terkecil dahulu","Smallest first"),mode=RowMode.Check(opt.ascending),open={change(opt.copy(ascending=!opt.ascending))})
        Action(s("Atur ulang tabel","Reset table"),Modifier.fillMaxWidth().testTag("grid-reset")){change(GridOptions())}
    }
}

@Composable internal fun GridReview(book:Ledger,span:ReportSpan,opt:GridOptions,show:(JournalFilter)->Unit){
    val s=style
    InsightFold("grid-open",s("Tabel per periode","Table by period")){
        key(book,span,opt){
            val data by produceState<PeriodGrid?>(null){
                value=withContext(Dispatchers.Default){book.periodGrid(span,opt)}
            }
            val grid=data
            if(grid==null){
                Label(if(span.columns(opt.period)==null)s("Maksimal 520 kolom. Perpendek periode.","Limit of 520 columns. Shorten the range.")
                    else s("Menghitung…","Calculating…"),14)
            }else{
                var i by remember{mutableIntStateOf(grid.columns.lastIndex)}
                var sortByTotal by remember{mutableStateOf(true)}
                var limit by remember{mutableIntStateOf(15)}
                val period=grid.columns[i]
                val rows=remember(i,sortByTotal){
                    val cmp=compareBy<GridSeries>{it.value(if(sortByTotal)null else i)}
                    grid.rows.sortedWith(if(opt.ascending)cmp else cmp.reversed())
                }
                val max=rows.maxOfOrNull{it.value(i)}?:BigInteger.ZERO
                Label(s(opt.by.idLabel,opt.by.enLabel)+" · "+(if(opt.income)s("Masuk","In")else s("Keluar","Out")),16,true)
                Label(s("Total tanpa pengulangan ","Unique total ")+s.grossMoney(grid.unique),14,true,modifier=Modifier.testTag("grid-total"))
                if(opt.by==GridBy.Tag)Label(s("Catatan dengan beberapa tag muncul di setiap tag.","A record with several tags appears under each one."),13,color=s.muted)
                Label(period.from.toString()+" – "+period.through,14,true)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Action(s("Sebelum","Earlier"),Modifier.weight(1f).testTag("grid-prev"),enabled=i>0){i--}
                    Action(s("Berikut","Later"),Modifier.weight(1f).testTag("grid-next"),enabled=i<grid.columns.lastIndex){i++}
                }
                CatalogRow(s("Urutkan dari total","Sort by total"),mode=RowMode.Check(sortByTotal),open={sortByTotal=!sortByTotal})
                if(rows.isEmpty())Label(s("Tidak ada catatan.","No records."),14)
                for((n,row) in rows.take(limit).withIndex()){
                    val amount=row.value(i)
                    val compare=if(opt.delta)row.change(i)?.let{" · "+(if(it.signum()>0)"+"else "")+it+"%"}.orEmpty() else ""
                    val alpha=if(!opt.heat || amount.signum()==0)0f else .03f+.25f*(amount.toDouble()/max.toDouble()).toFloat()
                    val ref=JournalSource.Grid(opt.by,row.key)
                    CatalogRow(s.gridLabel(book,opt.by,row.key),s.grossMoney(amount)+compare+"\n"+s("Total ","Total ")+s.grossMoney(row.total),
                        modifier=Modifier.background(s.text.copy(alpha=alpha)).testTag("grid-row-"+n),open={
                            show(period.filter().copy(source=ref,kind=if(opt.income)Kind.Income else Kind.Expense))
                        })
                }
                if(limit<rows.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=15}
            }
        }
    }
}
