package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class RefundLedgerTest {
    @Test fun candidateSearchIsSymmetricAndRespectsReservedCapacity(){
        assertEquals(setOf("b","b2"),book.refundCandidates(credit).map { it.id }.toSet())
        assertEquals(setOf("r","r2"),book.refundCandidates(buy).map { it.id }.toSet())
        assertTrue(linked.refundCandidates(credit).isEmpty())
        assertEquals(listOf(other),linked.refundCandidates(buy))
        val full=linked.changeRefund(RefundShare("r2","b2",10L),false)
        assertEquals(listOf(buy),full.refundCandidates(other))
        assertTrue(full.refundCandidates(second).isEmpty())
        assertEquals(70L,full.refundIndex.remainingRoom(buy))
        assertEquals(10L,full.refundIndex.remainingRoom(other))
        assertTrue(book.refundCandidates(credit.copy(date=buy.date.minusDays(1))).isEmpty())
        assertTrue(book.refundCandidates(credit.copy(splits=buy.splits)).isEmpty())
    }

    @Test fun replacementReleasesOldAllocationWithoutPublishingAnIntermediateState(){
        val revised=first.copy(amount=55L,splitCategory=null)
        val changed=linked.replaceRefund(first,revised)
        assertEquals(5L,changed.refundIndex.available(credit))
        assertEquals(40L,changed.refundIndex.available(buy,"t"))
        assertEquals(5L,changed.refundIndex.available(buy))
        assertEquals(45L,changed.months[1].expense)
        assertEquals(40L,changed.months[1].spending.toMap()[travel]!!)
        assertTrue(runCatching { changed.replaceRefund(first,null) }.isFailure)
        assertTrue(runCatching { changed.replaceRefund(revised,revised.copy(amount=61L)) }.isFailure)
        assertTrue(runCatching { changed.replaceRefund(revised,revised.copy(refund="r2")) }.isFailure)
        assertTrue(runCatching { changed.trash("r").replaceRefund(revised,first) }.isFailure)
        assertEquals(linked,changed.replaceRefund(revised,first))
    }
    private val today = LocalDate.of(2026, 12, 15)
    private val bank = Account("a", "Bank", "#000000", "B", 500L)
    private val food = Category("f", "Makan", "#000000", "food")
    private val travel = food.copy(id="t", name="Jalan")
    private val wage = food.copy(id="w", name="Gaji")
    private val buy = Entry("b",today.minusMonths(1),bank,food,"",-100L,"cash",null,
        splits=listOf(SplitAllocation(travel,40L)))
    private val second = buy.copy(id="b2",date=today,signed=-70L,splits=emptyList())
    private val credit = second.copy(id="r",category=wage,signed=120L)
    private val other = credit.copy(id="r2",signed=20L)
    private val book = Ledger(today,listOf(bank),listOf(food,travel,wage),
        listOf(credit,other,second,buy),emptyList(),emptyList())
    private val first = RefundShare("r","b",30L,"t")
    private val next = RefundShare("r","b2",60L)
    private val linked = book.changeRefund(first,false).changeRefund(next,false)
    private fun tracker(vararg ids:String) = Tracker("id","Test",null,null,null,emptySet(),"#000000",
        rulesEnabled=false,manualLinks=ids.toSet())

    @Test fun monthlyReportsNetEachSideInItsOwnPeriodAndPreserveBankHistory() {
        assertEquals(book.entries,linked.entries)
        assertEquals(book.balances,linked.balances)
        assertEquals(book.months.map { it.points },linked.months.map { it.points })
        assertEquals(50L,linked.months[0].income)
        assertEquals(10L,linked.months[0].expense)
        assertEquals(70L,linked.months[1].expense)
        assertEquals(mapOf(food to 60L,travel to 10L),linked.months[1].spending.toMap())
        assertEquals(-10L,linked.netForCategories(setOf("t"),buy.date,today))
        assertEquals(120L,linked.months.first().entries.single { it.id=="r" }.signed)
        assertEquals(book,linked.changeRefund(next,true).changeRefund(first,true))
    }

    @Test fun trackerCountsOnlyLinkedSidesAndNeverSubtractsTwice() {
        assertEquals(-70L,linked.trackerActualNet(tracker("b")))
        assertEquals(30L,linked.trackerActualNet(tracker("r")))
        assertEquals(-40L,linked.trackerActualNet(tracker("r","b")))
        assertEquals(-50L,linked.trackerActualNet(tracker("r","b","b2")))
        assertEquals(20L,linked.trackerActualNet(tracker("r2")))
    }

    @Test fun budgetCreditsOriginalSplitOnlyWhenPlanCountedThePurchase() {
        val lines = listOf(food,travel,wage).map { BudgetLine(it.id,it.name,setOf(it.id),200L) }
        val plan = BudgetPlan("Plan",buy.date,today.plusDays(1),lines)
        assertEquals(listOf(-70L,-10L,50L),lines.map { linked.budgetNet(it,plan) })
        val december = plan.copy(start=today.withDayOfMonth(1))
        assertEquals(listOf(-10L,0L,80L),lines.map { linked.budgetNet(it,december) })
        assertEquals(30L,linked.budgetAllocations(lines[1],plan).single { it.first.date==today }.second)
    }

    @Test fun deletingEitherSideSuspendsOnlyItsLinksAndRestoreIsReversible() {
        val hidden = linked.trash("b")
        assertEquals(80L,hidden.months.first().income)
        assertEquals(0L,hidden.months[1].expense)
        assertEquals(linked.refunds,hidden.restore(hidden.deleted.single()).refunds)
        val both = hidden.trash("r")
        assertEquals(70L,both.months.first().expense)
        val restored = both.changeTrash(TrashChange(TrashAction.RestoreAll))
        assertEquals(linked.balances,restored.balances)
        assertEquals(10L,restored.months[0].expense)
        assertEquals(50L,restored.months[0].income)
        assertEquals(listOf(next),hidden.changeTrash(TrashChange(TrashAction.Purge,"b")).refunds)
        assertTrue(both.changeTrash(TrashChange(TrashAction.PurgeAll)).refunds.isEmpty())
    }

    @Test fun refuseConflictsIncludingSuspendedReservationsAndOverdrawnPrimary() {
        fun rejected(f:()->Ledger) { assertTrue(runCatching(f).isFailure) }
        rejected { linked.changeRefund(first,false) }
        rejected { linked.changeRefund(first.copy(amount=29L),true) }
        rejected { linked.changeRefund(first.copy(refund="r2",amount=11L),false) }
        rejected { book.changeRefund(first.copy(amount=61L,splitCategory=null),false) }
        rejected { linked.trash("r").changeRefund(first.copy(refund="r2",amount=15L),false) }
        rejected { linked.changeRefund(RefundShare("r2","b2",11L),false) }
        rejected { linked.simulate(linked.edit(second)) }
        assertFalse(linked.optimizationEligible(second))
        assertTrue(linked.changeRefund(next,true).optimizationEligible(second))
        val full = linked.changeRefund(RefundShare("r2","b2",10L),false)
        assertTrue(full.months[0].spending.isEmpty())
        assertEquals(0L,full.months[0].expense)
    }
}
