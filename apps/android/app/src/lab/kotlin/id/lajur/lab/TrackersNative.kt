package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.time.LocalDate

internal enum class TrackerKind(val key:String){ Spending("spending"),IncomeTarget("income_target"),IncomeCap("income_cap") }
internal enum class TrackerStatus(val key:String){ Active("active"),Closed("closed"),Archived("archived") }
internal enum class TrackerIssue{Invalid,Missing,Rules,Date}
internal class TrackerFailure(val issue:TrackerIssue):IllegalArgumentException(issue.name)
internal sealed interface TrackerChange{
    val id:String
    data class Save(override val id:String,val name:String,val start:LocalDate?,val end:LocalDate?,val limit:Long?,
        val color:String,val kind:TrackerKind,val enabled:Boolean,val cleanup:Boolean,val categories:Set<String>,
        val tags:Set<String>,val create:Boolean):TrackerChange
    data class Lines(override val id:String,val lines:List<TrackerLine>):TrackerChange
    data class AllowAgain(override val id:String,val row:String):TrackerChange
    data class DismissArchive(override val id:String):TrackerChange
    data class Status(override val id:String,val status:TrackerStatus):TrackerChange
    data class Link(override val id:String,val rows:Set<String>):TrackerChange
    data class Unlink(override val id:String,val rows:Set<String>):TrackerChange
    data class Duplicate(override val id:String,val copyId:String):TrackerChange
    data class Delete(override val id:String):TrackerChange
}
private fun checkTracker(condition:Boolean,issue:TrackerIssue=TrackerIssue.Invalid){
    if(!condition)throw TrackerFailure(issue)
}
internal fun Ledger.trackerRows(tracker:Tracker):List<Entry>{
    val linked=tracker.ruleLinks+tracker.manualLinks
    return (entries+planned).filter{it.id in linked}.sortedByDescending{it.date}
}
internal fun Ledger.trackerActualNet(tracker:Tracker):Long=trackerRows(tracker).filter{!it.isPlanned&&it.isCashFlow}
    .fold(0L){sum,e->checkedSum(sum,refundIndex.net(e).signed)}
