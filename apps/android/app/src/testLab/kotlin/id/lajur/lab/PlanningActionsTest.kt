package id.lajur.lab

import java.io.File
import javax.crypto.KeyGenerator
import org.junit.Assert.*
import org.junit.Test

class PlanningActionsTest{
    private val book by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private val day get()=book.asOf
    private val a get()=book.manualAccounts().first()
    private val food get()=book.categories.first{!it.protected}
    private val other get()=book.categories.first{!it.protected && it!=food}
    private fun entry(id:String,amount:Long=-12500L)=Entry(id,day,a,food,"Meal",amount,"cash",null)
    private fun schedule()=Bill("food","Food",day,12500L,BillType.Bill,BillFrequency.Monthly,
        Kind.Expense,true,day.minusMonths(1),null,day.dayOfMonth,a.id,food.id)
    private fun restart(l:Ledger):Ledger{
        val key=KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val current=requireNotNull(Session(ledger=l).committedBook())
        val next=BookCodec.open(BookCodec.seal(current,key),key).session()
        assertEquals(current,next.committedBook())
        assertNull(next.panel)
        return requireNotNull(next.ledger)
    }
    private fun reject(action:()->Unit){assertTrue(runCatching(action).isFailure)}

    @Test fun paidRowsCannotSettleTwoSchedulesOrEnterDuplicateCleanup(){
        val bill=schedule()
        val row=entry("entry")
        val start=book.copy(bills=listOf(bill,bill.copy(id="second")),entries=listOf(row))
        val next=restart(start.changeBill(BillChange.Match(bill.id,day,row.id)))
        assertEquals(start.entries,next.entries)
        assertEquals(start.balances,next.balances)
        assertFalse(next.optimizationEligible(row))
        assertTrue(next.billMatches(next.bills.single{it.id=="second"}).isEmpty())
        reject{next.changeBill(BillChange.Match("second",day,row.id))}
        reject{next.changeBill(BillChange.Match(bill.id,day,row.id))}
        val linked=next.bills.single{it.id==bill.id}.periods.single()
        assertEquals(row.id,linked.transactionId)
        val undo=restart(next.changeBill(BillChange.Reopen(bill.id,linked)))
        assertEquals(start.entries,undo.entries)
        assertEquals(day,undo.bills.single{it.id==bill.id}.due)
        assertEquals(listOf(row),undo.billMatches(bill))
        reject{undo.changeBill(BillChange.Reopen(bill.id,linked))}
    }

    @Test fun matchingNeverUsesTransfersPlansMismatchedAccountsOrRefunds(){
        val b=schedule()
        val row=entry("valid")
        val rows=listOf(row,row.copy(id="wrong",account=book.accounts.first{it!=a}),row.copy(id="transfer",transfer="t"),
            row.copy(id="fee",balanceAdjustment=true),row.copy(id="split",splits=listOf(SplitAllocation(other,10))),
            entry("income",12500L),entry("amount",-12501L),entry("buy"),entry("refund",100))
        val l=book.copy(entries=rows,planned=listOf(row.copy(id="future",isPlanned=true)),
            refunds=listOf(RefundShare("refund","buy",100L)),bills=listOf(b))
        assertEquals(listOf(row),l.billMatches(b))
        assertEquals("income",l.billMatches(b.copy(direction=Kind.Income)).single().id)
        assertTrue(l.billMatches(b.copy(payeeId="unrelated")).isEmpty())
        for(e in rows.drop(1))reject{l.changeBill(BillChange.Match(b.id,day,e.id))}
    }

    @Test fun matchingWindowsHaveInclusiveEdgesAndStableTieBreaks(){
        for((frequency,tolerance) in BillFrequency.entries.zip(listOf(3L,7L,15L,45L,90L,182L))){
            val b=schedule().copy(frequency=frequency,start=day.minusYears(2))
            val l=book.copy(entries=listOf(entry("b"),entry("a"),entry("edge").copy(date=day.minusDays(tolerance)),
                entry("outside").copy(date=day.minusDays(tolerance+1))))
            assertEquals(listOf("a","b","edge"),l.billMatches(b).map{it.id})
        }
        val feb=java.time.LocalDate.of(2026,2,28)
        val b=schedule().copy(due=feb,anchorDay=28,start=feb)
        val test=book.copy(entries=listOf(entry("tie").copy(date=feb.plusDays(14)),entry("later").copy(date=feb.plusDays(15))))
        assertEquals("tie",test.billMatches(b).single().id)
    }

