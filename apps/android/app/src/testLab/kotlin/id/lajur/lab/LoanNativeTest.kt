package id.lajur.lab

import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class LoanNativeTest {
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private val source get()=ledger.manualAccounts().first()
    private fun save()=LoanChange.Save("loan","Pinjaman uji",LoanKind.Personal,12_000_000,10_000_000,12.0,24,
        ledger.asOf.minusMonths(2),900_000,1_000_000,31,"Pemberi uji","123",true)
    private fun fresh()=ledger.changeLoan(save())
    private fun pay(id:String,amount:Long,editing:String?=null)=LoanChange.Pay("loan",source.id,amount,id,editing)
    private fun expect(issue:LoanIssue,block:()->Unit){
        try{block();fail("Expected "+issue.name)}catch(e:LoanFailure){assertEquals(issue,e.issue)}
    }
    private fun invalid(block:()->Unit){try{block();fail("Expected refusal")}catch(_:IllegalArgumentException){}}
    @Test fun creationIsDatedDebtThenPaymentIsTwoLegTransfer(){
        assertTrue(ledger.catalog.loans.isEmpty())
        val l=fresh()
        val a=l.loanAccount("loan")
        assertEquals(-10_000_000L,a.opening)
        assertEquals(10_000_000L,l.outstanding("loan"))
        assertEquals(ledger.months.first().closing-10_000_000,l.months.first().closing)
        assertEquals(ledger.months[1].closing,l.months[1].closing)
        assertEquals(ledger.entries,l.entries)
        assertTrue(a !in l.manualAccounts()&&a !in l.goalEligibleAccounts())
        val paid=l.changeLoan(pay("pay",1_000_000))
        assertEquals(9_000_000L,paid.outstanding("loan"))
        assertEquals(l.balances.getValue(source)-1_000_000,paid.balances.getValue(source))
        assertEquals(l.months.first().closing,paid.months.first().closing)
        assertEquals(l.months.first().expense,paid.months.first().expense)
        assertEquals(l.months.first().income,paid.months.first().income)
        assertEquals(2,paid.entries.count{it.transfer=="pay"})
        assertFalse(paid.accepts(paid.begin(a).copy(digits="10000")))
        assertFalse(paid.accepts(paid.edit(paid.loanPayments("loan").single()).copy(kind=Kind.Expense,to=null)))
        expect(LoanIssue.Overpay){paid.changeLoan(pay("over",9_000_001))}
        expect(LoanIssue.Invalid){paid.changeLoan(pay("pay",1_000_000))}
        val edit=paid.changeLoan(pay("revise",1_500_000,"pay"))
        assertEquals(8_500_000L,edit.outstanding("loan"))
        assertEquals(l.months.first().closing,edit.months.first().closing)
        assertEquals("pay",edit.loanPayments("loan").single().id)
        val removed=edit.changeLoan(LoanChange.DeletePayment("loan","pay"))
        assertEquals(l.balances,removed.balances)
        val full=removed.changeLoan(pay("full",10_000_000))
        assertEquals(0L,full.outstanding("loan"))
        invalid{full.restore(full.deleted.last())}
        invalid{full.changeTrash(TrashChange(TrashAction.RestoreAll))}
    }
    @Test fun metadataCorrectionArchiveAndScheduleHaveSeparateContracts(){
        val l=fresh().changeLoan(pay("pay",1_000_000))
        val revised=l.changeLoan(save().copy(name="Diubah",outstanding=9_000_000,annualRate=9.0,create=false))
        assertEquals(l.outstanding("loan"),revised.outstanding("loan"))
        assertEquals("Diubah",revised.loanAccount("loan").name)
        assertTrue(revised.entries.filter{it.account.id=="loan"}.all{it.account==revised.loanAccount("loan")})
        assertEquals(LoanEventKind.Rate,revised.loan("loan")!!.events.single().kind)
        val corrected=revised.changeLoan(LoanChange.Correct("loan",8_000_000,"correct"))
        assertEquals(8_000_000L,corrected.outstanding("loan"))
        assertEquals(revised.months.first().expense,corrected.months.first().expense)
        assertEquals(revised.balances.getValue(source),corrected.balances.getValue(source))
        invalid{corrected.trash("correct")}
        expect(LoanIssue.History){corrected.changeLoan(LoanChange.Delete("loan"))}
        val archived=corrected.changeLoan(LoanChange.Archive("loan",true))
        expect(LoanIssue.Archived){archived.changeLoan(pay("later",100_000))}
        invalid{archived.trash("pay")}
        assertEquals(corrected.balances,archived.balances)
        val restored=archived.changeLoan(LoanChange.Archive("loan",false)).changeLoan(LoanChange.Note("loan","Catatan uji"))
        assertEquals(LoanEventKind.Note,restored.loan("loan")!!.events.last().kind)
        assertEquals(LocalDate.of(2027,2,28),nextLoanPayment(31,LocalDate.of(2026,1,1),LocalDate.of(2027,2,1)))
        assertEquals(ledger.balances,fresh().changeLoan(LoanChange.Delete("loan")).balances)
    }
    @Test fun linkingPreservesSourceIdentityAndUnlinksWithoutDoubleSpending(){
        val l=fresh()
        val expense=l.simulate(l.begin(source).copy(key="expense-link",digits="150000",note="Pembayaran uji"))
        val original=expense.entries.single{it.id=="expense-link"}
        val linked=expense.changeLoan(LoanChange.Link("loan",setOf(original.id)))
        assertEquals(9_850_000L,linked.outstanding("loan"))
        assertEquals(expense.balances.getValue(source),linked.balances.getValue(source))
        assertEquals(expense.months.first().expense-150_000,linked.months.first().expense)
        assertEquals(original.id,linked.loanPayments("loan").single().id)
        assertTrue(linked.isLinkedLoanPayment(linked.loanPayments("loan").single()))
        expect(LoanIssue.Linked){linked.changeLoan(pay("revise",100_000,original.id))}
        invalid{linked.trash(original.id)}
        val unlinked=linked.changeLoan(LoanChange.Unlink("loan",original.id))
        assertEquals(original,unlinked.entries.single{it.id==original.id})
        assertEquals(expense.balances,unlinked.balances)
        assertEquals(expense.months.first().expense,unlinked.months.first().expense)
        assertTrue(unlinked.loan("loan")!!.linkedCategories.isEmpty())
    }
}
