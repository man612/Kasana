package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test
class PayeeSettingsNativeTest{
    private val original by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    @Test fun exactDescriptionMatchesAliasOnlyWithOptInAndIgnoredNamesNeverLink(){
        val category=original.categories.first{!it.protected&&it.id!=original.defaultCategory.id}
        val l=original.changeMetadata(MetadataChange.SavePayee("local-payee","Warung Uji","#6588AD","WU",category.id,true))
            .changeMetadata(MetadataChange.AddAlias("local-payee","W-Uji"))
        val t=parseCsv("date,amount,note\n${l.asOf},-1000,W-Uji\n${l.asOf},-2000,W-Uji lain")
        val map=defaultCsvMap(t,l,GeneralPrefs())
        assertNull(l.previewCsv(t,map).rows.first().payeeId)
        val enabled=l.setPayeeDescription(true).bulkPayeeCategoryMode(PayeeCategoryMode.Enforce)
        val preview=enabled.previewCsv(t,map)
        assertEquals("local-payee",preview.rows.first().payeeId)
        assertEquals(category.id,preview.rows.first().categorySuggestion)
        assertNull(preview.rows.first().enforceCategoryId)
        assertNull(preview.rows[1].payeeId)
        val optIn=map.copy(allowAutoCategory=true)
        assertEquals(category.id,enabled.previewCsv(t,optIn).rows.first().enforceCategoryId)
        val (next,batch)=enabled.importCsv(t,optIn,setOf(1),"payee")
        val e=next.entries.single{it.id in batch.rowIds}
        assertEquals("local-payee",e.payeeId);assertEquals(category.id,e.category.id)
        assertTrue(e.automationCategoryProtected);assertEquals(original.balances.mapKeys{it.key.id},next.balances.mapKeys{it.key.id})
        val ignored=enabled.ignorePayeeName("W Uji")
        assertNull(ignored.previewCsv(t,optIn).rows.first().payeeId)
        assertNotNull(ignored.catalog.payee("local-payee"))
        assertEquals("local-payee",ignored.unignorePayeeName("w uji").previewCsv(t,optIn).rows.first().payeeId)
    }
    @Test fun hintOffAndBulkChangesDoNotRewriteJournal(){
        val p=original.catalog.payees.first()
        val l=original.setPayeeDescription(true)
        val t=parseCsv("date,amount,note\n${l.asOf},-123,\""+p.name.replace("\"","\"\"")+"\"")
        val m=defaultCsvMap(t,l,GeneralPrefs()).copy(allowAutoCategory=true)
        val hint=l.bulkPayeeCategoryMode(PayeeCategoryMode.Hint)
        val off=hint.bulkPayeeCategoryMode(PayeeCategoryMode.Off)
        assertEquals(p.id,hint.previewCsv(t,m).rows.first().payeeId)
        assertNull(hint.previewCsv(t,m).rows.first().enforceCategoryId)
        assertNull(off.previewCsv(t,m).rows.first().categorySuggestion)
        assertEquals(original.entries,off.entries);assertEquals(original.balances,off.balances)
    }
}
