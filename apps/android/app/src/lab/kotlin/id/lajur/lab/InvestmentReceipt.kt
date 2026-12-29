package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// Presentation of an accepted event only. Cash balances and quantities
// after a correction always come from the complete chronological replay.
internal fun PortfolioEvent.cashEffect():Long?=when(kind){
    PortfolioEventKind.Buy -> -(units*price+fee)
    PortfolioEventKind.Sell -> units*price-fee
    PortfolioEventKind.Price -> null
    PortfolioEventKind.Withdraw,PortfolioEventKind.Fee -> -amount
    else -> amount
}

internal fun Style.effectLabel(kind:PortfolioEventKind)=when(kind){
    PortfolioEventKind.Buy -> invoke("Kas yang dipakai","Cash used")
    PortfolioEventKind.Sell -> invoke("Kas yang diterima","Cash received")
    PortfolioEventKind.Price -> invoke("Harga manual per unit","Manual unit price")
    PortfolioEventKind.Withdraw,PortfolioEventKind.Fee -> invoke("Kas keluar","Cash out")
    else -> invoke("Kas masuk","Cash in")
}

internal fun Style.replayIssue(error:Throwable?):String {
    val problem=error as? TradeRejected
    return when(problem?.problem){
        TradeProblem.Units -> invoke("Unit kurang ","Short by ")+unitCount(problem.shortage)
        TradeProblem.Cash -> invoke("Kas portofolio kurang ","Portfolio cash short by ")+money(problem.shortage)
        TradeProblem.PriceHistory -> invoke("Ada harga tanpa kepemilikan. Periksa tanggal pembelian dan harga.",
            "A price has no holding. Check purchase and price dates.")
        TradeProblem.Fee -> invoke("Biaya melebihi hasil penjualan.","Fees exceed sale proceeds.")
        else -> invoke("Periksa kode aset, nominal, tanggal dan batas riwayat.","Check the symbol, amount, date and history limit.")
    }
}

@Composable internal fun InvestmentReceipt(p:Portfolio,e:PortfolioEvent,old:PortfolioEvent?=null) {
    val s=style
    val source=if(e.sourceRef==null)s("Manual","Manual") else s("Impor CSV","CSV import")
    val title=s.eventKind(e.kind)+if(e.symbol.isEmpty())"" else " · "+e.symbol
    Column(Modifier.fillMaxWidth().ledgerCard().portfolioWeave(s,LajurSpacing.cardRadius).padding(LajurSpacing.inset),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        Label(title,20,true)
        Label(p.name+" · "+s.day(e.date)+" "+e.date.year,14,color=s.muted)
        Spacer(Modifier.height(LajurSpacing.caption))
        Label(s.effectLabel(e.kind),14,true,s.muted)
        InvestmentMoney(e.cashEffect()?.let{kotlin.math.abs(it)}?:e.price,30)
        if(e.units>0){
            Hairline()
            InvestmentFact(s("Jumlah","Quantity"),s.unitCount(e.units))
            InvestmentFact(s("Harga transaksi per unit","Trade price per unit"),s.money(e.price))
            InvestmentFact(s("Nilai sebelum biaya","Gross amount"),s.money(e.units*e.price))
            InvestmentFact(s("Biaya transaksi","Fee"),s.money(e.fee))
        }
        if(e.kind==PortfolioEventKind.Price)Label(s("Harga hanya mengubah penilaian aset. Kas tetap.",
            "Only the valuation changes. Cash stays unchanged."),14)
        InvestmentFact(s("Sumber","Source"),source)
    }
    if(!s.masked && e.note.isNotBlank())Label(e.note,14)
    if(old!=null && old!=e){
        Label(s("Rincian sebelumnya","Previous details"),16,true)
        if(old.kind!=e.kind)InvestmentFact(s("Aktivitas","Activity"),s.eventKind(old.kind))
        if(old.date!=e.date)InvestmentFact(s("Tanggal","Date"),s.day(old.date)+" "+old.date.year)
        if(old.symbol!=e.symbol)InvestmentFact(s("Kode","Symbol"),old.symbol.ifEmpty{"—"})
        if(old.units!=e.units)InvestmentFact(s("Jumlah","Quantity"),s.unitCount(old.units))
        if(old.price!=e.price)InvestmentFact(s("Harga per unit","Unit price"),s.money(old.price))
        if(old.fee!=e.fee)InvestmentFact(s("Biaya","Fee"),s.money(old.fee))
        if(old.amount!=e.amount)InvestmentFact(s("Nominal","Amount"),s.money(old.amount))
        if(old.note!=e.note)Label(s("Catatan lama · ","Previous note · ")+old.note.ifBlank{"—"},14,color=s.muted)
    }
}

