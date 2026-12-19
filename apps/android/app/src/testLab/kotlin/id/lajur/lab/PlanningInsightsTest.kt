package id.lajur.lab

import java.io.File
import java.time.LocalDate
import java.time.YearMonth
import org.junit.Assert.*
import org.junit.Test

class PlanningInsightsTest {
    private val book by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private val today get()=book.asOf
    private val goal get()=book.catalog.goals.first().copy(shares=emptyList(),plannedMonthly=null)
    @Test fun requiredDepositsAreRoundedUpAtTheThirtyDayBoundary(){
        fun need(days:Long)=book.goalNeed(goal.copy(due=today.plusDays(days),target=1000))
        assertTrue(need(-2).near)
        assertEquals(0L,need(30).demand)
        assertEquals(1000L,need(30).monthly)
        assertFalse(need(31).near)
        assertEquals(982L,need(31).demand)
        assertEquals(305L,need(100).demand)
        assertEquals(1L,need(50000).demand)
        assertNull(book.goalNeed(goal.copy(due=null)).monthly)
    }
    @Test fun savingsUseCompletePeriodsNearestDeadlineFirstAndExcludePausedOrFunded(){
        val a=goal.copy(id="a",target=1000,due=today.plusDays(100),plannedMonthly=500)
        val b=a.copy(id="b",due=null,plannedMonthly=300)
        val c=a.copy(id="c",due=today)
        val d=a.copy(id="d",due=today.plusDays(31))
        val list=listOf(b,a,c,d,a.copy(id="e",status=GoalStatus.Paused),a.copy(id="f",status=GoalStatus.Archived),
            book.catalog.goals.first().copy(id="complete",target=1))
        val l=book.copy(catalog=book.catalog.copy(goals=list))
        val result=l.savingPlan()
        assertEquals(listOf("c","d","a","b"),result.items.map{it.goal.id})
        assertEquals(1782L,result.required)
        assertEquals(1000L,result.due)
        assertEquals(11,result.months)
        val net=l.months.drop(1).map{it.income-it.expense}.sorted()
        assertEquals(net[5],result.saving)
        val threshold=SavingPlan(result.items,1482,3)
        assertEquals(setOf("d","a"),threshold.funded)
        assertTrue(SavingPlan(result.items,null,2).funded.isEmpty())
        assertEquals(result,l.copy(entries=l.entries.filter{it.date<today.withDayOfMonth(1)}).savingPlan())
    }
    @Test fun projectionsRequireEvidenceAndHandleOverflowAndMonthEnds(){
        assertNull(medianRupiah(listOf(100L,200L)))
        assertEquals(-2L,medianRupiah(listOf(-9L,-2L,-1L,10L)))
        assertEquals(Long.MAX_VALUE,medianRupiah(List(4){Long.MAX_VALUE}))
        assertEquals(0L,monthsToSave(0,null))
        assertNull(monthsToSave(1,0))
        assertNull(monthsToSave(2,-1))
        assertEquals(Long.MAX_VALUE,monthsToSave(Long.MAX_VALUE,1))
        assertEquals(3L,monthsToSave(12001,6000))
        assertEquals(LocalDate.of(2024,2,29),LocalDate.of(2024,1,31).plusMonths(monthsToSave(10,10)!!))
        assertNull(book.goalHistory(goal).pace)
    }
    @Test fun monthEndGoalBalancesUseCurrentSharesWithoutReplayingFutureDeposits(){
        val a=book.accounts.first().copy(id="recent",openingDate=today.minusMonths(2),opening=20000)
        val l=book.copy(accounts=book.accounts+a,catalog=book.catalog.copy(goals=emptyList()))
        val g=goal.copy(shares=listOf(GoalShare(a.id,50)))
        val history=l.goalHistory(g)
        assertEquals(2,history.amounts.size)
        assertEquals(listOf(10000L,10000L),history.amounts.map{it.second})
        assertNull(history.pace)
        for(old in book.catalog.goals){
            val actual=book.goalHistory(old)
            assertTrue(actual.amounts.size<=7)
            for((m,amount) in actual.amounts){
                assertTrue(m<YearMonth.from(today))
                val previous=book.copy(entries=book.entries.filter{it.date<=m.atEndOfMonth()})
                assertEquals(previous.goalValue(old),amount)
            }
        }
    }
    @Test fun trackerUsesNetPostedRowsAndCountsBothBoundaries(){
        val row=book.entries.first{it.isCashFlow}.copy(id="food",date=today,signed=-101,splits=emptyList())
        val plan=row.copy(id="later",signed=-1000,date=today.plusDays(1),isPlanned=true)
        val l=book.copy(entries=listOf(row),planned=listOf(plan))
        val t=book.catalog.trackers.first().copy(limit=200,start=today.minusDays(1),end=today.plusDays(2),
            ruleLinks=setOf("food","later"),manualLinks=setOf("food"),kind=TrackerKind.Spending)
        val stats=l.trackerStats(t)
        assertEquals(1,stats.count)
        assertEquals(1,stats.planned)
        assertEquals(4L,stats.days)
        assertEquals(2L,stats.elapsed)
        assertEquals(51L,stats.daily)
        assertEquals(202L,stats.projection)
        assertEquals(33L,stats.allowance)
        assertEquals(false,stats.onTrack)
        assertEquals(101L,stats.categories.single().second)
        val income=l.copy(entries=listOf(row.copy(signed=101)))
        assertEquals(true,income.trackerStats(t.copy(kind=TrackerKind.IncomeTarget)).onTrack)
        assertEquals(false,income.trackerStats(t.copy(kind=TrackerKind.IncomeCap)).onTrack)
        assertEquals(34L,income.trackerStats(t.copy(kind=TrackerKind.IncomeTarget,limit=201)).allowance)
        assertNull(l.trackerStats(t.copy(start=null)).daily)
        assertNull(l.trackerStats(t.copy(end=today.minusDays(1))).projection)
        assertNull(l.trackerStats(t.copy(start=today.plusDays(1))).daily)
        assertNull(l.trackerStats(t.copy(status=TrackerStatus.Archived)).projection)
        assertNull(l.trackerStats(t.copy(limit=null)).allowance)
    }
    @Test fun trackerCategoryAmountsMatchFilteredJournalEvenAcrossSplitRefunds(){
        val income=book.entries.filter{it.refundable() && it.signed>1000 && it.splits.isEmpty()}.maxBy{it.date}
        val out=book.refundCandidates(income).first{it.signed < -2000}
        val category=book.categories.first{it!=out.category&&!it.protected}
        val revised=book.copy(entries=book.entries.map{if(it==out)it.copy(splits=listOf(SplitAllocation(category,1500)))else it})
            .changeRefund(RefundShare(income.id,out.id,600,category.id),false)
        val t=book.catalog.trackers.first().copy(kind=TrackerKind.Spending,manualLinks=setOf(out.id),ruleLinks=emptySet())
        val l=revised.copy(catalog=revised.catalog.copy(trackers=listOf(t)))
        val stats=l.trackerStats(t)
        assertEquals(900L,stats.categories.single{it.first.id==category.id}.second)
        assertEquals(l.trackerValue(t),stats.categories.sumOf{it.second})
        assertEquals(l.trackerValue(t),stats.monthly.sumOf{it.second})
        for((c,v) in stats.categories){
            val f=JournalFilter(source=JournalSource.Tracker(t.id),categoryId=c.id,cashOnly=true)
            assertEquals(v,-l.collectJournal(JournalQuery("",f,YearMonth.from(today))).net)
        }
    }
    @Test fun plansPartitionOverdueTodayWeekAndMonthWithoutPosting(){
        val base=book.planned.first()
        val days=listOf(-1,0,1,7,8,30,31)
        val rows=days.map{base.copy(id="p"+it,date=today.plusDays(it.toLong()),note="Day "+it)}
        val l=book.copy(planned=rows.reversed())
        assertEquals(rows.take(2),l.scheduled(PlanPeriod.Due,""))
        assertEquals(rows.subList(2,4),l.scheduled(PlanPeriod.Week,""))
        assertEquals(rows.subList(2,6),l.scheduled(PlanPeriod.Month,""))
        assertEquals(listOf(rows[3]),l.scheduled(PlanPeriod.All," day 7 "))
        assertEquals(book.balances,l.balances)
        assertTrue(l.scheduled(PlanPeriod.All,"NoResult").isEmpty())
    }
    @Test fun cashIntervalsAndSixMonthPivotsReconcileWithJournal(){
        for(m in book.months){
            for(width in listOf(1,7)){
                val parts=book.flowIntervals(m,width)
                assertEquals(m.month.atDay(1),parts.first().from)
                assertEquals(m.points.last().date,parts.last().through)
                assertTrue(parts.zipWithNext().all{(a,b)->a.through.plusDays(1)==b.from})
                assertEquals(m.income,parts.sumOf{it.income})
                assertEquals(m.expense,parts.sumOf{it.expense})
                for(p in parts)assertEquals(p.net,book.collectJournal(JournalQuery("",p.criteria,m.month)).net)
            }
        }
        for(axis in PivotAxis.entries){
            val key=book.pivot(book.months.first(),axis).first().key
            val series=book.pivotHistory(book.months.first(),axis,key)
            assertEquals(6,series.size)
            for((m,line) in series){
                val f=pivotFilter(axis,key).copy(monthOnly=false,from=m.atDay(1),until=minOf(m.atEndOfMonth(),today))
                assertEquals(line.net,book.collectJournal(JournalQuery("",f,m)).net)
            }
        }
    }
    @Test fun perAccountChangesBalanceThroughNewAccountsTransfersAndCorrections(){
        val account=book.accounts.first().copy(id="new",opening=12200,openingDate=today)
        val correction=book.entries.first().copy(account=account,id="value",signed=55,date=today,balanceAdjustment=true,transfer=null)
        val l=book.copy(accounts=book.accounts+account,entries=book.entries+correction)
        for(m in l.months){
            val parts=l.periodAccounts(m)
            assertEquals(m.opening,parts.sumOf{it.start})
            assertEquals(m.closing,parts.sumOf{it.end})
            assertEquals(m.closing-m.opening,parts.sumOf{it.change})
            for(p in parts)assertEquals(p.change,p.opened+p.moves+p.flow+p.adjustments)
        }
        val last=l.periodAccounts(l.months.first()).single{it.account==account}
        assertEquals(12200L,last.opened)
        assertEquals(55L,last.adjustments)
        assertEquals(0L,last.flow)
    }
    @Test fun calendarRespectsLeapDatesInstallmentLimitsPausesAndUnknownAmounts(){
        val first=LocalDate.of(2024,1,31)
        val b=book.bills.first().copy(due=first,anchorDay=31,frequency=BillFrequency.Monthly,type=BillType.Installment,
            active=true,completed=false,historicalPaid=1,maxOccurrences=5,end=null,
            periods=listOf(BillPeriod(first.minusMonths(1),BillPeriodStatus.Skipped)))
        assertEquals(listOf(first,LocalDate.of(2024,2,29),LocalDate.of(2024,3,31)),b.upcomingDates(6))
        assertEquals(listOf(first),b.copy(end=first).upcomingDates(6))
        assertTrue(b.copy(active=false).upcomingDates(6).isEmpty())
        assertTrue(b.copy(maxOccurrences=2).upcomingDates(6).isEmpty())
        assertTrue(b.copy(completed=true).upcomingDates(6).isEmpty())
        val weekly=b.copy(type=BillType.Bill,maxOccurrences=null,frequency=BillFrequency.Weekly,due=today,expectedAmount=null)
        val l=book.copy(bills=listOf(weekly,b.copy(id="late",due=today.minusDays(1)),weekly.copy(id="after",due=today.plusDays(30))))
        val dates=l.billWindow()
        assertEquals(6,dates.size)
        assertEquals(today.minusDays(1),dates.first().date)
        assertEquals(today.plusDays(28),dates.last().date)
        assertTrue(dates.drop(1).all{it.signed==null})
        assertEquals(book.entries,l.entries)
    }
    private fun schedule()=book.bills.first().copy(id="weekly",due=today,start=today,frequency=BillFrequency.Weekly,
        active=true,completed=false,maxOccurrences=null,historicalPaid=0,periods=emptyList(),end=null,
        accountId=book.manualAccounts().first().id,expectedAmount=100L,direction=Kind.Expense)
    @Test fun simulatesInclusiveWindowsAndExcludesOtherAccountsAndSeparatePlans(){
        val a=book.manualAccounts().first()
        val b=schedule()
        val l=book.copy(bills=listOf(b,b.copy(id="other",accountId=book.manualAccounts().last().id),
            b.copy(id="outside",due=today.plusDays(90)),b.copy(id="unassigned",accountId=null)))
        val initial=book.balances.getValue(a).toBigInteger()
        for((n,count) in listOf(7 to 1,30 to 5,90 to 13)){
            val p=l.projectBills(a,n,true)
            assertEquals(n,p.days.size)
            assertEquals(today.plusDays(n-1L),p.days.last().date)
            assertEquals(initial-(count*100L).toBigInteger(),p.days.last().closing)
            assertTrue(p.ignored.isEmpty())
        }
    }
    @Test fun highlightsTemporaryShortfallsAndCanWithholdIncome(){
        val a=book.manualAccounts().first()
        val b=schedule().copy(maxOccurrences=1,due=today.plusDays(1))
        val empty=book.copy(entries=emptyList(),planned=emptyList(),refunds=emptyList(),deleted=emptyList(),
            accounts=book.accounts.map{if(it==a)it.copy(opening=70L)else it},bills=listOf(b,
                b.copy(id="partial",direction=Kind.Income,expectedAmount=20L),
                b.copy(id="salary",direction=Kind.Income,due=today.plusDays(2))))
        val account=empty.manualAccounts().first()
        val p=empty.projectBills(account,7,true)
        assertEquals(today.plusDays(1),p.shortfall?.date)
        assertEquals((-10L).toBigInteger(),p.lowest.closing)
        assertEquals(90L.toBigInteger(),p.days.last().closing)
        assertEquals((-30L).toBigInteger(),empty.projectBills(account,7,false).days.last().closing)
        assertEquals(70L,empty.balances.getValue(account))
    }
    @Test fun overdueUnknownAndUndatedRemainVisibleOutsideProjection(){
        val b=schedule()
        val l=book.copy(bills=listOf(b.copy(id="late",due=today.minusDays(1)),b.copy(id="missing",expectedAmount=null),
            b.copy(id="undated",due=null),b.copy(id="paused",active=false),b.copy(id="finished",completed=true)))
        val p=l.projectBills(l.manualAccounts().first(),90,true)
        assertEquals(listOf("late","missing","undated"),p.ignored.map{it.id})
        assertTrue(p.days.all{it.closing==p.opening.toBigInteger()})
    }
}
