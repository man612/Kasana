package id.lajur.lab

import id.lajur.mobile.projectLoan
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.roundToLong

internal data class DebtDue(val loan:LoanProfile,val amount:Long,val due:LocalDate?,val interest:Long?)
internal data class DebtOverview(val items:List<DebtDue>){
    val balance=items.sumOf{it.amount.toBigInteger()}
    val principal=items.sumOf{it.loan.original.toBigInteger()}
    val repaid=if(items.isEmpty())null else ((principal-balance).toDouble()/principal.toDouble()).coerceIn(0.0,1.0)
    val apr=if(items.isEmpty())null else items.sumOf{it.amount.toDouble()*it.loan.annualRate}/balance.toDouble()
    val remainingInterest=items.mapNotNull{it.interest}.takeIf{it.isNotEmpty()}?.sumOf{it.toBigInteger()}
    val planned=items.mapNotNull{it.loan.plannedPayment}.sumOf{it.toBigInteger()}
    val unplanned=items.count{(it.loan.plannedPayment?:0L)==0L}
}
internal fun Ledger.debtOverview():DebtOverview{
    val items=catalog.loans.filterNot{it.archived}.mapNotNull{p->
        val amount=outstanding(p.id)
        if(amount==0L)return@mapNotNull null
        val next=nextLoanPayment(p.paymentDay,p.start,asOf)
        val cost=projectLoan(amount,p.original,p.annualRate,p.plannedPayment)?.estimatedInterest?.roundToLong()
        DebtDue(p,amount,next,cost)
    }.sortedWith(compareBy<DebtDue>{it.due?:LocalDate.MAX}.thenBy{it.loan.id})
    return DebtOverview(items)
}

internal data class PrincipalDay(val date:LocalDate,val paid:Long,val correction:Long,val closing:Long)
internal data class PrincipalJourney(val days:List<PrincipalDay>,val closed:LocalDate?,val duration:Long?,val early:Long?)
internal fun Ledger.principalJourney(p:LoanProfile):PrincipalJourney{
    var debt=-loanAccount(p.id).opening
    val days=entries.filter{it.account.id==p.id}.groupBy{it.date}.toSortedMap().map{(date,rows)->
        val paid=rows.filter{it.transfer!=null}.sumOf{it.signed}
        val correction=rows.filter{it.balanceAdjustment}.sumOf{-it.signed}
        debt=Math.addExact(Math.subtractExact(debt,paid),correction)
        PrincipalDay(date,paid,correction,debt)
    }
    check(debt==outstanding(p.id))
    // A zero opening without history gives no evidence of the date it was settled.
    val closed=days.lastOrNull()?.date?.takeIf{debt==0L}
    val duration=closed?.let{ChronoUnit.MONTHS.between(YearMonth.from(p.start),YearMonth.from(it))}
    return PrincipalJourney(days,closed,duration,duration?.let{n->p.term?.let{(it-n).coerceAtLeast(0L)}})
}

internal data class PaymentStep(val number:Int,val date:LocalDate?,val principal:Long,val interest:Long,val balance:Long)
internal fun LoanProfile.schedule(amount:Long,today:LocalDate,payment:Long):List<PaymentStep>{
    val projection=projectLoan(amount,original,annualRate,payment)?:return emptyList()
    val first=nextLoanPayment(paymentDay,start,today)
    // Difference rounded cumulative values so all displayed lines reconcile to the displayed totals.
    return projection.points.zipWithNext{a,b->
        val month=first?.let{YearMonth.from(it).plusMonths(b.month-1L)}
        PaymentStep(b.month,month?.atDay(minOf(requireNotNull(paymentDay),month.lengthOfMonth())),
            a.outstanding.roundToLong()-b.outstanding.roundToLong(),
            b.cumulativeInterest.roundToLong()-a.cumulativeInterest.roundToLong(),b.outstanding.roundToLong())
    }
}

// Find the smallest whole-IDR payment meeting a deadline with the very same
// amortization rules as the existing chart. A lender minimum is a lower bound.
internal fun LoanProfile.paymentBy(amount:Long,months:Int):Long?{
    if(months !in 1..1200 || amount !in 1..ACCOUNT_INPUT_LIMIT)return null
    fun meets(payment:Long)=(projectLoan(amount,original,annualRate,payment)?.monthsRemaining?:Int.MAX_VALUE)<=months
    var lo=maxOf(1L,minPayment?:0L)
    var hi=ACCOUNT_INPUT_LIMIT
    if(!meets(hi))return null
    while(lo<hi){
        val mid=lo+(hi-lo)/2
        if(meets(mid))hi=mid else lo=mid+1
    }
    return lo
}
