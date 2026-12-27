package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.projectLoan
import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.roundToLong

internal data class ScheduledDay(val date:LocalDate,val income:BigInteger,val expense:BigInteger,val closing:BigInteger)
internal fun Ledger.forwardBalances(days:Int):Map<Account,List<ScheduledDay>>{
    require(days in 1..366)
    val end=asOf.plusDays(days.toLong())
    val events=planned.filter{it.date in asOf..end}.groupBy{it.account}
    return activeManual().associateWith{a->
        var amount=balances.getValue(a).toBigInteger()
        events[a].orEmpty().groupBy{it.date}.toSortedMap().map{(date,rows)->
            val incoming=rows.sumOf{it.signed.coerceAtLeast(0).toBigInteger()}
            val outgoing=rows.sumOf{it.signed.coerceAtMost(0).toBigInteger()}.negate()
            amount+=incoming-outgoing
            ScheduledDay(date,incoming,outgoing,amount)
        }
    }
}
internal fun Ledger.weekAhead()=planned.filter{it.date in asOf..asOf.plusDays(6) && it.isCashFlow}
    .sortedWith(compareBy<Entry>{it.date}.thenBy{it.time})

internal fun Map<Account,List<ScheduledDay>>.shortfalls()=mapNotNull{(a,days)->
    days.firstOrNull{it.closing.signum()<0}?.let{a to it}
}.sortedBy{it.second.date}

@Composable internal fun WeekAhead(book:Ledger,model:LabModel){
    val s=style
    val rows=remember(book){book.weekAhead()}
    if(rows.isEmpty())return
    var expanded by rememberReading("fold.week-ahead","week-ahead"){mutableStateOf(false)}
    val next=rows.first()
    Card {
        Column(Modifier.fillMaxWidth().testTag("week-ahead")
            .semantics { stateDescription=if(expanded)s("Terbuka","Expanded") else s("Tertutup","Collapsed") }
            .motionClick { expanded=!expanded },verticalArrangement=Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Label(s("7 hari ke depan","Next 7 days"),17,true,modifier=Modifier.weight(1f))
                Label(s("${rows.size} terjadwal","${rows.size} scheduled"),13,color=s.muted)
                val turn=androidx.compose.animation.core.animateFloatAsState(if(expanded)-90f else 90f,
                    if(LocalReducedMotion.current)androidx.compose.animation.core.snap() else Motion.deckToggleSpring(),label="Upcoming")
                Box(Modifier.graphicsLayer { rotationZ=turn.value }) { ChoiceChevron() }
            }
            if(!expanded) {
                Hairline()
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                    Column(Modifier.widthIn(min=46.dp).background(s.field,RoundedCornerShape(12.dp)).padding(6.dp),
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Label(s.day(next.date).substringAfter(' ').uppercase(),11,true,s.blue)
                        Label(next.date.dayOfMonth.toString(),18,true)
                    }
                    ValuePair(s.money(next.signed,true),Modifier.weight(1f),if(next.signed<0)s.red else s.green,15) {
                        Column {
                            Label(next.note.ifBlank { next.category.name },15,true,lines=2)
                            Label(next.account.name,12,color=s.muted,lines=1)
                        }
                    }
                }
            }
        }
        if(expanded) {
            Hairline()
            for(e in rows.take(8))CatalogRow(e.note.ifBlank{e.category.name},s.day(e.date)+" · "+e.account.name,e.signed,
                modifier=Modifier.testTag("week-item-"+e.id),open={
                    model.update{if(ledger!==book || panel!=null || !sectionReady())this
                        else copy(panel=Panel.Receipt,receipt=e,receiptOrigin=null)}
                })
            Label(s("Belum masuk saldo","Not in your balance yet"),12,color=s.muted)
            BareAction(s("Semua jadwal","All scheduled"),Modifier.fillMaxWidth().testTag("week-show")){
                model.update{if(ledger!==book || panel!=null || !sectionReady())this else copy(panel=Panel.Planned)}
            }
        }
    }
}

