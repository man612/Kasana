package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Style.percentReturn(value:Double?)=value?.let{
    String.format(if(english)Locale.US else Locale.forLanguageTag("id-ID"),"%.2f%%",it*100)
}?:"—"

@Composable internal fun ReturnReview(ledger:Ledger,list:List<Portfolio>,tag:String,
    adopt:((String,Long?)->Unit)?=null){
    if(list.isEmpty())return
    val s=style
    InsightFold(tag,if(adopt==null)s("Kinerja dari harga manual","Manual price performance")
        else s("Ambil dari portofolio","Use portfolio history")){
        var id by remember(list){mutableStateOf(list.first().id)}
        val p=list.first{it.id==id}
        if(list.size>1)CatalogGroup(radioGroup=true){
            for(portfolio in list)CatalogRow(portfolio.name,mode=RowMode.Radio(portfolio.id==id),open={id=portfolio.id})
        }
        val today=ledger.asOf
        var cutoff by remember(p,today){mutableStateOf(today.toString())}
        Label(s("Nilai sampai tanggal","Value through"),13,true)
        Field(cutoff,"YYYY-MM-DD",tag+"-date"){cutoff=it.take(10)}
        val date=runCatching{LocalDate.parse(cutoff)}.getOrNull()?.takeIf{it<=today && it.year>=1900}
        if(date==null)Label(s("Periksa tanggal laporan.","Check the report date."),13,color=s.red)
        else key(p,date){
            val loaded by produceState<Result<PortfolioReturn>?>(null){
                value=withContext(Dispatchers.Default){runCatching{p.performance(date)}}
            }
            val r=loaded?.getOrNull()
            if(r==null)Label(if(loaded==null)s("Menghitung…","Calculating…") else s("Nilai di luar batas.","Value out of range."),13)
            else Card{
                Label(p.name,15,true)
                r.value?.let{FittedRollingMoney(it,24)}
                r.oldestPrice?.let{Label(s("Harga aktif tertua · ","Oldest current quote · ")+it,12,color=s.muted)}
                if(r.gap!=null)Label(s("Harga penutup atau modal awal belum lengkap pada ","Missing close or opening capital on ")+r.gap,13,color=s.red)
                else if(r.first==null)Label(s("Belum ada modal pada periode ini.","No capital in this period."),13)
                else {
                    Label(r.first.toString()+" – "+r.last,13,color=s.muted)
                    CatalogRow(s("Pertumbuhan kumulatif","Cumulative return"),s.percentReturn(r.cumulative),
                        modifier=Modifier.testTag(tag+"-result"))
                    CatalogRow(s("Disetarakan per tahun","Annualized return"),s.percentReturn(r.annual))
                    Label(s("Setoran dihitung di awal hari dan penarikan di akhir. Harga terakhir dipakai sampai ada harga baru. Angka tahunan perlu riwayat 365 hari.",
                        "Deposits at open, withdrawals at close. Manual prices carry forward. Annualization needs 365 days of history."),13,color=s.muted)
                    val rate=r.annual?.times(100)?.takeIf{it in -99.99..100.0}
                    if(adopt!=null){
                        Label(s("Hanya simulasi. Hasil masa lalu tidak menjamin hasil berikutnya.",
                            "Simulation only. Past results do not guarantee future returns."),13,color=s.muted)
                        Action(s("Pakai tingkat tahunan dan saldo","Use annual rate and balance"),Modifier.fillMaxWidth().testTag(tag+"-apply"),
                            true,rate!=null && r.value!=null){
                            if(rate!=null)adopt(BigDecimal.valueOf(rate).setScale(4,RoundingMode.HALF_UP).stripTrailingZeros().toPlainString(),r.value)
                        }
                    }
                }
            }
        }
    }
}

