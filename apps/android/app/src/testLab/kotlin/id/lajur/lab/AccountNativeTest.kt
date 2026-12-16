package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class AccountNativeTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private fun create(id:String,name:String,opening:Long) = AccountChange.Create(id,name,"#4384ce","",
        ManualAccountKind.Cash,"cash",opening,0)
    private fun balances(l:Ledger)=l.balances.mapKeys{it.key.id}
    private fun flows(l:Ledger)=l.months.map{it.income to it.expense}

    @Test fun openingBalanceExistsOnlyFromCreationDateAndSetsDefaultPayment() {
        val after=ledger.changeAccount(create("new","Dompet uji",-100000))
        val account=after.accounts.single{it.id=="new"}
        assertEquals(-100000L,after.balances.getValue(account))
        assertEquals(after.asOf,account.openingDate)
        assertEquals(ledger.months.drop(1).map{it.closing},after.months.drop(1).map{it.closing})
        assertEquals(ledger.months.first().closing-100000,after.months.first().closing)
        assertEquals(flows(ledger),flows(after))
        assertEquals(ledger.entries,after.entries)
        assertEquals("cash",after.begin(account).payment)
        assertFalse(after.accepts(after.begin(account).copy(digits="1000",date=after.asOf.minusDays(1))))
    }

    @Test fun editingAccountRebindsLivePlannedTrashAndTransferWithoutFinancialChange() {
        val original=ledger.accounts.first()
        val row=ledger.entries.first{it.account.id==original.id && it.transfer==null}
        val base=ledger.trash(row.id)
        val after=base.changeAccount(AccountChange.Edit(original.id,"Akun baru","#35b779","AN","qris"))
        val revised=after.accounts.first{it.id==original.id}
        assertEquals("Akun baru",revised.name)
        assertEquals(balances(base),balances(after))
        assertEquals(flows(base),flows(after))
        val all=after.entries+after.planned+after.deleted.flatMap{it.entries}
        assertTrue(all.filter{it.account.id==original.id}.all{it.account==revised})
        assertEquals(base.entries.map{it.id to it.signed},after.entries.map{it.id to it.signed})
        assertEquals("qris",after.begin(revised).payment)
        assertEquals(base.months.map{it.closing},after.months.map{it.closing})
        assertEquals(revised,after.restore(after.deleted.last()).entries.first{it.id==row.id}.account)
    }

    @Test fun reconciliationChangesOnlyBalanceAndHistoryNeverCashFlow() {
        val account=ledger.accounts.first()
        val original=ledger.balances.getValue(account)
        val target=original-50_000
        val date=ledger.asOf.minusDays(1)
        val change=AccountChange.Adjust(account.id,"adjust-test",target,date,ledger.asOfTime,"Cocokkan rekening")
        val after=ledger.changeAccount(change)
        val row=after.entries.single{it.id=="adjust-test"}
        assertTrue(row.balanceAdjustment)
        assertFalse(row.isCashFlow)
        assertNull(row.transfer)
        assertEquals(-50000L,row.signed)
        assertEquals(target,after.balances.getValue(account))
        assertEquals(account.opening,after.accounts.first().opening)
        assertEquals(flows(ledger),flows(after))
        assertEquals(ledger.months.first().closing-50000,after.months.first().closing)
        assertEquals(ledger.months.first().points.first{it.date==date}.value-50000,
            after.months.first().points.first{it.date==date}.value)
        val deleted=after.trash(row.id)
        assertEquals(balances(ledger),balances(deleted))
        assertEquals(flows(ledger),flows(deleted))
        assertEquals(balances(after),balances(deleted.restore(deleted.deleted.last())))
        assertFalse(JournalFilter(kind=Kind.Expense).accepts(row,after.months.first().month))
        assertFalse(JournalFilter(kind=Kind.Transfer).accepts(row,after.months.first().month))
        assertTrue(JournalFilter(accountId=account.id).accepts(row,after.months.first().month))
        assertTrue(runCatching{after.edit(row)}.isFailure)
        assertSame(ledger,ledger.changeAccount(change.copy(target=original)))
        assertTrue(runCatching{after.changeAccount(change)}.isFailure)
        assertTrue(runCatching{ledger.changeAccount(change.copy(date=ledger.asOf.plusDays(1)))}.isFailure)
        assertTrue(runCatching{ledger.changeAccount(change.copy(date=ledger.asOf,time=ledger.asOfTime.plusMinutes(1)))}.isFailure)
    }

    @Test fun sortingIsNaturalAndUsesActualBalances() {
        val l=ledger.changeAccount(create("a2","Akun 2",0)).changeAccount(create("a10","Akun 10",1000000000))
        val rows=l.sortedAccounts(AccountSort.Name)
        assertTrue(rows.indexOfFirst{it.id=="a2"} < rows.indexOfFirst{it.id=="a10"})
        assertEquals(rows,l.sortedAccounts(AccountSort.Auto))
        assertEquals("a10",l.sortedAccounts(AccountSort.Balance).first().id)
        assertEquals(l.balances.values.sortedDescending(),l.sortedAccounts(AccountSort.Balance).map{l.balances.getValue(it)})
        assertNull(parseAccountAmount("1.000"))
        assertNull(parseAccountAmount("1234567890123"))
        assertEquals(-10L,parseAccountAmount("-10"))
    }
}
