package id.lajur.lab

import java.math.BigInteger
import kotlinx.serialization.Serializable

internal enum class NoticeKind { Bill, Tag, Goal, Tracker }
internal enum class NoticeState { Unread, Read, Hidden }

@Serializable internal data class NoticeId(val kind:NoticeKind,val owner:String,val rule:String="")
@Serializable internal data class NoticeMark(val id:NoticeId,val occurrence:String,val state:NoticeState)

internal data class BookNotice(
    val id:NoticeId,val occurrence:String,val title:String,val amount:BigInteger?,
    val date:String?=null,val range:JournalFilter?=null,val target:Boolean=false
)

// Snapshot of local rules and the book on which they were evaluated.
// Opening a notice never authorizes an actual payment or posting.
internal class NoticeList(val source:Ledger,val rules:List<TagAlert>,val items:List<BookNotice>){
    fun status(item:BookNotice,marks:Map<NoticeId,NoticeMark>):NoticeState =
        marks[item.id]?.takeIf{it.occurrence==item.occurrence}?.state ?: NoticeState.Unread
}

// The book day, not the wall clock, drives the foreground preview. Group
// tag and tracker inputs once instead of scanning the journal for every rule.
internal fun Ledger.notices(rules:List<TagAlert>):NoticeList{
    val source=this
    val result=buildList {
        for(b in bills.sortedBy{it.due}){
            val due=b.due ?:continue
            if(!b.active || b.completed || due>asOf || b.upcomingDates(1).isEmpty())continue
            add(BookNotice(NoticeId(NoticeKind.Bill,b.id),due.toString(),b.name,
                b.expectedAmount?.toBigInteger(),due.toString()))
        }
        val tags=catalog.tags.associateBy{it.id}
        val wanted=rules.filter{it.enabled}.mapTo(hashSetOf()){it.tag}
        if(wanted.isNotEmpty()){
            val byTag=mutableMapOf<String,MutableList<Entry>>()
            for(e in entries)for(id in e.tagIds)if(id in wanted)byTag.getOrPut(id){mutableListOf()}.add(e)
            for(r in rules){
                val tag=tags[r.tag] ?: continue
                if(!r.enabled)continue
                val hit=source.evaluateTag(r,byTag[r.tag].orEmpty())
                if(!hit.triggered)continue
                val rule=r.cadence.name+"/"+r.day+"/"+r.threshold
                // Only a fingerprint of the matching IDs is retained in the
                // read marker. Equal count and total can still mean new entries.
                val digest=java.security.MessageDigest.getInstance("SHA-256")
                for(id in hit.ids.sorted()){
                    val bytes=id.toByteArray()
                    digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.size).array())
                    digest.update(bytes)
                }
                val token=java.math.BigInteger(1,digest.digest()).toString(16)
                val stamp=hit.from.toString()+"/"+hit.amount+"/"+token
                add(BookNotice(NoticeId(NoticeKind.Tag,r.tag,rule),stamp,tag.name,hit.amount,
                    hit.from.toString()+" – "+asOf,JournalFilter(tagId=r.tag,from=hit.from,until=asOf)))
            }
        }
        for(goal in catalog.goals){
            if(goal.status!=GoalStatus.Active || goal.target<=0L)continue
            val reached=try{source.goalValue(goal)>=goal.target}catch(_:ArithmeticException){continue}
            if(reached)add(BookNotice(NoticeId(NoticeKind.Goal,goal.id),goal.target.toString(),
                goal.name,goal.target.toBigInteger()))
        }
        val active=catalog.trackers.filter{it.status==TrackerStatus.Active && it.limit!=null &&
            (it.start==null || it.start<=asOf) && (it.end==null || it.end>=asOf)}
        if(active.isNotEmpty()){
            val index=entries.associateBy{it.id}
            for(t in active){
                val limit=requireNotNull(t.limit).toBigInteger()
                val net=(t.ruleLinks+t.manualLinks).asSequence().mapNotNull{index[it]}.filter{it.isCashFlow && !it.isPlanned}
                    .sumOf{refundIndex.net(it).signed.toBigInteger()}
                val value=if(t.kind==TrackerKind.Spending) -net else net
                val goal=t.kind==TrackerKind.IncomeTarget
                if(if(goal)value<limit else value<=limit)continue
                val stamp=t.kind.name+"/"+limit+"/"+t.start+"/"+t.end
                add(BookNotice(NoticeId(NoticeKind.Tracker,t.id),stamp,t.name,value,target=goal))
            }
        }
    }
    return NoticeList(this,rules,result)
}

internal fun Session.changeNotices(list:NoticeList,item:BookNotice?,state:NoticeState,open:Boolean=false):Session{
    if(panel!=Panel.Directory || settingsIndex || !sectionReady() || ledger!==list.source ||
        tagAlerts!=list.rules || (item!=null && list.items.none{it===item}))return this
    if(item==null && (open || state!=NoticeState.Read))return this
    val marks=noticeMarks.associateBy{it.id}
    if(open && (item==null || state!=NoticeState.Read || list.status(item,marks)==NoticeState.Hidden))return this
    val next=list.items.mapNotNull{row->
        val current=list.status(row,marks)
        val value=if(row===item || (item==null && current==NoticeState.Unread))state else current
        if(value==NoticeState.Unread)null else NoticeMark(row.id,row.occurrence,value)
    }
    val marked=copy(noticeMarks=next)
    if(!open || item==null)return marked
    val id=item.id.owner
    return when(item.id.kind){
        NoticeKind.Tag->marked.openJournal(requireNotNull(item.range))
        NoticeKind.Bill->marked.copy(panel=Panel.BillDetail,selectedBillId=id,billIssue=null)
        NoticeKind.Goal->marked.copy(panel=Panel.GoalDetail,selectedEntityId=id,goalIssue=null)
        NoticeKind.Tracker->marked.copy(panel=Panel.TrackerDetail,selectedEntityId=id,trackerIssue=null)
    }
}