@Composable internal fun AccountRisk(book:Ledger,model:LabModel){
    val s=style
    var horizon by rememberReading("AssetReview.horizon"){mutableIntStateOf(30)}
    var details by rememberReading("AssetReview.details"){mutableStateOf(false)}
    val rows=remember(book,horizon){book.forwardBalances(horizon).shortfalls()}
    val days=listOf(7,30,90)
    Card {
        Label(s("Apakah saldo cukup?","Will balances cover plans?"),17,true)
        Label(s("Perkiraan setelah transaksi terencana dan transfer. Jadwal berulang dihitung terpisah.",
            "Includes planned transactions and transfers. Recurring schedules are separate."),13,color=s.muted)
        ChoiceSegments(days.map{it.toString()+s(" hari"," days")},days.indexOf(horizon),
            tag={"risk-window-"+days[it]}){horizon=days[it]}
        val until=book.asOf.plusDays(horizon.toLong())
        Label(s("Sampai ","Through ")+s.day(until)+" "+until.year,13,color=s.muted)
        val first=rows.firstOrNull()
        if(first==null){
            Label(s("Tidak ada saldo minus pada tanggal rencana.","No negative balances on planned dates."),14,true)
        }else{
            val (account,day)=first
            Label(rows.size.toString()+s(" akun berisiko minus"," accounts at risk"),15,true,s.red)
            Label(account.name+" · "+s.day(day.date)+" "+day.date.year,14)
            ValuePair(s.grossMoney(day.closing.abs())){Label(s("Kekurangan pertama","First shortfall"),13,color=s.muted)}
        }
        Action(if(details)s("Ringkas","Show less") else if(first==null)s("Cara menghitung","How it works")
            else s("Periksa per akun","Review accounts"),Modifier.fillMaxWidth().testTag("account-risk")){details=!details}
        if(details){
            Label(s("Saldo tercatat ditambah pemasukan dan dikurangi pengeluaran di setiap akhir hari. Saldo asli tidak berubah.",
                "Each day adds planned income and subtracts expenses. Recorded balances stay unchanged."),13,color=s.muted)
            for((a,d) in rows)CatalogRow(a.name,s.day(d.date)+" "+d.date.year+" · "+s.grossMoney(d.closing),
                account=a,captionColor=s.red,modifier=Modifier.testTag("risk-account-"+a.id),open={
                    model.update{if(ledger!==book || panel!=null || !sectionReady())this else copy(panel=Panel.AccountDetail,selectedAccountId=a.id)}
                })
        }
    }
}

