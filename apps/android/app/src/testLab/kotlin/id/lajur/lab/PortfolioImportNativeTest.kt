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

    private fun Ledger.draft(rows:String):PortfolioImportWizard{
        val table=parseCsv("date,symbol,side,quantity,price,fee\n"+rows)
        val mapping=defaultPortfolioImportMap(table)
        val preview=previewPortfolioImport("p",table,mapping)
        return PortfolioImportWizard(CsvStage.Review,table,mapping,preview,preview.recommended)
    }
    @Test fun projectionIsBoundToBookMappingSelectionAndReplay(){
        val l=funded()
        val w=l.draft(l.asOf.toString()+",ABCD,buy,10,5000,100\n"+l.asOf+",ABCD,sell,4,6000,50")
        val t=w.table!!;val m=w.mapping!!
        val review=l.projectTrades("p",w)
        assertEquals(100000L,review.before)
        assertEquals(73850L,review.after!!)
        assertEquals(150L,review.fees)
        val sale=l.projectTrades("p",w.copy(selected=setOf(2)))
        assertEquals(TradeProblem.Units,sale.problem)
        assertEquals(2,sale.row!!);assertEquals(4L,sale.shortage);assertNull(sale.after)
        assertFalse(review.matches(l,"elsewhere",w))
        assertFalse(review.matches(l,"p",w.copy(mapping=m.copy(fee=null))))
        assertTrue(runCatching{l.copy().importPortfolioTrades("p",t,m,w.selected,"a",review)}.isFailure)
        assertTrue(runCatching{l.importPortfolioTrades("p",t.copy(),m,w.selected,"b",review)}.isFailure)
        assertTrue(runCatching{l.importPortfolioTrades("p",t,m,setOf(1),"c",review)}.isFailure)
        val (next,result)=l.importPortfolioTrades("p",t,m,w.selected,"d",review)
        assertEquals(review.after,result.afterCash)
        assertEquals(6L,next.portfolio("p")!!.balance(l.asOf).holdings.single().units)
        assertEquals(l.balances,next.balances)
    }
    @Test fun insufficientEarlierCashOversizedFeesAndArithmeticFailWithoutPosting(){
        val l=funded()
        fun blocked(rows:String,problem:TradeProblem,shortage:Long){
            val w=l.draft(rows)
            val r=l.projectTrades("p",w)
            assertEquals(problem,r.problem);assertNull(r.after);assertEquals(shortage,r.shortage)
            assertTrue(runCatching{l.importPortfolioTrades("p",w.table!!,w.mapping!!,w.selected,"bad",r)}.isFailure)
            assertEquals(1,l.portfolio("p")!!.events.size)
        }
        blocked(l.asOf.toString()+",TEST,buy,2,60000,100",TradeProblem.Cash,20100L)
        blocked(l.asOf.minusDays(6).toString()+",TEST,buy,2,100,0",TradeProblem.Cash,200L)
        blocked(l.asOf.toString()+",TEST,buy,4,5000,0\n"+l.asOf+",TEST,sell,4,6000,24001",TradeProblem.Fee,1L)
        blocked(l.asOf.toString()+",TEST,buy,1000000000,999999999999,0",TradeProblem.Limit,0L)
    }
    @Test fun backdatedPurchasesAndSalesNameTheExistingEventThatWouldFail(){
        val day=ledger.asOf
        val buy=PortfolioEvent("buy",PortfolioEventKind.Buy,day.minusDays(3),symbol="SARI",units=10,price=9000)
        val sale=PortfolioEvent("sale",PortfolioEventKind.Sell,day,symbol="SARI",units=9,price=9500)
        val book=funded().savePortfolioEvent("p",buy).savePortfolioEvent("p",sale)
        fun checkOld(line:String,event:PortfolioEvent,problem:TradeProblem,shortage:Long){
            val w=book.draft(line)
            val review=book.projectTrades("p",w)
            assertNull(review.after)
            assertNull(review.row)
            assertEquals(event,review.existing)
            assertEquals(problem,review.problem)
            assertEquals(shortage,review.shortage)
            assertTrue(runCatching{book.importPortfolioTrades("p",w.table!!,w.mapping!!,w.selected,"held",review)}.isFailure)
            assertEquals(3,book.portfolio("p")!!.events.size)
        }
        checkOld(day.minusDays(4).toString()+",NUSA,buy,2,6000,0",buy,TradeProblem.Cash,2000L)
        checkOld(day.minusDays(1).toString()+",SARI,sell,2,9200,0",sale,TradeProblem.Units,1L)
        val same=day.toString()+",NUSA,buy,1,5000,0"
        val double=book.draft(same+"\n"+same)
        assertEquals(setOf(1),double.selected)
        assertEquals(PortfolioImportIssue.Duplicate,double.preview!!.rows.last().issue)
    }

    @Test fun changingAnImportedTradeIntoADepositStillOwnsItsOriginalReference(){
        val l=funded()
        val w=l.draft(l.asOf.toString()+",ABCD,buy,10,5000,100")
        val next=l.importPortfolioTrades("p",w.table!!,w.mapping!!,w.selected,"first",l.projectTrades("p",w)).first
        val event=next.portfolio("p")!!.events.first{it.kind==PortfolioEventKind.Buy}
        val edited=next.savePortfolioEvent("p",PortfolioEvent(event.id,PortfolioEventKind.Deposit,l.asOf,100L))
        assertTrue(edited.previewPortfolioImport("p",w.table!!,w.mapping!!).recommended.isEmpty())
    }
    @Test fun refusingALongPasteCannotTurnThePrefixIntoASmallerAmount(){
        for(limit in listOf(TRADE_PASTE_LIMIT,STATEMENT_PASTE_LIMIT)){
            val exact="x".repeat(limit-3)+",10"
            val input=CsvPaste(limit).edit(exact)
            assertTrue(input.ready)
            val rejected=input.edit(exact+"000")
            assertEquals(exact,rejected.text);assertFalse(rejected.ready);assertTrue(rejected.refused)
            assertTrue(rejected.edit("short,10000").ready)
            assertFalse(CsvPaste(limit).edit(exact+"000").ready)
        }
    }

    @Test fun rejectAmbiguousGroupedUnitsFeesAndPricesBeforeChangingCashOrHoldings(){
        val l=funded()
        val date=l.asOf.toString()
        val head="date;symbol;side;quantity;price;fee\n"
        val numbers=listOf("1.000;5000;0","1;12.000;0","1;5000;1.000","1;12,000;0",
            "1;10000.00;0.000","1;4000.5;0")
        val table=parseCsv(head+numbers.joinToString("\n"){date+";ABC;buy;"+it})
        val map=defaultPortfolioImportMap(table)
        val preview=l.previewPortfolioImport("p",table,map)
        assertTrue(preview.rows.take(4).all{it.issue==PortfolioImportIssue.AmbiguousNumber})
        assertEquals(setOf(5),preview.recommended)
        assertEquals(PortfolioImportIssue.Price,preview.rows.last().issue)
        for(row in listOf(1,2,3,4,6))assertTrue(runCatching{l.importPortfolioTrades("p",table,map,setOf(row,5),"blocked")}.isFailure)
        val (saved,batch)=l.importPortfolioTrades("p",table,map,setOf(5),"reviewed")
        assertEquals(90000L,batch.afterCash)
        assertEquals(1L,saved.portfolio("p")!!.balance(l.asOf).holdings.single().units)
        assertTrue(l.portfolio("p")!!.balance(l.asOf).holdings.isEmpty())
    }
}
