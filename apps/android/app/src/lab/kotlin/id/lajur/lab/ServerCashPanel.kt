package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import id.lajur.mobile.parseLabAmount
import kotlinx.coroutines.*

internal sealed interface CashAction {
    data class Create(val name: String, val initial: Long, val kind: String) : CashAction
    data class Adjust(val account: CashAccount, val target: Long, val note: String, val date: java.time.LocalDate?) : CashAction
    data class Group(val rows: List<BookGroup>, val edit: GroupEdit) : CashAction
    data class Configure(val account: CashAccount, val opening: Long, val update: AccountSettings) : CashAction
    data class Post(val account: CashAccount, val category: ServerItem, val amount: Long, val note: String,
        val payee: ServerItem? = null, val part: Pair<ServerItem, Long>? = null, val refund: CashRecord? = null, val payment: String, val plan: java.time.Instant?,
        val second: SecondSource? = null) : CashAction
    data class Change(val account: CashAccount, val name: String, val archive: Boolean? = null) : CashAction
    data class Correct(val account: CashAccount, val row: CashRecord, val signed: Long, val note: String,
        val second: SecondSource? = null) : CashAction
    data class Transfer(val order: TransferOrder, val lookup: Boolean = false) : CashAction
    data class Batch(val accounts: List<CashAccount>, val rows: List<CashRecord>, val restore: Boolean) : CashAction
    data class Trash(val picked: List<CashRecord>, val purge: Boolean) : CashAction
    data class TagRows(val tag: ServerItem, val rows: List<CashRecord>, val add: Boolean) : CashAction
    data class Move(val account: CashAccount, val row: CashRecord, val restore: Boolean) : CashAction
}

/** Retained during activity recreation. No credentials or pending actions on disk. */
internal class CashEditor(transport: BookTransport, private val scope: CoroutineScope, private val expire: () -> Unit) {
    private val server = ServerCash(transport, windowed = true)
    val commands get() = server.reviewed
    val groups = BookGroups(transport)
    var home by mutableStateOf(HomeDisplay())
    val layout = if (transport is SessionChannel && transport is ReviewedWire)
        HomeSettings(transport, scope, expire) else null
    var activeTab by mutableStateOf(Tab.Dashboard)
    var data by mutableStateOf<CashSnapshot?>(null)
        private set
    var busy by mutableStateOf(false)
        private set
    var error by mutableStateOf<ServerProblem?>(null)
        private set
    private val channel = transport as? CashCommandChannel
    val transfers = channel != null
    var recovery: TransferRecovery? = null
    var rememberCommand by mutableStateOf(false)
    var filterGeneration by mutableIntStateOf(0)
        private set
    var recovered by mutableStateOf(0 to 0)
        private set
    var unresolved by mutableStateOf(emptySet<String>())
        private set
    var transferMode by mutableStateOf(false)
    var destination by mutableStateOf<CashAccount?>(null)
    var correcting by mutableStateOf<CashRecord?>(null)
    var refund by mutableStateOf<CashRecord?>(null)
    var payee by mutableStateOf<ServerItem?>(null)
    var twoSources by mutableStateOf(false)
    var additional by mutableStateOf<CashAccount?>(null)
    var contribution by mutableStateOf("")
    var split by mutableStateOf(false)
    var partCategory by mutableStateOf<ServerItem?>(null)
    var partAmount by mutableStateOf("")
    var pending by mutableStateOf<TransferOrder?>(null)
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
    var negative by mutableStateOf(false)
    var kind by mutableStateOf("cash")
    var askDiscard by mutableStateOf(false)
        private set
    var planDate by mutableStateOf<String?>(null)
    var payment by mutableStateOf<String?>(null)
    var review by mutableStateOf<CashAction?>(null)
        private set
    var trash by mutableStateOf(false)
    val editing get() = creating || posting || review != null

