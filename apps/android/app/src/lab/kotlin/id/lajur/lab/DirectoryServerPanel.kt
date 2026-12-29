package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.*

internal data class PayeeHistory(val rows: List<CashRecord>, val truncated: Boolean,
    val totals: PayeeTotals?, val category: String?, val data: CashSnapshot)

/** One owner per authenticated book. Never serialize a server draft into a local ledger. */
internal class DirectorySession(transport: BookTransport, parent: CoroutineScope) {
    private val job = SupervisorJob(parent.coroutineContext[Job])
    private val scope = CoroutineScope(parent.coroutineContext + job)
    private val catalog = ServerCatalog(transport)
    private val sequence = if (transport is SessionChannel && transport is ReviewedWire)
        CategorySequence(transport) else null
    private val books = ServerCash(transport)
    private val management = PayeeManagement(transport)
    val rules = LabelRules(transport)
    fun readReceived(account: ReceivedAccount) = books.readReceived(account)
    fun categoryCount(category: ServerItem) = catalog.categoryCount(category)
    fun history(kind: ServerDirectory, item: ServerItem): PayeeHistory {
        val totals = if (kind == ServerDirectory.Payee) catalog.totals(item) else null
        val data = books.load()
        val current = when (kind) {
            ServerDirectory.Payee -> data.payees
            ServerDirectory.Tag -> data.tags
            ServerDirectory.Category -> data.categories
        }
        if (item !in current) throw BookRequestFailure(ServerProblem.Conflict)
        val rows = data.posted.filter {
            when (kind) {
                ServerDirectory.Payee -> it.payee == item.id
                ServerDirectory.Tag -> item.id in it.tags
                ServerDirectory.Category -> it.category == item.id && !it.split
            }
        }
        return PayeeHistory(rows, data.truncated, totals,
            data.categories.find { it.id == totals?.category }?.name, data)
    }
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
        var ignored by mutableStateOf<List<IgnoredPayee>?>(null)
            private set
        fun loadIgnored() {
            if (kind != ServerDirectory.Payee || blocked || editing) return
            val current = rows ?: return
            var result: List<IgnoredPayee>? = null
            request(onRead = { ignored = result }) {
                result = management.ignored()
                current
            }
        }
        fun manage(shown: List<ServerItem>, change: PayeeBatch) {
            if (kind != ServerDirectory.Payee || blocked || editing || shown != rows) return
            request { management.apply(shown, change) }
        }
        var rows by mutableStateOf<List<ServerItem>?>(null)
            private set
        var busy by mutableStateOf(false)
            private set
        var problem by mutableStateOf<ServerProblem?>(null)
            private set
        var editing by mutableStateOf(false)
            private set
        // The screen toolbar, system Back and the review buttons dismiss
        // the same pending choice. Nothing is submitted on recreation.
        val payeeReview = mutableStateOf<PayeeAction?>(null)
        val deleteReview = mutableStateOf(false)
        fun dismissReview(): Boolean {
            if (!deleteReview.value && payeeReview.value == null) return false
            deleteReview.value = false
            payeeReview.value = null
            return true
        }
        var original by mutableStateOf<ServerItem?>(null)
            private set
        var name by mutableStateOf("")
            private set
        var color by mutableStateOf("")
            private set
        var parentId by mutableStateOf<String?>(null)
            private set
        var latitude by mutableStateOf("")
            private set
        var longitude by mutableStateOf("")
            private set
        val locationValid get() = (latitude.isBlank() && longitude.isBlank()) ||
            PayeePoint.read(latitude, longitude) != null
        fun locate(lat: String, lon: String) {
            if (!editing || blocked || kind != ServerDirectory.Payee) return
            latitude = lat
            longitude = lon
            info = info.copy(point = PayeePoint.read(lat, lon))
        }
        var info by mutableStateOf(DirectoryInfo())
            private set
        fun describe(value: DirectoryInfo) {
            if (editing && !blocked) info = value
        }
        var defaults by mutableStateOf(emptySet<String>())
            private set
        var query by mutableStateOf("")
            private set
        private val blocked get() = expired || busy || problem in listOf(
            ServerProblem.Unconfirmed, ServerProblem.Missing, ServerProblem.Conflict,
            ServerProblem.Forbidden, ServerProblem.Unavailable
        )
        val duplicate get() = rows.orEmpty().any {
            it.id != original?.id && (kind != ServerDirectory.Category || it.parent == parentId) &&
                (it.name.equals(name.trim(), true) || it.aliases.values.any { alias -> alias.equals(name.trim(), true) })
        }
        val canSubmit get() = !blocked && editing && !duplicate && validName() && locationValid && info.valid(kind) &&
            (original?.info != info || original?.parent != parentId || original?.tagIds.orEmpty() != defaults || original?.name != name.trim() || (kind != ServerDirectory.Payee && original?.color != color))
        val fixedName get() = kind == ServerDirectory.Tag && original?.let { coreTag(it.name) } == true
        val hasChildren get() = kind == ServerDirectory.Category && original != null &&
            rows.orEmpty().any { it.parent == original?.id }
        val canDelete get() = !blocked && editing && original != null && !fixedName && !hasChildren
        private fun validName() = name.trim().length in 1..kind.maxLength && name.none { it.isISOControl() }

