package id.lajur.lab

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

class IsolatedBookTest {
    private class Loopback(session: JSONObject) : BookTransport {
        private val port = session.getInt("port").also { require(it in 1024..65535) }
        private val cookie = session.getString("cookie")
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
            val stop = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds)
            while (!out.isFile && child.isAlive && System.nanoTime() < stop) Thread.sleep(150)
            check(out.isFile)
            return out
        }
        var step = "start"
        try {
            val api = ServerCatalog(Loopback(JSONObject(awaitFile("session", 540).readText())))
            val saved = ServerDirectory.entries.associateWith { kind ->
                step = "add-$kind"
                val first = "Android $kind A"
                val item = api.save(kind, null, first).single { it.name == first }
                step = "rename-$kind"
                val renamed = api.save(kind, item, "Android $kind B").single { it.id == item.id }
                assertEquals(renamed, api.detail(kind, item.id))
                assertEquals(ServerProblem.Conflict,
                    assertThrows(BookRequestFailure::class.java) { api.save(kind, item, "Stale") }.problem)
                renamed
            }
            step = "read-database"
            dir.resolve("saved").createNewFile()
            awaitFile("checked", 30)
            for ((kind, item) in saved) {
                step = "remove-$kind"
                assertFalse(api.remove(kind, item).contains(item))
            }
            step = "confirm-delete"
            dir.resolve("deleted").createNewFile()
            check(child.waitFor(60, TimeUnit.SECONDS) && child.exitValue() == 0)
            check(dir.resolve("stage").readText().trim() == "complete")
        } catch (failure: Exception) {
            // Report only known error categories. Server logs can contain session credentials.
            val stage = dir.resolve("stage").takeIf { it.exists() }?.readText()?.trim()?.takeIf { it.matches(Regex("[a-z-]{1,32}")) }
            val hints = listOf("Cannot find module", "ECONNREFUSED", "EACCES", "not found", "npm error",
                "TS2307", "SyntaxError", "ENOSPC", "timeout", "Invalid", "already in use", "does not exist",
                "TypeError", "Cannot find", "ENOENT", "TS5109", "TS2304", "TS2339", "TS2345",
                "TS2322", "TS18047", "not defined", "Connection refused", "ValidationError", "MigrationError", "No tests found", "password authentication failed")
            val logText = if (log.exists()) log.readText() else ""
            val problem = (failure as? BookRequestFailure)?.problem
            fail("Step $step / $stage / ${failure.javaClass.simpleName} / $problem / ${hints.filter { it in logText }}")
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
