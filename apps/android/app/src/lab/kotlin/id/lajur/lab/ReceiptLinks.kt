package id.lajur.lab

import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import id.lajur.mobile.checkedSum

// A receipt can be split across several allocations. Resolve only its own
// parts, using the same nearest ancestor and refund date as the journal.
internal fun Ledger.receiptBudgetAmounts(row: Entry): Map<String, Long> {
    val plan = catalog.planAt(row.date) ?: return emptyMap()
    if (row.isPlanned || !row.isCashFlow || row.date < plan.start || row.date >= plan.end) return emptyMap()
    val owners = plan.categoryOwners()
    return buildMap<String, Long> {
        for ((category, amount) in refundIndex.budgetParts(row, plan)) {
            val id = lineOwner(category.id, owners) ?: continue
            put(id, checkedSum(get(id) ?: 0L, amount))
        }
    }
}

@Composable
internal fun ReceiptLinks(row: Entry, book: Ledger, model: LabModel, task:ReceiptTask) {
    val s = style
    val amounts = remember(book, row) { book.receiptBudgetAmounts(row) }
    val plans = remember(book, row, amounts) { book.catalog.planAt(row.date)?.lines.orEmpty().filter { it.id in amounts } }
    val trackers = remember(book, row) { book.catalog.trackers.filter { row.id in it.ruleLinks || row.id in it.manualLinks } }
    val batches = remember(book, row) { book.catalog.csvBatches.filter { row.id in it.rowIds } }
    val bills = remember(book, row) { book.bills.filter { bill -> bill.periods.any { it.transactionId == row.id } } }
    val groups = remember(book, row) { book.catalog.groups.filter { row.id in it.transactionIds } }
    val count = plans.size + trackers.size + batches.size + bills.size + groups.size
    if (count == 0) return
    if(!task.links) {
        CatalogGroup {
            CatalogRow(s("Kaitan transaksi","Related records")+" · "+count,
                listOfNotNull(s("Anggaran","Budget").takeIf{plans.isNotEmpty()},
                    s("Pelacak","Trackers").takeIf{trackers.isNotEmpty()},s("Impor","Import").takeIf{batches.isNotEmpty()},
                    s("Jadwal","Schedules").takeIf{bills.isNotEmpty()},s("Grup","Groups").takeIf{groups.isNotEmpty()}).joinToString(" · "),
                glyph=LajurGlyph.Link,modifier=Modifier.testTag("receipt-links"),open={task.links=true})
        }
        return
    }
    fun journal(source: JournalSource) = model.update {
        if (saving || panel != Panel.Receipt || receipt != row || ledger !== book || draft != null) this
        else openJournal(JournalFilter(source = source)).copy(receipt = null, receiptOrigin = null, directoryReturn = null)
    }
    androidx.activity.compose.BackHandler { task.links=false }
    DetailHeading(s("Kaitan transaksi","Related records"),"receipt-links-back",
        row.note.ifBlank{row.category.name}){ task.links=false }
    CatalogGroup {
        plans.forEachIndexed { index,line ->
            if(index>0) SheetRule()
            CatalogRow(line.name, s("Anggaran · lihat di jurnal","Budget · view in journal"),
                amounts.getValue(line.id), modifier = Modifier.testTag("receipt-budget-" + line.id),
                open = { journal(JournalSource.Budget(line.id)) })
        }
        trackers.forEach { tracker ->
            SheetRule()
            val tag = Modifier.testTag("receipt-tracker-" + tracker.id)
            if (row.isPlanned) CatalogRow(tracker.name, s("Pelacak · terencana","Tracker · planned"), modifier = tag)
            else CatalogRow(tracker.name, s("Pelacak · lihat di jurnal","Tracker · view in journal"),
                modifier = tag, open = { journal(JournalSource.Tracker(tracker.id)) })
        }
        batches.forEach { batch ->
            SheetRule()
            CatalogRow(s("Impor · ","Import · ") + s.day(batch.date), s("Lihat hasil impor di jurnal","View imported entries in journal"),
                modifier = Modifier.testTag("receipt-import-" + batch.id),
                open = { journal(JournalSource.Import(batch.id)) })
        }
        bills.forEach { SheetRule(); CatalogRow(it.name, s("Biaya berulang","Recurring bill")) }
        groups.forEach { SheetRule(); CatalogRow(it.name, s("Grup transaksi","Transaction group")) }
    }
}
