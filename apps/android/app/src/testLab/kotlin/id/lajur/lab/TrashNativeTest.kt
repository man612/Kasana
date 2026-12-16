package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class TrashNativeTest {
    private val ledger by lazy{parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())}
    @Test fun restoreAllRestoresPairAndPlannedAtomicallyWithOriginalBalances(){
        val transfer=ledger.entries.first{it.transfer!=null}
        val plan=ledger.planned.first()
        val expense=ledger.entries.first{it.isCashFlow}
        val trashed=ledger.trash(transfer.id).trash(plan.id).trash(expense.id)
        assertEquals(3,trashed.deleted.size)
        assertEquals(2,trashed.deleted.first().entries.size)
        assertFalse(trashed.entries.any{it.transfer==transfer.transfer})
        val restored=trashed.changeTrash(TrashChange(TrashAction.RestoreAll))
        assertTrue(restored.deleted.isEmpty())
        assertEquals(ledger.balances,restored.balances)
        assertEquals(ledger.entries.associateBy{it.id},restored.entries.associateBy{it.id})
        assertEquals(ledger.planned.associateBy{it.id},restored.planned.associateBy{it.id})
    }
    @Test fun purgePrunesReferencesButNeverChangesActualBalances(){
        val original=ledger.catalog.groups.first()
        val ids=original.transactionIds
        val row=ledger.entries.first{it.id in ids}
        val t=ledger.catalog.trackers.first()
        val withLink=ledger.changeTracker(TrackerChange.Link(t.id,setOf(row.id)))
        val trash=withLink.trash(row.id)
        val batch=trash.deleted.last()
        val purged=trash.changeTrash(TrashChange(TrashAction.Purge,batch.key))
        val removed=batch.entries.map{it.id}.toSet()
        assertEquals(trash.balances,purged.balances)
        assertEquals(trash.entries,purged.entries)
        assertTrue(purged.deleted.isEmpty())
        assertTrue(purged.catalog.records.keys.none{it in removed})
        assertTrue(purged.catalog.groups.none{g->g.transactionIds.any{it in removed}})
        assertTrue(purged.catalog.trackers.none{g->(g.ruleLinks+g.manualLinks+g.rejected).any{it in removed}})
    }
    @Test fun purgeAllCannotRemoveLiveRecordsAndNoLegCanBeSelectedSeparately(){
        val transfer=ledger.entries.first{it.transfer!=null}
        val trash=ledger.trash(transfer.id).trash(ledger.planned.first().id)
        val before=trash.entries
        val pair=trash.deleted.first()
        val secondary=pair.entries.last().id
        assertTrue(runCatching{trash.changeTrash(TrashChange(TrashAction.Purge,secondary))}.isFailure)
        val cleared=trash.changeTrash(TrashChange(TrashAction.PurgeAll))
        assertEquals(before,cleared.entries)
        assertEquals(trash.balances,cleared.balances)
        assertTrue(cleared.deleted.isEmpty())
        assertTrue(runCatching{cleared.changeTrash(TrashChange(TrashAction.Purge,transfer.id))}.isFailure)
    }
}
