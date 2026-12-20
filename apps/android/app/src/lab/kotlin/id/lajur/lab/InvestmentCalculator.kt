package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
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
    val reduced = LocalReducedMotion.current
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
    val params=remember(initial,contribution,years,rate,inflation) {
        InvestmentProjectionParams(initial.ifEmpty{"0"}.takeIf { it.wholeInput(16) }?.toDoubleOrNull() ?: Double.NaN,
            contribution.ifEmpty{"0"}.takeIf { it.wholeInput(16) }?.toDoubleOrNull() ?: Double.NaN,
            years.ifEmpty{"0"}.toIntOrNull() ?: -1,rate.replace(',','.').toDoubleOrNull() ?: Double.NaN,
            inflation.toDouble())
    }
    val projection=remember(params){projectInvestment(params)}
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
        RevealItem(0) { Card {
            PanelHeading(LajurGlyph.Chart,s("Proyeksi investasi","Investment projection"))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(s.money(initial.toLongOrNull() ?: 0),15,true)
                    Label(s.money(contribution.toLongOrNull() ?: 0)+s(" / bulan", " / month")+" · "+years+s(" tahun"," years"),12,color=s.muted)
                }
                Action(if(expanded)s("Tutup","Close") else s("Atur","Configure"),Modifier.testTag("projection-configure")){expanded=!expanded}
            }
            AnimatedVisibility(expanded,
                enter=if(reduced) androidx.compose.animation.EnterTransition.None else expandVertically()+fadeIn(),
                exit=if(reduced) androidx.compose.animation.ExitTransition.None else shrinkVertically()+fadeOut()) {
                Column(Modifier.fillMaxWidth().padding(top=8.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    ReturnReview(ledger,ledger.catalog.portfolios.filter{it.enabled},"returns-projection"){value,total->
                        preset="custom"
                        rate=value
                        if(total!=null)initial=total.toString()
                    }
                    Label(s("Saldo awal","Initial balance"),13,true,s.muted)
                    Field(initial,s("Saldo awal","Initial balance"),"projection-initial",true){initial=it}
                    Action(s("Gunakan saldo saat ini","Use current balance"),Modifier.fillMaxWidth().testTag("projection-use-current")){initial=currentBalance.toString()}
                    Label(s("Setoran per bulan","Monthly contribution"),13,true,s.muted)
                    Field(contribution,s("Setoran","Contribution"),"projection-contribution",true){contribution=it;seedPeriod=0}
                    Label(s("Rata-rata arus kas bersih","Average net cash flow"),12,color=s.muted)
                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                        listOf(3,6,12,-1).forEach { n ->
                            Box(Modifier.weight(1f).heightIn(min=48.dp).background(if(seedPeriod==n)s.text else s.field,RoundedCornerShape(14.dp))
                                .testTag("projection-seed-"+n).motionSelect(seedPeriod==n) {
                                    seedPeriod=n;contribution=ledger.averageContribution(if(n<0)ledger.months.size else n).toString()
                                }.padding(4.dp),contentAlignment=Alignment.Center) {
                                Label(if(n<0)s("Semua","All") else n.toString()+s(" bln"," mo"),12,true,if(seedPeriod==n)s.actionText else s.text,align=TextAlign.Center)
                            }
                        }
                    }
                    Label(s("Jangka waktu (tahun)","Time horizon (years)"),13,true,s.muted)
                    Field(years,s("0–100 tahun","0–100 years"),"projection-years"){years=it.filter(Char::isDigit).take(3)}
                    Slider(value=(years.toFloatOrNull() ?: 0f).coerceIn(0f,100f),onValueChange={years=it.roundToInt().toString()},
                        valueRange=0f..100f,modifier=Modifier.testTag("projection-years-slider"),
                        colors=SliderDefaults.colors(thumbColor=s.text,activeTrackColor=s.blue,inactiveTrackColor=s.field))
                    Label(s("Asumsi imbal hasil tahunan","Annual return assumption"),13,true,s.muted)
                    CatalogGroup {
                        val picked=scenarios.firstOrNull{it.id==preset}
                        CatalogRow(picked?.let{s(it.labelId,it.labelEn)} ?: s("Kustom","Custom"),rate+"%",glyph=LajurGlyph.Chart,
                            modifier=Modifier.testTag("projection-return-preset"),open={showPresets=!showPresets})
                        if(showPresets) {
                            scenarios.forEach { option->SheetRule();CatalogRow(s(option.labelId,option.labelEn),option.rate.toString()+"%",
                                modifier=Modifier.testTag("projection-preset-"+option.id),open={preset=option.id;rate=option.rate.toString();showPresets=false})}
                            SheetRule();CatalogRow(s("Kustom","Custom"),open={preset="custom";showPresets=false})
                        }
                    }
                    if(preset=="custom") Field(rate,s("Persentase tahunan","Annual %"),"projection-rate"){rate=it.take(9)}
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Label(s("Inflasi tahunan","Annual inflation"),13,true,s.muted,Modifier.weight(1f))
                        Label(inflation.toString()+"%",14,true)
                    }
                    Slider(value=inflation,onValueChange={inflation=(it*2).roundToInt()/2f},valueRange=0f..15f,steps=29,
                        modifier=Modifier.testTag("projection-inflation"),
                        colors=SliderDefaults.colors(thumbColor=s.text,activeTrackColor=s.blue,inactiveTrackColor=s.field))
                }
            }
        } }
        if(projection==null) RevealItem(1) { Card {
            Label(s("Proyeksi di luar rentang","Projection outside range"),15,true)
            Label(s("Periksa nominal, tahun, dan persentase. Hasil harus bisa ditampilkan dengan aman dalam IDR.",
                "Check amounts, years and rates. Results must fit safe IDR display."),13,color=s.muted)
            if(!expanded) Action(s("Ubah asumsi","Edit assumptions"),Modifier.fillMaxWidth()){expanded=true}
        } } else {
            RevealItem(1) { ProjectionSummary(projection) }
            ProjectionTarget(params){contribution=it;seedPeriod=0}
            RevealItem(2) { ProjectionChart(projection) }
            InsightFold("projection-to-plan",s("Bawa asumsi ke rencana FIRE","Use these assumptions in FIRE")){
                val amount=contribution.ifBlank{"0"}
                val nominal=rate.replace(',','.')
                val possible=nominal.toDoubleOrNull()?.let{it in -10.0..30.0}==true && amount.wholeInput(16)
                Label(s("Ganti setoran, imbal hasil, dan inflasi simulasi FIRE. Saldo hari ini dan pengeluaran tetap.",
                    "Replace the FIRE contribution, return and inflation assumptions. Keep current balances and spending."),14)
                Label(s.money(amount.toLongOrNull()?:0L)+s(" per bulan"," per month")+" · "+nominal+"% · "+inflation+"%",14,true)
                if(!possible)Label(s("Periksa setoran dan imbal hasil antara −10% dan 30%.","Check contribution and return between −10% and 30%."),13,color=s.red)
                Action(s("Gunakan di FIRE","Use in FIRE"),Modifier.fillMaxWidth().testTag("projection-send"),enabled=possible){
                    val base=ledger
                    model.update{
                        if(this.ledger!==base || panel!=Panel.Report || report!=ReportKind.InvestmentCalculator || !sectionReady())this
                        else copy(report=ReportKind.Fire,fireDraft=(fireDraft?:base.fireDraft()).copy(
                            contribution=amount,returnPct=nominal,inflation=inflation.toString()))
                    }
                }
            }
        }
        RevealItem(3) { Label(s("Simulasi memakai asumsi tetap dan setoran akhir bulan. Nilai riil memperhitungkan inflasi. Hasil pasar bisa berbeda.",
            "Fixed-assumption scenario, not a market prediction. Contributions are applied at month end; real value is inflation-adjusted."),12,color=s.muted) }
    }
}

