package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.InvestmentProjection
import id.lajur.mobile.InvestmentProjectionParams
import id.lajur.mobile.projectInvestment
import kotlin.math.roundToInt
import kotlin.math.roundToLong

private data class Scenario(val id: String, val labelId: String, val labelEn: String, val rate: Double)
private val scenarios = listOf(
    Scenario("sp500","S&P 500","S&P 500",10.0),
    Scenario("nasdaq","NASDAQ Composite","NASDAQ Composite",12.0),
    Scenario("djia","Dow Jones","Dow Jones",7.5),
    Scenario("world-stock","Saham dunia","World stocks",8.0),
    Scenario("us-treasury","Obligasi pemerintah AS","US Treasury",5.0),
    Scenario("corporate-bonds","Obligasi korporasi","Corporate bonds",6.0)
)

internal fun Ledger.averageContribution(monthCount: Int): Long {
    val history = months.take(monthCount.coerceIn(1,months.size))
    return (history.sumOf { it.income-it.expense }.toDouble()/history.size).coerceAtLeast(0.0).roundToLong()
}

private data class CalculatorInputs(val initial:String,val contribution:String,val years:String,
    val rate:String,val inflation:Float,val seedPeriod:Int,val preset:String)

@Composable
internal fun InvestmentCalculator(ledger: Ledger,model:LabModel) {
    val s = style
    val currentBalance=remember(ledger){ledger.activeManual().sumOf{ledger.balances.getValue(it)}.coerceAtLeast(0L)}
    var initial by rememberReading("InvestmentCalculator.initial"){ mutableStateOf(currentBalance.toString()) }
    var contribution by rememberReading("InvestmentCalculator.contribution"){ mutableStateOf(ledger.averageContribution(6).toString()) }
    var years by rememberReading("InvestmentCalculator.years"){ mutableStateOf("10") }
    var rate by rememberReading("InvestmentCalculator.rate"){ mutableStateOf("10") }
    var inflation by rememberReading("InvestmentCalculator.inflation"){ mutableFloatStateOf(3f) }
    var seedPeriod by rememberReading("InvestmentCalculator.seedPeriod"){ mutableIntStateOf(6) }
    var preset by rememberReading("InvestmentCalculator.preset"){ mutableStateOf("sp500") }
    var expanded by rememberReading("InvestmentCalculator.expanded"){ mutableStateOf(false) }
    var showPresets by rememberReading("InvestmentCalculator.showPresets"){ mutableStateOf(false) }
    val defaults=remember(ledger){CalculatorInputs(currentBalance.toString(),ledger.averageContribution(6).toString(),"10","10",3f,6,"sp500")}
    var original by rememberReading("InvestmentCalculator.original",ledger){mutableStateOf(defaults)}
    fun restore(inputs:CalculatorInputs){
        initial=inputs.initial
        contribution=inputs.contribution
        years=inputs.years
        rate=inputs.rate
        inflation=inputs.inflation
        seedPeriod=inputs.seedPeriod
        preset=inputs.preset
    }
    val params=remember(initial,contribution,years,rate,inflation) {
        InvestmentProjectionParams(initial.ifEmpty{"0"}.takeIf { it.wholeInput(16) }?.toDoubleOrNull() ?: Double.NaN,
            contribution.ifEmpty{"0"}.takeIf { it.wholeInput(16) }?.toDoubleOrNull() ?: Double.NaN,
            years.ifEmpty{"0"}.toIntOrNull() ?: -1,rate.replace(',','.').toDoubleOrNull() ?: Double.NaN,
            inflation.toDouble())
    }
    val projection=remember(params){projectInvestment(params)}
    val section=rememberFormPicker("investment.tools")
    var step by rememberReading("InvestmentCalculator.step"){mutableIntStateOf(0)}
    fun begin(target:Boolean=false){
        original=CalculatorInputs(initial,contribution,years,rate,inflation,seedPeriod,preset)
        step=if(target)2 else 0
        section.value=if(target)"target-solver" else null
        expanded=true
    }
    fun cancel(){
        restore(original)
        section.value=null
        expanded=false
    }
    androidx.activity.compose.BackHandler(expanded){
        when{
            showPresets->showPresets=false
            section.value!=null->section.value=null
            else->cancel()
        }
    }
    if(s.masked && expanded){
        Label(s("Tampilkan nominal untuk mengubah simulasi.","Show amounts to edit the estimate."),14)
        BareAction(s("Batal","Cancel"),Modifier.fillMaxWidth()){cancel()}
        return
    }
    val settingsScroll=key(step){rememberScrollState()}
    val resultScroll=rememberScrollState()
    if(showPresets && expanded){
        DetailHeading(s("Contoh imbal hasil","Example rates"),"projection-return-back"){showPresets=false}
        Column(Modifier.fillMaxWidth().fadedScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Label(s("Angka contoh per tahun. Harga pasar tidak diperbarui otomatis.",
                "Illustrative annual rates. No live market data."),13,color=s.muted)
            CatalogGroup(radioGroup=true){
                scenarios.forEachIndexed{i,option->
                    if(i>0)SheetRule()
                    CatalogRow(s(option.labelId,option.labelEn),option.rate.toString()+"%",
                        mode=RowMode.Radio(option.id==preset),modifier=Modifier.testTag("projection-preset-"+option.id),
                        open={preset=option.id;rate=option.rate.toString();showPresets=false})
                }
            }
        }
        return
    }
    if(expanded){
        DetailHeading(s("Atur simulasi","Edit projection"),"projection-configure"){cancel()}
        ScrollableFormWithPinnedAction(settingsScroll,body={
            ChoiceSegments(listOf(s("Setoran","Deposits"),s("Asumsi","Rates"),s("Target","Goal")),step,
                tag={"projection-step-"+it},role=androidx.compose.ui.semantics.Role.Tab){
                section.value=null
                step=it
            }
            when(step){
                0->Card{
                    Label(s("Modal dan setoran","Capital and savings"),16,true)
                    Label(s("Modal awal (Rp)","Initial balance (IDR)"),13,true,s.muted)
                    Field(initial,s("Modal awal","Initial balance"),"projection-initial",true){initial=it}
                    BareAction(s("Pakai saldo rekening","Use account balances"),Modifier.fillMaxWidth().testTag("projection-use-current")){initial=currentBalance.toString()}
                    Label(s("Setoran per bulan (Rp)","Monthly contribution (IDR)"),13,true,s.muted)
                    Field(contribution,s("Setoran","Contribution"),"projection-contribution",true){contribution=it;seedPeriod=0}
                    Label(s("Rata-rata sisa uang, termasuk bulan berjalan","Average net cash flow including this month"),12,color=s.muted)
                    val presets = listOf(3, 6, 12, -1)
                    ChoiceSegments(presets.map { if (it < 0) s("Semua","All") else it.toString()+s(" bln"," mo") },
                        presets.indexOf(seedPeriod), { "projection-seed-${presets[it]}" },
                        font=12) { index ->
                        val n = presets[index]
                        seedPeriod = n
                        contribution = ledger.averageContribution(if (n < 0) ledger.months.size else n).toString()
                    }
                }
                1->Card{
                    Label(s("Waktu dan pertumbuhan","Time and growth"),16,true)
                    Label(s("Jangka waktu (tahun)","Time horizon (years)"),13,true,s.muted)
                    Field(years,s("0–100 tahun","0–100 years"),"projection-years"){years=it.filter(Char::isDigit).take(3)}
                    val terms=listOf(1,5,10,20)
                    ChoiceSegments(terms.map{it.toString()+s(" th"," yr")},terms.indexOf(years.toIntOrNull()?:-1),
                        tag={"projection-term-"+terms[it]}){years=terms[it].toString()}
                    Label(s("Imbal hasil per tahun (%)","Annual return (%)"),13,true,s.muted)
                    Field(rate,s("Persentase tahunan","Annual %"),"projection-rate"){rate=it.take(9);preset="custom"}
                    CatalogRow(s("Lihat contoh imbal hasil","See example rates"),
                        scenarios.firstOrNull{it.id==preset}?.let{s(it.labelId,it.labelEn)},
                        modifier=Modifier.testTag("projection-return-preset"),open={showPresets=true})
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Label(s("Inflasi tahunan","Annual inflation"),13,true,s.muted,Modifier.weight(1f))
                        Label(inflation.toString()+"%",14,true)
                    }
                    Slider(value=inflation,onValueChange={inflation=(it*2).roundToInt()/2f},valueRange=0f..15f,steps=29,
                        modifier=Modifier.testTag("projection-inflation"),
                        colors=SliderDefaults.colors(thumbColor=s.text,activeTrackColor=s.blue,inactiveTrackColor=s.field))
                }
                else->{
                    Label(s("Target dan alat perhitungan","Goal and calculation tools"),14,color=s.muted)
                    if(projection==null)Label(s("Perbaiki angka untuk membuka semua alat.","Correct invalid values to access all tools."),13,color=s.muted)
                    CompositionLocalProvider(LocalAnalysisSection provides section){
                        if(projection!=null)ProjectionTarget(params){contribution=it;seedPeriod=0;section.value=null;step=0}
                        ReturnReview(ledger,ledger.catalog.portfolios.filter{it.enabled},"returns-projection"){value,total->
                            preset="custom"
                            rate=value
                            if(total!=null)initial=total.toString()
                            section.value=null;step=0
                        }
                        if(projection!=null){
                            InsightFold("projection-to-plan",s("Gunakan untuk target bebas finansial","Use these assumptions in FIRE")){
                                val amount=contribution.ifBlank{"0"}
                                val nominal=rate.replace(',','.')
                                val possible=nominal.toDoubleOrNull()?.let{it in -10.0..30.0}==true && amount.wholeInput(16)
                                Label(s("Setoran, imbal hasil, dan inflasi akan menggantikan angka di simulasi bebas finansial. Saldo dan pengeluaran tetap.",
                                    "Replace the FIRE contribution, return and inflation assumptions. Keep current balances and spending."),14)
                                Label(s.money(amount.toLongOrNull()?:0L)+s(" per bulan"," per month")+" · "+nominal+"% · "+inflation+"%",14,true)
                                if(!possible)Label(s("Periksa setoran dan imbal hasil antara −10% dan 30%.","Check contribution and return between −10% and 30%."),13,color=s.red)
                                Action(s("Gunakan angka ini","Use in FIRE"),Modifier.fillMaxWidth().testTag("projection-send"),enabled=possible){
                                    val base=ledger
                                    model.update{
                                        if(this.ledger!==base || panel!=Panel.Report || report!=ReportKind.InvestmentCalculator || !sectionReady())this
                                        else copy(report=ReportKind.Fire,fireDraft=(fireDraft?:base.fireDraft()).copy(
                                            contribution=amount,returnPct=nominal,inflation=inflation.toString()))
                                    }
                                }
                            }
                        }
                    }
                }
            }
            CatalogGroup{
                CatalogRow(s("Atur ulang simulasi","Reset estimate"),
                    s("Saldo rekening, rata-rata 6 bulan, 10 tahun, hasil 10%, inflasi 3%",
                        "Account balance, 6-month average, 10 years, 10% return, 3% inflation"),
                    modifier=Modifier.testTag("projection-reset"),open={restore(defaults);section.value=null;step=0})
            }
            BareAction(s("Batalkan perubahan","Cancel changes"),Modifier.fillMaxWidth().testTag("projection-cancel")){cancel()}
        },footer={
            if(projection==null){
                Label(when{
                    !params.initialBalance.isFinite() || !params.monthlyContribution.isFinite() ||
                        params.initialBalance>999999999999.0 || params.monthlyContribution>999999999999.0 ->
                        s("Gunakan maksimal 12 digit untuk modal dan setoran.","Use up to 12 digits for initial funds and deposits.")
                    params.years !in 0..100 -> s("Pilih 0 sampai 100 tahun.","Choose 0 to 100 years.")
                    params.annualReturn !in -99.99..100.0 -> s("Gunakan hasil tahunan antara −99,99% dan 100%.","Use an annual return from −99.99% to 100%.")
                    else -> s("Hasil terlalu besar. Kurangi durasi atau nominal.","Result too large. Reduce the duration or amount.")
                },13,color=s.red)
            }
            if(projection!=null)ValuePair(s.money(projection.final.nominal.roundToLong())){
                Label(s("Perkiraan ","Estimate · ")+params.years+s(" tahun"," years"),13,true)
            }
            Action(s("Lihat hasil","View result"),Modifier.fillMaxWidth().testTag("projection-results"),true,projection!=null){
                section.value=null
                expanded=false
            }
        })
        return
    }
    Column(Modifier.fillMaxWidth().fadedScroll(resultScroll),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
        if(projection==null){
            Label(s("Periksa angka simulasi","Check your inputs"),17,true)
            Action(s("Perbaiki angka","Edit values"),Modifier.fillMaxWidth().testTag("projection-configure"),true,!s.masked){begin()}
            return@Column
        }
        val end=projection.final
        val yearsLabel=if(params.years==0)s("Hari ini","Today")else params.years.toString()+s(" tahun lagi"," years from now")
        Card{
            Label(s("Perkiraan nilai investasi","Estimated investment value")+" · "+yearsLabel,14,true,s.muted)
            FittedRollingMoney(end.nominal.roundToLong(),26,modifier=Modifier.testTag("projection-amount-"+s("Nilai nominal","Nominal value")))
            Label(s("Simulasi saja. Saldo rekening tetap.","Estimate only. Account balances stay unchanged."),12,color=s.muted)
            if(projection.nominalGrowth>0 && !s.masked)RatioRail(listOf(end.totalInvested to s.blue,projection.nominalGrowth to s.green))
            ValuePair(s.money(end.totalInvested.roundToLong())){Label(s("Total modal","Total capital"),13,true,s.blue)}
            val resultInk=if(s.masked || projection.nominalGrowth==0.0)s.muted else if(projection.nominalGrowth<0)s.red else s.green
            ValuePair(s.money(projection.nominalGrowth.roundToLong(),true),ink=resultInk){
                Label(s("Hasil di luar modal","Gain on your capital"),13,true,resultInk)
            }
            if(params.years>0)Label(s.money(params.monthlyContribution.roundToLong())+s(" per bulan · "," per month · ")+
                rate+s("% per tahun","% annual return"),13,color=s.muted)
            else Label(s("Durasi nol. Hanya modal awal yang dihitung.","Zero duration. Only starting funds are included."),13,color=s.muted)
            if(s.masked)Label(s("Tampilkan nominal untuk mengubah simulasi.","Show amounts to edit the estimate."),13,color=s.muted)
            else{
                Action(s("Ubah angka simulasi","Edit projection"),Modifier.fillMaxWidth().testTag("projection-configure"),true){begin()}
                BareAction(s("Hitung setoran untuk target","Find required monthly contribution"),
                    Modifier.fillMaxWidth().testTag("projection-goal")){begin(true)}
            }
        }
        if(!s.masked)ProjectionChart(projection)
        Card{
            Label(s("Berapa daya belinya?","What will it buy?"),16,true)
            FittedRollingMoney(end.real.roundToLong(),21,s.blue,modifier=Modifier.testTag("projection-real"))
            Label(s("Setara dengan uang hari ini jika harga naik ","In today’s money if prices rise ")+inflation+
                s("% per tahun. Setoran dihitung tiap akhir bulan. Hasil bisa berubah.","% a year. Deposits are made at month end. Returns can vary."),13,color=s.muted)
        }
        CatalogGroup{
            CatalogRow(s("Bebas finansial","Financial independence"),s("Buka tanpa mengganti angka rencana","Keep the current plan assumptions"),
                glyph=LajurGlyph.Target,modifier=Modifier.testTag("calculator-fire"),open={
                    model.update{if(panel==Panel.Report && report==ReportKind.InvestmentCalculator)copy(report=ReportKind.Fire)else this}
                })
        }
    }
}

