package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class BankColumnsTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    @Test fun separateColumnsReviewRejectsMixedDirectionsAndReplaysAsOneRollbackBatch() {
        val d=ledger.asOf
        val t=parseCsv("Tanggal;Debet;Kredit;Keterangan\n$d;12000;;Parkir uji\n$d;0;31000;Masuk uji\n$d;7;8;Ganda\n$d;;;Kosong\n$d;12000;0;Parkir uji")
        val m=defaultCsvMap(t,ledger,GeneralPrefs())
        assertEquals("Debet",m.amount)
        assertEquals("Kredit",m.credit)
        assertFalse(m.copy(credit=m.amount).valid(t,ledger))
        assertFalse(m.copy(credit=m.note).valid(t,ledger))
        assertFalse(m.copy(credit="").valid(t,ledger))
        val p=ledger.previewCsv(t,m)
        assertEquals(2,p.invalid)
        assertEquals(CsvRowIssue.BothSides,p.rows[2].issue)
        assertEquals(CsvRowIssue.NeitherSide,p.rows[3].issue)
        assertEquals(setOf(1,2),p.recommended)
        assertEquals(-12000L,p.rows[0].amount)
        assertEquals(31000L,p.rows[1].amount)
        assertTrue(p.rows.last().duplicate)
        assertTrue(runCatching { ledger.importCsv(t,m,setOf(1,3),"bad") }.isFailure)
        val account=ledger.accounts.single{it.id==m.accountId}
        val chosen=p.rows.filter { it.index in p.recommended }
        val fixed=ledger.importImpact(account,false,chosen)
        assertEquals(19000L,fixed.total)
        assertEquals(-19000L,fixed.openingOffset)
        assertEquals(fixed.before,fixed.after)
        val rolling=ledger.importImpact(account,true,chosen)
        assertEquals(19000L,rolling.after-rolling.before)
        val (_,rollingBatch)=ledger.importCsv(t,m.copy(recalculate=true),p.recommended,"live")
        assertEquals(rolling.after,rollingBatch.after)
        val (next,batch)=ledger.importCsv(t,m,p.recommended,"debit-credit")
        assertEquals(2,batch.imported)
        assertEquals(ledger.balances.values.sum(),next.balances.values.sum())
        assertEquals(ledger.entries,next.removeCsvBatch(batch.id).entries)
    }
    @Test fun negativeGroupedFractionalAndAmbiguousCellsAreNotGuessed() {
        for(v in listOf("-100","1.000","1,000","10.50","1e3","Rp 300","-","1000000000000")) {
            assertNull(statementAmount(v,""))
            assertNull(statementAmount("",v))
        }
        assertNull(statementAmount("0","0"))
        assertEquals(105L,statementAmount(""," 105 "))
        assertEquals(-105L,statementAmount("-105",null))
        val t=parseCsv("tanggal,debit,kredit,nominal\n2026-01-01,,,5")
        assertNull(defaultCsvMap(t,ledger,GeneralPrefs()).credit)
    }

    @Test fun loneDirectionalColumnsNeverFlipMoneyAndUndoRestoresOriginalBalances(){
        for((heading,sign) in listOf("Debit" to -1L,"DEBET" to -1L,"pengeluaran" to -1L,"Outflow" to -1L,
            "Kredit" to 1L,"credit" to 1L,"pemasukan" to 1L,"Inflow" to 1L)){
            val table=parseCsv("Tanggal,$heading,Keterangan\n"+ledger.asOf+",4300,Contoh\n"+ledger.asOf+",-4500,Tanda\n"+ledger.asOf+",0,Nol")
            val map=defaultCsvMap(table,ledger,GeneralPrefs()).copy(recalculate=true)
            assertTrue(map.valid(table,ledger))
            val rows=ledger.previewCsv(table,map)
            assertEquals(setOf(1),rows.recommended)
            assertEquals(sign*4300L,rows.valid.single().amount)
            assertEquals(2,rows.invalid)
            val (after,batch)=ledger.importCsv(table,map,rows.recommended,"one-direction")
            assertEquals(sign*4300L,batch.after-batch.before)
            assertEquals(ledger.balances,after.removeCsvBatch(batch.id).balances)
        }
    }

    @Test fun noFallbackToBalanceReferenceOrOppositeColumnAndEachFieldHasOneRole(){
        for(header in listOf("date,balance","tanggal,nomor","date,reference,note","date,amount,jumlah","date,tanggal,amount")){
            val t=parseCsv(header+"\n"+ledger.asOf+",8400"+if(header.count{it==','}==2)",123" else "")
            val map=defaultCsvMap(t,ledger,GeneralPrefs())
            assertFalse(header,map.valid(t,ledger))
            assertTrue(runCatching{ledger.previewCsv(t,map)}.isFailure)
        }
        val split=parseCsv("date,debit,credit,note\n"+ledger.asOf+",3600,,A")
        val map=defaultCsvMap(split,ledger,GeneralPrefs())
        assertFalse(map.copy(amount="credit",credit="debit").valid(split,ledger))
        assertFalse(map.copy(credit=null).valid(split,ledger))
        assertFalse(map.copy(amount="credit",credit=null).valid(split,ledger))
        val single=parseCsv("date,amount,note\n"+ledger.asOf+",3600,A")
        val signed=defaultCsvMap(single,ledger,GeneralPrefs())
        assertFalse(signed.copy(note="date").valid(single,ledger))
        assertFalse(signed.copy(note="amount").valid(single,ledger))
        assertTrue(signed.copy(note=null).valid(single,ledger))
    }

    @Test fun strictLocalDatesDoNotAllowMixedSeparatorsOrMissingOrder(){
        for(text in listOf("01/02-2026","001/02/2026","+1/02/2026","01/02/+026","01.02/2026","29/02/2026")){
            assertNull(text,parseCsvDate(text,CsvDateOrder.DayFirst))
        }
        for(d in listOf("/","-",".")){
            val date="01"+d+"02"+d+"2026"
            assertNull(parseCsvDate(date,null))
            assertEquals("2026-02-01",parseCsvDate(date,CsvDateOrder.DayFirst).toString())
            assertEquals("2026-01-02",parseCsvDate(date,CsvDateOrder.MonthFirst).toString())
        }
        assertEquals("2024-02-29",parseCsvDate("2024-02-29",null).toString())
    }
}