    @Test fun reopenOnlyTheLatestPeriodAndPreserveAnExistingPosting(){
        val b=schedule().copy(type=BillType.Installment,maxOccurrences=2,due=day.minusMonths(1))
        val base=book.copy(bills=listOf(b))
        val first=base.changeBill(BillChange.Skip(b.id,requireNotNull(b.due)))
        val second=first.changeBill(BillChange.Pay(b.id,day,true,"instalment"))
        assertTrue(second.bills.single().completed)
        val periods=second.bills.single().periods
        reject{second.changeBill(BillChange.Reopen(b.id,periods.first()))}
        val back=second.changeBill(BillChange.Reopen(b.id,periods.last()))
        assertTrue(back.bills.single().active)
        assertEquals(day,back.bills.single().due)
        assertEquals(second.entries,back.entries)
        assertEquals(second.balances,back.balances)
    }

    @Test fun trackingLinesReconcileNetSplitRefundsAndExcludePlans(){
        val row=entry("buy").copy(splits=listOf(SplitAllocation(other,4000)))
        val tracker=Tracker("t","T",null,null,null,emptySet(),"#123456",rulesEnabled=false,
            manualLinks=setOf("buy","refund","planned"))
        val start=book.copy(entries=listOf(row,entry("refund",1000)),planned=listOf(entry("planned").copy(isPlanned=true)),
            refunds=listOf(RefundShare("refund","buy",1000L,other.id)),catalog=book.catalog.copy(trackers=listOf(tracker)))
        val line=TrackerLine("first","Food",10000,setOf(food.id))
        val second=TrackerLine("other","Other",null,setOf(other.id))
        val next=restart(start.changeTracker(TrackerChange.Lines("t",listOf(line,second))))
        val actual=next.catalog.trackers.single()
        val totals=next.lineTotals(actual)
        assertEquals(8500L,totals[line.id])
        assertEquals(3000L,totals[second.id])
        assertEquals(next.trackerValue(actual),totals.values.sum())
        assertEquals(start.balances,next.balances)
        val revised=next.changeTracker(TrackerChange.Lines("t",listOf(second.copy(name="Food 2",limit=5000))))
        assertEquals("Food 2",revised.catalog.trackers.single().lines.single().name)
        assertEquals(actual.manualLinks,revised.catalog.trackers.single().manualLinks)
    }

    @Test fun badTrackingLinesAndArchivedEditsFailBeforeCommit(){
        val t=book.catalog.trackers.first()
        val line=TrackerLine("row","Food",100,setOf(food.id))
        for(bad in listOf(line,line.copy(id="b",name="Meals"),line.copy(id="b",categoryIds=setOf(other.id)),
            line.copy(id="b",name="B",limit=0,categoryIds=setOf(other.id)),line.copy(id="b",name="B",categoryIds=setOf("missing")))){
            reject{book.changeTracker(TrackerChange.Lines(t.id,listOf(line,bad)))}
        }
        val locked=book.changeTracker(TrackerChange.Status(t.id,TrackerStatus.Archived))
        reject{locked.changeTracker(TrackerChange.Lines(t.id,listOf(line)))}
    }

