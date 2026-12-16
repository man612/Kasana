package id.lajur.mobile

import kotlin.math.abs
import kotlin.math.pow

// Port the web FIRE arithmetic to common Kotlin. Continuous real-money assumptions,
// fixed liabilities and end-of-month contributions: never used to modify balances.
enum class FireTarget { Lean, Regular, Fat }
data class FireParams(
    val assets:Double,val liabilities:Double,val annualSpending:Double,val monthlyContribution:Double,
    val nominalReturnPct:Double,val inflationPct:Double,val withdrawalPct:Double,
    val leanMultiplier:Double=.75,val fatMultiplier:Double=1.5,val baristaMonthlyIncome:Double?=null,
    val coastMonths:Int?=null,val target:FireTarget=FireTarget.Regular
)
data class FireMilestone(val percent:Int,val amount:Double,val hitMonth:Int?)
data class FireEstimate(val params:FireParams,val realAnnual:Double,val target:Double,val balance:Double,
    val monthlyIncome:Double,val milestones:List<FireMilestone>,val targets:Map<FireTarget,Double>,
    val targetMonths:Map<FireTarget,Int?>,val eta:Int?,val rangeEarly:Int?,val rangeLate:Int?,
    val requiredMonthly20Years:Double?,val baristaTarget:Double?,val baristaEta:Int?,
    val coastTarget:Double?,val coastEta:Int?,val series:List<Double>) {
    val progress get()=if(target<=0)1.0 else (balance/target).coerceAtLeast(0.0)
}
private const val HORIZON=600
private const val DISPLAY_LIMIT=9_000_000_000_000_000.0
private fun realAnnual(nominal:Double,inflation:Double)=(1+nominal/100)/(1+inflation/100)-1
private fun monthly(annual:Double)=(1+annual).pow(1.0/12)-1
fun estimateFire(p:FireParams):FireEstimate? {
    fun money(v:Double)=v.isFinite()&&v in 0.0..999_999_999_999.0
    if(!money(p.assets)||!money(p.liabilities)||!money(p.annualSpending)||p.annualSpending<=0||
        !p.monthlyContribution.isFinite()||p.monthlyContribution !in -999_999_999_999.0..999_999_999_999.0||
        !p.nominalReturnPct.isFinite()||p.nominalReturnPct !in -10.0..30.0||
        !p.inflationPct.isFinite()||p.inflationPct !in 0.0..15.0||
        !p.withdrawalPct.isFinite()||p.withdrawalPct !in 1.0..10.0||
        !p.leanMultiplier.isFinite()||p.leanMultiplier !in .25..1.0||!p.fatMultiplier.isFinite()||p.fatMultiplier !in 1.0..3.0||
        (p.baristaMonthlyIncome!=null&&!money(p.baristaMonthlyIncome))||
        (p.coastMonths!=null&&p.coastMonths !in 1..600))return null
    val real=realAnnual(p.nominalReturnPct,p.inflationPct)
    val regular=p.annualSpending/(p.withdrawalPct/100.0)
    val targets=mapOf(FireTarget.Lean to regular*p.leanMultiplier,FireTarget.Regular to regular,FireTarget.Fat to regular*p.fatMultiplier)
    val target=targets.getValue(p.target)
    val barista=p.baristaMonthlyIncome?.let{(p.annualSpending-12*it).coerceAtLeast(0.0)/(p.withdrawalPct/100)}
    val balance=p.assets-p.liabilities
    fun simulate(rate:Double):List<Double>{
        val i=monthly(rate)
        val series=ArrayList<Double>(HORIZON+1)
        var assets=p.assets
        for(m in 0..HORIZON){
            // Stop on depletion with no positive contributions; bound display values at finite UI precision.
            if(m>0)assets=(assets*(1+i)+p.monthlyContribution).coerceIn(-DISPLAY_LIMIT,DISPLAY_LIMIT)
            series.add(assets-p.liabilities)
            if(assets<=0&&p.monthlyContribution<=0)break
        }
        return series
    }
    fun List<Double>.hit(value:Double)=indexOfFirst{it>=value}.takeIf{it>=0}
    val series=simulate(real)
    val eta=series.hit(target)
    val early=if(eta!=null&&eta>0)simulate(real+.02).hit(target)else null
    val late=if(eta!=null&&eta>0)simulate(real-.02).hit(target)else null
    val coast=p.coastMonths?.takeIf{real>0}
    val coastTarget=coast?.let{(target+p.liabilities)/(1+real).pow(it/12.0)-p.liabilities}
    val coastEta=coast?.let{deadline->series.indexOfFirstAtCoast(deadline,target,p.liabilities,real)}
    val monthlyRate=monthly(real)
    val required=if(eta==null){
        val growth=(1+monthlyRate).pow(240)
        (if(abs(monthlyRate)<1e-9)(target+p.liabilities-p.assets)/240
        else ((target+p.liabilities-p.assets*growth)*monthlyRate)/(growth-1)).coerceAtLeast(0.0)
    }else null
    return FireEstimate(p,real,target,balance,balance.coerceAtLeast(0.0)*p.withdrawalPct/1200,
        listOf(25,50,75,100).map{val amount=target*it/100;FireMilestone(it,amount,series.hit(amount))},
        targets,targets.mapValues{series.hit(it.value)},eta,early,late,required,
        barista,barista?.let{series.hit(it)},coastTarget,coastEta,series)
}
private fun List<Double>.indexOfFirstAtCoast(deadline:Int,target:Double,liabilities:Double,real:Double):Int? =
    indices.firstOrNull{m->(this[m]+liabilities)*(1+real).pow((deadline-m).coerceAtLeast(0)/12.0)>=target+liabilities}
