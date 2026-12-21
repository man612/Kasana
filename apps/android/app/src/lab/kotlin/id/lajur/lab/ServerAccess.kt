package id.lajur.lab

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONObject
import org.json.JSONArray

/** One fresh, memory-only session per attempt. The APK has no network transport. */
internal interface SessionChannel : BookTransport {
    fun clear()
}

// Memory only. A second sign-in must prove both the address and the same server identity.
internal class BookSetup(val owner: String, val address: String) {
    fun matches(input: String) = address == input.trim().lowercase()
}
internal class BookNotInitialized(val setup: BookSetup) : Exception()

internal class BookLogin(private val wire: SessionChannel) {
    private var registering = false
    private var owner: String? = null
    private var session: String? = null
    private var address: String? = null
    private fun read(path: String) = JSONObject(wire.exchange("GET", path, null))

    fun enter(email: String, password: String, register: Boolean) {
        require(owner == null && email.matches(Regex("[a-z0-9._-]{1,60}@example[.]test")) &&
            password.length in 8..128)
        if (register && !read("/auth/signups-open").getJSONObject("response").getBoolean("signupsOpen"))
            throw BookRequestFailure(ServerProblem.Forbidden)
        val body = JSONObject().put("email", email).put("password", password)
        if (register) body.put("name", email.substringBefore('@'))
        val path = if (register) "/auth/sign-up/email" else "/auth/sign-in/email"
        val user = JSONObject(wire.exchange("POST", path, body)).getJSONObject("user")
        check(user.getString("email") == email)
        owner = user.getString("id").also { check(it.isNotBlank()) }
        registering = register
        address = email
        verify()
    }

    // Reopening a partially initialized account must never reset the base of an existing book.
    fun prepareBook(approval: BookSetup? = null) {
        verify()
        fun base(): String? {
            val reply = read("/user/currencies/base")
            check(reply.has("response"))
            return if (reply.isNull("response")) null else reply.getJSONObject("response").getString("currencyCode")
        }
        val current = base()
        if (current == null) {
            val subject = BookSetup(requireNotNull(owner), requireNotNull(address))
            if (!registering && (approval == null || approval.owner != subject.owner ||
                    !approval.matches(subject.address))) throw BookNotInitialized(subject)
            wire.exchange("POST", "/user/currencies/base", JSONObject().put("currencyCode", "IDR"))
            check(base() == "IDR")
        } else check(current == "IDR")
    }

    fun methods(): LoginOptions {
        verify()
        val enabled = read("/auth/features").getJSONObject("response")
        val linked = JSONArray(wire.exchange("GET", "/auth/list-accounts", null))
        val providers = List(linked.length()) { linked.getJSONObject(it).getString("providerId") }.toSet()
        val external = enabled.getJSONArray("socialProviders").length() > 0 || !enabled.isNull("oidc")
        return LoginOptions("credential" in providers, providers.size, enabled.getBoolean("emailEnabled"), external)
    }

    fun removeWithProof(password: String, fresh: SessionChannel) {
        val proof = BookLogin(fresh)
        try {
            verify()
            proof.enter(requireNotNull(address), password, false)
            check(proof.owner != null && proof.owner == owner)
            verify()
            wire.exchange("DELETE", "/user/delete", null)
            val state = wire.exchange("GET", "/auth/get-session?disableCookieCache=true", null)
            check(state.trim() == "null" || state.isBlank())
        } finally {
            if (proof.owner != null) runCatching { proof.signOut() }
            proof.clear()
        }
    }

    private fun verify() {
        val text = wire.exchange("GET", "/auth/get-session?disableCookieCache=true", null)
        if (text.isBlank() || text.trim() == "null") throw BookRequestFailure(ServerProblem.Expired)
        val reply = JSONObject(text)
        val current = reply.getJSONObject("session")
        val id = current.getString("id")
        if (owner == null || reply.getJSONObject("user").getString("id") != owner ||
            current.getString("userId") != owner || id.isBlank() || (session != null && session != id))
            throw BookRequestFailure(ServerProblem.Expired)
        session = id
    }

    fun devices(): Int {
        verify()
        val all = JSONObject(wire.exchange("GET", "/user/sessions", null)).getJSONArray("response")
        val ids = List(all.length()) {
            val device = all.getJSONObject(it)
            check(device.getString("userId") == owner)
            device.getString("id").also { id -> check(id.isNotBlank()) }
        }
        check(ids.distinct().size == ids.size && session in ids)
        return ids.size
    }

    fun revokeOthers(): Int {
        verify()
        wire.exchange("POST", "/auth/revoke-other-sessions", JSONObject())
        return devices().also { check(it == 1) }
    }