@Composable internal fun InvestmentImpact(before:PortfolioBalance,after:PortfolioBalance,e:PortfolioEvent,old:PortfolioEvent?,tight:Boolean){
    val s=style
    Label(s("Dampak pada portofolio","Portfolio impact"),17,true,modifier=Modifier.padding(top=8.dp))
    if(tight)InvestmentFact(s("Kas sebelumnya","Previous cash"),s.money(before.cash))
    fun change(a:Long,b:Long)=s.money(a)+" → "+s.money(b)
    if(before.contributions!=after.contributions)
        InvestmentFact(s("Setoran bersih","Net deposits"),change(before.contributions,after.contributions))
    if(before.dividends!=after.dividends)
        InvestmentFact(s("Dividen","Dividends"),change(before.dividends,after.dividends))
    if(before.fees!=after.fees && (e.kind==PortfolioEventKind.Fee || old?.kind==PortfolioEventKind.Fee))
        InvestmentFact(s("Total biaya","Total fees"),change(before.fees,after.fees))
    if(before==after)Label(s("Saldo dan posisi tetap.","Balances and holdings stay unchanged."),14)
    for(code in listOfNotNull(old?.symbol,e.symbol).distinct().filter{it.isNotBlank()}){
        val a=before.holdings.find{it.symbol==code}
        val b=after.holdings.find{it.symbol==code}
        if(a?.units!=b?.units)
            InvestmentFact(code,s.unitCount(a?.units?:0L)+" → "+s.unitCount(b?.units?:0L))
        if(a?.market!=b?.market || a?.price!=b?.price){
            fun value(h:HoldingPosition?)=if(h==null)s.money(0) else h.market?.let{s.money(it)}?:s("Tanpa harga","Unpriced")
            InvestmentFact(s("Nilai ","Value of ")+code,value(a)+" → "+value(b))
        }
        if(a!=b && b?.price!=null && e.units>0)InvestmentFact(s("Harga manual ","Manual price ")+code,s.money(b.price))
    }
    if(before.cash!=after.cash && before.contributions==after.contributions &&
        before.dividends==after.dividends && before.holdings==after.holdings &&
        e.kind!=PortfolioEventKind.Fee && old?.kind!=PortfolioEventKind.Fee)
        InvestmentFact(s("Perubahan kas","Cash change"),s.money(after.cash-before.cash,true))
    Hairline()
    Label(s("Hanya catatan portofolio. Saldo rekening tetap dan tidak ada pesanan bursa.",
        "Portfolio record only. No account changes or market orders."),13,color=s.muted)
}

