package id.lajur.lab

import androidx.compose.foundation.Canvas
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.layout.*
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
internal fun Style.eventKind(k:PortfolioEventKind)=when(k){
    PortfolioEventKind.Deposit->invoke("Setor dana","Deposit");PortfolioEventKind.Withdraw->invoke("Tarik dana","Withdraw")
    PortfolioEventKind.Buy->invoke("Beli","Buy");PortfolioEventKind.Sell->invoke("Jual","Sell")
    PortfolioEventKind.Dividend->invoke("Dividen","Dividend");PortfolioEventKind.Fee->invoke("Biaya","Fee")
    PortfolioEventKind.Price->invoke("Harga manual","Manual price")
}
internal val investmentPages=setOf(Panel.PortfolioDetail,Panel.PortfolioEditor,Panel.PortfolioDelete,
    Panel.PortfolioEventEditor,Panel.PortfolioEventDelete,Panel.PortfolioImport)

internal class InvestmentVisit(
    val tab:MutableState<Int>, val search:MutableState<String>,
    val event:MutableState<String?>,val symbol:MutableState<String?>
) {
    var assetCount by mutableIntStateOf(8)
    var eventCount by mutableIntStateOf(12)
    private val lists=List(3){androidx.compose.foundation.ScrollState(0)}
    var assetScroll by mutableStateOf(androidx.compose.foundation.ScrollState(0))
    var eventScroll by mutableStateOf(androidx.compose.foundation.ScrollState(0))
    fun scroll()=when {
        event.value!=null -> eventScroll
        symbol.value!=null -> assetScroll
        else -> lists[tab.value]
    }
}

@Composable internal fun rememberInvestmentVisit(session:Session):InvestmentVisit {
    val id=session.portfolioId
    val origin=session.holdingAction?.takeIf{it.portfolioId==id}
    val tab=rememberReading("PortfolioPanel.tab",id){mutableStateOf(if(origin==null)0 else 1)}
    val search=rememberReading("PortfolioPanel.search",id){mutableStateOf("")}
    val detail=rememberReading("PortfolioPanel.event",id){mutableStateOf<String?>(null)}
    val symbol=rememberReading("PortfolioPanel.symbol",id){mutableStateOf(origin?.symbol)}
    return remember(id,tab,search,detail,symbol){InvestmentVisit(tab,search,detail,symbol)}
}

