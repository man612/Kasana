package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class BookDirectoryRulesTest {
    private val tag = ServerItem("t", "Belanja", "#4384ce")
    private val group = BookGroup("a", "Harian", null, emptySet())

    @Test fun projectedBalancesUseDailyCloseAndExcludeOverdueOrForeignPlans() {
        val day = java.time.LocalDate.of(2026, 12, 20)
        val zone = java.time.ZoneId.of("Asia/Jakarta")
        val a = CashAccount("a", "Kas", 1000)
        fun plan(id: String, days: Long, value: Long) = CashRecord(id, a.id, "c", value, "",
            day.plusDays(days).atStartOfDay(zone).toInstant())
        val rows = listOf(plan("1", 1, -1500), plan("2", 1, 600), plan("3", 2, -200),
            plan("4", -1, 2000), plan("5", 3, 1000), plan("6", 0, -2000).copy(account = "other"))
        val book = CashSnapshot(listOf(a), emptyList(), emptyList(), emptyList(), false, plans = rows)
        val projected = book.planDays(a, day, 3, zone)
        assertEquals(listOf(100L.toBigInteger(), (-100L).toBigInteger()), projected.map { it.closing })
        assertEquals(day.plusDays(2), projected.first { it.closing.signum() < 0 }.date)
        assertEquals(1000L, a.balance)
    }

    @Test fun groupsCannotBeMovedIntoDescendantsOrCycles() {
        val child = group.copy(id = "b", parent = "a")
        val rows = listOf(group, child, group.copy(id = "c", parent = "b"))
        assertTrue(groupParentValid(rows, "c", "a"))
        assertFalse(groupParentValid(rows, "a", "a"))
        assertFalse(groupParentValid(rows, "a", "c"))
        assertFalse(groupParentValid(rows, "c", "gone"))
        assertFalse(groupParentValid(listOf(group.copy(parent = "b"), child), "c", "a"))
    }

    @Test fun repeatedAccountInGroupListNeverBecomesTwoBalances() {
        val groups = BookGroups { method, path, _ ->
            assertEquals("GET", method)
            assertEquals("/account-group?includeArchived=true", path)
            """{"response":[{"id":"a","name":"Grup","accounts":[{"id":"x"}]},
                {"id":"b","name":"Lain","accounts":[{"id":"x"}]}]}"""
        }
        assertThrows(IllegalStateException::class.java) { groups.read() }
    }

    @Test fun unknownGroupOwnershipChangesStopBeforeWrite() {
        val groups = BookGroups { method, _, _ ->
            assertEquals("GET", method)
            """{"response":[]}"""
        }
        val empty = CashSnapshot(emptyList(), emptyList(), emptyList(), emptyList(), false)
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            groups.update(listOf(group), empty, GroupEdit.Delete(group))
        }.problem)
    }

    @Test fun invalidThresholdAndDayAreRejectedAndImmediateScheduleClearsFields() {
        val initial = LabelRule(null, 2500L, "monthly", 28, false)
        assertThrows(IllegalArgumentException::class.java) { initial.copy(day = 0) }
        assertThrows(IllegalArgumentException::class.java) { initial.copy(day = 32) }
        assertThrows(IllegalArgumentException::class.java) { initial.copy(threshold = 0L) }
        assertThrows(IllegalArgumentException::class.java) { initial.copy(frequency = "sometimes") }
        val wire = initial.copy(frequency = "", day = null).wire()
        assertTrue(wire.has("frequency") && wire.isNull("frequency"))
        assertTrue(wire.has("dayOfMonth") && wire.isNull("dayOfMonth"))
        assertEquals(2500L, wire.getJSONObject("settings").getLong("amountThreshold"))
        assertFalse(wire.getBoolean("isEnabled"))
    }

    @Test fun triggerTimeIsServerMetadataAndNeverEntersAnEdit() {
        val rules = LabelRules { method, _, _ ->
            assertEquals("GET", method)
            """{"response":[{"id":"r","tagId":"t","type":"existence_check","settings":{},
                "isEnabled":true,"lastTriggeredAt":"2026-12-20T23:00:00Z"}]}"""
        }
        val activity = rules.activity(tag).single()
        assertEquals(java.time.Instant.parse("2026-12-20T23:00:00Z"), activity.triggered)
        assertFalse(activity.rule.wire().has("lastTriggeredAt"))
    }

    @Test fun initialsRemainExclusiveToPayeesAndColorsAreValidated() {
        val info = DirectoryInfo(initials = "BU", ink = "#4384ce")
        assertTrue(info.valid(ServerDirectory.Payee))
        assertFalse(info.valid(ServerDirectory.Tag))
        assertFalse(info.valid(ServerDirectory.Category))
        assertFalse(info.copy(initials = "ABC").validLogo())
        assertFalse(info.copy(initials = null).validLogo())
        assertFalse(info.copy(ink = "invalid").validLogo())
        assertFalse(info.copy(initials = " A").validLogo())
    }

    @Test fun staleReminderBlocksDeletionAndForeignRulesAreRejected() {
        val record = """{"id":"r","tagId":"t","type":"amount_threshold","settings":{"amountThreshold":10000},
            "frequency":"monthly","dayOfMonth":25,"isEnabled":false}"""
        val rules = LabelRules { method, path, _ ->
            assertEquals("GET", method)
            when (path) {
                "/tags/t" -> """{"response":{"id":"t","name":"Belanja","color":"#4384ce"}}"""
                "/tags/t/reminders", "/tags/y/reminders" -> """{"response":[$record]}"""
                else -> error("unexpected path")
            }
        }
        val initial = rules.list(tag).single().copy(day = 26)
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            rules.save(tag, listOf(initial), initial, null)
        }.problem)
        assertThrows(IllegalStateException::class.java) { rules.list(tag.copy(id = "y")) }
    }
}
