package id.lajur.mobile

import kotlin.math.expm1
import kotlin.math.ln1p

// Estimates only: ledger still records actual principal transfers, not accrued interest.
enum class LoanTrajectory { Settled, NoPayment, BelowInterest, BeyondHorizon, Amortizing }
data class LoanProjectionPoint(val month:Int,val outstanding:Double,val cumulativeInterest:Double)
data class LoanProjection(
    val trajectory:LoanTrajectory,val paidPrincipal:Double,val paidPercent:Double,
    val monthlyInterest:Double,val monthlyPrincipal:Double?,val points:List<LoanProjectionPoint>
){
    val monthsRemaining:Int? get()=when(trajectory){LoanTrajectory.Settled->0;LoanTrajectory.Amortizing->points.last().month;else->null}
    val estimatedInterest:Double? get()=when(trajectory){LoanTrajectory.Settled->0.0;LoanTrajectory.Amortizing->points.last().cumulativeInterest;else->null}
}
fun estimateLoanPayment(outstanding:Double,annualRate:Double,months:Int):Double?{
    if(!outstanding.isFinite()||outstanding<=0||!annualRate.isFinite()||annualRate !in 0.0..99.9999||months !in 1..1200)return null
    val rate=annualRate/1200
    if(rate==0.0)return outstanding/months
    // Equivalent to the source amortization formula, avoiding huge powers.
    val result=outstanding*rate/(-expm1(-months*ln1p(rate)))
    return result.takeIf{it.isFinite()&&it>0}
}
fun projectLoan(outstanding:Long,original:Long,annualRate:Double,plannedPayment:Long?):LoanProjection?{
    if(outstanding !in 0..999_999_999_999L||original !in 1..999_999_999_999L||
        !annualRate.isFinite()||annualRate !in 0.0..99.9999||
        (plannedPayment!=null&&plannedPayment !in 0..999_999_999_999L))return null
    val start=outstanding.toDouble()
    val rate=annualRate/1200
    val interest=start*rate
    val paid=(original-outstanding).coerceAtLeast(0).toDouble()
    val percent=(paid/original*100).coerceIn(0.0,100.0)
    val opening=listOf(LoanProjectionPoint(0,start,0.0))
    fun stalled(state:LoanTrajectory)=LoanProjection(state,paid,percent,interest,null,opening)
    if(outstanding==0L)return stalled(LoanTrajectory.Settled)
    if(plannedPayment==null||plannedPayment==0L)return stalled(LoanTrajectory.NoPayment)
    val payment=plannedPayment.toDouble()
    if(payment<=interest)return stalled(LoanTrajectory.BelowInterest)
    var balance=start
    var interestTotal=0.0
    val points=opening.toMutableList()
    for(m in 1..1200){
        val accrued=balance*rate
        interestTotal+=accrued
        balance=(balance+accrued-payment).coerceAtLeast(0.0)
        if(balance<1e-7)balance=0.0
        points+=LoanProjectionPoint(m,balance,interestTotal)
        if(balance==0.0)return LoanProjection(LoanTrajectory.Amortizing,paid,percent,interest,payment-interest,points)
    }
    return stalled(LoanTrajectory.BeyondHorizon)
}