@Composable internal fun PortfolioPanel(session:Session,ledger:Ledger,model:LabModel,visit:InvestmentVisit?,filter:MutableState<String>?){
    val s=style
    val portfolio=ledger.portfolio(session.portfolioId)
    when(session.panel){
        Panel.Investments->{
            val portfolios=ledger.catalog.portfolios
            val active=remember(ledger){portfolios.filter{it.enabled}.map{it.balance(ledger.asOf)}}
            @Composable fun CreatePortfolio() {
                Action(s("Buat portofolio","Create portfolio"),Modifier.fillMaxWidth().testTag("portfolio-create"),portfolios.isEmpty(),portfolios.size<100) {
                    model.update{copy(panel=Panel.PortfolioEditor,portfolioId=null,portfolioError=false)}
                }
            }
            if(portfolios.isEmpty()) RevealItem(0) {
                EmptyPanel(LajurGlyph.Chart,s("Portofolio pertamamu","Your first portfolio"),
                    s("Catat setoran dan kepemilikan aset. Saldo rekening tetap terpisah.",
                      "Track deposits and holdings separately from your account balances."),
                    scene=BookScene.Holdings) { CreatePortfolio() }
            } else {
                if(active.isEmpty()) Label(s("Semua portofolio nonaktif","All portfolios are inactive"),18,true)
                else InvestmentComposition(s("Nilai portofolio aktif","Active portfolio value"),active,overview=true)
                Label(s("Portofolio saya","My portfolios"),18,true,modifier=Modifier.padding(top=12.dp))
                var query by (filter?:return)
                if(portfolios.size>6)SearchEntry(query,s("Cari portofolio","Search portfolios"),"portfolio-find"){query=it.take(100)}
                val results=remember(portfolios,query){portfolios.filter{portfolios.size<=6 || it.name.contains(query.trim(),true)}
                    .sortedByDescending{it.enabled}}
                var shown by remember(query){mutableIntStateOf(6)}
                if(results.isEmpty())Label(s("Nama tidak ditemukan.","No matching name."),14,color=s.muted)
                results.take(shown).forEachIndexed{i,p->
                    if(i>0)SheetRule()
                    val b=remember(p,ledger.asOf){p.balance(ledger.asOf)}
                    val info=when{
                        !p.enabled->s("Nonaktif","Inactive")
                        b.missingPrices>0->s("Harga belum lengkap","Missing prices")
                        b.holdings.isEmpty()->s("Kas saja","Cash only")
                        else->b.holdings.size.toString()+s(" aset"," holdings")
                    }
                    CatalogRow(p.name,s.portfolioKind(p.kind)+" · "+info,
                        amount=if(p.enabled && active.size==1)null else b.total,
                        modifier=Modifier.testTag("portfolio-"+p.id),tint=if(p.enabled)s.blue else s.muted,
                        open={model.update{copy(panel=Panel.PortfolioDetail,portfolioId=p.id,portfolioError=false)}})
                }
                if(results.size>shown)BareAction(s("Lihat portofolio lainnya","Show more portfolios"),Modifier.fillMaxWidth()){shown+=6}
                CreatePortfolio()
            }
            Label(s("Perencanaan","Planning"),16,true)
            CatalogGroup {
                listOf(ReportKind.InvestmentCalculator,ReportKind.Fire,ReportKind.Contributions).forEachIndexed { i,kind ->
                    if(i>0) SheetRule()
                    CatalogRow(s.reportName(kind),s.reportDescription(kind),glyph=kind.glyph(),
                        modifier=Modifier.testTag(if(kind==ReportKind.Contributions)"portfolio-contrib" else "invest-plan-"+kind.name),
                        open={model.update{copy(panel=Panel.Report,report=kind,reportFromInvestments=true)}})
                }
            }
            if(active.isNotEmpty() && !s.masked){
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
            val reading=visit?:return
            var tab by reading.tab
            var search by reading.search
            var detail by reading.event
            var symbol by reading.symbol
            fun inspect(code:String){
                reading.assetScroll=androidx.compose.foundation.ScrollState(0)
                symbol=code
            }
            fun inspectEvent(id:String){
                reading.eventScroll=androidx.compose.foundation.ScrollState(0)
                detail=id
            }
            if(origin!=null)LaunchedEffect(origin){
                model.update{if(holdingAction==origin && panel==Panel.PortfolioDetail)copy(holdingAction=null)else this}
            }
            val asset=balance.holdings.firstOrNull{it.symbol==symbol}
            val event=p.events.firstOrNull{it.id==detail}
            LaunchedEffect(asset,event,p){
                if(asset==null)symbol=null
                if(event==null)detail=null
            }
            if(asset!=null && event==null){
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
                InvestmentComposition(p.name,listOf(balance),focus=asset)
                InvestmentFact(s("Modal termasuk biaya","Cost incl. fees"),s.money(asset.basis))
                asset.market?.let{v->
                    InvestmentFact(s("Laba rugi berjalan","Unrealized gain"),s.money(v-asset.basis,true),
                        if(s.masked || v==asset.basis)s.text else if(v>asset.basis)s.green else s.red)
                }
                if(p.enabled && !s.masked){
                    Action(if(asset.price==null)s("Isi harga","Add price")else s("Perbarui harga","Update price"),
                        Modifier.fillMaxWidth().testTag("portfolio-mark-"+asset.symbol),true){record(PortfolioEventKind.Price)}
                    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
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
                        CatalogRow(s.eventKind(e.kind)+if(s.masked)"" else " · "+s.unitCount(e.units),
                            s.day(e.date)+" "+e.date.year+" · "+(if(e.sourceRef==null)s("Manual","Manual")else s("Impor CSV","CSV import")),
                            paid,modifier=Modifier.testTag("holding-trade-"+e.id),open={inspectEvent(e.id)})
                    }
                }
                if(shown<trades.size)BareAction(s("Lihat lainnya","Show more"),Modifier.fillMaxWidth()){shown+=6}
                return
            }
            if(event!=null){
                androidx.activity.compose.BackHandler{detail=null}
                DetailHeading(s("Rincian aktivitas","Activity details"),"portfolio-event-back"){detail=null}
                InvestmentReceipt(p,event)
                if(p.enabled && !s.masked){
                    Action(s("Ubah aktivitas","Edit activity"),Modifier.fillMaxWidth().testTag("portfolio-event-edit-"+event.id),true){
                        model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId=event.id,portfolioError=false)}
                    }
                    IntentAction(s("Hapus aktivitas","Delete activity"),Modifier.fillMaxWidth().testTag("portfolio-event-delete-"+event.id),ActionIntent.Destructive,true){
                        model.update{copy(panel=Panel.PortfolioEventDelete,portfolioEventId=event.id,portfolioError=false)}
                    }
                }
                return
            }
            if(!p.enabled)Label(s("Nonaktif · Tidak termasuk total aktif","Inactive · Excluded from active total"),14,true,s.muted)
            InvestmentComposition(p.name,listOf(balance),compact=tab!=0,showAll={search="";tab=1},open=::inspect)
            if(s.masked && p.enabled)Label(s("Tampilkan nominal untuk mencatat aktivitas.","Show amounts to record activity."),14,color=s.muted)
            if(p.enabled && !s.masked)Action(s("Catat aktivitas","Record activity"),Modifier.fillMaxWidth().testTag("portfolio-add-event"),true){
                model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId=null,portfolioError=false)}
            }
            ChoiceSegments(listOf(s("Ringkasan","Summary"),s("Aset","Holdings"),s("Aktivitas","Activity")),
                tab,tag={"portfolio-tab-$it"},role=androidx.compose.ui.semantics.Role.Tab){tab=it}
            when(tab){
                0->{
                    if(p.events.isEmpty() && p.enabled)Label(s("Mulai dengan setoran sebelum membeli aset.","Record a deposit before buying holdings."),14)
                    if(balance.missingPrices>0) {
                        val next=balance.holdings.first{it.price==null}
                        CatalogLink(s("Periksa ","Review ")+next.symbol,s("Harga belum diisi","Price missing"),
                            Modifier.testTag("missing-price")){inspect(next.symbol)}
                    }
                    Label(s("Hasil dan modal","Returns and capital"),17,true,modifier=Modifier.padding(top=8.dp))
                    InvestmentFact(s("Laba rugi penjualan","Realized gain"),s.money(balance.realized,true))
                    InvestmentFact(s("Laba rugi berjalan","Unrealized gain"),balance.unrealized?.let{s.money(it,true)}?:"—")
                    Hairline()
                    InvestmentFact(s("Modal pembelian","Position cost"),s.money(balance.basis))
                    InvestmentFact(s("Setoran bersih","Net deposits"),s.money(balance.contributions))
                    InvestmentFact(s("Dividen","Dividends"),s.money(balance.dividends))
                    InvestmentFact(s("Biaya","Fees"),s.money(balance.fees))
                    if(!s.masked && p.description.isNotBlank())Label(p.description,14,color=s.muted)
                }
                1->{
                    if(balance.holdings.isNotEmpty()) SearchEntry(search,s("Cari simbol","Search symbol"),"portfolio-search"){search=it.take(30);reading.assetCount=8}
                    val ranked=remember(balance,s.masked){if(s.masked) balance.holdings else balance.holdings.sortedByDescending{it.market}}
                    val positions=remember(ranked,search){ranked.filter{it.symbol.contains(search.trim(),true)}}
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
                    val count=reading.assetCount
                    if(positions.isNotEmpty())Column{
                        positions.take(count).forEachIndexed{i,h->
                            if(i>0)SheetRule()
                            CatalogRow(h.symbol,s.unitCount(h.units)+
                                (h.priceDate?.let{s(" · Manual "," · Manual ")+s.day(it)+" "+it.year}?:s(" · Harga belum diisi"," · Price missing")),
                                h.market,modifier=Modifier.testTag("asset-"+h.symbol),tint=if(s.masked || balance.missingPrices>0)null else s.positionInk(ranked.indexOf(h).coerceAtMost(2)),open={inspect(h.symbol)})
                        }
                    }
                    if(count<positions.size)BareAction(s("Lihat aset lainnya","Show more assets"),Modifier.fillMaxWidth()){reading.assetCount+=8}
                }
                else->{
                    if(p.events.isEmpty()) EmptyPanel(LajurGlyph.Activity,s("Belum ada aktivitas","No activity yet"),
                        if(p.enabled)s("Mulai dengan Catat aktivitas, lalu pilih Setor dana.","Choose Record, then Deposit to get started.")
                        else s("Portofolio nonaktif. Riwayat yang sudah ada tetap tersedia.","This portfolio is disabled. Existing history remains available."))
                    val recent=remember(p){p.events.sortedBy{it.date}.asReversed()}
                    val shown=reading.eventCount
                    if(recent.isNotEmpty())Column{
                        recent.take(shown).forEachIndexed{i,row->
                            if(i>0)SheetRule()
                            val value=row.cashEffect()?:row.price
                            CatalogRow(s.eventKind(row.kind)+(if(row.symbol.isNotBlank())" · "+row.symbol else ""),
                                s.day(row.date)+" "+row.date.year+when{
                                    row.units>0 && !s.masked -> " · "+s.unitCount(row.units)
                                    row.kind==PortfolioEventKind.Price -> s(" · per unit"," · per unit")
                                    else -> ""
                                },amount=value,modifier=Modifier.testTag("portfolio-event-"+row.id),open={inspectEvent(row.id)})
                        }
                    }
                    if(shown<recent.size)BareAction(s("Lihat aktivitas lainnya","Show more activity"),Modifier.fillMaxWidth()){reading.eventCount+=12}
                }
            }
            if(tab==0 && !s.masked){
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
                if(p.enabled && !s.masked && !session.freeBeta){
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
            val id=rememberReading("fund.id",portfolio?.id){mutableStateOf(portfolio?.id?:UUID.randomUUID().toString())}.value
            var name by rememberReading("fund.name",id){mutableStateOf(portfolio?.name.orEmpty())}
            var kind by rememberReading("fund.kind",id){mutableStateOf(portfolio?.kind?:PortfolioKind.Investment)}
            var description by rememberReading("fund.description",id){mutableStateOf(portfolio?.description.orEmpty())}
            var enabled by rememberReading("fund.active",id){mutableStateOf(portfolio?.enabled?:true)}
            val draft=Portfolio(id,name,kind,description,enabled,portfolio?.events.orEmpty())
            TrackPageChoices(draft.name,draft.kind,draft.description,draft.enabled)
            val duplicate=ledger.catalog.portfolios.any{it.id!=id && it.name.equals(name.trim(),true)}
            DetailHeading(if(portfolio==null)s("Buat portofolio","Create portfolio")else s("Ubah portofolio","Edit portfolio"),"close"){model.update{back()}}
            FormWithPinnedAction({
                Field(draft.name,s("Nama portofolio","Portfolio name"),"portfolio-name",caption=true,issue=if(duplicate)s("Nama sudah digunakan.","Name already taken.")else null){name=it.take(100)}
                Label(s("Jenis","Type"),14,true)
                CatalogGroup(radioGroup=true){PortfolioKind.entries.forEachIndexed{i,k->
                    if(i>0)SheetRule()
                    CatalogRow(s.portfolioKind(k),mode=RowMode.Radio(k==draft.kind),modifier=Modifier.testTag("portfolio-type-"+k.name),open={kind=k})
                }}
                if(!s.masked)Field(draft.description,s("Deskripsi (opsional)","Description (optional)"),"portfolio-description",caption=true){description=it.take(500)}
                Label(s("Portofolio nonaktif tidak masuk total aktif dan tidak menerima catatan baru.",
                    "Inactive portfolios are excluded from active totals and cannot accept new records."),12,color=s.muted)
                Row(verticalAlignment=Alignment.CenterVertically){Label(s("Aktif","Active"),14,true,modifier=Modifier.weight(1f));SmallToggle(draft.enabled,!session.saving,"portfolio-enabled",s("Portofolio aktif","Active portfolio")){enabled=!draft.enabled}}
            },{
                if(session.portfolioError)Label(s("Nama sudah ada atau masukan tidak valid.","Name already exists or input is invalid."),13,color=s.red)
                Action(s("Simpan portofolio","Save portfolio"),Modifier.fillMaxWidth().testTag("portfolio-save"),true,!session.saving&&!duplicate&&draft.name.isNotBlank()){
                    val saved=draft;model.changePortfolio({savePortfolio(saved)},Panel.PortfolioDetail,id,session)
                }
            })
        }
        Panel.PortfolioDelete->{
            val p=portfolio?:return
            Confirmation(s("Hapus portofolio?","Delete portfolio?"),s("Semua catatan simulasi pada portofolio ini dihapus. Rekening jurnal tidak berubah.","All simulated records in this portfolio are removed. Ledger accounts stay unchanged."),
                s("Batal","Cancel"),s("Hapus","Delete"),"portfolio-delete-confirm",!session.saving,session.portfolioError,{model.update{back()}},
                subject=p.name+" · "+p.events.size+s(" catatan"," records")+
                    if(s.masked)"" else p.balance(ledger.asOf).total?.let{" · "+s.money(it)}.orEmpty()){model.changePortfolio({deletePortfolio(p.id)},Panel.Investments,null,session)}
        }
        Panel.PortfolioEventEditor->{
            val p=portfolio?:return
            if(s.masked){
                Label(s("Tampilkan nominal untuk mencatat aktivitas investasi.","Show amounts to record portfolio activity."),14)
                BareAction(s("Kembali","Back"),Modifier.fillMaxWidth()){model.update{back()}}
                return
            }
            val old=p.events.firstOrNull{it.id==session.portfolioEventId}
            if(!p.enabled || (session.portfolioEventId!=null && old==null)){
                Label(s("Portofolio nonaktif atau aktivitas tak lagi tersedia.","Portfolio is inactive or activity no longer available."),15)
                BareAction(s("Kembali","Back"),Modifier.fillMaxWidth()){model.update{back()}}
                return
            }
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
                if(trade||marked)price.toLongOrNull()?:0 else 0,if(trade)fee.toLongOrNull()?:0 else 0,note,old?.sourceRef)}
            val valid = event != null && parsed!! <= ledger.asOf && when {
                trade -> symbol.isNotBlank() && units.wholeInput(10) && units.toLong() in 1L..1_000_000_000L &&
                    price.wholeInput() && price.toLong() > 0L && (fee.isEmpty() || fee.wholeInput())
                marked -> symbol.isNotBlank() && price.wholeInput() && price.toLong() > 0L
                else -> amount.wholeInput() && amount.toLong() > 0L
            }
            // Reuse the same ordered replay as saving. A new input gets a
            // fresh pending result so an earlier amount can never enable Save.
            val check=event?.takeIf{valid}
            val preview=if(check==null)null else key(p,ledger.asOf,check){
                produceState<Result<PortfolioBalance>?>(null){
                    value=kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default){
                        runCatching{p.withEvent(check).balance(ledger.asOf)}
                    }
                }.value
            }
            val before=remember(p,ledger.asOf){p.balance(ledger.asOf)}
            val formScroll=androidx.compose.foundation.rememberScrollState()
            var reviewScroll by remember { mutableStateOf(androidx.compose.foundation.ScrollState(0)) }
            var review by remember(p,event,ledger.asOf){mutableStateOf(false)}
            val after=preview?.getOrNull()
            val focus=androidx.compose.ui.platform.LocalFocusManager.current
            androidx.activity.compose.BackHandler(review){if(!session.saving)review=false}
            if(expanded){
                InvestmentPicker(kind){kind=it;picker.value=null}
                return
            }
            DetailHeading(when{
                review -> s("Tinjau aktivitas","Review activity")
                old!=null -> s("Ubah aktivitas","Edit activity")
                else -> s("Catat aktivitas","Record activity")
            },"close",enabled=!session.saving){model.update{back()}}
            val tight=androidx.compose.ui.platform.LocalDensity.current.fontScale>1.3f ||
                androidx.compose.foundation.layout.WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current)>0
            ScrollableFormWithPinnedAction(if(review)reviewScroll else formScroll,{
                if(review && event!=null && after!=null){
                    InvestmentReceipt(p,event,old)
                    InvestmentImpact(before,after,event,old,tight)
                    BareAction(s("Ubah rincian","Edit details"),Modifier.testTag("trade-edit")){
                        review=false
                    }
                    return@ScrollableFormWithPinnedAction
                }
                Label(p.name,17,true)
                InvestmentFact(s("Kas portofolio","Portfolio cash"),s.money(before.cash))
                CatalogGroup{
                    CatalogLink(s.eventKind(kind),s("Ubah jenis aktivitas","Change activity type"),Modifier.testTag("portfolio-event-kind")){
                        focus.clearFocus()
                        picker.value="kind"
                    }
                }
                @Composable fun input(label:String,body:@Composable ()->Unit){
                    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)){
                        Label(label,13,true,s.muted)
                        body()
                    }
                }
                if(trade||marked){
                    input(s("Kode aset","Asset code")){
                        TextEntry(symbol,s("Misalnya BBCA","For example BBCA"),"portfolio-event-symbol",
                            fieldDescription=s("Kode aset","Asset code")){symbol=it.take(30)}
                    }
                    if(trade)input(s("Jumlah unit bulat","Whole units")){
                        Field(units,s("Unit","Units"),"portfolio-event-units",
                            keyboardType=androidx.compose.ui.text.input.KeyboardType.Number){units=it}
                    }
                    input(if(marked)s("Harga manual per unit","Manual unit price") else s("Harga transaksi per unit","Trade price per unit")){
                        Field(price,s("Harga (Rp)","Price (IDR)"),"portfolio-event-price",true,18){price=it}
                    }
                    if(trade)input(s("Biaya transaksi","Trade fee")){
                        Field(fee,s("Biaya (Rp)","Fee (IDR)"),"portfolio-event-fee",true,18){fee=it}
                    }
                }else input(s("Nominal","Amount")){
                    Field(amount,s("Nominal (Rp)","Amount (IDR)"),"portfolio-event-amount",true,24){amount=it}
                }
                if(kind==PortfolioEventKind.Withdraw)Label(s("Penarikan mengurangi kas portofolio. Tidak ada transfer ke bank.",
                    "Withdrawals reduce portfolio cash. No money is sent to a bank."),13,color=s.muted)
                if(kind==PortfolioEventKind.Deposit)Label(s("Setoran menambah kas portofolio tanpa memotong saldo rekening.",
                    "Deposits add portfolio cash without debiting an account."),13,color=s.muted)
                if(marked)Label(s("Harga manual mengubah nilai aset saja. Kas portofolio tetap.",
                    "A manual price only updates valuation. Portfolio cash stays unchanged."),13,color=s.muted)
                if(trade && after!=null && event!=null){
                    InvestmentFact(s.effectLabel(kind),s.money(abs(requireNotNull(event.cashEffect()))))
                }
                PlanningDate(parsed,LocalDate.of(1900,1,1),"portfolio-event-date",s("Tanggal aktivitas","Activity date"),ledger.asOf,picker,
                    latest=ledger.asOf,required=true){it?.let{value->date=value.toString()}}
                input(s("Catatan (opsional)","Note (optional)")){
                    Field(note,s("Catatan","Note"),"portfolio-event-note"){note=it.take(500)}
                }
                if(old?.sourceRef!=null)Label(s("Sumber impor CSV tetap tersimpan.","CSV import source will be kept."),13,color=s.muted)
            },{
                if(after!=null && check!=null){
                    if(review && !tight)InvestmentFact(s("Kas sebelumnya","Previous cash"),s.money(before.cash))
                    InvestmentFact(s("Kas setelah disimpan","Cash after save"),s.money(after.cash),tag="trade-cash-after")
                    if(!review && !tight && (trade || marked)){
                        val remaining=after.holdings.firstOrNull{it.symbol==check.symbol}?.units?:0L
                        Label(check.symbol+" · "+s.unitCount(remaining),13,color=s.muted,modifier=Modifier.testTag("trade-units-after"))
                    }
                }else if(check!=null && preview==null)Label(s("Memeriksa riwayat…","Checking history…"),13,color=s.muted)
                else {
                    val warning=when{
                        preview!=null -> s.replayIssue(preview.exceptionOrNull())
                        trade && units.isNotBlank() && (!units.wholeInput(10) || units.toLong() !in 1..1_000_000_000L) ->
                            s("Gunakan unit bulat antara 1 dan 1 miliar.","Enter whole units between 1 and 1 billion.")
                        (trade || marked) && symbol.isNotEmpty() && event?.symbol?.matches(Regex("[A-Z0-9][A-Z0-9._-]{0,29}"))!=true ->
                            s("Awali kode dengan huruf atau angka. Simbol yang diizinkan . _ -","Start with a letter or digit. Allowed symbols . _ -")
                        (trade || marked) && price.isNotEmpty() && (!price.wholeInput() || price.toLong()==0L) ->
                            s("Isi harga positif hingga 12 digit.","Enter a positive price up to 12 digits.")
                        !trade && !marked && amount.isNotEmpty() && (!amount.wholeInput() || amount.toLong()==0L) ->
                            s("Isi nominal positif hingga 12 digit.","Enter a positive amount up to 12 digits.")
                        trade && fee.isNotEmpty() && !fee.wholeInput() -> s("Biaya maksimal 12 digit.","Fee limit is 12 digits.")
                        else -> null
                    }
                    if(warning!=null)Label(warning,13,color=s.red,modifier=Modifier.testTag("trade-warning").semantics{liveRegion=LiveRegionMode.Polite})
                }
                if(session.portfolioError)Label(s("Aktivitas belum disimpan. Periksa riwayat dan coba lagi.","Activity not saved. Check the history and retry."),13,color=s.red)
                Action(when{
                    session.saving -> s("Menyimpan…","Saving…")
                    review -> s("Simpan aktivitas","Save activity")
                    else -> s("Tinjau aktivitas","Review activity")
                },Modifier.fillMaxWidth().testTag(if(review)"portfolio-event-save" else "portfolio-event-review"),
                    true,valid&&!session.saving && after!=null && picker.value==null){
                    focus.clearFocus()
                    if(!review){
                        reviewScroll=androidx.compose.foundation.ScrollState(0)
                        review=true
                    }else if(event!=null)model.changePortfolio({savePortfolioEvent(p.id,event)},Panel.PortfolioDetail,p.id,session)
                }
            })
        }
        Panel.PortfolioEventDelete->{
            val p=portfolio?:return
            val event=p.events.firstOrNull{it.id==session.portfolioEventId}?:return
            InvestmentDeletion(session,ledger,p,event,model)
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
        if(!s.masked && report.net==0L)Label(s("Setoran dan penarikan bersih nol untuk periode ini.","Net deposits and withdrawals are zero for this period."),12,color=s.muted)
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
