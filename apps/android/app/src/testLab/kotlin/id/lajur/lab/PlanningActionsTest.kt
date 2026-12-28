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
        val tolerances=mapOf(BillFrequency.Daily to 0L,BillFrequency.Weekly to 3L,
            BillFrequency.Biweekly to 7L,BillFrequency.Monthly to 15L,BillFrequency.Quarterly to 45L,
            BillFrequency.SemiAnnual to 90L,BillFrequency.Annual to 182L)
        assertEquals(BillFrequency.entries.toSet(),tolerances.keys)
        for((frequency,tolerance) in tolerances){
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
        reject{original.changeBill(BillChange.Pay(b.id,day,true,"generated"))}
        val auto=original.changeBill(BillChange.Pay(b.id,day,true,"generated",reviewedDuplicate=true))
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

    @Test fun cp41PostponingOnceKeepsTheSeriesAndSurvivesReopening(){
        val jan=java.time.LocalDate.of(2028,1,31)
        val feb=java.time.LocalDate.of(2028,2,29)
        val original=schedule().copy(due=jan,anchorDay=31)
        val l=book.copy(bills=listOf(original))
        val shifted=jan.plusDays(4)
        val change=BillChange.Postpone(original.id,jan,shifted)
        val delayed=restart(l.changeBill(change))
        assertEquals(listOf(shifted,feb,jan.plusMonths(2)),delayed.bills.single().upcomingDates(3))
        assertEquals(l.bills,delayed.changeBill(BillChange.Postpone(original.id,shifted,jan)).bills)
        reject{delayed.changeBill(change)}
        reject{l.changeBill(change.copy(until=feb))}
        reject{delayed.changeBill(BillChange.Skip(original.id,jan))}
        val skipped=delayed.changeBill(BillChange.Skip(original.id,shifted))
        val next=skipped.bills.single()
        assertEquals(feb,next.due)
        assertEquals(jan,next.periods.single().originalDue)
        val open=restart(skipped.changeBill(BillChange.Reopen(original.id,next.periods.single())))
        assertEquals(delayed.bills,open.bills)
        assertEquals(l.balances,open.balances)
        for((cadence,expected) in listOf(BillFrequency.Weekly to jan.plusDays(7),
            BillFrequency.Biweekly to jan.plusDays(14),BillFrequency.Monthly to feb,
            BillFrequency.Quarterly to jan.plusMonths(3),BillFrequency.SemiAnnual to jan.plusMonths(6),
            BillFrequency.Annual to jan.plusYears(1))){
            val one=l.copy(bills=listOf(original.copy(frequency=cadence))).changeBill(change)
            assertEquals(listOf(shifted,expected),one.bills.single().upcomingDates(2))
            val paid=one.changeBill(BillChange.Pay(original.id,shifted,false,"unused"))
            assertEquals(expected,paid.bills.single().due)
            assertEquals(one.entries,paid.entries)
        }
        val leap=original.copy(frequency=BillFrequency.Annual,due=feb,anchorDay=29)
        assertEquals(feb.plusYears(4),leap.upcomingDates(5).last())
        assertEquals(28,leap.upcomingDates(2).last().dayOfMonth)
    }

    @Test fun cp41CalendarDailyAndDelayedWeekAgreeWithAllBalanceWindows(){
        val daily=schedule().copy(frequency=BillFrequency.Daily)
        val l=book.copy(bills=listOf(daily))
        assertEquals(30,l.billWindow().size)
        for(n in listOf(7,30,90)){
            val days=l.projectBills(a,n,true).days
            assertEquals(daily.upcomingDates(n),days.map{it.causes.single().date})
            assertEquals((l.balances.getValue(a)-daily.amount*n).toBigInteger(),days.last().closing)
        }
        assertEquals(listOf("today"),l.copy(entries=listOf(entry("today"),entry("old").copy(date=day.minusDays(1))))
            .billMatches(daily).map{it.id})
        reject{l.changeBill(BillChange.Postpone(daily.id,day,day.plusDays(1)))}
        val weekly=daily.copy(frequency=BillFrequency.Weekly,due=day.minusDays(6))
        val moved=book.copy(bills=listOf(weekly)).changeBill(BillChange.Postpone(weekly.id,day.minusDays(6),day))
        assertEquals(6,moved.billWindow().size)
        assertEquals(moved.billWindow(),moved.projectBills(a,30,true).days.flatMap{it.causes})
        assertEquals(14,moved.projectBills(a,90,true).days.sumOf{it.causes.size})
    }

    @Test fun cp41StoppedAndCompletedSeriesRetainHistoryWithoutFurtherDebits(){
        val bill=schedule().copy(end=day)
        val base=book.copy(bills=listOf(bill))
        val done=restart(base.changeBill(BillChange.Pay(bill.id,day,false,"done")))
        assertTrue(done.bills.single().completed)
        assertNull(done.bills.single().due)
        reject{done.changeBill(BillChange.Toggle(bill.id))}
        val reopened=done.changeBill(BillChange.Reopen(bill.id,done.bills.single().periods.single()))
        assertEquals(base.bills,reopened.bills)
        val paid=book.copy(bills=listOf(schedule())).changeBill(BillChange.Pay(bill.id,day,true,"last"))
        val stopped=restart(paid.changeBill(BillChange.Stop(bill.id)))
        assertTrue(stopped.billWindow().isEmpty())
        assertEquals(paid.entries,stopped.entries)
        assertEquals(paid.bills.single().periods,stopped.bills.single().periods)
        reject{stopped.changeBill(BillChange.Toggle(bill.id))}
        reject{stopped.changeBill(BillChange.Pay(bill.id,day.plusMonths(1),true,"again"))}
        assertEquals(stopped.entries,stopped.changeBill(BillChange.Delete(bill.id)).entries)
    }

    @Test fun cp41OneTrialMovesBothTransferLegsAndRecomputesFirstShortfall(){
        val target=book.activeManual().last()
        val n=book.balances.getValue(a)+400
        val out=entry("out",-n).copy(isPlanned=true,transfer="pair",date=day.plusDays(1))
        val incoming=out.copy(id="in",account=target,signed=n)
        val wage=entry("wage",500).copy(isPlanned=true,date=day.plusDays(2))
        val base=book.copy(planned=listOf(out,incoming,wage))
        val before=base.forwardBalances(7)
        assertEquals((-400).toBigInteger(),before.shortfalls().single().second.closing)
        val trial=PlanTrial(out.id,day.plusDays(3),n)
        val after=base.trialBalances(7,trial)
        assertTrue(after.shortfalls().isEmpty())
        assertEquals(trial.on,after.getValue(target).single().date)
        assertEquals(before.getValue(a).last().closing,after.getValue(a).last().closing)
        val smaller=base.trialBalances(7,trial.copy(id="in",on=out.date,amount=100))
        assertEquals(100.toBigInteger(),smaller.getValue(a).first().expense)
        assertEquals(100.toBigInteger(),smaller.getValue(target).first().income)
        reject{base.trialBalances(7,trial.copy(amount=0))}
        reject{base.trialBalances(7,trial.copy(on=day.plusDays(8)))}
        reject{base.copy(planned=listOf(out)).trialBalances(7,trial)}
        assertEquals(before,base.forwardBalances(7))
        assertEquals(book.balances,base.balances)
    }

    @Test fun cp41SwitchingAccountDoesNotRewriteAnEarlierReceiptOrTracker(){
        val original=schedule()
        val tracker=Tracker("food","Food",null,null,40000,setOf(food.id),"#112233",
            rulesEnabled=true)
        val start=book.copy(bills=listOf(original),catalog=book.catalog.copy(trackers=listOf(tracker)))
        val paid=start.changeBill(BillChange.Pay(original.id,day,true,"meal"))
        val b=paid.bills.single()
        val target=book.activeManual().last()
        val edit=BillChange.Save(b.id,b.name,99L,b.type,b.frequency,b.direction,b.start,b.end,b.due,
            target.id,b.categoryId,b.notes,b.color,null,false)
        val changed=restart(paid.changeBill(edit))
        val next=changed.bills.single()
        assertEquals(target.id,next.accountId)
        assertEquals(original.expectedAmount,next.periods.single().expected)
        assertEquals(a,changed.paymentTimeline(next).single().entry!!.account)
        assertEquals(1,changed.trackerRows(changed.catalog.trackers.single()).count{it.id=="meal"})
        assertEquals(paid.balances,changed.balances)
        assertEquals(paid.entries,changed.entries)
    }
}