@Composable internal fun VentureYieldPanel(day:LocalDate,deals:List<VentureDeal>,tag:String){
    if(deals.none{it.events.isNotEmpty()})return
    val s=style
    InsightFold(tag,s("Hasil tahunan dan arus modal","Annual return and cash flows")){
        key(day,deals){
            val loaded by produceState<Result<VentureReturn>?>(null){
                value=withContext(Dispatchers.Default){runCatching{deals.ventureReturn(day)}}
            }
            val result=loaded?.getOrNull()
            if(result==null)Label(if(loaded==null)s("Menghitung…","Calculating…")else s("Nilai di luar batas.","Value out of range."),13)
            else Card{
                Label(s("Usaha didanai · ","Funded deals · ")+result.funded,14,true)
                CatalogRow(s("Hasil tahunan (XIRR)","Annual return (XIRR)"),s.percentReturn(result.annual),
                    modifier=Modifier.testTag(tag+"-result"))
                if(result.marked==null)Label(s("Isi nilai aset semua usaha yang masih aktif pada ","Record all open deal values on ")+day,13,color=s.muted)
                else {
                    CatalogRow(s("Nilai tersisa","Residual value"),day.toString(),result.marked)
                    if(result.annual==null)Label(s("Belum ada satu tingkat hasil yang dapat dipastikan. Periksa tanggal dan urutan arus dana.",
                        "No unambiguous rate available. Check dates and cash flow signs."),13,color=s.muted)
                }
                Label(s("Hasil memperhitungkan tanggal, biaya dan bagi hasil. Proyeksi setahun bisa sangat tinggi untuk jangka pendek.",
                    "Based on actual days, fees and carry. Annualized short periods can be extreme."),12,color=s.muted)
                var count by remember{mutableIntStateOf(8)}
                for(flow in result.flows.asReversed().take(count))CatalogRow(flow.day.toString(),amount=flow.amount)
                if(count<result.flows.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){count+=8}
            }
        }
    }
}

@Composable internal fun CapitalWindow(ledger:Ledger,list:List<Portfolio>,months:Int){
    val s=style
    InsightFold("fund-window",s("Rincian setoran dan penarikan","Deposit and withdrawal details")){
        var start by remember(months,ledger){mutableStateOf(ledger.asOf.minusMonths(months-1L).withDayOfMonth(1).toString())}
        var end by remember(ledger){mutableStateOf(ledger.asOf.toString())}
        Label(s("Dari tanggal","From date"),13,true)
        Field(start,"YYYY-MM-DD","fund-start"){start=it.take(10)}
        Label(s("Sampai tanggal","Through date"),13,true)
        Field(end,"YYYY-MM-DD","fund-end"){end=it.take(10)}
        val a=runCatching{LocalDate.parse(start)}.getOrNull()
        val b=runCatching{LocalDate.parse(end)}.getOrNull()
        if(a==null || b==null || a.year<1900 || a>b || b>ledger.asOf)
            Label(s("Periksa kedua tanggal.","Check both dates."),13,color=s.red)
        else key(list,a,b){
            val rows by produceState<List<FundingRow>?>(null){value=withContext(Dispatchers.Default){list.fundingRows(a,b)}}
            rows?.let{items->
                val amounts=remember(items){items.map{it.amount.toBigInteger()}}
                val deposits=remember(amounts){amounts.filter{it.signum()>0}.fold(java.math.BigInteger.ZERO){x,y->x+y}}
                val withdrawals=remember(amounts){amounts.filter{it.signum()<0}.fold(java.math.BigInteger.ZERO){x,y->x-y}}
                Card{
                    Label(s("Bersih · ","Net · ")+s.grossMoney(deposits-withdrawals),19,true)
                    CatalogRow(s("Setoran","Deposits"),s.grossMoney(deposits))
                    CatalogRow(s("Penarikan","Withdrawals"),s.grossMoney(withdrawals))
                    var count by remember{mutableIntStateOf(10)}
                    for(row in items.take(count))CatalogRow(row.portfolio.name,row.event.date.toString(),row.amount)
                    if(items.isEmpty())Label(s("Tidak ada arus dana.","No matching flows."),13)
                    if(items.size>count)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){count+=10}
                }
            }
        }
    }
}
