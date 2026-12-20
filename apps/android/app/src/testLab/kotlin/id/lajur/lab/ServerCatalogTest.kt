package id.lajur.lab

import kotlinx.coroutines.*
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class ServerCatalogTest {
    private val tag = ServerDirectory.Tag
    private val payee = ServerDirectory.Payee
    private val category = ServerDirectory.Category
    private val item = ServerItem("p1", "Toko")
    private val record = """{"response":{"id":"p1","name":"Toko"}}"""
    private val rows = """{"response":[{"id":"p1","name":"Toko"}]}"""

    @Test fun uncertainWriteIsNeverRepeatedOrPresentedAsARejection() {
        for (acknowledged in listOf(true, false)) {
            val methods = mutableListOf<String>()
            val api = ServerCatalog { method, _, _ ->
                methods.add(method)
                if (method == "GET") throw httpFailure(403)
                if (!acknowledged) throw IOException("interrupted")
                record
            }
            val result = assertThrows(BookRequestFailure::class.java) { api.save(payee, null, "Toko") }
            assertEquals(ServerProblem.Unconfirmed, result.problem)
            assertEquals(if (acknowledged) listOf("POST", "GET") else listOf("POST"), methods)
        }
    }

    @Test fun badIdsAndLockedCategoriesNeverReachTheWire() {
        val api = ServerCatalog { _, _, _ -> error("Unexpected HTTP") }
        assertThrows(IllegalArgumentException::class.java) { api.detail(payee, "../x") }
        assertEquals(ServerProblem.Forbidden, assertThrows(BookRequestFailure::class.java) {
            api.remove(category, item.copy(locked = true))
        }.problem)
        assertEquals(ServerProblem.Invalid, assertThrows(BookRequestFailure::class.java) {
            api.save(tag, null, "a".repeat(101))
        }.problem)
    }

    @Test fun categoryReadUsesCollectionAndDoesNotUpdateAChangedRow() {
        val api = ServerCatalog { method, path, _ ->
            assertEquals("GET", method)
            assertEquals("/categories", path)
            """{"response":[{"id":"p1","name":"Baru","type":"custom","color":"#00BAF0"}]}"""
        }
        assertEquals(ServerItem("p1", "Baru", "#00baf0"), api.detail(category, "p1"))
        assertEquals(ServerProblem.Conflict, assertThrows(BookRequestFailure::class.java) {
            api.save(category, item, "Perubahan")
        }.problem)
    }

    @Test fun rejectsDuplicateAndMismatchedIdentities() {
        val api = ServerCatalog { _, path, _ ->
            if (path == "/payees") """{"response":[{"id":"p1","name":"A"},{"id":"p1","name":"B"}]}"""
            else record
        }
        assertThrows(IllegalStateException::class.java) { api.list(payee) }
        assertThrows(IllegalStateException::class.java) { api.detail(payee, "p2") }
    }

    private suspend fun DirectorySession.DirectoryEditor.settle() {
        withTimeout(5_000) { while (busy) delay(10) }
    }

    @Test fun secondTapCannotDuplicateAndOnlyAnExplicitReadRecovers() = runBlocking {
        var posts = 0
        var reads = 0
        val session = DirectorySession(BookTransport { method, _, _ ->
            if (method == "POST") {
                posts++
                throw IOException("lost acknowledgement")
            }
            if (++reads == 1) """{"response":[]}""" else rows
        }, this)
        try {
            val editor = session[payee]
            editor.refresh()
            editor.settle()
            editor.edit(null)
            editor.rename("Toko")
            editor.save()
            editor.save()
            editor.settle()
            assertEquals(ServerProblem.Unconfirmed, editor.problem)
            editor.save()
            assertEquals(1, posts)
            assertEquals(1, reads)
            editor.refresh()
            editor.settle()
            assertEquals(listOf(item), editor.rows)
            assertFalse(editor.editing)
            assertEquals(1, posts)
        } finally { session.close() }
    }

    @Test fun expiredSessionClearsAllDirectoriesAndDrafts() = runBlocking {
        val session = DirectorySession(BookTransport { _, path, _ ->
            if (path == "/tags") throw httpFailure(401)
            rows
        }, this)
        try {
            val editor = session[payee]
            editor.refresh()
            editor.settle()
            editor.edit(item)
            editor.rename("Baru")
            session[tag].refresh()
            session[tag].settle()
            assertTrue(session.expired)
            assertNull(editor.rows)
            assertEquals("", editor.name)
            assertFalse(editor.canSubmit)
        } finally { session.close() }
    }

    @Test fun switchingBookDiscardsLateResponse() = runBlocking {
        val started = CompletableDeferred<Unit>()
        val release = CountDownLatch(1)
        val session = DirectorySession(BookTransport { _, _, _ ->
            started.complete(Unit)
            check(release.await(5, TimeUnit.SECONDS))
            rows
        }, this)
        val editor = session[payee]
        try {
            editor.refresh()
            withTimeout(5_000) { started.await() }
        } finally {
            session.close()
            release.countDown()
        }
        coroutineContext[Job]!!.children.toList().joinAll()
        assertNull(editor.rows)
        assertFalse(editor.busy)
    }
}
