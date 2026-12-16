package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class TransactionGroupTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private fun available(l:Ledger=ledger):List<Entry> {
        val grouped=l.catalog.groups.flatMap{it.transactionIds}.toSet()
        return (l.entries+l.planned).filter{it.id !in grouped}
    }
    private fun assertFinancialIdentity(a:Ledger,b:Ledger) {
        assertEquals(a.entries,b.entries)
        assertEquals(a.planned,b.planned)
        assertEquals(a.balances,b.balances)
        assertEquals(a.months,b.months)
    }
    @Test fun groupingPairsAndPlansNeverMutatesTransactionsOrMoney() {
        val rows=available()
        val pair=rows.first{it.transfer!=null && ledger.expandGroupMembers(setOf(it.id)).all{id->rows.any{r->r.id==id}}}
        val plan=rows.first{it.isPlanned}
        val next=ledger.changeGroup(GroupChange.Create("new","Uji perjalanan","","#4384ce",setOf(pair.id,plan.id)))
        val group=next.catalog.groups.single{it.id=="new"}
        assertEquals(3,group.transactionIds.size)
        assertTrue(group.transactionIds.containsAll(ledger.expandGroupMembers(setOf(pair.id))))
        assertTrue(next.groupRows(group).any{it.isPlanned})
        assertFinancialIdentity(ledger,next)
        val edited=next.changeGroup(GroupChange.Edit("new","Nama baru","catatan","#35b779"))
        assertEquals(group.transactionIds,edited.catalog.groups.single{it.id=="new"}.transactionIds)
        assertFinancialIdentity(ledger,edited)
        assertFinancialIdentity(ledger,edited.changeGroup(GroupChange.Delete("new")))
    }
    @Test fun duplicateAndOverCapacityRejected() {
        val singles=available().filter{it.transfer==null}
        val members=singles.take(50).map{it.id}.toSet()
        val full=ledger.changeGroup(GroupChange.Create("full","Penuh","",null,members))
        assertEquals(GroupIssue.Size,(runCatching{full.changeGroup(GroupChange.Add("full",setOf(singles[50].id)))}
            .exceptionOrNull() as GroupFailure).issue)
        assertEquals(GroupIssue.AlreadyGrouped,(runCatching{full.changeGroup(GroupChange.Create("duplicate","Uji","",null,members.take(2).toSet()))}
            .exceptionOrNull() as GroupFailure).issue)
        assertSame(full,full.changeGroup(GroupChange.Add("full",members.take(2).toSet())))
    }
    @Test fun trashRetainsMembershipAndDissolutionRequiresExplicitConfirmation() {
        val ids=available().filter{it.transfer==null && !it.isPlanned}.take(3).map{it.id}
        val next=ledger.changeGroup(GroupChange.Create("new","Uji","",null,ids.toSet()))
        val trash=next.trash(ids[0])
        assertEquals(ids.toSet(),trash.catalog.groups.single{it.id=="new"}.transactionIds)
        assertEquals(2,trash.groupRows(trash.catalog.groups.single{it.id=="new"}).size)
        val restored=trash.restore(trash.deleted.last())
        assertEquals(3,restored.groupRows(restored.catalog.groups.single{it.id=="new"}).size)
        assertEquals(GroupIssue.Dissolve,(runCatching{trash.changeGroup(GroupChange.Remove("new",setOf(ids[1])))}.exceptionOrNull() as GroupFailure).issue)
        val dissolved=trash.changeGroup(GroupChange.Remove("new",setOf(ids[1]),true))
        assertFalse(dissolved.catalog.groups.any{it.id=="new"})
        assertFinancialIdentity(trash,dissolved)
    }
}
