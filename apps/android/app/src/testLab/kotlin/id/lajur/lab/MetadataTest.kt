package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class MetadataTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    private fun financials(before: Ledger, after: Ledger) {
        assertEquals(before.balances, after.balances)
        assertEquals(before.months.map { it.closing }, after.months.map { it.closing })
        assertEquals(before.months.map { it.income to it.expense }, after.months.map { it.income to it.expense })
        fun money(rows: List<Entry>) = rows.map { listOf(it.id,it.account.id,it.signed,it.date,it.time,it.transfer,it.splits) }
        assertEquals(money(before.entries),money(after.entries))
        assertEquals(money(before.planned),money(after.planned))
        assertEquals(money(before.deleted.flatMap{it.entries}),money(after.deleted.flatMap{it.entries}))
    }

    @Test fun normalizedUniquenessRenameAndAliases() {
        assertEquals("kopi sus u",normalizePayeeName(" KÓPI-SUS.U "))
        val created=ledger.changeMetadata(MetadataChange.SavePayee("new","Café Nusantara","#4384ce","CN",null,true))
        assertEquals("Café Nusantara",created.catalog.payee("new")!!.name)
        val renamed=created.changeMetadata(MetadataChange.SavePayee("new","Kopi Nusantara","#38a183","KN",null,false))
        assertTrue("Café Nusantara" in renamed.catalog.payee("new")!!.aliases)
        val alias=renamed.changeMetadata(MetadataChange.AddAlias("new","Kopi Nusa"))
        assertTrue("Kopi Nusa" in alias.catalog.payee("new")!!.aliases)
        val failed=runCatching{alias.changeMetadata(MetadataChange.SavePayee("other","CAFE NUSANTARA","#4384ce","",null,true))}.exceptionOrNull()
        assertEquals(MetadataIssue.Duplicate,(failed as MetadataFailure).issue)
        val removed=alias.changeMetadata(MetadataChange.DeleteAlias("new","Kopi Nusa"))
        assertFalse("Kopi Nusa" in removed.catalog.payee("new")!!.aliases)
        financials(ledger,removed)
    }

    @Test fun mergeRewritesLivePlannedTrashAndRetainsAliasesWithoutChangingMoney() {
        val row=ledger.entries.first{it.payeeId!=null && it.transfer==null}
        val source=ledger.catalog.payee(row.payeeId)!!
        val target=ledger.catalog.payees.first{it.id!=source.id}
        val base=ledger
            .simulate(ledger.begin().copy(digits="5000",isPlanned=true,date=ledger.asOf.plusDays(1),payeeId=source.id))
            .trash(row.id)
            .changeMetadata(MetadataChange.AddAlias(source.id,"Synthetic alias 0123"))
        val merged=base.changeMetadata(MetadataChange.MergePayee(source.id,target.id))
        assertNull(merged.catalog.payee(source.id))
        assertTrue(source.name in merged.catalog.payee(target.id)!!.aliases)
        assertTrue("Synthetic alias 0123" in merged.catalog.payee(target.id)!!.aliases)
        assertTrue(merged.planned.any{it.payeeId==target.id})
        assertTrue(merged.deleted.single().entries.all{it.payeeId==target.id})
        assertFalse((merged.entries+merged.planned+merged.deleted.flatMap{it.entries}).any{it.payeeId==source.id})
        financials(base,merged)
        val restored=merged.restore(merged.deleted.single())
        assertEquals(target.id,restored.entries.single{it.id==row.id}.payeeId)
    }

    @Test fun deletionUnlinksButNeverDeletesTransactionsAndCoreTagsRemainProtected() {
        val payee=ledger.catalog.payees.first()
        val tag=ledger.catalog.tags.firstOrNull{!coreTag(it.name)} ?: error("Need a normal fixture tag")
        val row=ledger.entries.first{it.payeeId==payee.id && it.transfer==null}
        val base=ledger.trash(row.id)
        val changed=base.changeMetadata(MetadataChange.DeletePayee(payee.id))
            .changeMetadata(MetadataChange.DeleteTag(tag.id))
        val rows=changed.entries+changed.planned+changed.deleted.flatMap{it.entries}
        assertTrue(rows.none{it.payeeId==payee.id || tag.id in it.tagIds})
        assertTrue(changed.catalog.records.values.none{it.payeeId==payee.id || tag.id in it.tagIds})
        financials(base,changed)
        val core=ledger.catalog.tags.firstOrNull{coreTag(it.name)}
        val protectedLedger=if(core==null)ledger.changeMetadata(MetadataChange.SaveTag("core","Kebutuhan","#4384ce","",null,true)) else ledger
        val protected=protectedLedger.catalog.tags.first{coreTag(it.name)}
        for(change in listOf(MetadataChange.DeleteTag(protected.id),
            MetadataChange.SaveTag(protected.id,"Rename forbidden",protected.color,"",null,false))) {
            assertEquals(MetadataIssue.Protected,(runCatching{protectedLedger.changeMetadata(change)}.exceptionOrNull() as MetadataFailure).issue)
        }
        val edited=protectedLedger.changeMetadata(MetadataChange.SaveTag(protected.id,protected.name,"#9076c1","Deskripsi", "target",false))
        assertEquals("Deskripsi",edited.catalog.tags.single{it.id==protected.id}.description)
        financials(protectedLedger,edited)
    }

    @Test fun metadataBackReturnsToPickerWithoutDiscardingDirtyDraft() {
        val draft=ledger.begin().copy(digits="42000",note="Keep me")
        val session=Session(ledger=ledger,panel=Panel.MetadataEditor,draft=draft,original=ledger.begin(),
            metadata=MetadataContext(MetadataKind.Payee,Panel.Payee,seed="new"))
        val back=session.back()
        assertEquals(Panel.Payee,back.panel)
        assertEquals(draft,back.draft)
        assertNull(back.metadata)
    }
}
