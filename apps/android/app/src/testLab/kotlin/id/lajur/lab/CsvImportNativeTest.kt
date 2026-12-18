package id.lajur.lab

import java.io.File
import java.io.ByteArrayInputStream
import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class CsvImportNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun reject(block:()->Unit){try{block();fail("Expected refusal")}catch(_:Exception){}}
    @Test fun providerByteCountRejectsParsablePrefixesAndAllowsUnknownSizeOrShortChunks(){
        val content="date,amount,note\n2026-12-01,-1200,café"
        val raw=content.toByteArray()
        val chunks=object:ByteArrayInputStream(raw){
            override fun read(b:ByteArray,off:Int,len:Int)=super.read(b,off,minOf(2,len))
        }
        assertEquals(content,readCsv(chunks,raw.size.toLong()))
        assertEquals(content,readCsv(raw.inputStream(),null))
        reject{readCsv(raw.inputStream(),raw.size+1L)}
        reject{readCsv(raw.inputStream(),raw.size-1L)}
        reject{readCsv(raw.inputStream(),0L)}
        reject{readCsv(raw.inputStream(),Long.MAX_VALUE)}
        reject{readCsv(object:ByteArrayInputStream(raw){override fun read(b:ByteArray,off:Int,len:Int)=0})}
        val tooLarge=ByteArrayInputStream(ByteArray(2*1024*1024+40){65})
        reject{readCsv(tooLarge)}
        assertEquals(39,tooLarge.available())
    }
    @Test fun parserSupportsQuotesDelimiterAndNewlinesAndRefusesAmbiguousHeaders(){
        val t=parseCsv("\uFEFFtanggal;nominal;catatan\r\n2026-12-01;-1400;\"a; b\n baris kedua\"\r\n2026-12-02;5000;\"kutip \"\"ok\"\"\"")
        assertEquals(';',t.delimiter)
        assertEquals(listOf("tanggal","nominal","catatan"),t.headers)
        assertEquals("a; b\n baris kedua",t.rows[0][2])
        assertEquals("kutip \"ok\"",t.rows[1][2])
        reject{parseCsv("date,__proto__\n2026-12-01,100")}
        reject{parseCsv("date,DATE\n2026-12-01,100")}
        reject{parseCsv("date,amount\n\"2026-12-01,100")}
        reject{readCsv(ByteArrayInputStream(byteArrayOf(0xc3.toByte(),0x28)))}
    }
    @Test fun duplicateInvalidAndDateOrderAreExplicit(){
        val a=ledger.manualAccounts().first()
        val t=parseCsv("tanggal,nominal,catatan\n01/12/2026,-1500,Uji\n01/12/2026,-1500,Uji\n01/12/2026,1.500,Invalid")
        val guessed=defaultCsvMap(t,ledger,GeneralPrefs(a.id))
        assertTrue(guessed.requiresDateOrder(t))
        assertFalse(guessed.valid(t,ledger))
        val p=ledger.previewCsv(t,guessed.copy(dateOrder=CsvDateOrder.DayFirst))
        assertEquals(1,p.invalid)
        assertEquals(1,p.valid.count{it.duplicate})
        assertEquals(setOf(1),p.recommended)
        assertEquals(LocalDate.of(2026,12,1),p.valid.first().date)
        val existing=ledger.entries.first{it.account==a&&it.isCashFlow}
        val table=CsvTable(listOf("date","amount","note"),listOf(listOf(existing.date.toString(),existing.signed.toString(),existing.note)),',')
        val map=defaultCsvMap(table,ledger,GeneralPrefs(a.id))
        assertTrue(ledger.previewCsv(table,map).rows.single().duplicate)
    }
    @Test fun similarRowsRequireExactBookMappingAndSelectionEvenOutsideTheScreen(){
        val table=parseCsv("date,amount,note\n"+ledger.asOf+",-12000,Roti\n"+ledger.asOf+",-12000,Roti")
        val map=defaultCsvMap(table,ledger,GeneralPrefs(ledger.manualAccounts().first().id))
        val preview=ledger.previewCsv(table,map)
        val all=setOf(1,2)
        val proof=CsvConsent(ledger,table,map,preview,all)
        reject{ledger.importCsv(table,map,all,"silent")}
        reject{ledger.importCsv(table,map,setOf(2),"changed",proof)}
        reject{ledger.importCsv(table,map.copy(recalculate=!map.recalculate),all,"policy",proof)}
        reject{ledger.copy().importCsv(table,map,all,"different",proof)}
        reject{ledger.importCsv(table.copy(),map,all,"file",proof)}
        val updated=ledger.importCsv(table,map,all,"accepted",proof,preview).first
        assertEquals(ledger.entries.size+2,updated.entries.size)
        reject{updated.importCsv(table,map,all,"again",proof)}
        reject{updated.importCsv(table,map,setOf(1),"stale",reviewed=preview)}
    }
    @Test fun balancePolicyPreservesCurrentBalanceOrMovesOnlyNewRows(){
        val a=ledger.manualAccounts().first()
        val boundary=ledger.entries.filter{it.account.id==a.id}.maxOf{it.date}
        val older=boundary.minusDays(1)
        val t=parseCsv("date,amount,note\n"+older+",-1500,Backfill unik\n"+boundary+",3000,Baru unik")
        val map=defaultCsvMap(t,ledger,GeneralPrefs(a.id))
        val selected=ledger.previewCsv(t,map).recommended
        assertEquals(setOf(1,2),selected)
        val (same,batch)=ledger.importCsv(t,map,selected,"keep")
        val revised=same.accounts.single{it.id==a.id}
        assertEquals(ledger.balances.getValue(a),same.balances.getValue(revised))
        assertEquals(ledger.entries.size+2,same.entries.size)
        assertEquals(batch.before,batch.after)
        assertEquals(2,batch.rowIds.size)
        assertTrue(same.catalog.csvBatches.any{it.id=="keep"})
        assertEquals(ledger.accounts.filterNot{it.id==a.id}.associateWith{ledger.balances.getValue(it)},
            same.accounts.filterNot{it.id==a.id}.associateWith{same.balances.getValue(it)})
        reject{same.importCsv(t,map,selected,"keep")}
        reject{ledger.importCsv(t,map,setOf(999),"invalid")}
        val (moved,changed)=ledger.importCsv(t,map.copy(recalculate=true),selected,"move")
        assertEquals(3000L,changed.after-changed.before)
        assertEquals(ledger.entries.size+2,moved.entries.size)
        assertEquals(ledger.balances.getValue(a)+3000L,moved.balances.getValue(moved.accounts.single{it.id==a.id}))
        assertTrue(moved.canRemoveCsvBatch("move"))
        val removed=moved.removeCsvBatch("move")
        assertEquals(ledger.accounts,removed.accounts)
        assertEquals(ledger.entries,removed.entries)
        assertEquals(ledger.balances,removed.balances)
        assertTrue(removed.catalog.csvBatches.isEmpty())
        val trashed=moved.trash(changed.rowIds.first())
        assertFalse(trashed.canRemoveCsvBatch("move"))
        reject{trashed.removeCsvBatch("move")}
    }

    @Test fun columnLimitIncludesLastEmptyCellOnEveryRow(){
        val header=(1..200).joinToString(","){"column$it"}
        val row="x"+",".repeat(199)
        assertEquals(200,parseCsv(header+"\n"+row).rows.single().size)
        for(end in listOf("","\r\n","\n"))reject{parseCsv(header+"\n"+row+","+end)}
    }
}
