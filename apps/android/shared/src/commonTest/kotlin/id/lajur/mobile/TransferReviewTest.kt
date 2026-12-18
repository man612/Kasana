package id.lajur.mobile

import kotlin.test.*

class TransferReviewTest {
    private val journal = MemoryJournal()
    private val sync = BookSync<Long>(journal)
    private fun load(view: BookSync<Long> = sync, actor: String = "A", source: String = "cash",
                     writable: Boolean = true, destinations: Set<String> = setOf("bank")): BookSync.Scope {
        val scope = view.enter(actor, source, writable, destinations)
        assertTrue(view.receive(view.request(scope)!!, actor, source, 250000L))
        return scope
    }

    private val debit = BookSync.Leg("out","cash",-12500L,"pair")
    private val credit = BookSync.Leg("in","bank",12500L,"pair")
    private val receipt = BookSync.Receipt("A","move",listOf(credit,debit))

    @Test fun unavailableReplacementCannotReviveOldProofWhenTheJournalReturns() {
        var readable = true
        val view = BookSync<Long>(object : CommandJournal {
            override fun snapshot() = if (readable) journal.snapshot() else null
            override fun replace(expected: List<BookCommand>, next: List<BookCommand>) =
                journal.replace(expected, next)
        })
        val scope = load(view)
        val ticket = view.transfer(scope, "move", "bank", 12500L)!!
        view.finish(ticket, false)
        val old = view.review(scope)!!
        readable = false
        assertNull(view.review(scope))
        readable = true
        assertFalse(view.reconcile(old, receipt))
        assertTrue(view.needsReview(scope))
        assertNull(view.transfer(scope, "other", "bank", 12500L))
        assertTrue(view.reconcile(view.review(scope)!!, receipt))
        assertFalse(view.needsReview(scope))
    }

    @Test fun authorizationCoversBothAccountsAndWholeRupiah() {
        val allowed = mutableSetOf("bank")
        val a = load(destinations=allowed)
        allowed.add("third")
        for (bad in listOf("third","cash","BANK","")) assertNull(sync.transfer(a,"move",bad,12500L))
        for (bad in listOf(Long.MIN_VALUE,-1L,0L,1000000000000L,Long.MAX_VALUE))
            assertNull(sync.transfer(a,"move","bank",bad))
        assertNull(sync.transfer(a," ","bank",12500L))
        assertNull(sync.transfer(load(writable=false),"move","bank",12500L))
        assertTrue(journal.snapshot().isEmpty())
    }

    @Test fun successStatusAndMalformedEvidenceCannotReleaseEitherAccount() {
        val a = load()
        val write = sync.transfer(a,"move","bank",12500L)!!
        assertNull(sync.visible(a))
        sync.finish(write,true)
        assertTrue(sync.needsReview(a))
        val badLegs = listOf(emptyList(),listOf(debit),listOf(debit,credit,debit,credit),
            listOf(debit,credit.copy(signedRupiah=12501L)),listOf(debit,credit.copy(row="out")),
            listOf(debit,credit.copy(account="foreign")),listOf(debit.copy(signedRupiah=12500L),credit),
            listOf(debit.copy(pair="other"),credit),listOf(debit.copy(row=""),credit))
        for (legs in badLegs) {
            assertFalse(sync.reconcile(sync.review(a)!!,receipt.copy(legs=legs)))
            assertTrue(sync.needsReview(a))
        }
        assertFalse(sync.reconcile(sync.review(a)!!,receipt.copy(command="other")))
        val bank = load(source="bank",destinations=setOf("cash"))
        assertTrue(sync.needsReview(bank))
        assertNull(sync.submit(bank,"new"))
        assertNull(sync.transfer(bank,"reverse","cash",12500L))
        assertNull(sync.review(bank))
        val third = load(source="third")
        assertNull(sync.transfer(third,"different","bank",12500L))
    }

