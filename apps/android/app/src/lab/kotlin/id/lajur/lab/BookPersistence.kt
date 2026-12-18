package id.lajur.lab

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class DiskStatus { Off, Saving, Saved, ReadFailed, WriteFailed, Removing, DeleteFailed, Changed }

// All requests arrive on the model owner thread. One worker performs disk operations
// in order. Only completed, verified writes can advance lastWritten.
internal class BookPersistence(private val store: BookStore) {
    private val status = MutableStateFlow(DiskStatus.Off)
    val state = status.asStateFlow()
    // A fast Saved -> Saving -> Saved cycle can coalesce in a UI frame.
    // Observe successful publication separately without exposing the book.
    private val publications=MutableStateFlow(0L)
    val publication=publications.asStateFlow()
    @Volatile private var lastWritten: LocalBook? = null
        set(value) {
            field=value
            if(value!=null)publications.value=publications.value+1
        }
    // The observation clock may advance on open without rewriting the file.
    // Keep the actual disk snapshot distinct from that display projection.
    private var onDisk: LocalBook? = null
    private enum class Mode { Off, Write, Remove }
    private data class Request(val mode: Mode, val revision: Long)
    private val requests = MutableStateFlow(Request(Mode.Off,0))
    private fun request(mode: Mode) { requests.value = Request(mode,requests.value.revision+1) }

    private var confirmedEmpty = false

    // A failed rename or readback is ambiguous. Return to read-only discovery
    // before any retry. Never turn an uncertain write into a new blank book.
    suspend fun create(session: Session): Boolean {
        if (!confirmedEmpty || status.value != DiskStatus.Off || !session.startedEmpty) return false
        val book = session.committedBook() ?: return false
        confirmedEmpty = false
        status.value = DiskStatus.Saving
        try {
            withContext(Dispatchers.IO) {
                check(store.read() == null)
                store.save(book)
                check(store.inspect() == book)
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            status.value = DiskStatus.ReadFailed
            return false
        }
        onDisk = book
        lastWritten = book
        status.value = DiskStatus.Saved
        return true
    }

    suspend fun open(): Session? {
        check(requests.value.mode == Mode.Off)
        confirmedEmpty = false
        val restored = try {
            withContext(Dispatchers.IO) {
                onDisk = store.read()
                onDisk?.session()?.atLocalTime(java.time.LocalDateTime.now())
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            lastWritten = null
            status.value = DiskStatus.ReadFailed
            return null
        }
        confirmedEmpty = restored == null
        lastWritten = restored?.committedBook()
        status.value = if (restored == null) DiskStatus.Off else DiskStatus.Saved
        return restored
    }

    // Run on the single IO writer. Retry is safe only if the last known
    // revision is still readable and unchanged. A successful rename with a
    // lost acknowledgement is reconciled by reading the exact candidate.
    private fun inspect(): LocalBook? = try {
        store.inspect()
    } catch (e: Exception) {
        if (e is CancellationException) throw e
        throw StaleBook()
    }

    private fun replace(next: LocalBook) {
        if (inspect() != onDisk) throw StaleBook()
        try {
            store.save(next)
        } catch (e: Exception) {
            if (e is CancellationException || e is StaleBook) throw e
            when (inspect()) {
                next -> Unit
                onDisk -> throw e
                else -> throw StaleBook()
            }
            onDisk = next
            return
        }
        val actual = inspect()
        if (actual != next) {
            if (actual != onDisk) throw StaleBook()
            error("Unpublished local revision")
        }
        onDisk = next
    }

    // A retriable delete is one that left the *known* copy intact. Losing
    // the acknowledgement after deletion or encountering a different copy
    // must not invite another destructive attempt on an unknown revision.
    private fun removeVerified() {
        val expected=onDisk
        if(inspect()!=expected)throw StaleBook()
        if(expected==null)return
        try {
            store.remove()
        } catch(e:Exception) {
            if(e is CancellationException || e is StaleBook)throw e
            if(inspect()!=expected)throw StaleBook()
            throw e
        }
        val remaining=inspect()
        if(remaining!=null){
            if(remaining!=expected)throw StaleBook()
            error("Device copy still present")
        }
        onDisk=null
    }

    fun start(scope: CoroutineScope, sessions: StateFlow<Session>) {
        scope.launch {
            // Signals only. Read the latest pair when the writer is free, so an
            // obsolete revision queued during a slow write never reaches disk.
            requests.combine(sessions) { _, _ -> Unit }.conflate().collect {
                val intent = requests.value
                if (intent.mode == Mode.Off) return@collect
                val removing = intent.mode == Mode.Remove
                val book = if (removing) null else (sessions.value.committedBook() ?: return@collect)
                if (!removing && lastWritten == book && status.value == DiskStatus.Saved) return@collect
                status.value = if (removing) DiskStatus.Removing else DiskStatus.Saving
                val failure = withContext(Dispatchers.IO) {
                    try {
                        if (removing) removeVerified() else replace(requireNotNull(book))
                        null
                    } catch (e: Exception) {
                        if (e is CancellationException) throw e
                        if (e is StaleBook) DiskStatus.Changed
                        else if (removing) DiskStatus.DeleteFailed else DiskStatus.WriteFailed
                    }
                }
                lastWritten = if (failure == null && !removing) book else null
                if (failure == DiskStatus.Changed) {
                    // Even a queued removal must not act on an unknown copy.
                    request(Mode.Off)
                    status.value = failure
                    return@collect
                }
                if (intent != requests.value) return@collect
                if (removing || failure != null) {
                    // Don't retry on unrelated focus, theme or draft changes.
                    // Retry explicitly writes the latest committed snapshot.
                    request(Mode.Off)
                    if (removing && failure == null) confirmedEmpty = true
                    status.value = failure ?: DiskStatus.Off
                } else if (book == sessions.value.committedBook()) status.value = DiskStatus.Saved
            }
        }
    }

    fun includes(session: Session): Boolean =
        status.value == DiskStatus.Saved && lastWritten != null && lastWritten == session.committedBook()

    fun resumeRestored() {
        if (status.value == DiskStatus.Saved && lastWritten != null) request(Mode.Write)
    }

    fun enable() {
        if (status.value !in setOf(DiskStatus.Off,DiskStatus.WriteFailed)) return
        if (status.value == DiskStatus.Off && !confirmedEmpty) return
        confirmedEmpty = false
        status.value = DiskStatus.Saving
        request(Mode.Write)
    }

    fun remove() {
        if (status.value in setOf(DiskStatus.Off, DiskStatus.Removing, DiskStatus.Changed, DiskStatus.ReadFailed, DiskStatus.WriteFailed)) return
        status.value = DiskStatus.Removing
        request(Mode.Remove)
    }
}