    fun reset() {
        askDiscard = false
        selected = null
        correcting = null
        refund = null
        payee = null
        split = false
        partCategory = null
        partAmount = ""
        twoSources = false
        additional = null
        contribution = ""
        transferMode = false
        destination = null
        category = null
        creating = false
        posting = false
        review = null
        amount = ""
        note = ""
        income = false
        negative = false
        rememberCommand = false
        payment = null
        planDate = null
        kind = "cash"
    }
    fun close() {
        pending = null
        inspection = null
        layout?.close()
        home = HomeDisplay()
        recovered = 0 to 0
        unresolved = emptySet()
        reset()
        trash = false
        data = null
        error = null
    }
    fun back() {
        if (busy) return
        if (review != null) review = null
        else if (askDiscard) askDiscard = false
        else if (editing && (amount.isNotEmpty() || note.isNotEmpty() || partAmount.isNotEmpty() || twoSources ||
                category != null || payee != null || planDate != null || transferMode || payment != null ||
                negative || kind != "cash")) askDiscard = true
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
    fun revise(account: CashAccount, row: CashRecord, returning: Boolean) {
        val peer = if (!returning && commands != null) data?.paymentPeer(row) else null
        if ((row.protectedDetails && peer == null) || (returning && !row.simple()) || row !in data?.posted.orEmpty() || account.id != row.account || busy || editing) return
        start(false)
        if (!posting) return
        selected = account
        income = returning || row.signed > 0
        amount = kotlin.math.abs(row.signed).toString()
        if (returning) {
            refund = row
            category = data?.categories?.find { it.id == row.category }
            payee = data?.payees?.find { it.id == row.payee }
        } else {
            correcting = row
            note = row.note
            if (peer != null) {
                additional = data?.accounts?.single { it.id == peer.account }
                contribution = (-peer.signed).toString()
            }
        }
    }
    fun draft(): CashAction? {
        val value = parseLabAmount(amount)
        if (creating && note.trim().length in 1..100 && note.none { it.isISOControl() }) {
            val magnitude = if (amount == "0") 0L else value ?: return null
            return CashAction.Create(note.trim(), if (negative) -magnitude else magnitude, kind)
        }
        if (!posting || value == null || note.length > 1000) return null
        if (value !in 1..999_999_999_999L) return null
        val account = selected ?: return null
        val signed = if (income) value else -value
        correcting?.let {
            if (it.shares.isNotEmpty()) {
                val peer = data?.paymentPeer(it) ?: return null
                val other = additional ?: return null
                val part = parseLabAmount(contribution) ?: return null
                if (signed >= 0 || other.id != peer.account || part !in 1..(999_999_999_999L + signed) ||
                    account.id in unresolved || other.id in unresolved || commands == null) return null
                if (signed == it.signed && -part == peer.signed && note.trim() == it.note) return null
                return CashAction.Correct(account, it, signed, note.trim(), SecondSource(other, part))
            }
            if (signed == it.signed && note.trim() == it.note) return null
            if (it.linked && signed != it.signed) return null
            return CashAction.Correct(account, it, signed, note.trim())
        }
        if (transferMode) {
            val other = destination ?: return null
            if (other.id == account.id || !transfers || account.id in unresolved) return null
            return CashAction.Transfer(TransferOrder(account, other, value, note.trim()))
        }
        val main = category ?: return null
        if ((main.tagIds + payee?.tagIds.orEmpty()).size > 20) return null
        if (refund?.let { value > -it.signed } == true) return null
        val part = if (split) {
            val second = partCategory ?: return null
            val n = parseLabAmount(partAmount) ?: return null
            if (second.id == main.id || n !in 1 until value) return null
            second to n
        } else null
        val plan = planDate?.let { day ->
            if (!transfers || refund != null) return null
            plannedTime(day, java.time.ZoneId.systemDefault()) ?: return null
        }
        val other = if (twoSources) {
            if (commands == null || income || split || refund != null || plan != null) return null
            val from = additional ?: return null
            val n = parseLabAmount(contribution) ?: return null
            if (from.id == account.id || n !in 1 until value || from !in data?.accounts.orEmpty()) return null
            if (from.id in unresolved || account.id in unresolved) return null
            SecondSource(from, n)
        } else null
        return CashAction.Post(account, main, signed, note.trim(), payee, part, refund,
            if (transfers) payment ?: refund?.payment ?: account.payment ?: "cash" else "cash", plan, other)
    }
    fun preview(action: CashAction) {
        if (error == null && !busy && review == null) review = action
    }
    fun confirm(expected: CashAction) {
        if (review !== expected || error != null || busy) return
        review = null
        run(expected)
    }
    var inspection by mutableStateOf<CashSnapshot?>(null)
        private set
    fun inspect() {
        if (pending == null || busy || !scope.isActive) return
        busy = true
        inspection = null
        scope.launch {
            try {
                val latest = withContext(Dispatchers.IO) { server.load() }
                ensureActive()
                inspection = latest
            } catch (cancel: CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                if (failure is BookRequestFailure && failure.problem == ServerProblem.Expired) expire()
                else error = ServerProblem.Unavailable
            } finally { busy = false }
        }
    }
    fun reload() = run(pending?.let { CashAction.Transfer(it, true) })
    fun more() {
        if (!editing && pending == null && data?.cursor != null) run(null, nextPage = true)
    }
    private fun run(action: CashAction?, nextPage: Boolean = false) {
        if (busy || !scope.isActive) return
        busy = true
        error = null
        inspection = null
        val marker = recovery
        val remember = rememberCommand
        val prior = data
        scope.launch {
            try {
                val after = withContext(Dispatchers.IO) {
                    commands?.retain = remember
                    when (action) {
                        null -> server.load(if (nextPage) requireNotNull(prior) else null)
                        is CashAction.Adjust -> server.adjust(requireNotNull(prior), action.account, action.target, action.note, action.date)
                        is CashAction.Group -> groups.update(action.rows, requireNotNull(prior), action.edit)
                        is CashAction.Create -> server.create(action.name, action.initial, action.kind)
                        is CashAction.Configure -> server.configure(action.account, action.opening, action.update)
                        is CashAction.Post -> server.post(action.account, action.category, action.amount, action.note,
                            action.payee, action.part, action.refund, action.payment, action.plan, requireNotNull(prior), action.second)
                        is CashAction.Correct -> if (action.second != null)
                            server.correctPayment(requireNotNull(prior), action.row, action.signed, action.second, action.note)
                            else server.correct(action.account, action.row, action.signed, action.note, requireNotNull(prior))
                        is CashAction.Change -> server.updateAccount(action.account, action.name, action.archive)
                        is CashAction.Transfer -> server.transfer(action.order, action.lookup, marker, remember)
                        is CashAction.Batch -> server.moveSelection(requireNotNull(prior), action.rows, action.restore)
                        is CashAction.Trash -> server.resolveTrash(requireNotNull(prior), action.picked, action.purge)
                        is CashAction.TagRows -> server.tagSelection(action.rows, action.tag, action.add, requireNotNull(prior))
                        is CashAction.Move -> if (action.row.simple()) server.moveSelection(
                            requireNotNull(prior), listOf(action.row), action.restore)
                            else server.moveLinked(requireNotNull(prior), action.row, action.restore)
                    }
                }
                val outstanding = if (marker != null && channel != null) withContext(Dispatchers.IO) {
                    marker.reconcile(channel, after, server)
                } else emptySet()
                ensureActive()
                if (prior == null && action == null) layout?.initial { home = it }
                ensureActive()
                unresolved = outstanding
                recovered = commands?.takeOutcome() ?: (0 to 0)
                if (!nextPage) { reset(); filterGeneration++ }
                pending = null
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
                    if (action is CashAction.Transfer && reason == ServerProblem.Unconfirmed) pending = action.order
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
        is CashAction.Adjust -> s("Sesuaikan saldo", "Adjust balance")
        is CashAction.Group -> when (action.edit) {
            is GroupEdit.Delete -> "Hapus grup"
            is GroupEdit.Save -> "Simpan grup"
            is GroupEdit.Member -> "Ubah anggota grup"
        }
        is CashAction.Create -> s("Buat rekening", "Create account")
        is CashAction.Configure -> s("Perbarui rekening", "Update account")
        is CashAction.Change -> when (action.archive) {
            null -> s("Ubah nama akun", "Rename account")
            true -> s("Arsipkan akun", "Archive account")
            false -> s("Aktifkan kembali", "Reactivate account")
        }
        is CashAction.Correct -> s("Koreksi transaksi", "Correct transaction")
        is CashAction.Transfer -> s("Transfer antar akun", "Transfer between accounts")
        is CashAction.Post -> if (action.plan != null) s("Simpan rencana", "Save plan") else if (action.refund != null) s("Catat pengembalian", "Record refund") else if (action.amount > 0) s("Catat pemasukan", "Record income") else s("Catat pengeluaran", "Record expense")
        is CashAction.Trash -> if (action.purge) s("Hapus permanen", "Delete permanently") else s("Pulihkan pilihan", "Restore selection")
        is CashAction.TagRows -> if (action.add) s("Tambahkan label", "Add tag") else s("Lepas label", "Remove tag")
        is CashAction.Batch -> if (action.restore) s("Pulihkan pilihan", "Restore selection") else s("Pindahkan pilihan ke sampah", "Trash selection")
        is CashAction.Move -> if (action.restore) s("Pulihkan transaksi", "Restore entry") else s("Pindahkan ke sampah", "Move to trash")
    }
    PanelHeading(LajurGlyph.Checklist,title,s("Tinjau sebelum mengirim ke server uji","Review before sending to the test server"))
    Card {
        when (action) {
            is CashAction.Create -> {
                Label(action.name, 15, true)
                Label(manualKinds.getValue(action.kind), 14)
                Label(s.money(action.initial), 23, true)
            }
            is CashAction.Adjust -> {
                Label(action.account.name, 16, true)
                Label(s.money(action.account.balance) + " → " + s.money(action.target), 19, true)
                val delta = action.target.toBigInteger() - action.account.balance.toBigInteger()
                Label("Penyesuaian · " + s.grossMoney(delta), 15)
                Label(action.date?.toString() ?: "Hari ini", 14)
                if (action.note.isNotBlank()) Label(action.note, 14)
                Label("Saldo awal tetap. Selisih disimpan sebagai satu catatan penyesuaian.", 14)
            }
            is CashAction.Group -> {
                when (val edit = action.edit) {
                    is GroupEdit.Save -> {
                        Label(edit.name.trim(), 17, true)
                        Label(action.rows.find { it.id == edit.parent }?.name ?: "Tanpa induk", 14)
                    }
                    is GroupEdit.Member -> {
                        Label(edit.account.name, 17, true)
                        val old = action.rows.find { edit.account.id in it.members }?.name ?: "Tanpa grup"
                        Label(old + " → " + if (edit.add) edit.group.name else "Tanpa grup", 15)
                    }
                    is GroupEdit.Delete -> {
                        Label(edit.old.name, 17, true)
                        Label("Grup dihapus permanen. Aturan otomatis terkait dapat dijeda.", 14)
                    }
                }
                Label("Saldo dan mutasi tetap.", 14)
            }
            is CashAction.Configure -> {
                Label(action.account.name, 17, true)
                Label(manualKinds.getValue(action.update.kind), 14)
                Label(s("Saldo awal", "Opening balance") + " · " + s.money(action.opening) + " → " +
                    s.money(action.update.opening), 14)
                val next = action.account.balance.toBigInteger() + action.update.opening.toBigInteger() - action.opening.toBigInteger()
                Label(s("Saldo akhir", "Closing balance") + " · " + s.grossMoney(next), 16, true)
                Label(s("Batas kredit", "Credit limit") + " · " + s.money(action.update.credit), 14)
                Label(action.update.payment?.let { paymentKinds[it] } ?: s("Tanpa metode bawaan", "No default payment"), 14)
            }
            is CashAction.Change -> {
                Label(action.account.name, 15)
                if (action.archive == null) Label(action.name, 18, true)
                if (action.archive == true) Label(s("Arsip mengubah pengelompokan dan keterkaitan akun. Mengaktifkan kembali tidak memulihkan semuanya.",
                    "Archiving changes group membership and links. Reactivating does not restore all links."), 14)
                Label(s.money(action.account.balance), 18, true)
            }
            is CashAction.Correct -> {
                Label(action.account.name, 15)
                Label(s.money(action.row.signed, true) + " → " + s.money(action.signed, true), 18, true)
                action.second?.let { second ->
                    val old = action.row.shares.last().amount
                    Label(second.account.name, 15)
                    Label(s.money(-old, true) + " → " + s.money(-second.amount, true), 18, true)
                    Label(s("Total pengeluaran", "Total expense") + " · " +
                        s.money(old - action.row.signed) + " → " + s.money(second.amount - action.signed), 16, true,
                        modifier = Modifier.testTag("payment-review-total"))
                }
                Label(action.row.note + " → " + action.note, 14)
                if (action.row.pair != null) {
                    val snapshot = requireNotNull(editor.data)
                    val peer = requireNotNull(snapshot.counterpart(action.row))
                    val other = snapshot.accounts.single { it.id == peer.account }
                    Label(other.name + " · " + s.money(peer.signed, true) + " → " + s.money(-action.signed, true), 15, true)
                }
            }
            is CashAction.Transfer -> {
                if (editor.recovery != null) Action(if (editor.rememberCommand)
                    "Simpan nomor bukti sementara · Ya" else "Simpan nomor bukti sementara · Tidak",
                    Modifier.fillMaxWidth().testTag("save-proof")) { editor.rememberCommand = !editor.rememberCommand }
                Label("Jika diaktifkan, Lajur. dapat memeriksa transfer setelah dibuka ulang tanpa menyimpan nominal atau mengirim ulang.", 13)
                Label(action.order.from.name + " → " + action.order.to.name, 16, true)
                Label(s.money(action.order.amount), 23, true)
                if (action.order.note.isNotBlank()) Label(action.order.note, 14)
            }
            is CashAction.Post -> {
                action.plan?.let {
                    Label(it.atZone(java.time.ZoneId.systemDefault()).toLocalDate().toString() +
                        s(" · Saldo belum berubah", " · No balance change"), 15, true)
                }
                Label(paymentKinds[action.payment] ?: action.payment, 14)
                action.payee?.let { Label(it.name, 15, true) }
                action.part?.let { Label(it.first.name + " · " + s.money(it.second), 15) }
                action.refund?.let { Label(it.note + " · " + s.money(it.signed), 15) }
                val tags = action.category.tagIds + action.payee?.tagIds.orEmpty()
                if (tags.isNotEmpty()) Label(s("Label otomatis", "Default tags") + " · " + tags.size, 14)
                Label(action.account.name + " · " + action.category.name, 15)
                action.second?.let {
                    ReceiptField(action.account.name, s.money(action.amount + it.amount))
                    ReceiptField(it.account.name, s.money(-it.amount))
                    Label(s("Total pengeluaran", "Total expense"), 14, true)
                }
                Label(s.money(action.amount, true), 23, true)
                if (action.note.isNotBlank()) Label(action.note, 14)
            }
            is CashAction.Trash -> {
                val shown = requireNotNull(editor.data)
                val legs = shown.expandedTrash(action.picked)
                Label(s("Pilihan yang ditinjau · ", "Reviewed selection · ") +
                    action.picked.size + s(" kelompok, ", " groups, ") + legs.size + s(" mutasi", " entries"), 14, true)
                if (legs.any { it.pair != null }) Label(s("Kedua sisi transfer ikut diproses.",
                    "Both sides of each transfer are included."), 14)
                if (action.purge) Label(s("Tidak dapat dibatalkan. Saldo tidak berubah.",
                    "Cannot be undone. Balances stay the same."), 15, true, color = s.red)
                for ((id, rows) in legs.groupBy { it.account }) {
                    val a = shown.accounts.single { it.id == id }
                    val next = rows.fold(a.balance.toBigInteger()) { total, row -> total + row.signed.toBigInteger() }
                    Label(a.name + " · " + s.money(a.balance) + if (action.purge) "" else " → " + s.grossMoney(next), 15, true)
                    for (row in rows) Label(row.note + " · " + s.money(row.signed, true), 14)
                }
            }
            is CashAction.TagRows -> {
                Label(action.tag.name, 16, true)
                for (row in action.rows) Label(row.note + " · " + s.money(row.signed, true), 14)
            }
            is CashAction.Batch -> {
                Label(action.rows.size.toString() + s(" transaksi", " entries"), 16, true)
                for (row in action.rows) {
                    val name = action.accounts.single { it.id == row.account }.name
                    Label(listOf(name, row.note, s.money(row.signed, true)).filter { it.isNotBlank() }.joinToString(" · "), 14)
                }
            }
            is CashAction.Move -> {
                val shown = requireNotNull(editor.data)
                for (leg in shown.moveGroup(action.row, action.restore)) {
                    Label(shown.accounts.single { it.id == leg.account }.name, 15)
                    Label(s.money(leg.signed, true), 23, true)
                    Label(leg.note, 14)
                }
                if (action.row.linked) Label(s("Kaitan pengembalian ikut berubah.", "Refund link is affected."), 14)
                if (action.row.split) Label(s("Termasuk pembagian kategori.", "Includes category splits."), 14)
            }
        }
    }
    if (editor.commands?.journal != null && (action is CashAction.Configure || action is CashAction.TagRows ||
        action is CashAction.Post || action is CashAction.Adjust ||
        action is CashAction.Correct || action is CashAction.Trash || action is CashAction.Batch || action is CashAction.Move)) {
        Action(if (editor.rememberCommand) s("Kode pemulihan akan disimpan", "Recovery ID will be saved")
            else s("Simpan kode jika koneksi terputus", "Keep an ID if interrupted"),
            Modifier.fillMaxWidth().testTag("save-command")) { editor.rememberCommand = !editor.rememberCommand }
        if (editor.rememberCommand) Label(s("Hanya kode acak sampai hasil dikonfirmasi. Transaksi tidak dikirim ulang.",
            "Only a random ID until confirmed. No automatic resend."), 13)
    }
    var acknowledgement by remember(action) { mutableStateOf("") }
    val irreversible = action is CashAction.Trash && action.purge
    if (irreversible) Field(acknowledgement, s("Ketik HAPUS", "Type DELETE"), "trash-ack") { acknowledgement = it }
    val removing = irreversible || (action is CashAction.Group && action.edit is GroupEdit.Delete) || (action is CashAction.Batch && !action.restore) || (action is CashAction.Move && !action.restore) || (action is CashAction.Change && action.archive == true)
    IntentAction(title, Modifier.fillMaxWidth().testTag("cash-confirm"),
        if (removing) ActionIntent.Destructive else ActionIntent.Primary,
        !irreversible || acknowledgement == s("HAPUS", "DELETE")) { editor.confirm(action) }
    Action(s("Kembali", "Back"), Modifier.fillMaxWidth().testTag("cash-back")) { editor.back() }
}

@Composable
private fun CashForm(editor: CashEditor, data: CashSnapshot) {
    val s = style
    val full = Modifier.fillMaxWidth()
    if (editor.creating) {
        Label(s("Nama rekening","Account name"),14,true)
        Field(editor.note, s("Contoh Kas harian", "For example, Everyday cash"), "cash-name") { editor.note = it }
        if (editor.transfers) {
            BookChoice("Jenis rekening", "create-kind", manualKinds, editor.kind) { editor.kind = it }
            ChoiceCheck(s("Saldo negatif","Negative balance"),editor.negative,full.testTag("opening-sign")) {
                editor.negative = !editor.negative
            }
        }
        Label(s("Saldo awal (Rp)", "Opening balance (IDR)"), 14)
    } else {
        if (editor.correcting != null || editor.refund != null) {
            Label(if (editor.refund != null) s("Pengembalian ke akun asal", "Refund to original account")
                else s("Ubah nominal dan catatan", "Edit amount and note"), 16, true)
            Label(editor.selected?.name.orEmpty(), 14)
        } else {
        if (!editor.twoSources && editor.transfers && data.accounts.size > 1) Action(
            if (editor.transferMode) s("Batal transfer", "Cancel transfer") else s("Transfer", "Transfer"),
            full.testTag("cash-transfer")) {
            editor.transferMode = !editor.transferMode
            editor.planDate = null
            editor.destination = null
        }
        if (!editor.transferMode && !editor.twoSources) CatalogGroup(radioGroup=true){
            CatalogRow(s("Pengeluaran", "Expense"), mode=RowMode.Radio(!editor.income), modifier = Modifier.testTag("cash-out")) { editor.income = false }
            CatalogRow(s("Pemasukan", "Income"), mode=RowMode.Radio(editor.income), modifier = Modifier.testTag("cash-in")) { editor.income = true }
        }
        Label(s("Rekening", "Account"), 15, true)
        CatalogGroup(radioGroup=true){
            for (account in data.accounts) CatalogRow(account.name, s.money(account.balance),
                mode=RowMode.Radio(editor.selected == account), modifier = Modifier.testTag("cash-source-" + account.id)) {
                editor.selected = account
                if (editor.additional == account) editor.additional = null
                editor.payment = null
                if (editor.destination == account) editor.destination = null
            }
        }
        if (editor.transferMode) {
            Label(s("Akun tujuan", "Destination account"), 15, true)
            CatalogGroup(radioGroup=true){
                for (a in data.accounts.filter { it != editor.selected }) CatalogRow(a.name,
                    mode=RowMode.Radio(editor.destination == a), modifier = Modifier.testTag("cash-to-" + a.id)) { editor.destination = a }
            }
        }
        }
        Field(editor.note, s("Catatan", "Note"), "cash-note") { editor.note = it }
        Label(s("Nominal (Rp)", "Amount (IDR)"), 14)
    }
    if (editor.correcting?.linked == true) Label(s("Nominal tertaut pengembalian", "Refund-linked amount") +
        " · " + s.money(requireNotNull(editor.correcting).signed), 14)
    else Field(editor.amount, "0", "cash-amount", numeric = true, amountSize=34) { editor.amount = it }
    if (editor.correcting?.shares?.size == 2) {
        Label(editor.additional?.name.orEmpty() + " · " + s("Nominal (Rp)", "Amount (IDR)"), 14)
        Field(editor.contribution, "0", "cash-edit-second", numeric = true) { editor.contribution = it }
        Label(s("Kedua rekening diperbarui bersamaan.", "Both accounts will be updated together."), 14)
    }
    if (!editor.creating && !editor.transferMode && editor.correcting == null) {
        if (editor.commands != null && !editor.income && !editor.split && editor.refund == null &&
            editor.planDate == null && data.accounts.size > 1) SecondPaymentFields(editor, data.accounts)
        if (!editor.twoSources && editor.transfers && editor.refund == null) {
            Action(if (editor.planDate == null) "Jadwalkan sebagai rencana" else "Batalkan penjadwalan",
                full.testTag("entry-plan")) {
                editor.planDate = if (editor.planDate == null) java.time.LocalDate.now().plusDays(1).toString() else null
            }
            editor.planDate?.let { day ->
                Label("Tanggal rencana · belum mengubah saldo", 14)
                Field(day, "TTTT-BB-HH", "entry-plan-date") { editor.planDate = it }
                if (plannedTime(day, java.time.ZoneId.systemDefault()) == null)
                    Label("Gunakan tanggal yang valid, misalnya 2026-12-24.", 14, color = s.red)
            }
        }
        if (editor.transfers) BookChoice("Pembayaran", "entry-payment", paymentKinds,
            editor.payment ?: editor.refund?.payment ?: editor.selected?.payment ?: "cash") { editor.payment = it }
        if (data.payees.isNotEmpty()) {
            var query by remember { mutableStateOf("") }
            SearchEntry(query, s("Cari penerima (opsional)", "Find payee (optional)"), "cash-payee-search") { query = it }
            editor.payee?.let { payee ->
                Action(payee.name + " ×", full.testTag("cash-clear-payee")) { editor.payee = null }
            }
            if (query.isNotBlank()) CatalogGroup {
                for (item in data.payees.filter { it.name.contains(query.trim(), true) ||
                        it.aliases.values.any { alias -> alias.contains(query.trim(), true) } }.take(12))
                    CatalogRow(item.name, modifier = Modifier.testTag("cash-payee-" + item.id)) {
                        editor.payee = item
                        val suggested = data.categories.find { it.id == item.info.category }
                        if (suggested != null && editor.refund == null && !editor.split &&
                            item.info.mode != "off" && (editor.category == null || item.info.mode == "enforce"))
                            editor.category = suggested
                        query = ""
                    }
            }
        }
        if (editor.category != null)
            Label(s("Kategori terpilih", "Selected category") + " · " + editor.category?.name.orEmpty(), 14)
        if (data.categories.isEmpty()) Label(s("Buat kategori dulu.", "Create a category first."), 14)
        else {
            var filter by remember { mutableStateOf("") }
            SearchEntry(filter, s("Cari kategori", "Search categories"), "cash-category-search") { filter = it }
            val matches = data.categories.filter { it.name.contains(filter.trim(), true) }
            var limit by remember(filter) { mutableIntStateOf(6) }
            CatalogGroup(radioGroup=true){
                matches.take(limit).forEach { row ->
                    CatalogRow(row.name, mode=RowMode.Radio(editor.category == row),
                        modifier = Modifier.testTag("cash-category-" + row.id)) { editor.category = row }
                }
            }
            if (matches.size > limit) Action(s("Lainnya", "More"), full) { limit += 12 }
        }
        if (!editor.twoSources && editor.refund == null && data.categories.size > 1) {
            Action(if (editor.split) s("Hapus pembagian", "Remove split") else s("Bagi dua kategori", "Split between two categories"),
                full.testTag("cash-split")) { editor.split = !editor.split }
            if (editor.split) {
                Label(s("Nominal kategori kedua", "Second category amount"), 14)
                Field(editor.partAmount, "0", "cash-part-amount", numeric = true) { editor.partAmount = it }
                var query by remember { mutableStateOf("") }
                Field(query, s("Kategori kedua", "Second category"), "cash-part-query") { query = it }
                CatalogGroup(radioGroup=true){
                    for (c in data.categories.filter { it != editor.category && it.name.contains(query.trim(), true) }.take(8))
                        CatalogRow(c.name, mode=RowMode.Radio(c == editor.partCategory),
                            modifier = Modifier.testTag("cash-part-" + c.id)) { editor.partCategory = c }
                }
            }
        }
        if ((editor.category?.tagIds.orEmpty() + editor.payee?.tagIds.orEmpty()).size > 20)
            Label(s("Maksimal 20 label.", "Maximum 20 tags."), 14, color = s.red)
    }
    val proposal = editor.draft()
    Action(s("Tinjau", "Review"), full.testTag("cash-review"), true, proposal != null) {
        if (proposal != null) editor.preview(proposal)
    }
    Action(s("Batal", "Cancel"), full.testTag("cash-cancel")) { editor.back() }
}

@Composable
private fun EntryActions(editor: CashEditor, data: CashSnapshot, row: CashRecord, account: CashAccount, removed: Boolean) {
    if (row.protectedDetails) {
        if (!removed && editor.commands != null && data.paymentPeer(row) != null) {
            Action(style("Koreksi kedua rekening", "Correct both accounts"),
                Modifier.fillMaxWidth().testTag("cash-edit-payment")) { editor.revise(account, row, false) }
        } else Label(style("Rincian ini hanya bisa dibaca.", "These details are read-only."), 14)
        return
    }
    // A transfer is acted on once, from its debit side, with both legs available.
    if (row.pair != null && (row.signed >= 0 || runCatching { data.moveGroup(row, removed) }.isFailure)) return
    val s = style
    val full = Modifier.fillMaxWidth()
    Column(full.padding(horizontal = LajurSpacing.item).padding(bottom = LajurSpacing.item),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
        if (!removed) {
            val refundable = row.simple() && row.signed < 0
            @Composable fun edit(modifier: Modifier) {
                Action(s("Koreksi", "Correct"), modifier.testTag("cash-edit-" + row.id)) {
                    editor.revise(account, row, false)
                }
            }
            @Composable fun refund(modifier: Modifier) {
                Action(s("Pengembalian", "Refund"), modifier.testTag("cash-refund-" + row.id)) {
                    editor.revise(account, row, true)
                }
            }
            if (refundable && androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.15f &&
                androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp >= 360) {
                Row(full, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
                    edit(Modifier.weight(1f))
                    refund(Modifier.weight(1.3f))
                }
            } else {
                edit(full)
                if (refundable) refund(full)
            }
        }
        IntentAction(if (removed) s("Pulihkan", "Restore") else s("Pindah ke sampah", "Move to trash"),
            full.testTag("cash-move-" + row.id), if (removed) ActionIntent.Primary else ActionIntent.Secondary, true) {
            if (removed) editor.preview(CashAction.Trash(listOf(row), false))
            else editor.preview(CashAction.Move(account, row, false))
        }
        if (removed) IntentAction(s("Hapus permanen", "Delete permanently"),
            full.testTag("trash-purge-" + row.id), ActionIntent.Destructive, true) {
            editor.preview(CashAction.Trash(listOf(row), true))
        }
    }
}

@Composable
private fun PostedFlowCard(title: String, flow: PostedFlow, partial: Boolean) {
    val s = style
    Card {
        PanelHeading(LajurGlyph.Activity,title,if(partial)s("Cakupan terbatas","Partial coverage")else null)
        BookBalanceAmount(flow.net, 32, Modifier.testTag("cash-flow-net"))
        ValuePair(s.grossMoney(flow.incoming), ink = s.green, size = 15) {
            Label(s("Uang masuk", "Cash in"), 14)
        }
        ValuePair(s.grossMoney(flow.outgoing), ink = s.red, size = 15) {
            Label(s("Uang keluar", "Cash out"), 14)
        }
        Label(s("Tanpa transfer dan rencana. Pengembalian dihitung saat uang diterima.",
            "Excludes transfers and plans. Refunds count when received."), 12, color = s.muted)
        if (partial) Label(s("Hanya transaksi yang termuat dari rekening yang didukung.",
            "Only loaded entries from supported accounts."), 13, true, modifier = Modifier.testTag("flow-scope"))
    }
}

// Bind at the book boundary, outside AnimatedContent. A tab change must
// neither discard a draft nor refetch every account and directory.
@Composable
internal fun BindServerBook(session: DirectorySession, model: LabModel, panelOpen: Boolean) {
    val editor = session.cash
    LaunchedEffect(editor, panelOpen) {
        editor.commands?.let { commands ->
            if (commands.journal == null) commands.journal = TransferRecovery(
                java.io.File(model.getApplication<android.app.Application>().noBackupFilesDir, "book-commands"))
        }
        if (editor.transfers && editor.recovery == null)
            editor.recovery = TransferRecovery(java.io.File(model.getApplication<android.app.Application>().noBackupFilesDir, "receipts"))
        if (!panelOpen && !editor.editing && !session.expired && editor.error == null) editor.reload()
    }
}

@Composable
internal fun ServerCashPanel(session: DirectorySession, tab: Tab, model: LabModel, panelOpen: Boolean,
    openDirectory: ((ServerDirectory) -> Unit)? = null) {
    val s = style
    val calendar by model.bookCalendar.collectAsState()
    val today = calendar.today
    val zone = calendar.zone
    val editor = session.cash
    val data = editor.data
    val full = Modifier.fillMaxWidth()
    val review = editor.review
    val account = editor.selected
    BackHandler(!panelOpen && (editor.editing || account != null || editor.trash)) { editor.back() }
    val removed = tab == Tab.Journal && editor.trash
    var query by remember(editor, tab, removed, account?.id, editor.filterGeneration) { mutableStateOf("") }
    var scopeId by remember(editor, tab, removed, editor.filterGeneration) { mutableStateOf<String?>(null) }
    var criteria by remember(editor, tab, removed, account?.id, editor.filterGeneration) { mutableStateOf(BookFilter()) }
    LaunchedEffect(editor, data) {
        if (data != null && data.accounts.none { it.id == scopeId }) scopeId = null
    }
    val scroll = key(tab, editor, editor.editing, review, editor.trash, if (editor.editing) null else account?.id, editor.busy) { remember { ScrollState(0) } }
    OnScrollHome(scroll) { reduced ->
        if (reduced) scroll.scrollTo(0) else scroll.animateScrollTo(0)
    }
    Column(Modifier.fillMaxSize().padding(bottom = if (openDirectory != null && editor.editing) 0.dp else 104.dp)
        .verticalScroll(scroll).padding(top = 18.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
        Label(s("Server uji · IDR", "Test server · IDR"), 13, true, s.muted)
        Label(when {
            editor.creating -> s("Rekening baru", "New account")
            editor.posting -> s("Transaksi", "Transaction")
            editor.trash && tab == Tab.Journal -> s("Sampah", "Trash")
            else -> s.tab(tab)
        }, 27, true)
        when {
            session.expired -> Label(s("Sesi berakhir.", "Session expired."), 15)
            editor.error != null -> {
                Card {
                    PanelHeading(if(editor.pending!=null)LajurGlyph.Shield else LajurGlyph.Link,
                        when {
                            editor.pending!=null -> s("Periksa status transfer","Check transfer status")
                            editor.error==ServerProblem.Unconfirmed -> s("Hasil belum terkonfirmasi","Unconfirmed result")
                            else -> s("Periksa koneksi dan akses","Check connection and access")
                        })
                    Label(when (editor.error) {
                        ServerProblem.Unconfirmed -> s("Hasil belum pasti. Cek saldo dan jurnal sebelum mencatat lagi.",
                            "Result unknown. Check the balance and journal before entering anything again.")
                        ServerProblem.Conflict -> s("Data berubah. Tinjau saldo terbaru.", "Data changed. Check the balance.")
                        ServerProblem.Forbidden -> s("Akses ditolak.", "Access denied.")
                        ServerProblem.Invalid -> s("Isian ditolak server.", "Server rejected the input.")
                        else -> s("Tidak dapat memuat data.", "Could not load data.")
                    }, 14, color = s.red, modifier = Modifier.testTag("cash-error")
                        .semantics { liveRegion = LiveRegionMode.Polite })
                    Action(if (editor.pending != null) s("Periksa bukti transfer", "Check transfer receipt") else s("Baca ulang", "Reload"), full.testTag("cash-retry"), enabled = !editor.busy) { editor.reload() }
                }
                editor.pending?.let { order ->
                    Action("Lihat saldo dan jurnal", full.testTag("cash-inspect"), enabled = !editor.busy) { editor.inspect() }
                    if (editor.busy) Label("Memuat…", 14)
                    editor.inspection?.let { snapshot ->
                        Label("Hanya baca. Nominal yang sama belum membuktikan transfer ini berhasil.", 14)
                        val accounts = snapshot.accounts.filter { it.id == order.from.id || it.id == order.to.id }
                        for (a in accounts) Label(a.name + " · " + s.money(a.balance), 15, true,
                            modifier = Modifier.testTag("inspection-account-" + a.id))
                        val rows = snapshot.posted.filter { row -> accounts.any { it.id == row.account } }
                        var limit by remember(snapshot) { mutableIntStateOf(10) }
                        for (row in rows.take(limit)) {
                            Label(accounts.single { it.id == row.account }.name + " · " + s.money(row.signed), 14, true,
                                modifier = Modifier.testTag("inspection-entry-" + row.id))
                            Label(row.time.toString() + " · " + row.note, 13)
                        }
                        if (limit < rows.size) Action("Lainnya", full) { limit += 20 }
                        if (snapshot.truncated) Label("Sebagian riwayat belum termuat.", 14)
                    }
                }
            }
            editor.busy || data == null -> Label(s("Memuat data…", "Loading…"), 14)
            review != null -> CashReview(review, editor)
            editor.askDiscard -> {
                Label(s("Buang perubahan yang belum disimpan?", "Discard unsaved changes?"), 17, true)
                Action(s("Lanjut mengisi", "Keep editing"), full.testTag("cash-keep"), true) { editor.back() }
                IntentAction(s("Buang perubahan", "Discard changes"), full.testTag("cash-discard"),
                    ActionIntent.Destructive, true) { editor.reset() }
            }
            editor.editing -> CashForm(editor, data)
            else -> {
                val accounts = data.accounts
                val (saved, cancelled) = editor.recovered
                if (saved + cancelled > 0) Card(Modifier.testTag("command-outcome").semantics { liveRegion = LiveRegionMode.Polite }) {
                    Label(s("Hasil pemeriksaan", "Recovery result"), 16, true)
                    if (saved > 0) Label(s("Tersimpan di server · ", "Recorded by server · ") + saved, 14, true, s.green)
                    if (cancelled > 0) Label(s("Tidak tercatat · ", "Not recorded · ") + cancelled, 14, true)
                    Label(s("Tidak ada transaksi yang dikirim ulang. Periksa jurnal sebelum mencatat lagi.",
                        "Nothing was resubmitted. Check your journal before making another entry."), 13)
                }
                if (editor.unresolved.isNotEmpty()) {
                    Label("Bukti transfer belum cocok. Periksa jurnal lalu muat ulang. Transfer baru dari rekening ini ditahan.", 14,
                        color = s.red, modifier = Modifier.testTag("pending-receipt"))
                    for (a in accounts.filter { it.id in editor.unresolved }) Label(a.name, 14, true)
                }
                val posted = data.posted
                val display = editor.home
                val home = remember(tab, data, display.account) {
                    if (tab == Tab.Dashboard) display.scoped(data) else data
                }
                if (tab == Tab.Dashboard || tab == Tab.Accounts) {
                    Card {
                        val selected = if (tab == Tab.Accounts) account else accounts.find { it.id == display.account }
                        if (home == null) {
                            Label(s("Rekening pilihan tidak tersedia.", "Selected account unavailable."), 15, true)
                            Action(s("Tampilkan semua rekening", "Show all accounts"), full.testTag("home-clear")) {
                                editor.home = display.copy(account = null)
                            }
                            return@Card
                        }
                        PanelHeading(LajurGlyph.Wallet,selected?.name ?: s("Rekening IDR aktif milikmu", "Your active IDR accounts"),
                            if(selected==null)accounts.size.toString()+s(" rekening"," accounts") else null)
                        if (accounts.isEmpty()) {
                            Label(s("Belum ada rekening yang sesuai.", "No eligible accounts."), 16, true)
                        } else if (selected == null || selected in accounts) {
                            BookBalanceAmount(data.serverBalance(selected), 36, Modifier.testTag("cash-balance"))
                        } else Label(s("Rekening berubah. Muat ulang.", "Account changed. Refresh."), 15)
                        if (selected == null && data.excludedAccounts > 0)
                            Label(s("Di luar jumlah ini · ", "Excluded from this total · ") +
                                data.excludedAccounts + s(" rekening", " accounts"), 13, color = s.muted,
                                modifier = Modifier.testTag("cash-scope"))
                    }
                    if (tab == Tab.Dashboard) {
                        HomePreferences(accounts, display, today, editor.layout) {
                            if (editor.home == display) editor.home = it
                        }
                        val plans = remember(home, calendar) { home?.upcoming(today, zone).orEmpty() }
                        for (widget in display.widgets().filterNot { it == "recent" }) key(widget) {
                            if (widget == "flow" && home != null && accounts.isNotEmpty()) {
                                val span = display.period.window(today).observed(today, display.account)
                                if (span == null) Label(s("Periksa periode arus.", "Check flow dates."), 14, color = s.red)
                                else {
                                    val flow = remember(home, zone, span) { home.flowFor(span, zone) }
                                    val title = if (display.period == FlowPeriod()) s.month(java.time.YearMonth.from(today))
                                        else span.from.toString() + " – " + span.through.toString()
                                    PostedFlowCard(s("Arus bersih · ", "Net flow · ") + title,
                                        flow, data.truncated || data.excludedAccounts > 0 || data.excludedEntries > 0)
                                }
                            }
                            if (widget == "plans" && plans.isNotEmpty()) {
                                var detail by remember(home, calendar) { mutableStateOf<CashRecord?>(null) }
                                Label(s("Rencana 7 hari · di luar saldo", "Next 7 days · excluded from balance"),
                                    16, true, modifier = Modifier.testTag("cash-plans"))
                                CatalogGroup {
                                    for (plan in plans) CatalogRow(plan.note.ifBlank { accounts.single { it.id == plan.account }.name },
                                        s.day(plan.time.atZone(zone).toLocalDate()), plan.signed,
                                        modifier = Modifier.testTag("cash-plan-" + plan.id), mode=RowMode.Disclosure(detail==plan)) {
                                        detail = if (detail == plan) null else plan
                                    }
                                }
                                detail?.let { row ->
                                    Card {
                                        Label(accounts.single { it.id == row.account }.name, 16, true,
                                            modifier = Modifier.testTag("plan-detail"))
                                        Label(row.note, 15)
                                        data.categories.find { it.id == row.category }?.let { Label(it.name, 14) }
                                        Label(row.time.atZone(zone).toLocalDate().toString() + " · " +
                                            s.money(row.signed, true), 15)
                                        Label("Saldo tidak berubah saat membuka rencana ini.", 13)
                                    }
                                }
                            }
                        }
                        CatalogGroup {
                            CatalogRow(s("Tag", "Tags"), modifier = Modifier.testTag("book-directory-Tag")) {
                                if (openDirectory != null) openDirectory(ServerDirectory.Tag)
                                else model.update { copy(panel = Panel.TagDirectory) }
                            }
                            CatalogRow(s("Penerima", "Payees"), modifier = Modifier.testTag("book-directory-Payee")) {
                                if (openDirectory != null) openDirectory(ServerDirectory.Payee)
                                else model.update { copy(panel = Panel.PayeeDirectory) }
                            }
                            CatalogRow(s("Kategori", "Categories"), modifier = Modifier.testTag("book-directory-Category")) {
                                if (openDirectory != null) openDirectory(ServerDirectory.Category)
                                else model.update { copy(panel = Panel.Categories) }
                            }
                        }
                    } else if (account == null) {
                        Action(if (editor.transfers) s("Buat rekening", "Create account") else s("Buat akun tunai", "Create cash account"), full.testTag("cash-create"), true) { editor.start(true) }
                        CatalogGroup {
                            Column(Modifier.fillMaxWidth().padding(horizontal = LajurSpacing.inset)) {
                                accounts.forEachIndexed { index, a ->
                                    if (index > 0) Hairline()
                                    BookAccountLine(a.name, manualKinds[a.kind] ?: a.kind, a.balance,
                                        "cash-account-" + a.id, { editor.selected = a }) {
                                        LedgerGlyph(if (a.kind == "credit-card") LajurGlyph.Cards else LajurGlyph.Wallet)
                                    }
                                }
                            }
                        }
                        if (data.received.isNotEmpty()) ReceivedAccounts(session, data.received)
                        AccountPlanSummary(data, null, calendar) { editor.selected = it }
                        if (editor.transfers) AccountGroupsPanel(session, editor, data)
                        if (data.archived.isNotEmpty()) {
                            Label(s("Diarsipkan", "Archived"), 15, true)
                            for (a in data.archived) Action(a.name + " · " + s("Aktifkan", "Reactivate"),
                                full.testTag("cash-activate-" + a.id)) { editor.preview(CashAction.Change(a, a.name, false)) }
                        }
                    } else {
                        data.opening[account.id]?.let { initial ->
                            Label(s("Saldo awal", "Opening balance") + " · " + s.money(initial), 14,
                                modifier = Modifier.testTag("cash-opening"))
                            if (editor.transfers) AccountFields(editor, account, initial)
                            val delta = account.balance.toBigInteger() - initial.toBigInteger()
                            Label(s("Perubahan saldo", "Balance change") + " · " + s.grossMoney(delta), 14)
                        }
                        if (editor.transfers) BalanceAdjustmentFields(editor, account, data)
                        AccountPlanSummary(data, account, calendar) { editor.selected = it }
                        var rename by remember(account) { mutableStateOf(account.name) }
                        Field(rename, s("Nama akun", "Account name"), "cash-rename") { rename = it }
                        Action(s("Ubah nama", "Rename"), full.testTag("cash-change"),
                            enabled = rename.trim() != account.name && rename.trim().length in 1..100 && rename.none { it.isISOControl() }) {
                            editor.preview(CashAction.Change(account, rename.trim()))
                        }
                        Action(s("Arsipkan", "Archive"), full.testTag("cash-archive")) {
                            editor.preview(CashAction.Change(account, account.name, true))
                        }
                        Action(s("Semua akun", "All accounts"), full.testTag("cash-accounts")) { editor.reset() }
                    }
                }
                if (tab == Tab.Journal) {
                    if(editor.trash) PanelHeading(LajurGlyph.Trash,s("Catatan terhapus","Deleted entries"),
                        s("Tinjau pilihan sebelum memulihkan atau menghapus permanen.","Review the selection before restoring or permanently deleting."))
                    if(editor.trash)BareAction(s("Kembali ke jurnal","Return to journal"),full.testTag("cash-trash")){editor.trash=false}
                    else CatalogRow(s("Sampah","Trash"),glyph=LajurGlyph.Trash,modifier=full.testTag("cash-trash"),
                        open={editor.trash=true})
                }
                if (tab == Tab.Journal) {
                    if (accounts.isNotEmpty()) {
                        Label(s("Saldo rekening aktif", "Active accounts") + " · " + s.grossMoney(data.serverBalance(null)),
                            15, true, modifier = Modifier.testTag("journal-total"))
                        if (data.excludedAccounts > 0) Label(s("Di luar saldo IDR · ", "Excluded from IDR balance · ") +
                            data.excludedAccounts + s(" rekening", " accounts"), 13, color = s.muted)
                    } else Label(s("Belum ada rekening IDR yang sesuai.", "No eligible IDR accounts."), 15)
                    SearchEntry(query, s("Cari transaksi", "Search entries"), "journal-find") { query = it }
                    if (accounts.size > 1) CatalogGroup(radioGroup=true){
                        CatalogRow(s("Semua akun", "All accounts"), mode=RowMode.Radio(scopeId == null),
                            modifier = Modifier.testTag("journal-all")) { scopeId = null }
                        for (a in accounts) CatalogRow(a.name, amount = a.balance, mode=RowMode.Radio(scopeId == a.id),
                            modifier = Modifier.testTag("journal-scope-" + a.id)) { scopeId = a.id }
                    }
                }
                val canFilter = tab == Tab.Journal || (tab == Tab.Accounts && account != null)
                if (removed && data.excludedTrashGroups > 0) {
                    Label(s("Di luar tampilan ini · ", "Outside this view · ") + data.excludedTrashGroups +
                        s(" kelompok. Transaksi tersebut tidak ikut dipulihkan atau dihapus.",
                            " groups. They will not be restored or permanently deleted."),
                        14, true, modifier = Modifier.testTag("trash-scope"))
                }
                if (canFilter) BookFilterFields(data, removed, criteria, today) { criteria = it }
                val sourceRows = when {
                    removed -> data.trash
                    tab == Tab.Accounts -> posted.filter { it.account == account?.id }
                    tab == Tab.Dashboard -> home?.posted.orEmpty().take(5)
                    else -> posted
                }
                val items = remember(sourceRows, query, scopeId, data, criteria, zone) {
                    val filter = query.trim()
                    val payees = data.payees.associate { it.id to it.name }
                    val categories = data.categories.associate { it.id to it.name }
                    sourceRows.filter { row ->
                        criteria.accepts(row, zone) && (scopeId == null || scopeId == row.account) &&
                            (filter.isEmpty() || row.note.contains(filter, true) ||
                            categories[row.category].orEmpty().contains(filter, true) ||
                            payees[row.payee].orEmpty().contains(filter, true))
                    }
                }
                if ((tab != Tab.Accounts || account != null) &&
                    (tab != Tab.Dashboard || (display.recent && home != null))) {
                    if(tab!=Tab.Analysis)Label(if (removed) s("Transaksi yang bisa dipulihkan", "Restorable transactions")
                        else s("Riwayat transaksi", "Account activity"), 16, true)
                    if (canFilter && criteria.valid && (criteria != BookFilter() || query.isNotBlank() ||
                            scopeId != null || account != null)) {
                        val delta = items.fold(java.math.BigInteger.ZERO) { n, row -> n + row.signed.toBigInteger() }
                        Label(items.size.toString() + " mutasi · " + s.grossMoney(delta), 15, true,
                            modifier = Modifier.testTag("filtered-net"))
                        Label(if (removed) "Nilai baris dalam sampah. Pemulihan transfer menyertakan kedua sisi."
                            else s("Total ini hanya untuk transaksi yang tampil, termasuk transfer. Saldo rekening tetap.",
                                "Includes transfers in this view. Account balances stay the same."), 13)
                    }
                    if (!removed && data.cursor != null) {
                        Label(s("Sebagian riwayat sudah dimuat. Filter berlaku pada baris yang dimuat.",
                            "Partial history. Filters apply to loaded rows."), 13)
                        Action(s("Muat riwayat sebelumnya", "Load earlier history"), full.testTag("history-next")) { editor.more() }
                    } else if (!removed && data.truncated) Label(s("Riwayat dibatasi 10.000 entri.", "Limited to 10,000 entries."), 13)
                    if (!removed) Label(if (data.excludedEntries > 0)
                        s("Sebagian riwayat di luar cakupan · ", "History outside this view · ") + data.excludedEntries +
                            s(" baris", " rows")
                        else s("Hanya transaksi dari rekening aktif yang didukung.", "Supported active account entries only."),
                        13, color = s.muted, modifier = Modifier.testTag("history-scope"))
                    if (tab == Tab.Analysis && accounts.isNotEmpty()) {
                        PostedFlowCard(s("Arus kas bersih · data yang dimuat", "Net cash flow · loaded history"),
                            remember(items) { items.postedFlow() },
                            data.truncated || data.excludedAccounts > 0 || data.excludedEntries > 0)
                    }
                    if (items.isEmpty() && criteria.valid) Label(if (criteria != BookFilter() || query.isNotBlank())
                        s("Tidak ada hasil.", "No matches.")
                        else if (data.excludedEntries > 0 || data.truncated || removed)
                            s("Tidak ada transaksi dalam tampilan ini.", "No entries in this view.")
                        else s("Belum ada transaksi.", "No entries yet."), 14)
                    if (removed && items.isNotEmpty() && (items.size > 1 || criteria != BookFilter() || query.isNotBlank() || scopeId != null)) {
                        val reviewed = items.distinctBy { it.pair?.let { key -> "pair-" + key } ?: it.id }
                        Action(s("Pulihkan hasil filter", "Restore matching entries") + " · " + reviewed.size,
                            full.testTag("trash-restore-results"), enabled = reviewed.size <= 500) {
                            editor.preview(CashAction.Trash(reviewed, false))
                        }
                        Action(s("Hapus permanen hasil filter", "Purge matching entries") + " · " + reviewed.size,
                            full.testTag("trash-purge-results"), enabled = reviewed.size <= 500) {
                            editor.preview(CashAction.Trash(reviewed, true))
                        }
                        if (reviewed.size > 500) Label(s("Persempit filter hingga 500 entri.",
                            "Narrow the filter to 500 entries."), 14)
                    }
                    var choosing by remember(items, removed) { mutableStateOf(false) }
                    var ids by remember(items, removed) { mutableStateOf(emptySet<String>()) }
                    if (tab == Tab.Journal && items.any { it.simple() }) {
                        Action(if (choosing) s("Batal memilih", "Cancel selection") else s("Pilih beberapa", "Select multiple"),
                            full.testTag("cash-select")) { choosing = !choosing; ids = emptySet() }
                        if (choosing) {
                            val selected = items.filter { it.id in ids }
                            Action(s("Tinjau pilihan", "Review selection") + " · " + ids.size + "/20",
                                full.testTag("cash-batch"), true, selected.isNotEmpty()) {
                                if (removed) editor.preview(CashAction.Trash(selected, false))
                                else editor.preview(CashAction.Batch(accounts, selected, false))
                            }
                            if (!removed && selected.isNotEmpty() && data.tags.isNotEmpty()) {
                                var find by remember { mutableStateOf("") }
                                Field(find, s("Cari label", "Find tag"), "batch-tag-find") { find = it }
                                for (tag in data.tags.filter { it.name.contains(find.trim(), true) }.take(8)) {
                                    if (selected.any { tag.id !in it.tags }) Action(s("Tambahkan ", "Add ") + tag.name,
                                        full.testTag("batch-add-" + tag.id),
                                        enabled = selected.all { tag.id in it.tags || it.tags.size < 20 }) {
                                        editor.preview(CashAction.TagRows(tag, selected, true))
                                    }
                                    if (selected.any { tag.id in it.tags }) Action(s("Lepas ", "Remove ") + tag.name,
                                        full.testTag("batch-remove-" + tag.id)) {
                                        editor.preview(CashAction.TagRows(tag, selected, false))
                                    }
                                }
                            }
                        }
                    }
                    var shown by remember(items) { mutableIntStateOf(25) }
                    val grouped = !removed && (tab == Tab.Journal || tab == Tab.Accounts)
                    val days = remember(items, zone, grouped) {
                        if (grouped) items.byBookDay(zone) else emptyMap()
                    }
                    val visible = remember(days, items, grouped, shown) {
                        if (grouped) days.values.asSequence().flatten().take(shown).toList() else items.take(shown)
                    }
                    if (grouped && days.isNotEmpty()) Label(s(
                        "Arus harian mengikuti hasil filter, termasuk baris yang belum dibuka. Transfer dikecualikan.",
                        "Daily flow covers filtered results, including collapsed rows. Transfers are excluded."), 13, color = s.muted)
                    var detail by remember(editor, data, items, choosing, removed) { mutableStateOf<String?>(null) }
                    BackHandler(detail != null && !panelOpen) { detail = null }
                    @Composable fun Record(row:CashRecord) {
                        val a=accounts.single { it.id==row.account }
                        ServerJournalRecord(data, row, a, row.time.atZone(zone), !removed, removed, recent=tab==Tab.Dashboard,
                            expanded = detail == row.id, choosing = choosing,
                            picked = row.id in ids, atLimit = ids.size >= 20, open = {
                                if (choosing && row.simple()) {
                                    ids = if (row.id in ids) ids - row.id else if (ids.size < 20) ids + row.id else ids
                                } else if (!choosing) detail = if (detail == row.id) null else row.id
                            }) {
                            if (!choosing && (tab == Tab.Journal || tab == Tab.Accounts && account != null))
                                EntryActions(editor, data, row, a, removed)
                        }
                    }
                    if(removed) CatalogGroup {
                        visible.forEachIndexed { i,row -> key(row.id) {
                            if(i>0) Hairline()
                            Record(row)
                        } }
                    } else if(tab==Tab.Dashboard) RecentReceipt(visible,{it.id}) { Record(it) }
                    else ReceiptPages(visible,{it.id},{it.time.atZone(zone).toLocalDate()},heading={day,link ->
                        val dayRows=days[day]
                        val net=remember(dayRows){dayRows?.postedFlow()?.net}
                        JournalDayHeading(day,today,net,dayRows?.size ?: 0,dayRows?.all{it.pair!=null}==true,
                            slip=true,binding=link)
                    }) { _,row -> Record(row) }
                    if (items.size > shown) Action(s("Lainnya", "More"), full.testTag("cash-more")) { shown += 25 }
                }
                Action(s("Muat ulang", "Reload"), full.testTag("cash-refresh")) { editor.reload() }
            }
        }
    }
}
