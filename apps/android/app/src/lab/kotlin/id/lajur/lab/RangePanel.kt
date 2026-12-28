package id.lajur.lab

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.Alignment
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.YearMonth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun Style.reportDates(span:ReportSpan):String{
    val start=day(span.from)+if(span.from.year!=span.through.year)" "+span.from.year else ""
    return (if(span.days==1L)"" else start+" – ")+day(span.through)+" "+span.through.year
}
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

@Composable internal fun RangePanel(book:Ledger,month:MonthView,kind:ReportKind,model:LabModel,section:MutableState<String?>){
    val s=style
    var from by rememberReading("RangePanel.from",month,kind){mutableStateOf(month.month.atDay(1).toString())}
    var to by rememberReading("RangePanel.to",month,kind){mutableStateOf(month.points.last().date.toString())}
    var account by rememberReading("RangePanel.account",book,kind){mutableStateOf<String?>(null)}
    val initialAxis=if(kind==ReportKind.NetWorth || kind==ReportKind.Drivers)PivotAxis.Account else PivotAxis.Category
    val initialMetric=if(kind==ReportKind.Spending)FlowMetric.Expense else FlowMetric.Net
    var metric by rememberReading("RangePanel.focus",kind){mutableStateOf(initialMetric)}
    var axis by rememberReading("RangePanel.axis",kind){mutableStateOf(initialAxis)}
    val prefs=if(kind==ReportKind.CashFlow)model.state.collectAsStateWithLifecycle().value.general else GeneralPrefs()
    val span=remember(from,to,account,book){parseReportSpan(reportDate(from),reportDate(to),account,book)}
    var cursor by rememberReading("RangePanel.cursor",book,month,kind,prefs.payday){mutableStateOf<ReportWindow?>(null)}
    var chosen by rememberReading("RangePanel.choice",book,month,kind,prefs.payday){
        mutableStateOf<ReportPreset?>(ReportPreset.Current.takeIf{
            it.select(book,prefs,account)?.observed(book.asOf,account)==span
        })
    }
    var manual by rememberReading("RangePanel.manual",book,month,kind){mutableStateOf(false)}
    var yearToDate by rememberReading("RangePanel.ytd",book,month,kind){mutableStateOf(false)}
    var lastRun by rememberReading("RangePanel.lastRun",book,month,kind){mutableStateOf<ReportSpan?>(null)}
    var grid by rememberReading("RangePanel.grid",kind){mutableStateOf(GridOptions())}
    if(section.value!="range-open") {
        CatalogGroup {
            CatalogRow(s("Laporan periode lain","Report for another period"),
                s("Pilih tanggal dan rekening","Choose dates and accounts"),glyph=LajurGlyph.Calendar,
                modifier=Modifier.testTag("range-open"),open={section.value="range-open"})
        }
        return
    }
    Column(Modifier.fillMaxWidth().componentEntrance(0),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
        val picker=rememberFormPicker("RangePanel.picker."+kind.name)
        val applied=lastRun?.takeIf{it==span}
        val focus=kind==ReportKind.CashFlow || kind==ReportKind.Spending
        val current=cursor ?: chosen?.select(book,prefs,account) ?: span?.window(prefs.payday)
        fun name(preset:ReportPreset)=when(preset){
            ReportPreset.PreviousYear->s("Tahun lalu","Previous year")
            ReportPreset.All->s("Sejak transaksi pertama","From first transaction")
            ReportPreset.Current->if(prefs.payday==1)s("Bulan ini","This month")else s("Sejak gajian","Since payday")
            else->preset.periods.toString()+if(prefs.payday==1)s(" bulan terakhir"," recent months")else s(" siklus gaji terakhir"," recent pay cycles")
        }
        val ytd=s("Sejak awal tahun","Year to date")
        val custom=s("Tanggal khusus","Custom dates")
        val periodTitle=when {
            manual->custom
            yearToDate->ytd
            chosen!=null->name(requireNotNull(chosen))
            else->s("Rentang terpilih","Selected dates")
        }
        fun choose(value:ReportWindow,preset:ReportPreset?=null,year:Boolean=false){
            val visible=value.observed(book.asOf,account) ?:return
            picker.value=null
            chosen=preset
            yearToDate=year
            manual=false
            cursor=value
            from=visible.from.toString()
            to=visible.through.toString()
        }
        if(kind==ReportKind.Pivot)GridSettings(grid){grid=it}
        if(kind==ReportKind.Pivot)PivotBookmarks(model,book,span,axis,grid){window,dimension,saved->
            picker.value=null
            manual=false
            yearToDate=false
            chosen=null
            grid=saved
            cursor=null
            from=window.from.toString()
            to=window.through.toString()
            account=window.account
            axis=dimension
            lastRun=window
        }
        Card{
            fun changeAccount(id:String?){
                account=id
                // The first posting can differ by account. Never silently retain an
                // "all history" label for a span that belonged to another account.
                if(chosen==ReportPreset.All){
                    val all=ReportPreset.All.select(book,prefs,id)
                    if(all==null) chosen=null else choose(all,ReportPreset.All)
                }
                picker.value=null
            }
            val periods=picker.value=="period"
            val accounts=picker.value=="account"
            CatalogRow(s("Periode","Period"),periodTitle,glyph=LajurGlyph.Calendar,
                modifier=Modifier.testTag("range-periods"),mode=RowMode.Disclosure(periods),
                open={picker.value=if(periods)null else "period"})
            MotionVisibility(periods,follow=true){
                CatalogGroup(picker=true){
                    Column(Modifier.selectableGroup()){
                        for(preset in ReportPreset.entries){
                            val option=remember(book,prefs.payday,account,preset){preset.select(book,prefs,account)} ?: continue
                            val visible=option.observed(book.asOf,account) ?: continue
                            val dates=s.reportDates(visible)
                            CatalogRow(name(preset),dates,mode=RowMode.Radio(chosen==preset),
                                modifier=Modifier.testTag("period-choice-"+preset.name),open={choose(option,preset)})
                        }
                        CatalogRow(ytd,mode=RowMode.Radio(yearToDate),modifier=Modifier.testTag("range-ytd"),open={
                            choose(ReportSpan(book.asOf.withDayOfYear(1),book.asOf).window(prefs.payday),year=true)
                        })
                        CatalogRow(custom,mode=RowMode.Radio(manual),modifier=Modifier.testTag("range-custom"),open={
                            if(!s.english && !manual && span!=null){
                                val format=java.time.format.DateTimeFormatter.ofPattern("dd/MM/uuuu",java.util.Locale.ROOT)
                                from=span.from.format(format)
                                to=span.through.format(format)
                            }
                            chosen=null
                            yearToDate=false
                            manual=true
                            cursor=null
                            picker.value=null
                        })
                    }
                }
            }
            if(manual){
                Label(s("Mulai tanggal","From · YYYY-MM-DD or DD/MM/YYYY"),13,true)
                Field(from,s("Contoh 01/02/2026","2026-02-01"),"range-from"){from=it}
                Label(s("Sampai dengan","Through"),13,true)
                Field(to,s("Contoh 28/02/2026","2026-02-28"),"range-to"){to=it}
            }else if(span!=null){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    @Composable fun Shift(next:Boolean){
                        val target=current?.shift(next,book.asOf)
                        PeriodStep(next,if(next)s("Periode berikutnya","Next period")else s("Periode sebelumnya","Previous period"),
                            Modifier.testTag(if(next)"range-forward" else "range-backward"),enabled=target!=null){
                            target?.let { choose(it) }
                        }
                    }
                    Shift(false)
                    val dates=s.day(span.from)+(if(span.from.year!=span.through.year)" "+span.from.year else "")+
                        " – "+s.day(span.through)+" "+span.through.year
                    Label(dates,13,true,align=TextAlign.Center,
                        modifier=Modifier.weight(1f).testTag("range-active-period").semantics{liveRegion=LiveRegionMode.Polite})
                    Shift(true)
                }
            }
            if(prefs.payday!=1)Label(s("Siklus mulai tanggal ","Cycles start on day ")+prefs.payday,13,color=s.muted)
            SheetRule()
            CatalogRow(s("Rekening","Account"),book.accounts.firstOrNull{it.id==account}?.name?:s("Semua rekening","All accounts"),
                glyph=LajurGlyph.Wallet,modifier=Modifier.testTag("range-accounts"),mode=RowMode.Disclosure(accounts),
                open={picker.value=if(accounts)null else "account"})
            MotionVisibility(accounts,follow=true){
                CatalogGroup(picker=true){
                    Column(Modifier.selectableGroup()){
                        CatalogRow(s("Semua rekening","All accounts"),mode=RowMode.Radio(account==null),modifier=Modifier.testTag("range-all"),open={changeAccount(null)})
                        for(a in book.accounts)CatalogRow(a.name,mode=RowMode.Radio(account==a.id),
                            modifier=Modifier.testTag("range-account-"+a.id),open={changeAccount(a.id)})
                    }
                }
            }
            if(focus){
                Hairline()
                Label(s("Rincian, jurnal dan ekspor","Breakdown, journal and export"),14,true)
                val options=listOf(FlowMetric.Income,FlowMetric.Expense,FlowMetric.Net)
                ChoiceSegments(listOf(s("Masuk","Income"),s("Keluar","Expenses"),s("Keduanya","Both")),
                    options.indexOf(metric),tag={"range-metric-"+options[it].name}){
                    metric=options[it]
                    if(picker.value=="account" || picker.value=="period")picker.value=null
                }
            }
            if(span==null)Label(when{
                runCatching { java.time.LocalDate.parse(reportDate(from)) }.isFailure ->
                    s("Periksa hari dan bulan pada tanggal mulai. Contoh 01/02/2026.","Check the start date. Try 2026-02-01.")
                runCatching { java.time.LocalDate.parse(reportDate(to)) }.isFailure ->
                    s("Periksa hari dan bulan pada tanggal akhir. Contoh 28/02/2026.","Check the end date. Try 2026-02-28.")
                reportDate(from)>reportDate(to) -> s("Tanggal mulai harus sama atau lebih awal dari tanggal akhir.","Start on or before the end date.")
                else -> s("Pilih tanggal sampai ","Choose dates through ")+s.day(book.asOf)+" "+book.asOf.year+"."
            },
                13,color=s.red,modifier=Modifier.testTag("range-error").semantics{liveRegion=LiveRegionMode.Polite})
            Action(s("Hitung laporan","Calculate report"),Modifier.fillMaxWidth().testTag("range-run"),true,span!=null){
                picker.value=null
                lastRun=span
            }
            val baseline=ReportSpan(month.month.atDay(1),month.points.last().date)
            if(manual || yearToDate || span!=baseline || axis!=initialAxis || metric!=initialMetric || grid!=GridOptions() || lastRun!=null){
                BareAction(s("Atur ulang ke ","Reset to ")+s.month(month.month),Modifier.fillMaxWidth().testTag("range-reset")){
                    account=null
                    lastRun=null
                    axis=initialAxis
                    metric=initialMetric
                    grid=GridOptions()
                    val preset=ReportPreset.Current.select(book,prefs,null)?.takeIf{it.observed(book.asOf,null)==baseline}
                    choose(preset?:baseline.window(prefs.payday),ReportPreset.Current.takeIf{preset!=null})
                }
            }
        }
        val request=applied ?: return@Column
        key(book,request,axis,kind){
            var output by remember{mutableStateOf<Pair<RangeReport,RangeReport?>?>(null)}
            var failed by remember{mutableStateOf(false)}
            LaunchedEffect(Unit){
                try{
                    output=withContext(Dispatchers.Default){
                        book.rangeReport(request,axis) to request.comparison(kind)?.let{book.rangeReport(it,axis)}
                    }
                }catch(_:ArithmeticException){failed=true}
            }
            val result=output
            if(result==null)Label(if(failed)s("Jumlah terlalu besar. Persempit rentang.","Total too large. Narrow the range.")
                else s("Menghitung…","Calculating…"),14,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
            else CompositionLocalProvider(LocalAnalysisSection provides picker) {
                RangeDetails(book,result.first,result.second,kind,model,grid,metric){axis=it;picker.value=null}
            }
        }
    }
}

