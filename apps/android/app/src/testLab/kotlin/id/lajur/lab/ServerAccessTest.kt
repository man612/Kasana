package id.lajur.lab

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.IOException

class ServerAccessTest {
    private class Wire(val user: String = "owner", var base: String? = "IDR") : SessionChannel {
        var cleared = false
        var closed = false
        var lostReply = false
        var initialized = 0
        var deleted = 0
        var registrations = 0
        var devices = """[{"id":"active","userId":"owner"}]"""
        var revocations = 0
        var changes = 0
        override fun clear() { cleared = true }
        override fun exchange(method: String, path: String, body: JSONObject?): String {
            check(!cleared)
            return when (path) {
                "/auth/signups-open" -> """{"response":{"signupsOpen":${!closed}}}"""
                "/auth/sign-in/email", "/auth/sign-up/email" -> {
                    if (path.endsWith("up/email")) registrations++
                    """{"user":{"id":"$user","email":"test@example.test"}}"""
                }
                "/auth/get-session?disableCookieCache=true" -> if (deleted != 0) "null" else
                    """{"user":{"id":"$user"},"session":{"userId":"$user","id":"active"}}"""
                "/user/currencies/base" -> if (method == "POST") {
                    check(base == null)
                    base = requireNotNull(body).getString("currencyCode")
                    initialized++
                    if (lostReply) throw IOException("lost")
                    "{}"
                } else if (base == null) """{"response":null}""" else """{"response":{"currencyCode":"$base"}}"""
                "/user/sessions" -> """{"response":$devices}"""
                "/auth/revoke-other-sessions" -> {
                    check(method == "POST")
                    revocations++
                    "{}"
                }
                "/auth/change-password" -> {
                    check(method == "POST" && requireNotNull(body).getBoolean("revokeOtherSessions"))
                    changes++
                    "{}"
                }
                "/auth/features" -> """{"response":{"emailEnabled":false,"socialProviders":[],"oidc":null}}"""
                "/auth/list-accounts" -> """[{"providerId":"credential"}]"""
                "/auth/sign-out" -> """{"success":true}"""
                "/user/delete" -> {
                    check(method == "DELETE")
                    deleted++
                    "{}"
                }
                else -> error("unexpected endpoint")
            }
        }
    }

    private fun signed(wire: Wire) = BookLogin(wire).also { it.enter("test@example.test", "sample-only", false) }

    @Test fun stagingRoutesStayUnderAnExactHttpsOriginAndClosedClientsCannotSend() {
        for (invalid in listOf("http://a.example.test", "https://a.example.test/path",
            "https://user@a.example.test", "https://a.example.test:443", "https://127.0.0.1",
            "https://a.example.test?next=other", "https://a.example.test#fragment")) {
            assertThrows(IllegalArgumentException::class.java) { BookOrigin.staging(invalid) }
        }
        val target = BookOrigin.staging("https://a.example.test")
        assertEquals("https://a.example.test/api/v1/transactions?limit=100&offset=20",
            target.resolve("/transactions?limit=100&offset=20").toString())
        for (invalid in listOf("//other.example.test", "/../accounts", "/%2e%2e/accounts",
            "/transactions?limit=1&limit=3", "/user/delete?next=true", "/transactions?from=2026-12-20",
            "/transactions?offset=-1", "/transactions?limit=1001", "/transactions?to=2026-12-20T00%3A00%3A00Z%26limit=2",
            "/admin", "/accounts#fragment", "/auth//sign-out", "https://other.example.test/")) {
            assertThrows(IllegalArgumentException::class.java) { target.resolve(invalid) }
        }
        val date = "2026-12-20T12:34:56.000Z"
        val period = target.resolve("/transactions?from=" + date + "&to=" + date.replace(":", "%3A"))
        assertEquals(date, period.queryParameter("from"))
        assertEquals(date, period.queryParameter("to"))
        val channel = HttpBookChannel(target)
        channel.clear()
        assertEquals(ServerProblem.Expired, assertThrows(BookRequestFailure::class.java) {
            channel.exchange("GET", "/accounts", null)
        }.problem)
    }

    @Test fun closingBetweenCreationAndDispatchCancelsThePendingWrite() {
        lateinit var channel: HttpBookChannel
        val events = mutableListOf<String>()
        channel = HttpBookChannel(BookOrigin.fixture(3031)) { _, _, phase ->
            events.add(phase)
            if (phase == "start") channel.clear()
        }
        assertEquals(ServerProblem.Expired, assertThrows(BookRequestFailure::class.java) {
            channel.exchange("POST", "/transactions", JSONObject())
        }.problem)
        assertEquals(listOf("start"), events)
    }

