package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

/** One owner per authenticated book. Never serialize a server draft into a local ledger. */
internal class DirectorySession(transport: BookTransport, parent: CoroutineScope) {
    private val job = SupervisorJob(parent.coroutineContext[Job])
    private val scope = CoroutineScope(parent.coroutineContext + job)
    private val catalog = ServerCatalog(transport)
    val cash = CashEditor(transport, scope) { close() }
    private val directories: Map<ServerDirectory, DirectoryEditor> =
        ServerDirectory.entries.associateWith { DirectoryEditor(it) }
    operator fun get(kind: ServerDirectory) = directories.getValue(kind)
    var expired by mutableStateOf(false)
        private set

    fun close() {
        expired = true
        job.cancel()
        cash.close()
        directories.values.forEach { it.clear() }
    }

    inner class DirectoryEditor(val kind: ServerDirectory) {
        var rows by mutableStateOf<List<ServerItem>?>(null)
            private set
        var busy by mutableStateOf(false)
            private set
        var problem by mutableStateOf<ServerProblem?>(null)
            private set
        var editing by mutableStateOf(false)
            private set
        var original by mutableStateOf<ServerItem?>(null)
            private set
        var name by mutableStateOf("")
            private set
        var color by mutableStateOf("")
            private set
        var defaults by mutableStateOf(emptySet<String>())
            private set
        var query by mutableStateOf("")
            private set
        private val blocked get() = expired || busy || problem in listOf(
            ServerProblem.Unconfirmed, ServerProblem.Missing, ServerProblem.Conflict,
            ServerProblem.Forbidden, ServerProblem.Unavailable
        )
        val canSubmit get() = !blocked && editing && validName() &&
            (original?.tagIds.orEmpty() != defaults || original?.name != name.trim() || (kind != ServerDirectory.Payee && original?.color != color))
        val fixedName get() = kind == ServerDirectory.Tag && original?.let { coreTag(it.name) } == true
        val canDelete get() = !blocked && editing && original != null && !fixedName
        private fun validName() = name.trim().length in 1..kind.maxLength && name.none { it.isISOControl() }

        internal fun clear() {
            rows = null
            query = ""
            busy = false
            problem = null
            resetForm()
        }
        private fun resetForm() {
            editing = false
            original = null
            name = ""
            color = ""
            defaults = emptySet()
        }
        fun search(text: String) {
            if (!busy && !expired && !editing) query = text.take(200)
        }
        fun edit(item: ServerItem?) {
            if (blocked || editing || rows == null || item?.locked == true ||
                (item != null && rows?.contains(item) != true)) return
            original = item
            name = item?.name.orEmpty()
            defaults = item?.tagIds.orEmpty()
            color = item?.color ?: "#4384ce"
            editing = true
        }
        fun rename(text: String) {
            if (editing && !blocked && !fixedName) {
                name = text
                problem = null
            }
        }
        fun toggleTag(tag: ServerItem) {
            if (!editing || blocked || kind == ServerDirectory.Tag ||
                directories.getValue(ServerDirectory.Tag).rows?.contains(tag) != true) return
            if (tag.id in defaults) defaults = defaults - tag.id
            else if (kind != ServerDirectory.Category || defaults.size < 20) defaults = defaults + tag.id
        }
        fun choose(value: String) {
            if (editing && !blocked) color = value
        }
        fun cancel() {
            if (!busy) {
                resetForm()
                if (problem == ServerProblem.Invalid) problem = null
            }
        }
        fun refresh() = request { catalog.list(kind) }
        fun save() {
            if (!canSubmit) return
            val before = original
            val input = name
            val selected = color
            val ids = if (kind == ServerDirectory.Tag) null else defaults
            request { catalog.save(kind, before, input, selected, ids) }
        }
        fun remove(confirmed: ServerItem) {
            if (!canDelete || original != confirmed) return
            request { catalog.remove(kind, confirmed) }
        }
        private fun request(readBack: () -> List<ServerItem>) {
            if (expired || busy || !job.isActive) return
            busy = true
            problem = null
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) { readBack() }
                    ensureActive()
                    rows = result
                    query = ""
                    resetForm()
                } catch (cancel: CancellationException) {
                    throw cancel
                } catch (failure: Exception) {
                    ensureActive()
                    val reason = (failure as? BookRequestFailure)?.problem ?: ServerProblem.Unavailable
                    if (reason == ServerProblem.Expired) close()
                    else {
                        if (reason == ServerProblem.Forbidden) {
                            rows = null
                            resetForm()
                            query = ""
                        }
                        problem = reason
                    }
                } finally {
                    busy = false
                }
            }
        }
    }
}

