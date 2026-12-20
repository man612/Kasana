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
        assertThrows(Exception::class.java) { login.prepareBook(false) }
        assertEquals(0, wire.initialized)
        wire.lostReply = true
        assertThrows(IOException::class.java) { login.prepareBook(true) }
        login.prepareBook(true)
        assertEquals(1, wire.initialized)
        assertEquals("IDR", wire.base)
    }

    @Test fun existingForeignBaseCannotBeOverwrittenByOnboarding() {
        val wire = Wire(base = "USD")
        assertThrows(IllegalStateException::class.java) { signed(wire).prepareBook(true) }
        assertEquals(0, wire.initialized)
        assertEquals("USD", wire.base)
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