    @Test fun categoryReplacementMigratesLineOrRejectsAmbiguousOwners(){
        val tracker=book.catalog.trackers.first()
        val base=book.changeCategory(CategoryChange.Save("extra","Extra","#4384ce","food-20-filled",null,emptySet(),false,true))
        val line=TrackerLine("row","Food",100,setOf("extra"))
        val updated=base.changeTracker(TrackerChange.Lines(tracker.id,listOf(line)))
        reject{updated.changeCategory(CategoryChange.Delete("extra",null))}
        val merged=updated.changeCategory(CategoryChange.Delete("extra",food.id))
        assertEquals(setOf(food.id),merged.catalog.trackers.first().lines.single().categoryIds)
        val blocked=base.changeTracker(TrackerChange.Lines(tracker.id,listOf(line,TrackerLine("m","More",null,setOf(food.id)))))
        reject{blocked.changeCategory(CategoryChange.Delete("extra",food.id))}
    }

    @Test fun savingEnvelopeCapsEachNeedAndOnlyExplicitPlansSurvive(){
        fun goal(id:String,amount:Long,offset:Long)=Goal(id,id,amount,day.plusDays(offset),"#336699",0,emptyList())
        val first=goal("first",400,4)
        val second=goal("second",800,8)
        val start=book.copy(catalog=book.catalog.copy(goals=listOf(second,goal("pause",30,1).copy(status=GoalStatus.Paused),first)))
        val plan=start.fundingPreview(550)
        assertEquals(listOf("first","second"),plan.map{it.goal.id})
        assertEquals(listOf(400L,150L),plan.map{it.allocation})
        assertEquals(1200L,start.fundingPreview(10000).sumOf{it.allocation})
        assertNull(start.catalog.goals.last().plannedMonthly)
        val next=restart(start.changeGoal(GoalChange.Monthly(first.id,250)))
        assertEquals(250L,next.catalog.goals.last().plannedMonthly)
        assertEquals(start.entries,next.entries)
        assertEquals(start.balances,next.balances)
        assertEquals(first,next.changeGoal(GoalChange.Monthly(first.id,null)).catalog.goals.last())
        reject{next.changeGoal(GoalChange.Monthly(first.id,0))}
        reject{next.fundingPreview(-5)}
    }

    @Test fun reverseGeneratedPaymentAfterRestartRestoresCashAndReservesTheDraft(){
        val b=schedule()
        val original=book.copy(bills=listOf(b))
        val paid=restart(original.changeBill(BillChange.Pay(b.id,day,true,"pay-1")))
        val reverse=BillChange.Reverse(b.id,paid.bills.single().periods.single())
        val back=restart(paid.changeBill(reverse))
        assertEquals(original.balances,back.balances)
        assertEquals(original.entries,back.entries)
        assertEquals(b,back.bills.single())
        assertEquals(original.deleted,back.deleted)
        assertFalse(back.entries.any{it.id=="pay-1"})
        reject{back.changeBill(reverse)}
        reject{back.changeBill(BillChange.Pay(b.id,day,true,"pay-1"))}
    }
    @Test fun unlinkEarlierPeriodRetainsBothPaymentsAndCurrentDue(){
        val b=schedule().copy(due=day.minusMonths(1))
        val history=book.copy(bills=listOf(b)).changeBill(BillChange.Pay(b.id,b.due!!,true,"first"))
            .changeBill(BillChange.Pay(b.id,day,true,"second"))
        val p=history.bills.single().periods.first()
        val request=BillChange.Unlink(b.id,p)
        val released=restart(history.changeBill(request))
        assertEquals(history.balances,released.balances)
        assertEquals(history.entries,released.entries)
        assertEquals(history.bills.single().due,released.bills.single().due)
        assertEquals(BillPeriod(p.due,BillPeriodStatus.Paid),released.bills.single().periods.first())
        assertEquals("second",released.bills.single().periods.last().transactionId)
        reject{released.changeBill(request)}
    }
    @Test fun reversingMatchedEntryNeverDeletesItAndEditedGeneratedAmountIsBlocked(){
        val b=schedule()
        val original=book.copy(bills=listOf(b),entries=listOf(entry("manual")))
        val paid=original.changeBill(BillChange.Match(b.id,day,"manual"))
        val restored=paid.changeBill(BillChange.Reverse(b.id,paid.bills.single().periods.single()))
        assertEquals(original.entries,restored.entries)
        assertEquals(original.deleted,restored.deleted)
        val auto=original.changeBill(BillChange.Pay(b.id,day,true,"generated"))
        val changed=auto.copy(entries=auto.entries.map{if(it.id=="generated")it.copy(signed=-42)else it})
        reject{changed.changeBill(BillChange.Reverse(b.id,auto.bills.single().periods.single()))}
    }