internal fun Ledger.trackerValue(tracker:Tracker):Long=trackerActualNet(tracker).let{if(tracker.kind==TrackerKind.Spending)-it else it}
internal fun Ledger.trackerRuleMatches(tracker:Tracker):Set<String>{
    val covered=categories.filter{it.id in tracker.categoryIds||categoryAncestors(it.id).any{p->p in tracker.categoryIds}}.map{it.id}.toSet()
    // Source sync matches a primary, any split, OR a tag, and links the
    // WHOLE record, not merely the category allocation. Never double count.
    return entries.filter{e->e.isCashFlow&&(tracker.start==null||e.date>=tracker.start)&&
        (tracker.end==null||e.date<=tracker.end)&&(e.category.id in covered||e.splits.any{it.category.id in covered}||
            e.tagIds.any{it in tracker.tagIds})}.map{it.id}.toSet()
}
internal fun Ledger.syncTracker(tracker:Tracker):Tracker{
    if(!tracker.rulesEnabled||tracker.status==TrackerStatus.Archived)return tracker
    val matches=trackerRuleMatches(tracker)-tracker.rejected-tracker.manualLinks
    val live=entries.map{it.id}.toSet()+planned.map{it.id}.toSet()
    val retained=if(tracker.rulesCleanup)tracker.ruleLinks.filter{it !in live||it in matches}.toSet()else tracker.ruleLinks
    return tracker.copy(ruleLinks=retained+matches)
}
internal fun Ledger.reconcileTrackers():Ledger{
    val next=catalog.trackers.map(::syncTracker)
    return if(next==catalog.trackers)this else copy(catalog=catalog.copy(trackers=next))
}
internal fun Ledger.changeTracker(change:TrackerChange):Ledger{
    val old=catalog.trackers.firstOrNull{it.id==change.id}
    var next=catalog.trackers
    fun update(value:Tracker){next=next.map{if(it.id==value.id)value else it}}
    when(change){
        is TrackerChange.Save->{
            checkTracker((old==null)==change.create,TrackerIssue.Missing)
            checkTracker(change.name.trim().length in 1..100&&change.id.isNotBlank()&&
                (change.limit==null||change.limit in 1..999_999_999_999L)&&Regex("^#[0-9a-fA-F]{6}$").matches(change.color))
            checkTracker(change.start==null||change.end==null||change.start<=change.end,TrackerIssue.Date)
            checkTracker(change.categories.all{id->categories.any{it.id==id&&!it.protected}}&&
                change.tags.all{id->catalog.tags.any{it.id==id}})
            checkTracker(!change.enabled||change.categories.isNotEmpty()||change.tags.isNotEmpty(),TrackerIssue.Rules)
            val value=(old?:Tracker(change.id,change.name,change.start,change.end,change.limit,change.categories,change.color)).copy(
                name=change.name.trim(),start=change.start,end=change.end,limit=change.limit,color=change.color,
                archivePromptDismissed=old?.archivePromptDismissed==true && old.end==change.end,
                kind=change.kind,rulesEnabled=change.enabled,rulesCleanup=change.cleanup,categoryIds=change.categories,tagIds=change.tags)
            if(old==null)next=next+value else update(value)
        }
        is TrackerChange.Lines->{
            val value=old?:throw TrackerFailure(TrackerIssue.Missing)
            checkTracker(value.status!=TrackerStatus.Archived)
            checkTracker(validTrackerLines(change.lines,categories))
            update(value.copy(lines=change.lines.map{it.copy(categoryIds=it.categoryIds.toSet())}))
            return copy(catalog=catalog.copy(trackers=next))
        }
        is TrackerChange.DismissArchive->{
            val value=old?:throw TrackerFailure(TrackerIssue.Missing)
            checkTracker(value.suggestArchive(asOf))
            update(value.copy(archivePromptDismissed=true))
            return copy(catalog=catalog.copy(trackers=next))
        }
        is TrackerChange.AllowAgain->{
            val value=old?:throw TrackerFailure(TrackerIssue.Missing)
            checkTracker(value.status!=TrackerStatus.Archived && change.row in value.rejected &&
                (entries.any{it.id==change.row} || planned.any{it.id==change.row}))
            // Lift the exclusion. Only current rules can attach it automatically.
            update(value.copy(rejected=value.rejected-change.row))
        }
        is TrackerChange.Status->{
            val value=old?:throw TrackerFailure(TrackerIssue.Missing)
            update(value.copy(status=change.status))
        }
        is TrackerChange.Link->{
            val value=old?:throw TrackerFailure(TrackerIssue.Missing)
            checkTracker(change.rows.isNotEmpty()&&(entries+planned).map{it.id}.toSet().containsAll(change.rows))
            update(value.copy(manualLinks=value.manualLinks+change.rows,ruleLinks=value.ruleLinks-change.rows,rejected=value.rejected-change.rows))
        }
        is TrackerChange.Unlink->{
            val value=old?:throw TrackerFailure(TrackerIssue.Missing)
            checkTracker(change.rows.isNotEmpty()&&(value.ruleLinks+value.manualLinks).containsAll(change.rows))
            update(value.copy(manualLinks=value.manualLinks-change.rows,ruleLinks=value.ruleLinks-change.rows,rejected=value.rejected+change.rows))
        }
        is TrackerChange.Duplicate->{
            val value=old?:throw TrackerFailure(TrackerIssue.Missing)
            checkTracker(next.none{it.id==change.copyId}&&change.copyId.isNotBlank())
            next=next+value.copy(id=change.copyId,name=(value.name.take(92)+" (salin)"),status=TrackerStatus.Active,start=null,end=null,
                manualLinks=emptySet(),ruleLinks=emptySet(),rejected=emptySet(),archivePromptDismissed=false)
        }
        is TrackerChange.Delete->{checkTracker(old!=null,TrackerIssue.Missing);next=next.filterNot{it.id==change.id}}
    }
    return copy(catalog=catalog.copy(trackers=next)).reconcileTrackers()
}