@Composable private fun RangeDetails(book:Ledger,r:RangeReport,previous:RangeReport?,kind:ReportKind,
                                     model:LabModel,grid:GridOptions,metric:FlowMetric,select:(PivotAxis)->Unit){
    val s=style
    val span=r.span
    fun show(criteria:JournalFilter,export:Boolean=false){
        model.update{
            if(this.ledger!==book || panel!=Panel.Report || report!=kind || !sectionReady())this
            else if(export)openJournal(criteria).copy(panel=Panel.DataExportConfigure,journalExport=true,exportStatus=null)
            else openJournal(criteria)
        }
    }
    val title=when(metric){
        FlowMetric.Income->s("Pemasukan","Income")
        FlowMetric.Expense->s("Pengeluaran","Expenses")
        FlowMetric.Net->s("Arus kas bersih","Net cash flow")
    }
    val count=r.countFor(metric)
    val criteria=metric.scope(span.filter())
    val selectedAccount=span.account?.let{id->book.accounts.firstOrNull{it.id==id}?.name}
    Card(Modifier.testTag("range-result")){
        Label(selectedAccount?:s("Semua rekening","All accounts"),15,true,modifier=Modifier.semantics{heading()})
        Label(s.reportDates(span),13,color=s.muted)
        if(kind==ReportKind.NetWorth || kind==ReportKind.Trends || kind==ReportKind.Drivers){
            ValuePair(s.grossMoney(r.opening)){Label(s("Saldo awal","Opening balance"),14)}
            ValuePair(s.grossMoney(r.closing),size=17){Label(s("Saldo akhir rekening","Closing account balance"),14,true)}
            ValuePair(s.grossMoney(r.change)){Label(s("Perubahan saldo","Balance change"),14)}
            Hairline()
        }
        ValuePair(s.money(r.income),ink=s.green,size=15){Label(s("Masuk","Income"),14)}
        ValuePair(s.money(r.expense),ink=s.red,size=15){Label(s("Keluar","Expenses"),14)}
        Hairline()
        Label(s("Arus kas bersih","Net cash flow"),13)
        Label(s.money(r.net),23,true,if(s.masked || r.net==0L)s.text else if(r.net<0)s.red else s.green,Modifier.testTag("range-net"))
        if(count==0)Label(s("Tidak ada transaksi yang sesuai.","No matching entries."),14)
        else {
            Label(title+" · "+count+s(" catatan"," entries"),14,true,modifier=Modifier.testTag("range-scope"))
            Action(s("Lihat jurnal","View journal"),Modifier.fillMaxWidth().testTag("range-journal"),true){show(criteria)}
            Action(when(metric){
                FlowMetric.Income->s("Ekspor pemasukan","Export income")
                FlowMetric.Expense->s("Ekspor pengeluaran","Export expenses")
                FlowMetric.Net->s("Ekspor arus kas","Export cash flow")
            },Modifier.fillMaxWidth().testTag("range-export")){show(criteria,true)}
        }
    }
    if(previous!=null){
        Card {
            Label(s("Dibandingkan dengan ","Compared with ")+s.reportDates(previous.span),13,true,s.muted)
            ValuePair(s.money(previous.amountFor(metric))){Label(title+s(" sebelumnya"," previously"),13)}
            val change=r.amountFor(metric).toBigInteger()-previous.amountFor(metric).toBigInteger()
            ValuePair(s.grossMoney(change),size=16){Label(s("Selisih","Change"),14,true)}
            if(previous.countFor(metric)>0)BareAction(s("Rincian sebelumnya","Previous entries"),Modifier.fillMaxWidth().testTag("range-prior")){
                show(metric.scope(previous.span.filter()))
            }
        }
    }
    InsightFold("range-axes",s("Kelompokkan menurut ","Group by ")+s.dimension(r.axis)){
        for(axis in PivotAxis.entries)CatalogRow(s.dimension(axis),mode=RowMode.Radio(axis==r.axis),
            modifier=Modifier.testTag("range-axis-"+axis.name),open={select(axis)})
    }
    if(previous!=null && (r.count>0 || previous.count>0)){
        RangeComparison(book,r,previous,metric.takeIf{kind==ReportKind.CashFlow || kind==ReportKind.Spending}){show(it)}
    }
    if(count>0){
        val lines=remember(r,metric){r.rows.filter{metric==FlowMetric.Net || metric.value(it)>0}}
        var limit by remember(r,metric){mutableIntStateOf(12)}
        Label(title+" · "+s.dimension(r.axis),15,true)
        CatalogGroup{
            for((index,row) in lines.take(limit).withIndex()){
                if(index>0)SheetRule()
                val canShow=r.axis!=PivotAxis.Payment || row.key in payments
                val detail=if(metric==FlowMetric.Net)s("Masuk ","In ")+s.money(row.income)+" · "+s("Keluar ","Out ")+s.money(row.expense)else null
                CatalogRow(s.dimensionLabel(book,r.axis,row.key),detail,metric.value(row),
                    modifier=Modifier.testTag("range-row-"+index),open=if(canShow)({show(metric.scope(span.filterBy(r.axis,row.key)))})else null)
            }
        }
        if(lines.size>limit)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=12}
        InsightFold("range-months",s("Bulan dengan aktivitas","Months with activity")){
            var size by remember{mutableIntStateOf(12)}
            val months=remember(r,metric){r.months.asReversed().filter{metric==FlowMetric.Net || metric.value(it.second)>0}}
            for((period,line) in months.take(size)){
                CatalogRow(s.month(YearMonth.from(period.from)),s.reportDates(period),metric.value(line),
                    modifier=Modifier.testTag("range-month-"+line.key),open={show(metric.scope(period.filter()))})
            }
            if(months.size>size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=12}
        }
    }
    if(metric!=FlowMetric.Net)Label(s("Saldo dan riwayat lengkap","Full balance and history"),15,true)
    WindowHistory(book,span,kind){show(it)}
    if(kind==ReportKind.Pivot)GridReview(book,span,grid){show(it)}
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
    if(kind==ReportKind.Trends && r.count>0)InsightFold("trend-granularity",s("Grafik per periode","Chart by period")){
        var width by rememberReading("RangePanel.width"){mutableIntStateOf(1)}
        for((n,title) in listOf(1 to s("Bulanan","Monthly"),3 to s("Triwulanan","Quarterly"),12 to s("Tahunan","Yearly")))
            CatalogRow(title,mode=RowMode.Radio(width==n),modifier=Modifier.testTag("trend-width-"+n),open={width=n})
        val groups=remember(r,width){r.trendGroups(width)}
        val peak=groups.maxOf{maxOf(it.second.income,it.second.expense)}.toDouble()
        var size by remember(width){mutableIntStateOf(12)}
        for((window,line) in groups.asReversed().take(size)){
            Card{
                CatalogRow(s.reportDates(window),amount=line.net,modifier=Modifier.testTag("trend-group-"+window.from),open={show(window.filter())})
                for((label,value,color) in listOf(Triple(s("Masuk","In"),line.income,s.green),Triple(s("Keluar","Out"),line.expense,s.red))){
                    Label(label+" · "+s.money(value),13)
                    if(!s.masked)RatioRail(listOf(value.toDouble() to color,(peak-value) to s.field))
                }
            }
        }
        if(size<groups.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=12}
    }
    if(kind==ReportKind.CashFlow && count>0)InsightFold("cash-distribution",s("Proporsi per kelompok","Share by group")){
        for(incoming in listOf(true,false)){
            if(incoming && metric==FlowMetric.Expense || !incoming && metric==FlowMetric.Income)continue
            val parts=remember(r,incoming){r.flowParts(incoming)}
            val total=if(incoming)r.income else r.expense
            var size by remember{mutableIntStateOf(8)}
            Label((if(incoming)s("Asal","Sources")else s("Tujuan","Uses"))+" · "+s.money(total),15,true)
            for((index,part) in parts.take(size).withIndex()){
                val (line,percent)=part
                val value=if(incoming)line.income else line.expense
                CatalogRow(s.dimensionLabel(book,r.axis,line.key),if(s.masked)null else percent.toString()+"%",value,modifier=Modifier.testTag("cash-side-"+incoming+"-"+index),
                    open=if(r.axis==PivotAxis.Payment && line.key !in payments)null else ({
                        show(span.filterBy(r.axis,line.key).copy(kind=if(incoming)Kind.Income else Kind.Expense))
                    }))
                if(!s.masked)RatioRail(listOf(value.toDouble() to if(incoming)s.green else s.red,(total-value).toDouble() to s.field))
            }
            if(size<parts.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=8}
        }
    }
    if(kind==ReportKind.NetWorth || kind==ReportKind.Drivers){
        val history=kind==ReportKind.NetWorth
        InsightFold(if(history)"balance-path" else "balance-drivers",
            if(history)s("Saldo akhir bulan aktif","Active month closes")else s("Dampak tiap rekening","Change by account")){
            val trail by produceState<BalanceTrail?>(null,book,r){value=withContext(Dispatchers.Default){book.balanceTrail(r)}}
            val data=trail
            var size by remember{mutableIntStateOf(12)}
            if(data==null)Label(s("Menghitung…","Calculating…"),13)
            else if(history){
                for((day,value) in data.ends.asReversed().take(size)){
                    val start=maxOf(span.from,day.withDayOfMonth(1))
                    CatalogRow(s.day(day)+" "+day.year,s.grossMoney(value),modifier=Modifier.testTag("balance-close-"+day),open={show(JournalFilter(from=start,until=day,accountId=span.account))})
                }
                if(data.ends.size>size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=12}
            }else{
                Label(s("Termasuk saldo awal rekening baru, koreksi dan transfer.","Includes new opening balances, adjustments and transfers."),13,color=s.muted)
                for((a,delta) in data.accounts.take(size))
                    CatalogRow(a.name,s.grossMoney(delta),modifier=Modifier.testTag("driver-account-"+a.id),open={show(JournalFilter(from=span.from,until=span.through,accountId=a.id))})
                if(data.accounts.size>size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=12}
            }
        }
    }

}

