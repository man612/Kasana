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

    @Test fun creditAndTypeEditsRemainSeparateFromOpeningBalanceAndCashFlow(){
        val base=ledger.changeAccount(create("card","Test card",-100000))
        val change=AccountChange.Edit("card","Test card","#4384ce","TC","cash",
            kind=ManualAccountKind.CreditCard,creditLimit=500000L)
        val next=base.changeAccount(change)
        assertEquals("credit-card",next.catalog.accounts.getValue("card").kind)
        assertEquals(500000L,next.catalog.accounts.getValue("card").creditLimit)
        assertEquals(balances(base),balances(next))
        assertEquals(flows(base),flows(next))
        assertEquals(-100000L,next.accounts.single{it.id=="card"}.opening)
        val rename=next.changeAccount(change.copy(name="Personal",kind=null,creditLimit=null))
        assertEquals(next.catalog.accounts,rename.catalog.accounts)
        for(invalid in listOf(-1L,ACCOUNT_INPUT_LIMIT+1))
            assertTrue(runCatching{next.changeAccount(change.copy(creditLimit=invalid))}.isFailure)
    }
    @Test fun creditEstimatesHandleDebtAvailableOverpaymentAndExtremeValues(){
        val debt=creditPosition(-400,1000,CreditBasis.Debt)
        assertEquals(debt,creditPosition(600,1000,CreditBasis.Available))
        assertEquals(40.toBigInteger(),debt.percent)
        assertEquals(600.toBigInteger(),debt.available)
        assertEquals(0.toBigInteger(),creditPosition(500,1000,CreditBasis.Debt).used)
        assertEquals(0.toBigInteger(),creditPosition(1200,1000,CreditBasis.Available).used)
        assertEquals(500.toBigInteger(),creditPosition(-500,1000,CreditBasis.Available).excess)
        assertEquals(-Long.MIN_VALUE.toBigInteger(),creditPosition(Long.MIN_VALUE,1000,CreditBasis.Debt).used)
        assertTrue(runCatching{creditPosition(0,0,CreditBasis.Debt)}.isFailure)
    }
    @Test fun paydaySpansLeapDaysNewYearsAndPreservesOtherFilters(){
        val prefs=GeneralPrefs(payday=28)
        val leap=java.time.LocalDate.of(2024,2,29)
        assertEquals(leap.minusDays(1),prefs.cycle(leap).start)
        assertEquals(28L,prefs.cycle(leap).daysLeft(leap))
        assertEquals(leap.minusDays(1),prefs.cycle(leap.minusDays(1)).start)
        val jan=java.time.LocalDate.of(2025,1,1)
        val selected=JournalFilter(accountId="demo",window=JournalWindow.Quarter).sincePayday(prefs,jan)
        assertEquals(java.time.LocalDate.of(2024,12,28),selected.from)
        assertEquals(jan,selected.until)
        assertEquals("demo",selected.accountId)
        assertNull(selected.window)
        assertTrue(selected.valid)
        for(day in listOf(0,29,31)) assertTrue(runCatching{GeneralPrefs(payday=day)}.isFailure)
    }
}
