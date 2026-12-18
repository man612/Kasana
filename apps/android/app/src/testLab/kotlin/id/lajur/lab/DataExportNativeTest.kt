package id.lajur.lab

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.util.zip.ZipInputStream
import javax.xml.parsers.DocumentBuilderFactory
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DataExportNativeTest{
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    private fun bytes(b:ExportBundle,f:ExportFormat)=ByteArrayOutputStream().let{out->writeExport(b,f,out);out.toByteArray()}
    private fun zip(data:ByteArray)=buildMap<String,String>{
        ZipInputStream(ByteArrayInputStream(data)).use{zin->
            while(true){
                val entry=zin.nextEntry?:break
                put(entry.name,zin.readBytes().toString(Charsets.UTF_8));zin.closeEntry()
            }
        }
    }
    @Test fun datedInvestmentsExportOnlySelectedEventsAndNoImportReferences() {
        val source=ledger.withTestInvestments()
        val fund=source.catalog.portfolios.first()
        val marked=fund.copy(events=fund.events.map { it.copy(sourceRef="a".repeat(64)) })
        val l=source.copy(catalog=source.catalog.copy(portfolios=listOf(marked)))
        val spec=ExportSpec(groups=setOf(ExportGroup.Investments),from=l.asOf,to=l.asOf)
        val b=l.exportBundle(spec)
        assertEquals("quote",b.tables.single { it.name=="portfolio_events" }.rows.single()[1])
        assertEquals("nav",b.tables.single { it.name=="venture_events" }.rows.single()[1])
        assertFalse(b.tables.any { it.name=="accounts" || it.name=="transactions" })
        val raw=bytes(b,ExportFormat.Json).toString(Charsets.UTF_8)
        assertFalse(raw.contains("a".repeat(64)))
        assertEquals(1200000L,JSONObject(raw).getJSONObject("tables").getJSONArray("venture_events").getJSONObject(0).getLong("nav_idr"))
        assertTrue(zip(bytes(b,ExportFormat.Csv)).getValue("portfolio_events.csv").contains("34000"))
        assertTrue(zip(bytes(b,ExportFormat.Xlsx)).getValue("xl/workbook.xml").contains("venture_events"))
        val full=l.exportBundle(spec.copy(from=null,to=null))
        assertEquals(1000000L,full.tables.single { it.name=="venture_events" }.rows.first()[4])
        val future=l.exportBundle(spec.copy(from=l.asOf.plusDays(1),to=null))
        assertTrue(future.tables.filterNot { it.name=="manifest" }.all { it.rows.isEmpty() })
    }

    @Test fun dateAccountAndGroupFilteringKeepsAmountsAndReferences(){
        val a=ledger.accounts.first()
        val from=ledger.asOf.minusDays(30)
        val until=ledger.asOf
        val spec=ExportSpec(groups=setOf(ExportGroup.Transactions),from=from,to=until,accounts=setOf(a.id))
        val packet=ledger.exportBundle(spec)
        val expected=(ledger.entries+ledger.planned).filter{it.account.id==a.id&&it.date in from..until}
        val tx=packet.tables.single{it.name=="transactions"}
        assertEquals(expected.map{it.id},tx.rows.map{it[0]})
        assertEquals(expected.sumOf{it.signed},tx.rows.sumOf{it[5] as Long})
        assertEquals(1,packet.tables.single{it.name=="accounts"}.rows.size)
        val full = ledger.exportBundle(spec.copy(accounts=emptySet(), from=null, to=null))
        assertEquals(ledger.categories.size,full.tables.single{it.name=="categories"}.rows.size)
        val visible = packet.tables.single{it.name=="categories"}.rows.map { it[0] }
        assertTrue(expected.all { it.category.id in visible })
        assertFalse(packet.tables.any{it.name=="budgets"||it.name=="subscriptions"})
        val json=JSONObject(bytes(packet,ExportFormat.Json).toString(Charsets.UTF_8))
        assertTrue(json.getBoolean("synthetic"))
        assertEquals("IDR",json.getString("currency"))
        assertEquals(expected.size,json.getJSONObject("tables").getJSONArray("transactions").length())
        assertFalse(spec.copy(from=until.plusDays(1),to=until).valid(ledger))
        assertFalse(spec.copy(groups=emptySet()).valid(ledger))
        assertFalse(spec.copy(accounts=setOf("missing")).valid(ledger))
    }
    @Test fun csvZipQuotesTextAndNeutralizesFormulaInjection(){
        val packet=ExportBundle(LocalDate.of(2026,12,15),listOf(ExportTable("test",listOf("note","amount"),listOf(
            listOf("=HYPERLINK(\"x\")",-123L),listOf("a,b\nc",25L)
        ))))
        val files=zip(bytes(packet,ExportFormat.Csv))
        assertTrue(JSONObject(requireNotNull(files["manifest.json"])).getBoolean("synthetic"))
        val csv=requireNotNull(files["test.csv"])
        assertTrue(csv.contains("\"'=HYPERLINK(\"\"x\"\")\",\"-123\""))
        assertTrue(csv.contains("\"a,b\nc\",\"25\""))
    }
    @Test fun xlsxPackageHasValidXmlAndTypedCellsWithoutFormulas(){
        val packet=ExportBundle(LocalDate.of(2026,12,15),listOf(ExportTable("test",listOf("note","amount"),listOf(
            listOf("=2+2 & <unsafe>",-123L),listOf("a,b",25L)
        ))))
        val files=zip(bytes(packet,ExportFormat.Xlsx))
        assertTrue(files.keys.containsAll(listOf("[Content_Types].xml","_rels/.rels","xl/workbook.xml","xl/_rels/workbook.xml.rels","xl/worksheets/sheet1.xml")))
        val factory=DocumentBuilderFactory.newInstance().apply{isNamespaceAware=true}
        files.values.forEach{factory.newDocumentBuilder().parse(ByteArrayInputStream(it.toByteArray(Charsets.UTF_8)))}
        val worksheet=requireNotNull(files["xl/worksheets/sheet1.xml"])
        assertTrue(worksheet.contains("t=\"inlineStr\""))
        assertTrue(worksheet.contains("=2+2 &amp; &lt;unsafe&gt;"))
        assertTrue(worksheet.contains("<c r=\"B2\"><v>-123</v></c>"))
        assertFalse(worksheet.contains("<f>"))
    }
    @Test fun allGroupsIncludeSeparatePlannedAndPeriodsWithoutMutatingLedger(){
        val before=ledger.entries.toList()
        val b=ledger.exportBundle(ExportSpec())
        assertEquals(ledger.entries.size+ledger.planned.size,b.tables.single{it.name=="transactions"}.rows.size)
        assertEquals(ledger.bills.size,b.tables.single{it.name=="subscriptions"}.rows.size)
        assertEquals(ledger.catalog.budget!!.lines.size,b.tables.single{it.name=="budget_lines"}.rows.size)
        assertEquals(before,ledger.entries)
    }

    @Test fun recurringScopeExcludesOtherAccountsOutOfRangeLinksAndUnrecordedDates() {
        val day = ledger.asOf
        val account = ledger.accounts.first().id
        val bill = ledger.bills.first().copy(id = "included", accountId = account, due = day.plusDays(30),
            periods = listOf(BillPeriod(day.minusDays(1), BillPeriodStatus.Paid, "private-ref"),
                BillPeriod(day, BillPeriodStatus.Paid, "visible-ref")))
        val visible = ledger.entries.first { it.isCashFlow }.copy(id = "visible-ref", date = day,
            account = ledger.accounts.first())
        val book = ledger.copy(entries = ledger.entries + visible, bills = listOf(bill,
            bill.copy(id = "unassigned", accountId = null, notes = "outside-scope"),
            bill.copy(id = "another", accountId = ledger.accounts[1].id, notes = "outside-scope"),
            bill.copy(id = "later", periods = emptyList(), notes = "outside-scope")))
        val spec = ExportSpec(groups = setOf(ExportGroup.Subscriptions), from = day, to = day, accounts = setOf(account))
        val bundle = book.exportBundle(spec)
        val row = bundle.tables.single { it.name == "subscriptions" }.rows.single()
        assertEquals("included", row[0])
        assertNull(row[9])
        assertEquals("visible-ref", bundle.tables.single { it.name == "subscription_periods" }.rows.single().last())
        for (format in ExportFormat.entries) {
            val data = bytes(bundle, format)
            val text = if (format == ExportFormat.Json) data.toString(Charsets.UTF_8) else zip(data).values.joinToString()
            assertTrue(text.contains("visible-ref"))
            assertFalse(text.contains("outside-scope"))
            assertFalse(text.contains("private-ref"))
        }
        val all = book.exportBundle(spec.copy(accounts = emptySet(), from = null, to = null))
        assertEquals(4, all.tables.single { it.name == "subscriptions" }.rows.size)
        assertEquals(6, all.tables.single { it.name == "subscription_periods" }.rows.size)
    }

    @Test fun billExportRechecksHistoricalPaymentAccountDateAndExistence() {
        val day = ledger.asOf
        val original = ledger.entries.first { it.isCashFlow }
        val account = ledger.accounts.first()
        val payment = original.copy(id = "excluded-payment", account = account, date = day)
        val bill = ledger.bills.first().copy(accountId = account.id, due = null, periods = listOf(
            BillPeriod(day, BillPeriodStatus.Paid, payment.id)))
        val spec = ExportSpec(groups = setOf(ExportGroup.Subscriptions), from = day, to = day,
            accounts = setOf(account.id))
        for (entries in listOf(emptyList<Entry>(), listOf(payment.copy(account = ledger.accounts[1])),
            listOf(payment.copy(date = day.minusDays(1))))) {
            val book = ledger.copy(entries = ledger.entries + entries, bills = listOf(bill))
            val bundle = book.exportBundle(spec)
            val row = bundle.tables.single { it.name == "subscription_periods" }.rows.single()
            assertEquals("paid", row[2])
            assertNull(row[3])
            for (format in ExportFormat.entries) {
                val data = bytes(bundle, format)
                val text = if (format == ExportFormat.Json) data.toString(Charsets.UTF_8) else zip(data).values.joinToString()
                assertFalse(text.contains(payment.id))
            }
        }
    }

    @Test fun xlsxStoresLongAmountsExactlyAcrossThePrecisionBoundary() {
        val values = listOf(999_999_999_999_999L, 1_000_000_000_000_001L, Long.MIN_VALUE, Long.MAX_VALUE)
        val bundle = ExportBundle(ledger.asOf, listOf(ExportTable("money", listOf("idr"), values.map { listOf(it) })))
        val xml = zip(bytes(bundle, ExportFormat.Xlsx)).getValue("xl/worksheets/sheet1.xml")
        assertTrue(xml.contains("<v>${values.first()}</v>"))
        for (value in values.drop(1)) {
            assertTrue(xml.contains("<t>$value</t>"))
            assertFalse(xml.contains("<v>$value</v>"))
        }
    }

    @Test fun filteredFilesOmitUnrelatedMetadataAndAccountWideAmountsInEveryFormat() {
        val first = ledger.entries.first { it.isCashFlow }
        val person = Payee("vendor","Toko Lokal","#ffffff","TL",null,setOf("PRIVATE_ALIAS"))
        val tag = TxTag("public","Belanja","#ffffff","PRIVATE_DESCRIPTION")
        val row = first.copy(tagIds=setOf(tag.id),payeeId=person.id)
        val other = ledger.categories.first().copy(id="unused",name="PRIVATE_CATEGORY")
        val book = ledger.copy(entries=listOf(row),planned=emptyList(),bills=emptyList(),refunds=emptyList(),
            categories=ledger.categories+other, catalog=ledger.catalog.copy(
                tags=listOf(tag,tag.copy(id="hidden",name="PRIVATE_TAG")),
                payees=listOf(person,person.copy(id="hidden",name="PRIVATE_PAYEE"))))
        val account = setOf(row.account.id)
        for (spec in listOf(ExportSpec(accounts=account), ExportSpec(from=row.date,to=row.date,groups=setOf(ExportGroup.Transactions)))) {
            val packet = book.exportBundle(spec)
            val info = packet.tables.single { it.name=="accounts" }.rows.single()
            assertEquals(row.account.id,info.first())
            assertTrue(info.drop(2).all { it==null })
            assertFalse(packet.tables.any { it.name in setOf("budgets","portfolios","venture_deals") })
            for (format in ExportFormat.entries) {
                val data = bytes(packet,format)
                val text = if (format==ExportFormat.Json) data.toString(Charsets.UTF_8) else zip(data).values.joinToString()
                assertTrue(text.contains("Toko Lokal"))
                assertFalse(text.contains("PRIVATE_"))
            }
        }
        val full = bytes(book.exportBundle(ExportSpec()),ExportFormat.Json).toString(Charsets.UTF_8)
        for (kind in listOf("TAG","ALIAS","DESCRIPTION","CATEGORY","PAYEE")) assertTrue(full.contains("PRIVATE_"+kind))
        assertFalse(ExportSpec(accounts=account,groups=setOf(ExportGroup.Budgets)).valid(book))
        val empty = book.exportBundle(ExportSpec(from=ledger.asOf.plusYears(2),groups=setOf(ExportGroup.Transactions)))
        assertTrue(empty.tables.filterNot { it.name=="manifest" }.all { it.rows.isEmpty() })
    }

    @Test fun jsonStreamsRowsWithExactDigitsEscapesAndExplicitNulls() {
        val label = "Uji \"\n,🌱\\"
        val packet = ExportBundle(ledger.asOf,listOf(ExportTable("rows",listOf("id","text","amount","blank"),
            List(12000) { listOf(it,label,Long.MAX_VALUE,null) })))
        val sink = object : ByteArrayOutputStream() {
            var largest = 0
            override fun write(b:ByteArray,off:Int,len:Int) {
                largest=maxOf(largest,len)
                super.write(b,off,len)
            }
        }
        writeExport(packet,ExportFormat.Json,sink)
        assertTrue(sink.largest in 1..65536)
        val rows=JSONObject(sink.toString("UTF-8")).getJSONObject("tables").getJSONArray("rows")
        assertEquals(12000,rows.length())
        val row=rows.getJSONObject(11999)
        assertEquals(11999,row.getInt("id"))
        assertEquals(label,row.getString("text"))
        assertEquals(Long.MAX_VALUE,row.getLong("amount"))
        assertTrue(row.has("blank") && row.isNull("blank"))
    }

    @Test fun allFormatsPropagateDocumentWriteFailures() {
        val packet=ledger.exportBundle(ExportSpec())
        for (format in ExportFormat.entries) {
            val broken=object:java.io.OutputStream() {
                var remaining=2048
                override fun write(b:Int) { if (--remaining<0) throw java.io.IOException("simulated full disk") }
            }
            assertTrue(runCatching { writeExport(packet,format,broken) }.isFailure)
        }
    }


    @Test fun decemberAccountExportMatchesIndependentFixtureCounts() {
        val account = ledger.accounts.single { it.name == "BCA - Gaji" }
        val spec = ExportSpec(accounts=setOf(account.id),from=LocalDate.of(2026,12,1),to=LocalDate.of(2026,12,15))
        val result = ledger.exportBundle(spec)
        fun table(name:String) = result.tables.single { it.name == name }.rows
        assertEquals(12,table("transactions").size)
        assertEquals(4066000L,table("transactions").sumOf { it[5] as Long })
        assertEquals(7,table("payees").size)
        assertEquals(3,table("tags").size)
        assertEquals(1,table("accounts").size)
        assertNull(table("accounts").single()[5])
        assertFalse(result.tables.any { it.name in setOf("budgets","portfolios") })
        val empty = ledger.exportBundle(spec.copy(from=spec.to))
        assertTrue(empty.tables.filter { it.name in setOf("transactions","payees","accounts","tags","categories") }
            .all { it.rows.isEmpty() })
    }

    private fun sample(text:String)=ExportBundle(ledger.asOf,listOf(ExportTable("test",listOf("note"),listOf(listOf(text)))))
    @Test fun verificationRequiresEveryByteIncludingEofAcrossAllFormats(){
        val packet=sample("data".repeat(5000))
        for(format in ExportFormat.entries){
            fun result(transform:(ByteArray)->ByteArray):ExportStatus{
                var closes=0
                val out=object:ByteArrayOutputStream(){override fun close(){closes++;super.close()}}
                val status=verifiedExport(packet,format,{out},{
                    assertEquals(1,closes)
                    ByteArrayInputStream(transform(out.toByteArray()))
                })
                assertEquals(1,closes)
                return status
            }
            assertEquals(ExportStatus.Saved,result{it})
            assertEquals(ExportStatus.Mismatch,result{it.copyOf(it.size-1)})
            assertEquals(ExportStatus.Mismatch,result{it+byteArrayOf(0)})
            assertEquals(ExportStatus.Mismatch,result{it[0]=(it[0].toInt() xor 1).toByte();it})
        }
    }
    @Test fun unavailableReaderCloseFailureAndCancellationNeverReportVerified(){
        val p=sample("data")
        val f=ExportFormat.Json
        assertEquals(ExportStatus.Failed,verifiedExport(p,f,{null},{error("unexpected read")}))
        var reads=0
        val broken=object:ByteArrayOutputStream(){override fun close(){throw java.io.IOException()}}
        assertEquals(ExportStatus.Failed,verifiedExport(p,f,{broken},{reads++;null}))
        assertEquals(0,reads)
        assertEquals(ExportStatus.Unverified,verifiedExport(p,f,{ByteArrayOutputStream()},{null}))
        assertEquals(ExportStatus.Unverified,verifiedExport(p,f,{ByteArrayOutputStream()},{throw SecurityException()}))
        val stalled=object:ByteArrayInputStream(byteArrayOf(1)){override fun read(b:ByteArray,off:Int,len:Int)=0}
        assertEquals(ExportStatus.Unverified,verifiedExport(p,f,{ByteArrayOutputStream()},{stalled}))
        val cancelled=runCatching{verifiedExport(p,f,{ByteArrayOutputStream()},{throw java.util.concurrent.CancellationException()})}
        assertTrue(cancelled.exceptionOrNull() is java.util.concurrent.CancellationException)
    }
    @Test fun workbookProtectsLiteralEscapeSequencesAndRejectsCellTruncation(){
        val text="=A1 _x0041_"+13.toChar()+"é & <b>"
        val xml=zip(bytes(sample(text),ExportFormat.Xlsx)).getValue("xl/worksheets/sheet1.xml")
        assertTrue(xml.contains("_x005F_x0041__x000D_é &amp; &lt;b&gt;"))
        assertFalse(xml.contains("<f>"))
        assertTrue(runCatching{bytes(sample("a".repeat(32768)),ExportFormat.Xlsx)}.isFailure)
    }
}
