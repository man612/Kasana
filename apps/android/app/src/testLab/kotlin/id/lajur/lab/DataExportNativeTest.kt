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
        assertEquals(ledger.categories.size,packet.tables.single{it.name=="categories"}.rows.size)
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
}