@Composable private fun ProjectionChart(projection:InvestmentProjection){
    val s=style
    var metric by rememberReading("InvestmentCalculator.metric"){mutableIntStateOf(1)}
    val labels=listOf(s("Daya beli","Real"),s("Nominal","Nominal"),s("Modal","Capital"))
    val points=remember(projection,metric){projection.points.map{p->when(metric){
        0->p.real
        1->p.nominal
        else->p.totalInvested
    }}}
    Card{
        Label(s("Perkiraan per bulan (Rp)","Monthly estimate (IDR)"),15,true)
        ChoiceSegments(labels,metric,{"projection-metric-$it"}){metric=it}
        if(projection.points.size>1)Label(s("Geser per bulan atau gunakan panah per tahun.","Slide by month or step by year."),12,color=s.muted)
        Label(when(metric){
            0->s("Nilai dalam uang hari ini.","Value in today’s money.")
            1->s("Perkiraan saldo sebelum penyesuaian inflasi.","Estimated balance before inflation adjustment.")
            else->s("Modal awal ditambah semua setoran.","Initial funds plus all deposits.")
        },13,color=s.muted)
        ProjectionTrace("projection-chart",points,labels[metric]){month->
            val point=projection.points[month]
            val paid=point.totalInvested.roundToLong()
            val gain=point.nominal.roundToLong()-paid
            Hairline()
            Label(s("Rincian nominal · ","Nominal amounts · ")+s.elapsedMonths(month),14,true)
            ValuePair(s.money(projection.params.initialBalance.roundToLong())){Label(s("Modal awal","Initial balance"),13)}
            ValuePair(s.money(paid-projection.params.initialBalance.roundToLong()),Modifier.testTag("projection-paid")){
                Label(s("Setoran terkumpul","Deposits to date"),13)
            }
            ValuePair(s.money(paid)){Label(s("Total modal","Total capital"),13,true)}
            ValuePair(s.money(gain,true),Modifier.testTag("projection-gain"),ink=if(gain<0)s.red else if(gain>0)s.green else s.muted){
                Label(s("Hasil di luar modal","Gain on your capital"),13)
            }
            if(metric!=1)ValuePair(s.money(point.nominal.roundToLong())){Label(s("Nilai nominal","Nominal value"),13,true)}
        }
    }
}
