package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DraftAutoTagsTest {
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    @Test fun payeeAndCategoryAutoTagsShareOwnershipAndPreserveManualSelection(){
        val (first,second,third)=ledger.catalog.tags.map{it.id}
        val category=ledger.categories.first{!it.protected}.copy(defaultTagIds=setOf(first,second))
        val other=ledger.categories.first{!it.protected&&it.id!=category.id}
        val customized=ledger.copy(categories=ledger.categories.map{if(it.id==category.id)category else it})
        val p=ledger.catalog.payees.first().copy(categoryId=category.id,defaultTags=setOf(second,third))
        val d=customized.begin().copy(tagIds=setOf(first)).choosePayee(p,customized)
        assertEquals(category.id,d.category.id)
        assertEquals(setOf(first,second,third),d.tagIds)
        val changed=d.chooseCategory(other).copy(categoryUserTouched=true)
        assertEquals(setOf(first,second,third),changed.tagIds)
        val cleared=changed.choosePayee(null,customized)
        assertEquals(setOf(first),cleared.tagIds)
        assertEquals(other.id,cleared.category.id)
    }
    @Test fun manuallyChosenCategoryIsNotOverwrittenAndTransferSuspendsOnlyAutoTags(){
        val (automatic,manual)=ledger.catalog.tags.map{it.id}
        val selected=ledger.categories.first{!it.protected}.copy(defaultTagIds=setOf(automatic))
        val other=ledger.categories.first{!it.protected&&it.id!=selected.id}
        val p=ledger.catalog.payees.first().copy(categoryId=other.id)
        val d=ledger.begin().copy(tagIds=setOf(manual)).chooseCategory(selected).copy(categoryUserTouched=true)
            .choosePayee(p,ledger)
        assertEquals(selected.id,d.category.id)
        val transfer=d.changeKind(Kind.Transfer,ledger)
        assertEquals(setOf(manual),transfer.tagIds)
        assertNull(transfer.payeeId)
        val restored=transfer.changeKind(Kind.Expense,ledger)
        assertEquals(setOf(manual,automatic),restored.tagIds)
        assertEquals(selected.id,restored.category.id)
        assertEquals(d.copy(categoryUserTouched=false).contentOnly(),d.contentOnly())
    }
    @Test fun payeeTagRuleIsSavedWithoutMutatingExistingTransactions(){
        val p=ledger.catalog.payees.first()
        val tags=setOf(ledger.catalog.tags.first().id)
        val after=ledger.changeMetadata(MetadataChange.SavePayee(p.id,p.name,p.color,p.initials,p.categoryId,false,tags))
        assertEquals(tags,after.catalog.payee(p.id)?.defaultTags)
        assertEquals(ledger.entries,after.entries)
        assertEquals(ledger.balances,after.balances)
    }
}
