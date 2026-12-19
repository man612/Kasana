package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class JournalBatchTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }
    private val rows by lazy { ledger.entries.filter { ledger.optimizationEligible(it) }.take(8) }
    private val ids by lazy { rows.map { it.id }.toSet() }

    @Test fun batchReclassificationPreservesCashAndTagUndoDoesNotDropOriginals() {
        val tag=TxTag("batch-private","Uji","#459977")
        val source=ledger.copy(catalog=ledger.catalog.copy(tags=ledger.catalog.tags+tag))
        val tagged=source.applyJournalChange(JournalChange(ids,BatchKind.AddTag,tag.id))
        assertTrue(tagged.entries.filter { it.id in ids }.all { tag.id in it.tagIds })
        assertEquals(source.entries,tagged.applyJournalChange(JournalChange(ids,BatchKind.RemoveTag,tag.id)).entries)
        val category=source.categories.first { !it.protected && it != rows.first().category }
        val changed=tagged.applyJournalChange(JournalChange(ids,BatchKind.Category,category.id))
        assertEquals(source.balances,changed.balances)
        assertEquals(source.months.map { it.closing },changed.months.map { it.closing })
        assertTrue(changed.entries.filter { it.id in ids }.all { it.category==category && tag.id in it.tagIds })
        assertEquals(source.entries.filterNot { it.id in ids },changed.entries.filterNot { it.id in ids })
        assertEquals(changed,Session(ledger=changed).committedBook()!!.session().ledger)
    }

    @Test fun trashIsReversibleAndInvalidSelectionNeverPartiallyCommits() {
        val removed=ledger.applyJournalChange(JournalChange(ids,BatchKind.Trash))
        assertEquals(ledger.entries.size-ids.size,removed.entries.size)
        val restored=removed.deleted.takeLast(ids.size).fold(removed) { current,batch -> current.restore(batch) }
        assertEquals(ledger.entries.toSet(),restored.entries.toSet())
        assertEquals(ledger.balances,restored.balances)
        val transfer=ledger.entries.first { it.transfer!=null }
        val credit=ledger.entries.filter { it.refundable() && it.signed>0 }.maxBy { it.date }
        val purchase=ledger.refundCandidates(credit).first()
        val linked=ledger.changeRefund(RefundShare(credit.id,purchase.id,1L),false)
        for (bad in listOf(ids+"missing",ids+transfer.id,ids+credit.id,ids+purchase.id,emptySet(),ledger.entries.take(101).map { it.id }.toSet())) {
            assertTrue(runCatching { linked.applyJournalChange(JournalChange(bad,BatchKind.Trash)) }.isFailure)
        }
        assertTrue(runCatching { ledger.applyJournalChange(JournalChange(ids,BatchKind.AddTag,"missing")) }.isFailure)
        assertTrue(runCatching { ledger.applyJournalChange(JournalChange(ids,BatchKind.Category,transfer.category.id)) }.isFailure)
        assertEquals(ledger.entries,linked.entries)
    }

    @Test fun payeeTagsAreOptionalAndReplacementIsExact(){
        val a=TxTag("x-old","Existing","#825547")
        val b=TxTag("x-new","New","#387911")
        val p=Payee("p-new","Demo","#111111","D",null,defaultTags=setOf(b.id))
        val base=ledger.copy(catalog=ledger.catalog.copy(tags=ledger.catalog.tags+listOf(a,b),payees=ledger.catalog.payees+p))
            .applyJournalChange(JournalChange(ids,BatchKind.AddTag,a.id))
        val assign=JournalChange(ids,BatchKind.Payee,p.id)
        val changed=base.applyJournalChange(assign)
        assertTrue(changed.entries.filter{it.id in ids}.all{it.payeeId==p.id && a.id in it.tagIds && b.id !in it.tagIds})
        val tagged=changed.applyJournalChange(assign.copy(includePayeeTags=true))
        assertTrue(tagged.entries.filter{it.id in ids}.all{it.tagIds.containsAll(setOf(a.id,b.id))})
        val result=tagged.applyJournalChange(JournalChange(ids,BatchKind.ReplaceTag,b.id))
        assertTrue(result.entries.filter{it.id in ids}.all{it.tagIds==setOf(b.id)})
        assertEquals(base.entries.filterNot{it.id in ids},result.entries.filterNot{it.id in ids})
        assertEquals(ledger.balances,result.balances)
        assertTrue(runCatching{base.applyJournalChange(assign.copy(target="unknown"))}.isFailure)
        assertTrue(runCatching{base.applyJournalChange(assign.copy(kind=BatchKind.Trash,target=null,includePayeeTags=true))}.isFailure)
    }
    @Test fun journalGroupsRespectMembershipAndNaturalOrdering(){
        val create=JournalChange(ids.take(2).toSet(),BatchKind.CreateGroup,"Tes 10")
        val a=ledger.applyJournalChange(create)
        val group=a.catalog.groups.last()
        val more=ids.drop(2).take(2).toSet()
        val b=a.applyJournalChange(JournalChange(more,BatchKind.JoinGroup,group.id))
        assertEquals(create.ids+more,b.catalog.groups.last().transactionIds)
        assertTrue(runCatching{b.applyJournalChange(create)}.isFailure)
        assertTrue(runCatching{ledger.applyJournalChange(create.copy(ids=setOf(ids.first())))}.isFailure)
        val c=b.applyJournalChange(create.copy(ids=ids.drop(4).toSet(),target="tes 2"))
        assertEquals(listOf("tes 2","Tes 10"),c.sortedTransactionGroups(2,"TES").map{it.name}.filter{it.startsWith("tes ",true)})
        assertEquals(listOf("Tes 10","tes 2"),c.sortedTransactionGroups(3,"tes").map{it.name}.filter{it.startsWith("tes ",true)})
        assertEquals(ledger.entries,c.entries)
        assertEquals(ledger.balances,c.balances)
    }
}
