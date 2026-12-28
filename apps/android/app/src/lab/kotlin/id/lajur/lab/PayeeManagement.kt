package id.lajur.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.json.JSONArray
import org.json.JSONObject

internal data class IgnoredPayee(val id: String, val name: String, val normalized: String)
internal sealed interface PayeeBatch {
    data class Modes(val mode: String) : PayeeBatch
    data class Delete(val rows: List<ServerItem>, val ignore: Boolean) : PayeeBatch
    data class Ignore(val raw: String) : PayeeBatch
    data class Allow(val row: IgnoredPayee) : PayeeBatch
}

internal class PayeeManagement(private val http: BookTransport) {
    private val path = "/payees/ignored-names"
    private fun parse(row: JSONObject): IgnoredPayee {
        val id = row.getString("id")
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val normalized = row.getString("normalizedName")
        return IgnoredPayee(id, if (row.isNull("rawSample")) normalized else row.getString("rawSample"), normalized)
    }
    fun ignored(): List<IgnoredPayee> {
        val rows = JSONObject(http.exchange("GET", path, null)).getJSONArray("response")
        return List(rows.length()) { parse(rows.getJSONObject(it)) }.also {
            check(it.distinctBy { row -> row.id }.size == it.size)
        }
    }

    fun apply(shown: List<ServerItem>, change: PayeeBatch): List<ServerItem> {
        val catalog = ServerCatalog(http)
        val kind = ServerDirectory.Payee
        val before = catalog.list(kind)
        if (before.toSet() != shown.toSet() || before.size != shown.size)
            throw BookRequestFailure(ServerProblem.Conflict)
        val ids = if (change is PayeeBatch.Delete) change.rows.map { it.id }.toSet() else emptySet()
        if (change is PayeeBatch.Delete)
            require(ids.size in 1..2000 && ids.size == change.rows.size && before.containsAll(change.rows))
        if (change is PayeeBatch.Modes) require(change.mode in payeeModes && before.isNotEmpty())
        if (change is PayeeBatch.Ignore) require(change.raw.isNotBlank() && change.raw.length <= 500 &&
            change.raw.none { it.isISOControl() })
        if (change is PayeeBatch.Allow && change.row !in ignored()) throw BookRequestFailure(ServerProblem.Conflict)
        val books = ServerCash(http)
        val book = if (change is PayeeBatch.Delete) books.load() else null
        if (book != null && (book.truncated || book.payees.toSet() != before.toSet()))
            throw BookRequestFailure(ServerProblem.Conflict)
        var acknowledged = false
        try {
            val payload = JSONObject()
            val response = when (change) {
                is PayeeBatch.Modes -> {
                    if (http is ReviewedWire) payload.put("reviewed", JSONArray().also { list ->
                        shown.forEach { list.put(it.payeeReview()) }
                    })
                    http.exchange("PATCH", "/payees/bulk-categorization-mode", payload.put("mode", change.mode))
                }
                is PayeeBatch.Delete -> http.exchange("POST", "/payees/bulk-delete",
                    payload.put("ids", JSONArray(ids.toList())).put("ignoreFuture", change.ignore))
                // Never force deletion of a payee or alias when adding an ignored name.
                is PayeeBatch.Ignore -> http.exchange("POST", path, payload.put("rawName", change.raw).put("force", false))
                is PayeeBatch.Allow -> http.exchange("DELETE", path + "/" + change.row.id, null)
            }
            acknowledged = true
            val after = catalog.list(kind)
            when (change) {
                is PayeeBatch.Modes -> {
                    check(after.toSet() == before.map { it.copy(info = it.info.copy(mode = change.mode)) }.toSet())
                }
                is PayeeBatch.Delete -> {
                    check(JSONObject(response).getJSONObject("response").getInt("deletedCount") == ids.size)
                    check(after.toSet() == before.filterNot { it.id in ids }.toSet())
                    val original = requireNotNull(book)
                    val latest = books.load()
                    check(original.accounts.toSet() == latest.accounts.toSet())
                    fun unlinked(rows: List<CashRecord>) = rows.map {
                        if (it.payee in ids) it.copy(payee = null) else it
                    }.toSet()
                    check(unlinked(original.posted) == latest.posted.toSet())
                    check(unlinked(original.plans) == latest.plans.toSet())
                }
                is PayeeBatch.Ignore -> check(parse(JSONObject(response).getJSONObject("response")) in ignored())
                is PayeeBatch.Allow -> check(ignored().none { it.id == change.row.id })
            }
            return after
        } catch (e: Exception) {
            if (e is java.util.concurrent.CancellationException) throw e
            if (e is BookRequestFailure && (e.problem == ServerProblem.Expired ||
                    (!acknowledged && e.problem != ServerProblem.Unavailable))) throw e
            throw BookRequestFailure(ServerProblem.Unconfirmed)
        }
    }
}

