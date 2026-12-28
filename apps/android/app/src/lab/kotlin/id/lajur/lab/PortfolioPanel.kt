package id.lajur.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.selection.selectableGroup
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
    PortfolioEventKind.Price->invoke("Harga terbaru","Manual valuation price")
}
@Composable private fun PortfolioSummary(p:Portfolio,b:PortfolioBalance){
    val s=style
    Card{
        PanelHeading(LajurGlyph.Chart,p.name,s.portfolioKind(p.kind))
        val total=b.total
        if(total!=null) {
            FittedRollingMoney(total,28)
            if(total>0L && !s.masked) RatioRail(listOf(b.cash.toDouble() to s.blue,b.knownMarket.toDouble() to s.green))
        } else Label(b.missingPrices.toString()+s(" posisi belum memiliki harga"," positions need prices"),13,color=s.red)
        AdaptiveMoneyPair(s("Kas","Cash"),s.money(b.cash),s("Nilai aset","Holdings value"),
            if(total==null)"—" else s.money(b.knownMarket)){
            Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Column(Modifier.weight(1f)){Label(s("Kas","Cash"),12,color=s.blue);FittedRollingMoney(b.cash,17)}
                Column(Modifier.weight(1f)){
                    Label(s("Nilai aset","Holdings value"),12,color=s.green)
                    if(total==null)Label("—",17,true) else FittedRollingMoney(b.knownMarket,17)
                }
            }
        }
        Hairline()
        @Composable fun Result(title:String,value:Long?) {
            val ink=when { s.masked || value==null || value==0L -> s.muted; value<0L -> s.red; else -> s.green }
            ValuePair(value?.let{s.money(it,true)}?:"—",ink=ink){Label(title,12,color=s.muted)}
        }
        Result(s("Laba rugi penjualan","Realized gain"),b.realized)
        Result(s("Selisih aset saat ini","Unrealized gain"),b.unrealized)
        val oldest=b.holdings.mapNotNull{it.priceDate}.minOrNull()
        if(oldest!=null)Label(s("Harga manual tertua · ","Oldest manual price · ")+s.day(oldest)+" "+oldest.year,12,color=s.muted)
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
            } else {
                Card{
                    Label(s("Nilai portofolio aktif","Active portfolio value"),14,true,s.muted)
                    val priced=active.all{it.total!=null}
                    val cash=active.sumOf{it.cash}
                    val market=active.sumOf{it.knownMarket}
                    if(priced){
                        FittedRollingMoney(active.sumOf{it.total?:0L},29)
                        if(cash+market>0 && !s.masked)RatioRail(listOf(market.toDouble() to s.green,cash.toDouble() to s.blue))
                    }else Label(s("Ada harga yang belum diisi","Some prices are missing"),16,true,s.red)
                    ValuePair(s.money(market)){Label(s("Nilai aset tercatat","Priced assets"),13,true,s.green)}
                    ValuePair(s.money(cash)){Label(s("Kas tersedia","Available cash"),13,true,s.blue)}
                    ValuePair(s.money(active.sumOf{it.contributions})){Label(s("Setoran bersih","Net deposits"),13,color=s.muted)}
                }
                Label(s("Portofolio saya","My portfolios"),16,true)
                var shown by remember{mutableIntStateOf(6)}
                CatalogGroup{
                    portfolios.take(shown).forEachIndexed{i,p->
                        if(i>0)SheetRule()
                        val b=remember(p,ledger.asOf){p.balance(ledger.asOf)}
                        val info=when{
                            !p.enabled->s("Nonaktif","Inactive")
                            b.missingPrices>0->s("Harga belum lengkap","Missing prices")
                            b.holdings.isEmpty()->s("Kas saja","Cash only")
                            else->b.holdings.size.toString()+s(" aset"," holdings")
                        }
                        CatalogRow(p.name,s.portfolioKind(p.kind)+" · "+info,amount=b.total,
                            modifier=Modifier.testTag("portfolio-"+p.id),glyph=LajurGlyph.Chart,
                            open={model.update{copy(panel=Panel.PortfolioDetail,portfolioId=p.id,portfolioError=false)}})
                    }
                }
                if(portfolios.size>shown)BareAction(s("Lihat portofolio lainnya","Show more portfolios"),Modifier.fillMaxWidth()){shown+=6}
                CreatePortfolio()
            }
            Label(s("Perencanaan","Planning"),16,true)
            CatalogGroup {
                listOf(ReportKind.InvestmentCalculator,ReportKind.Fire,ReportKind.Contributions).forEachIndexed { i,kind ->
                    if(i>0) SheetRule()
                    CatalogRow(s.reportName(kind),s.reportDescription(kind),glyph=kind.glyph(),
                        modifier=Modifier.testTag(if(kind==ReportKind.Contributions)"portfolio-contrib" else "invest-plan-"+kind.name),
                        open={model.update{copy(panel=Panel.Report,report=kind)}})
                }
            }
            if(active.isNotEmpty()){
                Label(s("Rincian investasi","Investment details"),16,true)
                val report=rememberFormPicker("investments.details")
                CompositionLocalProvider(LocalAnalysisSection provides report){
                    if(active.any{it.holdings.isNotEmpty()})InsightFold("investments-exposure",s("Jumlah aset per kode","Combined holdings")){
                    val positions=remember(active){active.exposures()}
                    var size by remember{mutableIntStateOf(12)}
                    for(e in positions.take(size))CatalogRow(e.symbol,e.units.toString()+s(" unit · "," units · ")+
                        (e.amount?.let{s.grossMoney(it)}?:s("Harga belum lengkap","Missing prices")))
                    if(size<positions.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){size+=12}
                }
                    CapitalHistory(ledger,portfolios.filter{it.enabled},"all-capital")
                    ReturnReview(ledger,portfolios.filter{it.enabled},"returns-list")
                }
            }
            Label(s("Harga diisi manual. Catatan portofolio tidak mengubah saldo rekening.",
                "Prices are entered manually. Portfolio records do not change account balances."),13,color=s.muted)
        }
        Panel.PortfolioDetail->{
            val p=portfolio?:return
            val balance=remember(p,ledger.asOf){p.balance(ledger.asOf)}
            val origin=session.holdingAction?.takeIf{it.portfolioId==p.id}
            var tab by rememberReading("PortfolioPanel.tab",p.id){mutableIntStateOf(if(origin==null)0 else 1)}
            var search by rememberReading("PortfolioPanel.search",p.id){mutableStateOf("")}
            var detail by rememberReading("PortfolioPanel.event",p.id){mutableStateOf<String?>(null)}
            var symbol by rememberReading("PortfolioPanel.symbol",p.id){mutableStateOf(origin?.symbol)}
            if(origin!=null)LaunchedEffect(origin){
                model.update{if(holdingAction==origin && panel==Panel.PortfolioDetail)copy(holdingAction=null)else this}
            }
            val asset=balance.holdings.firstOrNull{it.symbol==symbol}
            val event=p.events.firstOrNull{it.id==detail}
            if(asset!=null && tab==1 && event==null){
                androidx.activity.compose.BackHandler{symbol=null}
                DetailHeading(s("Rincian aset","Holding details"),"asset-back"){symbol=null}
                val activity=remember(p,asset.symbol,ledger.asOf){p.positionHistory(asset.symbol,ledger.asOf)}
                val history=remember(activity){activity.filter{it.kind==PortfolioEventKind.Price}.associateBy{it.date}.values.toList()}
                val trades=remember(activity){activity.filter{it.kind!=PortfolioEventKind.Price}.asReversed()}
                fun record(kind:PortfolioEventKind){
                    model.update{if(this.ledger!==ledger || panel!=Panel.PortfolioDetail || portfolioId!=p.id || saving)this
                        else copy(panel=Panel.PortfolioEventEditor,portfolioEventId=null,portfolioError=false,
                            holdingAction=HoldingAction(p.id,asset.symbol,kind))}
                }
                Card{
                    Label(asset.symbol,20,true,modifier=Modifier.testTag("holding-symbol-"+asset.symbol))
                    Label(asset.units.toString()+s(" unit"," units")+" · "+p.name,13,color=s.muted,
                        modifier=Modifier.testTag("holding-units-"+asset.symbol))
                    if(asset.market==null)Label(s("Belum ada harga untuk posisi ini. Harga beli hanya dipakai untuk modal.",
                        "No price for this position. Purchase prices only determine cost."),14,modifier=Modifier.testTag("holding-unpriced"))
                    else FittedRollingMoney(requireNotNull(asset.market),28)
                    SheetRule()
                    asset.priceDate?.let{day->
                        Label(s("Harga manual · ","Manual price · ")+s.day(day)+" "+day.year,13,true,s.muted,
                            modifier=Modifier.testTag("holding-price-date"))
                    }
                    asset.price?.let{ValuePair(s.money(it)){Label(s("Harga per unit","Unit price"),13,color=s.muted)}}
                    ValuePair(s.money(asset.basis)){Label(s("Modal tersisa termasuk biaya","Remaining cost incl. fees"),13,color=s.muted)}
                    asset.market?.let{v->
                        ValuePair(s.money(v-asset.basis,true),ink=if(s.masked || v==asset.basis)s.muted else if(v>asset.basis)s.green else s.red){
                            Label(s("Untung atau rugi saat ini","Unrealized gain or loss"),13)
                        }
                    }
                }
                if(p.enabled && !s.masked){
                    Action(if(asset.price==null)s("Isi harga","Add price")else s("Perbarui harga","Update price"),
                        Modifier.fillMaxWidth().testTag("portfolio-mark-"+asset.symbol),true){record(PortfolioEventKind.Price)}
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        for(kind in listOf(PortfolioEventKind.Buy,PortfolioEventKind.Sell)){
                            Action(s.eventKind(kind),Modifier.weight(1f).testTag("holding-"+kind.name)){record(kind)}
                        }
                    }
                }
                Label(s("Hanya catatan portofolio. Tidak ada pesanan ke bursa atau perubahan rekening.",
                    "Portfolio records only. No market orders or account changes."),13,color=s.muted)
                if(history.isNotEmpty())Card{
                    Label(s("Riwayat harga per unit","Price per unit history"),16,true)
                    if(history.size>1 && !s.masked){
                        val samples=remember(history,s.english){
                            val first=history.first().date.toEpochDay()
                            val span=(history.last().date.toEpochDay()-first).toFloat()
                            history.map{ProjectionSample((it.date.toEpochDay()-first)/span,it.price,s.day(it.date)+" "+it.date.year)}
                        }
                        ProjectionChart(samples,samples.lastIndex,"asset-chart",fitRange=true)
                    }
                    if(s.masked)Label(s("Nominal disembunyikan","Amounts hidden"),13,color=s.muted)
                    else if(history.size==1)Label(s("Baru satu harga tercatat.","One price recorded so far."),13,color=s.muted)
                }
                Label(s("Pembelian dan penjualan posisi ini","Trades for this position"),15,true)
                var shown by remember(asset.symbol){mutableIntStateOf(6)}
                CatalogGroup{
                    trades.take(shown).forEachIndexed{i,e->
                        if(i>0)SheetRule()
                        val paid=if(e.kind==PortfolioEventKind.Buy)-(e.units*e.price+e.fee) else e.units*e.price-e.fee
                        CatalogRow(s.eventKind(e.kind)+" · "+e.units+s(" unit"," units"),
                            s.day(e.date)+" "+e.date.year+" · "+(if(e.sourceRef==null)s("Manual","Manual")else s("Impor CSV","CSV import")),
                            paid,modifier=Modifier.testTag("holding-trade-"+e.id),open={detail=e.id})
                    }
                }
                if(shown<trades.size)BareAction(s("Lihat lainnya","Show more"),Modifier.fillMaxWidth()){shown+=6}
                return
            }
            if(event!=null && (tab==2 || tab==1)){
                androidx.activity.compose.BackHandler{detail=null}
                DetailHeading(s("Rincian aktivitas","Activity details"),"portfolio-event-back"){detail=null}
                Card{
                    PanelHeading(LajurGlyph.Activity,s.eventKind(event.kind),p.name+" · "+s.day(event.date)+" "+event.date.year)
                    if(event.symbol.isNotBlank())Label(event.symbol,18,true)
                    if(event.units>0)ValuePair(event.units.toString()){Label(s("Jumlah unit","Units"),14)}
                    if(event.price>0)ValuePair(s.money(event.price)){Label(s("Harga per unit","Price per unit"),14)}
                    if(event.units>0)ValuePair(s.money(event.units*event.price)){Label(s("Nilai sebelum biaya","Value before fees"),14)}
                    if(event.fee>0)ValuePair(s.money(event.fee)){Label(s("Biaya","Fee"),14)}
                    if(event.units>0){
                        val buy=event.kind==PortfolioEventKind.Buy
                        val delta=if(buy)-(event.units*event.price+event.fee)else event.units*event.price-event.fee
                        ValuePair(s.money(delta,true)){Label(s("Perubahan kas portofolio","Portfolio cash change"),14,true)}
                        Label(if(event.sourceRef==null)s("Dicatat manual","Manually recorded")else s("Berasal dari impor CSV","From CSV import"),13,color=s.muted)
                    }
                    if(event.amount>0)ValuePair(s.money(event.amount)){Label(s("Nominal","Amount"),14)}
                    if(event.note.isNotBlank())Label(event.note,14,color=s.muted)
                }
                if(p.enabled){
                    Action(s("Ubah aktivitas","Edit activity"),Modifier.fillMaxWidth().testTag("portfolio-event-edit-"+event.id),true){
                        model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId=event.id,portfolioError=false)}
                    }
                    IntentAction(s("Hapus aktivitas","Delete activity"),Modifier.fillMaxWidth().testTag("portfolio-event-delete-"+event.id),ActionIntent.Destructive,true){
                        model.update{copy(panel=Panel.PortfolioEventDelete,portfolioEventId=event.id,portfolioError=false)}
                    }
                }
                return
            }
            PortfolioSummary(p,balance)
            if(p.enabled)Action(s("Catat aktivitas","Record activity"),Modifier.fillMaxWidth().testTag("portfolio-add-event"),true){
                model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId=null,portfolioError=false)}
            }
            ChoiceSegments(listOf(s("Ringkasan","Summary"),s("Aset","Holdings"),s("Aktivitas","Activity")),
                tab,tag={"portfolio-tab-$it"},role=androidx.compose.ui.semantics.Role.Tab){tab=it}
            when(tab){
                0->CatalogGroup{
                    CatalogRow(s("Modal pembelian","Position cost"),amount=balance.basis,glyph=LajurGlyph.Layers);SheetRule()
                    CatalogRow(s("Setoran bersih","Net contributions"),amount=balance.contributions,glyph=LajurGlyph.Transfer);SheetRule()
                    CatalogRow(s("Dividen","Dividends"),amount=balance.dividends,glyph=LajurGlyph.Chart);SheetRule()
                    CatalogRow(s("Biaya","Fees"),amount=balance.fees,glyph=LajurGlyph.Tag)
                    if(p.description.isNotBlank()){SheetRule();CatalogRow(p.description)}
                }
                1->{
                    if(balance.holdings.isNotEmpty()) SearchEntry(search,s("Cari simbol","Search symbol"),"portfolio-search"){search=it.take(30)}
                    val positions=balance.holdings.filter{it.symbol.contains(search.trim(),true)}
                    if(balance.holdings.isEmpty()) {
                        EmptyPanel(LajurGlyph.Layers,s("Belum ada posisi","No holdings"),
                            if(p.enabled)s("Pilih Catat aktivitas, lalu Beli untuk menambahkan aset.","Select Record and Buy to add a holding.")
                            else s("Aktifkan portofolio untuk mencatat pembelian.","Enable this portfolio to record purchases."))
                    } else if(positions.isEmpty()) {
                        EmptyPanel(LajurGlyph.List,s("Simbol tidak ditemukan","No matching symbol"),
                            s("Coba simbol lain atau kembali ke semua posisi.","Try a different symbol or see all holdings.")) {
                            Action(s("Tampilkan semua posisi","Show all holdings"),Modifier.fillMaxWidth().testTag("portfolio-clear")){search=""}
                        }
                    }
                    var count by remember(search){mutableIntStateOf(8)}
                    if(positions.isNotEmpty())CatalogGroup{
                        positions.take(count).forEachIndexed{i,h->
                            if(i>0)SheetRule()
                            CatalogRow(h.symbol,h.units.toString()+s(" unit"," units")+
                                (h.priceDate?.let{s(" · Manual "," · Manual ")+s.day(it)+" "+it.year}?:s(" · Harga belum diisi"," · Price missing")),
                                h.market,modifier=Modifier.testTag("asset-"+h.symbol),glyph=LajurGlyph.Chart,open={symbol=h.symbol})
                        }
                    }
                    if(count<positions.size)BareAction(s("Lihat aset lainnya","Show more assets"),Modifier.fillMaxWidth()){count+=8}
                }
                else->{
                    if(p.events.isEmpty()) EmptyPanel(LajurGlyph.Activity,s("Belum ada aktivitas","No activity yet"),
                        if(p.enabled)s("Mulai dengan Catat aktivitas, lalu pilih Setor dana.","Choose Record, then Deposit to get started.")
                        else s("Portofolio nonaktif. Riwayat yang sudah ada tetap tersedia.","This portfolio is disabled. Existing history remains available."))
                    val recent=remember(p){p.events.sortedByDescending{it.date}}
                    var shown by remember(p.id){mutableIntStateOf(12)}
                    if(recent.isNotEmpty())CatalogGroup{
                        recent.take(shown).forEachIndexed{i,row->
                            if(i>0)SheetRule()
                            val value=when(row.kind){
                                PortfolioEventKind.Buy->-(row.units*row.price+row.fee)
                                PortfolioEventKind.Sell->row.units*row.price-row.fee
                                PortfolioEventKind.Withdraw,PortfolioEventKind.Fee->-row.amount
                                PortfolioEventKind.Price->row.price
                                else->row.amount
                            }
                            CatalogRow(s.eventKind(row.kind)+(if(row.symbol.isNotBlank())" · "+row.symbol else ""),
                                s.day(row.date)+" "+row.date.year+when{
                                    row.units>0 -> " · "+row.units+s(" unit"," units")
                                    row.kind==PortfolioEventKind.Price -> s(" · per unit"," · per unit")
                                    else -> ""
                                },amount=value,modifier=Modifier.testTag("portfolio-event-"+row.id),open={detail=row.id})
                        }
                    }
                    if(shown<recent.size)BareAction(s("Lihat aktivitas lainnya","Show more activity"),Modifier.fillMaxWidth()){shown+=12}
                }
            }
            if(tab==0){
                val report=rememberFormPicker("portfolio.report")
                CompositionLocalProvider(LocalAnalysisSection provides report){
                    ReturnReview(ledger,listOf(p),"returns-detail")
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
                }
            }
            if(tab!=0)return
            Label(s("Kelola portofolio","Manage portfolio"),15,true)
            CatalogGroup{
                CatalogRow(s("Ubah portofolio","Edit portfolio"),modifier=Modifier.testTag("portfolio-edit"),
                    open={model.update{copy(panel=Panel.PortfolioEditor,portfolioError=false)}})
                if(p.enabled && !session.freeBeta){
                    SheetRule()
                    CatalogRow(s("Impor transaksi CSV","Import CSV trades"),modifier=Modifier.testTag("portfolio-import"),open={
                        model.update{copy(panel=Panel.PortfolioImport,portfolioImport=PortfolioImportWizard(),importRequest=null)}
                    })
                }
            }
            IntentAction(s("Hapus portofolio","Delete portfolio"),Modifier.fillMaxWidth().testTag("portfolio-delete"),ActionIntent.Destructive,true){
                model.update{copy(panel=Panel.PortfolioDelete,portfolioError=false)}
            }
        }
        Panel.PortfolioEditor->{
            val id=remember(portfolio?.id){portfolio?.id?:UUID.randomUUID().toString()}
            var name by rememberReading("fund.name",id){mutableStateOf(portfolio?.name.orEmpty())}
            var kind by rememberReading("fund.kind",id){mutableStateOf(portfolio?.kind?:PortfolioKind.Investment)}
            var description by rememberReading("fund.description",id){mutableStateOf(portfolio?.description.orEmpty())}
            var enabled by rememberReading("fund.active",id){mutableStateOf(portfolio?.enabled?:true)}
            val draft=Portfolio(id,name,kind,description,enabled,portfolio?.events.orEmpty())
            TrackPageChoices(draft.name,draft.kind,draft.description,draft.enabled)
            FormWithPinnedAction({
                PanelHeading(LajurGlyph.Layers,s("Identitas portofolio","Portfolio details"),s.portfolioKind(draft.kind))
                Field(draft.name,s("Nama portofolio","Portfolio name"),"portfolio-name",caption=true){name=it.take(100)}
                Label(s("Jenis","Type"),14,true)
                CatalogGroup(radioGroup=true){PortfolioKind.entries.forEachIndexed{i,k->
                    if(i>0)SheetRule()
                    CatalogRow(s.portfolioKind(k),mode=RowMode.Radio(k==draft.kind),modifier=Modifier.testTag("portfolio-type-"+k.name),open={kind=k})
                }}
                Field(draft.description,s("Deskripsi (opsional)","Description (optional)"),"portfolio-description",caption=true){description=it.take(500)}
                Label(s("Portofolio nonaktif tidak masuk total aktif dan tidak menerima catatan baru.",
                    "Inactive portfolios are excluded from active totals and cannot accept new records."),12,color=s.muted)
                Row(verticalAlignment=Alignment.CenterVertically){Label(s("Aktif","Active"),14,true,modifier=Modifier.weight(1f));SmallToggle(draft.enabled,!session.saving,"portfolio-enabled",s("Aset aktif","Asset enabled")){enabled=!draft.enabled}}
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
            if(s.masked){
                Label(s("Tampilkan nominal untuk mencatat aktivitas investasi.","Show amounts to record portfolio activity."),14)
                BareAction(s("Kembali","Back"),Modifier.fillMaxWidth()){model.update{back()}}
                return
            }
            val old=p.events.firstOrNull{it.id==session.portfolioEventId}
            val origin=session.holdingAction?.takeIf{it.portfolioId==p.id && old==null}
            val id=rememberReading("trade.id",p.id,old?.id,origin){mutableStateOf(old?.id?:UUID.randomUUID().toString())}.value
            var kind by rememberReading("trade.kind",id){mutableStateOf(old?.kind?:origin?.kind?:PortfolioEventKind.Deposit)}
            var date by rememberReading("trade.date",id){mutableStateOf((old?.date?:ledger.asOf).toString())}
            var amount by rememberReading("trade.amount",id){mutableStateOf(old?.amount?.takeIf{it>0}?.toString().orEmpty())}
            var symbol by rememberReading("trade.symbol",id){mutableStateOf(old?.symbol?:origin?.symbol.orEmpty())}
            var units by rememberReading("trade.units",id){mutableStateOf(old?.units?.takeIf{it>0}?.toString().orEmpty())}
            var price by rememberReading("trade.price",id){mutableStateOf(old?.price?.takeIf{it>0}?.toString().orEmpty())}
            var fee by rememberReading("trade.fee",id){mutableStateOf(old?.fee?.toString()?:"0")}
            var note by rememberReading("trade.note",id){mutableStateOf(old?.note.orEmpty())}
            val picker=rememberFormPicker()
            TrackPageChoices(kind,date,amount,symbol,units,price,fee,note)
            val expanded=picker.value=="kind"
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
            // Reuse the same ordered replay as saving. A new input gets a
            // fresh pending result so an earlier amount can never enable Save.
            val check=event?.takeIf{valid}?.copy(note="")
            val preview=if(check==null)null else key(p,ledger.asOf,check){
                produceState<Result<PortfolioBalance>?>(null){
                    value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
                        runCatching{p.withEvent(check).balance(ledger.asOf)}
                    }
                }.value
            }
            val formScroll=androidx.compose.foundation.rememberScrollState()
            var review by remember(p,event){mutableStateOf(false)}
            androidx.activity.compose.BackHandler(review) { if(!session.saving) review=false }
            if(expanded){
                Label(s("Jenis aktivitas","Activity type"),17,true)
                Column(Modifier.fillMaxWidth().selectableGroup().fadedScroll(androidx.compose.foundation.rememberScrollState())){
                    PortfolioEventKind.entries.forEachIndexed{i,k->
                        if(i>0)SheetRule()
                        val detail=when(k){
                            PortfolioEventKind.Buy -> s("Kas berkurang, unit bertambah","Spend cash and add units")
                            PortfolioEventKind.Sell -> s("Unit berkurang, kas bertambah setelah biaya","Remove units and receive cash after fees")
                            PortfolioEventKind.Price -> s("Perbarui nilai tanpa mengubah kas","Update value without changing cash")
                            PortfolioEventKind.Deposit, PortfolioEventKind.Dividend -> s("Tambah kas portofolio","Increase portfolio cash")
                            PortfolioEventKind.Withdraw, PortfolioEventKind.Fee -> s("Kurangi kas portofolio","Reduce portfolio cash")
                        }
                        CatalogRadio(s.eventKind(k),kind==k,Modifier.testTag("portfolio-kind-"+k.name),detail){kind=k;picker.value=null}
                    }
                }
                return
            }
            val reviewScroll=androidx.compose.foundation.rememberScrollState()
            ScrollableFormWithPinnedAction(if(review)reviewScroll else formScroll,{
                PanelHeading(LajurGlyph.Wallet,p.name,s("Kas saat ini · ","Current cash · ")+s.money(remember(p,ledger.asOf){p.balance(ledger.asOf).cash}))
                if(review && event!=null){
                    Label(s.eventKind(kind)+" · "+s.day(event.date)+" "+event.date.year,18,true)
                    if(marked || trade){
                        Label(event.symbol,16,true)
                        if(trade) Label(event.units.toString()+s(" unit"," units"),14)
                        ValuePair(s.money(event.price)){Label(s("Harga per unit","Unit price"),14)}
                        if(trade) ValuePair(s.money(event.fee)){Label(s("Biaya","Fee"),14)}
                    } else ValuePair(s.money(event.amount)){Label(s("Nominal","Amount"),14)}
                    if(note.isNotBlank()) Label(note,14)
                    Label(s("Hanya dicatat di portofolio ini. Tidak ada pesanan bursa atau transfer ke rekening.",
                        "Recorded only in this portfolio. No market order or bank transfer will be made."),13,color=s.muted)
                    BareAction(s("Ubah rincian","Edit details"),Modifier.testTag("trade-edit")){review=false}
                    return@ScrollableFormWithPinnedAction
                }
                CatalogLink(s("Jenis aktivitas","Activity type"),s.eventKind(kind),Modifier.testTag("portfolio-event-kind"),LajurGlyph.Activity){picker.value="kind"}
                PlanningDate(parsed,null,"portfolio-event-date",s("Tanggal aktivitas","Activity date"),ledger.asOf,picker,
                    latest=ledger.asOf,required=true){it?.let{value->date=value.toString()}}
                if(trade||marked){
                    Label(s("Kode aset","Manual symbol"),13,true)
                    Field(symbol,"BBCA","portfolio-event-symbol"){symbol=it.take(30)}
                    if(trade){
                        Label(s("Jumlah unit","Whole units"),13,true)
                        Field(units,s("Unit","Units"),"portfolio-event-units",keyboardType=androidx.compose.ui.text.input.KeyboardType.Number){units=it}
                    }
                    Label(s("Harga per unit (IDR)","Unit price (IDR)"),13,true)
                    Field(price,"IDR","portfolio-event-price",true,18){price=it}
                    if(trade){
                        Label(s("Biaya transaksi (Rp)","Fee (IDR)"),13,true)
                        Field(fee,"IDR","portfolio-event-fee",true,18){fee=it}
                    }
                }else{
                    Label(s("Nominal (IDR)","Amount (IDR)"),13,true)
                    Field(amount,"IDR","portfolio-event-amount",true,18){amount=it}
                }
                if(trade && valid && preview?.isSuccess==true){
                    val total=event.units.toBigInteger()*event.price.toBigInteger()
                    val buy=kind==PortfolioEventKind.Buy
                    val net=if(buy)total+event.fee.toBigInteger() else total-event.fee.toBigInteger()
                    ValuePair(s.grossMoney(net)){Label(if(buy)s("Kas yang dipakai","Cash used")else s("Kas yang diterima","Cash received"),14,true)}
                }
                if(marked)Label(s("Harga manual mengubah penilaian aset saja. Kas portofolio tetap.",
                    "A manual price only updates the valuation. Portfolio cash stays unchanged."),13,color=s.muted)
                Label(s("Catatan (opsional)","Note (optional)"),13,true)
                Field(note,s("Catatan","Note"),"portfolio-event-note"){note=it.take(500)}
                Label(s("Saldo kas dan unit diperiksa ulang pada seluruh urutan transaksi sebelum disimpan.","Cash and units are rechecked across the entire transaction timeline before saving."),12,color=s.muted)
            },{
                if(check!=null){
                    val after=preview?.getOrNull()
                    if(after!=null){
                        val remaining=after.holdings.firstOrNull{it.symbol==check.symbol}?.units?:0L
                        ValuePair(s.money(after.cash),Modifier.testTag("trade-cash-after")){
                            Label(s("Kas setelah disimpan","Cash after save"),13,true)
                        }
                        if(trade || marked) Label(check.symbol+" · "+remaining+s(" unit tersisa. Saldo rekening tetap."," units left. Account balances stay unchanged."),
                            12,color=s.muted,modifier=Modifier.testTag("trade-units-after"))
                    }else if(preview==null)Label(s("Memeriksa riwayat…","Checking history…"),13,color=s.muted)
                    else{
                        val error=preview.exceptionOrNull() as? TradeRejected
                        Label(when(error?.problem){
                            TradeProblem.Units->s("Jumlah unit kurang ","Not enough units. Short by ")+error.shortage+s(" unit."," units.")
                            TradeProblem.Cash->s("Kas portofolio kurang ","Portfolio cash short by ")+s.money(error.shortage)
                            TradeProblem.PriceHistory->s("Ada harga tanpa kepemilikan. Periksa urutan tanggal.","A price has no holding. Check the dates.")
                            TradeProblem.Fee->s("Biaya melebihi hasil penjualan.","Fees exceed sale proceeds.")
                            else->s("Periksa kode aset, nominal dan tanggal.","Check the symbol, amount and date.")
                        },13,color=s.red,modifier=Modifier.testTag("trade-warning"))
                    }
                }
                if(session.portfolioError)Label(s("Saldo atau unit tidak cukup, tanggal/nominal tidak valid, atau urutan transaksi tidak konsisten.","Insufficient cash or holdings, invalid date/amount, or inconsistent timeline."),13,color=s.red)
                Action(if(review)s("Simpan aktivitas","Save activity") else s("Tinjau aktivitas","Review activity"),
                    Modifier.fillMaxWidth().testTag(if(review)"portfolio-event-save" else "portfolio-event-review"),
                    true,valid&&!session.saving && preview?.isSuccess==true){
                    if(!review) review=true else event?.let{e->model.changePortfolio({savePortfolioEvent(p.id,e)},Panel.PortfolioDetail,p.id)}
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
        val periods=listOf(3,6,12)
        ChoiceSegments(periods.map{it.toString()+s(" bln"," mo")},periods.indexOf(months),
            tag={"capital-span-"+periods[it]}){ months=periods[it] }
        InsightFold("capital-period",s("Pilih jumlah bulan","Set months")){
            Action(s("Sejak awal tahun","Year to date"),Modifier.fillMaxWidth().testTag("capital-ytd")){months=ledger.asOf.monthValue}
            for(n in 1..12)CatalogRow(n.toString()+s(" bulan"," months"),mode=RowMode.Radio(months==n),modifier=Modifier.testTag("capital-window-"+n),open={months=n})
        }
        Label(s("Portofolio","Portfolios"),13,true)
        CatalogGroup{portfolios.forEachIndexed{i,p->
            if(i>0)SheetRule()
            CatalogRow(p.name,mode=RowMode.Check(ids.isEmpty()||p.id in ids),open={
                val current=if(ids.isEmpty())portfolios.map{it.id}.toSet()else ids
                val change=if(p.id in current)current-p.id else current+p.id
                if(change.isNotEmpty())ids=change
            })
        }}
        Label(s("Setoran dikurangi penarikan. Transaksi aset, dividen dan biaya tidak dihitung.","Deposits less withdrawals; trades, dividends and fees are not external contributions."),12,color=s.muted)
    }}
    RevealItem(2){Card{
        ChoiceSegments(listOf(s("Bulanan","Monthly"),s("Triwulan","Quarterly")),
            if(quarters)1 else 0,tag={if(it==0)"capital-monthly" else "capital-quarterly"}){quarters=it==1}
        val max=series.maxOfOrNull{abs(it.second)}?.coerceAtLeast(1L)?:1L
        val reveal=rememberReveal(series,Motion.SeriesDuration)
        if(!s.masked)Label(s("Setoran bersih (Rp) · Rincian tiap periode di bawah.",
            "Net deposits (Rp) · Period details below."),13,color=s.muted)
        if(!s.masked)Canvas(Modifier.fillMaxWidth().height(112.dp).testTag("contrib-chart")){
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
