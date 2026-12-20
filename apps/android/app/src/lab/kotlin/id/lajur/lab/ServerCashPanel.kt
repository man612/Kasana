package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.parseLabAmount
import kotlinx.coroutines.*

internal sealed interface CashAction {
    data class Create(val name: String, val initial: Long) : CashAction
    data class Post(val account: CashAccount, val category: ServerItem, val amount: Long, val note: String) : CashAction
    data class Move(val account: CashAccount, val row: CashRecord, val restore: Boolean) : CashAction
}

/** Retained during activity recreation. No credentials or pending actions on disk. */
internal class CashEditor(transport: BookTransport, private val scope: CoroutineScope, private val expire: () -> Unit) {
    private val server = ServerCash(transport)
    var data by mutableStateOf<CashSnapshot?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<ServerProblem?>(null)
        private set
    var creating by mutableStateOf(false)
        private set
    var posting by mutableStateOf(false)
        private set
    var selected by mutableStateOf<CashAccount?>(null)
    var category by mutableStateOf<ServerItem?>(null)
    var amount by mutableStateOf("")
    var note by mutableStateOf("")
    var income by mutableStateOf(false)
    var review by mutableStateOf<CashAction?>(null)
        private set
    var trash by mutableStateOf(false)
    val editing get() = creating || posting || review != null

    fun reset() {
        selected = null
        category = null
        creating = false
        posting = false
        review = null
        amount = ""
        note = ""
        income = false
    }
    fun close() {
        reset()
        trash = false
        data = null
        error = null
    }
    fun back() {
        if (busy) return
        if (review != null) review = null
        else if (editing || selected != null) reset()
        else trash = false
    }
    fun start(create: Boolean) {
        if (busy || editing || error != null || data == null) return
        val account = selected
        reset()
        creating = create || data?.accounts.isNullOrEmpty()
        posting = !creating
        if (posting) selected = account ?: data?.accounts?.singleOrNull()
    }
    fun draft(): CashAction? {
        val value = parseLabAmount(amount)
        if (creating && note.trim().length in 1..100 && note.none { it.isISOControl() }) {
            return CashAction.Create(note.trim(), if (amount == "0") 0L else value ?: return null)
        }
        if (!posting || value == null || note.length > 1000) return null
        return CashAction.Post(selected ?: return null, category ?: return null,
            if (income) value else -value, note.trim())
    }
    fun preview(action: CashAction) {
        if (error == null && !busy && review == null) review = action
    }
    fun confirm(expected: CashAction) {
        if (review !== expected || error != null || busy) return
        review = null
        run(expected)
    }
    fun reload() = run(null)
    private fun run(action: CashAction?) {
        if (busy || !scope.isActive) return
        busy = true
        error = null
        scope.launch {
            try {
                val after = withContext(Dispatchers.IO) {
                    when (action) {
                        null -> server.load()
                        is CashAction.Create -> server.create(action.name, action.initial)
                        is CashAction.Post -> server.post(action.account, action.category, action.amount, action.note)
                        is CashAction.Move -> server.move(action.account, action.row, action.restore)
                    }
                }
                ensureActive()
                reset()
                data = after
                trash = false
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                ensureActive()
                val reason = (failure as? BookRequestFailure)?.problem ?: ServerProblem.Unavailable
                if (reason == ServerProblem.Expired) expire()
                else {
                    data = null
                    reset()
                    error = reason
                }
            } finally { busy = false }
        }
    }
}

@Composable
private fun CashReview(action: CashAction, editor: CashEditor) {
    val s = style
    val title = when (action) {
        is CashAction.Create -> s("Buat akun tunai", "Create cash account")
        is CashAction.Post -> if (action.amount > 0) s("Catat pemasukan", "Record income") else s("Catat pengeluaran", "Record expense")
        is CashAction.Move -> if (action.restore) s("Pulihkan transaksi", "Restore entry") else s("Pindahkan ke sampah", "Move to trash")
    }
    Label(title, 20, true)
    Card {
        when (action) {
            is CashAction.Create -> {
                Label(action.name, 15, true)
                Label(s.money(action.initial), 23, true)
            }
            is CashAction.Post -> {
                Label(action.account.name + " · " + action.category.name, 15)
                Label(s.money(action.amount, true), 23, true)
                if (action.note.isNotBlank()) Label(action.note, 14)
            }
            is CashAction.Move -> {
                Label(action.account.name, 15)
                Label(s.money(action.row.signed, true), 23, true)
                if (action.row.note.isNotBlank()) Label(action.row.note, 14)
            }
        }
    }
    val removing = action is CashAction.Move && !action.restore
    IntentAction(title, Modifier.fillMaxWidth().testTag("cash-confirm"),
        if (removing) ActionIntent.Destructive else ActionIntent.Primary, true) { editor.confirm(action) }
    Action(s("Kembali", "Back"), Modifier.fillMaxWidth().testTag("cash-back")) { editor.back() }
}