    @Test fun logoutAndReentryRequireNewAuthorityAndFreshReadAfterThePairMatches() {
        val first = load()
        val write = sync.transfer(first,"move","bank",12500L)!!
        sync.finish(write,false)
        val stale = sync.review(first)!!
        val b = load(actor="B")
        assertFalse(sync.needsReview(b))
        assertNull(sync.review(b))
        assertFalse(sync.reconcile(stale,receipt))
        assertEquals(250000L,sync.visible(b))
        assertNull(sync.review(load(destinations=emptySet())))
        val again = load()
        assertFalse(sync.reconcile(sync.review(again)!!,receipt.copy(actor="B")))
        assertNull(sync.request(again))
        val active = load()
        val old = sync.review(active)!!
        val current = sync.review(active)!!
        assertFalse(sync.reconcile(old,receipt))
        assertTrue(sync.reconcile(current,receipt))
        assertFalse(sync.reconcile(current,receipt))
        assertNull(sync.visible(active))
        assertNull(sync.submit(active,"fresh"))
        val refreshed = load()
        assertFalse(sync.needsReview(refreshed))
        assertNull(sync.transfer(refreshed,"move","bank",12500L))
        assertNull(sync.transfer(refreshed,"move","bank",12501L))
        val second = sync.transfer(refreshed,"other","bank",12500L)!!
        sync.finish(second,false)
        assertFalse(sync.reconcile(sync.review(refreshed)!!,receipt.copy(command="other")))
        assertTrue(sync.needsReview(refreshed))
    }

    @Test fun changedSnapshotStopsASecondWriterAndInvalidatesPriorBalance() {
        val other = BookSync<Long>(journal)
        val a = load()
        val race = load(other)
        assertNotNull(sync.transfer(a,"move","bank",12500L))
        assertNull(other.transfer(race,"other","bank",12500L))
        assertNull(other.visible(race))
        assertEquals(1,journal.snapshot().size)
        val restart = BookSync<Long>(journal)
        val restored = load(restart)
        assertTrue(restart.needsReview(restored))
        assertNull(restart.submit(restored,"replacement"))
        assertTrue(restart.reconcile(restart.review(restored)!!,receipt))
        assertNull(sync.visible(a))
    }

    @Test fun ambiguousReservationNeverHandsOutTransportPermission() {
        val ambiguous = object : CommandJournal {
            override fun snapshot() = journal.snapshot()
            override fun replace(expected: List<BookCommand>, next: List<BookCommand>): Boolean {
                journal.replace(expected,next)
                return false
            }
        }
        val view = BookSync<Long>(ambiguous)
        val a = load(view)
        assertNull(view.transfer(a,"move","bank",12500L))
        assertTrue(view.needsReview(a))
        assertNull(view.submit(load(view),"fresh"))
        val restored = load()
        assertFalse(sync.reconcile(sync.review(restored)!!,null))
        assertNull(sync.request(restored))
        assertTrue(sync.needsReview(load()))
    }

    @Test fun inconsistentOrUnreadableEvidenceIsNeverATrustedEmptyJournal() {
        val op = BookCommand("A","cash","move","bank",12500L)
        for (bad in listOf(null,listOf(op,op),listOf(op.copy(confirmed=true)),listOf(op.copy(rupiah=0L)),
            listOf(op,op.copy(id="other",account="third")))) {
            val broken = object : CommandJournal {
                override fun snapshot() = bad
                override fun replace(expected: List<BookCommand>, next: List<BookCommand>) = error("must not write")
            }
            val view = BookSync<Long>(broken)
            val a = view.enter("A","cash",true,setOf("bank"))
            assertNull(view.request(a))
            assertTrue(view.needsReview(a))
            assertNull(view.transfer(a,"fresh","bank",12500L))
        }
    }