@Composable internal fun InvestmentPicker(kind:PortfolioEventKind,choose:(PortfolioEventKind)->Unit){
    val s=style
    DetailHeading(s("Jenis aktivitas","Activity type"),"close"){}
    Column(Modifier.fillMaxWidth().selectableGroup().fadedScroll(rememberScrollState())){
        @Composable fun group(title:String,vararg choices:Pair<PortfolioEventKind,String>){
            Label(title,15,true,s.muted,Modifier.padding(top=12.dp,bottom=4.dp))
            choices.forEachIndexed{i,(k,hint)->
                if(i>0)SheetRule()
                CatalogRadio(s.eventKind(k),kind==k,Modifier.testTag("portfolio-kind-"+k.name),hint){choose(k)}
            }
        }
        group(s("Kas portofolio","Portfolio cash"),
            PortfolioEventKind.Deposit to s("Tambah dana tanpa mendebit rekening","Add funds without debiting an account"),
            PortfolioEventKind.Withdraw to s("Kurangi kas tanpa transfer ke bank","Reduce cash without a bank transfer"))
        group(s("Transaksi aset","Asset trades"),
            PortfolioEventKind.Buy to s("Gunakan kas untuk menambah unit","Spend cash to add units"),
            PortfolioEventKind.Sell to s("Terima kas setelah dipotong biaya","Receive proceeds after fees"))
        group(s("Penilaian","Valuation"),
            PortfolioEventKind.Price to s("Ubah nilai aset tanpa mengubah kas","Update asset value without changing cash"))
        group(s("Pendapatan dan biaya","Income and fees"),
            PortfolioEventKind.Dividend to s("Catat penghasilan sebagai kas masuk","Record income as cash received"),
            PortfolioEventKind.Fee to s("Catat biaya di luar jual beli","Record a fee outside a trade"))
    }
}

@Composable internal fun InvestmentDeletion(session:Session,ledger:Ledger,p:Portfolio,event:PortfolioEvent,model:LabModel){
    val s=style
    val check=remember(p,event,ledger.asOf){
        runCatching{p.copy(events=p.events.filterNot{it.id==event.id}).balance(ledger.asOf)}
    }
    val after=check.getOrNull()
    val subject=listOfNotNull(p.name,s.eventKind(event.kind),event.symbol.ifBlank{null},s.day(event.date)+" "+event.date.year,
        if(s.masked)null else event.units.takeIf{it>0}?.let{s.unitCount(it)},
        event.cashEffect()?.let{s.money(it,true)}?:s.money(event.price)+s(" per unit"," per unit")).joinToString(" · ")
    if(after==null || s.masked){
        Label(s("Catatan belum bisa dihapus","Cannot delete record"),20,true)
        Label(subject,15)
        Label(if(s.masked)s("Tampilkan nominal dahulu.","Show amounts first.")else s.replayIssue(check.exceptionOrNull()),
            14,color=s.red,modifier=Modifier.testTag("delete-problem"))
        Action(s("Kembali","Back"),Modifier.fillMaxWidth().testTag("close"),true){model.update{back()}}
        return
    }
    val before=remember(p,ledger.asOf){p.balance(ledger.asOf)}
    val impact=buildList{
        add(s("Kas","Cash")+" · "+s.money(before.cash)+" → "+s.money(after.cash))
        if(event.symbol.isNotBlank()){
            fun holding(b:PortfolioBalance)=b.holdings.find{it.symbol==event.symbol}
            if(event.units>0)add(event.symbol+" · "+s.unitCount(holding(before)?.units?:0)+" → "+s.unitCount(holding(after)?.units?:0))
            if(event.kind==PortfolioEventKind.Price){
                fun price(b:PortfolioBalance)=holding(b)?.price?.let{s.money(it)}?:s("Tanpa harga","Unpriced")
                add(s("Harga manual","Manual price")+" · "+price(before)+" → "+price(after))
            }
        }
        add(s("Saldo rekening tetap.","Account balances stay unchanged."))
    }.joinToString("\n")
    Confirmation(s("Hapus aktivitas?","Delete activity?"),impact,s("Batal","Cancel"),s("Hapus","Delete"),
        "portfolio-event-delete-confirm",!session.saving,session.portfolioError,{model.update{back()}},
        failureMessage=s("Riwayat berubah. Periksa kembali.","History changed. Review again."),subject=subject){
        model.changePortfolio({removePortfolioEvent(p.id,event.id)},Panel.PortfolioDetail,p.id,session)
    }
}