@Composable
private fun CashForm(editor: CashEditor, data: CashSnapshot) {
    val s = style
    val full = Modifier.fillMaxWidth()
    if (editor.creating) {
        Field(editor.note, s("Nama akun", "Account name"), "cash-name") { editor.note = it }
        Label(s("Saldo awal (Rp)", "Opening balance (IDR)"), 14)
    } else {
        CatalogGroup {
            CatalogRow(s("Pengeluaran", "Expense"), selected = !editor.income, modifier = Modifier.testTag("cash-out")) { editor.income = false }
            CatalogRow(s("Pemasukan", "Income"), selected = editor.income, modifier = Modifier.testTag("cash-in")) { editor.income = true }
        }
        Label(s("Akun tunai", "Cash account"), 15, true)
        CatalogGroup {
            for (account in data.accounts) CatalogRow(account.name, s.money(account.balance),
                selected = editor.selected == account) { editor.selected = account }
        }
        Field(editor.note, s("Catatan", "Note"), "cash-note") { editor.note = it }
        Label(s("Nominal (Rp)", "Amount (IDR)"), 14)
    }
    Field(editor.amount, "0", "cash-amount", numeric = true) { editor.amount = it }
    if (!editor.creating) {
        if (editor.category != null)
            Label(s("Kategori terpilih", "Selected category") + " · " + editor.category?.name.orEmpty(), 14)
        if (data.categories.isEmpty()) Label(s("Buat kategori dulu.", "Create a category first."), 14)
        else {
            var filter by remember { mutableStateOf("") }
            Field(filter, s("Cari kategori", "Search categories"), "cash-category-search") { filter = it }
            val matches = data.categories.filter { it.name.contains(filter.trim(), true) }
            var limit by remember(filter) { mutableIntStateOf(6) }
            CatalogGroup {
                matches.take(limit).forEach { row ->
                    CatalogRow(row.name, selected = editor.category == row,
                        modifier = Modifier.testTag("cash-category-" + row.id)) { editor.category = row }
                }
            }
            if (matches.size > limit) Action(s("Lainnya", "More"), full) { limit += 12 }
        }
    }
    val proposal = editor.draft()
    Action(s("Tinjau", "Review"), full.testTag("cash-review"), true, proposal != null) {
        if (proposal != null) editor.preview(proposal)
    }
    Action(s("Batal", "Cancel"), full) { editor.back() }
}