    fun changePassword(current: String, next: String) {
        require(current.length in 8..128 && next.length in 8..128 && current != next)
        verify()
        wire.exchange("POST", "/auth/change-password", JSONObject().put("currentPassword", current)
            .put("newPassword", next).put("revokeOtherSessions", true))
    }

    fun signOut() {
        try {
            val response = wire.exchange("POST", "/auth/sign-out", JSONObject())
            check(JSONObject(response).getBoolean("success"))
        } finally { clear() }
    }

    fun clear() {
        registering = false
        owner = null
        address = null
        session = null
        wire.clear()
    }
}

internal data class LoginOptions(val password: Boolean, val count: Int, val email: Boolean, val external: Boolean)

internal enum class AccessNotice { Initialize, Failed, Expired, SignedOut, Unknown, Changed, Deleted, Closed }

/** Never share an authenticated client, editor or pending write across identities. */
internal class ServerAccess(private val create: () -> SessionChannel, parent: CoroutineScope) {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    private var login: BookLogin? = null
    private var pending: BookSetup? = null
    val setupAddress get() = pending?.address.orEmpty()
    fun canInitialize(address: String) = notice == AccessNotice.Initialize && pending?.matches(address) == true
    var directory by mutableStateOf<DirectorySession?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var devices by mutableIntStateOf(0)
        private set
    var notice by mutableStateOf<AccessNotice?>(null)
        private set

    private fun clear() {
        pending = null
        directory?.close()
        directory = null
        login?.clear()
        login = null
        devices = 0
    }
    fun close() {
        scope.cancel()
        clear()
    }
    fun expired() {
        if (directory?.expired == true) {
            clear()
            notice = AccessNotice.Expired
        }
    }

    suspend fun methods(): LoginOptions? {
        val current = login ?: return null
        return try {
            val options = withContext(Dispatchers.IO) { current.methods() }
            options.takeIf { current === login }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            if (current === login && (e as? BookRequestFailure)?.problem == ServerProblem.Expired) {
                clear()
                notice = AccessNotice.Expired
            }
            null
        }
    }

    fun enter(address: String, password: String, register: Boolean, initialize: Boolean = false) {
        if (busy || directory != null || !scope.isActive) return
        val approval = pending?.takeIf { initialize && !register && canInitialize(address) }
        pending = null
        notice = null
        val wire = try { create() } catch (_: Exception) {
            notice = AccessNotice.Failed
            return
        }
        busy = true
        val candidate = BookLogin(wire)
        scope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    candidate.enter(address.trim().lowercase(), password, register)
                    try {
                        candidate.prepareBook(approval)
                        candidate.devices()
                    } catch (failure: Exception) {
                        runCatching { candidate.signOut() }
                        throw failure
                    }
                }
                ensureActive()
                login = candidate
                devices = count
                directory = DirectorySession(wire, scope)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                notice = when {
                    e is BookNotInitialized -> {
                        pending = e.setup
                        AccessNotice.Initialize
                    }
                    register && (e as? BookRequestFailure)?.problem == ServerProblem.Forbidden -> AccessNotice.Closed
                    register -> AccessNotice.Unknown
                    else -> AccessNotice.Failed
                }
            } finally {
                if (login !== candidate) candidate.clear()
                busy = false
            }
        }
    }

    fun refresh(revoke: Boolean = false) {
        val current = login ?: return
        if (busy || !scope.isActive) return
        busy = true
        notice = null
        scope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    if (revoke) current.revokeOthers() else current.devices()
                }
                ensureActive()
                if (login === current) devices = count
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (e: Exception) {
                if (login === current) {
                    clear()
                    notice = if ((e as? BookRequestFailure)?.problem == ServerProblem.Expired)
                        AccessNotice.Expired else AccessNotice.Unknown
                }
            } finally { busy = false }
        }
    }

    fun deleteTestAccount(confirmation: String, password: String) {
        if (confirmation != "HAPUS" || password.length !in 8..128) return
        finish(AccessNotice.Deleted) { it.removeWithProof(password, create()) }
    }

    fun exit(change: Pair<String, String>? = null) {
        finish(if (change == null) AccessNotice.SignedOut else AccessNotice.Changed) { current ->
            try { change?.let { current.changePassword(it.first, it.second) } }
            finally { current.signOut() }
        }
    }

    private fun finish(success: AccessNotice, operation: (BookLogin) -> Unit) {
        val current = login ?: return
        if (busy || !scope.isActive) return
        busy = true
        directory?.close()
        directory = null
        devices = 0
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    try { operation(current) }
                    catch (failure: Exception) {
                        if (success == AccessNotice.Deleted) runCatching { current.signOut() }
                        throw failure
                    }
                }
                notice = success
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                notice = AccessNotice.Unknown
            } finally {
                clear()
                busy = false
            }
        }
    }
}
