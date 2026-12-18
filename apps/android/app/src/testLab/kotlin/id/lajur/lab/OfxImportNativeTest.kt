package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class OfxImportNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun statement(rows:String,currency:String="IDR",account:String="SYNTHETIC-123")=
        "OFXHEADER:100\nDATA:OFXSGML\n\n<OFX><BANKMSGSRSV1><STMTTRNRS><STMTRS><CURDEF>$currency\n<BANKACCTFROM><BANKID>TEST\n<ACCTID>$account\n<ACCTTYPE>CHECKING\n</BANKACCTFROM><BANKTRANLIST>$rows</BANKTRANLIST></STMTRS></STMTTRNRS></BANKMSGSRSV1></OFX>"
    private fun row(id:String="fit-1",amount:String="-1500.00",note:String="Kopi &amp; roti")=
        "<STMTTRN><DTPOSTED>20261201120000.000[+7:WIB]\n<TRNAMT>$amount\n<FITID>$id\n<NAME>$note\n</STMTTRN>"
    @Test fun readsBoundedSgmlAndXmlWithoutFloatingPointRounding(){
        val t=parseOfx(statement(row()+row("fit-2","2500")))
        assertEquals(ImportFormat.Ofx,t.format)
        assertEquals(listOf("2026-12-01","-1500","Kopi & roti"),t.rows.first())
        assertEquals(2,t.sourceRefs.distinct().size)
        assertTrue(t.sourceRefs.all{it.matches(Regex("[a-f0-9]{64}"))})
        val xml="""<?xml version="1.0" encoding="UTF-8"?><OFX><CREDITCARDMSGSRSV1><CCSTMTTRNRS><CCSTMTRS><CURDEF>IDR</CURDEF><CCACCTFROM><ACCTID>synthetic</ACCTID></CCACCTFROM><BANKTRANLIST><STMTTRN><DTPOSTED>20261201</DTPOSTED><TRNAMT>-9000</TRNAMT><FITID>2</FITID><MEMO>Test</MEMO></STMTTRN></BANKTRANLIST></CCSTMTRS></CCSTMTTRNRS></CREDITCARDMSGSRSV1></OFX>"""
        assertEquals("-9000",parseOfx(xml).rows.single()[1])
    }
    @Test fun repeatedFitIdCannotBeImportedEvenAfterNoteChange(){
        val source=statement(row())
        val t=parseOfx(source)
        val map=defaultCsvMap(t,ledger,GeneralPrefs(ledger.manualAccounts().first().id))
        val imported=ledger.importCsv(t,map,setOf(1),"ofx-test")
        assertEquals(ImportFormat.Ofx,imported.second.format)
        val replay=parseOfx(statement(row(note="Keterangan telah berubah")))
        assertEquals(CsvRowIssue.DuplicateRef,imported.first.previewCsv(replay,map).rows.single().issue)
        assertTrue(runCatching{imported.first.importCsv(replay,map,setOf(1),"again")}.isFailure)
        val deleted=imported.first.trash(imported.second.rowIds.single())
        assertEquals(CsvRowIssue.DuplicateRef,deleted.previewCsv(replay,map).rows.single().issue)
        val duplicates=parseOfx(statement(row()+row(note="Duplikat internal")))
        assertEquals(CsvRowIssue.DuplicateRef,ledger.previewCsv(duplicates,map).rows.last().issue)
    }
    @Test fun rejectsUnsafeUnsupportedOrAmbiguousStatements(){
        fun reject(s:String){assertTrue(runCatching{parseOfx(s)}.isFailure)}
        reject(statement(row(amount="-10.20")))
        reject(statement(row(),currency="USD"))
        reject("<!DOCTYPE OFX [<!ENTITY x SYSTEM 'file:///etc/passwd'>]>"+statement(row()))
        reject(statement(row()).replace("<FITID>fit-1","<FITID>"))
        reject(statement(row()).replace("20261201","20260230"))
        reject(statement(row())+statement(row("next")))
    }

    @Test fun xmlDeclarationAndBankHeaderAreAcceptedButCorrectionsAndFxNeverPost(){
        val doc=statement(row()).substringAfter("<OFX>")
        val header="""<?xml version="1.0" encoding="UTF-8"?>
            <?OFX OFXHEADER="200" VERSION="220" SECURITY="NONE" OLDFILEUID="NONE" NEWFILEUID="NONE"?>"""
        val source=header+"<OFX>"+doc
        assertEquals(parseOfx(statement(row())),parseOfx(source))
        for(name in listOf("CORRECTFITID","correctaction","CORRECTACTION","CURRENCY","ORIGCURRENCY","CURSYM","CURRATE")){
            val block=source.replace("<NAME>","<"+name+">DELETE\n<NAME>")
            val exception=runCatching{parseOfx(block)}.exceptionOrNull()
            assertTrue(exception is UnsupportedOfx)
            val issue=if(name.startsWith("correct",true))OfxProblem.Correction else OfxProblem.Currency
            assertEquals(issue,(exception as UnsupportedOfx).reason)
        }
        for(time in listOf("250000","126000","125960")){
            assertTrue(runCatching{parseOfx(source.replace("120000.000",time+".000"))}.isFailure)
        }
    }

    @Test fun bankRecordsOutsideTheListAndTruncatedBlocksDoNotYieldPartialSuccess(){
        val good=statement(row())
        for(bad in listOf(good.replace("</STMTRS>",row("outside")+"</STMTRS>"),
            good.replace("</OFX>","<STMTRS></OFX>"),
            good.replace("</OFX>","</STMTTRN></OFX>"),
            good.replace("</BANKTRANLIST>","<STMTTRN></BANKTRANLIST>"),
            good.replace("</OFX>","<BANKTRANLIST></OFX>"))){
            assertTrue(runCatching{parseOfx(bad)}.isFailure)
        }
    }

    @Test fun sameReferenceWithDifferentFactsBlocksBothInEitherOrderAndAfterReopen(){
        val old=row()
        val changed=row(amount="-1700")
        for(pair in listOf(old+changed,changed+old,old+old.replace("20261201","20261202"))){
            val table=parseOfx(statement(pair+row("other","2000")))
            val map=defaultCsvMap(table,ledger,GeneralPrefs())
            val preview=ledger.previewCsv(table,map)
            assertEquals(setOf(3),preview.recommended)
            assertTrue(preview.rows.take(2).all{it.issue==CsvRowIssue.ConflictingRef})
            assertTrue(runCatching{ledger.importCsv(table,map,setOf(1,3),"bad")}.isFailure)
        }
        val t=parseOfx(statement(old))
        val map=defaultCsvMap(t,ledger,GeneralPrefs())
        val next=ledger.importCsv(t,map,setOf(1),"posted").first
        val key=javax.crypto.KeyGenerator.getInstance("AES").apply{init(256)}.generateKey()
        val restored=BookCodec.open(BookCodec.seal(Session(ledger=next).committedBook()!!,key),key).session().ledger!!
        val changedTable=parseOfx(statement(changed))
        assertEquals(CsvRowIssue.ConflictingRef,restored.previewCsv(changedTable,map).rows.single().issue)
        assertTrue(runCatching{restored.importCsv(changedTable,map,setOf(1),"second")}.isFailure)
        assertEquals(next.balances,restored.balances)
    }
}
