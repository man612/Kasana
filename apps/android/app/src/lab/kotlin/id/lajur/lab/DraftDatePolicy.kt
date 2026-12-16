package id.lajur.lab

import java.time.LocalDate
import java.time.LocalTime

internal data class DraftDateBounds(val first:LocalDate,val last:LocalDate) {
    fun contains(day:LocalDate)=day>=first&&day<=last
}
internal enum class DraftDateIssue { Range, FutureTime, PlanDate, PostedPlan, PlannedTransfer }

internal fun Ledger.canToggleDraftPlan(draft:Draft):Boolean =
    draft.kind!=Kind.Transfer && (draft.editingId==null||planned.any{it.id==draft.editingId})

internal fun Ledger.draftDateBounds(draft:Draft):DraftDateBounds {
    val target=draft.to.takeIf{draft.kind==Kind.Transfer}
    val floor=maxOf(months.lastOrNull()?.month?.atDay(1)?:asOf,
        draft.from.openingDate?:LocalDate.MIN,target?.openingDate?:LocalDate.MIN,
        loan(target?.id)?.anchor?:LocalDate.MIN)
    val newOrdinary=draft.editingId==null&&draft.kind!=Kind.Transfer
    val savedPlan=planned.any{it.id==draft.editingId}&&draft.isPlanned&&draft.kind!=Kind.Transfer
    val first=if(savedPlan)maxOf(floor,asOf.plusDays(1))else floor
    val last=if(newOrdinary||savedPlan)asOf.plusYears(1)else asOf
    return DraftDateBounds(first,last)
}
internal fun Ledger.draftDateIssue(draft:Draft):DraftDateIssue?{
    val day=draft.date?:asOf
    val clock=draft.time?:asOfTime
    return when {
        draft.isPlanned&&draft.kind==Kind.Transfer->DraftDateIssue.PlannedTransfer
        draft.isPlanned&&draft.editingId!=null&&entries.any{it.id==draft.editingId}->DraftDateIssue.PostedPlan
        !draftDateBounds(draft).contains(day)->DraftDateIssue.Range
        draft.isPlanned!=(day>asOf)->DraftDateIssue.PlanDate
        day==asOf&&clock>asOfTime->DraftDateIssue.FutureTime
        else->null
    }
}
internal fun Ledger.setDraftPlan(draft:Draft,scheduled:Boolean):Draft{
    if(!canToggleDraftPlan(draft)||scheduled==draft.isPlanned)return draft
    val day=draft.date?:asOf
    val clock=draft.time?:asOfTime
    return if(scheduled)draft.copy(isPlanned=true,date=maxOf(day,asOf.plusDays(1)))
        else draft.copy(isPlanned=false,date=minOf(day,asOf),
            time=if(day>asOf||day==asOf&&clock>asOfTime)asOfTime else clock)
}
internal fun Ledger.selectDraftDate(draft:Draft,day:LocalDate,time:LocalTime):Draft?{
    if(!draftDateBounds(draft).contains(day))return null
    // Existing rows retain their explicitly chosen planned/posting state.
    // A new ordinary draft may infer the state from its selected date.
    val next=draft.copy(date=day,time=time,isPlanned=if(draft.editingId==null)day>asOf else draft.isPlanned)
    return next.takeIf{draftDateIssue(it)==null}
}