    @Test fun batchPaymentsRejectAmbiguityDuplicatesAndStaleDatesWithoutPartialChanges(){
        val bill=schedule()
        val second=bill.copy(id="second",expectedAmount=6000)
        val base=book.copy(entries=listOf(entry("one"),entry("two",-6000)),bills=listOf(bill,second))
        val first=BillChange.Match(bill.id,day,"one")
        val last=BillChange.Match(second.id,day,"two")
        reject{base.matchPayments(listOf(first,last.copy(due=day.plusDays(1))))}
        reject{base.matchPayments(listOf(first,first))}
        reject{base.matchPayments(listOf(first,last.copy(row="one")))}
        val tied=base.copy(bills=base.bills+second.copy(id="also"))
        reject{tied.matchPayments(listOf(first,last))}
        assertTrue(tied.bills.all{it.periods.isEmpty()})
        val result=restart(base.matchPayments(listOf(first,last)))
        assertEquals(base.entries,result.entries)
        assertEquals(base.balances,result.balances)
        assertEquals(setOf("one","two"),result.bills.map{it.periods.single().transactionId}.toSet())
        reject{result.matchPayments(listOf(first,last))}
    }

    @Test fun coverUsesPostedSplitAmountsReservesScheduledExpensesAndIgnoresFutureIncome(){
        val month=java.time.YearMonth.from(day)
        val plan=initialBudget(month).copy(lines=listOf(
            BudgetLine("short","Short",setOf(food.id),2000),
            BudgetLine("free","Free",setOf(other.id),10000)))
        val row=entry("split",-12000).copy(splits=listOf(SplitAllocation(other,3000)))
        val pending=entry("pending",-4000).copy(category=other,isPlanned=true)
        val income=pending.copy(id="income",signed=60000)
        val base=book.copy(entries=listOf(row),planned=listOf(pending,income),refunds=emptyList(),
            catalog=book.catalog.copy(budget=plan,budgetHistory=emptyList()))
        val proposal=base.coverShortfall(plan,"short")!!
        assertEquals(7000L,proposal.shortfall.longValueExact())
        assertEquals(3000L,proposal.covered)
        assertEquals(4000L,proposal.outstanding.longValueExact())
        val after=restart(base.changeBudget(BudgetChange.Layout(plan,proposal.after)))
        assertEquals(listOf(5000L,7000L),after.catalog.budget!!.lines.map{it.assigned})
        assertEquals(base.balances,after.balances)
        assertEquals(base.planned,after.planned)
        assertNull(after.coverShortfall(plan,"short"))
        assertEquals(0L,after.coverShortfall(after.catalog.budget!!,"short")!!.covered)
        reject{after.changeBudget(BudgetChange.Layout(plan,proposal.after))}
        assertNull(base.copy(asOf=plan.end).coverShortfall(plan,"short"))
    }

    @Test fun reverseTrashedPaymentOnlyOnceAndKeepAPausedSchedulePaused(){
        val b=schedule()
        val original=book.copy(bills=listOf(b))
        val paid=original.changeBill(BillChange.Pay(b.id,day,true,"autopay"))
            .changeBill(BillChange.Toggle(b.id))
        val p=paid.bills.single().periods.single()
        val trashed=paid.trash("autopay")
        val after=restart(trashed.changeBill(BillChange.Reverse(b.id,p)))
        assertEquals(trashed.balances,after.balances)
        assertEquals(original.balances,after.balances)
        assertEquals(original.deleted,after.deleted)
        assertFalse(after.bills.single().active)
        assertEquals(day,after.bills.single().due)
        val purged=trashed.changeTrash(TrashChange(TrashAction.Purge,"autopay"))
        assertEquals(BillPeriod(day,BillPeriodStatus.Paid),purged.bills.single().periods.single())
    }
}
