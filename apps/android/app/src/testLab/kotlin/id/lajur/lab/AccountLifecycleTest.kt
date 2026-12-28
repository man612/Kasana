package id.lajur.lab

import java.time.LocalDateTime
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class AccountLifecycleTest {
    private val fresh=emptySession(LocalDateTime.of(2026,12,18,12,30))
    private val first=fresh.ledger!!.accounts.first()
    private fun second(opening:Long=0L)=fresh.ledger!!.changeAccount(
        AccountChange.Create("other","Bank","#4080aa","BK",ManualAccountKind.Current,"bankTransfer",opening,0))
    private fun detail(book:Ledger,id:String="other")=fresh.copy(ledger=book,panel=Panel.AccountDetail,selectedAccountId=id)
    private fun reopen(session:Session):Session{
        val key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        return BookCodec.open(BookCodec.seal(session.committedBook()!!,key),key).session()
    }

    @Test fun defaultAccountOrderIsSharedOnlyWithinTheSameLedgerRevision() {
        val a = first.copy(name = "Akun 10", opening = 2500)
        val b = second().accounts.last().copy(name = "Akun 2", opening = 1000)
        val book = fresh.ledger!!.copy(accounts = listOf(a, b))
        val initial = book.sortedAccounts(AccountSort.Auto)
        assertEquals(listOf(b, a), initial)
        assertSame(initial, book.sortedAccounts(AccountSort.Name))
        assertEquals(listOf(a, b), book.sortedAccounts(AccountSort.Balance))
        val renamed = a.copy(name = "Akun 1")
        val edited = book.copy(accounts = listOf(renamed, b))
        assertEquals(listOf(renamed, b), edited.sortedAccounts(AccountSort.Auto))
        assertEquals(listOf(b, a), book.sortedAccounts(AccountSort.Auto))
    }

    @Test fun archiveAndReactivatePreserveBothLegsHistoryAndGroupMembership(){
        val source=second(250000)
        val other=source.accounts.last()
        val b=source.simulate(source.begin(other).copy(kind=Kind.Transfer,to=first,digits="15000"))
        val group=AccountGroup("g","Work",null,setOf(first.id,other.id))
        val book=b.copy(catalog=b.catalog.copy(accountGroups=listOf(group)))
        val s=detail(book).copy(general=GeneralPrefs(defaultAccountId=other.id))
        val archived=s.reviewAccount(book,other.id,AccountRevision.Archive(true))
        assertNull(archived.general.defaultAccountId)
        val local=reopen(archived)
        val ledger=local.ledger!!
        assertEquals(book.entries,ledger.entries)
        assertEquals(book.balances,ledger.balances)
        assertEquals(1,ledger.verifyBalances().transfers)
        assertEquals(15000L,ledger.accountGroupBalance("g"))
        assertEquals(group,ledger.groupForAccount(other.id))
        assertEquals(setOf(first),ledger.activeBalances().keys)
        assertEquals(first,local.general.source(ledger))
        assertEquals(other,local.general.draft(ledger,other).from)
        assertEquals(listOf(other),ledger.sortedAccounts(AccountSort.Name,true))
        assertEquals(listOf(first),ledger.sortedAccounts(AccountSort.Name))
        val full=ledger.exportBundle(ExportSpec())
        assertEquals(listOf(listOf(other.id)),full.tables.single{it.name=="archived_accounts"}.rows)
        assertTrue(ledger.exportBundle(ExportSpec(accounts=setOf(first.id))).tables.none{it.name=="archived_accounts"})
        val again=detail(ledger).reviewAccount(ledger,other.id,AccountRevision.Archive(false))
        assertEquals(book,reopen(again).ledger)
    }

    @Test fun onlyActiveDefaultAndStaleReviewsAreProtected(){
        val ledger=fresh.ledger!!
        val s=detail(ledger,first.id)
        val blocked=s.reviewAccount(ledger,first.id,AccountRevision.Archive(true))
        assertSame(ledger,blocked.ledger)
        assertTrue(blocked.saveFailed)
        for(other in listOf(s.copy(panel=null),s.copy(saving=true),s.copy(ledger=ledger.copy()),
            s.copy(selectedAccountId="other"),s.copy(clockConflict=true)))
            assertSame(other,other.reviewAccount(ledger,first.id,AccountRevision.Opening(200)))
        assertTrue(s.reviewAccount(ledger,first.id,AccountRevision.Opening(ACCOUNT_INPUT_LIMIT+1)).saveFailed)
        val invalid=ledger.catalog.copy(accounts=ledger.catalog.accounts.mapValues{it.value.copy(archived=true)})
        assertTrue(runCatching{s.committedBook()!!.copy(catalog=invalid).validate()}.isFailure)
    }

    @Test fun openingChangeRebindsPostedPlannedAndBinnedEntriesWithoutRewritingCashFlow(){
        val source=second(5000)
        val other=source.accounts.last()
        val posted=source.simulate(source.begin(other).copy(digits="2500"))
        val next=posted.simulate(posted.begin(other).copy(digits="100",isPlanned=true,date=posted.asOf.plusDays(1)))
        val book=next.simulate(next.begin(other).copy(key="trash",digits="500")).trash("trash")
        val changed=detail(book).reviewAccount(book,other.id,AccountRevision.Opening(-1500))
        assertSame(book,changed.undoLedger)
        val local=reopen(changed).ledger!!
        assertEquals(book.months.map{it.income to it.expense},local.months.map{it.income to it.expense})
        val revised=local.accounts.last()
        assertEquals(other.openingDate,revised.openingDate)
        assertEquals(-4000L,local.balances.getValue(revised))
        assertEquals(revised,local.planned.single().account)
        assertEquals(revised,local.deleted.single().entries.single().account)
        val restored=local.restore(local.deleted.single())
        assertEquals(-4500L,restored.balances.getValue(revised))
        restored.verifyBalances()
    }

    @Test fun removeOnlyUnusedAndUnreferencedAccounts(){
        val book=second()
        val session=detail(book)
        val group=AccountGroup("g","Team",null,setOf("other"))
        val posted=book.simulate(book.begin(book.accounts.last()).copy(digits="100",key="row"))
        for(b in listOf(second(100),posted,posted.trash("row"),book.copy(catalog=book.catalog.copy(accountGroups=listOf(group))))){
            val s=detail(b)
            assertSame(s,s.reviewAccount(b,"other",AccountRevision.RemoveUnused))
        }
        for(s in listOf(session.copy(general=GeneralPrefs(defaultAccountId="other")),session.copy(undoLedger=posted),
            session.copy(journalViews=listOf(JournalView("Bank",JournalFilter(accountId="other"))))))
            assertSame(s,s.reviewAccount(book,"other",AccountRevision.RemoveUnused))
        val clean=session.reviewAccount(book,"other",AccountRevision.RemoveUnused)
        assertNull(clean.panel)
        assertEquals(Tab.Accounts,clean.tab)
        assertEquals(fresh.ledger,reopen(clean).ledger)
    }
}