@Composable
internal fun DirectoryServerPanel(session: DirectorySession, kind: ServerDirectory) {
    val s = style
    val editor = session[kind]
    val full = Modifier.fillMaxWidth()
    val status = full.semantics { liveRegion = LiveRegionMode.Polite }
    Label(s("Data server uji", "Test server data"), 15, true)
    if (session.expired) {
        Label(s("Sesi berakhir. Masuk lagi untuk melanjutkan.", "Session expired. Sign in again."), 14, modifier = status)
        return
    }
    LaunchedEffect(editor) {
        if (editor.rows == null && editor.problem == null) editor.refresh()
    }
    if (editor.busy) {
        Label(s("Menunggu server…", "Waiting for the server…"), 14, modifier = status.testTag("server-busy"))
        return
    }
    val problem = editor.problem
    if (problem != null) {
        val text = when (problem) {
            ServerProblem.Expired -> s("Sesi berakhir.", "Session expired.")
            ServerProblem.Unconfirmed -> s("Hasil belum pasti. Muat ulang sebelum mengubah data lagi.",
                "Result unknown. Reload before making changes.")
            ServerProblem.Forbidden -> s("Akses ditolak.", "Access denied.")
            ServerProblem.Conflict -> s("Data berubah atau nama sudah dipakai.", "Data changed or name already in use.")
            ServerProblem.Missing -> s("Data sudah tidak ada.", "Item no longer exists.")
            ServerProblem.Invalid -> s("Periksa kembali isian.", "Check your input.")
            ServerProblem.Unavailable -> s("Server belum dapat dihubungi.", "Cannot reach the server.")
        }
        Label(text, 14, color = s.red, modifier = status.testTag("server-error"))
        if (problem != ServerProblem.Invalid || !editor.editing) {
            if (editor.editing) Label(editor.name, 14)
            Action(s("Muat ulang daftar", "Reload list"), full.testTag("server-reload")) { editor.refresh() }
            return
        }
    }
    if (editor.editing) {
        val item = editor.original
        var confirm by remember(editor, item) { mutableStateOf(false) }
        if (confirm && item != null) {
            Label(s("Hapus “${item.name}” dari server?", "Delete “${item.name}” from the server?"), 17, true)
            Label(s("Tindakan ini tidak bisa dibatalkan.", "This cannot be undone."), 14)
            IntentAction(s("Hapus permanen", "Delete permanently"), full.testTag("server-confirm"),
                ActionIntent.Destructive, editor.canDelete) { confirm = false; editor.remove(item) }
            Action(s("Kembali", "Go back"), full.testTag("server-keep")) { confirm = false }
            return
        }
        if (editor.fixedName) Label(editor.name, 16, true)
        else Field(editor.name, s("Nama", "Name"), "server-name") { editor.rename(it) }
        Label("${editor.name.length} / ${kind.maxLength}", 12,
            color = if (editor.name.length > kind.maxLength) s.red else s.muted)
        if (kind != ServerDirectory.Payee) Palette(editor.color, true) { editor.choose(it) }
        if (kind != ServerDirectory.Tag) {
            var expanded by remember(editor) { mutableStateOf(false) }
            val choices = session[ServerDirectory.Tag]
            Action(s("Tag otomatis", "Default tags") + " · " + editor.defaults.size,
                full.testTag("server-defaults")) {
                expanded = !expanded
                if (expanded && !choices.editing) choices.refresh()
            }
            if (expanded) {
                val options = choices.rows.orEmpty()
                when {
                    choices.busy -> Label(s("Memuat tag…", "Loading tags…"), 14, modifier = status)
                    choices.editing -> Label(s("Selesaikan perubahan tag dulu.", "Finish editing tags first."), 14)
                    choices.problem != null -> Action(s("Muat ulang tag", "Reload tags"), full) { choices.refresh() }
                    options.isEmpty() -> Label(s("Belum ada tag.", "No tags yet."), 14)
                    else -> {
                        if (kind == ServerDirectory.Category)
                            Label(s("Maksimal 20 tag.", "Up to 20 tags."), 13, color = s.muted)
                        var filter by remember { mutableStateOf("") }
                        Field(filter, s("Cari tag", "Find tag"), "server-find-tag") { filter = it }
                        var count by remember(filter) { mutableIntStateOf(12) }
                        val matches = options.filter { it.name.contains(filter.trim(), true) }
                        CatalogGroup {
                            for (tag in matches.take(count)) CatalogRow(tag.name,
                                modifier = Modifier.testTag("server-default-" + tag.id),
                                selected = tag.id in editor.defaults, multiple = true,
                                open = if (kind == ServerDirectory.Category && editor.defaults.size >= 20 &&
                                    tag.id !in editor.defaults) null else ({ editor.toggleTag(tag) }))
                        }
                        if (count < matches.size) Action(s("Lainnya", "More"), full) { count += 12 }
                    }
                }
            }
        }
        Action(s("Simpan", "Save"), full.testTag("server-save"), true, editor.canSubmit) { editor.save() }
        Action(s("Batal", "Cancel"), full.testTag("server-cancel")) { editor.cancel() }
        if (item != null && !editor.fixedName) IntentAction(s("Hapus", "Delete"), full.testTag("server-delete"),
            ActionIntent.Destructive, editor.canDelete) { confirm = true }
        return
    }
    val rows = editor.rows ?: return
    Row(full, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action(s("Tambah", "Add"), Modifier.weight(1f).testTag("server-add"), true) { editor.edit(null) }
        Action(s("Muat ulang", "Reload"), Modifier.weight(1f).testTag("server-reload")) { editor.refresh() }
    }
    Field(editor.query, s("Cari nama", "Search by name"), "server-query") { editor.search(it) }
    val visible = remember(rows, editor.query) { rows.filter { it.name.contains(editor.query.trim(), true) } }
    var limit by remember(editor, rows, editor.query) { mutableIntStateOf(20) }
    if (visible.isEmpty()) Label(if (rows.isEmpty()) s("Belum ada data.", "No data yet.")
        else s("Nama tidak ditemukan.", "No results."), 14)
    CatalogGroup {
        visible.take(limit).forEachIndexed { i, item ->
            if (i > 0) SheetRule()
            CatalogRow(item.name, if (item.locked) s("Kategori sistem", "System category") else null,
                tint = item.color?.let { pigment(it) }, modifier = Modifier.testTag("server-item-" + item.id),
                open = if (item.locked) null else ({ editor.edit(item) }))
        }
    }
    if (limit < visible.size) Action(s("Tampilkan lagi", "Show more"), full) { limit += 20 }
}
