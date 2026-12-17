package id.lajur.lab

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class DiskStatus { Off, Saving, Saved, ReadFailed, WriteFailed, Removing, DeleteFailed }

// One collector serializes disk work. A slow writer conflates intermediate
// UI events, then takes the newest committed state. Draft edits never enqueue IO.
internal class BookPersistence(private val store: BookStore) {
    private val status = MutableStateFlow(DiskStatus.Off)
    val state = status.asStateFlow()
    private enum class Mode { Off, Write, Remove }
    private data class Request(val mode: Mode, val revision: Long)
    private val requests = MutableStateFlow(Request(Mode.Off,0))
    private fun request(mode: Mode) { requests.value = Request(mode,requests.value.revision+1) }

    suspend fun open(): Session? {
        val restored = try {
            withContext(Dispatchers.IO) { store.read()?.session() }
        } catch (e: Exception) {
            if (e is kotlinx.coroutines.CancellationException) throw e
            status.value = DiskStatus.ReadFailed
            return null
        }
        if (restored == null) status.value = DiskStatus.Off
        return restored
    }

    fun start(scope: CoroutineScope, sessions: StateFlow<Session>) {
        scope.launch {
            requests.combine(sessions) { request, session ->
                request to if (request.mode == Mode.Write) session.committedBook() else null
            }.distinctUntilChanged().collect { (intent, book) ->
                if (intent != requests.value || intent.mode == Mode.Off) return@collect
                val removing = intent.mode == Mode.Remove
                if (!removing && book == null) return@collect
                status.value = if (removing) DiskStatus.Removing else DiskStatus.Saving
                val ok = withContext(Dispatchers.IO) {
                    try {
                        if (removing) store.remove() else store.save(requireNotNull(book))
                        true
                    } catch (e: Exception) {
                        if (e is kotlinx.coroutines.CancellationException) throw e
                        false
                    }
                }
                if (intent != requests.value) return@collect
                if (removing) {
                    request(Mode.Off)
                    status.value = if (ok) DiskStatus.Off else DiskStatus.DeleteFailed
                } else if (!ok) status.value = DiskStatus.WriteFailed
                else if (book == sessions.value.committedBook()) status.value = DiskStatus.Saved
            }
        }
    }

    fun enable() {
        if (status.value !in setOf(DiskStatus.Off,DiskStatus.WriteFailed)) return
        status.value = DiskStatus.Saving
        request(Mode.Write)
    }

    fun remove() {
        if (status.value in setOf(DiskStatus.Off,DiskStatus.Removing)) return
        status.value = DiskStatus.Removing
        request(Mode.Remove)
    }
}