@Composable
private fun ProjectionSummary(projection: InvestmentProjection) {
    val s=style
    val p=projection.final
    @Composable fun Value(title:String,amount:Long,subtitle:String,modifier:Modifier=Modifier,tone:Color=s.text) {
        Card(modifier){Label(title,12,color=s.muted);FittedRollingMoney(amount,18,tone,modifier=Modifier.testTag("projection-amount-"+title));Label(subtitle,12,color=s.muted)}
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
    val density=LocalDensity.current
    val measurer=rememberTextMeasurer()
    val pairWidth=(maxWidth-8.dp)/2-32.dp
    val exactStyle=TextStyle(fontSize=13.sp,fontWeight=FontWeight.SemiBold,fontFeatureSettings="tnum")
    val minimumFits=listOf(p.totalInvested,p.nominal).all {
        val pixels=measurer.measure(AnnotatedString(s.money(it.roundToLong())),exactStyle,maxLines=1,softWrap=false).size.width
        pixels<=with(density){pairWidth.toPx()}
    }
    val pair=LocalConfiguration.current.screenWidthDp>=360 && density.fontScale<=1.12f && minimumFits
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)) {
        if(pair) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Value(s("Modal disetor","Invested"),p.totalInvested.roundToLong(),s.money(projection.params.initialBalance.roundToLong())+" + "+s.money(projection.totalContributions.roundToLong()),Modifier.weight(1f).fillMaxHeight())
            Value(s("Nilai nominal","Nominal value"),p.nominal.roundToLong(),s.money(projection.nominalGrowth.roundToLong(),true),Modifier.weight(1f).fillMaxHeight(),if(projection.nominalGrowth>0)s.green else s.text)
        } else {
            Value(s("Modal disetor","Invested"),p.totalInvested.roundToLong(),s.money(projection.params.initialBalance.roundToLong())+" + "+s.money(projection.totalContributions.roundToLong()))
            Value(s("Nilai nominal","Nominal value"),p.nominal.roundToLong(),s.money(projection.nominalGrowth.roundToLong(),true))
        }
        Card {
            PanelHeading(LajurGlyph.Target,s("Nilai riil akhir","Final real value"),s("Setelah inflasi","After inflation"))
            FittedRollingMoney(p.real.roundToLong(),28,if(projection.realGrowth>0)s.green else s.text,modifier=Modifier.testTag("projection-real"))
            Label(s.money(projection.realGrowth.roundToLong(),true)+s(" pertumbuhan riil"," real growth"),13,color=s.muted)
            Label(String.format(if(s.english)java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("id-ID"),"%.1f×",projection.realMultiplier)+
                s(" modal disetor"," invested capital"),13,true)
        }
    }
    }
}

