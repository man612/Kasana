package id.lajur.lab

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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application = RenderBookApplication::class, sdk = [35], qualifiers = "in-rID-w390dp-h844dp-port-night-mdpi")
class IsolatedBookTest {
    @get:Rule val ui = createAndroidComposeRule<MainActivity>()
    private val model get() = ui.activity.model
    private var control = "start"
    private fun node(tag: String): SemanticsNodeInteraction {
        control = tag.substringBefore("item-").substringBefore("default-")
        ui.waitUntil(20_000) {
            ui.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() ||
                ui.onAllNodesWithTag("server-error").fetchSemanticsNodes().isNotEmpty()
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

    private class Loopback(session: JSONObject, account: String = "cookie") : BookTransport {
        private val port = session.getInt("port").also { require(it in 1024..65535) }
        private val cookie = session.getString(account)
        private val http = OkHttpClient.Builder()
            .proxy(Proxy.NO_PROXY)
            .connectTimeout(5, TimeUnit.SECONDS)
            .callTimeout(12, TimeUnit.SECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .retryOnConnectionFailure(false)
            .build()
        init { require(session.getString("prefix") == "/api/v1") }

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
            val info = JSONObject(awaitFile("session", 540).readText())
            val transport = Loopback(info)
            val second = Loopback(info, "second")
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
            assertSame(local, model.state.value.ledger)
            ui.runOnIdle { model.connectDirectory(null) }
            step = "confirm-delete"
            dir.resolve("deleted").createNewFile()
            check(child.waitFor(60, TimeUnit.SECONDS) && child.exitValue() == 0)
            check(dir.resolve("stage").readText().trim() == "complete")
        } catch (failure: Throwable) {
            // Report only known error categories. Server logs can contain session credentials.
            val stage = dir.resolve("stage").takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.matches(Regex("[a-z-]{1,32}")) }
            val hints = listOf("Cannot find module", "ECONNREFUSED", "EACCES", "not found", "npm error",
                "TS2307", "SyntaxError", "ENOSPC", "timeout", "Invalid", "already in use", "does not exist",
                "TypeError", "Cannot find", "ENOENT", "TS5109", "TS2304", "TS2339", "TS2345",
                "TS2322", "TS18047", "not defined", "Connection refused", "ValidationError", "MigrationError", "No tests found", "password authentication failed")
            val logText = if (log.exists()) log.readText() else ""
            val problem = (failure as? BookRequestFailure)?.problem
            val line = failure.stackTrace.firstOrNull { it.fileName == "IsolatedBookTest.kt" }?.lineNumber
            val error = model.directorySession.value?.let { session ->
                ServerDirectory.entries.mapNotNull { session[it].problem }
            }
            fail("Step $step $control $error at $line / $stage / ${failure.javaClass.simpleName} / $problem / ${hints.filter { it in logText }}")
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
