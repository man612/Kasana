package id.lajur.mobile

import kotlin.test.*

class BookSyncTest {
    private val sync = BookSync<Long>()
    private fun loaded(actor: String = "A", writable: Boolean = true): BookSync.Scope {
        val scope = sync.enter(actor, "cash", writable)
        assertNull(sync.visible(scope))
        assertTrue(sync.receive(sync.request(scope)!!, actor, "cash", 250000L))
        return scope
    }

    @Test fun signOutSwitchAndSameActorReentryRejectAnOldGeneration() {
        val a = loaded()
        val delayed = sync.request(a)!!
        sync.invalidate(a)
        assertNull(sync.visible(a))
        val b = sync.enter("B", "cash", true)
        assertFalse(sync.receive(delayed, "A", "cash", 12500L))
        assertNull(sync.visible(b))
        assertNull(sync.request(a))
        val again = loaded()
        sync.invalidate(a)
        assertFalse(sync.receive(delayed, "A", "cash", 0L))
        assertEquals(250000L, sync.visible(again))
    }

    @Test fun onlyLatestReadPublishesAndRevocationInvalidatesEvenNewerReads() {
        val a = loaded()
        val old = sync.request(a)!!
        val next = sync.request(a)!!
        assertTrue(sync.receive(next, "A", "cash", 900L))
        assertFalse(sync.receive(old, "A", "cash", 1L))
        assertEquals(900L, sync.visible(a))
        val denied = sync.request(a)!!
        val pending = sync.request(a)!!
        assertFalse(sync.receive(denied, "A", "cash", null))
        assertNull(sync.visible(a))
        assertFalse(sync.receive(pending, "A", "cash", 100L))
        assertNull(sync.submit(a, "expense"))
    }

    @Test fun mismatchedIdentityAndReadOnlyAccessNeverAuthorizeWrites() {
        val readOnly = loaded(writable = false)
        assertNull(sync.submit(readOnly, "entry"))
        for ((actor, account) in listOf("B" to "cash", "A" to "other")) {
            val a = loaded()
            assertFalse(sync.receive(sync.request(a)!!, actor, account, 1L))
            assertNull(sync.visible(a))
            assertNull(sync.submit(a, "expense"))
        }
    }

    @Test fun overlappingTapsStaleReadsAndDuplicateReceiptsAreIgnored() {
        val a = loaded()
        val old = sync.request(a)!!
        val first = sync.submit(a, "expense")!!
        assertNull(sync.submit(a, "expense"))
        assertNull(sync.submit(a, "other"))
        sync.finish(first, true)
        assertFalse(sync.receive(old, "A", "cash", 1L))
        assertNull(sync.visible(a))
        assertTrue(sync.receive(sync.request(a)!!, "A", "cash", 237500L))
        sync.finish(first, false)
        assertFalse(sync.needsReview(a))
        assertNull(sync.submit(a, "expense"))
        assertNotNull(sync.submit(a, "other"))
    }

    @Test fun unknownCommitOrLogoutInFlightNeverPermitsAutomaticResend() {
        for (expire in listOf(false, true)) {
            val owner = if (expire) "X" else "A"
            val a = loaded(owner)
            val write = sync.submit(a, "transfer")!!
            if (expire) sync.invalidate(a) else sync.finish(write, false)
            val b = loaded("B")
            sync.finish(write, true)
            assertEquals(250000L, sync.visible(b))
            assertFalse(sync.needsReview(b))
            val again = loaded(owner)
            assertTrue(sync.needsReview(again))
            assertNull(sync.submit(again, "transfer"))
            assertNull(sync.submit(again, "regenerated"))
        }
    }
}