        internal fun clear() {
            rows = null
            ignored = null
            query = ""
            busy = false
            problem = null
            resetForm()
        }
        private fun resetForm() {
            dismissReview()
            editing = false
            parentId = null
            info = DirectoryInfo()
            latitude = ""
            longitude = ""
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
            parentId = item?.parent
            original = item
            info = item?.info ?: DirectoryInfo()
            latitude = info.point?.lat?.toString().orEmpty()
            longitude = info.point?.lon?.toString().orEmpty()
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
        fun moveUnder(id: String?) {
            if (kind != ServerDirectory.Category || !editing || blocked ||
                !allowedParent(rows.orEmpty(), original?.id, id)) return
            problem = null
            parentId = id
        }
        fun choose(value: String) {
            if (editing && !blocked) color = value
        }
        fun cancel() {
            if (!busy) {
                if (dismissReview()) return
                resetForm()
                if (problem == ServerProblem.Invalid) problem = null
            }
        }
        val canOrder get() = sequence != null && kind == ServerDirectory.Category
        fun moveSibling(shown: List<ServerItem>, item: ServerItem, delta: Int) {
            if (blocked || editing || rows !== shown || !canOrder) return
            request { requireNotNull(sequence).move(shown, item, delta) }
        }
        fun refresh() = request { catalog.list(kind) }
        fun save() {
            if (!canSubmit) return
            val before = original
            val input = name
            val selected = color
            val ids = if (kind == ServerDirectory.Tag) null else defaults
            val parent = parentId
            val metadata = info
            request { catalog.save(kind, before, input, selected, ids, parent, metadata) }
        }
        fun saveRule(tag: ServerItem, shown: List<LabelRule>, before: LabelRule?, next: LabelRule?) {
            if (kind != ServerDirectory.Tag || blocked || !editing || original != tag || canSubmit) return
            request {
                rules.save(tag, shown, before, next)
                try {
                    catalog.list(kind)
                } catch (e: BookRequestFailure) {
                    if (e.problem == ServerProblem.Expired) throw e
                    throw BookRequestFailure(ServerProblem.Unconfirmed)
                }
            }
        }
        fun changePayee(confirmed: ServerItem, action: PayeeAction) {
            if (kind != ServerDirectory.Payee || !editing || original != confirmed || blocked || canSubmit) return
            request { catalog.changePayee(confirmed, action) }
        }
        fun remove(confirmed: ServerItem, replacement: ServerItem? = null, count: Int? = null) {
            if (!canDelete || original != confirmed) return
            request {
                if (kind == ServerDirectory.Category && (count == null || catalog.categoryCount(confirmed) != count))
                    throw BookRequestFailure(ServerProblem.Conflict)
                catalog.remove(kind, confirmed, replacement)
            }
        }
        private fun request(onRead: () -> Unit = {}, readBack: () -> List<ServerItem>) {
            if (expired || busy || !job.isActive) return
            busy = true
            ignored = null
            problem = null
            scope.launch {
                try {
                    val result = withContext(Dispatchers.IO) {
                        val items = readBack()
                        if (canOrder) requireNotNull(sequence).sorted(items) else items
                    }
                    ensureActive()
                    rows = result
                    onRead()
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
    var order by remember(editor) { mutableStateOf("server") }
    var arranging by remember(editor, order) { mutableStateOf(false) }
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
        var confirm by editor.deleteReview
        if (confirm || editor.payeeReview.value != null) {
            androidx.activity.compose.BackHandler { editor.dismissReview() }
        }
        if (confirm && item != null) {
            Label(s("Hapus “${item.name}” dari server?", "Delete “${item.name}” from the server?"), 17, true)
            Label(s("Tindakan ini tidak bisa dibatalkan.", "This cannot be undone."), 14)
            var count by remember(item) { mutableStateOf<Int?>(null) }
            var failed by remember(item) { mutableStateOf(false) }
            var replacement by remember(item) { mutableStateOf<ServerItem?>(null) }
            if (kind == ServerDirectory.Category) {
                LaunchedEffect(item) {
                    try {
                        count = withContext(Dispatchers.IO) { session.categoryCount(item) }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if (e is BookRequestFailure && e.problem == ServerProblem.Expired) session.close() else failed = true
                    }
                }
                Label(when {
                    failed -> "Jumlah transaksi tidak tersedia. Kembali dan muat ulang."
                    count == null -> "Memeriksa transaksi terkait…"
                    else -> "Transaksi terkait · " + count
                }, 15, true, modifier = Modifier.testTag("category-count"))
                Label(s("Pilih pengganti untuk memindahkan transaksi terkait. Tanpa pengganti, server menolak penghapusan kategori terpakai.",
                    "Select a replacement to move linked transactions. A used category cannot be removed without one."), 14)
                DirectoryTarget(editor.rows.orEmpty(), item, "replace") { replacement = it }
                replacement?.let { target -> Label(s("Pindahkan ke ", "Move to ") + target.name, 15, true) }
            }
            if (kind == ServerDirectory.Payee)
                Label(s("Transaksi tetap ada. Alias dan kaitan penerima dihapus. Aturan otomatis terkait dapat dijeda.",
                    "Transactions remain. Aliases and references are removed. Related automations may pause."), 14)
            if (kind == ServerDirectory.Tag)
                Label(s("Label akan dilepas dari transaksi terkait.", "Linked transactions lose this tag."), 14)
            if (kind != ServerDirectory.Category || count != null) {
                IntentAction(s("Hapus permanen", "Delete permanently"), full.testTag("server-confirm"),
                    ActionIntent.Destructive, editor.canDelete && (count == null || count == 0 || replacement != null)) {
                    confirm = false
                    editor.remove(item, replacement, count)
                }
            }
            Action(s("Batalkan penghapusan", "Cancel deletion"), full.testTag("server-keep")) { confirm = false }
            return
        }
        if (item != null && editor.payeeReview.value == null) DirectoryCashHistory(session, kind, item)
        if (kind == ServerDirectory.Payee && item != null) {
            if (editor.name == item.name && editor.defaults == item.tagIds && editor.info == item.info && editor.locationValid) {
                PayeeTools(editor, item)
                if (editor.payeeReview.value != null) return
            }
        }
        if (kind == ServerDirectory.Tag && item != null && editor.name == item.name &&
            editor.color == item.color && editor.info == item.info) LabelReminders(session, editor, item)
        if (editor.fixedName) Label(editor.name, 16, true)
        else Field(editor.name, s("Nama", "Name"), "server-name") { editor.rename(it) }
        Label("${editor.name.length} / ${kind.maxLength}", 12,
            color = if (editor.name.length > kind.maxLength) s.red else s.muted)
        val picker = rememberFormPicker()
        if (kind == ServerDirectory.Category) {
            val categories = editor.rows.orEmpty()
            val parent = categories.find { it.id == editor.parentId }
            val picking = picker.value == "parent"
            DetailChoice(s("Induk", "Parent"), parent?.name ?: s("Tingkat atas", "Top level"),
                full.testTag("server-parent"), expanded=picking) { picker.value = if(picking)null else "parent" }
            if (picking) {
                var search by remember { mutableStateOf("") }
                SearchEntry(search, s("Cari induk", "Find parent"), "parent-search") { search = it }
                Action(s("Tanpa induk", "No parent"), full.testTag("parent-root")) {
                    editor.moveUnder(null)
                    picker.value = null
                }
                val choices = remember(categories, item, search) {
                    categories.filter { it.name.contains(search.trim(), true) && allowedParent(categories, item?.id, it.id) }
                }
                var limit by remember(search) { mutableIntStateOf(10) }
                CatalogGroup(picker=true, radioGroup=true){
                    for (option in choices.take(limit)) CatalogRow(option.name, mode=RowMode.Radio(option.id == editor.parentId),
                        modifier = Modifier.testTag("parent-" + option.id)) {
                        editor.moveUnder(option.id)
                        picker.value = null
                    }
                }
                if (choices.size > limit) Action(s("Lainnya", "More"), full) { limit += 10 }
            }
            if (editor.hasChildren) Label(s("Pindahkan subkategori sebelum menghapus induk.",
                "Move child categories before deleting their parent."), 14)
        }
        DirectoryOptions(session, editor)
        if (kind != ServerDirectory.Payee) Palette(editor.color, true) { editor.choose(it) }
        if (kind != ServerDirectory.Tag) {
            val expanded = picker.value == "tags"
            val choices = session[ServerDirectory.Tag]
            DetailChoice(s("Tag otomatis", "Default tags"), editor.defaults.size.toString(),
                full.testTag("server-defaults"), expanded=expanded) {
                picker.value = if(expanded)null else "tags"
                if (!expanded && !choices.editing) choices.refresh()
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
                        CatalogGroup(picker=true) {
                            for (tag in matches.take(count)) CatalogRow(tag.name,
                                modifier = Modifier.testTag("server-default-" + tag.id),
                                mode=RowMode.Check(tag.id in editor.defaults),
                                open = if (kind == ServerDirectory.Category && editor.defaults.size >= 20 &&
                                    tag.id !in editor.defaults) null else ({ editor.toggleTag(tag) }))
                        }
                        if (count < matches.size) Action(s("Lainnya", "More"), full) { count += 12 }
                    }
                }
            }
        }
        if (editor.duplicate) Label(s("Nama sudah dipakai.", "Name already in use."), 14, color = s.red,
            modifier = Modifier.testTag("server-duplicate"))
        Action(s("Simpan", "Save"), full.testTag("server-save"), true, editor.canSubmit) { editor.save() }
        Action(s("Batal", "Cancel"), full.testTag("server-cancel")) { editor.cancel() }
        if (item != null && !editor.fixedName) IntentAction(s("Hapus", "Delete"), full.testTag("server-delete"),
            ActionIntent.Destructive, editor.canDelete) { confirm = true }
        return
    }
    val rows = editor.rows ?: return
    Row(full, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
        Action(s("Tambah", "Add"), Modifier.weight(1f).testTag("server-add"), true) { editor.edit(null) }
        Action(s("Muat ulang", "Reload"), Modifier.weight(1f).testTag("server-reload")) { editor.refresh() }
    }
    if (kind == ServerDirectory.Payee) PayeeManagementPanel(editor, rows)
    Field(editor.query, s("Cari nama", "Search by name"), "server-query") { editor.search(it) }
    val byId = remember(rows) { rows.associateBy { it.id } }
    if (kind == ServerDirectory.Category && rows.size > 1) BookChoice(s("Urutan", "Sort"), "category-order",
        mapOf("server" to s("Dari server", "Server order"), "name" to "A–Z",
            "parent" to s("Menurut induk", "Group by parent")), order) { order = it }
    if (editor.canOrder && order == "server" && rows.size > 1) {
        Action(if (arranging) s("Selesai mengurutkan", "Finish ordering")
            else s("Atur urutan kategori", "Arrange categories"), full.testTag("arrange-categories")) {
            arranging = !arranging
        }
        if (arranging) Label(s("Setiap langkah disimpan di akun ini. Hanya kategori seinduk yang bergeser.",
            "Each move is saved to this account. Only siblings change places."), 13, color = s.muted)
    }
    val visible = remember(rows, editor.query, order) {
        val filter = editor.query.trim()
        val matches = rows.filter { it.name.contains(filter, true) ||
            it.aliases.values.any { alias -> alias.contains(filter, true) } ||
            it.info.description?.contains(filter, true) == true ||
            byId[it.parent]?.name?.contains(filter, true) == true }
        when (order) {
            "name" -> matches.sortedBy { it.name.lowercase() }
            "parent" -> matches.sortedWith(compareBy<ServerItem> { (byId[it.parent] ?: it).name.lowercase() }
                .thenBy { it.parent != null }.thenBy { it.name.lowercase() })
            else -> matches
        }
    }
    var limit by remember(editor, rows, editor.query) { mutableIntStateOf(20) }
    if (visible.isEmpty()) Label(if (rows.isEmpty()) s("Belum ada data.", "No data yet.")
        else s("Nama tidak ditemukan.", "No results."), 14)
    CatalogGroup {
        visible.take(limit).forEachIndexed { i, item ->
            if (i > 0) SheetRule()
            val subtitle = listOfNotNull(if (item.locked) s("Kategori sistem", "System category") else null,
                byId[item.parent]?.name, item.info.description?.take(100)).joinToString(" · ")
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (item.info.initials != null) PayeeMonogram(item.info)
                Box(Modifier.weight(1f)) {
                    CatalogRow(item.name, subtitle.ifBlank { null }, glyph = directoryGlyph(item.info.icon),
                        tint = item.color?.let { pigment(it) }, modifier = Modifier.testTag("server-item-" + item.id),
                        open = if (item.locked || arranging) null else ({ editor.edit(item) }))
                }
            }
            if (arranging && !item.locked) {
                val siblings = rows.filter { it.parent == item.parent }
                val index = siblings.indexOf(item)
                Label(s("Posisi ", "Position ") + (index + 1) + " / " + siblings.size, 13, color = s.muted)
                Row(full, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
                    for (delta in listOf(-1, 1)) {
                        val up = delta < 0
                        val title = if (up) s("Naik", "Move up") else s("Turun", "Move down")
                        val tag = (if (up) "raise-" else "lower-") + item.id
                        Action(title, Modifier.weight(1f).testTag(tag).semantics {
                            contentDescription = title + " · " + item.name
                        }, enabled = index + delta in siblings.indices) { editor.moveSibling(rows, item, delta) }
                    }
                }
            }
        }
    }
    if (limit < visible.size) Action(s("Tampilkan lagi", "Show more"), full) { limit += 20 }
}

