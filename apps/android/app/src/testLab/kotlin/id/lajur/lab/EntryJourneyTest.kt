package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class EntryJourneyTest {
    private val book by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    @Test fun directoryResolvesOnlyCurrentObjectsAndReturnsToSearch() {
        val hits = book.directoryIndex()
        val initial = Session(ledger = book, panel = Panel.Directory)
        assertEquals(hits.size, hits.distinctBy { it.key }.size)
        assertTrue(hits.map { it.route }.distinct().size >= 8)
        for (hit in hits) {
            val opened = initial.openDirectoryHit(book, hit)
            assertNotEquals(Panel.Directory, opened.panel)
            assertSame(book, opened.ledger)
            assertEquals(Panel.Directory, opened.back().panel)
            assertSame(initial, initial.openDirectoryHit(book, hit.copy(id = "missing-id")))
        }
        assertSame(initial, initial.openDirectoryHit(book.copy(), hits.first()))
        val busy = initial.copy(saving = true)
        assertSame(busy, busy.openDirectoryHit(book, hits.first()))
    }

    @Test fun contextDraftUsesDefaultsAndCancellationKeepsParent() {
        val initial = Session(ledger = book, panel = Panel.Directory)
        for (hit in book.directoryIndex().filter { it.route in listOf(FeatureRoute.Payees, FeatureRoute.Tags,
                FeatureRoute.Categories, FeatureRoute.AccountList) }) {
            val parent = initial.openDirectoryHit(book, hit)
            val session = parent.contextEntry(book, requireNotNull(parent.panel))
            if (hit.route == FeatureRoute.Categories && book.categories.single { it.id == hit.id }.protected) {
                assertSame(parent, session)
                continue
            }
            val draft = requireNotNull(session.draft)
            when (hit.route) {
                FeatureRoute.AccountList -> assertEquals(hit.id, draft.from.id)
                FeatureRoute.Categories -> assertEquals(hit.id, draft.category.id)
                FeatureRoute.Tags -> assertTrue(hit.id in draft.tagIds)
                FeatureRoute.Payees -> assertEquals(hit.id, draft.payeeId)
                else -> fail()
            }
            assertSame(book, session.ledger)
            assertEquals(parent.panel, session.back().panel)
            assertEquals(Panel.Discard, session.copy(draft = draft.copy(note = "X")).back().panel)
        }
        val planned = initial.copy(panel = Panel.Planned).contextEntry(book, Panel.Planned)
        assertTrue(planned.draft!!.isPlanned)
        assertEquals(book.asOf.plusDays(1), planned.draft!!.date)
        assertEquals(Panel.Planned, planned.back().panel)
    }

    @Test fun dailyNetUsesOnlyAttributedFlowIncludingSplits() {
        val seed = book.begin()
        val category = book.categories.first { !it.protected && it != seed.category }
        val changed = book.simulate(seed.copy(digits = "90000", note = "A123test",
            splits = listOf(SplitDraft(category = category, digits = "32000"))))
        val result = changed.journalResult(JournalQuery("A123test", JournalFilter(categoryId = category.id), book.months.first().month))
        assertEquals(-32000L, result.netOn(book.asOf))
        assertEquals(0L, result.netOn(book.asOf.plusDays(1)))
        listOf(JournalFilter(), JournalFilter(kind = Kind.Transfer), JournalFilter(categoryId = category.id)).forEach {
            val all = changed.journalResult(JournalQuery("", it, book.months.first().month))
            assertEquals(all.net, all.groups.keys.sumOf(all::netOn))
        }
    }

    @Test fun wholeMoneyParsingNeverTurnsFractionsOrOverflowIntoSmallerTransactions() {
        assertEquals("1200000", entryDigits("Rp 1.200.000", false))
        assertEquals("25000", entryDigits("Rp 25,000", true))
        listOf("2,50", "2.5", "12x", "-12", "1e6", "1234567890123").forEach {
            assertFalse(entryDigits(it, false).wholeInput())
            assertFalse(entryDigits(it, true).wholeInput())
        }
    }

    @Test fun ruleFoundByNameReturnsToSearchOnlyAfterResolvingDirtyState() {
        val rule = AutoRule("example", "Transport")
        val data = book.copy(catalog = book.catalog.copy(automations = listOf(rule)))
        val search = Session(ledger = data, panel = Panel.Directory)
        val edit = search.openDirectoryHit(data, data.directoryIndex().single { it.route == FeatureRoute.Automations })
        assertEquals(Panel.AutomationEditor, edit.panel)
        assertEquals(Panel.Directory, edit.back().panel)
        val changed = edit.copy(autoDraft = rule.copy(name = "Transport A"))
        assertEquals(Panel.AutomationDiscard, changed.back().panel)
        assertEquals(changed, changed.back().back())
        val discard = changed.back().closeAutomationDetail()
        assertEquals(Panel.Directory, discard.panel)
        assertNull(discard.autoDraft)
        assertSame(data, discard.ledger)
    }

    @Test fun receiptAmountsAgreeWithBudgetAndExcludePlansAndTransfers() {
        val plan = requireNotNull(book.catalog.budget)
        val expected = plan.lines.associate { line ->
            line.id to book.budgetAllocations(line, plan).associate { it.first.id to it.second }
        }
        assertTrue(expected.values.any { it.isNotEmpty() })
        for (row in book.entries + book.planned) {
            val amounts = expected.mapNotNull { (id, values) -> values[row.id]?.let { id to it } }.toMap()
            assertEquals(amounts, book.receiptBudgetAmounts(row))
        }
    }

    @Test fun splitReceiptExplainsOnlyTheAmountForEachLine() {
        val plan = requireNotNull(book.catalog.budget)
        val byLine = book.categories.filter { !it.protected }.mapNotNull { c ->
            book.lineOwner(c.id, plan.categoryOwners())?.let { it to c }
        }.toMap().entries.toList()
        val (first, second) = byLine
        val draft = book.begin().chooseCategory(first.value).copy(digits = "90000",
            splits = listOf(SplitDraft(category = second.value, digits = "32000")))
        val data = book.simulate(draft)
        val row = data.entries.single { it.id == draft.key }
        assertEquals(mapOf(first.key to -58000L, second.key to -32000L), data.receiptBudgetAmounts(row))
        assertTrue(data.receiptBudgetAmounts(row.copy(date = plan.end)).isEmpty())
        assertTrue(data.receiptBudgetAmounts(row.copy(isPlanned = true)).isEmpty())
    }
}
