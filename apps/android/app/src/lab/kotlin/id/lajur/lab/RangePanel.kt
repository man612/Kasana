package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun Style.dimension(axis:PivotAxis)=when(axis){
    PivotAxis.Category->invoke("Kategori","Category")
    PivotAxis.Account->invoke("Rekening","Account")
    PivotAxis.Payment->invoke("Pembayaran","Payment")
    PivotAxis.Payee->invoke("Mitra","Payee")
}
private fun Style.dimensionLabel(book:Ledger,axis:PivotAxis,key:String?):String=when(axis){
    PivotAxis.Category->book.categories.firstOrNull{it.id==key}?.name
    PivotAxis.Account->book.accounts.firstOrNull{it.id==key}?.name
    PivotAxis.Payment->key?.let{payment(it)}
    PivotAxis.Payee->book.catalog.payee(key)?.name
} ?: invoke("Tanpa mitra","No payee")

@Composable internal fun RangePanel(book:Ledger,month:MonthView,kind:ReportKind,model:LabModel){
    val s=style
    InsightFold("range-open",s("Analisis rentang tanggal","Custom date report")){
        var from by remember(month){mutableStateOf(month.month.atDay(1).toString())}
        var to by remember(month){mutableStateOf(month.points.last().date.toString())}
        var account by remember(book){mutableStateOf<String?>(null)}
        var axis by remember(kind){mutableStateOf(if(kind in setOf(ReportKind.NetWorth,ReportKind.Drivers))PivotAxis.Account else PivotAxis.Category)}
        val span=parseReportSpan(from,to,account,book)
        var applied by remember(book,from,to,account){mutableStateOf<ReportSpan?>(null)}
        Card{
            Label(s("Dari · TTTT-BB-HH","From · YYYY-MM-DD"),13,true)
            Field(from,"2026-01-01","range-from"){from=it}
            Label(s("Sampai dengan","Through"),13,true)
            Field(to,"2026-12-31","range-to"){to=it}
            Action(s("Sejak awal tahun","Year to date"),Modifier.fillMaxWidth().testTag("range-ytd")){
                from=book.asOf.withDayOfYear(1).toString()
                to=book.asOf.toString()
            }
            InsightFold("range-accounts",book.accounts.firstOrNull{it.id==account}?.name?:s("Semua rekening","All accounts")){
                CatalogRow(s("Semua rekening","All accounts"),selected=account==null,modifier=Modifier.testTag("range-all"),open={account=null})
                for(a in book.accounts)CatalogRow(a.name,selected=account==a.id,
                    modifier=Modifier.testTag("range-account-"+a.id),open={account=a.id})
            }
            if(span==null)Label(s("Periksa urutan tanggal. Batas akhir ","Check the dates. Latest allowed ")+book.asOf,
                13,color=s.red,modifier=Modifier.testTag("range-error").semantics{liveRegion=LiveRegionMode.Polite})
            Action(s("Hitung laporan","Calculate report"),Modifier.fillMaxWidth().testTag("range-run"),true,span!=null){applied=span}
        }
        val request=applied ?: return@InsightFold
        key(book,request,axis){
            var output by remember{mutableStateOf<Pair<RangeReport,RangeReport?>?>(null)}
            var failed by remember{mutableStateOf(false)}
            LaunchedEffect(Unit){
                try{
                    output=withContext(Dispatchers.Default){
                        book.rangeReport(request,axis) to request.prior()?.let{book.rangeReport(it,axis)}
                    }
                }catch(_:ArithmeticException){failed=true}
            }
            val result=output
            if(result==null)Label(if(failed)s("Jumlah terlalu besar. Persempit rentang.","Total too large. Narrow the range.")
                else s("Menghitung…","Calculating…"),14)
            else RangeDetails(book,result.first,result.second,kind,model){axis=it}
        }
    }
}