@Composable
internal fun ServerCashPanel(session: DirectorySession, tab: Tab, model: LabModel, panelOpen: Boolean,
    openDirectory: ((ServerDirectory) -> Unit)? = null) {
    val s = style
    val editor = session.cash
    val data = editor.data
    val full = Modifier.fillMaxWidth()
    val review = editor.review
    val account = editor.selected
    BackHandler(!panelOpen && (editor.editing || account != null || editor.trash)) { editor.back() }
    LaunchedEffect(editor, panelOpen) {
        if (!panelOpen && !editor.editing && !session.expired && editor.error == null) editor.reload()
    }
    val scroll = key(tab, editor, editor.editing, review, editor.trash, if (editor.editing) null else account?.id, editor.busy) { rememberScrollState() }
    Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(top = 18.dp, bottom = 122.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Label(s("Server uji · Tunai IDR", "Test server · IDR cash"), 13, true, s.muted)
        Label(when {
            editor.creating -> s("Akun tunai baru", "New cash account")
            editor.posting -> s("Transaksi tunai", "Cash transaction")
            editor.trash && tab == Tab.Journal -> s("Sampah", "Trash")
            else -> s.tab(tab)
        }, 24, true)
        when {
            session.expired -> Label(s("Sesi berakhir.", "Session expired."), 15)
            editor.error != null -> {
                Label(when (editor.error) {
                    ServerProblem.Unconfirmed -> s("Hasil belum pasti. Cek saldo dan jurnal sebelum mencatat lagi.",
                        "Result unknown. Check the balance and journal before entering anything again.")
                    ServerProblem.Conflict -> s("Data berubah. Tinjau saldo terbaru.", "Data changed. Check the balance.")
                    ServerProblem.Forbidden -> s("Akses ditolak.", "Access denied.")
                    ServerProblem.Invalid -> s("Isian ditolak server.", "Server rejected the input.")
                    else -> s("Tidak dapat memuat data.", "Could not load data.")
                }, 14, color = s.red, modifier = Modifier.testTag("cash-error"))
                Action(s("Baca ulang", "Reload"), full.testTag("cash-retry")) { editor.reload() }
            }
            editor.busy || data == null -> Label(s("Memuat data…", "Loading…"), 14)
            review != null -> CashReview(review, editor)
            editor.editing -> CashForm(editor, data)
            else -> {
                val accounts = data.accounts
                val posted = data.posted
                if (tab == Tab.Dashboard || tab == Tab.Accounts) {
                    Card {
                        Label(if (tab == Tab.Accounts && account != null) account.name
                            else s("Saldo akun tunai aktif", "Active cash balance"), 14)
                        val total = accounts.fold(java.math.BigInteger.ZERO) { sum, a -> sum + a.balance.toBigInteger() }
                        Label(if (tab == Tab.Accounts && account != null) s.money(account.balance)
                            else s.grossMoney(total), 26, true, modifier = Modifier.testTag("cash-balance"))
                    }
                    if (tab == Tab.Dashboard) {
                        CatalogGroup {
                            CatalogRow(s("Tag", "Tags")) {
                                if (openDirectory != null) openDirectory(ServerDirectory.Tag)
                                else model.update { copy(panel = Panel.TagDirectory) }
                            }
                            CatalogRow(s("Penerima", "Payees")) {
                                if (openDirectory != null) openDirectory(ServerDirectory.Payee)
                                else model.update { copy(panel = Panel.PayeeDirectory) }
                            }
                            CatalogRow(s("Kategori", "Categories")) {
                                if (openDirectory != null) openDirectory(ServerDirectory.Category)
                                else model.update { copy(panel = Panel.Categories) }
                            }
                        }
                    } else if (account == null) {
                        Action(s("Buat akun tunai", "Create cash account"), full.testTag("cash-create"), true) { editor.start(true) }
                        CatalogGroup {
                            for (a in accounts) CatalogRow(a.name, amount = a.balance,
                                modifier = Modifier.testTag("cash-account-" + a.id)) { editor.selected = a }
                        }
                    } else {
                        Action(s("Semua akun", "All accounts"), full.testTag("cash-accounts")) { editor.reset() }
                    }
                }
                if (tab == Tab.Journal) {
                    Action(if (editor.trash) s("Kembali ke jurnal", "Return to journal") else s("Buka sampah", "Open trash"),
                        full.testTag("cash-trash")) { editor.trash = !editor.trash }
                }
                val removed = tab == Tab.Journal && editor.trash
                val items = when {
                    removed -> data.trash
                    tab == Tab.Accounts -> posted.filter { it.account == account?.id }
                    tab == Tab.Dashboard -> posted.take(5)
                    else -> posted
                }
                if (tab != Tab.Accounts || account != null) {
                    Label(if (removed) s("Transaksi yang bisa dipulihkan", "Restorable transactions")
                        else s("Transaksi tunai sederhana", "Simple cash entries"), 16, true)
                    if (!removed && data.truncated) Label(s("Dari 100 transaksi terbaru.", "From the latest 100 entries."), 13)
                    if (tab == Tab.Analysis) Label(s("Hanya transaksi tunai sederhana di daftar ini.",
                        "Simple cash transactions in this list only."), 13, color = s.muted)
                    if (tab == Tab.Analysis) {
                        val incoming = items.filter { it.signed > 0 }.fold(java.math.BigInteger.ZERO) { n, row -> n + row.signed.toBigInteger() }
                        val spending = items.filter { it.signed < 0 }.fold(java.math.BigInteger.ZERO) { n, row -> n - row.signed.toBigInteger() }
                        Card {
                            Label(s("Masuk", "Income") + " · " + s.grossMoney(incoming), 15, color = s.green)
                            Label(s("Keluar", "Expenses") + " · " + s.grossMoney(spending), 15, color = s.red)
                            Label(s("Selisih", "Net") + " · " + s.grossMoney(incoming - spending), 17, true)
                        }
                    }
                    if (items.isEmpty()) Label(s("Belum ada transaksi.", "No entries yet."), 14)
                    CatalogGroup {
                        for (row in items) {
                            val a = accounts.single { it.id == row.account }
                            val date = row.time.atZone(java.time.ZoneId.systemDefault()).toLocalDate()
                            val name = row.note.ifBlank { data.categories.find { it.id == row.category }?.name ?: a.name }
                            CatalogRow(name, a.name + " · " + s.day(date) + " " + date.year, row.signed,
                                modifier = Modifier.testTag("cash-record-" + row.id))
                            if (tab == Tab.Journal) Action(if (removed) s("Pulihkan", "Restore") else s("Pindah ke sampah", "Move to trash"),
                                full.testTag("cash-move-" + row.id)) { editor.preview(CashAction.Move(a, row, removed)) }
                        }
                    }
                }
                Action(s("Muat ulang", "Reload"), full.testTag("cash-refresh")) { editor.reload() }
            }
        }
    }
}