@Composable private fun RangeComparison(book:Ledger,current:RangeReport,previous:RangeReport,focus:FlowMetric?,show:(JournalFilter)->Unit){
    val s=style
    InsightFold("range-compare",s("Bandingkan perubahan · ","Compare changes · ")+s.dimension(current.axis)){
        var selected by rememberReading("RangePanel.metric"){mutableStateOf(FlowMetric.Expense)}
        val metric=focus?:selected
        if(focus!=null)Label(when(metric){
            FlowMetric.Expense->s("Pengeluaran","Expenses")
            FlowMetric.Income->s("Pemasukan","Income")
            FlowMetric.Net->s("Arus kas bersih","Net cash flow")
        },14,true)
        else for(option in FlowMetric.entries){
            val label=when(option){
                FlowMetric.Expense->s("Pengeluaran","Expenses")
                FlowMetric.Income->s("Pemasukan","Income")
                FlowMetric.Net->s("Arus kas bersih","Net cash flow")
            }
            CatalogRow(label,mode=RowMode.Radio(metric==option),modifier=Modifier.testTag("range-metric-"+option.name),open={selected=option})
        }
        val changes=remember(current,previous,metric){current.changesSince(previous,metric)}
        val delta=remember(changes){changes.sumOf{it.amount}}
        Label(s("Selisih total ","Total change ")+s.grossMoney(delta),16,true,modifier=Modifier.testTag("range-change"))
        if(changes.isEmpty())Label(s("Tidak ada perubahan nominal.","No change in amount."),14)
        var limit by remember(metric){mutableIntStateOf(8)}
        for((index,diff) in changes.take(limit).withIndex()){
            Card{
                Label(s.dimensionLabel(book,current.axis,diff.key),15,true)
                Label(s("Selisih ","Change ")+s.grossMoney(diff.amount),14,true)
                for(isCurrent in listOf(false,true)){
                    val report=if(isCurrent)current else previous
                    val target=diff.criteria(report)
                    val line=if(isCurrent)diff.current else diff.earlier
                    val title=if(isCurrent)s("Terpilih","Selected")else s("Sebelumnya","Previous")
                    val suffix=if(isCurrent)"new" else "old"
                    CatalogRow(title,s.reportDates(report.span),metric.value(line),
                        modifier=Modifier.testTag("range-change-"+suffix+"-"+index),
                        open=if(target==null)null else {{show(target)}})
                }
            }
        }
        if(changes.size>limit)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=8}
    }
}
