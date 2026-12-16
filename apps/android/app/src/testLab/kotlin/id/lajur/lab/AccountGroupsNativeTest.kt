package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AccountGroupsNativeTest {
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun create(id:String,parent:String?=null)=AccountGroupChange.Create(id,id,parent,"","#557FC5")
    @Test fun nestingMembershipAndDeletionKeepEveryLedgerRecord(){
        assertTrue(ledger.catalog.accountGroups.isEmpty())
        val a=ledger.accounts.first();val b=ledger.accounts[1]
        val grouped=ledger.changeAccountGroup(create("root")).changeAccountGroup(create("child","root"))
            .changeAccountGroup(create("grand","child"))
            .changeAccountGroup(AccountGroupChange.Link("root",setOf(a.id,b.id)))
            .changeAccountGroup(AccountGroupChange.Link("child",setOf(a.id)))
        assertEquals(setOf(b.id),grouped.accountGroup("root")!!.accountIds)
        assertEquals(setOf(a.id),grouped.accountGroup("child")!!.accountIds)
        assertEquals(listOf("root","child","grand"),grouped.accountGroupPath("grand").map{it.id})
        assertEquals(ledger.balances.getValue(a)+ledger.balances.getValue(b),grouped.accountGroupBalance("root"))
        assertTrue(grouped.moveAccountGroupTargets("root").isEmpty())
        val removed=grouped.changeAccountGroup(AccountGroupChange.Delete("child"))
        assertEquals("root",removed.accountGroup("grand")!!.parentId)
        assertNull(removed.groupForAccount(a.id))
        assertEquals(grouped.accounts,removed.accounts)
        assertEquals(ledger.balances,removed.balances)
        assertEquals(ledger.entries,removed.entries)
        assertEquals(ledger.months,removed.months)
        val unlinked=removed.changeAccountGroup(AccountGroupChange.Unlink("root",setOf(b.id)))
        assertNull(unlinked.groupForAccount(b.id))
        assertEquals(ledger.balances,unlinked.balances)
    }
    @Test fun rejectsCyclesMissingAccountsAndParents(){
        val g=ledger.changeAccountGroup(create("root")).changeAccountGroup(create("child","root"))
        fun reject(issue:AccountGroupIssue,block:()->Unit){
            try{block();fail("Expected "+issue.name)}catch(e:AccountGroupFailure){assertEquals(issue,e.issue)}
        }
        reject(AccountGroupIssue.Cycle){g.changeAccountGroup(AccountGroupChange.Move("root","child"))}
        reject(AccountGroupIssue.Cycle){g.changeAccountGroup(AccountGroupChange.Move("root","root"))}
        reject(AccountGroupIssue.Missing){g.changeAccountGroup(create("x","missing"))}
        reject(AccountGroupIssue.Account){g.changeAccountGroup(AccountGroupChange.Link("root",setOf("missing")))}
        assertEquals(ledger.entries,g.entries)
        val moved=g.changeAccountGroup(AccountGroupChange.Move("child",null))
        assertNull(moved.accountGroup("child")!!.parentId)
    }
}
