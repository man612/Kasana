package id.lajur.lab

import java.time.LocalDate
import java.time.temporal.ChronoUnit

// Keep the web list order. Ending today still belongs to the active group.
internal enum class TrackerPeriod { Active, Upcoming, Undated, Ended, Archived }
internal enum class TrackerMode { All, Automatic, Manual }

internal fun Tracker.periodOn(day:LocalDate)=when {
    status==TrackerStatus.Archived -> TrackerPeriod.Archived
    end!=null && end<day -> TrackerPeriod.Ended
    start!=null && start>day -> TrackerPeriod.Upcoming
    start==null && end==null -> TrackerPeriod.Undated
    else -> TrackerPeriod.Active
}

internal fun Tracker.suggestArchive(day:LocalDate)=end!=null && !archivePromptDismissed &&
    periodOn(day)==TrackerPeriod.Ended && ChronoUnit.DAYS.between(end,day)>=30

internal data class TrackerSection(val period:TrackerPeriod,val rows:List<Tracker>,val total:Int)

internal fun Ledger.trackerSections(query:String,mode:TrackerMode,archives:Boolean,allEnded:Boolean):List<TrackerSection>{
    val term=query.trim()
    val matches=catalog.trackers.filter {
        (mode==TrackerMode.All || it.rulesEnabled==(mode==TrackerMode.Automatic)) &&
            it.name.contains(term,ignoreCase=true)
    }.groupBy{it.periodOn(asOf)}
    return TrackerPeriod.entries.mapNotNull{period->
        val items=matches[period] ?: return@mapNotNull null
        val visible=when(period){
            TrackerPeriod.Archived->if(archives)items else emptyList()
            TrackerPeriod.Ended->items.sortedByDescending{it.end}.let{if(allEnded)it else it.take(3)}
            else->items
        }
        TrackerSection(period,visible,items.size)
    }
}