@Composable internal fun PlannedBalance(book:Ledger,account:Account,model:LabModel){
    val s=style
    if(book.isArchived(account.id))return
    var horizon by rememberReading("AssetReview.horizon.2"){mutableIntStateOf(30)}
    val days=listOf(7,30,90)
    ChoiceSegments(days.map { it.toString()+s(" hari"," days") },days.indexOf(horizon),
        tag={"forecast-window-"+days[it]}) { horizon=days[it] }
    val rows=remember(book,account,horizon){book.forwardBalances(horizon)[account].orEmpty()}
    val start=book.balances.getValue(account).toBigInteger()
    val end=rows.lastOrNull()?.closing ?: start
    val through=book.asOf.plusDays(horizon.toLong())
    val events=remember(book,account){book.planned.filter{it.account==account}.groupBy{it.date}}
    Card{
        Label(s("Perkiraan pada ","Estimate for ")+s.day(through)+" "+through.year,13,true,s.muted)
        BookBalanceAmount(end,31,Modifier.testTag("account-forecast-closing"))
        ReceiptField(s("Saldo saat ini","Current balance"),s.grossMoney(start))
        if(rows.isNotEmpty()){
            ReceiptField(s("Total masuk","Total in"),s.grossMoney(rows.sumOf{it.income}))
            ReceiptField(s("Total keluar","Total out"),s.grossMoney(rows.sumOf{it.expense}))
        }
        SheetRule()
        val risk=rows.firstOrNull{it.closing.signum()<0}
        if(risk!=null && !s.masked){
            Label(s("Saldo diperkirakan negatif pada ","Balance projected below zero on ")+s.day(risk.date)+" "+risk.date.year,13,true,s.red)
        }
        Label(if(rows.isEmpty())s("Belum ada transaksi terjadwal dalam rentang ini.","No scheduled entries in this range.")
            else s("Perkiraan mengikuti jadwal. Saldo saat ini belum berubah.","This estimate uses scheduled entries. Your current balance is unchanged."),
            13,color=s.muted)
    }
    if(rows.isNotEmpty())Label(s("Rincian per tanggal","Daily breakdown"),13,true,s.muted)
    for(d in rows)CatalogGroup{
        Column(Modifier.padding(horizontal=14.dp,vertical=12.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Label(s.day(d.date)+" "+d.date.year,14,true)
            ValuePair(s.grossMoney(d.closing),ink=if(d.closing.signum()<0&&!s.masked)s.red else s.text){
                Label(s("Saldo akhir hari","End of day"),13,color=s.muted)
            }
        }
        SheetRule()
        for(e in events[d.date].orEmpty())CatalogRow(e.note.ifBlank{e.category.name},amount=e.signed,
            modifier=Modifier.testTag("forecast-plan-"+e.id),open={
                model.update{if(ledger!==book || panel!=Panel.AccountDetail || selectedAccountId!=account.id || !sectionReady())this
                    else copy(panel=Panel.Receipt,receipt=e,receiptOrigin=Panel.AccountDetail)}
            })
    }
}

internal fun Ledger.vehicleChanges()=catalog.vehicles.map{p->
    p to (vehicleBalance(p.id).toBigInteger()-p.purchasePrice.toBigInteger())
}.sortedBy{it.second}
internal fun VehicleProfile.annualValues(today:LocalDate)=List(5){i->
    val date=today.plusYears(i+1L)
    date to vehicleValue(anchor,date)
}

internal data class LoanCalendar(val months:Map<YearMonth,BigInteger>,val missing:Int,val details:Map<YearMonth,List<Pair<LoanProfile,PaymentStep>>>)
internal fun Ledger.loanCalendar():LoanCalendar{
    val totals=sortedMapOf<YearMonth,BigInteger>()
    val details=mutableMapOf<YearMonth,MutableList<Pair<LoanProfile,PaymentStep>>>()
    var missing=0
    val end=YearMonth.from(asOf).plusMonths(12)
    for(p in catalog.loans){
        val amount=outstanding(p.id)
        if(p.archived || amount<=0)continue
        val rows=p.plannedPayment?.let{p.schedule(amount,asOf,it)}.orEmpty()
        if(rows.isEmpty() || rows.first().date==null){missing++;continue}
        for(step in rows.take(12)){
            val month=YearMonth.from(requireNotNull(step.date))
            if(month>=end)break
            details.getOrPut(month){mutableListOf()}.add(p to step)
            totals[month]=(totals[month]?:BigInteger.ZERO)+step.principal.toBigInteger()+step.interest.toBigInteger()
        }
    }
    return LoanCalendar(totals,missing,details)
}

internal fun LoanProfile.prepayment(amount:Long,extra:Long):Pair<Int,Long>?{
    val payment=plannedPayment ?: return null
    if(extra !in 1..amount)return null
    val old=projectLoan(amount,original,annualRate,payment) ?:return null
    val revised=projectLoan(amount-extra,original,annualRate,payment) ?:return null
    val duration=(old.monthsRemaining?:return null)-(revised.monthsRemaining?:return null)
    return duration to ((old.estimatedInterest?:return null)-(revised.estimatedInterest?:return null)).roundToLong()
}

@Composable internal fun ExtraPrincipal(profile:LoanProfile,amount:Long,book:Ledger,model:LabModel){
    val s=style
    InsightFold("extra-principal",s("Simulasi pelunasan sebagian","One-time principal payment")){
        var raw by rememberReading("AssetReview.raw"){mutableStateOf("")}
        Field(raw,s("Bayar tambahan","Extra payment"),"loan-extra"){raw=it.filter{c->c in '0'..'9'}.take(12)}
        val change=remember(profile,amount,raw){raw.toLongOrNull()?.let{profile.prepayment(amount,it)}}
        Label(s("Cicilan tetap, tanpa penalti. Simulasi ini tidak mencatat pembayaran.",
            "Fixed instalment, no penalties. This simulation records no payment."),13,color=s.muted)
        if(change!=null){
            Label(s("Bunga yang dihemat ","Interest saved ")+s.money(change.second),16,true)
            Label(change.first.toString()+s(" bulan lebih cepat"," months sooner"),14)
            Action(s("Tinjau pembayaran pokok","Review principal payment"),Modifier.fillMaxWidth().testTag("extra-review")){
                val n=raw.toLongOrNull()
                model.update{if(ledger!==book || panel!=Panel.LoanDetail || selectedLoanId!=profile.id || !sectionReady() ||
                    n==null || n !in 1..amount)this else copy(panel=Panel.LoanPay,selectedLoanPaymentId=null,
                        loanIssue=null,principalDraft=profile.id to n)}
            }
        }else if(raw.isNotBlank())Label(s("Periksa sisa pokok dan rencana cicilan.","Check principal and planned instalments."),13,color=s.red)
    }
}

internal data class Exposure(val symbol:String,val units:BigInteger,val amount:BigInteger?)
internal fun List<PortfolioBalance>.exposures()=flatMap{it.holdings}.groupBy{it.symbol}.map{(symbol,rows)->
    Exposure(symbol,rows.sumOf{it.units.toBigInteger()},if(rows.any{it.market==null})null else rows.sumOf{it.market!!.toBigInteger()})
}.sortedByDescending{it.amount}
internal fun Portfolio.incomeCalendar()=events.filter{it.kind==PortfolioEventKind.Dividend ||
    it.kind==PortfolioEventKind.Fee || it.fee>0}.groupBy{YearMonth.from(it.date)}.toSortedMap().mapValues{(_,rows)->
    val income=rows.filter{it.kind==PortfolioEventKind.Dividend}.sumOf{it.amount.toBigInteger()}
    val costs=rows.sumOf{when(it.kind){
        PortfolioEventKind.Buy,PortfolioEventKind.Sell->it.fee
        PortfolioEventKind.Fee->it.amount
        else->0L
    }.toBigInteger()}
    income to costs
}

internal fun Ledger.ventureExits()=catalog.ventureDeals.filter{it.expectedExit!=null &&
    it.metrics(asOf).status in setOf(VentureStatus.Outstanding,VentureStatus.PartialExit)}.sortedBy{it.expectedExit}
internal data class PlatformReview(val funded:Int,val net:BigInteger,val proceeds:BigInteger,val valuation:BigInteger?)
internal fun Ledger.platformReview(id:String):PlatformReview{
    val metrics=catalog.ventureDeals.filter{it.platformId==id}.map{it.metrics(asOf)}.filterNot{it.status==VentureStatus.Unfunded}
    return PlatformReview(metrics.size,metrics.sumOf{it.paidNet.toBigInteger()},metrics.sumOf{it.distributions.toBigInteger()},
        if(metrics.any{it.nav==null})null else metrics.sumOf{it.nav!!.toBigInteger()})
}
internal fun VentureDeal.historyAt(date:LocalDate):VentureMetrics?{
    if(date<investmentDate)return null
    return copy(events=events.filter{it.date<=date}).metrics(date)
}
