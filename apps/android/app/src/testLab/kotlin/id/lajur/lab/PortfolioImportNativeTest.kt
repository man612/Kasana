package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test
class PortfolioImportNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun funded():Ledger=ledger.savePortfolio(Portfolio("p","Uji portofolio")).savePortfolioEvent("p",PortfolioEvent("dep",PortfolioEventKind.Deposit,ledger.asOf.minusDays(5),100_000))
    @Test fun mapsValidTradesRejectsDuplicateFractionFxAndReplaysAtomically(){
        val l=funded()
        val t=parseCsv("tanggal,kode,jenis,jumlah,harga,biaya,currency\n"+listOf(
            "${ledger.asOf.minusDays(3)},TEST,beli,10,5000.00,100,IDR",
            "${ledger.asOf.minusDays(2)},TEST,jual,4,6000,50,IDR",
            "${ledger.asOf.minusDays(3)},TEST,beli,10,5000,100,IDR",
            "${ledger.asOf},TEST,beli,1.5,5000,0,IDR",
            "${ledger.asOf},TEST,beli,1,5000,0,USD"
        ).joinToString("\n"))
        val m=defaultPortfolioImportMap(t)
        val p=l.previewPortfolioImport("p",t,m)
        assertEquals(setOf(1,2),p.recommended)
        assertEquals(PortfolioImportIssue.Duplicate,p.rows[2].issue)
        assertEquals(PortfolioImportIssue.Quantity,p.rows[3].issue);assertEquals(PortfolioImportIssue.Currency,p.rows[4].issue)
        assertTrue(runCatching{l.importPortfolioTrades("p",t,m,setOf(2),"bad")}.isFailure)
        val (next,r)=l.importPortfolioTrades("p",t,m,setOf(1,2),"ok")
        assertEquals(73_850L,r.afterCash);assertEquals(6L,next.portfolio("p")!!.balance(next.asOf).holdings.single().units)
        assertEquals(ledger.balances,next.balances)
        val event=next.portfolio("p")!!.events.first{it.kind==PortfolioEventKind.Buy}
        val edited=next.savePortfolioEvent("p",event.copy(note="edited",sourceRef=null))
        assertTrue(edited.previewPortfolioImport("p",t,m).recommended.isEmpty())
        assertNotNull(edited.portfolio("p")!!.events.first{it.id==event.id}.sourceRef)
    }
    @Test fun noImplicitFundingOrFractionalMoney(){
        val l=ledger.savePortfolio(Portfolio("p","Uji kosong"))
        val t=parseCsv("date,symbol,side,quantity,price\n${ledger.asOf},TEST,buy,1,10000\n${ledger.asOf},TEST,buy,1,0.5")
        val m=defaultPortfolioImportMap(t)
        val preview=l.previewPortfolioImport("p",t,m)
        assertEquals(setOf(1),preview.recommended)
        assertEquals(PortfolioImportIssue.Price,preview.rows[1].issue)
        assertTrue(runCatching{l.importPortfolioTrades("p",t,m,setOf(1),"bad")}.isFailure)
        assertTrue(l.portfolio("p")!!.events.isEmpty())
    }
    @Test fun ambiguousDatesRequireExplicitOrder(){
        val t=parseCsv("date,symbol,side,quantity,price\n01/02/2026,TEST,buy,1,10000")
        val m=defaultPortfolioImportMap(t)
        assertFalse(m.valid(t));assertTrue(m.copy(dateOrder=CsvDateOrder.DayFirst).valid(t))
    }
}
