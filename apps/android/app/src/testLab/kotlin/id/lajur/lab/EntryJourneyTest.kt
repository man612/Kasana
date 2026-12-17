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
            if (hit.route != FeatureRoute.Automations) assertEquals(Panel.Directory, opened.back().panel)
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
}
