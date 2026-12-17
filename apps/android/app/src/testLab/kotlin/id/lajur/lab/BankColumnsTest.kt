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
}
