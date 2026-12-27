package id.lajur.lab

import androidx.compose.foundation.layout.*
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

@Composable
internal fun InvestmentCalculator(ledger: Ledger,model:LabModel) {
    val s = style
    val currentBalance=ledger.balances.values.sum().coerceAtLeast(0L)
    var initial by rememberReading("InvestmentCalculator.initial"){ mutableStateOf(currentBalance.toString()) }
    var contribution by rememberReading("InvestmentCalculator.contribution"){ mutableStateOf(ledger.averageContribution(6).toString()) }
    var years by rememberReading("InvestmentCalculator.years"){ mutableStateOf("10") }
    var rate by rememberReading("InvestmentCalculator.rate"){ mutableStateOf("10") }
    var inflation by rememberReading("InvestmentCalculator.inflation"){ mutableFloatStateOf(3f) }
    var seedPeriod by rememberReading("InvestmentCalculator.seedPeriod"){ mutableIntStateOf(6) }
    var preset by rememberReading("InvestmentCalculator.preset"){ mutableStateOf("sp500") }
    var expanded by rememberReading("InvestmentCalculator.expanded"){ mutableStateOf(false) }
    var showPresets by rememberReading("InvestmentCalculator.showPresets"){ mutableStateOf(false) }
    androidx.activity.compose.BackHandler(expanded){if(showPresets)showPresets=false else expanded=false}
    val params=remember(initial,contribution,years,rate,inflation) {
        InvestmentProjectionParams(initial.ifEmpty{"0"}.takeIf { it.wholeInput(16) }?.toDoubleOrNull() ?: Double.NaN,
            contribution.ifEmpty{"0"}.takeIf { it.wholeInput(16) }?.toDoubleOrNull() ?: Double.NaN,
            years.ifEmpty{"0"}.toIntOrNull() ?: -1,rate.replace(',','.').toDoubleOrNull() ?: Double.NaN,
            inflation.toDouble())
    }
    val projection=remember(params){projectInvestment(params)}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        if(expanded){
            DetailHeading(s("Atur simulasi","Edit projection"),"projection-configure"){
                expanded=false
                showPresets=false
            }
            Card{
                Label(s("1. Uang yang diinvestasikan","1. Money invested"),16,true)
                Label(s("Simulasi ini tidak memindahkan uang.","No money is transferred."),13,color=s.muted)
                Label(s("Saldo awal","Initial balance"),13,true,s.muted)
                Field(initial,s("Saldo awal","Initial balance"),"projection-initial",true){initial=it}
                Action(s("Gunakan saldo saat ini","Use current balance"),Modifier.fillMaxWidth().testTag("projection-use-current")){initial=currentBalance.toString()}
                Label(s("Setoran per bulan","Monthly contribution"),13,true,s.muted)
                Field(contribution,s("Setoran","Contribution"),"projection-contribution",true){contribution=it;seedPeriod=0}
                Label(s("Isi dari rata-rata sisa uang per bulan","Average net cash flow"),12,color=s.muted)
                val presets = listOf(3, 6, 12, -1)
                ChoiceSegments(presets.map { if (it < 0) s("Semua","All") else it.toString()+s(" bln"," mo") },
                    presets.indexOf(seedPeriod), { "projection-seed-${presets[it]}" },
                    font=12) { index ->
                    val n = presets[index]
                    seedPeriod = n
                    contribution = ledger.averageContribution(if (n < 0) ledger.months.size else n).toString()
                }
            }
            Card{
                Label(s("2. Durasi dan pertumbuhan","2. Duration and growth"),16,true)
                Label(s("Jangka waktu (tahun)","Time horizon (years)"),13,true,s.muted)
                Field(years,s("0–100 tahun","0–100 years"),"projection-years"){years=it.filter(Char::isDigit).take(3)}
                Slider(value=(years.toFloatOrNull() ?: 0f).coerceIn(0f,100f),onValueChange={years=it.roundToInt().toString()},
                    valueRange=0f..100f,modifier=Modifier.testTag("projection-years-slider"),
                    colors=SliderDefaults.colors(thumbColor=s.text,activeTrackColor=s.blue,inactiveTrackColor=s.field))
                Label(s("Asumsi imbal hasil tahunan","Annual return assumption"),13,true,s.muted)
                val picked=scenarios.firstOrNull{it.id==preset}
                Label(s("Contoh persentase tetap untuk simulasi. Tidak mengikuti harga pasar.",
                    "Fixed examples for this calculation. No live market data."),13,color=s.muted)
                if(!showPresets) CatalogRow(picked?.let{s(it.labelId,it.labelEn)} ?: s("Kustom","Custom"),rate+"%",
                    glyph=LajurGlyph.Chart,modifier=Modifier.testTag("projection-return-preset"),open={showPresets=true})
                else {
                    DetailHeading(s("Pilih asumsi","Choose assumption"),"projection-return-back"){showPresets=false}
                    CatalogGroup(picker=true){
                        scenarios.forEach { option->CatalogRow(s(option.labelId,option.labelEn),option.rate.toString()+"%",
                            selected=option.id==preset,modifier=Modifier.testTag("projection-preset-"+option.id),open={preset=option.id;rate=option.rate.toString();showPresets=false})}
                        CatalogRow(s("Kustom","Custom"),selected=preset=="custom",open={preset="custom";showPresets=false})
                    }
                }
                if(!showPresets && preset=="custom") Field(rate,s("Persentase tahunan","Annual %"),"projection-rate"){rate=it.take(9)}
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                    Label(s("Inflasi tahunan","Annual inflation"),13,true,s.muted,Modifier.weight(1f))
                    Label(inflation.toString()+"%",14,true)
                }
                Slider(value=inflation,onValueChange={inflation=(it*2).roundToInt()/2f},valueRange=0f..15f,steps=29,
                    modifier=Modifier.testTag("projection-inflation"),
                    colors=SliderDefaults.colors(thumbColor=s.text,activeTrackColor=s.blue,inactiveTrackColor=s.field))
            }
            ReturnReview(ledger,ledger.catalog.portfolios.filter{it.enabled},"returns-projection"){value,total->
                preset="custom"
                rate=value
                if(total!=null)initial=total.toString()
            }
            if(projection!=null){
                ProjectionTarget(params){contribution=it;seedPeriod=0}
                Action(s("Lihat hasil","View result"),Modifier.fillMaxWidth().testTag("projection-results"),true){
                    expanded=false
                    showPresets=false
                }
            }
        }else{
            Card{
                Label(s("Perkiraan setelah ","Estimate after ")+years.ifBlank{"0"}+s(" tahun"," years"),16,true)
                if(projection!=null){
                    val end=projection.final
                    Label(s("Nilai nominal","Nominal value"),13,color=s.muted)
                    FittedRollingMoney(end.nominal.roundToLong(),25,modifier=Modifier.testTag("projection-amount-"+s("Nilai nominal","Nominal value")))
                    ValuePair(s.money(end.totalInvested.roundToLong())){Label(s("Total modal","Total invested"),13)}
                    ValuePair(s.money(projection.nominalGrowth.roundToLong(),true),ink=if(projection.nominalGrowth<0)s.red else s.green){
                        Label(s("Hasil investasi","Investment gain"),13)
                    }
                    Hairline()
                    Label(s("Daya beli setelah inflasi","Inflation-adjusted value"),13,color=s.muted)
                    FittedRollingMoney(end.real.roundToLong(),21,s.blue,modifier=Modifier.testTag("projection-real"))
                    Label(s("Setara dengan uang hari ini jika inflasi ","In today's money at ")+inflation+s("% per tahun.","% annual inflation."),13,color=s.muted)
                }
                Action(s("Atur simulasi","Edit projection"),Modifier.fillMaxWidth().testTag("projection-configure")){
                    expanded=true
                }
            }
            if(projection!=null){
                ProjectionChart(projection)
                Card{
                    Label(s("Dasar perhitungan","How this was calculated"),16,true)
                    ValuePair(s.money(params.initialBalance.roundToLong())){Label(s("Modal awal","Initial balance"),13)}
                    ValuePair(s.money(params.monthlyContribution.roundToLong())){Label(s("Setoran akhir bulan","End-of-month deposit"),13)}
                    ValuePair(rate+"%"){Label(s("Imbal hasil tahunan","Annual return"),13)}
                    ValuePair(s.money(projection.realGrowth.roundToLong(),true)){Label(s("Daya beli akhir dikurangi modal","Final purchasing power minus capital"),13)}
                    Label(s("Asumsi tetap. Hasil investasi bisa berbeda.","Fixed assumptions. Actual returns may differ."),13,color=s.muted)
                }
                ProjectionTarget(params){contribution=it;seedPeriod=0}
            }
        }
        if(projection==null){
            Card{
                Label(s("Periksa angka simulasi","Check your inputs"),15,true)
                Label(when{
                    !params.initialBalance.isFinite() || !params.monthlyContribution.isFinite() ||
                        params.initialBalance>999999999999.0 || params.monthlyContribution>999999999999.0 ->
                        s("Gunakan maksimal 12 digit untuk modal dan setoran.","Use up to 12 digits for initial funds and deposits.")
                    params.years !in 0..100 -> s("Pilih 0 sampai 100 tahun.","Choose 0 to 100 years.")
                    params.annualReturn !in -99.99..100.0 -> s("Gunakan hasil tahunan antara −99,99% dan 100%.","Use an annual return from −99.99% to 100%.")
                    else -> s("Hasil terlalu besar. Kurangi durasi atau nominal.","Result too large. Reduce the duration or amount.")
                },13,color=s.red)
            }
        }else{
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

@Composable private fun ProjectionChart(projection:InvestmentProjection){
    val s=style
    var metric by rememberReading("InvestmentCalculator.metric"){mutableIntStateOf(0)}
    val labels=listOf(s("Daya beli","Real"),s("Nominal","Nominal"),s("Modal","Capital"))
    val points=remember(projection,metric){projection.points.map{p->when(metric){
        0->p.real
        1->p.nominal
        else->p.totalInvested
    }}}
    Card{
        Label(s("Perubahan tiap bulan","Monthly values"),16,true)
        ChoiceSegments(labels,metric,{"projection-metric-$it"}){metric=it}
        Label(when(metric){
            0->s("Nilai dalam uang hari ini.","Value in today’s money.")
            1->s("Perkiraan saldo sebelum penyesuaian inflasi.","Estimated balance before inflation adjustment.")
            else->s("Modal awal ditambah semua setoran.","Initial funds plus all deposits.")
        },13,color=s.muted)
        ProjectionTrace("projection-chart",points,labels[metric])
    }
}
