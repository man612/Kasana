package id.lajur.lab

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.FireEstimate
import id.lajur.mobile.FireParams
import id.lajur.mobile.FireTarget
import id.lajur.mobile.estimateFire
import kotlin.math.roundToLong

// Manual assumptions and a local, complete-month ledger seed. No portfolio/provider claims.
internal data class FireDraft(val assets:String,val debts:String,val annual:String,val contribution:String,
    val returnPct:String="8",val inflation:String="3",val withdrawal:String="4",val lean:String="0.75",val fat:String="1.5",
    val barista:String="",val coastYears:String="",val target:FireTarget=FireTarget.Regular,val sources:Set<FireSource> = emptySet()){
    fun params():FireParams?{
        fun String.num()=replace(',','.').toDoubleOrNull()
        if (!assets.wholeInput(16) || !debts.wholeInput(16) || !annual.wholeInput(16) ||
            !contribution.removePrefix("-").wholeInput(16) || (barista.isNotBlank() && !barista.wholeInput())) return null
        return FireParams(assets.num()?:return null,debts.num()?:return null,annual.num()?:return null,
            contribution.num()?:return null,returnPct.num()?:return null,inflation.num()?:return null,withdrawal.num()?:return null,
            lean.num()?:return null,fat.num()?:return null,
            if(barista.isBlank())null else barista.num()?:return null,
            if(coastYears.isBlank())null else (coastYears.toIntOrNull()?.takeIf{it in 1..50}?:return null)*12,target)
    }
}
internal data class FireSeed(val months:Int,val annual:Long?,val contribution:Long,val negative:Boolean)
internal fun Ledger.fireSeed(periods:Int=12):FireSeed{
    require(periods in 3..12)
    // Match complete-month window, discard leading inactive months; no venture adjustment without source data.
    val active=months.drop(1).take(periods).asReversed().dropWhile{it.income==0L&&it.expense==0L}
    if(active.size<3)return FireSeed(active.size,null,0,false)
    val annual=(active.map{it.expense.toDouble()}.average()*12).roundToLong().takeIf{it>0}
    val net=active.map{it.income.toDouble()-it.expense}.average()
    return FireSeed(active.size,annual,net.coerceAtLeast(0.0).roundToLong(),net<0)
}
internal fun Ledger.fireDraft(local: FireSourceSnapshot = fireSources()):FireDraft{
    val seed=fireSeed()
    return FireDraft(local.cashAssets.toString(),local.cashDebt.toString(),
        seed.annual?.toString().orEmpty(),seed.contribution.toString())
}
private fun Style.fireSource(s:FireSource)=when(s){
    FireSource.Portfolio->invoke("Portofolio manual","Manual portfolios")
    FireSource.Venture->invoke("Usaha","Venture")
    FireSource.Vehicle->invoke("Kendaraan","Vehicles")
    FireSource.Loan->invoke("Pinjaman","Dedicated loans")
}
private fun Style.fireTarget(t:FireTarget)=when(t){FireTarget.Lean->invoke("Hemat","Lean");FireTarget.Regular->invoke("Reguler","Regular");FireTarget.Fat->invoke("Leluasa","Fat")}
private fun Style.eta(month:Int?):String=when(month){
    null->invoke("Lebih dari 50 tahun","Beyond 50 years")
    0->invoke("Tercapai","Reached")
    else->listOfNotNull((month/12).takeIf{it>0}?.let{it.toString()+invoke(" th"," yr")},
        (month%12).takeIf{it>0}?.let{it.toString()+invoke(" bln"," mo")}).joinToString(" ")
}
private fun safeMoney(v:Double)=v.coerceIn(-9e15,9e15).roundToLong()
@Composable private fun FireLine(plan:FireEstimate){
    val s=style
    val horizon=(plan.eta?.coerceAtLeast(12)?:600).coerceAtMost(600)
    val points=plan.series.take(horizon+1)
    val low=minOf(0.0,points.minOrNull()?:0.0)
    val high=maxOf(plan.target,points.maxOrNull()?:plan.target,low+1)
    val reveal=rememberReveal(plan,Motion.PlanDuration)
    Canvas(Modifier.fillMaxWidth().height(110.dp).testTag("fire-chart")){
        fun y(v:Double)=(size.height-((v-low)/(high-low)*size.height).toFloat()).coerceIn(0f,size.height)
        fun x(i:Int)=i.toFloat()/horizon*size.width
        val targetY=y(plan.target).coerceAtLeast(1.dp.toPx())
        drawLine(s.muted,Offset(0f,targetY),Offset(size.width,targetY),1.dp.toPx(),pathEffect=PathEffect.dashPathEffect(floatArrayOf(8f,6f)))
        val path=Path()
        points.forEachIndexed{i,v->if(i==0)path.moveTo(x(i),y(v))else path.lineTo(x(i),y(v))}
        val fill=Path().apply {
            addPath(path)
            lineTo(x(points.lastIndex),size.height)
            lineTo(0f,size.height)
            close()
        }
        val brush=androidx.compose.ui.graphics.Brush.verticalGradient(listOf(s.blue.copy(.25f),s.blue.copy(0f)))
        clipRect(right=size.width*Motion.smooth(reveal.value)) {
            drawPath(fill,brush)
            drawPath(path,s.blue,style=Stroke(2.3.dp.toPx()))
            if(points.isNotEmpty())drawCircle(s.blue,3.dp.toPx(),Offset(x(points.lastIndex),y(points.last())))
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Label(s("Sekarang","Now"),12,color=s.muted)
        Label(s("┄ Target","┄ Target"),12,color=s.muted)
        Label(s.eta(horizon),12,color=s.muted)
    }
}
@Composable internal fun FirePanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    var lookback by rememberReading("FirePanel.lookback"){mutableIntStateOf(12)}
    val seed=remember(ledger,lookback){ledger.fireSeed(lookback)}
    val marks=remember(ledger){ledger.investmentMarks(ledger.asOf)}
    val local=remember(ledger){ledger.fireSources(marks)}
    val initial=remember(ledger){ledger.fireDraft(local)}
    val draft=session.fireDraft?:initial
    fun edit(change:FireDraft.()->FireDraft)=model.update{copy(fireDraft=(fireDraft?:initial).change())}
    val params=remember(draft){draft.params()}
    val plan=remember(params){params?.let(::estimateFire)}
    val overview=rememberScrollState()
    var assumptions by rememberReading("FirePanel.assumptions"){mutableStateOf(false)}
    val field=rememberReading("FirePanel.field"){mutableStateOf<String?>(null)}
    val sourceOpen=field.value=="source"
    val title=s("Atur angka simulasi","Edit assumptions")
    if(assumptions) {
        androidx.activity.compose.BackHandler {
            if(field.value!=null) field.value=null else assumptions=false
        }
        DetailHeading(title,"fire-return-overview") {
            field.value=null
            assumptions=false
        }
        Column(Modifier.fillMaxWidth().fadedScroll(rememberScrollState()),
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
            Card {
                Label(s("Saldo awal","Starting balance"),16,true)
                Label(s("Angka ini hanya untuk simulasi. Saldo rekening tetap.","These figures only affect the simulation. Account balances stay unchanged."),13,color=s.muted)
                Label(s("Aset likuid (IDR)","Liquid assets (IDR)"),13,true)
                Field(draft.assets,s("Aset","Assets"),"fire-assets",true,18){edit{copy(assets=it)}}
                Label(s("Kewajiban tetap (IDR)","Fixed liabilities (IDR)"),13,true)
                Field(draft.debts,s("Kewajiban","Liabilities"),"fire-debt",true,18){edit{copy(debts=it)}}
                DetailChoice(s("Sumber saldo","Balance sources"),
                    if(draft.sources.isEmpty())s("Akun lokal","Local accounts")else s("Akun lokal + ","Local accounts + ")+draft.sources.size,
                    Modifier.testTag("fire-source-choice"),icon=LajurGlyph.Wallet,expanded=sourceOpen){field.value=if(sourceOpen)null else "source"}
                MotionVisibility(sourceOpen,follow=true){
                    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
                        CatalogGroup(picker=true){
                            CatalogRow(s("Akun lokal","Local accounts"),s("Aset dan kewajiban","Assets and liabilities"),local.cashAssets-local.cashDebt)
                            FireSource.entries.forEach{source->
                                val value=local.value(source)
                                SheetRule()
                                CatalogRow(s.fireSource(source),if(value==null)s("Valuasi belum lengkap","Valuation incomplete")else null,
                                    value,selected=source in draft.sources,multiple=true,modifier=Modifier.testTag("fire-source-"+source.name),
                                    open=if(value!=null||source in draft.sources)({edit{copy(sources=if(source in sources)sources-source else sources+source)}})else null)
                            }
                        }
                        val gaps = marks.filter { it.value==null }
                        if (gaps.isNotEmpty()) {
                            val names = gaps.take(4).joinToString { if(it.missing.isEmpty()) it.title else it.title+" ("+it.missing.take(3).joinToString()+")" }
                            Label(s("Lengkapi harga atau valuasi untuk ","Complete prices or valuations for ")+names+
                                if(gaps.size>4) " +"+(gaps.size-4) else "",12,color=s.red,modifier=Modifier.testTag("fire-missing"))
                        }
                        Label(s("Portofolio dan pendanaan usaha disimpan terpisah dari jurnal. Pilih hanya aset yang belum dihitung di rekening agar tidak ganda. Kendaraan bukan aset likuid otomatis.","Portfolio and venture books are separate from the journal. Select only assets not already counted in accounts. Vehicles are not automatically liquid."),12,color=s.muted)
                        if(local.assumptions(draft.sources)==null)Label(s("Valuasi belum lengkap atau total melewati batas simulasi.","Valuation incomplete or total exceeds simulation bounds."),12,color=s.red)
                    }
                }
                Action(if(draft.sources.isEmpty())s("Gunakan saldo akun lokal","Use local account balances")else s("Gunakan saldo sumber terpilih","Use selected source balances"),Modifier.fillMaxWidth().testTag("fire-use-balance"),enabled=local.assumptions(draft.sources)!=null){
                    local.assumptions(draft.sources)?.let{(a,d)->edit{copy(assets=a.toString(),debts=d.toString())}}
                }
            }
            Card {
                Label(s("Arus kas","Cash flow"),16,true)
                Label(s("Pengeluaran per tahun (IDR)","Annual spending (IDR)"),13,true)
                Field(draft.annual,s("Pengeluaran","Spending"),"fire-annual",true,18){edit{copy(annual=it)}}
                Label(s("Arus dana bulanan (IDR)","Monthly contributions (IDR)"),13,true)
                val withdraw=draft.contribution.startsWith("-")
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Action(s("Setoran","Deposit"),Modifier.weight(1f),!withdraw){edit{copy(contribution=contribution.removePrefix("-").ifBlank{"0"})}}
                    Action(s("Penarikan","Withdrawal"),Modifier.weight(1f),withdraw){edit{copy(contribution="-"+contribution.removePrefix("-").ifBlank{"0"})}}
                }
                Field(draft.contribution.removePrefix("-"),if(withdraw)s("Penarikan","Withdrawal")else s("Setoran","Contribution"),"fire-contribution",true,18){
                    value->edit{copy(contribution=(if(withdraw)"-"else "")+value)}
                }
                InsightFold("fire-history",s("Rentang arus kas","Cash flow history"),group=field){
                    for(n in listOf(3,6,12))CatalogRow(n.toString()+s(" bulan terakhir"," recent months"),
                        selected=lookback==n,modifier=Modifier.testTag("fire-lookback-"+n),open={lookback=n})
                    Label(seed.annual?.let{s("Pengeluaran setahun ","Annual expenses ")+s.money(it)}
                        ?:s("Perlu tiga bulan lengkap dan pengeluaran.","Needs three full months and expenses."),13)
                }
                InsightFold("fire-history-details",s("Bulan yang dihitung","Included months"),group=field){
                    for(m in ledger.months.drop(1).take(seed.months)){
                        CatalogRow(s.month(m.month),s("Masuk ","In ")+s.money(m.income)+" · "+s("Keluar ","Out ")+s.money(m.expense),
                            modifier=Modifier.testTag("fire-month-"+m.month),open={
                                val ref=session.ledger
                                model.update{if(this.ledger!==ref || panel!=Panel.Report || report!=ReportKind.Fire || !sectionReady())this
                                    else openJournal(JournalFilter(cashOnly=true,from=m.month.atDay(1),until=m.month.atEndOfMonth()))}
                            })
                    }
                }
                Action(s("Gunakan arus kas ","Use cash flow ")+seed.months+s(" bulan lengkap"," complete months"),
                    Modifier.fillMaxWidth().testTag("fire-use-cashflow"),enabled=seed.annual!=null){edit{copy(annual=seed.annual.toString(),contribution=seed.contribution.toString())}}
                if(seed.negative)Label(s("Arus kas bersih historis negatif; setoran otomatis dibatasi ke nol.","Historical cash flow is negative; automatic contribution is clamped to zero."),12,color=s.muted)
            }
            Card {
                Label(s("Asumsi tahunan","Annual assumptions"),16,true)
                Label(s("Imbal hasil nominal (%)","Nominal return (%)"),13,true)
                Field(draft.returnPct,"-10 – 30","fire-return"){edit{copy(returnPct=it.take(6))}}
                Label(s("Inflasi (%)","Inflation (%)"),13,true)
                Field(draft.inflation,"0 – 15","fire-inflation"){edit{copy(inflation=it.take(6))}}
                Label(s("Tingkat penarikan tahunan (%)","Annual withdrawal rate (%)"),13,true)
                Field(draft.withdrawal,"1 – 10","fire-withdrawal"){edit{copy(withdrawal=it.take(6))}}
                Label(s("Pengali hemat / leluasa","Lean / Fat multiplier"),13,true)
                Field(draft.lean,"0.25 – 1","fire-lean"){edit{copy(lean=it.take(6))}}
                Field(draft.fat,"1 – 3","fire-fat"){edit{copy(fat=it.take(6))}}
                Label(s("Penghasilan Barista per bulan (opsional)","Barista monthly income (optional)"),13,true)
                Field(draft.barista,"IDR","fire-barista",true,18){edit{copy(barista=it)}}
                Label(s("Coast: jangka waktu tanpa setoran (tahun, opsional)","Coast: years without contributions (optional)"),13,true)
                Field(draft.coastYears,"1 – 50","fire-coast"){edit{copy(coastYears=it.filter(Char::isDigit).take(2))}}
                if(plan==null)Label(s("Periksa batas dan format masukan.","Check input ranges and format."),13,color=s.red)
            }
        }
        return
    }
    Column(Modifier.fillMaxWidth().fadedScroll(overview),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        RevealItem(1){Card{
            PanelHeading(LajurGlyph.Target,s("Target dana","Target fund"),s.fireTarget(draft.target))
            if(plan==null){
                Label(s("Atur pengeluaran tahunan","Set annual spending"),19,true)
                Label(s("Lengkapi asumsi yang valid untuk menghitung target.","Complete valid assumptions to calculate the target."),12,color=s.muted)
            }else{
                FittedRollingMoney(safeMoney(plan.target),28)
                val fraction=plan.progress.coerceIn(0.0,1.0)
                RatioRail(listOf(fraction to s.blue,(1.0-fraction) to s.field))
                ValuePair(((fraction*100).toInt()).toString()+"%",ink=s.blue){
                    Label(s("Progres dana","Goal funded"),12,color=s.muted)
                }
                ValuePair(s.money(safeMoney((plan.target-plan.balance).coerceAtLeast(0.0)))){
                    Label(s("Sisa menuju target","Remaining to target"),13,true)
                }
                FireLine(plan)
                Hairline()
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    Column(Modifier.weight(1f)){
                        Label(s("Dana awal","Starting funds"),12,color=s.muted)
                        FittedRollingMoney(safeMoney(plan.balance),19)
                    }
                    Column(Modifier.weight(1f)){
                        Label(s("Estimasi waktu","Estimated time"),12,color=s.muted)
                        Label(s.eta(plan.eta),20,true)
                    }
                }
                if(plan.rangeEarly!=null)ValuePair(s.eta(plan.rangeEarly)+" – "+s.eta(plan.rangeLate),size=12) {
                    Label(s("Rentang hasil ±2 poin","Real return ±2 pts"),12,color=s.muted)
                }
                if(plan.realAnnual<=0)Label(s("Imbal hasil belum melampaui inflasi.","Real return is not positive."),13,color=s.red)
                plan.requiredMonthly20Years?.let{required->
                    Label(s("Setoran per bulan untuk target 20 tahun","Monthly contribution to reach target in 20 years"),12,color=s.muted)
                    FittedRollingMoney(safeMoney(required),21)
                }
                Label(s("Perkiraan pendapatan bulanan saat ini","Monthly income from current balance (assumption)"),12,color=s.muted)
                FittedRollingMoney(safeMoney(plan.monthlyIncome),20)
            }
            CatalogRow(title,glyph=LajurGlyph.Sliders,
                modifier=Modifier.testTag("fire-configure"),open={assumptions=true})
        }}
        RevealItem(2){Card{
            PanelHeading(LajurGlyph.Layers,s("Skenario target","Target scenarios"))
            FireTarget.entries.forEach{t->
                val amount=plan?.targets?.get(t)
                CatalogRow(s.fireTarget(t),plan?.let{s.eta(it.targetMonths[t])},amount=amount?.let(::safeMoney),
                    selected=t==draft.target,modifier=Modifier.testTag("fire-target-"+t.name),open={edit{copy(target=t)}})
            }
            plan?.baristaTarget?.let{CatalogRow("Barista",s.eta(plan.baristaEta),safeMoney(it))}
            plan?.coastTarget?.let{CatalogRow("Coast",s.eta(plan.coastEta),safeMoney(it))}
        }}
        if(plan!=null){
            RevealItem(4){Card{
                PanelHeading(LajurGlyph.Target,s("Tahapan","Milestones"))
                plan.milestones.forEachIndexed{i,m->
                    if(i>0)SheetRule()
                    CatalogRow(m.percent.toString()+"%",s.eta(m.hitMonth),safeMoney(m.amount))
                }
            }}
        }
        Label(s("Simulasi dalam rupiah hari ini, bukan jaminan hasil. Pilih sendiri apakah portofolio, usaha, kendaraan dan pinjaman ikut dihitung. Transaksi tetap sama.",
            "Simulation in today's IDR, not a guaranteed return. Portfolio, venture, vehicles and loans may be included explicitly from local balances. No ledger balances are modified."),12,color=s.muted)
    }
}
