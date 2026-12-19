package id.lajur.lab

import java.time.LocalDateTime
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class LocalNoticesTest {
    private val fresh=emptySession(LocalDateTime.of(2026,12,19,12,0))
    private val tag=TagAlert("meal",TagCadence.Immediate)
    private val book by lazy{
        val l=fresh.ledger!!.changeMetadata(MetadataChange.SaveTag("meal","Lunch","#112233","",null,true))
        val a=l.accounts.first()
        val today=l.asOf
        val buy=l.begin().copy(key="tea",digits="15000",tagIds=setOf(tag.tag))
        val b=l.simulate(l.begin().copy(key="income",kind=Kind.Income,digits="200000")).simulate(buy)
        val goal=Goal("fund","Fund",100000,today.plusDays(2),"#112233",0,listOf(GoalShare(a.id,100)))
        val tracker=Tracker("cap","Cap",null,null,10000,emptySet(),"#112233",
            rulesEnabled=false,manualLinks=setOf("tea"))
        val bill=Bill("bill","Bus",today,3000,BillType.Subscription,BillFrequency.Monthly,Kind.Expense,
            true,today,null,today.dayOfMonth,a.id,"food")
        b.copy(catalog=b.catalog.copy(goals=listOf(goal),trackers=listOf(tracker)),bills=listOf(bill))
    }
    private fun directory()=fresh.copy(ledger=book,panel=Panel.Directory,tagAlerts=listOf(tag))
    private fun roundTrip(s:Session):Session{
        val key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(s.committedBook()!!,key),key).session()
    }

    @Test fun openUsesTheExactDestinationAndNeverMutatesAPayment(){
        val s=directory()
        val notices=book.notices(s.tagAlerts)
        assertEquals(NoticeKind.entries.toSet(),notices.items.map{it.id.kind}.toSet())
        for(item in notices.items){
            val opened=s.changeNotices(notices,item,NoticeState.Read,true)
            assertSame(book,opened.ledger)
            assertEquals(item.id,opened.noticeMarks.single().id)
            when(item.id.kind){
                NoticeKind.Tag->{
                    assertEquals(Tab.Journal,opened.tab)
                    assertEquals(setOf("tea"),book.journalResult(opened.journalQuery(book)).contributions.keys)
                }
                NoticeKind.Goal->{assertEquals(Panel.GoalDetail,opened.panel);assertEquals("fund",opened.selectedEntityId)}
                NoticeKind.Tracker->{assertEquals(Panel.TrackerDetail,opened.panel);assertEquals("cap",opened.selectedEntityId)}
                NoticeKind.Bill->{assertEquals(Panel.BillDetail,opened.panel);assertEquals("bill",opened.selectedBillId)}
            }
        }
    }

    @Test fun readAllKeepsHiddenItemsHiddenAndANewEntryReopensTheRule(){
        val s=directory()
        val notices=book.notices(s.tagAlerts)
        val item=notices.items.single{it.id.kind==NoticeKind.Tag}
        val hidden=s.changeNotices(notices,item,NoticeState.Hidden)
        assertSame(hidden,hidden.changeNotices(notices,item,NoticeState.Read,true))
        val read=hidden.changeNotices(notices,null,NoticeState.Read)
        val restored=roundTrip(read)
        assertEquals(s.tagAlerts,restored.tagAlerts)
        assertEquals(1,restored.noticeMarks.count{it.state==NoticeState.Hidden})
        assertEquals(3,restored.noticeMarks.count{it.state==NoticeState.Read})
        val marks=restored.noticeMarks.associateBy{it.id}
        val l=restored.ledger!!
        val live=l.notices(restored.tagAlerts)
        val old=live.items.single{it.id.kind==NoticeKind.Tag}
        assertEquals(NoticeState.Hidden,live.status(old,marks))
        val reset=restored.copy(panel=Panel.Directory).changeNotices(live,old,NoticeState.Unread)
        assertFalse(reset.noticeMarks.any{it.id==old.id})
        val next=l.trash("tea").simulate(l.begin().copy(key="coffee",digits="15000",tagIds=setOf(tag.tag)))
        val changed=next.notices(s.tagAlerts)
        val replacement=changed.items.single{it.id.kind==NoticeKind.Tag}
        assertEquals(item.amount,replacement.amount)
        assertEquals(NoticeState.Unread,changed.status(replacement,marks))
        assertTrue(changed.items.none{it.id.kind==NoticeKind.Tracker})
    }

    @Test fun staleItemsCannotMarkANewBookOrAnEditedRule(){
        val s=directory()
        val notices=book.notices(s.tagAlerts)
        val first=notices.items.first()
        for(other in listOf(s.copy(ledger=book.copy()),s.copy(panel=null),s.copy(settingsIndex=true),
            s.copy(tagAlerts=emptyList()),s.copy(clockConflict=true),s.copy(saving=true))){
            assertSame(other,other.changeNotices(notices,first,NoticeState.Read,true))
            assertSame(other,other.changeNotices(notices,null,NoticeState.Read))
        }
        assertSame(s,s.changeNotices(notices,first.copy(),NoticeState.Read,true))
    }

    @Test fun rulesAndReviewedEntriesPersistButBadReferencesAndDuplicatesAreRejected(){
        val s=directory().copy(panel=Panel.TagDetail,selectedEntityId=tag.tag)
        val marked=s.setTagAlert(book,tag,tag.copy(reviewed=setOf("tea")))
        val local=roundTrip(marked)
        assertFalse(local.ledger!!.notices(local.tagAlerts).items.any{it.id.kind==NoticeKind.Tag})
        val saved=s.committedBook()!!
        for(invalid in listOf(listOf(tag.copy(tag="missing")),listOf(tag,tag.copy(enabled=false)),
            listOf(tag.copy(threshold=-1L))))assertTrue(runCatching{saved.copy(tagAlerts=invalid).validate()}.isFailure)
        val read=directory().changeNotices(book.notices(listOf(tag)),null,NoticeState.Read)
        val duplicate=read.noticeMarks+read.noticeMarks.first()
        assertTrue(runCatching{saved.copy(noticeMarks=duplicate).validate()}.isFailure)
    }

    @Test fun futurePausedCompletedAndExhaustedBillsAreExcluded(){
        val b=book.bills.first()
        val l=book.copy(bills=listOf(b.copy(active=false),b.copy(id="complete",completed=true),
            b.copy(id="future",due=book.asOf.plusDays(1)),b.copy(id="done",maxOccurrences=1,historicalPaid=1)))
        assertTrue(l.notices(listOf(tag.copy(enabled=false))).items.none{
            it.id.kind==NoticeKind.Bill || it.id.kind==NoticeKind.Tag})
    }
}
