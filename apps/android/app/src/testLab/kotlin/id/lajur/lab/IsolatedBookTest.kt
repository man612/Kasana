package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.net.Proxy
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.nio.file.Files
import java.util.concurrent.TimeUnit

// Closeable.use preserves a primary failure and records a secondary logout
// failure as suppressed. The outer reporter publishes types, never messages.
internal fun withPeerLogout(logout: () -> Unit, block: () -> Unit) {
    java.io.Closeable { logout() }.use { block() }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = RenderBookApplication::class, sdk = [35], qualifiers = "in-rID-w390dp-h844dp-port-night-mdpi")
class IsolatedBookTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val model get() = ui.activity.model
    private var control = "start"
    private fun node(tag: String): SemanticsNodeInteraction {
        control = tag.replace(Regex("[0-9a-fA-F]{8}-[0-9a-fA-F-]{27,}"), "id")
        ui.waitUntil(20_000) {
            ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() ||
                ui.onAllNodesWithTag("server-error").fetchSemanticsNodes().isNotEmpty() ||
                ui.onAllNodesWithTag("cash-error").fetchSemanticsNodes().isNotEmpty()
        }
        return ui.onNodeWithTag(tag).performScrollTo()
    }

    private fun hit(tag: String) {
        node(tag).assertIsDisplayed().assertIsEnabled().performClick()
        ui.waitForIdle()
    }

    private fun open(kind: ServerDirectory) {
        val target = when (kind) {
            ServerDirectory.Tag -> Panel.TagDirectory
            ServerDirectory.Payee -> Panel.PayeeDirectory
            ServerDirectory.Category -> Panel.Categories
        }
        ui.runOnIdle { model.update { copy(panel = target) } }
        ui.waitForIdle()
        node("server-add").assertIsEnabled()
    }

    private fun select(item: ServerItem) {
        node("server-query").performTextReplacement(item.name)
        node("server-item-" + item.id).assert(hasText(item.name))
        hit("server-item-" + item.id)
    }

    private fun capture(name: String) {
        ui.waitForIdle()
        val bitmap = ui.runOnIdle {
            val root = ui.activity.window.decorView
            Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
        }
        try {
            val target = File(requireNotNull(System.getProperty("lajur.previews")), "server-$name-id-390.png")
            target.parentFile?.mkdirs()
            bitmap.writeCapture(target)
        } finally {
            bitmap.recycle()
        }
    }

    private fun cashCycle(transport: BookTransport, checkpoint: (String) -> Unit) {
        val api = ServerCash(transport)
        ui.runOnIdle { model.update { copy(panel = null, tab = Tab.Accounts, english = false) } }
        ui.waitForIdle()
        hit("cash-create")
        node("cash-name").performTextReplacement("Kas harian")
        node("cash-amount").performTextReplacement("100000")
        hit("cash-review")
        hit("cash-confirm")
        node("cash-balance").assertTextEquals("Rp100.000")
        val account = api.load().accounts.single { it.name == "Kas harian" }
        assertEquals(100000L, account.balance)
        hit("cash-account-" + account.id)
        node("cash-balance").assertTextEquals("Rp100.000")
        hit("cash-accounts")
        ui.onNodeWithTag("Journal").performClick()
        ui.waitForIdle()
        node("cash-trash").assertIsEnabled()
        fun post(amount: String, label: String, income: Boolean) {
            val category = api.load().categories.first()
            ui.onNodeWithTag("add").performClick()
            if (income) hit("cash-in")
            node("cash-note").performTextReplacement(label)
            node("cash-amount").performTextReplacement(amount)
            node("cash-category-search").performTextReplacement(category.name)
            hit("cash-category-" + category.id)
            hit("cash-review")
            hit("cash-confirm")
            node("cash-trash").assertIsEnabled()
        }
        post("12500", "Makan siang", false)
        assertEquals(87500L, api.load().accounts.single { it.id == account.id }.balance)
        post("30000", "Pemasukan", true)
        val saved = api.load()
        val expense = saved.posted.single { it.account == account.id && it.note == "Makan siang" }
        assertEquals(-12500L, expense.signed)
        assertEquals(117500L, saved.accounts.single { it.id == account.id }.balance)
        val day = expense.time.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
        node("journal-day-" + day).assertIsDisplayed()
        capture("cash-journal")
        checkpoint("posted")
        hit("cash-record-" + expense.id)
        node("cash-detail-" + expense.id).assertExists()
        node("receipt-amount").assertIsDisplayed()
        hit("cash-move-" + expense.id)
        hit("cash-back")
        assertTrue(expense in api.load().posted)
        hit("cash-record-" + expense.id)
        node("cash-detail-" + expense.id).assertExists()
        hit("cash-move-" + expense.id)
        hit("cash-confirm")
        hit("cash-trash")
        node("cash-record-" + expense.id).assertExists()
        capture("cash-trash")
        checkpoint("trashed")
        hit("cash-record-" + expense.id)
        node("cash-detail-" + expense.id).assertExists()
        hit("cash-move-" + expense.id)
        hit("cash-confirm")
        node("cash-record-" + expense.id).assertExists()
        val restored = api.load()
        assertTrue(expense in restored.posted && expense !in restored.trash)
        assertEquals(117500L, restored.accounts.single { it.id == account.id }.balance)
        ui.onNodeWithTag("Dashboard").performClick()
        node("cash-balance").assertTextEquals("Rp117.500")
        val zone = java.time.ZoneId.systemDefault()
        val today = java.time.LocalDate.now(zone)
        val expected = restored.posted.filter { it.time.atZone(zone).toLocalDate().withDayOfMonth(1) == today.withDayOfMonth(1) &&
            !it.time.atZone(zone).toLocalDate().isAfter(today) && it.pair == null }.sumOf { it.signed }
        node("cash-flow-net").assertTextEquals(Style(false, false).money(expected))
        capture("cash-home")
        checkpoint("restored")
        // Both legs are ordinary, unlinked cash entries. Re-read after cancel, trash and restore.
        ui.onNodeWithTag("Journal").performClick()
        val ids = restored.posted.filter { it.account == account.id }.map { it.id }
        assertEquals(2, ids.size)
        fun chooseBoth() {
            hit("cash-select")
            node("cash-batch").assertIsNotEnabled()
            for (id in ids) {
                node("cash-pick-" + id).assertIsOff()
                hit("cash-pick-" + id)
                node("cash-pick-" + id).assertIsOn()
            }
            node("cash-batch").assertTextEquals("Tinjau pilihan · 2/20")
            hit("cash-batch")
        }
        chooseBoth()
        hit("cash-back")
        assertEquals(2, api.load().posted.count { it.id in ids })
        chooseBoth()
        hit("cash-confirm")
        hit("cash-trash")
        val moved = api.load()
        assertEquals(2, moved.trash.count { it.id in ids })
        assertEquals(100000L, moved.accounts.single { it.id == account.id }.balance)
        chooseBoth()
        hit("cash-confirm")
        node("cash-refresh").assertExists()
        val returned = api.load()
        // The original view of Trash is stale even if another command restored the same IDs.
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            api.moveSelection(moved, moved.trash.filter { it.id in ids }, true)
        }.problem)
        assertEquals(2, returned.posted.count { it.id in ids })
        assertTrue(returned.trash.none { it.id in ids })
        assertEquals(117500L, returned.accounts.single { it.id == account.id }.balance)
        // Purge only a disposable third row. A cancellation must keep the same recoverable ID.
        post("1500", "Sementara", false)
        val disposable = api.load().posted.single { it.note == "Sementara" }
        hit("cash-record-" + disposable.id)
        node("cash-detail-" + disposable.id).assertExists()
        hit("cash-move-" + disposable.id)
        hit("cash-confirm")
        hit("cash-trash")
        hit("cash-record-" + disposable.id)
        node("cash-detail-" + disposable.id).assertExists()
        hit("trash-purge-" + disposable.id)
        node("cash-confirm").assertIsNotEnabled()
        hit("cash-back")
        assertTrue(api.load().trash.any { it.id == disposable.id })
        hit("cash-record-" + disposable.id)
        node("cash-detail-" + disposable.id).assertExists()
        hit("trash-purge-" + disposable.id)
        node("trash-ack").performTextReplacement("HAPUS")
        hit("cash-confirm")
        node("cash-refresh").assertExists()
        val afterPurge = api.load()
        assertEquals(returned.posted.toSet(), afterPurge.posted.toSet())
        assertEquals(returned.accounts.toSet(), afterPurge.accounts.toSet())
        assertTrue(afterPurge.trash.none { it.id == disposable.id })
    }

    private class Loopback(session: JSONObject, account: String = "cookie") : BookTransport {
        private val port = session.getInt("port").also { require(it in 1024..65535) }
        private val cookie = session.getString(account)
        private val http = OkHttpClient.Builder()
            // Compose may outlive the disposable Node server’s keep-alive window.
            .connectionPool(okhttp3.ConnectionPool(0, 1, TimeUnit.SECONDS))
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(5, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
        init { require(session.getString("prefix") == "/api/v1") }

        fun verifyBetaLimits(mark: (String) -> Unit) {
            val endpoints = listOf("/billing/checkout", "/billing/portal", "/billing/apple/transactions",
                "/user/feature-trials/test", "/user/ai/categorization/trigger", "/user/settings/ai/connections",
                "/auth/oauth2/register", "/auth/oauth2/token", "/auth/oauth2/consent", "/import/ai-map-categories",
                "/import/text-source/extract", "/import/ynab/parse", "/import/budget-bakers-wallet/parse",
                "/import/ofx/upload", "/import/ms-money/upload", "/investments/transactions-import/execute",
                "/bank-data-providers/retired/connect", "/user/settings")
            for ((index, path) in endpoints.withIndex()) {
                mark("beta-endpoint-" + index)
                val request = Request.Builder().url("http://127.0.0.1:$port/api/v1$path")
                    .header("Cookie", cookie)
                    .header("Content-Type", "application/json")
                    .method(if (path == "/user/settings") "PATCH" else "POST",
                        (if (path == "/user/settings") """{"ai":{}}""" else "{}").toRequestBody())
                    .build()
                // The CORS cookie guard runs before the router. Check it separately
                // from the application policy on direct HTTP requests.
                if (path.startsWith("/auth/oauth2/")) {
                    val foreign = request.newBuilder().header("Origin", "https://foreign.invalid").build()
                    http.newCall(foreign).execute().use { reply ->
                        assertEquals(path, 403, reply.code)
                        assertEquals("Cross-origin session cookies are not allowed",
                            JSONObject(requireNotNull(reply.body).string()).getString("response"))
                    }
                }
                http.newCall(request).execute().use { reply ->
                    assertEquals(path, 403, reply.code)
                    assertEquals(path, "BETA_UNAVAILABLE", JSONObject(requireNotNull(reply.body).string()).getString("code"))
                }
            }
            check(JSONObject(exchange("GET", "/user/settings", null)).has("response"))
            check(JSONObject(exchange("GET", "/subscriptions", null)).has("response"))
        }

        override fun exchange(method: String, path: String, body: JSONObject?): String {
            require(path.startsWith("/") && !path.contains(".."))
            val request = Request.Builder()
                .url("http://127.0.0.1:$port/api/v1$path")
                .header("Cookie", cookie).header("Origin", "https://localhost:8100")
                .header("Content-Type", "application/json")
                .method(method, body?.toString()?.toRequestBody())
                .build()
            return http.newCall(request).execute().use { reply ->
                if (!reply.isSuccessful) throw httpFailure(reply.code)
                val source = requireNotNull(reply.body).source()
                check(!source.request(2_000_001L))
                source.readUtf8()
            }
        }
    }

    private fun connectedCashCycle(wire: LoopbackLogin, peerApi: ServerCash, id: String, stage: (String) -> Unit) {
        val api = ServerCash(wire)
        val catalog = ServerCatalog(wire)
        fun tab(name: String) {
            ui.waitUntil(20_000) {
                val editor = model.isolatedAccess.value?.directory?.cash
                editor != null && !editor.busy && !editor.editing
            }
            ui.onNodeWithTag(name).assertIsEnabled().performClick()
            ui.waitForIdle()
            node("cash-refresh").assertIsEnabled()
        }
        fun newItem(kind: ServerDirectory, label: String, tag: ServerItem? = null): ServerItem {
            hit("book-directory-" + kind.name)
            hit("server-add")
            node("server-name").performTextReplacement(label)
            if (kind == ServerDirectory.Tag) {
                hit("directory-options")
                node("directory-icon").performTextReplacement("star")
                node("directory-description").performTextReplacement("Kebutuhan sehari-hari")
            }
            if (tag != null) {
                hit("server-defaults")
                node("server-find-tag").performTextReplacement(tag.name)
                hit("server-default-" + tag.id)
            }
            hit("server-save")
            node("server-add").assertIsEnabled()
            hit("directory-back")
            node("cash-refresh").assertExists()
            return catalog.list(kind).single { it.name == label }
        }
        fun confirm() {
            hit("cash-review")
            hit("cash-confirm")
            node("cash-refresh").assertExists()
        }
        stage("directory")
        tab("Dashboard")
        val tag = newItem(ServerDirectory.Tag, "Belanja harian")
        assertEquals(DirectoryInfo("star", "Kebutuhan sehari-hari"), tag.info)
        val category = newItem(ServerDirectory.Category, "Warung Android", tag)
        val payee = newItem(ServerDirectory.Payee, "Warung Uji", tag)
        val oldPayee = newItem(ServerDirectory.Payee, "Kios lama", tag)
        stage("tag-reminders")
        val rules = LabelRules(wire)
        hit("book-directory-Tag")
        fun openRules() {
            select(tag)
            hit("rules-open")
            node("rule-add").assertExists()
        }
        openRules()
        hit("rule-add")
        hit("rule-type")
        node("rule-threshold").performTextReplacement("12500")
        node("rule-day").performTextReplacement("32")
        node("rule-save").assertIsNotEnabled()
        node("rule-day").performTextReplacement("28")
        hit("rule-save")
        node("server-add").assertExists()
        val rule = rules.list(tag).single()
        assertEquals(LabelRule(rule.id, 12500L, "monthly", 28, false), rule)
        openRules()
        node("rule-last-" + rule.id).assertTextEquals("Belum ada pemicu tercatat")
        hit("rule-" + rule.id)
        node("rule-threshold").performTextReplacement("25000")
        hit("rule-save")
        node("server-add").assertExists()
        assertEquals(rule.copy(threshold = 25000L), rules.list(tag).single())
        openRules()
        hit("rule-" + rule.id)
        hit("rule-delete")
        hit("rule-keep")
        assertEquals(rule.id, rules.list(tag).single().id)
        hit("rule-delete")
        hit("rule-confirm")
        node("server-add").assertExists()
        assertTrue(rules.list(tag).isEmpty())
        hit("directory-back")
        node("cash-refresh").assertExists()
        stage("payee-default")
        hit("book-directory-Payee")
        select(payee)
        hit("directory-options")
        node("payee-initials").performTextReplacement("WAR")
        node("server-save").assertIsNotEnabled()
        node("payee-initials").performTextReplacement("WU")
        node("payee-monogram").assertTextEquals("WU")
        node("payee-lat").performTextReplacement("-7,25")
        node("server-save").assertIsNotEnabled()
        node("payee-lon").performTextReplacement("110.5")
        hit("directory-mode")
        hit("directory-mode-hint")
        node("directory-find").performTextReplacement(category.name)
        hit("directory-category-" + category.id)
        hit("server-save")
        node("server-add").assertExists()
        val settings = DirectoryInfo(category = category.id, mode = "hint", point = PayeePoint(-7.25,110.5))
        assertEquals(settings.copy(initials = "WU", ink = "#4384ce"), catalog.detail(ServerDirectory.Payee, payee.id).info)
        node("payee-monogram").assertTextEquals("WU")
        select(payee)
        hit("directory-options")
        hit("payee-clear-logo")
        hit("server-save")
        node("server-add").assertExists()
        assertEquals(settings, catalog.detail(ServerDirectory.Payee, payee.id).info)
        hit("directory-back")
        node("cash-refresh").assertExists()
        stage("batch-payees")
        val extraA = newItem(ServerDirectory.Payee, "Toko percobaan")
        val extraB = newItem(ServerDirectory.Payee, "Kedai percobaan")
        hit("book-directory-Payee")
        hit("manage-payees")
        hit("manage-delete")
        hit("manage-pick-" + extraA.id)
        hit("manage-pick-" + extraB.id)
        hit("manage-review")
        hit("manage-cancel")
        assertTrue(catalog.list(ServerDirectory.Payee).containsAll(listOf(extraA, extraB)))
        hit("manage-delete")
        hit("manage-pick-" + extraA.id)
        hit("manage-pick-" + extraB.id)
        hit("manage-review")
        hit("manage-confirm")
        node("server-add").assertExists()
        assertTrue(catalog.list(ServerDirectory.Payee).none { it.id in setOf(extraA.id, extraB.id) })
        stage("bulk-reviewed-modes")
        hit("manage-payees")
        hit("manage-mode")
        hit("manage-mode-off")
        hit("manage-confirm")
        node("server-add").assertExists()
        val disabled = catalog.list(ServerDirectory.Payee)
        assertTrue(disabled.isNotEmpty() && disabled.all { it.info.mode == "off" })
        val restoredModes = PayeeManagement(wire).apply(disabled, PayeeBatch.Modes("enforce"))
        val defaultPayee = restoredModes.single { it.id == payee.id }
        catalog.save(ServerDirectory.Payee, defaultPayee, defaultPayee.name, info = defaultPayee.info.copy(mode = "hint"))
        hit("server-reload")
        node("server-add").assertExists()
        stage("ignored-names")
        val manager = PayeeManagement(wire)
        hit("manage-payees")
        hit("manage-ignored")
        node("ignored-name").performTextReplacement("Nama percobaan")
        hit("ignored-add")
        hit("manage-confirm")
        node("server-add").assertExists()
        val ignored = manager.ignored().single { it.name == "Nama percobaan" }
        hit("manage-payees")
        hit("manage-ignored")
        hit("ignored-allow-" + ignored.id)
        hit("manage-confirm")
        node("server-add").assertExists()
        assertTrue(ignored !in manager.ignored())
        hit("directory-back")
        node("cash-refresh").assertExists()
        stage("duplicates")
        for ((kind, existing) in listOf(ServerDirectory.Tag to tag, ServerDirectory.Category to category,
                ServerDirectory.Payee to payee)) {
            hit("book-directory-" + kind.name)
            hit("server-add")
            node("server-name").performTextReplacement(existing.name.uppercase())
            node("server-save").assertIsNotEnabled()
            node("server-duplicate").assertExists()
            hit("server-cancel")
            hit("directory-back")
            node("cash-refresh").assertExists()
        }
        stage("category-tree")
        val child = newItem(ServerDirectory.Category, "Sarapan Android")
        hit("book-directory-Category")
        select(child)
        hit("server-parent")
        node("parent-search").performTextReplacement(category.name)
        hit("parent-" + category.id)
        hit("server-save")
        node("server-add").assertExists()
        val nested = catalog.detail(ServerDirectory.Category, child.id)
        assertEquals(category.id, nested.parent)
        select(category)
        node("server-delete").assertIsNotEnabled()
        hit("server-cancel")
        select(nested)
        hit("server-parent")
        hit("parent-root")
        hit("server-save")
        node("server-add").assertExists()
        assertNull(catalog.detail(ServerDirectory.Category, child.id).parent)
        val beforeOrder = CategorySequence(wire).sorted(catalog.list(ServerDirectory.Category))
        val rootIds = beforeOrder.filter { it.parent == null }.map { it.id }
        val pos = rootIds.indexOf(child.id)
        val delta = if (pos == 0) 1 else -1
        val expectedOrder = rootIds.toMutableList()
        java.util.Collections.swap(expectedOrder, pos, pos + delta)
        hit("arrange-categories")
        node("server-query").performTextReplacement(child.name)
        hit((if (pos == 0) "lower-" else "raise-") + child.id)
        node("server-add").assertIsEnabled()
        hit("server-reload")
        node("server-add").assertIsEnabled()
        val ordered = CategorySequence(wire).sorted(catalog.list(ServerDirectory.Category))
        assertEquals(expectedOrder, ordered.filter { it.parent == null }.map { it.id })
        assertEquals(beforeOrder.toSet(), ordered.toSet())
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            CategorySequence(wire).move(beforeOrder, beforeOrder.single { it.id == child.id }, delta)
        }.problem)
        assertEquals(expectedOrder.filter { id -> ordered.none { it.id == id && it.locked } },
            api.load().categories.filter { it.parent == null }.map { it.id })
        hit("directory-back")
        node("cash-refresh").assertExists()
        stage("linked-cash")
        val readsAtHome = wire.accountReads
        tab("Accounts")
        tab("Journal")
        assertEquals(readsAtHome, wire.accountReads)
        ui.onNodeWithTag("add").performClick()
        node("cash-note").performTextReplacement("Sarapan")
        node("cash-amount").performTextReplacement("12000")
        node("cash-payee-search").performTextReplacement(oldPayee.name)
        hit("cash-payee-" + oldPayee.id)
        node("cash-category-search").performTextReplacement(child.name)
        hit("cash-category-" + child.id)
        val writesBefore = wire.reviewedPosts
        val readsBefore = wire.proofReads
        wire.loseReviewedReply = true
        confirm()
        assertEquals(writesBefore + 1, wire.reviewedPosts)
        assertEquals(readsBefore + 1, wire.proofReads)
        val purchase = api.load().posted.single { it.note == "Sarapan" }
        assertEquals(oldPayee.id, purchase.payee)
        assertEquals(child.id, purchase.category)
        assertEquals(setOf(tag.id), purchase.tags)
        stage("interrupted-before-send")
        hit("cash-record-" + purchase.id)
        hit("cash-edit-" + purchase.id)
        node("cash-amount").performTextReplacement("11000")
        hit("cash-review")
        hit("save-command")
        wire.interruptBeforeDelivery = true
        hit("cash-confirm")
        node("cash-error").assertExists()
        val markerStore = TransferRecovery(File(ui.activity.application.noBackupFilesDir, "book-commands"))
        assertNotNull(markerStore.find(purchase.account))
        assertFalse(wire.interruptBeforeDelivery)
        hit("cash-retry")
        node("command-outcome").assertExists()
        assertNull(markerStore.find(purchase.account))
        assertEquals(1, wire.settlements)
        assertEquals(writesBefore + 1, wire.reviewedPosts)
        assertEquals(purchase, api.load().posted.single { it.id == purchase.id })
        stage("correct")
        val peerView = peerApi.load()
        val peerAccount = peerView.accounts.single { it.id == purchase.account }
        assertTrue(purchase in peerView.posted)
        hit("cash-record-" + purchase.id)
        node("cash-detail-" + purchase.id).assertExists()
        node("receipt-amount").assertIsDisplayed()
        capture("connected-receipt")
        hit("cash-edit-" + purchase.id)
        node("cash-amount").performTextReplacement("10000")
        node("cash-note").performTextReplacement("Sarapan pagi")
        confirm()
        assertEquals(-10000L, api.load().posted.single { it.id == purchase.id }.signed)
        stage("second-device-stale-edit")
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            peerApi.correct(peerAccount, purchase, -9000L, "Edit lama", peerView)
        }.problem)
        val fresh = peerApi.load().posted.single { it.id == purchase.id }
        assertEquals("Sarapan pagi", fresh.note)
        assertEquals(-10000L, fresh.signed)
        stage("linked-trash")
        hit("cash-record-" + purchase.id)
        node("cash-detail-" + purchase.id).assertExists()
        hit("cash-move-" + purchase.id)
        hit("cash-confirm")
        hit("cash-trash")
        val peerTrash = peerApi.load()
        val discarded = peerTrash.trash.single { it.id == purchase.id }
        hit("cash-record-" + purchase.id)
        node("cash-detail-" + purchase.id).assertExists()
        hit("cash-move-" + purchase.id)
        hit("cash-confirm")
        node("cash-record-" + purchase.id).assertExists()
        assertEquals(setOf(tag.id), api.load().posted.single { it.id == purchase.id }.tags)
        stage("second-device-stale-trash")
        for (purge in listOf(false, true)) {
            assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
                peerApi.resolveTrash(peerTrash, listOf(discarded), purge)
            }.problem)
        }
        assertEquals(fresh, peerApi.load().posted.single { it.id == purchase.id })
        stage("tag-unlink")
        hit("cash-select")
        hit("cash-pick-" + purchase.id)
        node("cash-pick-" + purchase.id).assertIsOn()
        capture("connected-selection")
        node("batch-tag-find").performTextReplacement(tag.name)
        hit("batch-remove-" + tag.id)
        node("cash-confirm").assertIsEnabled()
        capture("tag-review")
        val priorTags = wire.reviewedPosts
        wire.loseReviewedReply = true
        hit("cash-confirm")
        node("cash-refresh").assertExists()
        assertEquals(priorTags + 1, wire.reviewedPosts)
        val untagged = api.load().posted.single { it.id == purchase.id }
        assertTrue(untagged.tags.isEmpty())
        assertEquals(-10000L, untagged.signed)
        tab("Dashboard")
        stage("replace-category")
        hit("book-directory-Category")
        hit("category-order")
        hit("category-order-parent")
        select(child)
        hit("server-history")
        node("payee-net").assertTextEquals("−Rp10.000")
        hit("cash-record-" + purchase.id)
        node("cash-detail-" + purchase.id).assertExists()
        hit("cash-detail-close")
        hit("server-delete")
        node("replace-find").performTextReplacement(category.name)
        hit("replace-" + category.id)
        node("server-confirm").assertIsEnabled()
        node("category-count").assertTextEquals("Transaksi terkait · 1")
        capture("category-review")
        hit("server-confirm")
        node("server-add").assertExists()
        hit("directory-back")
        node("cash-refresh").assertExists()
        val reassigned = api.load()
        assertTrue(reassigned.categories.none { it.id == child.id })
        assertEquals(category.id, reassigned.posted.single { it.id == purchase.id }.category)
        stage("alias")
        hit("book-directory-Payee")
        select(oldPayee)
        hit("payee-tools")
        node("alias-name").performTextReplacement("Kios Sarapan")
        hit("alias-add")
        hit("payee-confirm")
        node("server-add").assertExists()
        val renamed = catalog.detail(ServerDirectory.Payee, oldPayee.id)
        assertTrue("Kios Sarapan" in renamed.aliases.values)
        select(renamed)
        hit("payee-tools")
        stage("merge-payee")
        node("merge-find").performTextReplacement(payee.name)
        hit("merge-" + payee.id)
        ui.onNodeWithTag("server-delete").assertDoesNotExist()
        ui.onNodeWithTag("server-cancel").assertDoesNotExist()
        ui.onNodeWithTag("server-name").assertDoesNotExist()
        hit("directory-back")
        node("server-name").assertExists()
        assertEquals(oldPayee.id, api.load().posted.single { it.id == purchase.id }.payee)
        node("merge-find").performTextReplacement(payee.name)
        hit("merge-" + payee.id)
        hit("payee-cancel")
        assertEquals(oldPayee.id, api.load().posted.single { it.id == purchase.id }.payee)
        node("merge-find").performTextReplacement(payee.name)
        hit("merge-" + payee.id)
        node("payee-confirm").assertIsEnabled()
        ui.onNodeWithTag("server-delete").assertDoesNotExist()
        capture("payee-merge")
        hit("payee-confirm")
        node("server-add").assertExists()
        val merged = catalog.detail(ServerDirectory.Payee, payee.id)
        assertTrue("Kios Sarapan" in merged.aliases.values)
        assertEquals(payee.id, api.load().posted.single { it.id == purchase.id }.payee)
        select(merged)
        hit("payee-tools")
        hit("payee-apply")
        hit("payee-confirm")
        node("server-add").assertExists()
        assertEquals(setOf(tag.id), api.load().posted.single { it.id == purchase.id }.tags)
        hit("directory-back")
        node("cash-refresh").assertExists()
        stage("tag-history")
        hit("book-directory-Tag")
        select(tag)
        hit("server-history")
        node("payee-net").assertTextEquals("−Rp10.000")
        hit("cash-record-" + purchase.id)
        node("cash-detail-" + purchase.id).assertExists()
        ui.onNodeWithTag("cash-edit-" + purchase.id).assertDoesNotExist()
        hit("cash-detail-close")
        hit("server-cancel")
        hit("directory-back")
        node("cash-refresh").assertExists()
        stage("payee-history")
        tab("Dashboard")
        node("cash-balance").assertTextEquals("Rp35.000")
        hit("book-directory-Payee")
        select(payee)
        hit("server-history")
        node("payee-record-" + purchase.id).assertExists()
        hit("cash-record-" + purchase.id)
        node("receipt-amount").assertIsDisplayed()
        capture("payee-receipt")
        hit("cash-detail-close")
        ui.onNodeWithTag("cash-detail-" + purchase.id).assertDoesNotExist()
        node("payee-net").assertTextEquals("−Rp10.000")
        node("payee-report").assertTextEquals("Laporan server · 1")
        val totals = requireNotNull(catalog.totals(catalog.detail(ServerDirectory.Payee, payee.id)))
        assertEquals(-10000L, totals.net.longValueExact())
        assertEquals(category.id, totals.category)
        hit("server-cancel")
        hit("directory-back")
        node("cash-refresh").assertExists()
        stage("account-state")
        tab("Accounts")
        hit("cash-account-" + id)
        node("cash-rename").performTextReplacement("Kas utama")
        hit("cash-change")
        hit("cash-confirm")
        hit("cash-account-" + id)
        node("cash-balance").assertTextEquals("Rp35.000")
        hit("cash-archive")
        hit("cash-confirm")
        hit("cash-activate-" + id)
        hit("cash-confirm")
        node("cash-balance").assertTextEquals("Rp35.000")
        hit("cash-create")
        node("cash-name").performTextReplacement("Dompet")
        hit("create-kind")
        hit("create-kind-digital-wallet")
        node("cash-amount").performTextReplacement("1000")
        confirm()
        val wallet = api.load().accounts.single { it.name == "Dompet" }
        assertEquals("digital-wallet", wallet.kind)
        stage("opening-correction")
        hit("cash-account-" + wallet.id)
        hit("account-options")
        node("account-opening").performTextReplacement("0")
        hit("account-method")
        hit("account-method-qris")
        hit("account-review")
        val previousWrites = wire.reviewedPosts
        val previousLookups = wire.proofReads
        wire.loseReviewedReply = true
        hit("cash-confirm")
        node("cash-refresh").assertExists()
        assertEquals(previousWrites + 1, wire.reviewedPosts)
        assertEquals(previousLookups + 1, wire.proofReads)
        val configured = api.load()
        assertEquals(0L, configured.accounts.single { it.id == wallet.id }.balance)
        assertEquals("qris", configured.accounts.single { it.id == wallet.id }.payment)
        assertEquals(0L, configured.opening.getValue(wallet.id))
        assertTrue(configured.posted.none { it.account == wallet.id })
        stage("balance-adjustments")
        for ((target, description) in listOf(2500L to "Hitung ulang", 0L to "Koreksi hitungan")) {
            hit("cash-account-" + wallet.id)
            hit("adjust-open")
            node("adjust-amount").performTextReplacement(target.toString())
            node("adjust-note").performTextReplacement(description)
            hit("adjust-review")
            hit("cash-confirm")
            node("cash-refresh").assertExists()
            val snapshot = api.load()
            assertEquals(target, snapshot.accounts.single { it.id == wallet.id }.balance)
            assertEquals(0L, snapshot.opening.getValue(wallet.id))
            assertEquals(configured.posted.toSet(), snapshot.posted.toSet())
            assertEquals(if (target == 0L) -2500L else 2500L, snapshot.adjustments.single { it.note == description }.signed)
        }
        stage("account-groups")
        val groups = BookGroups(wire)
        hit("groups")
        hit("group-create")
        node("group-name").performTextReplacement("Harian")
        hit("group-review")
        hit("cash-confirm")
        node("cash-refresh").assertExists()
        val group = groups.read().single { it.name == "Harian" }
        fun openGroup() {
            hit("groups")
            hit("group-" + group.id)
        }
        openGroup()
        node("group-name").performTextReplacement("Belanja")
        hit("group-review")
        hit("cash-confirm")
        node("cash-refresh").assertExists()
        assertEquals("Belanja", groups.read().single { it.id == group.id }.name)
        for (add in listOf(true, false)) {
            openGroup()
            hit("group-member-" + wallet.id)
            hit("cash-confirm")
            node("cash-refresh").assertExists()
            assertEquals(add, wallet.id in groups.read().single { it.id == group.id }.members)
            assertEquals(configured.accounts.toSet(), api.load().accounts.toSet())
        }
        openGroup()
        hit("group-delete")
        hit("cash-confirm")
        node("cash-refresh").assertExists()
        assertTrue(groups.read().none { it.id == group.id })
        stage("transfer")
        tab("Journal")
        ui.onNodeWithTag("add").performClick()
        hit("cash-transfer")
        hit("cash-source-" + id)
        hit("cash-to-" + wallet.id)
        node("cash-amount").performTextReplacement("5000")
        hit("cash-review")
        hit("save-proof")
        wire.interruptAcknowledgement = true
        hit("cash-confirm")
        stage("transfer-interrupted")
        node("cash-error").assertExists()
        assertTrue(wire.lostReply)
        assertEquals(1, wire.transferWrites)
        ui.onNodeWithTag("add").assertIsNotEnabled()
        capture("connected-unconfirmed")
        val editor = requireNotNull(model.isolatedAccess.value?.directory?.cash)
        val pending = requireNotNull(editor.pending)
        assertEquals(ServerProblem.Unconfirmed, editor.error)
        val store = TransferRecovery(File(ui.activity.application.noBackupFilesDir, "receipts"))
        assertEquals(pending.key, store.find(id))
        hit("cash-inspect")
        // The uncertainty banner intentionally stays visible during inspection.
        // Wait for rendered balances so the Compose host drains UI work.
        ui.waitUntil(20_000) {
            ui.onAllNodesWithTag("inspection-account-" + id).fetchSemanticsNodes().isNotEmpty()
        }
        node("inspection-account-" + id).assertTextEquals("Kas utama · Rp30.000")
        node("inspection-account-" + wallet.id).assertTextEquals("Dompet · Rp5.000")
        node("cash-retry").assertIsEnabled()
        assertFalse(editor.busy)
        val inspected = requireNotNull(editor.inspection)
        val legs = inspected.posted.filter { it.pair != null }
        assertEquals(2, legs.size)
        for (leg in legs) node("inspection-entry-" + leg.id).assertIsDisplayed()
        assertEquals(1, wire.transferWrites)
        assertEquals(setOf(id), store.reconcile(wire, inspected))
        wire.interruptAcknowledgement = false
        stage("transfer-receipt")
        hit("cash-retry")
        node("cash-refresh").assertExists()
        assertEquals(1, wire.transferWrites)
        assertNull(editor.pending)
        assertNull(store.find(id))
        val moved = api.load()
        assertEquals(30000L, moved.accounts.single { it.id == id }.balance)
        assertEquals(5000L, moved.accounts.single { it.id == wallet.id }.balance)
        assertEquals(2, moved.posted.count { it.pair != null })
        stage("transfer-edit")
        val debit = moved.posted.single { it.pair != null && it.account == id }
        for (value in listOf(6000L, 5000L)) {
            hit("cash-record-" + debit.id)
            node("cash-detail-" + debit.id).assertExists()
            hit("cash-edit-" + debit.id)
            node("cash-amount").performTextReplacement(value.toString())
            confirm()
            val snapshot = api.load()
            assertEquals(35000L - value, snapshot.accounts.single { it.id == id }.balance)
            assertEquals(value, snapshot.accounts.single { it.id == wallet.id }.balance)
            assertEquals(2, snapshot.posted.count { it.pair == debit.pair })
        }
        stage("refund")
        hit("cash-record-" + purchase.id)
        node("cash-detail-" + purchase.id).assertExists()
        hit("cash-refund-" + purchase.id)
        node("cash-amount").performTextReplacement("2500")
        node("cash-note").performTextReplacement("Pengembalian")
        confirm()
        assertTrue(api.load().posted.single { it.id == purchase.id }.linked)
        stage("split")
        val other = api.load().categories.first { it.id != category.id }
        ui.onNodeWithTag("add").performClick()
        hit("cash-source-" + id)
        node("cash-note").performTextReplacement("Gabungan")
        node("cash-amount").performTextReplacement("4000")
        node("cash-category-search").performTextReplacement(category.name)
        hit("cash-category-" + category.id)
        hit("cash-split")
        node("cash-part-amount").performTextReplacement("1500")
        node("cash-part-query").performTextReplacement(other.name)
        hit("cash-part-" + other.id)
        confirm()
        val final = api.load()
        assertTrue(final.posted.single { it.note == "Gabungan" }.split)
        assertEquals(28500L, final.accounts.single { it.id == id }.balance)
        stage("linked-lifecycle")
        val refund = final.posted.single { it.note == "Pengembalian" }
        val split = final.posted.single { it.note == "Gabungan" }
        for ((entry, expected) in listOf(debit to 33500L, split to 37500L, refund to 31000L)) {
            stage(if (entry.pair != null) "trash-transfer" else if (entry.split) "trash-split" else "trash-refund")
            hit("cash-record-" + entry.id)
            node("cash-detail-" + entry.id).assertExists()
            hit("cash-move-" + entry.id)
            hit("cash-confirm")
            hit("cash-trash")
            node("cash-record-" + entry.id).assertExists()
            assertEquals(expected, api.load().accounts.sumOf { it.balance })
            hit("cash-record-" + entry.id)
            node("cash-detail-" + entry.id).assertExists()
            hit("cash-move-" + entry.id)
            hit("cash-confirm")
            node("cash-record-" + entry.id).assertExists()
            val checked = api.load()
            assertEquals(final.accounts.toSet(), checked.accounts.toSet())
            assertEquals(final.posted.toSet(), checked.posted.toSet())
            assertTrue(checked.trash.isEmpty())
        }
        stage("closing-balances")
        node("journal-total").assertTextEquals("Saldo akun aktif · Rp33.500")
        hit("journal-scope-" + wallet.id)
        ui.onNodeWithTag("cash-record-" + purchase.id).assertDoesNotExist()
        hit("journal-all")
        node("journal-find").performTextReplacement("Warung Uji")
        node("cash-record-" + purchase.id).assertExists()
        ui.onNodeWithTag("cash-record-" + debit.id).assertDoesNotExist()
        tab("Accounts")
        node("cash-balance").assertTextEquals("Rp33.500")
        hit("cash-account-" + id)
        node("cash-opening").assertTextEquals("Saldo awal · Rp45.000")
        node("cash-balance").assertTextEquals("Rp28.500")
        capture("connected-account")
        hit("cash-record-" + purchase.id)
        node("cash-edit-" + purchase.id).assertIsEnabled()
        node("cash-move-" + purchase.id).assertIsEnabled()
        hit("cash-record-" + purchase.id)
        node("cash-balance").assertTextEquals("Rp28.500")
        stage("period")
        node("filtered-net").assertTextEquals("4 mutasi · −Rp16.500")
        hit("period-toggle")
        hit("period-type")
        hit("period-type-pair")
        node("filtered-net").assertTextEquals("1 mutasi · −Rp5.000")
        node("cash-balance").assertTextEquals("Rp28.500")
        hit("period-clear")
        hit("cash-accounts")
        hit("cash-account-" + wallet.id)
        node("cash-balance").assertTextEquals("Rp5.000")
        stage("plans")
        tab("Journal")
        ui.onNodeWithTag("add").performClick()
        hit("cash-source-" + id)
        node("cash-note").performTextReplacement("Besok")
        node("cash-amount").performTextReplacement("7500")
        hit("entry-plan")
        hit("cash-cancel")
        hit("cash-keep")
        node("cash-note").assertTextEquals("Besok")
        node("entry-plan-date").performTextReplacement("2026-02-30")
        node("cash-category-search").performTextReplacement(category.name)
        hit("cash-category-" + category.id)
        node("cash-review").assertIsNotEnabled()
        node("entry-plan-date").performTextReplacement(java.time.LocalDate.now().plusDays(1).toString())
        hit("cash-review")
        hit("cash-back")
        assertTrue(api.load().plans.isEmpty())
        confirm()
        stage("read-plan")
        val reread = api.load()
        val planId = reread.plans.single { it.note == "Besok" && it.signed == -7500L }.id
        assertEquals(final.accounts.toSet(), reread.accounts.toSet())
        assertEquals(final.posted.toSet(), reread.posted.toSet())
        stage("display-plan")
        tab("Dashboard")
        hit("cash-refresh")
        hit("cash-plan-" + planId)
        node("plan-detail").assertTextEquals("Kas utama")
        stage("dashboard-scope")
        hit("home-settings")
        hit("home-scope")
        hit("home-scope-" + wallet.id)
        node("cash-balance").assertTextEquals("Rp5.000")
        ui.onNodeWithTag("cash-plan-" + planId).assertDoesNotExist()
        capture("dashboard-scope")
        ui.onNodeWithTag("plan-detail").assertDoesNotExist()
        hit("home-scope")
        hit("home-scope-" + id)
        node("cash-balance").assertTextEquals("Rp28.500")
        hit("home-flow")
        hit("home-plans")
        hit("home-recent")
        ui.onNodeWithTag("cash-flow-net").assertDoesNotExist()
        ui.onNodeWithTag("cash-plan-" + planId).assertDoesNotExist()
        ui.onNodeWithTag("history-scope").assertDoesNotExist()
        tab("Accounts")
        node("cash-balance").assertTextEquals("Rp33.500")
        tab("Dashboard")
        node("cash-balance").assertTextEquals("Rp28.500")
        ui.onNodeWithTag("cash-flow-net").assertDoesNotExist()
        if (ui.onAllNodesWithTag("home-scope").fetchSemanticsNodes().isEmpty()) hit("home-settings")
        hit("home-flow")
        hit("home-plans")
        hit("home-recent")
        hit("home-scope")
        hit("home-scope-")
        stage("flow-period")
        hit("flow-range")
        hit("flow-range-Three")
        node("flow-custom-next").assertIsNotEnabled()
        hit("flow-custom-back")
        node("cash-flow-net").assertTextEquals("Rp0")
        node("cash-balance").assertTextEquals("Rp33.500")
        node("cash-plan-" + planId).assertExists()
        hit("flow-custom-next")
        hit("flow-custom")
        node("flow-start").performTextReplacement("2026-02-30")
        node("flow-apply").assertIsNotEnabled()
        hit("flow-cancel")
        hit("flow-custom")
        node("flow-start").performTextReplacement("2020-02-29")
        node("flow-end").performTextReplacement("2020-02-29")
        hit("flow-apply")
        node("flow-dates").assertTextEquals("2020-02-29 – 2020-02-29")
        node("cash-flow-net").assertTextEquals("Rp0")
        capture("flow-period")
        hit("flow-reset")
        hit("home-settings")
        node("cash-flow-net").assertExists()
        node("history-scope").assertExists()
        hit("cash-plan-" + planId)
        node("plan-detail").assertTextEquals("Kas utama")
        val clock = java.time.LocalDateTime.now()
        ui.runOnIdle { model.refreshClock(clock.plusDays(2)) }
        ui.onNodeWithTag("cash-plan-" + planId).assertDoesNotExist()
        ui.onNodeWithTag("plan-detail").assertDoesNotExist()
        node("cash-balance").assertTextEquals("Rp33.500")
        ui.runOnIdle { model.refreshClock(clock) }
        node("cash-plan-" + planId).assertExists()
        ui.onNodeWithTag("plan-detail").assertDoesNotExist()
        tab("Accounts")
        hit("cash-account-" + id)
        node("account-forecast").assertTextEquals("Rp21.000")
        hit("account-plan-" + planId)
        node("cash-balance").assertTextEquals("Rp28.500")
        tab("Dashboard")
        assertTrue(api.load().plans.any { it.id == planId })
        ui.onNodeWithTag("cash-record-" + planId).assertDoesNotExist()
        node("cash-balance").assertTextEquals("Rp33.500")
    }

    private fun realLoginCycle(port: Int, stage: (String) -> Unit) {
        val address = "androidowner@example.test"
        val password = java.util.UUID.randomUUID().toString()
        val changed = java.util.UUID.randomUUID().toString()
        val channels = mutableListOf<LoopbackLogin>()
        ui.runOnIdle { model.installIsolatedAccess { LoopbackLogin(port).also { channels.add(it) } } }
        fun login(email: String, secret: String, register: Boolean) {
            node("access-email").performTextReplacement(email)
            if (register) hit("access-switch")
            node("access-password").performTextReplacement(secret)
            if (register) node("access-confirm").performTextReplacement(secret)
            hit("access-go")
        }
        fun opened() {
            ui.waitUntil(20_000) {
                ui.onAllNodesWithTag("book-devices").fetchSemanticsNodes().isNotEmpty() ||
                    requireNotNull(model.isolatedAccess.value).notice != null && model.isolatedAccess.value?.busy == false
            }
            check(model.isolatedAccess.value?.directory != null)
            ui.waitUntil(20_000) {
                val cash = model.isolatedAccess.value?.directory?.cash
                cash != null && !cash.busy && (cash.data != null || cash.error != null)
            }
            check(model.isolatedAccess.value?.directory?.cash?.data != null)
            ui.waitForIdle()
        }
        fun security() {
            opened()
            ui.onNodeWithTag("book-devices").assertIsEnabled().performClick()
            ui.waitForIdle()
        }
        stage("register")
        login(address, password, true)
        opened()
        val first = channels.last()
        ui.onNodeWithTag("Accounts").performClick()
        hit("cash-create")
        node("cash-name").performTextReplacement("Buku privat")
        node("cash-amount").performTextReplacement("45000")
        hit("cash-review")
        hit("cash-confirm")
        node("cash-balance").assertTextEquals("Rp45.000")
        val id = ServerCash(first).load().accounts.single { it.name == "Buku privat" }.id
        stage("sessions")
        val peer = LoopbackLogin(port)
        BookLogin(peer).enter(address, password, false)
        security()
        hit("device-methods")
        node("method-state").assertTextEquals("Kata sandi aktif")
        hit("device-refresh")
        security()
        node("device-count").assertTextEquals("Sesi aktif · 2")
        hit("device-revoke")
        hit("device-confirm")
        security()
        node("device-count").assertTextEquals("Sesi aktif · 1")
        assertEquals(ServerProblem.Expired, assertThrows(BookRequestFailure::class.java) {
            peer.exchange("GET", "/accounts", null)
        }.problem)
        peer.clear()
        hit("device-exit")
        node("access-notice-SignedOut").assertExists()
        stage("other-user")
        login("androidother@example.test", password, true)
        opened()
        val second = channels.last()
        stage("manual-account-matrix")
        val manualBook = ServerCash(second)
        val baseline = manualBook.load()
        assertEquals(11, manualKinds.size)
        val matrix = manualKinds.keys.mapIndexed { index, kind ->
            val opening = 100L + index
            val name = "Jenis " + (index + 1)
            manualBook.create(name, opening, kind).accounts.single { it.name == name }.also { account ->
                assertEquals(kind, account.kind)
                assertEquals(opening, account.balance)
            }
        }
        val reloaded = ServerCash(second).load()
        assertEquals((baseline.accounts + matrix).toSet(), reloaded.accounts.toSet())
        assertEquals(baseline.serverBalance(null) + 1155L.toBigInteger(), reloaded.serverBalance(null))
        assertTrue(matrix.all { reloaded.opening[it.id] == it.balance })
        assertEquals(baseline.posted, reloaded.posted)
        assertTrue(reloaded.posted.isEmpty())
        stage("multi-payment")
        val paymentCategory = ServerCatalog(second).save(ServerDirectory.Category, null, "Pembayaran gabungan")
            .single { it.name == "Pembayaran gabungan" }
        val paymentShop = ServerCatalog(second).save(ServerDirectory.Payee, null, "Kedai Gabungan")
            .single { it.name == "Kedai Gabungan" }
        val primary = matrix[0]
        val voucher = matrix[1]
        hit("cash-refresh")
        node("cash-balance").assertTextEquals("Rp1.155")
        capture("manual-matrix")
        ui.onNodeWithTag("add").performClick()
        hit("cash-source-" + primary.id)
        node("cash-note").performTextReplacement("Dua sumber")
        node("cash-amount").performTextReplacement("100")
        node("cash-payee-search").performTextReplacement(paymentShop.name)
        hit("cash-payee-" + paymentShop.id)
        node("cash-category-search").performTextReplacement(paymentCategory.name)
        hit("cash-category-" + paymentCategory.id)
        hit("second-source")
        hit("second-account")
        ui.onNodeWithTag("second-account-" + primary.id).assertDoesNotExist()
        hit("second-account-" + voucher.id)
        node("second-value").performTextReplacement("100")
        node("cash-review").assertIsNotEnabled()
        node("second-value").performTextReplacement("30")
        node("first-value").assertTextEquals("Bagian rekening pertama · Rp70")
        hit("cash-review")
        hit("cash-back")
        assertTrue(manualBook.load().posted.isEmpty())
        ui.activityRule.scenario.recreate()
        node("first-value").assertTextEquals("Bagian rekening pertama · Rp70")
        hit("cash-review")
        hit("save-command")
        val attempts = second.reviewedPosts
        second.loseReviewedReply = true
        hit("cash-confirm")
        node("cash-balance").assertTextEquals("Rp1.055")
        assertEquals(attempts + 1, second.reviewedPosts)
        val after = ServerCash(second).load()
        assertEquals(30L, after.accounts.single { it.id == primary.id }.balance)
        assertEquals(71L, after.accounts.single { it.id == voucher.id }.balance)
        assertEquals(reloaded.serverBalance(null) - 100L.toBigInteger(), after.serverBalance(null))
        assertEquals(listOf(-70L, -30L), after.posted.map { it.signed })
        assertEquals(2, after.posted.first().shares.size)
        assertTrue(after.posted.none { it.simple() })
        val twoPaymentRows = after.posted
        hit("cash-record-" + twoPaymentRows.first().id)
        node("receipt-amount").assertIsDisplayed()
        node("cash-detail-close").assertIsDisplayed()
        val detail = hasAnyAncestor(hasTestTag("cash-detail-" + twoPaymentRows.first().id))
        for (text in listOf("Total pembayaran", "Rp100", primary.name, "Rp70", voucher.name, "Rp30")) {
            ui.onAllNodes(detail and hasText(text)).onLast().assertIsDisplayed()
        }
        capture("two-source")
        hit("cash-detail-close")
        stage("combined-history")
        assertTrue(twoPaymentRows.all { it.payee == paymentShop.id })
        hit("book-directory-Payee")
        select(paymentShop)
        hit("server-history")
        node("payee-net").assertTextEquals("−Rp100")
        node("payee-count").assertTextEquals("Kedai Gabungan · 2 mutasi")
        node("history-payments").assert(hasText("Pembayaran gabungan · 1.", substring = true))
        hit("cash-record-" + twoPaymentRows.first().id)
        node("cash-detail-close").assertIsDisplayed()
        hit("history-account")
        hit("history-account-" + voucher.id)
        ui.onNodeWithTag("cash-detail-close").assertDoesNotExist()
        ui.onNodeWithTag("cash-record-" + twoPaymentRows.first().id).assertDoesNotExist()
        node("payee-net").assertTextEquals("−Rp30")
        node("cash-record-" + twoPaymentRows.last().id).assertIsDisplayed()
        capture("combined-history")
        hit("history-account")
        hit("history-account-" + primary.id)
        node("payee-net").assertTextEquals("−Rp70")
        hit("history-account")
        hit("history-account-")
        node("payee-net").assertTextEquals("−Rp100")
        hit("server-cancel")
        hit("directory-back")
        node("cash-balance").assertTextEquals("Rp1.055")
        assertEquals(attempts + 1, second.reviewedPosts)
        hit("home-settings")
        hit("home-order")
        hit("home-recent")
        hit("home-save")
        node("home-saved").assertIsNotEnabled()
        val otherLayout = listOf("plans", "flow")
        assertEquals(otherLayout, ServerHomeSettings(second).load().widgets())
        ui.onNodeWithTag("cash-record-" + twoPaymentRows.first().id).assertDoesNotExist()
        node("cash-balance").assertTextEquals("Rp1.055")
        hit("home-settings")
        stage("correct-both")
        ui.onNodeWithTag("Journal").assertIsEnabled().performClick()
        node("cash-refresh").assertIsEnabled()
        val original = twoPaymentRows.first()
        assertEquals(twoPaymentRows.last(), after.paymentPeer(original))
        hit("cash-record-" + original.id)
        hit("cash-edit-payment")
        node("cash-review").assertIsNotEnabled()
        node("cash-edit-second").performTextReplacement("0")
        node("cash-review").assertIsNotEnabled()
        node("cash-edit-second").performTextReplacement("45")
        node("cash-amount").performTextReplacement("60")
        hit("cash-review")
        node("payment-review-total").assert(hasText("Rp100 → Rp105", substring = true))
        hit("cash-back")
        assertEquals(twoPaymentRows, manualBook.load().posted)
        hit("cash-review")
        second.loseReviewedReply = true
        hit("cash-confirm")
        node("cash-refresh").assertIsEnabled()
        assertEquals(attempts + 2, second.reviewedPosts)
        val corrected = manualBook.load()
        assertEquals(listOf(-60L, -45L), corrected.posted.map { it.signed })
        assertEquals(twoPaymentRows.map { it.id }, corrected.posted.map { it.id })
        assertEquals(40L, corrected.accounts.single { it.id == primary.id }.balance)
        assertEquals(56L, corrected.accounts.single { it.id == voucher.id }.balance)
        assertEquals(reloaded.serverBalance(null) - 105L.toBigInteger(), corrected.serverBalance(null))
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            manualBook.correctPayment(after, original, -60, SecondSource(after.accounts.single { it.id == voucher.id }, 45), original.note)
        }.problem)
        assertEquals(corrected.posted, manualBook.load().posted)
        stage("other-user")
        assertTrue(ServerCash(second).load().accounts.none { it.id == id })
        try {
            val denied = JSONObject(second.exchange("GET", "/accounts/$id", null))
            assertTrue(denied.has("response") && denied.isNull("response"))
        } catch (denied: BookRequestFailure) {
            assertTrue(denied.problem in setOf(ServerProblem.Missing, ServerProblem.Forbidden))
        }
        security()
        hit("device-exit")
        node("access-notice-SignedOut").assertExists()
        stage("login")
        login(address, password, false)
        opened()
        node("cash-balance").assertTextEquals("Rp45.000")
        ui.activityRule.scenario.recreate()
        node("cash-balance").assertTextEquals("Rp45.000")
        val secondDevice = LoopbackLogin(port)
        val concurrent = BookLogin(secondDevice)
        concurrent.enter(address, password, false)
        withPeerLogout(concurrent::signOut) {
            connectedCashCycle(channels.last(), ServerCash(secondDevice), id, stage)
            stage("second-device-logout")
        }
        stage("foreign-payee")
        val current = ServerCatalog(channels.last()).list(ServerDirectory.Payee).single { it.name == "Warung Uji" }
        val stranger = LoopbackLogin(port)
        val guest = BookLogin(stranger)
        guest.enter("androidother@example.test", password, false)
        withPeerLogout(guest::signOut) {
            assertEquals(otherLayout, ServerHomeSettings(stranger).load().widgets())
            assertEquals(HomeDisplay(), ServerHomeSettings(channels.last()).load())
            val strangerCatalog = ServerCatalog(stranger)
            assertTrue(strangerCatalog.list(ServerDirectory.Payee).none { it.id == current.id })
            assertTrue(assertThrows(BookRequestFailure::class.java) {
                strangerCatalog.detail(ServerDirectory.Payee, current.id)
            }.problem in setOf(ServerProblem.Missing, ServerProblem.Forbidden))
            assertEquals(corrected.posted, ServerCash(stranger).load().posted)
            assertTrue(ServerCash(channels.last()).load().posted.none { it.note == "Dua sumber" })
            stage("guest-logout")
        }
        stage("password")
        security()
        hit("device-password")
        node("device-old").performTextReplacement(password)
        node("device-new").performTextReplacement(changed)
        node("device-again").performTextReplacement(changed)
        hit("device-change")
        node("access-notice-Changed").assertExists()
        login(address, password, false)
        node("access-notice-Failed").assertExists()
        login(address, changed, false)
        opened()
        node("cash-balance").assertTextEquals("Rp33.500")
        security()
        hit("device-exit")
        node("access-notice-SignedOut").assertExists()
        stage("session-expiry")
        login(address, changed, false)
        opened()
        val previous = requireNotNull(model.isolatedAccess.value?.directory)
        val remote = BookLogin(LoopbackLogin(port))
        remote.enter(address, changed, false)
        assertEquals(1, remote.revokeOthers())
        hit("cash-refresh")
        node("access-notice-Expired").assertExists()
        assertTrue(previous.expired)
        assertNull(previous.cash.data)
        assertNull(model.isolatedAccess.value?.directory)
        remote.signOut()
        stage("disposable-user")
        val disposable = "androiddelete@example.test"
        login(disposable, password, true)
        security()
        hit("device-delete")
        node("delete-confirm").assertIsNotEnabled()
        hit("device-back")
        security()
        hit("device-delete")
        node("delete-password").performTextReplacement(password)
        node("delete-ack").performTextReplacement("HAPUS")
        hit("delete-confirm")
        node("access-notice-Deleted").assertExists()
        login(disposable, password, false)
        node("access-notice-Failed").assertExists()
        login(address, changed, false)
        opened()
        node("cash-balance").assertTextEquals("Rp33.500")
        security()
        hit("device-exit")
        node("access-notice-SignedOut").assertExists()
    }

    @Test fun authenticatedCatalogRoundTrip() {
        assumeTrue("Only the isolated public lab runner starts disposable services",
            System.getenv("GITHUB_WORKFLOW") == "Lajur Motion Integration Preview" &&
            System.getenv("GITHUB_REPOSITORY") == "man612/Kasana" &&
            System.getenv("GITHUB_REF") == "refs/heads/lab/lajur-android-motion-integration-20261216")
        val root = File(requireNotNull(System.getenv("GITHUB_WORKSPACE")))
        val dir = Files.createTempDirectory(File(requireNotNull(System.getenv("RUNNER_TEMP"))).toPath(), "lajur-api-").toFile()
        val log = dir.resolve("private.log")
        val child = ProcessBuilder("bash", "apps/android/tools/isolated-api.sh", dir.path)
            .directory(root).redirectErrorStream(true).redirectOutput(log).start()
        fun awaitFile(name: String, seconds: Long): File {
            val out = dir.resolve(name)
            // The Android virtual clock can be paused while Docker starts.
            var polls = seconds * 5
            while (!out.isFile && polls-- > 0 && !child.waitFor(200, TimeUnit.MILLISECONDS)) Unit
            check(out.isFile)
            return out
        }
        var step = "start"
        try {
            ui.waitUntil(20_000) { model.state.value.firstRun }
            ui.runOnIdle { model.exploreSample() }
            ui.waitUntil(20_000) { model.state.value.ledger != null }
            val local = requireNotNull(model.state.value.ledger)
            // The 17 PostgreSQL suites must finish before the interactive fixture starts.
            // Bound bootstrap separately from the Android / API exchange and the job limit.
            val info = JSONObject(awaitFile("session", 900).readText())
            val reviewCount = dir.resolve("review-passed").readText().trim().toInt()
            check(reviewCount >= 196)
            val webErrors = dir.resolve("web-errors").readText().trim().toInt()
            println("LAJUR_LEGACY_WEB_TYPE_ERRORS $webErrors")
            val transport = Loopback(info)
            val second = Loopback(info, "second")
            step = "free-beta"
            transport.verifyBetaLimits { control = it }
            second.verifyBetaLimits { control = it }
            val api = ServerCatalog(transport)
            ui.runOnIdle { model.connectDirectory(transport) }
            val saved = ServerDirectory.entries.associateWith { kind ->
                step = "add-$kind"
                val first = "Android $kind A"
                open(kind)
                hit("server-add")
                node("server-name").performTextReplacement(first)
                if (kind != ServerDirectory.Payee) hit("metadata-color-1")
                hit("server-save")
                node("server-add").assertIsEnabled()
                val item = api.list(kind).single { it.name == first }
                if (kind != ServerDirectory.Payee) assertEquals("#38a183", item.color)
                select(item)
                step = "rename-$kind"
                val next = "Android $kind B"
                node("server-name").performTextReplacement(next)
                if (kind != ServerDirectory.Tag) {
                    val tag = api.list(ServerDirectory.Tag).single { it.name == "Android Tag B" }
                    hit("server-defaults")
                    node("server-find-tag").performTextReplacement(tag.name)
                    hit("server-default-" + tag.id)
                    if (kind == ServerDirectory.Payee) capture("payee-tags")
                }
                if (kind == ServerDirectory.Payee) {
                    ui.activityRule.scenario.recreate()
                    node("server-name").assertTextEquals(next)
                }
                hit("server-save")
                node("server-add").assertIsEnabled()
                hit("server-reload")
                node("server-add").assertIsEnabled()
                val renamed = api.list(kind).single { it.id == item.id }
                assertEquals(next, renamed.name)
                assertEquals(item.color, renamed.color)
                assertEquals(renamed, api.detail(kind, item.id))
                assertEquals(ServerProblem.Conflict,
                    assertThrows(BookRequestFailure::class.java) { api.save(kind, item, "Stale") }.problem)
                renamed
            }
            step = "account-switch"
            val other = ServerCatalog(second)
            val previous = requireNotNull(model.directorySession.value)
            ui.runOnIdle { model.connectDirectory(second) }
            assertTrue(previous.expired)
            for ((kind, ownerRow) in saved) {
                assertNull(previous[kind].rows)
                assertTrue(other.list(kind).none { it.id == ownerRow.id })
                open(kind)
                ui.onNodeWithTag("server-item-" + ownerRow.id).assertDoesNotExist()
            }
            ui.runOnIdle { model.connectDirectory(transport) }
            step = "read-database"
            dir.resolve("saved").createNewFile()
            awaitFile("checked", 30)
            for ((kind, item) in saved.entries.reversed()) {
                step = "remove-$kind"
                open(kind)
                select(item)
                hit("server-delete")
                hit("server-keep")
                assertEquals(item, api.detail(kind, item.id))
                hit("server-delete")
                hit("server-confirm")
                node("server-add").assertIsEnabled()
                assertTrue(api.list(kind).none { it.id == item.id })
            }
            step = "cash"
            cashCycle(transport) { name ->
                step = name
                dir.resolve(name).createNewFile()
                awaitFile("$name-verified", 30)
            }
            assertTrue(ServerCash(second).load().accounts.none { it.name == "Kas harian" })
            assertSame(local, model.state.value.ledger)
            ui.runOnIdle { model.connectDirectory(null) }
            step = "confirm-delete"
            dir.resolve("deleted").createNewFile()
            val port = awaitFile("auth-port", 120).readText().trim().toInt()
            step = "signup-capacity"
            val capacityCount = dir.resolve("capacity-passed").readText().trim().toInt()
            check(capacityCount >= 8)
            realLoginCycle(port) { step = it }
            dir.resolve("auth-finished").createNewFile()
            check(child.waitFor(60, TimeUnit.SECONDS) && child.exitValue() == 0)
            check(dir.resolve("stage").readText().trim() == "complete")
            val timing = dir.resolve("timing").readLines()
            val expectedPhases = listOf("public-identity", "documentation", "scope", "compose-boundaries",
                "dependencies", "source-lint", "source-types", "legacy-web-types", "postgres", "redis",
                "migrations", "reviewed-writes", "jest", "signup-capacity", "auth-bootstrap")
            check(timing.map { it.substringBefore(' ') } == expectedPhases)
            for ((i, name) in expectedPhases.withIndex()) {
                val seconds = timing[i].substringAfter(' ').toInt()
                check(seconds >= 0)
                println("LAJUR_PHASE $name $seconds")
            }
            println("LAJUR_BACKEND $reviewCount $capacityCount")
        } catch (failure: Throwable) {
            // Report only known error categories. Server logs can contain session credentials.
            val stage = dir.resolve("stage").takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.matches(Regex("[a-z-]{1,32}")) }
            val hints = listOf("Cannot find module", "ECONNREFUSED", "EACCES", "not found", "npm error",
                "TS2307", "SyntaxError", "ENOSPC", "timeout", "Invalid", "already in use", "does not exist",
                "TypeError", "Cannot find", "ENOENT", "TS5109", "TS2304", "TS2339", "TS2345",
                "TS2322", "TS18047", "not defined", "Connection refused", "ERR_REQUIRE_ESM", "ERR_REQUIRE_ASYNC_MODULE", "ERR_PACKAGE_PATH_NOT_EXPORTED", "ReferenceError", "ValidationError", "MigrationError", "No tests found", "password authentication failed")
            dir.resolve("timing").takeIf { it.isFile }?.readLines()?.filter {
                it.matches(Regex("[a-z-]{1,28} [0-9]{1,4}"))
            }?.forEach { println("LAJUR_PHASE " + it) }
            val logText = if (log.exists()) log.readText() else ""
            val failedSuites = Regex("""FAIL\s+[^\n]*?/([a-z0-9.-]+[.]e2e[.]ts)""")
                .findAll(logText).map { it.groupValues[1] }.distinct().take(10).toList()
            val modules = Regex("""/([a-zA-Z0-9_.-]{1,70}[.](?:ts|js|mjs|cjs):[0-9]{1,6})(?::[0-9]+)?[)]?$""")
            val frames = if (stage == "auth-bootstrap" || stage == "reviewed-writes" || stage == "migrations") logText.lineSequence()
                .filter { it.trimStart().startsWith("at ") && ("/node_modules/" in it || "/packages/" in it) }
                .mapNotNull { modules.find(it)?.groupValues?.get(1) }
                .distinct().take(10).toList() else emptyList()
            val checks = Regex("""(reviewed-command|patch-settings|trash|balance-adjustment|reviewed|categories|payees|tag-reminders|payee-stats|payment-legs|shared-account-writes[.]service|shared-resource-visibility[.]service|payee-default-location|payee-tags|category-tags|bulk-delete-payees|merge-lines-on-category-delete|transaction-tags)[.](e2e[.])?ts[:(][0-9]{1,5}|TS[0-9]{4,5}|ConflictError|NotFoundError|Sequelize[A-Za-z]{1,30}Error|Tests: [0-9]+ failed""")
                .findAll(logText).map { it.value }.distinct().take(44).toList()
            val diagnostics = if (stage == "source-types") logText.lineSequence()
                .filter { "error TS" in it }.joinToString("\n") else logText
            val sourceIssues = if (stage == "source-types" || stage == "source-lint")
                Regex("""[A-Za-z0-9_.-]{1,60}[.](?:ts|vue|mjs|js)[(:][0-9]{1,6}|TS[0-9]{4,5}|[0-9]+ errors?""")
                    .findAll(diagnostics).map { it.value }.distinct().take(32).toList() else emptyList()
            val problem = (failure as? BookRequestFailure)?.problem
            val line = failure.stackTrace.filter {
                it.fileName in setOf("IsolatedBookTest.kt", "ServerCash.kt", "ServerCatalog.kt", "ReviewedCommands.kt",
                    "HttpBookChannel.kt", "DirectoryServerPanel.kt", "ServerCashPanel.kt")
            }.take(6).map { it.fileName + "/" + it.lineNumber }
            val error = model.directorySession.value?.let { session ->
                ServerDirectory.entries.mapNotNull { session[it].problem }
            }
            val cashProblem = model.directorySession.value?.cash?.error ?: model.isolatedAccess.value?.directory?.cash?.error
            val access = model.isolatedAccess.value?.notice
            val cleanup = failure.suppressed.map { it.javaClass.simpleName }
            val reason = failure.cause?.javaClass?.simpleName
            fail("Step $step ${LoopbackLogin.lastStep} $access $control $error $cashProblem at $line / $stage $failedSuites $checks $frames $sourceIssues / ${failure.javaClass.simpleName} / $problem / cause=$reason cleanup=$cleanup alive=${child.isAlive} / ${hints.filter { it in logText }}")
        } finally {
            dir.resolve("abort").createNewFile()
            if (!child.waitFor(20, TimeUnit.SECONDS)) {
                child.destroy()
                if (!child.waitFor(15, TimeUnit.SECONDS)) child.destroyForcibly()
            }
            dir.deleteRecursively()
        }
    }
}