@Composable
private fun ProjectionChart(projection: InvestmentProjection) {
    val s=style
    val pts=projection.points
    var selected by remember { mutableIntStateOf(-1) }
    val index=if(selected<0) pts.lastIndex else selected.coerceIn(0,pts.lastIndex)
    val point=pts[index]
    val ceiling=remember(pts){pts.maxOf{maxOf(it.nominal,it.real,it.totalInvested)}.coerceAtLeast(1.0)}
    Card {
        PanelHeading(LajurGlyph.Gauge,s("Perjalanan nilai","Value over time"))
        Label(s("Bulan ","Month ")+point.month,12,color=s.muted)
        FittedRollingMoney(point.real.roundToLong(),22,s.blue)
        Canvas(Modifier.fillMaxWidth().height(160.dp).testTag("projection-chart")
            .pointerInput(pts.size){detectTapGestures{p->selected=(p.x/size.width*pts.lastIndex).roundToInt().coerceIn(0,pts.lastIndex)}}
            .pointerInput(pts.size){detectDragGestures{change,_->
                selected=(change.position.x/size.width*pts.lastIndex).roundToInt().coerceIn(0,pts.lastIndex);change.consume()
            }}) {
            val h=size.height-12.dp.toPx()
            fun x(i:Int)=if(pts.lastIndex==0)0f else i.toFloat()/pts.lastIndex*size.width
            fun y(v:Double)=h-(v/ceiling*h).toFloat()
            repeat(4){i->val line=h*i/3;drawLine(s.muted.copy(.13f),Offset(0f,line),Offset(size.width,line),1.dp.toPx())}
            fun line(color:Color,value:(Int)->Double){
                val path=Path().apply{moveTo(x(0),y(value(0)));for(i in 1..pts.lastIndex)lineTo(x(i),y(value(i)))}
                if(color==s.blue && pts.size>1) {
                    val fill=Path().apply { addPath(path); lineTo(size.width,h); lineTo(0f,h); close() }
                    drawPath(fill,androidx.compose.ui.graphics.Brush.verticalGradient(listOf(color.copy(.20f),color.copy(0f))))
                }
                drawPath(path,color,style=Stroke(if(color==s.blue)2.4.dp.toPx() else 1.6.dp.toPx(),cap=StrokeCap.Round))
                drawCircle(color,3.dp.toPx(),Offset(x(index),y(value(index))))
            }
            drawLine(s.muted.copy(.5f),Offset(x(index),0f),Offset(x(index),h),1.dp.toPx())
            line(s.muted){pts[it].totalInvested};line(s.green){pts[it].nominal};line(s.blue){pts[it].real}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Label("0",12,color=s.muted);Label(projection.params.years.toString()+s(" thn"," yr"),12,color=s.muted)
        }
        listOf(Triple(s("Modal","Invested"),s.muted,point.totalInvested),Triple(s("Nominal","Nominal"),s.green,point.nominal),Triple(s("Riil","Real"),s.blue,point.real)).forEach{(label,color,value)->
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Box(Modifier.size(8.dp).background(color,CircleShape));Label(label,13,modifier=Modifier.weight(1f));Label(s.money(value.roundToLong()),13,true)
            }
        }
    }
}
