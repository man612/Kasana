package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test
class RegisterImportNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private val day get()=ledger.asOf.minusDays(2)
    @Test fun ynabCreatesFreshDatedAccountsAndPairsTransfersWithoutDuplicateFlow(){
        val src="Account,Date,Payee,Category Group/Category,Memo,Outflow,Inflow,Flag\n"+
            "A (IDR),${day.minusDays(1)},Starting Balance,,,0,100000,\n"+
            "B (IDR),${day.minusDays(1)},Starting Balance,,,0,50000,\n"+
            "A (IDR),$day,Transfer : B (IDR),,Pindah,10000,0,\n"+
            "B (IDR),$day,Transfer : A (IDR),,Pindah,0,10000,\n"+
            "B (IDR),$day,Warung,Makan,Siang,5000,0,red"
        val p=ledger.previewRegister(src,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(p.problems.isEmpty());assertEquals(1,p.transferCount);assertEquals(1,p.ordinaryCount)
        val (l,r)=ledger.importRegister(p,false,"test")
        assertEquals(145000L,r.total);assertEquals(2,r.accounts)
        val a=l.accounts.single{it.name=="YNAB · A (IDR)"};val b=l.accounts.single{it.name=="YNAB · B (IDR)"}
        assertEquals(90000L,l.balances.getValue(a));assertEquals(55000L,l.balances.getValue(b))
        val rows=l.entries.filter{it.id.startsWith("register-test-row-")}
        assertEquals(3,rows.size);assertEquals(-5000L,rows.filter{it.isCashFlow}.sumOf{it.signed})
        assertTrue(rows.single{it.isCashFlow}.note.contains("Label: red"))
        assertTrue(ledger.accounts.all{l.balances[it]==ledger.balances[it]})
        assertTrue(runCatching{l.importRegister(p,false,"duplicate")}.isFailure)
    }
    @Test fun walletRequiresExactPairedStampAndPositiveAmount(){
        val date=day.toString()+"T09:00:00Z"
        val src="account;date;type;amount;currency;category;note;payment_type\n"+
            "A;$date;Income;50000;IDR;Gaji;Masuk;Cash\n"+
            "A;$date;Expense;10000;IDR;Transfer, withdraw;;Transfer\n"+
            "B;$date;Income;10000;IDR;Transfer, withdraw;;Transfer"
        val p=ledger.previewRegister(src,RegisterFormat.Wallet,CsvDateOrder.DayFirst)
        assertTrue(p.problems.isEmpty());assertEquals(1,p.transferCount)
        val(l,r)=ledger.importRegister(p,true,"wallet")
        assertEquals(50000L,r.total)
        assertEquals(2,l.entries.count{it.id.startsWith("register-wallet-row")&&it.transfer!=null})
        val bad=ledger.previewRegister(src.replace("B;$date;Income;10000","B;$date;Income;10001"),RegisterFormat.Wallet,CsvDateOrder.DayFirst)
        assertTrue(bad.problems.any{it.issue==RegisterIssue.Transfer})
        assertTrue(runCatching{ledger.importRegister(bad,true,"bad")}.isFailure)
    }
    @Test fun rejectsForeignFractionAndRequiresUnknownCurrencyConfirmation(){
        val src="Account,Date,Payee,Outflow,Inflow\nA,$day,Warung,1000,0"
        val p=ledger.previewRegister(src,RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(p.unknownCurrency)
        assertTrue(runCatching{ledger.importRegister(p,false,"bad")}.isFailure)
        assertEquals(-1000L,ledger.importRegister(p,true,"ok").second.total)
        val bad=ledger.previewRegister(src+"\nA (USD),$day,Warung,1000,0\nA,$day,Warung,10.5,0",RegisterFormat.Ynab,CsvDateOrder.DayFirst)
        assertTrue(bad.problems.any{it.issue==RegisterIssue.Currency});assertTrue(bad.problems.any{it.issue==RegisterIssue.Amount})
        assertTrue(runCatching{ledger.importRegister(bad,true,"bad")}.isFailure)
    }
}
