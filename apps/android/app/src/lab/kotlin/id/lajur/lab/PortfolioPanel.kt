package id.lajur.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.util.Locale
import java.util.UUID
import kotlin.math.abs

private fun Style.portfolioKind(k:PortfolioKind)=when(k){
    PortfolioKind.Investment->invoke("Investasi","Investment");PortfolioKind.Retirement->invoke("Pensiun","Retirement")
    PortfolioKind.Savings->invoke("Tabungan","Savings");PortfolioKind.Other->invoke("Lainnya","Other")
}
private fun Style.eventKind(k:PortfolioEventKind)=when(k){
    PortfolioEventKind.Deposit->invoke("Setor dana","Deposit");PortfolioEventKind.Withdraw->invoke("Tarik dana","Withdraw")
    PortfolioEventKind.Buy->invoke("Beli","Buy");PortfolioEventKind.Sell->invoke("Jual","Sell")
    PortfolioEventKind.Dividend->invoke("Dividen","Dividend");PortfolioEventKind.Fee->invoke("Biaya","Fee")
    PortfolioEventKind.Price->invoke("Harga penilaian manual","Manual valuation price")
}
@Composable private fun PortfolioSummary(p:Portfolio,b:PortfolioBalance){
    val s=style
    Card{
        PanelHeading(LajurGlyph.Chart,p.name,s.portfolioKind(p.kind))
        val total=b.total
        if(total!=null) {
            FittedRollingMoney(total,28)
            if(total>0L) RatioRail(listOf(b.cash.toDouble() to s.blue,b.knownMarket.toDouble() to s.green))
        } else Label(b.missingPrices.toString()+s(" posisi belum memiliki harga"," positions need prices"),13,color=s.red)
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Column(Modifier.weight(1f)){Label(s("Kas","Cash"),12,color=s.blue);FittedRollingMoney(b.cash,17)}
            Column(Modifier.weight(1f)){
                Label(s("Nilai posisi","Holdings value"),12,color=s.green)
                if(total==null)Label("—",17,true) else FittedRollingMoney(b.knownMarket,17)
            }
        }
        Hairline()
        @Composable fun Result(title:String,value:Long?) {
            val ink=when { value==null || value==0L -> s.muted; value<0L -> s.red; else -> s.green }
            ValuePair(value?.let{s.money(it,true)}?:"—",ink=ink){Label(title,12,color=s.muted)}
        }
        Result(s("Laba rugi terealisasi","Realized gain"),b.realized)
        Result(s("Belum terealisasi","Unrealized gain"),b.unrealized)
    }
}
@Composable internal fun PortfolioPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val portfolio=ledger.portfolio(session.portfolioId)
    when(session.panel){
        Panel.Investments->{
            val portfolios=ledger.catalog.portfolios
            val active=remember(ledger){portfolios.filter{it.enabled}.map{it.balance(ledger.asOf)}}
            @Composable fun CreatePortfolio() {
                Action(s("Buat portofolio","Create portfolio"),Modifier.fillMaxWidth().testTag("portfolio-create"),true,portfolios.size<100) {
                    model.update{copy(panel=Panel.PortfolioEditor,portfolioId=null,portfolioError=false)}
                }
            }
            if(portfolios.isEmpty()) RevealItem(0) {
                EmptyPanel(LajurGlyph.Chart,s("Portofolio pertamamu","Your first portfolio"),
                    s("Catat setoran dan kepemilikan aset. Saldo rekening tetap terpisah.",
                      "Track deposits and holdings separately from your account balances."),
                    scene=BookScene.Holdings) { CreatePortfolio() }
            } else RevealItem(0){Card{
                PanelHeading(LajurGlyph.Chart,s("Nilai portofolio aktif","Active portfolio value"),active.size.toString()+s(" portofolio"," portfolios"))
                if(active.all{it.total!=null})FittedRollingMoney(active.sumOf{it.total?:0L},28)else Label("—",28,true)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Column(Modifier.weight(1f)){Label(s("Kas portofolio","Portfolio cash"),12,color=s.muted);FittedRollingMoney(active.sumOf{it.cash},19)}
                    Column(Modifier.weight(1f)){Label(s("Setoran bersih","Net contributions"),12,color=s.muted);FittedRollingMoney(active.sumOf{it.contributions},19)}
                }
                CreatePortfolio()
                if(active.any{it.holdings.isNotEmpty()})InsightFold("investments-exposure",s("Gabungan per simbol","Combined holdings")){
                    val positions=remember(active){active.exposures()}
                    var size by remember{mutableIntStateOf(12)}
                    for(e in positions.take(size))CatalogRow(e.symbol,e.units.toString()+s(" unit · "," units · ")+
                        (e.amount?.let{s.grossMoney(it)}?:s("Harga belum lengkap","Missing prices")))
                    if(size<positions.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=12}
                }
                Action(s("Kontribusi investasi","Investment contributions"),Modifier.fillMaxWidth().testTag("portfolio-contrib")){model.update{copy(panel=Panel.Report,report=ReportKind.Contributions)}}
            }}
            CapitalHistory(ledger,portfolios.filter{it.enabled},"all-capital")
            if(portfolios.isEmpty()) Label(s("Alat perencanaan","Planning tools"),13,true,s.muted)
            if(portfolios.isEmpty()) CatalogGroup {
                listOf(ReportKind.InvestmentCalculator,ReportKind.Fire).forEachIndexed { i,kind ->
                    if(i>0) Hairline()
                    CatalogRow(s.reportName(kind),s.reportDescription(kind),glyph=kind.glyph(),
                        modifier=Modifier.testTag("invest-plan-"+kind.name),
                        open={model.update{copy(panel=Panel.Report,report=kind)}})
                }
            }
            PanelList(Modifier.fillMaxWidth().heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){items(portfolios,key={it.id}){p->Card{
                val b=remember(p,ledger.asOf){p.balance(ledger.asOf)}
                CatalogRow(p.name,s.portfolioKind(p.kind)+" · "+(if(p.enabled)s("Aktif","Active")else s("Nonaktif","Disabled")),
                    amount=b.total,modifier=Modifier.testTag("portfolio-"+p.id),glyph=LajurGlyph.Chart,open={model.update{copy(panel=Panel.PortfolioDetail,portfolioId=p.id,portfolioError=false)}})
                if(b.missingPrices>0)Label(s("Nilai belum lengkap","Valuation incomplete"),12,color=s.muted)
            }}}
            ReturnReview(ledger,portfolios.filter{it.enabled},"returns-list")
            Label(s("Simulasi terpisah dari jurnal. Harga diisi manual dan transaksi tidak dikirim ke pasar.","Simulation portfolios are separate from ledger accounts. No live quotes or real trades."),12,color=s.muted)
        }
        Panel.PortfolioDetail->{
            val p=portfolio?:return
            val balance=remember(p,ledger.asOf){p.balance(ledger.asOf)}
            var tab by rememberReading("PortfolioPanel.tab",p.id){mutableIntStateOf(0)}
            var search by rememberReading("PortfolioPanel.search",p.id){mutableStateOf("")}
            RevealItem(0){PortfolioSummary(p,balance)}
            RevealItem(1){Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Action(s("Catat","Record"),Modifier.weight(1f).testTag("portfolio-add-event"),true,p.enabled){model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId=null,portfolioError=false)}}
                Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("portfolio-edit")){model.update{copy(panel=Panel.PortfolioEditor,portfolioError=false)}}
                IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("portfolio-delete"),ActionIntent.Destructive,true){model.update{copy(panel=Panel.PortfolioDelete,portfolioError=false)}}
            }}
            if(p.enabled && !session.freeBeta)Action(s("Impor transaksi CSV","Import CSV trades"),Modifier.fillMaxWidth().testTag("portfolio-import")){
                model.update{copy(panel=Panel.PortfolioImport,portfolioImport=PortfolioImportWizard(),importRequest=null)}
            }
            CapitalHistory(ledger,listOf(p),"book-capital")
            if(p.events.isNotEmpty())InsightFold("portfolio-income",s("Dividen dan biaya bulanan","Monthly dividends and fees")){
                val history=remember(p){p.incomeCalendar()}
                if(history.isEmpty())Label(s("Belum ada dividen atau biaya.","No dividends or fees."),14)
                var size by remember{mutableIntStateOf(12)}
                for((period,pair) in history.toList().asReversed().take(size)){
                    Card{
                        Label(s.month(period),15,true)
                        Label(s("Dividen ","Dividends ")+s.grossMoney(pair.first),14)
                        Label(s("Biaya termasuk transaksi ","Fees including trades ")+s.grossMoney(pair.second),14)
                    }
                }
                if(size<history.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=12}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf(s("Ringkasan","Summary"),s("Posisi","Holdings"),s("Aktivitas","Activity")).forEachIndexed{i,label->
                    Action(label,Modifier.weight(1f).testTag("portfolio-tab-"+i),tab==i){tab=i}
                }
            }
            if(tab==0)ReturnReview(ledger,listOf(p),"returns-detail")
            when(tab){
                0->CatalogGroup{
                    CatalogRow(s("Modal posisi","Position cost"),amount=balance.basis,glyph=LajurGlyph.Layers);SheetRule()
                    CatalogRow(s("Setoran bersih","Net contributions"),amount=balance.contributions,glyph=LajurGlyph.Transfer);SheetRule()
                    CatalogRow(s("Dividen","Dividends"),amount=balance.dividends,glyph=LajurGlyph.Chart);SheetRule()
                    CatalogRow(s("Biaya","Fees"),amount=balance.fees,glyph=LajurGlyph.Tag)
                    if(p.description.isNotBlank()){SheetRule();CatalogRow(p.description)}
                }
                1->{
                    if(balance.holdings.isNotEmpty()) Field(search,s("Cari simbol","Search symbol"),"portfolio-search"){search=it.take(30)}
                    val positions=balance.holdings.filter{it.symbol.contains(search.trim(),true)}
                    if(balance.holdings.isEmpty()) {
                        EmptyPanel(LajurGlyph.Layers,s("Belum ada posisi","No holdings"),
                            if(p.enabled)s("Pilih Catat, lalu Beli untuk menambahkan aset.","Select Record and Buy to add a holding.")
                            else s("Aktifkan portofolio untuk mencatat pembelian.","Enable this portfolio to record purchases."))
                    } else if(positions.isEmpty()) {
                        EmptyPanel(LajurGlyph.List,s("Simbol tidak ditemukan","No matching symbol"),
                            s("Coba simbol lain atau kembali ke semua posisi.","Try a different symbol or see all holdings.")) {
                            Action(s("Tampilkan semua posisi","Show all holdings"),Modifier.fillMaxWidth().testTag("portfolio-clear")){search=""}
                        }
                    }
                    PanelList(Modifier.fillMaxWidth().heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){items(positions,key={it.symbol}){h->Card{
                        ValuePair(h.market?.let{s.money(it)}?:"—",size=16) {
                            PanelHeading(LajurGlyph.Chart,h.symbol,h.units.toString()+s(" unit"," units"))
                        }
                        Hairline()
                        ValuePair(s.money(h.basis)){Label(s("Modal posisi","Cost basis"),13,color=s.muted)}
                        if(h.price==null)Label(s("Isi harga per unit untuk menghitung nilai posisi.","Add a unit price to value this holding."),12,color=s.muted)
                        else ValuePair(s.money(h.price)){Label(s("Harga per unit","Unit price"),13,color=s.muted)}
                        if(p.enabled)Action(s("Perbarui harga","Update price"),Modifier.fillMaxWidth().testTag("portfolio-mark-"+h.symbol)){
                            // Start an explicit price entry, no market quote inferred.
                            model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId="mark:"+h.symbol,portfolioError=false)}
                        }
                    }}}
                }
                else->{
                    if(p.events.isEmpty()) EmptyPanel(LajurGlyph.Activity,s("Belum ada aktivitas","No activity yet"),
                        if(p.enabled)s("Mulai dengan Catat, lalu pilih Setor dana.","Choose Record, then Deposit to get started.")
                        else s("Portofolio nonaktif. Riwayat yang sudah ada tetap tersedia.","This portfolio is disabled. Existing history remains available."))
                    val recent=remember(p){p.events.sortedByDescending{it.date}}
                    PanelList(Modifier.fillMaxWidth().heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){items(recent,key={it.id}){event->Card{
                        CatalogRow(s.eventKind(event.kind)+(if(event.symbol.isNotBlank())" · "+event.symbol else ""),
                            listOf(s.day(event.date),event.note).filter{it.isNotBlank()}.joinToString(" · "),
                            event.amount.takeIf{it>0}?:event.price.takeIf{it>0},glyph=when(event.kind){
                                PortfolioEventKind.Buy,PortfolioEventKind.Sell -> LajurGlyph.Transfer
                                PortfolioEventKind.Price -> LajurGlyph.Tag
                                else -> LajurGlyph.Wallet
                            })
                        if(event.units>0)Label(event.units.toString()+s(" unit · harga "," units · price ")+s.money(event.price)+" · "+s("biaya ","fees ")+s.money(event.fee),12,color=s.muted)
                        if(p.enabled)Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("portfolio-event-edit-"+event.id)){model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId=event.id,portfolioError=false)}}
                            IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("portfolio-event-delete-"+event.id),ActionIntent.Destructive,true){model.update{copy(panel=Panel.PortfolioEventDelete,portfolioEventId=event.id,portfolioError=false)}}
                        }
                    }}}
                }
            }
            Label(s("Harga mengikuti catatan manualmu.","Valuation prices are user-entered, not market quotes."),12,color=s.muted)
        }
        Panel.PortfolioEditor->{
            val id=remember(portfolio?.id){portfolio?.id?:UUID.randomUUID().toString()}
            var draft by remember(id){mutableStateOf(portfolio?:Portfolio(id,""))}
            FormWithPinnedAction({
                PanelHeading(LajurGlyph.Layers,s("Identitas portofolio","Portfolio details"),s.portfolioKind(draft.kind))
                Field(draft.name,s("Nama portofolio","Portfolio name"),"portfolio-name"){draft=draft.copy(name=it.take(100))}
                Label(s("Jenis","Type"),14,true)
                CatalogGroup{PortfolioKind.entries.forEachIndexed{i,k->
                    if(i>0)SheetRule()
                    CatalogRow(s.portfolioKind(k),selected=k==draft.kind,modifier=Modifier.testTag("portfolio-type-"+k.name),open={draft=draft.copy(kind=k)})
                }}
                Field(draft.description,s("Deskripsi (opsional)","Description (optional)"),"portfolio-description"){draft=draft.copy(description=it.take(500))}
                Label(s("Portofolio nonaktif tidak masuk total aktif dan tidak menerima catatan baru.",
                    "Inactive portfolios are excluded from active totals and cannot accept new records."),12,color=s.muted)
                Row(verticalAlignment=Alignment.CenterVertically){Label(s("Aktif","Active"),14,true,modifier=Modifier.weight(1f));SmallToggle(draft.enabled,!session.saving,"portfolio-enabled"){draft=draft.copy(enabled=!draft.enabled)}}
            },{
                if(session.portfolioError)Label(s("Nama sudah ada atau masukan tidak valid.","Name already exists or input is invalid."),13,color=s.red)
                Action(s("Simpan portofolio","Save portfolio"),Modifier.fillMaxWidth().testTag("portfolio-save"),true,!session.saving&&draft.name.isNotBlank()){
                    val saved=draft;model.changePortfolio({savePortfolio(saved)},Panel.PortfolioDetail,id)
                }
            })
        }
        Panel.PortfolioDelete->{
            val p=portfolio?:return
            Confirmation(s("Hapus portofolio?","Delete portfolio?"),s("Semua catatan simulasi pada portofolio ini dihapus. Rekening jurnal tidak berubah.","All simulated records in this portfolio are removed. Ledger accounts stay unchanged."),
                s("Batal","Cancel"),s("Hapus","Delete"),"portfolio-delete-confirm",!session.saving,session.portfolioError,{model.update{back()}},
                subject=p.name+" · "+p.events.size+s(" catatan"," records")){model.changePortfolio({deletePortfolio(p.id)},Panel.Investments,null)}
        }
        Panel.PortfolioEventEditor->{
            val p=portfolio?:return
            val old=p.events.firstOrNull{it.id==session.portfolioEventId}
            val mark=session.portfolioEventId?.takeIf{it.startsWith("mark:")}?.removePrefix("mark:")
            val id=remember(p.id,old?.id,mark){old?.id?:UUID.randomUUID().toString()}
            var kind by remember(id){mutableStateOf(old?.kind?:if(mark!=null)PortfolioEventKind.Price else PortfolioEventKind.Deposit)}
            var date by remember(id){mutableStateOf((old?.date?:ledger.asOf).toString())}
            var amount by remember(id){mutableStateOf(old?.amount?.takeIf{it>0}?.toString().orEmpty())}
            var symbol by remember(id){mutableStateOf(old?.symbol?:mark.orEmpty())}
            var units by remember(id){mutableStateOf(old?.units?.takeIf{it>0}?.toString().orEmpty())}
            var price by remember(id){mutableStateOf(old?.price?.takeIf{it>0}?.toString().orEmpty())}
            var fee by remember(id){mutableStateOf(old?.fee?.toString()?:"0")}
            var note by remember(id){mutableStateOf(old?.note.orEmpty())}
            var expanded by remember(id){mutableStateOf(false)}
            androidx.activity.compose.BackHandler(expanded){expanded=false}
            val trade=kind in setOf(PortfolioEventKind.Buy,PortfolioEventKind.Sell)
            val marked=kind==PortfolioEventKind.Price
            val parsed=runCatching{LocalDate.parse(date)}.getOrNull()
            val event=parsed?.let{PortfolioEvent(id,kind,it,if(!trade&&!marked)amount.toLongOrNull()?:0 else 0,
                if(trade||marked)symbol.trim().uppercase(Locale.ROOT)else "",if(trade)units.toLongOrNull()?:0 else 0,
                if(trade||marked)price.toLongOrNull()?:0 else 0,if(trade)fee.toLongOrNull()?:0 else 0,note)}
            val valid = event != null && parsed!! <= ledger.asOf && when {
                trade -> symbol.isNotBlank() && units.wholeInput(10) && units.toLong() in 1L..1_000_000_000L &&
                    price.wholeInput() && price.toLong() > 0L && (fee.isEmpty() || fee.wholeInput())
                marked -> symbol.isNotBlank() && price.wholeInput() && price.toLong() > 0L
                else -> amount.wholeInput() && amount.toLong() > 0L
            }
            FormWithPinnedAction({
                PanelHeading(LajurGlyph.Wallet,p.name,s("Kas saat ini · ","Current cash · ")+s.money(remember(p,ledger.asOf){p.balance(ledger.asOf).cash}))
                DetailChoice(s("Jenis transaksi","Record type"),s.eventKind(kind),Modifier.testTag("portfolio-event-kind"),icon=LajurGlyph.Activity,expanded=expanded){expanded=!expanded}
                if(expanded)CatalogGroup(picker=true){PortfolioEventKind.entries.forEachIndexed{i,k->
                    if(i>0)SheetRule()
                    CatalogRow(s.eventKind(k),selected=k==kind,modifier=Modifier.testTag("portfolio-kind-"+k.name),open={kind=k;expanded=false})
                }}
                Label(s("Tanggal (TTTT-BB-HH)","Date (YYYY-MM-DD)"),13,true)
                if(parsed==null) Label(s("Periksa format tanggal.","Check the date format."),12,color=s.red)
                Field(date,ledger.asOf.toString(),"portfolio-event-date"){date=it.take(10)}
                if(trade||marked){
                    Label(s("Simbol manual","Manual symbol"),13,true)
                    Field(symbol,"BBCA","portfolio-event-symbol"){symbol=it.take(30)}
                    if(trade){
                        Label(s("Jumlah unit bulat","Whole units"),13,true)
                        Field(units,s("Unit","Units"),"portfolio-event-units"){units=it}
                    }
                    Label(s("Harga per unit (IDR)","Unit price (IDR)"),13,true)
                    Field(price,"IDR","portfolio-event-price",true,18){price=it}
                    if(trade){
                        Label(s("Biaya (IDR)","Fee (IDR)"),13,true)
                        Field(fee,"IDR","portfolio-event-fee",true,18){fee=it}
                    }
                }else{
                    Label(s("Nominal (IDR)","Amount (IDR)"),13,true)
                    Field(amount,"IDR","portfolio-event-amount",true,18){amount=it}
                }
                Field(note,s("Catatan","Note"),"portfolio-event-note"){note=it.take(500)}
                Label(s("Saldo kas dan unit diperiksa ulang pada seluruh urutan transaksi sebelum disimpan.","Cash and units are rechecked across the entire transaction timeline before saving."),12,color=s.muted)
            },{
                if(session.portfolioError)Label(s("Saldo atau unit tidak cukup, tanggal/nominal tidak valid, atau urutan transaksi tidak konsisten.","Insufficient cash or holdings, invalid date/amount, or inconsistent timeline."),13,color=s.red)
                Action(s("Simpan catatan","Save record"),Modifier.fillMaxWidth().testTag("portfolio-event-save"),true,valid&&!session.saving){
                    event?.let{e->model.changePortfolio({savePortfolioEvent(p.id,e)},Panel.PortfolioDetail,p.id)}
                }
            })
        }
        Panel.PortfolioEventDelete->{
            val p=portfolio?:return
            val event=p.events.firstOrNull{it.id==session.portfolioEventId}?:return
            Confirmation(s("Hapus catatan investasi?","Delete investment record?"),s("Penghapusan diblokir jika membuat saldo kas atau jumlah unit menjadi negatif.","Deletion is blocked if cash or units would become negative."),
                s("Batal","Cancel"),s("Hapus","Delete"),"portfolio-event-delete-confirm",!session.saving,session.portfolioError,{model.update{back()}},
                subject=listOfNotNull(p.name,s.eventKind(event.kind),s.day(event.date)+" "+event.date.year,
                    event.symbol.ifBlank{null},event.amount.takeIf{it>0}?.let{s.money(it)}
                        ?:event.price.takeIf{it>0}?.let{s.money(it)+s(" per unit"," per unit")}).joinToString(" · ")){model.changePortfolio({removePortfolioEvent(p.id,event.id)},Panel.PortfolioDetail,p.id)}
        }
        else->Unit
    }
}
@Composable internal fun ContributionsPanel(ledger:Ledger,model:LabModel){
    val s=style
    var months by rememberReading("PortfolioPanel.months"){mutableIntStateOf(12)}
    var ids by rememberReading("PortfolioPanel.ids"){mutableStateOf(emptySet<String>())}
    val portfolios=ledger.catalog.portfolios.filter{it.enabled}
    if(portfolios.isEmpty()){
        EmptyPanel(LajurGlyph.Chart,if(ledger.catalog.portfolios.isEmpty())s("Belum ada portofolio","No portfolios yet")
            else s("Belum ada portofolio aktif","No active portfolios"),
            s("Tambahkan atau aktifkan portofolio untuk melihat setoran dan penarikan.",
                "Add or enable a portfolio to review deposits and withdrawals.")) {
            Action(s("Buka investasi","Open investments"),Modifier.fillMaxWidth().testTag("contrib-investments"),true){model.update{copy(panel=Panel.Investments)}}
        };return
    }
    var quarters by rememberReading("PortfolioPanel.quarters"){ mutableStateOf(false) }
    val report=remember(ledger,ids,months,quarters){ledger.capitalReport(ids,months,quarters)}
    val series=report.periods.map{it.from to it.net}
    RevealItem(1){Card{
        PanelHeading(LajurGlyph.Transfer,s("Setoran bersih","Net contributions"),s.month(series.first().first)+" – "+s.month(report.periods.last().through))
        FittedRollingMoney(report.net,28)
        if(report.net==0L)Label(s("Setoran dan penarikan bersih nol untuk periode ini.","Net deposits and withdrawals are zero for this period."),12,color=s.muted)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(3,6,12).forEach{n->Action(n.toString()+s(" bln"," mo"),Modifier.weight(1f).testTag("capital-span-"+n),months==n){months=n}}}
        InsightFold("capital-period",s("Pilih jumlah bulan","Set months")){
            Action(s("Sejak awal tahun","Year to date"),Modifier.fillMaxWidth().testTag("capital-ytd")){months=ledger.asOf.monthValue}
            for(n in 1..12)CatalogRow(n.toString()+s(" bulan"," months"),selected=months==n,modifier=Modifier.testTag("capital-window-"+n),open={months=n})
        }
        Label(s("Portofolio","Portfolios"),13,true)
        CatalogGroup{portfolios.forEachIndexed{i,p->
            if(i>0)SheetRule()
            CatalogRow(p.name,selected=ids.isEmpty()||p.id in ids,multiple=true,open={
                val current=if(ids.isEmpty())portfolios.map{it.id}.toSet()else ids
                val change=if(p.id in current)current-p.id else current+p.id
                if(change.isNotEmpty())ids=change
            })
        }}
        Label(s("Setoran dikurangi penarikan. Transaksi aset, dividen dan biaya tidak dihitung.","Deposits less withdrawals; trades, dividends and fees are not external contributions."),12,color=s.muted)
    }}
    RevealItem(2){Card{
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Action(s("Bulanan","Monthly"),Modifier.weight(1f).testTag("capital-monthly"),!quarters){quarters=false}
            Action(s("Triwulan","Quarterly"),Modifier.weight(1f).testTag("capital-quarterly"),quarters){quarters=true}
        }
        val max=series.maxOfOrNull{abs(it.second)}?.coerceAtLeast(1L)?:1L
        val reveal=rememberReveal(series,Motion.SeriesDuration)
        Canvas(Modifier.fillMaxWidth().height(112.dp).testTag("contrib-chart")){
            val step=size.width/series.size
            val mid=when {
                series.all{it.second>=0} -> size.height*.95f
                series.all{it.second<=0} -> size.height*.05f
                else -> size.height/2
            }
            drawLine(s.muted,Offset(0f,mid),Offset(size.width,mid),1.dp.toPx())
            series.forEachIndexed{i,(_,v)->
                val h=(abs(v).toDouble()/max*(if(v>=0)mid else size.height-mid)).toFloat()*Motion.smooth(reveal.value)
                val w=minOf(26.dp.toPx(),step*.64f)
                if(h>0f) drawRoundRect(if(v>=0)s.blue else s.red,Offset((i+.5f)*step-w/2,if(v>=0)mid-h else mid),
                    Size(w,h),androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Label(s.month(series.first().first),12,color=s.muted)
            if(series.size>1) Label(s.month(report.periods.last().through),12,color=s.muted)
        }
        Label(if(quarters)s("Rata-rata per triwulan termasuk periode parsial","Average per quarter including partial periods") else s("Rata-rata per bulan","Average per month"),12,color=s.muted)
        FittedRollingMoney(series.sumOf{it.second}/series.size,21)
    }}
    CapitalBreakdown(report,portfolios)
    CapitalHistory(ledger,portfolios.filter{ids.isEmpty() || it.id in ids},"selected-capital")
    CapitalWindow(ledger,portfolios.filter{ids.isEmpty() || it.id in ids},months)
}
