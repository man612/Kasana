package id.lajur.lab

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONObject

/** One fresh, memory-only session per attempt. The APK has no network transport. */
internal interface SessionChannel : BookTransport {
    fun clear()
}

internal class BookLogin(private val wire: SessionChannel) {
    private var owner: String? = null
    private var session: String? = null

    fun enter(email: String, password: String, register: Boolean) {
        require(owner == null && email.matches(Regex("[a-z0-9._-]{1,60}@example[.]test")) &&
            password.length in 8..128)
        val body = JSONObject().put("email", email).put("password", password)
        if (register) body.put("name", email.substringBefore('@'))
        val path = if (register) "/auth/sign-up/email" else "/auth/sign-in/email"
        val user = JSONObject(wire.exchange("POST", path, body)).getJSONObject("user")
        check(user.getString("email") == email)
        owner = user.getString("id").also { check(it.isNotBlank()) }
        verify()
        if (register) wire.exchange("POST", "/user/currencies/base", JSONObject().put("currencyCode", "IDR"))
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
            device.getString("id")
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
        owner = null
        session = null
        wire.clear()
    }
}

internal enum class AccessNotice { Failed, Expired, SignedOut, Unknown, Changed }

/** Never share an authenticated client, editor or pending write across identities. */
internal class ServerAccess(private val create: () -> SessionChannel, parent: CoroutineScope) {
    private val scope = CoroutineScope(parent.coroutineContext + SupervisorJob(parent.coroutineContext[Job]))
    private var login: BookLogin? = null
    var directory by mutableStateOf<DirectorySession?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var devices by mutableIntStateOf(0)
        private set
    var notice by mutableStateOf<AccessNotice?>(null)
        private set

    private fun clear() {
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

    fun enter(address: String, password: String, register: Boolean) {
        if (busy || directory != null || !scope.isActive) return
        busy = true
        notice = null
        val wire = create()
        val candidate = BookLogin(wire)
        scope.launch {
            try {
                val count = withContext(Dispatchers.IO) {
                    candidate.enter(address.trim().lowercase(), password, register)
                    candidate.devices()
                }
                ensureActive()
                login = candidate
                devices = count
                directory = DirectorySession(wire, scope)
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (_: Exception) {
                notice = if (register) AccessNotice.Unknown else AccessNotice.Failed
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

    fun exit(change: Pair<String, String>? = null) {
        val current = login ?: return
        if (busy || !scope.isActive) return
        busy = true
        directory?.close()
        directory = null
        devices = 0
        scope.launch {
            try {
                withContext(Dispatchers.IO) {
                    try { change?.let { current.changePassword(it.first, it.second) } }
                    finally { current.signOut() }
                }
                notice = if (change == null) AccessNotice.SignedOut else AccessNotice.Changed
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