@Composable
internal fun PayeeManagementPanel(editor: DirectorySession.DirectoryEditor, rows: List<ServerItem>) {
    val full = Modifier.fillMaxWidth()
    var expanded by remember { mutableStateOf(editor.ignored != null) }
    CatalogRow(style("Kelola penerima","Manage payees"),glyph=LajurGlyph.Sliders,
        modifier=full.testTag("manage-payees"),mode=RowMode.Disclosure(expanded),open={expanded=!expanded})
    if (!expanded) return
    var pending by remember { mutableStateOf<PayeeBatch?>(null) }
    val action = pending
    androidx.activity.compose.BackHandler(expanded && !editor.busy) {
        if(pending!=null)pending=null else expanded=false
    }
    if (action != null) {
        when (action) {
            is PayeeBatch.Delete -> {
                Label("Transaksi tetap ada. Kaitan penerima dan alias dihapus. Aturan otomatis terkait dapat dijeda.", 14)
                if (action.ignore) Label("Nama dan alias juga akan diabaikan saat impor.", 14)
                for (row in action.rows) Label(row.name, 15, true)
            }
            is PayeeBatch.Modes -> Label("Ubah aturan seluruh penerima di server ke " +
                payeeModes.getValue(action.mode) + "? Saat ini ada " + rows.size + " penerima.", 15)
            is PayeeBatch.Ignore -> Label("Abaikan saat impor · " + action.raw, 15)
            is PayeeBatch.Allow -> Label("Izinkan pencocokan kembali · " + action.row.name, 15)
        }
        val confirm=when(action){
            is PayeeBatch.Delete -> style("Hapus penerima","Delete payees")+" · "+action.rows.size
            is PayeeBatch.Modes -> style("Terapkan ke semua","Apply to all")
            is PayeeBatch.Ignore -> style("Abaikan nama","Ignore name")
            is PayeeBatch.Allow -> style("Izinkan pencocokan","Allow matching")
        }
        IntentAction(confirm, full.testTag("manage-confirm"),
            if (action is PayeeBatch.Delete) ActionIntent.Destructive else ActionIntent.Primary, true) {
            editor.manage(rows, action)
        }
        Action("Batal", full.testTag("manage-cancel")) { pending = null }
        return
    }
    Action("Nama yang diabaikan", full.testTag("manage-ignored")) { editor.loadIgnored() }
    editor.ignored?.let { list ->
        var name by remember { mutableStateOf("") }
        Field(name, "Nama untuk diabaikan", "ignored-name") { name = it }
        Action("Abaikan saat impor", full.testTag("ignored-add"),
            enabled = name.trim().length in 1..500 && name.none { it.isISOControl() }) {
            pending = PayeeBatch.Ignore(name.trim())
        }
        if (list.isEmpty()) Label("Belum ada nama yang diabaikan.", 14)
        var limit by remember { mutableIntStateOf(15) }
        for (item in list.take(limit)) Action("Izinkan · " + item.name, full.testTag("ignored-allow-" + item.id)) {
            pending = PayeeBatch.Allow(item)
        }
        if (limit < list.size) Action("Nama lainnya", full) { limit += 15 }
    }
    if (rows.isEmpty()) return
    BookChoice("Aturan untuk semua", "manage-mode", payeeModes, "") { pending = PayeeBatch.Modes(it) }
    var deleting by remember { mutableStateOf(false) }
    CatalogRow(style("Pilih penerima untuk dihapus","Choose payees to delete"),
        modifier=full.testTag("manage-delete"),mode=RowMode.Disclosure(deleting),open={deleting=!deleting})
    androidx.activity.compose.BackHandler(deleting){deleting=false}
    if (!deleting) return
    var selected by remember { mutableStateOf(emptySet<ServerItem>()) }
    var ignore by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf("") }
    SearchEntry(filter, "Cari penerima", "manage-query") { filter = it }
    val matches = rows.filter { it.name.contains(filter.trim(), true) }
    var limit by remember(filter) { mutableIntStateOf(10) }
    CatalogGroup {
        for (item in matches.take(limit)) CatalogRow(item.name, mode=RowMode.Check(item in selected),
            modifier = Modifier.testTag("manage-pick-" + item.id)) {
            if (item in selected) selected = selected - item
            else if (selected.size < 2000) selected = selected + item
        }
    }
    if (limit < matches.size) Action("Lainnya", full) { limit += 10 }
    ChoiceCheck(style("Abaikan saat impor","Ignore on import"),ignore,full.testTag("manage-ignore")){ignore=!ignore}
    Action("Tinjau " + selected.size + " penerima", full.testTag("manage-review"), enabled = selected.isNotEmpty()) {
        pending = PayeeBatch.Delete(selected.toList(), ignore)
    }
}
