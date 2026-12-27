package id.lajur.lab

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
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
    null->invoke("Belum tercapai dalam 50 tahun","Not reached in 50 years")
    0->invoke("Tercapai","Reached")
    else->listOfNotNull((month/12).takeIf{it>0}?.let{it.toString()+invoke(" th"," yr")},
        (month%12).takeIf{it>0}?.let{it.toString()+invoke(" bln"," mo")}).joinToString(" ")
}
internal fun FireEstimate.monthlyCost(level:FireTarget):Long =
    (targets.getValue(level)*params.withdrawalPct/1200).roundToLong()

private fun Style.fireLimit(d:FireDraft):String{
    fun String.valid(low:Double,high:Double)=replace(',','.').toDoubleOrNull()?.let{it in low..high}==true
    fun String.money()=wholeInput(12)
    return when{
        !d.assets.money() || !d.debts.money()->invoke("Periksa dana dan utang (maksimal 12 digit).","Check assets and debt (up to 12 digits).")
        !d.annual.money() || d.annual.toLong()==0L->invoke("Isi biaya hidup setahun lebih dari nol, maksimal 12 digit.","Enter positive annual spending, up to 12 digits.")
        !d.contribution.removePrefix("-").money()->invoke("Isi setoran atau penarikan bulanan, maksimal 12 digit.","Enter a monthly deposit or withdrawal, up to 12 digits.")
        !d.returnPct.valid(-10.0,30.0)->invoke("Imbal hasil harus antara −10% dan 30%.","Return must be between −10% and 30%.")
        !d.inflation.valid(0.0,15.0)->invoke("Inflasi harus antara 0% dan 15%.","Inflation must be between 0% and 15%.")
        !d.withdrawal.valid(1.0,10.0)->invoke("Penarikan harus antara 1% dan 10%.","Withdrawal must be between 1% and 10%.")
        !d.lean.valid(.25,1.0) || !d.fat.valid(1.0,3.0)->invoke("Pengali Hemat 0,25–1 dan Leluasa 1–3.","Lean multiplier 0.25–1 and Fat multiplier 1–3.")
        d.barista.isNotBlank() && !d.barista.money()->invoke("Penghasilan sampingan maksimal 12 digit.","Side income supports up to 12 digits.")
        else->invoke("Periksa jangka waktu tanpa setoran (1–50 tahun).","Check the time without deposits (1–50 years).")
    }
}

