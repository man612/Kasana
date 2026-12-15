package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ParityExpansionTest {
    private val ledger by lazy { parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText()) }

    @Test fun extensionUsesFrozenWebDataWithoutChangingCore() {
        assertEquals(572, ledger.entries.size)
        assertEquals(101288000L, ledger.balances.values.sum())
        assertEquals(14, ledger.catalog.payees.size)
        assertEquals(5, ledger.catalog.tags.size)
        assertEquals(2, ledger.catalog.groups.size)
        assertEquals(8, ledger.catalog.budget!!.lines.size)
        assertEquals(3, ledger.catalog.goals.size)
        assertEquals(3, ledger.catalog.trackers.size)
        assertEquals(575, ledger.catalog.records.size)
        ledger.catalog.goals.forEach { assertEquals(it.initialValue, ledger.goalValue(it)) }
    }

    @Test fun plannedRecordsNeverMoveActualBalanceAndCanBeEdited() {
        val draft = ledger.begin().copy(digits = "25000", isPlanned = true, date = ledger.asOf.plusDays(1),
            payeeId = ledger.catalog.payees.first().id, tagIds = setOf(ledger.catalog.tags.first().id))
        val after = ledger.simulate(draft)
        assertEquals(572, after.entries.size)
        assertEquals(4, after.planned.size)
        assertEquals(ledger.balances, after.balances)
        val row = after.planned.single { it.id == draft.key }
        assertEquals(draft.payeeId, row.payeeId)
        assertEquals(draft.tagIds, row.tagIds)
        assertTrue(row.isPlanned)
        val update = after.edit(row).copy(isPlanned = false, date = ledger.asOf)
        val posted = after.simulate(update)
        assertEquals(573, posted.entries.size)
        assertEquals(3, posted.planned.size)
        assertEquals(101263000L, posted.balances.values.sum())
        assertSame(posted, posted.simulate(update))
        assertFalse(ledger.accepts(draft.copy(kind = Kind.Transfer, to = ledger.accounts[1])))
        assertFalse(ledger.accepts(draft.copy(isPlanned = false)))
    }

    @Test fun transferEditsAndDeletesStayAtomic() {
        val d = ledger.begin().copy(kind = Kind.Transfer, digits = "125000", to = ledger.accounts[1])
        val first = ledger.simulate(d)
        val incoming = first.entries.single { it.transfer == d.key && it.signed > 0 }
        val edit = first.edit(incoming).copy(digits = "333000")
        val updated = first.simulate(edit)
        val legs = updated.entries.filter { it.transfer == d.key }
        assertEquals(2, legs.size)
        assertEquals(0L, legs.sumOf { it.signed })
        assertEquals(333000L, legs.single { it.signed > 0 }.signed)
        assertEquals(ledger.balances.values.sum(), updated.balances.values.sum())
        val deleted = updated.erase(legs.first().id)
        assertEquals(ledger.balances, deleted.balances)
        assertEquals(572, deleted.entries.size)
        assertEquals(12, deleted.months.size)
    }

    @Test fun createMoreMatchesWebPrefillWithoutRepeatingMoney() {
        val earlier = ledger.begin().copy(digits = "500", payment = "cash", note = "do not duplicate",
            category = ledger.categories[3], payeeId = ledger.catalog.payees.first().id,
            tagIds = setOf(ledger.catalog.tags.first().id), date = ledger.asOf.plusDays(2), isPlanned = true)
        val next = ledger.createMore(earlier)
        assertNotEquals(earlier.key, next.key)
        assertEquals(earlier.from, next.from)
        assertEquals("cash", next.payment)
        assertEquals(ledger.asOf, next.date)
        assertNull(next.amount)
        assertNull(next.payeeId)
        assertTrue(next.note.isEmpty() && next.tagIds.isEmpty() && !next.isPlanned)
    }

    @Test fun registryUsesAllEighteenIdsAndStableMobileRows() {
        assertEquals(18, WidgetId.entries.size)
        assertEquals(18, WidgetId.entries.map { it.key }.distinct().size)
        assertEquals(defaultWidgets, dashboardRows(defaultWidgets, true).flatten())
        assertEquals(listOf(1,2,1), dashboardRows(defaultWidgets, true).map { it.size })
        assertTrue(dashboardRows(defaultWidgets, false).all { it.size == 1 })
        val month = ledger.months.first()
        for (id in WidgetId.entries) ledger.widget(WidgetPlacement(id), month, true)
        assertEquals(month.expense, ledger.widget(WidgetPlacement(WidgetId.Spending), month, true).amount)
        assertNull(ledger.widget(WidgetPlacement(WidgetId.Fire), month, true).amount)
    }

    @Test fun actualTagAndPayeeFiltersUseStableIds() {
        val entry = ledger.entries.first { it.payeeId != null && it.tagIds.isNotEmpty() }
        val month = java.time.YearMonth.from(entry.date)
        val filter = JournalFilter(payeeId = entry.payeeId, tagId = entry.tagIds.first(), monthOnly = true)
        assertTrue(filter.accepts(entry, month))
        assertFalse(filter.accepts(entry, month.minusMonths(1)))
        assertFalse(filter.accepts(entry.copy(tagIds = emptySet()), month))
    }
    @Test fun splitUsesResidualPrimaryCategoryAndPreservesAccountTotal() {
        val primary = ledger.categories.first { !it.icon.startsWith("arrow-swap") }
        val secondary = ledger.categories.first { it != primary && !it.icon.startsWith("arrow-swap") }
        val draft = ledger.begin().copy(category = primary, digits = "100000",
            splits = listOf(SplitDraft(category = secondary, digits = "35000", note = "Portion")))
        assertTrue(ledger.accepts(draft))
        val updated = ledger.simulate(draft)
        val row = updated.entries.single { it.id == draft.key }
        assertEquals(mapOf(primary to -65000L, secondary to -35000L), row.categoryAllocations().toMap())
        assertEquals(ledger.balances.values.sum() - 100000L, updated.balances.values.sum())
        assertEquals(ledger.months.first().expense + 100000L, updated.months.first().expense)
        assertEquals(100000L, -row.categoryAllocations().sumOf { it.second })
        assertTrue(JournalFilter(categoryId = secondary.id).accepts(row, updated.months.first().month))
        val editing = updated.edit(row)
        assertEquals("35000", editing.splits.single().digits)
        val edited = updated.simulate(editing.copy(digits = "120000"))
        assertEquals(ledger.balances.values.sum() - 120000L, edited.balances.values.sum())
        assertEquals(ledger.balances, edited.erase(row.id).balances)
    }

    @Test fun splitRejectsInvalidIncompleteAndRepeatedAllocations() {
        val category = ledger.categories.first { !it.icon.startsWith("arrow-swap") }
        val row = SplitDraft(category = category, digits = "999")
        val draft = ledger.begin().copy(digits = "1000", splits = listOf(row))
        assertTrue(ledger.accepts(draft))
        assertFalse(ledger.accepts(draft.copy(splits = listOf(row.copy(digits = "1001")))))
        assertFalse(ledger.accepts(draft.copy(splits = listOf(row.copy(digits = "0")))))
        assertFalse(ledger.accepts(draft.copy(splits = listOf(row.copy(category = null)))))
        assertFalse(ledger.accepts(draft.copy(splits = listOf(row.copy(digits = "400"), row.copy(digits = "500")))))
        assertFalse(ledger.accepts(draft.copy(kind = Kind.Transfer, to = ledger.accounts[1])))
        assertFalse(ledger.accepts(draft.copy(splits = listOf(row.copy(note = "a".repeat(101))))))
        val income = ledger.simulate(draft.copy(kind = Kind.Income))
        assertEquals(1000L, income.entries.single { it.id == draft.key }.categoryAllocations().sumOf { it.second })
    }

    @Test fun trashPreservesAtomicTransferAndRestoresExactAmounts() {
        val draft = ledger.begin().copy(kind = Kind.Transfer, digits = "12500", to = ledger.accounts[1])
        val active = ledger.simulate(draft)
        val trash = active.trash(draft.key)
        assertEquals(ledger.balances, trash.balances)
        assertEquals(2, trash.deleted.single().entries.size)
        val restored = trash.restore(trash.deleted.single())
        assertEquals(active.balances, restored.balances)
        assertEquals(active.entries.map { it.id }.toSet(), restored.entries.map { it.id }.toSet())
        assertTrue(restored.deleted.isEmpty())
    }

    @Test fun localTimeAndExternalLinkPreserveDraftContract() {
        val date = ledger.asOf.minusDays(1)
        val time = java.time.LocalTime.of(9, 35)
        val draft = ledger.begin().copy(date = date, time = time, digits = "123", url = "https://example.invalid/receipt")
        val next = ledger.simulate(draft)
        val row = next.entries.single { it.id == draft.key }
        assertEquals(time, row.time)
        assertEquals(time, next.edit(row).time)
        assertEquals(draft.url, row.url)
        assertFalse(ledger.accepts(draft.copy(url = "javascript:alert(1)")))
        assertFalse(ledger.accepts(draft.copy(url = "https://")))
    }
}
