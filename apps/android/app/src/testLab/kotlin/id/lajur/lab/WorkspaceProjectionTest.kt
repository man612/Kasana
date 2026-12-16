package id.lajur.lab

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class WorkspaceProjectionTest {
    @Test fun draftAndPickerChangesDoNotInvalidateShellOrWorkspace() {
        val base = Session()
        val editor = base.copy(panel = Panel.Editor)
        val picker = editor.copy(panel = Panel.Source, saving = true, saveFailed = true)
        val material = picker.copy(tuning = picker.tuning.copy(opacity = 96, radius = 22))
        assertEquals(editor.shell(), picker.shell())
        assertEquals(editor.shell(), material.shell())
        assertEquals(base.workspace(), material.workspace())
        assertEquals(4, material.shell().backdropBlur)
        assertEquals(0, material.copy(tuning = material.tuning.copy(solid = true)).shell().backdropBlur)
        assertEquals(Tab.Accounts, base.copy(tab = Tab.Accounts).shell().tab)
        assertNotEquals(base.workspace(),base.copy(accountSort=AccountSort.Balance).workspace())
        assertEquals(AccountSort.Balance,base.copy(accountSort=AccountSort.Balance).workspace().accountSort)
    }

    @Test fun exactJournalIndexMatchesExistingGroupingAndFiltering() {
        val ledger = parseLedger(File(requireNotNull(System.getProperty("lajur.fixture"))).readText())
        assertSame(ledger.journal.groups(""), ledger.journal.groups("   "))
        assertEquals(572, ledger.journal.groups("").values.sumOf { it.size })
        for (query in listOf("Jago", "  JAGO  ", "makan", "tokopedia", "untitled-synthetic-no-match", " ")) {
            val expected = ledger.entries.filter { entry ->
                query.isBlank() || listOf(entry.note, entry.account.name, entry.category.name)
                    .any { it.contains(query.trim(), true) }
            }.groupBy { it.date }
            assertEquals("For " + query, expected.keys.toList(), ledger.journal.groups(query).keys.toList())
            assertEquals(expected, ledger.journal.groups(query))
        }
    }
}