private fun safeMoney(v:Double)=v.coerceIn(-9e15,9e15).roundToLong()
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
    var original by rememberReading("FirePanel.original",ledger){mutableStateOf<FireDraft?>(null)}
    fun cancel(){
        model.update{if(this.ledger===ledger && report==ReportKind.Fire)copy(fireDraft=original)else this}
        field.value=null
        assumptions=false
    }
    if(s.masked){
        Label(s("Tampilkan nominal untuk melihat biaya hidup, target dan perkiraan waktu.","Show amounts to view living costs, targets and timing."),14)
        if(assumptions)BareAction(s("Batal","Cancel"),Modifier.fillMaxWidth()){cancel()}
        return
    }
    if(assumptions) {
        androidx.activity.compose.BackHandler {
            if(field.value!=null) field.value=null else cancel()
        }
        DetailHeading(title,"fire-return-overview"){cancel()}
        ScrollableFormWithPinnedAction(rememberScrollState(),body={
            Card {
                Label(s("1. Dana awal","1. Starting funds"),16,true)
                Label(s("Angka ini hanya untuk simulasi. Saldo rekening tetap.","These figures only affect the simulation. Account balances stay unchanged."),13,color=s.muted)
                Label(s("Dana yang bisa dipakai (Rp)","Liquid assets (IDR)"),13,true)
                Field(draft.assets,s("Aset","Assets"),"fire-assets",true,18){edit{copy(assets=it)}}
                Label(s("Utang yang harus dibayar (Rp)","Fixed liabilities (IDR)"),13,true)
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
                Label(s("2. Biaya hidup dan tabungan","2. Spending and savings"),16,true)
                Label(s("Biaya hidup Reguler per tahun (Rp)","Annual Regular spending (IDR)"),13,true)
                Field(draft.annual,s("Pengeluaran","Spending"),"fire-annual",true,18){edit{copy(annual=it)}}
                draft.annual.toLongOrNull()?.takeIf{it in 1L..999999999999L}?.let{
                    ValuePair(s.money((it/12.0).roundToLong())){Label(s("Reguler per bulan","Regular per month"),13,color=s.muted)}
                }
                Label(s("Arus dana per bulan (Rp)","Monthly cash flow (IDR)"),13,true)
                val withdraw=draft.contribution.startsWith("-")
                ChoiceSegments(listOf(s("Setoran","Deposit"),s("Penarikan","Withdrawal")),if(withdraw)1 else 0,
                    tag={"fire-direction-$it"}){i->
                    edit{copy(contribution=(if(i==1)"-" else "")+contribution.removePrefix("-").ifBlank{"0"})}
                }
                Field(draft.contribution.removePrefix("-"),if(withdraw)s("Penarikan","Withdrawal")else s("Setoran","Contribution"),"fire-contribution",true,18){
                    value->edit{copy(contribution=(if(withdraw)"-"else "")+value)}
                }
                InsightFold("fire-history",s("Gunakan riwayat berapa bulan?","Cash flow history"),group=field){
                    val lengths=listOf(3,6,12)
                    ChoiceSegments(lengths.map{it.toString()+s(" bln"," mo")},lengths.indexOf(lookback),
                        tag={"fire-lookback-"+lengths[it]}){lookback=lengths[it]}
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
                Label(s("3. Asumsi tahunan","3. Annual assumptions"),16,true)
                Label(s("Imbal hasil nominal (%)","Nominal return (%)"),13,true)
                Field(draft.returnPct,"-10 – 30","fire-return"){edit{copy(returnPct=it.take(6))}}
                Label(s("Inflasi (%)","Inflation (%)"),13,true)
                Field(draft.inflation,"0 – 15","fire-inflation"){edit{copy(inflation=it.take(6))}}
                Label(s("Tingkat penarikan tahunan (%)","Annual withdrawal rate (%)"),13,true)
                Field(draft.withdrawal,"1 – 10","fire-withdrawal"){edit{copy(withdrawal=it.take(6))}}
                Label(s("Pengali biaya hidup hemat","Lean / Fat multiplier"),13,true)
                Field(draft.lean,"0.25 – 1","fire-lean"){edit{copy(lean=it.take(6))}}
                Label(s("Pengali biaya hidup leluasa","Higher spending multiplier"),13,true)
                Field(draft.fat,"1 – 3","fire-fat"){edit{copy(fat=it.take(6))}}
                Label(s("Penghasilan sampingan per bulan (opsional)","Barista monthly income (optional)"),13,true)
                Field(draft.barista,"IDR","fire-barista",true,18){edit{copy(barista=it)}}
                Label(s("Tahun tanpa setoran (opsional)","Coast: years without contributions (optional)"),13,true)
                Field(draft.coastYears,"1 – 50","fire-coast"){edit{copy(coastYears=it.filter(Char::isDigit).take(2))}}
            }
            CatalogGroup{
                CatalogRow(s("Atur ulang simulasi","Reset estimate"),
                    s("Gunakan akun lokal, riwayat lengkap hingga 12 bulan dan asumsi awal.",
                        "Use local balances, up to 12 complete months and default assumptions."),
                    modifier=Modifier.testTag("fire-reset"),open={
                        edit{initial}
                        lookback=12
                        field.value=null
                    })
            }
            BareAction(s("Batalkan perubahan","Cancel changes"),Modifier.fillMaxWidth().testTag("fire-cancel")){cancel()}
        },footer={
            if(plan==null)Label(s.fireLimit(draft),13,color=s.red,modifier=Modifier.testTag("fire-error"))
            else ValuePair(s.money(plan.monthlyCost(draft.target))){Label(s.fireTarget(draft.target)+s(" per bulan"," per month"),13,true)}
            Action(s("Lihat hasil","View result"),Modifier.fillMaxWidth().testTag("fire-results"),true,plan!=null){
                field.value=null
                assumptions=false
            }
        })
        return
    }
    Column(Modifier.fillMaxWidth().fadedScroll(overview),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        val targets=FireTarget.entries
        Label(s("Pilih gaya hidup","Choose spending level"),14,true)
        ChoiceSegments(targets.map{s.fireTarget(it)},targets.indexOf(draft.target),
            tag={"fire-target-"+targets[it].name}){i->if(targets[i]!=draft.target)edit{copy(target=targets[i])}}
        Card{
            if(plan==null){
                Label(s("Lengkapi angka simulasi","Complete your assumptions"),18,true)
                Label(s("Isi biaya hidup setahun dan periksa rentang angka.","Enter annual spending and check the ranges."),13,color=s.muted)
            }else{
                Label(s("Biaya hidup per bulan","Monthly living costs")+" · "+s.fireTarget(draft.target),14,true,s.muted)
                FittedRollingMoney(plan.monthlyCost(draft.target),25,modifier=Modifier.testTag("fire-monthly"))
                val fraction=plan.progress.coerceIn(0.0,1.0)
                RatioRail(listOf(fraction to s.blue,(1.0-fraction) to s.field))
                ValuePair(s.money(safeMoney(plan.balance))){
                    Label(s("Dana bersih","Net funds")+" · "+(fraction*100).toInt()+"%",13,true)
                }
                ValuePair(s.money(safeMoney(plan.target))){Label(s("Target dana","Target fund"),13,color=s.muted)}
                if(plan.balance<plan.target)ValuePair(s.money(safeMoney(plan.target-plan.balance)),ink=s.blue){
                    Label(s("Masih kurang","Still needed"),13,true)
                }
                Hairline()
                Label(s("Perkiraan waktu sampai dana cukup","Estimated time until funded"),13,color=s.muted)
                Label(s.eta(plan.eta),if(plan.eta==null)17 else 24,true,modifier=Modifier.testTag("fire-eta"))
                if(plan.eta==null)Label(if(plan.series.size<601)
                    s("Simulasi berhenti saat dana habis. Kurangi penarikan atau tambah setoran.",
                        "The projection stops when funds run out. Reduce withdrawals or save more.")
                    else s("Coba tambah setoran atau kurangi biaya hidup.","Try saving more or lowering living costs."),13,color=s.muted)
                val amount=plan.params.monthlyContribution
                ValuePair(s.money(safeMoney(kotlin.math.abs(amount)))){
                    Label(if(amount<0)s("Ditarik per bulan","Monthly withdrawal")else s("Ditabung per bulan","Monthly saving"),13,color=s.muted)
                }
                Label(s("Simulasi dengan daya beli hari ini. Saldo akun tetap.",
                    "Estimate in today’s money. Account balances stay unchanged."),13,color=s.muted)
            }
            Action(title,Modifier.fillMaxWidth().testTag("fire-configure")){original=session.fireDraft;assumptions=true}
        }
        if(plan!=null){
            Card{
                Label(s("Biaya hidup dan waktu","Living costs and timing"),16,true)
                Label(s("Per bulan, dari biaya Reguler. Pengali bisa diubah di Atur angka simulasi.",
                    "Monthly costs relative to Regular. Change the multipliers in Edit assumptions."),13,color=s.muted)
                targets.forEach{level->
                    val factor=when(level){
                        FireTarget.Lean->draft.lean
                        FireTarget.Regular->"1"
                        FireTarget.Fat->draft.fat
                    }
                    ValuePair(s.money(plan.monthlyCost(level)),Modifier.testTag("fire-compare-"+level.name),
                        ink=if(level==draft.target)s.blue else s.text){
                        Column{
                            Label(s.fireTarget(level)+" · "+(if(s.english)factor.replace(',','.')else factor.replace('.',','))+"×",14,level==draft.target)
                            Label(s.eta(plan.targetMonths[level]),12,color=s.muted)
                        }
                    }
                }
                Hairline()
                Label(s("Target = biaya hidup setahun dibagi tingkat penarikan ","Target = annual spending divided by the withdrawal rate of ")+draft.withdrawal+"%.",13)
                Label(s("Imbal hasil ","Return ")+draft.returnPct+s("% dan inflasi ","% and inflation ")+draft.inflation+
                    s("% per tahun. Jika hasil turun atau biaya naik, waktunya bisa lebih lama.",
                        "% a year. Lower returns or higher costs may delay the target."),13,color=s.muted)
            }
            Card{
                val heading=s("Perkiraan dana bersih","Estimated net funds")
                Label(heading,16,true)
                val series=remember(plan){plan.series.take((plan.eta?:600)+1)}
                if(series.size>1)Label(s("Geser untuk melihat bulan lain. Garis putus-putus menandai target.",
                    "Slide to explore months. The dashed line marks your target."),13,color=s.muted)
                ProjectionTrace("fire-chart",series,s("Dana bersih","Net funds"),plan.target)
                if(plan.realAnnual<=0)Label(s("Imbal hasil belum melampaui inflasi.","Returns do not exceed inflation."),13,color=s.red)
                if(plan.rangeEarly!=null){
                    Hairline()
                    Label(s("Jika hasil setelah inflasi naik atau turun 2 poin persentase","If real returns change by 2 percentage points"),13,color=s.muted)
                    Label(s.eta(plan.rangeEarly)+" – "+s.eta(plan.rangeLate),15,true)
                }
            }
            Card{
                Label(s("Tahapan menuju target","Milestones"),16,true)
                plan.milestones.forEachIndexed{i,m->
                    if(i>0)SheetRule()
                    ValuePair(s.eta(m.hitMonth)){
                        Column {
                            Label(m.percent.toString()+s("% dari target","% of target"),14,true,modifier=Modifier.testTag("milestone-percent-$i"))
                            Label(s.money(safeMoney(m.amount)),13,color=s.muted,modifier=Modifier.testTag("milestone-value-$i"))
                        }
                    }
                }
            }
            Card{
                Label(s("Pilihan lain","Other scenarios"),16,true)
                ValuePair(s.money(safeMoney(plan.monthlyIncome))){
                    Label(s("Penarikan per bulan dari dana sekarang","Monthly withdrawal from current funds"),13)
                }
                plan.requiredMonthly20Years?.let{required->
                    ValuePair(s.money(safeMoney(required))){Label(s("Setoran per bulan untuk 20 tahun","Monthly savings for a 20-year plan"),13)}
                }
                plan.baristaTarget?.let{CatalogRow(s("Reguler dengan penghasilan sampingan","Regular with side income"),s.eta(plan.baristaEta),safeMoney(it))}
                plan.coastTarget?.let{CatalogRow(s("Tanpa setoran tambahan","Without more deposits"),s.eta(plan.coastEta),safeMoney(it))}
            }
        }

    }
}
