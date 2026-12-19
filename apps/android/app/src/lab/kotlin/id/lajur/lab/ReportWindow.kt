package id.lajur.lab

import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit

// Keep navigation bounds distinct from posted dates so moving back from a
// partially observed month never shortens all the older periods too.
internal data class ReportWindow(val start:LocalDate,val end:LocalDate,val months:Long=0){
    fun observed(today:LocalDate,account:String?):ReportSpan? {
        if(start.year !in 1..9999 || start>today || start>end)return null
        return ReportSpan(start,minOf(today,end),account)
    }

    fun shift(forward:Boolean,today:LocalDate):ReportWindow?{
        val direction=if(forward)1L else -1L
        val days=ChronoUnit.DAYS.between(start,end)+1
        val first=if(months>0)start.plusMonths(direction*months) else start.plusDays(direction*days)
        if(first.year<1 || first>today)return null
        val last=if(months>0)first.plusMonths(months).minusDays(1) else first.plusDays(days-1)
        return ReportWindow(first,last,months)
    }
}

internal fun ReportSpan.window(payday:Int):ReportWindow{
    require(payday in 1..28)
    val after=through.plusDays(1)
    val aligned=(from.dayOfMonth==1 || from.dayOfMonth==payday) && after.dayOfMonth==from.dayOfMonth
    val months=if(aligned)ChronoUnit.MONTHS.between(YearMonth.from(from),YearMonth.from(after))else 0L
    return ReportWindow(from,through,months)
}

internal fun ReportSpan.comparison(kind:ReportKind):ReportSpan? {
    // annual-overview uses getPrevPeriod. cash-flow uses getPreviousEqualDayPeriod.
    if(kind!=ReportKind.Trends)return prior()
    return window(1).shift(false,through)?.observed(through,account)
}

internal enum class ReportPreset(val periods:Int=0) {
    Current(1),Three(3),Six(6),Twelve(12),PreviousYear,All;

    fun select(book:Ledger,prefs:GeneralPrefs,account:String?):ReportWindow? {
        val today=book.asOf
        return when(this){
            PreviousYear->{
                if(today.year==1)return null
                val jan=today.withDayOfYear(1)
                ReportWindow(jan.minusYears(1),jan.minusDays(1),12)
            }
            All->{
                val first=book.entries.asSequence().filter{account==null || it.account.id==account}
                    .minOfOrNull{it.date} ?:return null
                ReportSpan(first,today).window(prefs.payday)
            }
            else->{
                val cycle=prefs.cycle(today)
                val first=cycle.start.minusMonths(periods-1L)
                if(first.year<1)return null
                ReportWindow(first,cycle.next.minusDays(1),periods.toLong())
            }
        }
    }
}

internal enum class FlowMetric {
    Expense,Income,Net;
    fun value(line:PivotLine?):Long=when(this){
        Expense->line?.expense
        Income->line?.income
        Net->line?.net
    } ?: 0L
}

internal data class ReportDelta(val key:String?,val current:PivotLine?,val earlier:PivotLine?,val metric:FlowMetric){
    val amount=metric.value(current).toBigInteger()-metric.value(earlier).toBigInteger()
    fun criteria(report:RangeReport):JournalFilter? {
        if(report.axis==PivotAxis.Payment && key !in payments)return null
        val line=report.rows.firstOrNull{it.key==key} ?:return null
        if(metric!=FlowMetric.Net && metric.value(line)==0L)return null
        val base=report.span.filterBy(report.axis,key)
        return when(metric){
            FlowMetric.Expense->base.copy(kind=Kind.Expense)
            FlowMetric.Income->base.copy(kind=Kind.Income)
            FlowMetric.Net->base
        }
    }
}

// Include rows that disappeared. Otherwise the visible deltas do not
// reconcile to the total change. A missing payee is a real, nullable group.
internal fun RangeReport.changesSince(previous:RangeReport,metric:FlowMetric):List<ReportDelta>{
    require(axis==previous.axis && span.account==previous.span.account)
    val now=rows.associateBy{it.key}
    val old=previous.rows.associateBy{it.key}
    return (now.keys+old.keys).map{ReportDelta(it,now[it],old[it],metric)}
        .filter{it.amount.signum()!=0}
        .sortedWith(compareByDescending<ReportDelta>{it.amount.abs()}.thenBy{it.key})
}