    @Test fun aRewoundOrReplacedSnapshotCannotUnlockAnObservedTransfer() {
        var snapshot = emptyList<BookCommand>()
        val disk = object : CommandJournal {
            override fun snapshot() = snapshot
            override fun replace(expected:List<BookCommand>,next:List<BookCommand>):Boolean {
                if (expected != snapshot) return false
                snapshot = next
                return true
            }
        }
        val view=BookSync<Long>(disk)
        val a=load(view)
        view.finish(view.transfer(a,"move","bank",12500L)!!,false)
        val pending=snapshot.single()
        for(bad in listOf(emptyList(),listOf(pending.copy(id="new")),listOf(pending.copy(to="other")))){
            snapshot=bad
            assertNull(view.request(a))
            assertTrue(view.needsReview(a))
            assertNull(view.transfer(a,"replacement","bank",12500L))
        }
        snapshot=listOf(pending)
        assertTrue(view.reconcile(view.review(a)!!,receipt))
        val confirmed=snapshot
        snapshot=listOf(pending)
        assertNull(view.request(a))
        snapshot=listOf(confirmed.single().copy(pair="different"))
        assertNull(view.request(a))
        snapshot=confirmed
        assertNotNull(view.request(a))
    }

    @Test fun thrownWritesBeforeAndAfterCommitAndReadFailuresNeverAuthorizeResend() {
        for(commit in listOf(false,true)){
            val disk=MemoryJournal()
            var failRead=false
            var failWrite=true
            val adapter=object : CommandJournal {
                override fun snapshot():List<BookCommand> {
                    if(failRead) error("read")
                    return disk.snapshot()
                }
                override fun replace(expected:List<BookCommand>,next:List<BookCommand>):Boolean {
                    if(failWrite && !commit) error("before")
                    val result=disk.replace(expected,next)
                    if(failWrite) error("after")
                    return result
                }
            }
            val view=BookSync<Long>(adapter)
            val a=load(view)
            assertNull(view.transfer(a,"move","bank",12500L))
            assertNull(view.visible(a))
            assertEquals(commit,view.needsReview(a))
            failWrite=false
            if(!commit) {
                val fresh=load(view)
                view.finish(view.transfer(fresh,"move","bank",12500L)!!,false)
            }
            val active=load(view)
            failRead=true
            assertNull(view.visible(active))
            assertTrue(view.needsReview(active))
            assertNull(view.request(active))
            failRead=false
            failWrite=true
            assertFalse(view.reconcile(view.review(active)!!,receipt))
            assertNull(view.visible(active))
            assertEquals(!commit,view.needsReview(active))
            val next=load(view)
            assertNull(view.transfer(next,"move","bank",12500L))
            assertEquals(1,disk.snapshot().size)
        }
    }

    @Test fun deniedPublicationConsumesTheReadWithoutCreatingTransportWork() {
        val source = load()
        var checks = 0
        val denied = PublicationGate { checks++; false }
        assertNull(sync.transfer(source, "move", "bank", 12500L, denied))
        assertEquals(1, checks)
        assertTrue(journal.snapshot().isEmpty())
        assertNull(sync.visible(source))
        assertNull(sync.transfer(source, "retry", "bank", 12500L))
        val fresh = load()
        assertNotNull(sync.transfer(fresh, "move", "bank", 12500L, PublicationGate { it() }))
        assertEquals(1, journal.snapshot().size)
    }

    @Test fun deniedReceiptPublicationRequiresAFreshReviewOfTheSamePair() {
        val scope = load()
        sync.finish(sync.transfer(scope, "move", "bank", 12500L)!!, false)
        val old = sync.review(scope)!!
        assertFalse(sync.reconcile(old, receipt, PublicationGate { false }))
        assertTrue(sync.needsReview(scope))
        assertFalse(sync.reconcile(old, receipt))
        assertTrue(sync.reconcile(sync.review(scope)!!, receipt, PublicationGate { it() }))
        assertEquals("pair", journal.snapshot().single().pair)
    }
}
