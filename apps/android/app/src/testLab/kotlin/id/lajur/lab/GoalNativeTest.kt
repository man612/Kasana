package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class GoalNativeTest {
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun save(id:String,shares:List<GoalShare>,create:Boolean=true)=GoalChange.Save(id,id,100000000,
        ledger.asOf.plusMonths(5),1000000,"#4384ce",shares,30,create)
    private fun expect(issue:GoalIssue,block:()->Unit){
        try{block();fail("Expected "+issue.name)}catch(e:GoalFailure){assertEquals(issue,e.issue)}
    }
    @Test fun goalCreationUsesActualFixturePlansAndDoesNotTransferMoney(){
        assertTrue(ledger.catalog.goals.all{it.plannedMonthly!=null&&it.holdDays==30})
        val account=ledger.goalEligibleAccounts().first{ledger.goalFreeBasisPoints(it.id,"new")>=2550}
        val after=ledger.changeGoal(save("new",listOf(GoalShare(account.id,25,50))))
        val goal=after.catalog.goals.single{it.id=="new"}
        assertEquals(2550,goal.shares.single().basisPoints)
        assertEquals(1000000L,goal.plannedMonthly!!)
        assertEquals(ledger.balances,after.balances)
        assertEquals(ledger.entries,after.entries)
        val edited=after.changeGoal(save("new",listOf(GoalShare(account.id,25,50)),false).copy(name="renamed",date=null))
        assertEquals("renamed",edited.catalog.goals.single{it.id=="new"}.name)
        assertNull(edited.catalog.goals.single{it.id=="new"}.due)
    }
    @Test fun percentCapacityIncludesPausedAndExcludesArchivedAndBlocksInvalidRestore(){
        val account=ledger.goalEligibleAccounts().first()
        val plain=ledger.copy(catalog=ledger.catalog.copy(goals=emptyList()))
        val a=plain.changeGoal(save("a",listOf(GoalShare(account.id,80))))
        expect(GoalIssue.Capacity){a.changeGoal(save("over",listOf(GoalShare(account.id,20,1))))}
        val paused=a.changeGoal(GoalChange.Status("a",GoalStatus.Paused))
        expect(GoalIssue.Capacity){paused.changeGoal(save("over",listOf(GoalShare(account.id,21))))}
        val archived=paused.changeGoal(GoalChange.Status("a",GoalStatus.Archived))
        val b=archived.changeGoal(save("b",listOf(GoalShare(account.id,100))))
        expect(GoalIssue.Capacity){b.changeGoal(GoalChange.Status("a",GoalStatus.Active))}
        val removed=b.changeGoal(GoalChange.Delete("b")).changeGoal(GoalChange.Status("a",GoalStatus.Active))
        assertEquals(GoalStatus.Active,removed.catalog.goals.single().status)
        assertEquals(plain.balances,removed.balances)
    }
    @Test fun fixedGoalsReserveFundsBeforeShareAndOrderChangesAllocationNotBalance(){
        val account=ledger.goalEligibleAccounts().first()
        val balance=ledger.balances.getValue(account)
        val first=balance*3/4
        val second=balance*3/4
        val plain=ledger.copy(catalog=ledger.catalog.copy(goals=emptyList()))
        val l=plain.changeGoal(save("a",listOf(GoalShare(account.id,0,fixedAmount=first,fixedPosition=0))))
            .changeGoal(save("b",listOf(GoalShare(account.id,0,fixedAmount=second,fixedPosition=1))))
            .changeGoal(save("share",listOf(GoalShare(account.id,100))))
        fun worth(l:Ledger,id:String)=l.goalValue(l.catalog.goals.single{it.id==id})
        assertEquals(first,worth(l,"a"))
        assertEquals(balance-first,worth(l,"b"))
        assertEquals(0L,worth(l,"share"))
        val reordered=l.changeGoal(save("b",listOf(GoalShare(account.id,0,fixedAmount=second,fixedPosition=0)),false))
        assertEquals(second,worth(reordered,"b"))
        assertEquals(balance-second,worth(reordered,"a"))
        val archived=reordered.changeGoal(GoalChange.Status("a",GoalStatus.Archived))
        assertEquals(balance-second,worth(archived,"share"))
        assertEquals(plain.balances,archived.balances)
    }
    @Test fun rejectsDebtAccountsPastDatesAndDuplicateLinks(){
        val account=ledger.goalEligibleAccounts().first()
        val unsupported=ledger.accounts.first{it !in ledger.goalEligibleAccounts()}
        expect(GoalIssue.Account){ledger.changeGoal(save("a",listOf(GoalShare(unsupported.id,1))))}
        expect(GoalIssue.Date){ledger.changeGoal(save("a",emptyList()).copy(date=ledger.asOf))}
        expect(GoalIssue.Invalid){ledger.changeGoal(save("a",listOf(GoalShare(account.id,1),GoalShare(account.id,1))))}
    }
}
