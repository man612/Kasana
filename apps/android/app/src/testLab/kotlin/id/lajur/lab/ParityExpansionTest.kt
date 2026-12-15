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
}