    @Test fun signupsClosedStopsBeforeWritingCredentials() {
        val wire = Wire().apply { closed = true }
        val e = assertThrows(BookRequestFailure::class.java) {
            BookLogin(wire).enter("test@example.test", "sample-only", true)
        }
        assertEquals(ServerProblem.Forbidden, e.problem)
        assertEquals(0, wire.registrations)
    }

    @Test fun accountInitializationRequiresConsentAndSurvivesLostAcknowledgement() {
        val wire = Wire(base = null)
        val login = signed(wire)
        val approval = assertThrows(BookNotInitialized::class.java) { login.prepareBook() }.setup
        assertEquals(0, wire.initialized)
        wire.lostReply = true
        assertThrows(IOException::class.java) { login.prepareBook(approval) }
        login.prepareBook(approval)
        assertEquals(1, wire.initialized)
        assertEquals("IDR", wire.base)
    }

    @Test fun initializationCannotCrossAccountsOrRecycledAddresses() {
        val approval = assertThrows(BookNotInitialized::class.java) {
            signed(Wire(base = null)).prepareBook()
        }.setup
        assertTrue(approval.matches(" TEST@example.test "))
        assertFalse(approval.matches("another@example.test"))
        val recycled = Wire("new-owner", base = null)
        val changed = Wire(base = null)
        assertThrows(BookNotInitialized::class.java) { signed(recycled).prepareBook(approval) }
        assertThrows(BookNotInitialized::class.java) {
            signed(changed).prepareBook(BookSetup("owner", "another@example.test"))
        }
        assertEquals(0, recycled.initialized + changed.initialized)
        signed(changed).prepareBook(approval)
        assertEquals(1, changed.initialized)
    }

    @Test fun failedTransportCreationLeavesSignInAvailable() {
        val parent = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Unconfined)
        var attempts = 0
        val access = ServerAccess({ attempts++; throw IOException() }, parent)
        try {
            repeat(2) {
                access.enter("test@example.test", "sample-only", false)
                assertFalse(access.busy)
                assertEquals(AccessNotice.Failed, access.notice)
                assertNull(access.directory)
            }
            assertEquals(2, attempts)
        } finally { access.close() }
    }

    @Test fun existingForeignBaseCannotBeOverwrittenByOnboarding() {
        val wire = Wire(base = "USD")
        assertThrows(IllegalStateException::class.java) { signed(wire).prepareBook(BookSetup("owner", "test@example.test")) }
        assertEquals(0, wire.initialized)
        assertEquals("USD", wire.base)
    }

    @Test fun sessionReadbackRequiresOnlyTheCurrentOwnerAndUniqueDevices() {
        val wire = Wire()
        val login = signed(wire)
        val own = """{"id":"active","userId":"owner"}"""
        for (extra in listOf(own, """{"id":"x","userId":"foreign"}""", """{"id":"","userId":"owner"}""")) {
            wire.devices = "[$own,$extra]"
            assertThrows(IllegalStateException::class.java) { login.devices() }
        }
        wire.devices = """[$own,{"id":"other","userId":"owner"}]"""
        assertEquals(2, login.devices())
        assertThrows(IllegalStateException::class.java) { login.revokeOthers() }
        wire.devices = "[$own]"
        assertEquals(1, login.devices())
        assertEquals(1, wire.revocations)
    }

    @Test fun passwordChangeRechecksSessionAndRequestsRevocation() {
        val wire = Wire()
        val login = signed(wire)
        assertThrows(IllegalArgumentException::class.java) { login.changePassword("same-test", "same-test") }
        login.changePassword("old-test", "new-test")
        wire.deleted++
        assertThrows(BookRequestFailure::class.java) { login.changePassword("old-test", "new-test") }
        assertEquals(1, wire.changes)
    }

    @Test fun loginMethodsReflectServerCapabilities() {
        assertEquals(LoginOptions(true, 1, false, false), signed(Wire()).methods())
    }

    @Test fun deletionProofMustMatchCurrentOwnerAndMustBeDisposed() {
        val owner = Wire()
        val other = Wire("other")
        assertThrows(IllegalStateException::class.java) { signed(owner).removeWithProof("sample-only", other) }
        assertTrue(other.cleared)
        assertEquals(0, owner.deleted)
        assertEquals(0, other.deleted)
    }
}
