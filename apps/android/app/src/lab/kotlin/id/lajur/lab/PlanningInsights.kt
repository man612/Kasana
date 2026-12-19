package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// Whole IDR. Round a required deposit upward, descriptive rates to nearest.
// Multiply before dividing so a daily rounding error never accumulates.
private fun ratio(value:Long,multiplier:Long,denominator:Long,mode:RoundingMode=RoundingMode.HALF_UP):Long? {
    if(denominator<=0)return null
    return runCatching { BigDecimal.valueOf(value).multiply(BigDecimal.valueOf(multiplier))
        .divide(BigDecimal.valueOf(denominator),0,mode).longValueExact() }.getOrNull()
}
internal fun medianRupiah(observations:List<Long>):Long? {
    if(observations.size<3)return null
    val sorted=observations.sorted()
    val mid=sorted.size/2
    if(sorted.size%2==1)return sorted[mid]
    return BigDecimal.valueOf(sorted[mid-1]).add(BigDecimal.valueOf(sorted[mid]))
        .divide(BigDecimal.valueOf(2L),0,RoundingMode.HALF_UP).longValueExact()
}

internal data class GoalNeed(val goal:Goal,val remaining:Long,val days:Long?,val monthly:Long?){
    val near get()=days!=null && days<31
    val demand get()=if(near)0L else maxOf(monthly?:0L,goal.plannedMonthly?:0L)
}
internal fun Ledger.goalNeed(goal:Goal):GoalNeed {
    val left=(goal.target-goalValue(goal)).coerceAtLeast(0L)
    val days=goal.due?.let{ChronoUnit.DAYS.between(asOf,it)}
    val monthly=when{
        days==null->null
        days<31->left
        else->ratio(left,3044L,days*100L,RoundingMode.CEILING)
    }
    return GoalNeed(goal,left,days,monthly)
}

internal data class SavingPlan(val items:List<GoalNeed>,val saving:Long?,val months:Int){
    val required=items.fold(0L){v,g->checkedSum(v,g.demand)}
    val due=items.filter{it.near}.fold(0L){v,g->checkedSum(v,g.remaining)}
    val funded=buildSet<String>{
        if(saving!=null){
            var cumulative=0L
            for(need in items)if(!need.near){
                cumulative=checkedSum(cumulative,need.demand)
                if(cumulative<=saving)add(need.goal.id)
            }
        }
    }
}
internal fun Ledger.savingPlan():SavingPlan {
    val ordered=catalog.goals.filter{it.status==GoalStatus.Active && (it.due!=null || it.plannedMonthly!=null)}
        .map(::goalNeed).filter{it.remaining>0}.sortedBy{it.goal.due?:LocalDate.MAX}
    val past=months.drop(1).asReversed().dropWhile{it.income==0L && it.expense==0L}
    return SavingPlan(ordered,medianRupiah(past.map{it.income-it.expense}),past.size)
}
internal data class GoalHistory(val amounts:List<Pair<YearMonth,Long>>,val pace:Long?)
internal fun Ledger.goalHistory(goal:Goal):GoalHistory{
    if(goal.shares.isEmpty())return GoalHistory(emptyList(),null)
    val first=goal.shares.mapNotNull{share->
        val account=accounts.single{it.id==share.accountId}
        account.openingDate ?: entries.asSequence().filter{it.account.id==account.id}.minOfOrNull{it.date}
    }.maxOrNull()
    // Replay today's allocation policy against prior closes. This is an
    // estimate and never pretends to know a user's past share settings.
    val history=months.drop(1).take(7).asReversed().filter{first==null || it.month.atEndOfMonth()>=first}.map{view->
        val values=accountValuesAt(view.month.atEndOfMonth())
        view.month to goal.shares.fold(0L){n,share->checkedSum(n,goalContribution(goal,share,values))}
    }
    return GoalHistory(history,medianRupiah(history.zipWithNext{a,b->b.second-a.second}))
}
internal fun monthsToSave(remaining:Long,monthly:Long?):Long?=when {
    remaining<=0->0
    monthly==null || monthly<=0->null
    else->1L+(remaining-1L)/monthly
}

internal data class TrackerStats(
    val elapsed:Long?,val days:Long?,val daily:Long?,val allowance:Long?,val projection:Long?,
    val onTrack:Boolean?,val categories:List<Pair<Category,Long>>,val monthly:List<Pair<YearMonth,Long>>,
    val count:Int,val planned:Int
)
internal fun Ledger.trackerStats(t:Tracker):TrackerStats{
    val linked=trackerRows(t)
    val actual=linked.filter{it.isCashFlow && !it.isPlanned}.map(refundIndex::net)
    val spending=t.kind==TrackerKind.Spending
    fun direction(value:Long)=if(spending)Math.negateExact(value) else value
    val parts=mutableMapOf<Category,Long>()
    val timeline=sortedMapOf<YearMonth,Long>()
    for(row in actual){
        val month=YearMonth.from(row.date)
        timeline[month]=checkedSum(timeline[month]?:0L,direction(row.signed))
        for((category,value) in row.categoryAllocations()){
            parts[category]=checkedSum(parts[category]?:0L,direction(value))
        }
    }
    val net=timeline.values.fold(0L){sum,v->checkedSum(sum,v)}.coerceAtLeast(0L)
    val days=if(t.start!=null&&t.end!=null) (ChronoUnit.DAYS.between(t.start,t.end)+1).takeIf{it>0} else null
    val elapsed=days?.let{(ChronoUnit.DAYS.between(requireNotNull(t.start),asOf)+1).coerceIn(0L,it)}
    val active=days!=null&&elapsed!=null&&elapsed>0&&asOf<=requireNotNull(t.end)&&t.status==TrackerStatus.Active
    val target=t.kind==TrackerKind.IncomeTarget
    val left=t.limit?.let{(it-net).coerceAtLeast(0L)}
    val allowance=if(active&&left!=null)ratio(left,1L,requireNotNull(days)-requireNotNull(elapsed)+1,
        if(target)RoundingMode.CEILING else RoundingMode.DOWN)else null
    val projection=if(active)ratio(net,requireNotNull(days),requireNotNull(elapsed))else null
    val onTrack=if(projection==null||t.limit==null)null else if(target)projection>=t.limit else projection<=t.limit
    return TrackerStats(elapsed,days,elapsed?.let{ratio(net,1L,it)},allowance,projection,onTrack,
        parts.toList().filter{it.second!=0L}.sortedByDescending{it.second},timeline.toList(),actual.size,linked.count{it.isPlanned})
}

internal enum class PlanPeriod { All, Due, Week, Month }
internal fun Ledger.scheduled(period:PlanPeriod,query:String):List<Entry> {
    val q=query.trim()
    return planned.filter{row->
        val days=ChronoUnit.DAYS.between(asOf,row.date)
        val matches=when(period){
            PlanPeriod.All->true
            PlanPeriod.Due->days<=0
            PlanPeriod.Week->days in 1L..7L
            PlanPeriod.Month->days in 1L..30L
        }
        matches && (q.isBlank() || row.note.contains(q,true) || row.account.name.contains(q,true) ||
            row.category.name.contains(q,true) || row.splits.any{it.category.name.contains(q,true)} ||
            catalog.payee(row.payeeId)?.name?.contains(q,true)==true)
    }.sortedWith(compareBy<Entry>{it.date}.thenBy{it.time})
}