@Composable private fun RangeDetails(book:Ledger,r:RangeReport,previous:RangeReport?,kind:ReportKind,
                                     model:LabModel,select:(PivotAxis)->Unit){
    val s=style
    val span=r.span
    fun show(criteria:JournalFilter,export:Boolean=false){
        model.update{
            if(this.ledger!==book || panel!=Panel.Report || report!=kind || !sectionReady())this
            else if(export)openJournal(criteria).copy(panel=Panel.DataExportConfigure,journalExport=true,exportStatus=null)
            else openJournal(criteria)
        }
    }
    Card(Modifier.testTag("range-result")){
        Label(span.from.toString()+" – "+span.through,14,true,s.muted,Modifier.semantics{heading()})
        Label(s("Arus kas bersih","Net cash flow"),13)
        Label(s.money(r.net),23,true,if(r.net<0)s.red else s.green,Modifier.testTag("range-net"))
        Label(s("Masuk ","Income ")+s.money(r.income),14)
        Label(s("Keluar ","Expenses ")+s.money(r.expense),14)
        if(previous!=null){
            Hairline()
            Label(s("Periode sebelumnya · ","Previous period · ")+previous.span.days+s(" hari"," days"),13,true,s.muted)
            Label(previous.span.from.toString()+" – "+previous.span.through,13)
            Label(s("Selisih arus kas ","Cash flow change ")+s.grossMoney(r.net.toBigInteger()-previous.net.toBigInteger()),15,true)
            if(previous.count>0)Action(s("Rincian sebelumnya","Previous entries"),Modifier.fillMaxWidth().testTag("range-prior")){show(previous.span.filter())}
        }
        if(r.count==0)Label(s("Tidak ada arus kas pada periode ini.","No cash flow in this period."),14)
        else {
            Action(s("Lihat jurnal","View journal")+" · "+r.count,Modifier.fillMaxWidth().testTag("range-journal")){show(span.filter())}
            Action(s("Ekspor arus kas","Export cash flow"),Modifier.fillMaxWidth().testTag("range-export")){show(span.filter(),true)}
        }
    }
    InsightFold("range-balance",s("Perubahan saldo rekening","Account balance changes")){
        Card{
            for((title,value) in listOf(s("Saldo awal","Starting balance") to r.opening,
                s("Rekening baru","Opening balances") to r.opened,s("Arus kas","Cash flow") to r.net.toBigInteger(),
                s("Waktu pengembalian","Refund timing") to r.timing,s("Transfer","Transfers") to r.transfers,
                s("Koreksi","Adjustments") to r.corrections,s("Saldo akhir","Closing balance") to r.closing)){
                Label(title,13,color=s.muted)
                Label(s.grossMoney(value),16,true)
            }
            if(r.transferCount>0){
                Action(s("Lihat catatan transfer","View transfer entries")+" · "+r.transferCount,
                    Modifier.fillMaxWidth().testTag("range-transfers")){show(span.movements())}
            }
            if(r.outsideCount>0){
                Label(s("Termasuk transfer luar buku","Includes outside-wallet transfers"),14,true)
                Label(s("Masuk ","In ")+s.grossMoney(r.outsideIn),14)
                Label(s("Keluar ","Out ")+s.grossMoney(r.outsideOut),14)
                Action(s("Hanya transfer luar buku","Outside-wallet only")+" · "+r.outsideCount,
                    Modifier.fillMaxWidth().testTag("range-outside")){show(span.movements(RecordDetail.OutsideWallet))}
            }
            if(r.correctionCount>0)Action(s("Lihat koreksi","View adjustments")+" · "+r.correctionCount,
                Modifier.fillMaxWidth().testTag("range-corrections")){show(span.movements(RecordDetail.Correction))}
            Label(s("Pengembalian mengurangi belanja di tanggal pembelian. Saldo berubah saat uang kembali. Rencana belum dibukukan.",
                "Refunds reduce spending on the purchase date. Balances move on the refund date. Plans are excluded."),13,color=s.muted)
        }
    }
    if(r.count==0)return
    InsightFold("range-months",s("Bulan dengan aktivitas","Months with activity")){
        var limit by remember{mutableIntStateOf(12)}
        for((period,line) in r.months.asReversed().take(limit)){
            CatalogRow(s.month(YearMonth.from(period.from)),period.from.toString()+" – "+period.through,line.net,
                modifier=Modifier.testTag("range-month-"+line.key),open={show(period.filter())})
        }
        if(r.months.size>limit)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=12}
    }
    InsightFold("range-axes",s("Rincian · ","Breakdown · ")+s.dimension(r.axis)){
        for(axis in PivotAxis.entries)CatalogRow(s.dimension(axis),selected=axis==r.axis,
            modifier=Modifier.testTag("range-axis-"+axis.name),open={select(axis)})
    }
    var limit by remember{mutableIntStateOf(12)}
    for((index,row) in r.rows.take(limit).withIndex()){
        val canShow=r.axis!=PivotAxis.Payment || row.key in payments
        CatalogRow(s.dimensionLabel(book,r.axis,row.key),s("Masuk ","In ")+s.money(row.income)+" · "+s("Keluar ","Out ")+s.money(row.expense),row.net,
            modifier=Modifier.testTag("range-row-"+index),open=if(canShow)({show(span.filterBy(r.axis,row.key))})else null)
    }
    if(r.rows.size>limit)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=12}
}
