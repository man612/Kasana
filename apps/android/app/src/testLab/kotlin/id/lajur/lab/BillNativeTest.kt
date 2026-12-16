package id.lajur.lab

import java.io.File
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class BillNativeTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private fun Ledger.bill(id:String)=bills.single{it.id==id}
    private fun schedule(id:String,type:BillType=BillType.Bill,count:Int?=null)=BillChange.Save(id,"Jadwal uji",120000,type,
        BillFrequency.Monthly,Kind.Expense,ledger.asOf,null,ledger.asOf.plusDays(2),ledger.accounts.first().id,
        ledger.defaultCategory.id,"","#467fe0",count,true)

    @Test fun scheduleFixturePreservesSourceAndNormalizesWholeRupiah(){
        assertEquals(4,ledger.bills.size)
        assertEquals(573000L,ledger.bills.monthly())
        assertEquals(6876000L,ledger.bills.yearly())
        assertTrue(ledger.bills.all{it.frequency==BillFrequency.Monthly&&it.active&&it.historicalPaid==11&&it.historicalLinks==11})
        val jan=LocalDate.of(2027,1,31)
        val feb=BillFrequency.Monthly.after(jan,31)
        assertEquals(LocalDate.of(2027,2,28),feb)
        assertEquals(LocalDate.of(2027,3,31),BillFrequency.Monthly.after(feb,31))
        assertEquals(jan.plusWeeks(2),BillFrequency.Biweekly.after(jan,31))
    }

    @Test fun markOnlyAndSkipAdvanceButNeverChangeCash(){
        val b=ledger.bills.first()
        val due=requireNotNull(b.due)
        val marked=ledger.changeBill(BillChange.Pay(b.id,due,false,"mark"))
        val next=marked.bill(b.id)
        assertEquals(BillPeriod(due,BillPeriodStatus.Paid),next.periods.single())
        assertEquals(b.frequency.after(due,b.anchorDay),next.due)
        assertEquals(ledger.balances,marked.balances)
        assertEquals(ledger.entries,marked.entries)
        val skip=marked.changeBill(BillChange.Skip(b.id,requireNotNull(next.due)))
        assertEquals(BillPeriodStatus.Skipped,skip.bill(b.id).periods.last().status)
        assertEquals(ledger.entries,skip.entries)
        assertEquals(ledger.balances,skip.balances)
        assertThrows(BillFailure::class.java){marked.changeBill(BillChange.Pay(b.id,due,false,"duplicate"))}
    }

    @Test fun recordPaymentIsAtomicAndCannotReuseTransactionId(){
        val b=ledger.bills.first()
        val due=requireNotNull(b.due)
        val account=ledger.accounts.single{it.id==b.accountId}
        val amount=requireNotNull(b.expectedAmount)
        assertThrows(BillFailure::class.java){ledger.changeBill(BillChange.Pay(b.id,due,true,ledger.entries.first().id))}
        val paid=ledger.changeBill(BillChange.Pay(b.id,due,true,"record-bill"))
        assertEquals(ledger.entries.size+1,paid.entries.size)
        assertEquals(-amount,paid.entries.single{it.id=="record-bill"}.signed)
        assertEquals(ledger.balances.getValue(account)-amount,paid.balances.getValue(account))
        assertEquals("record-bill",paid.bill(b.id).periods.single().transactionId)
        assertThrows(BillFailure::class.java){paid.changeBill(BillChange.Pay(b.id,due,true,"record-bill-2"))}
        val deleted=paid.changeBill(BillChange.Delete(b.id))
        assertEquals(paid.entries,deleted.entries)
        assertEquals(paid.balances,deleted.balances)
    }

    @Test fun pauseAndInstallmentCompletionPreserveCash(){
        val created=ledger.changeBill(schedule("install",BillType.Installment,1))
        val b=created.bill("install")
        val paused=created.changeBill(BillChange.Toggle(b.id))
        assertFalse(paused.bill(b.id).active)
        assertThrows(BillFailure::class.java){paused.changeBill(BillChange.Pay(b.id,requireNotNull(b.due),false,"x"))}
        val resumed=paused.changeBill(BillChange.Toggle(b.id))
        val done=resumed.changeBill(BillChange.Pay(b.id,requireNotNull(b.due),false,"x"))
        assertTrue(done.bill(b.id).completed)
        assertFalse(done.bill(b.id).active)
        assertNull(done.bill(b.id).due)
        assertEquals(ledger.balances,done.balances)
        assertEquals(ledger.entries,done.entries)
    }
}
