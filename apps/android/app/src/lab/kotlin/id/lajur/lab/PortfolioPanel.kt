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
        Label(p.name,17,true)
        Label(s("Nilai portofolio","Portfolio value"),12,color=s.muted)
        if(b.total!=null)FittedRollingMoney(b.total!!,28)else Label("—",28,true)
        if(b.missingPrices>0)Label(b.missingPrices.toString()+s(" posisi belum memiliki harga penilaian"," positions have no valuation price"),13,color=s.muted)
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Column(Modifier.weight(1f)){Label(s("Kas","Cash"),12,color=s.muted);FittedRollingMoney(b.cash,19)}
            Column(Modifier.weight(1f)){Label(s("Modal posisi","Position cost"),12,color=s.muted);FittedRollingMoney(b.basis,19)}
        }
        Row(horizontalArrangement=Arrangement.spacedBy(10.dp)){
            Column(Modifier.weight(1f)){Label(s("Laba/rugi terealisasi","Realized P/L"),12,color=s.muted);FittedRollingMoney(b.realized,18)}
            Column(Modifier.weight(1f)){Label(s("Laba/rugi belum terealisasi","Unrealized P/L"),12,color=s.muted);if(b.unrealized!=null)FittedRollingMoney(b.unrealized!!,18)else Label("—",18,true)}
        }
    }
}
@Composable internal fun PortfolioPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val portfolio=ledger.portfolio(session.portfolioId)
    when(session.panel){
        Panel.Investments->{
            val portfolios=ledger.catalog.portfolios
            val active=remember(ledger){portfolios.filter{it.enabled}.map{it.balance(ledger.asOf)}}
            RevealItem(0){Card{
                Label(s("Nilai portofolio aktif","Active portfolio value"),13,color=s.muted)
                if(active.all{it.total!=null})FittedRollingMoney(active.sumOf{it.total?:0L},28)else Label("—",28,true)
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Column(Modifier.weight(1f)){Label(s("Kas portofolio","Portfolio cash"),12,color=s.muted);FittedRollingMoney(active.sumOf{it.cash},19)}
                    Column(Modifier.weight(1f)){Label(s("Setoran bersih","Net contributions"),12,color=s.muted);FittedRollingMoney(active.sumOf{it.contributions},19)}
                }
                Action(s("Buat portofolio","Create portfolio"),Modifier.fillMaxWidth().testTag("portfolio-create"),true,portfolios.size<100){model.update{copy(panel=Panel.PortfolioEditor,portfolioId=null,portfolioError=false)}}
                Action(s("Kontribusi investasi","Investment contributions"),Modifier.fillMaxWidth().testTag("portfolio-contrib")){model.update{copy(panel=Panel.Report,report=ReportKind.Contributions)}}
            }}
            if(portfolios.isEmpty())Label(s("Belum ada portofolio","No portfolios yet"),14,color=s.muted)
            LazyColumn(Modifier.fillMaxWidth().heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){items(portfolios,key={it.id}){p->Card{
                val b=remember(p,ledger.asOf){p.balance(ledger.asOf)}
                CatalogRow(p.name,s.portfolioKind(p.kind)+" · "+(if(p.enabled)s("Aktif","Active")else s("Nonaktif","Disabled")),
                    amount=b.total,modifier=Modifier.testTag("portfolio-"+p.id),glyph=LajurGlyph.Chart,open={model.update{copy(panel=Panel.PortfolioDetail,portfolioId=p.id,portfolioError=false)}})
                if(b.missingPrices>0)Label(s("Nilai belum lengkap","Valuation incomplete"),12,color=s.muted)
            }}}
            Label(s("Portofolio simulasi terpisah dari rekening jurnal. Tidak ada harga pasar langsung atau perdagangan nyata.","Simulation portfolios are separate from ledger accounts. No live quotes or real trades."),12,color=s.muted)
        }
        Panel.PortfolioDetail->{
            val p=portfolio?:return
            val balance=remember(p,ledger.asOf){p.balance(ledger.asOf)}
            var tab by remember(p.id){mutableIntStateOf(0)}
            var search by remember(p.id){mutableStateOf("")}
            RevealItem(0){PortfolioSummary(p,balance)}
            RevealItem(1){Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                Action(s("Catat","Record"),Modifier.weight(1f).testTag("portfolio-add-event"),true,p.enabled){model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId=null,portfolioError=false)}}
                Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("portfolio-edit")){model.update{copy(panel=Panel.PortfolioEditor,portfolioError=false)}}
                IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("portfolio-delete"),ActionIntent.Destructive,true){model.update{copy(panel=Panel.PortfolioDelete,portfolioError=false)}}
            }}
            if(p.enabled)Action(s("Impor transaksi CSV","Import CSV trades"),Modifier.fillMaxWidth().testTag("portfolio-import")){
                model.update{copy(panel=Panel.PortfolioImport,portfolioImport=PortfolioImportWizard(),portfolioPickPending=false)}
            }
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                listOf(s("Ringkasan","Summary"),s("Posisi","Holdings"),s("Aktivitas","Activity")).forEachIndexed{i,label->
                    Action(label,Modifier.weight(1f).testTag("portfolio-tab-"+i),tab==i){tab=i}
                }
            }
            when(tab){
                0->CatalogGroup{
                    CatalogRow(s("Setoran bersih","Net contributions"),amount=balance.contributions);SheetRule()
                    CatalogRow(s("Dividen","Dividends"),amount=balance.dividends);SheetRule()
                    CatalogRow(s("Biaya","Fees"),amount=balance.fees)
                    if(p.description.isNotBlank()){SheetRule();CatalogRow(p.description)}
                }
                1->{
                    Field(search,s("Cari simbol","Search symbol"),"portfolio-search"){search=it.take(30)}
                    val positions=balance.holdings.filter{it.symbol.contains(search,true)}
                    if(positions.isEmpty())Label(s("Belum ada posisi","No holdings"),13,color=s.muted)
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){items(positions,key={it.symbol}){h->Card{
                        CatalogRow(h.symbol,h.units.toString()+s(" unit · modal "," units · cost ")+s.money(h.basis),h.market)
                        Label(if(h.price==null)s("Harga manual belum diisi","No manual price")else s("Harga manual: ","Manual price: ")+s.money(h.price),12,color=s.muted)
                        if(p.enabled)Action(s("Perbarui harga","Update price"),Modifier.fillMaxWidth().testTag("portfolio-mark-"+h.symbol)){
                            // Start an explicit price entry, no market quote inferred.
                            model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId="mark:"+h.symbol,portfolioError=false)}
                        }
                    }}}
                }
                else->{
                    if(p.events.isEmpty())Label(s("Belum ada aktivitas","No activity"),13,color=s.muted)
                    val recent=remember(p){p.events.sortedByDescending{it.date}}
                    LazyColumn(Modifier.fillMaxWidth().heightIn(max=420.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){items(recent,key={it.id}){event->Card{
                        CatalogRow(s.eventKind(event.kind)+(if(event.symbol.isNotBlank())" · "+event.symbol else ""),
                            s.day(event.date)+" · "+event.note,event.amount.takeIf{it>0}?:event.price.takeIf{it>0})
                        if(event.units>0)Label(event.units.toString()+s(" unit · harga "," units · price ")+s.money(event.price)+" · "+s("biaya ","fees ")+s.money(event.fee),12,color=s.muted)
                        if(p.enabled)Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){
                            Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("portfolio-event-edit-"+event.id)){model.update{copy(panel=Panel.PortfolioEventEditor,portfolioEventId=event.id,portfolioError=false)}}
                            IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("portfolio-event-delete-"+event.id),ActionIntent.Destructive,true){model.update{copy(panel=Panel.PortfolioEventDelete,portfolioEventId=event.id,portfolioError=false)}}
                        }
                    }}}
                }
            }
            Label(s("Harga penilaian ditentukan pengguna; bukan kuotasi pasar.","Valuation prices are user-entered, not market quotes."),12,color=s.muted)
        }
        Panel.PortfolioEditor->{
            val id=remember(portfolio?.id){portfolio?.id?:UUID.randomUUID().toString()}
            var draft by remember(id){mutableStateOf(portfolio?:Portfolio(id,""))}
            FormWithPinnedAction({
                Field(draft.name,s("Nama portofolio","Portfolio name"),"portfolio-name"){draft=draft.copy(name=it.take(100))}
                Label(s("Jenis","Type"),14,true)
                CatalogGroup{PortfolioKind.entries.forEachIndexed{i,k->
                    if(i>0)SheetRule()
                    CatalogRow(s.portfolioKind(k),selected=k==draft.kind,modifier=Modifier.testTag("portfolio-type-"+k.name),open={draft=draft.copy(kind=k)})
                }}
                Field(draft.description,s("Deskripsi (opsional)","Description (optional)"),"portfolio-description"){draft=draft.copy(description=it.take(500))}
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
                s("Batal","Cancel"),s("Hapus","Delete"),"portfolio-delete-confirm",!session.saving,session.portfolioError,{model.update{back()}}){model.changePortfolio({deletePortfolio(p.id)},Panel.Investments,null)}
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
                DetailChoice(s("Jenis transaksi","Record type"),s.eventKind(kind),Modifier.testTag("portfolio-event-kind")){expanded=!expanded}
                if(expanded)CatalogGroup{PortfolioEventKind.entries.forEachIndexed{i,k->
                    if(i>0)SheetRule()
                    CatalogRow(s.eventKind(k),selected=k==kind,modifier=Modifier.testTag("portfolio-kind-"+k.name),open={kind=k;expanded=false})
                }}
                Label(s("Tanggal (TTTT-BB-HH)","Date (YYYY-MM-DD)"),13,true)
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
                s("Batal","Cancel"),s("Hapus","Delete"),"portfolio-event-delete-confirm",!session.saving,session.portfolioError,{model.update{back()}}){model.changePortfolio({removePortfolioEvent(p.id,event.id)},Panel.PortfolioDetail,p.id)}
        }
        else->Unit
    }
}
@Composable internal fun ContributionsPanel(ledger:Ledger,model:LabModel){
    val s=style
    var months by remember{mutableIntStateOf(12)}
    var ids by remember{mutableStateOf(emptySet<String>())}
    val portfolios=ledger.catalog.portfolios.filter{it.enabled}
    if(portfolios.isEmpty()){
        Card{Label(s("Belum ada portofolio aktif","No active portfolios"),16,true)
            Action(s("Buka investasi","Open investments"),Modifier.fillMaxWidth().testTag("contrib-investments"),true){model.update{copy(panel=Panel.Investments)}}
        };return
    }
    val series=remember(ledger,ids,months){ledger.portfolioContributions(ids,months)}
    RevealItem(1){Card{
        Label(s("Setoran bersih","Net contributions"),13,color=s.muted)
        FittedRollingMoney(series.sumOf{it.second},28)
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)){listOf(3,6,12).forEach{n->Action(n.toString()+s(" bln"," mo"),Modifier.weight(1f),months==n){months=n}}}
        Label(s("Portofolio","Portfolios"),13,true)
        CatalogGroup{portfolios.forEachIndexed{i,p->
            if(i>0)SheetRule()
            CatalogRow(p.name,selected=ids.isEmpty()||p.id in ids,multiple=true,open={
                val current=if(ids.isEmpty())portfolios.map{it.id}.toSet()else ids
                val change=if(p.id in current)current-p.id else current+p.id
                if(change.isNotEmpty())ids=change
            })
        }}
        Label(s("Setoran dikurangi penarikan; pembelian, dividen dan biaya bukan kontribusi eksternal.","Deposits less withdrawals; trades, dividends and fees are not external contributions."),12,color=s.muted)
    }}
    RevealItem(2){Card{
        val max=series.maxOfOrNull{abs(it.second)}?.coerceAtLeast(1L)?:1L
        Canvas(Modifier.fillMaxWidth().height(140.dp).testTag("contrib-chart")){
            val step=size.width/series.size
            val mid=size.height/2
            drawLine(s.muted,Offset(0f,mid),Offset(size.width,mid),1.dp.toPx())
            series.forEachIndexed{i,(_,v)->
                val h=(abs(v).toDouble()/max*mid).toFloat()
                drawRect(if(v>=0)s.blue else s.red,Offset(i*step+step*.18f,if(v>=0)mid-h else mid),Size(step*.64f,h))
            }
        }
        Label(s("Rata-rata per bulan","Average per month"),12,color=s.muted)
        FittedRollingMoney(series.sumOf{it.second}/series.size,21)
        series.asReversed().forEach{(month,value)->CatalogRow(s.month(month),amount=value)}
    }}
}