@Composable
private fun DirectoryCashHistory(session: DirectorySession, kind: ServerDirectory, item: ServerItem) {
    val s = style
    var opened by remember(session, item) { mutableStateOf(false) }
    var result by remember(session, item) { mutableStateOf<PayeeHistory?>(null) }
    var error by remember(session, item) { mutableStateOf(false) }
    val full = Modifier.fillMaxWidth()
    Action(if (opened) s("Tutup riwayat", "Close history") else if (kind == ServerDirectory.Payee)
        s("Rincian penerima", "Payee details") else s("Lihat mutasi terkait", "View linked activity"),
        full.testTag("server-history")) {
        result = null
        error = false
        opened = !opened
    }
    if (!opened) return
    LaunchedEffect(session, item) {
        try {
            val read = withContext(Dispatchers.IO) { session.history(kind, item) }
            ensureActive()
            if (!session.expired) result = read
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (e: Exception) {
            if ((e as? BookRequestFailure)?.problem == ServerProblem.Expired) session.close()
            else error = true
        }
    }
    val history = result
    when {
        error -> Label(s("Riwayat tidak tersedia. Muat ulang daftar.", "History unavailable. Reload the list."), 14, color = s.red)
        history == null -> Label(s("Memuat riwayat…", "Loading history…"), 14)
        else -> {
            history.totals?.let { stats ->
                val zone = java.time.ZoneId.systemDefault()
                val amount = java.text.NumberFormat.getNumberInstance(java.util.Locale.forLanguageTag(
                    if (s.english) "en-US" else "id-ID")).apply { maximumFractionDigits = 6 }.format(stats.net)
                Label(s("Laporan server", "Server report") + " · " + stats.count, 16, true,
                    modifier = Modifier.testTag("payee-report"))
                Label(s("Selisih dalam mata uang dasar", "Net in base currency") + " · " + amount, 15)
                if (stats.first != null && stats.last != null)
                    Label(stats.first.atZone(zone).toLocalDate().toString() + " – " + stats.last.atZone(zone).toLocalDate(), 14)
                history.category?.let { Label(s("Kategori teratas", "Top category") + " · " + it, 14) }
                Label(s("Laporan mengikuti akun yang disertakan dalam statistik.",
                    "This report uses the accounts included in statistics."), 13)
            }
            val accountIds = remember(history) { history.rows.mapTo(mutableSetOf()) { it.account } }
            var selected by remember(history) { mutableStateOf("") }
            if (accountIds.size > 1) {
                BookChoice(s("Mutasi rekening", "Account activity"), "history-account",
                    mapOf("" to s("Semua", "All")) + history.data.accounts.filter { it.id in accountIds }
                        .associate { it.id to it.name }, selected) { selected = it }
            }
            val rows = remember(history, selected) {
                if (selected.isEmpty()) history.rows else history.rows.filter { it.account == selected }
            }
            val total = remember(rows) { rows.postedFlow().net }
            Label(item.name + " · " + rows.size + s(" mutasi", " entries"), 16, true,
                modifier = Modifier.testTag("payee-count"))
            if (rows.any { it.shares.isNotEmpty() }) {
                val payments = rows.mapNotNull { it.shares.firstOrNull()?.id }.distinct().size
                Label(s("Pembayaran gabungan · ", "Multiple-account payments · ") + payments +
                    s(". Tiap rekening menampilkan bagiannya saja.", ". Each account shows only its own share."),
                    13, color = s.muted, modifier = Modifier.testTag("history-payments"))
            }
            Label(s("Selisih kas aktif tanpa transfer", "Net active cash excluding transfers"), 14)
            Label(s.grossMoney(total), 20, true, modifier = Modifier.testTag("payee-net"))
            Label(if (history.truncated) s("Sebagian dari 10.000 transaksi terbaru.", "Subset of latest 10,000 entries.")
                else s("Hanya mutasi IDR yang didukung.", "Supported IDR entries only."), 13, color = s.muted)
            if (kind == ServerDirectory.Category) Label(s(
                "Hanya kategori langsung, tanpa subkategori atau transaksi pecahan.",
                "Direct category only. Excludes child categories and splits."), 13, color = s.muted)
            if (rows.isEmpty()) Label(s("Tidak ada mutasi dalam cakupan ini.", "No activity in this view."), 14)
            var shown by remember(history, selected) { mutableIntStateOf(10) }
            var detail by remember(history, selected) { mutableStateOf<String?>(null) }
            if (rows.isNotEmpty()) {
                val zone=java.time.ZoneId.systemDefault()
                val today=java.time.LocalDate.now(zone)
                ReceiptPages(rows.take(shown),{it.id},{it.time.atZone(zone).toLocalDate()},heading={day,link ->
                    JournalDayHeading(day,today,null,0,false,slip=true,binding=link)
                }) { _,row ->
                    val date = row.time.atZone(zone)
                    val account = history.data.accounts.single { it.id == row.account }
                    Column(Modifier.fillMaxWidth().testTag("payee-record-" + row.id)) {
                        ServerJournalRecord(history.data, row, account, date, grouped = true, removed = false,
                            expanded = detail == row.id, choosing = false, picked = false, atLimit = false,
                            open = { detail = if (detail == row.id) null else row.id }) {
                            Label(if (row.protectedDetails) s("Rincian ini hanya bisa dibaca.", "These details are read-only.")
                                else s("Ubah transaksi dari jurnal.", "Edit this entry in the journal."), 13, color = s.muted)
                        }
                    }
                }
            }
            if (rows.size > shown) Action(s("Lainnya", "More"), full) { shown += 10 }
        }
    }
}

@Composable
private fun DirectoryTarget(rows: List<ServerItem>, source: ServerItem, prefix: String, select: (ServerItem) -> Unit) {
    val s = style
    var query by remember(source) { mutableStateOf("") }
    Field(query, s("Cari tujuan", "Find destination"), prefix + "-find") { query = it }
    if (query.isBlank()) return
    val options = rows.filter { !it.locked && it.id != source.id && it.name.contains(query.trim(), true) }
    var limit by remember(query) { mutableIntStateOf(10) }
    if (options.isEmpty()) Label(s("Tidak ada tujuan yang cocok.", "No matching destination."), 14)
    CatalogGroup {
        for (row in options.take(limit)) CatalogRow(row.name, modifier = Modifier.testTag(prefix + "-" + row.id)) {
            select(row)
            query = ""
        }
    }
    if (options.size > limit) Action(s("Lainnya", "More"), Modifier.fillMaxWidth()) { limit += 10 }
}

@Composable
private fun PayeeTools(editor: DirectorySession.DirectoryEditor, item: ServerItem) {
    val s = style
    val full = Modifier.fillMaxWidth()
    var opened by remember(item) { mutableStateOf(false) }
    var raw by remember(item) { mutableStateOf("") }
    var proposal by editor.payeeReview
    val action = proposal
    if (action == null) {
        Action(s("Alias, label dan penggabungan", "Aliases, tags and merging"), full.testTag("payee-tools")) {
            opened = !opened
        }
        if (!opened) return
    }
    if (action != null) {
        val message = when (action) {
            is PayeeAction.AddAlias -> s("Tambah alias ", "Add alias ") + action.name
            is PayeeAction.DropAlias -> s("Lepas alias ", "Remove alias ") + item.aliases.getValue(action.id)
            is PayeeAction.Merge -> s("Gabungkan seluruh transaksi dan alias ke ", "Move transactions and aliases to ") +
                action.target.name + s(". Penerima asal akan dihapus. Tidak bisa dibatalkan.",
                    ". The original payee will be removed permanently.")
            PayeeAction.Apply -> s("Tambahkan label bawaan ke seluruh transaksi dan rencana penerima ini? Label lama tetap ada.",
                "Add defaults to all existing entries and plans? Existing tags are kept.")
        }
        val verb = when (action) {
            is PayeeAction.Merge -> s("Gabungkan penerima", "Merge payees")
            is PayeeAction.DropAlias -> s("Lepas alias", "Remove alias")
            is PayeeAction.AddAlias -> s("Tambah alias", "Add alias")
            PayeeAction.Apply -> s("Terapkan label", "Apply tags")
        }
        Card {
            Label(item.name, 17, true)
            Label(message, 15)
        }
        IntentAction(verb, full.testTag("payee-confirm"),
            if (action is PayeeAction.Merge || action is PayeeAction.DropAlias) ActionIntent.Destructive
            else ActionIntent.Primary, true) {
            if (proposal == action) {
                proposal = null
                editor.changePayee(item, action)
            }
        }
        Action(s("Batal", "Cancel"), full.testTag("payee-cancel")) { proposal = null }
        return
    }
    for ((key, name) in item.aliases) Action(s("Lepas ", "Remove ") + name, full.testTag("alias-drop-" + key)) {
        proposal = PayeeAction.DropAlias(key)
    }
    Field(raw, s("Nama lain", "Alias"), "alias-name") { raw = it.take(500) }
    val clean = raw.trim()
    Action(s("Tambah alias", "Add alias"), full.testTag("alias-add"), enabled = clean.isNotEmpty() &&
        clean.none { it.isISOControl() } && editor.rows.orEmpty().none { row ->
            row.name.equals(clean, true) || row.aliases.values.any { it.equals(clean, true) }
        }) { proposal = PayeeAction.AddAlias(clean) }
    if (item.tagIds.isNotEmpty()) Action(s("Terapkan label ke riwayat", "Apply tags to history"),
        full.testTag("payee-apply")) { proposal = PayeeAction.Apply }
    if (editor.rows.orEmpty().size > 1) {
        Label(s("Gabungkan ke", "Merge into"), 15, true)
        DirectoryTarget(editor.rows.orEmpty(), item, "merge") { proposal = PayeeAction.Merge(it) }
    }
}


@Composable
private fun DirectoryOptions(session: DirectorySession, editor: DirectorySession.DirectoryEditor) {
    val info = editor.info
    val kind = editor.kind
    val full = Modifier.fillMaxWidth()
    var expanded by remember(editor, editor.original) { mutableStateOf(false) }
    val payee = kind == ServerDirectory.Payee
    Action(if (payee) "Kategori bawaan" else "Rincian", full.testTag("directory-options")) {
        expanded = !expanded
        val categories = session[ServerDirectory.Category]
        if (payee && expanded && !categories.editing) categories.refresh()
    }
    if (!expanded) return
    if (payee) {
        val categories = session[ServerDirectory.Category]
        val s = style
        Label(s("Logo inisial", "Initials logo"), 15, true)
        Label(s("Menyimpan inisial akan mengganti logo lama.", "Saving initials replaces the current logo."), 13,
            color = s.muted)
        Field(info.initials.orEmpty(), s("Satu atau dua karakter", "One or two characters"), "payee-initials") {
            val initials = it.takeIf { value -> value.isNotEmpty() }
            editor.describe(info.copy(initials = initials, ink = if (initials == null) null else info.ink ?: "#4384ce"))
        }
        if (info.initials != null) {
            if (info.validLogo()) PayeeMonogram(info)
            else Label(s("Periksa panjang inisial dan spasi.", "Check length and spaces."), 14, color = s.red)
            Palette(info.ink ?: "#4384ce", true) { editor.describe(info.copy(ink = it.lowercase())) }
            Action(s("Hapus inisial", "Clear initials"), full.testTag("payee-clear-logo")) {
                editor.describe(info.copy(initials = null, ink = null))
            }
        }
        Label("Lokasi bawaan (opsional). Koordinat yang diisi akan disimpan di server.", 14)
        Field(editor.latitude, "Lintang −90 hingga 90", "payee-lat") { editor.locate(it, editor.longitude) }
        Field(editor.longitude, "Bujur −180 hingga 180", "payee-lon") { editor.locate(editor.latitude, it) }
        if (!editor.locationValid) Label("Isi dua koordinat yang valid atau kosongkan keduanya.", 14, color = style.red)
        if (editor.latitude.isNotEmpty() || editor.longitude.isNotEmpty())
            Action("Kosongkan lokasi", full.testTag("payee-place-clear")) { editor.locate("", "") }
        BookChoice("Aturan kategori", "directory-mode", payeeModes, info.mode) {
            editor.describe(info.copy(mode = it))
        }
        when {
            categories.busy -> Label("Memuat kategori…", 14)
            categories.editing -> Label("Selesaikan perubahan kategori dulu.", 14)
            categories.problem != null -> Action("Muat ulang kategori", full) { categories.refresh() }
            else -> {
                val options = categories.rows.orEmpty().filterNot { it.locked }
                var find by remember { mutableStateOf("") }
                val selected = options.find { it.id == info.category }
                Label(selected?.name ?: if (info.category == null) "Tanpa kategori" else "Kategori tidak tersedia", 14)
                Field(find, "Cari kategori", "directory-find") { find = it }
                val matches = options.filter { it.name.contains(find.trim(), true) }
                var limit by remember(find) { mutableIntStateOf(8) }
                CatalogGroup(radioGroup=true){
                    CatalogRow("Tanpa kategori", mode=RowMode.Radio(info.category == null)) {
                        editor.describe(info.copy(category = null))
                    }
                    for (item in matches.take(limit)) CatalogRow(item.name, mode=RowMode.Radio(item.id == info.category),
                        modifier = Modifier.testTag("directory-category-" + item.id)) {
                        editor.describe(info.copy(category = item.id))
                    }
                }
                if (matches.size > limit) Action("Lainnya", full) { limit += 8 }
            }
        }
    } else {
        Field(info.icon.orEmpty(), "Nama ikon, misalnya star", "directory-icon") {
            editor.describe(info.copy(icon = it.takeIf { text -> text.isNotBlank() }))
        }
        if (kind == ServerDirectory.Tag) Field(info.description.orEmpty(), "Deskripsi", "directory-description") {
            editor.describe(info.copy(description = it.takeIf { text -> text.isNotBlank() }))
        }
        if (!info.valid(kind)) Label("Periksa nama ikon (maks. 50 karakter) dan deskripsi (maks. 500).", 14, color = style.red)
    }
}

internal fun directoryGlyph(icon: String?) = when (icon) {
    "star", "sparkles" -> LajurGlyph.Spark
    "home", "house" -> LajurGlyph.Home
    "car" -> LajurGlyph.Vehicle
    "wallet" -> LajurGlyph.Wallet
    "card", "credit-card" -> LajurGlyph.Cards
    "tag" -> LajurGlyph.Tag
    "plane" -> LajurGlyph.Plane
    else -> null
}

@Composable
private fun PayeeMonogram(info: DirectoryInfo) {
    val text = info.initials ?: return
    val background = pigment(info.ink ?: "#4384ce")
    Box(Modifier.padding(start = LajurSpacing.inset).sizeIn(minWidth = 40.dp, minHeight = 40.dp)
        .background(background, CircleShape).padding(LajurSpacing.related), contentAlignment = Alignment.Center) {
        Label(text, 14, true, if (background.luminance() > .179f) Color.Black else Color.White,
            modifier = Modifier.testTag("payee-monogram"), lines = 1)
    }
}
