package id.lajur.lab

import androidx.compose.runtime.*
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

/** Only widget names cross this boundary. Never send an account, date filter or snapshot. */
internal class ServerHomeSettings(private val transport: BookTransport) {
    private val path = "/user/settings"
    fun load(): HomeDisplay {
        val settings = JSONObject(transport.exchange("GET", path, null)).getJSONObject("response")
        if (!settings.has("dashboard")) return HomeDisplay()
        val dashboard = settings.getJSONObject("dashboard")
        if (!dashboard.has("mobileWidgets")) return HomeDisplay()
        val array = dashboard.getJSONArray("mobileWidgets")
        check(array.length() <= 3)
        val items = List(array.length()) { array.get(it) as String }
        return HomeDisplay(flow = "flow" in items, plans = "plans" in items, recent = "recent" in items,
            plansFirst = items.firstOrNull() == "plans").also { check(it.widgets() == items) }
    }

    fun save(display: HomeDisplay, expected: List<String>): HomeDisplay {
        val widgets = display.widgets()
        val latest = load()
        if (latest.widgets() == widgets) return latest
        if (latest.widgets() != expected) throw BookRequestFailure(ServerProblem.Conflict)
        val patch = JSONObject().put("dashboard", JSONObject().put("mobileWidgets", JSONArray(widgets)))
            .put("mobileReview", JSONObject().put("widgets", JSONArray(expected)))
        try {
            transport.exchange("PATCH", path, patch)
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: java.io.IOException) {
            if (failure is BookRequestFailure && failure.problem !in
                setOf(ServerProblem.Unavailable, ServerProblem.Unconfirmed)) throw failure
            // A lost acknowledgement is reconciled by one read, never by repeating the write.
        }
        return load().also { check(it.widgets() == widgets) }
    }
}

internal class HomeSettings(transport: BookTransport, private val scope: CoroutineScope, private val expire: () -> Unit) {
    private val server = ServerHomeSettings(transport)
    private var closed = false
    private var started = false
    var confirmed by mutableStateOf<List<String>?>(null)
        private set
    var failed by mutableStateOf(false)
        private set
    var pending by mutableStateOf(false)
        private set

    fun close() {
        closed = true
        confirmed = null
    }

    suspend fun initial(set: (HomeDisplay) -> Unit) {
        if (closed || started) return
        started = true
        try {
            val saved = withContext(Dispatchers.IO) { server.load() }
            if (!closed) {
                confirmed = saved.widgets()
                set(saved)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            if (failure is BookRequestFailure && failure.problem == ServerProblem.Expired) throw failure
            failed = true
        }
    }

    fun sync(display: HomeDisplay, set: (HomeDisplay) -> Unit) {
        if (pending || closed || !scope.isActive) return
        val previous = confirmed.takeUnless { failed }
        pending = true
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    if (previous == null) server.load() else server.save(display, previous)
                }
                ensureActive()
                if (!closed) {
                    confirmed = result.widgets()
                    failed = false
                    if (previous == null) set(result.copy(account = display.account, period = display.period))
                }
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                if (!closed && isActive) {
                    failed = true
                    if (failure is BookRequestFailure && failure.problem == ServerProblem.Expired) expire()
                }
            } finally { pending = false }
        }
    }
}
