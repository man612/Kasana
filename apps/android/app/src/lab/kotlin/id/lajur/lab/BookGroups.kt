package id.lajur.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.*
import org.json.JSONArray
import org.json.JSONObject

internal data class BookGroup(val id: String, val name: String, val parent: String?, val members: Set<String>,
    val managed: Boolean = false)
internal sealed interface GroupEdit {
    data class Save(val old: BookGroup?, val name: String, val parent: String?) : GroupEdit
    data class Delete(val old: BookGroup) : GroupEdit
    data class Member(val group: BookGroup, val account: CashAccount, val add: Boolean) : GroupEdit
}

internal fun groupParentValid(groups: List<BookGroup>, id: String?, parent: String?): Boolean {
    val current = groups.associateBy { it.id }
    val visited = mutableSetOf<String>()
    var cursor = parent
    while (cursor != null) {
        if (cursor == id || !visited.add(cursor)) return false
        val row = current[cursor] ?: return false
        cursor = row.parent
    }
    return true
}

internal class BookGroups(private val http: BookTransport) {
    private val path = "/account-group"
    fun read(): List<BookGroup> {
        val raw = JSONObject(http.exchange("GET", path + "?includeArchived=true", null)).getJSONArray("response")
        val unique = mutableSetOf<String>()
        val used = mutableSetOf<String>()
        fun key(value: String): String {
            check(value.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
            return value
        }
        return List(raw.length()) { i ->
            val row = raw.getJSONObject(i)
            val id = key(row.getString("id"))
            check(unique.add(id))
            val accounts = row.getJSONArray("accounts")
            val members = List(accounts.length()) { key(accounts.getJSONObject(it).getString("id")) }
            check(members.all { used.add(it) })
            BookGroup(id, row.getString("name"), if (row.isNull("parentGroupId")) null else key(row.getString("parentGroupId")),
                members.toSet(), !row.isNull("bankDataProviderConnectionId"))
        }
    }

    fun update(before: List<BookGroup>, book: CashSnapshot, edit: GroupEdit): CashSnapshot {
        val rows = read()
        if (rows.toSet() != before.toSet() || rows.size != before.size) throw BookRequestFailure(ServerProblem.Conflict)
        val books = ServerCash(http)
        val snapshot = books.load()
        if (book.accounts.toSet() != snapshot.accounts.toSet()) throw BookRequestFailure(ServerProblem.Conflict)
        val method: String
        val endpoint: String
        val body: JSONObject?
        when (edit) {
            is GroupEdit.Save -> {
                require(edit.old == null || (edit.old in rows && !edit.old.managed))
                require(edit.name.trim().length in 1..100 && edit.name.none { it.isISOControl() })
                require(groupParentValid(rows, edit.old?.id, edit.parent))
                require(rows.none { it.id != edit.old?.id && it.parent == edit.parent && it.name.equals(edit.name.trim(), true) })
                method = if (edit.old == null) "POST" else "PUT"
                endpoint = edit.old?.let { path + "/" + it.id } ?: path
                body = JSONObject().put("name", edit.name.trim()).put("parentGroupId", edit.parent ?: JSONObject.NULL)
            }
            is GroupEdit.Member -> {
                require(edit.group in rows && !edit.group.managed && edit.account in snapshot.accounts)
                val id = edit.account.id
                require((id in edit.group.members) != edit.add && rows.none { it.managed && id in it.members })
                method = if (edit.add) "POST" else "DELETE"
                endpoint = path + "/" + edit.group.id + if (edit.add) "/add-account/" + id else "/accounts"
                body = if (edit.add) JSONObject() else JSONObject().put("accountIds", JSONArray().put(id))
            }
            is GroupEdit.Delete -> {
                require(edit.old in rows && !edit.old.managed && edit.old.members.isEmpty() && rows.none { it.parent == edit.old.id })
                method = "DELETE"
                endpoint = path + "/" + edit.old.id
                body = null
            }
        }
        var confirmed = false
        try {
            val reply = http.exchange(method, endpoint, body)
            confirmed = true
            val expected = when (edit) {
                is GroupEdit.Save -> {
                    val original = edit.old ?: BookGroup(JSONObject(reply).getJSONObject("response").getString("id"),
                        edit.name.trim(), edit.parent, emptySet())
                    (rows - original) + original.copy(name = edit.name.trim(), parent = edit.parent)
                }
                is GroupEdit.Member -> rows.map {
                    val id = edit.account.id
                    if (it == edit.group && edit.add) it.copy(members = it.members + id)
                    else it.copy(members = it.members - id)
                }
                is GroupEdit.Delete -> rows - edit.old
            }
            check(read().toSet() == expected.toSet())
            return books.load().also {
                check(it.accounts.toSet() == book.accounts.toSet())
                check(it.posted.toSet() == snapshot.posted.toSet())
            }
        } catch (e: Exception) {
            if (e is CancellationException) throw e
            if (e is BookRequestFailure && (e.problem == ServerProblem.Expired ||
                    (!confirmed && e.problem != ServerProblem.Unavailable))) throw e
            throw BookRequestFailure(ServerProblem.Unconfirmed)
        }
    }
}

@Composable
internal fun AccountGroupsPanel(session: DirectorySession, editor: CashEditor, data: CashSnapshot) {
    val full = Modifier.fillMaxWidth()
    var expanded by remember(data) { mutableStateOf(false) }
    CatalogRow(style("Grup rekening","Account groups"),glyph=LajurGlyph.Group,
        modifier=full.testTag("groups"),mode=RowMode.Disclosure(expanded),open={expanded=!expanded})
    if (!expanded) return
    var loaded by remember(data) { mutableStateOf<List<BookGroup>?>(null) }
    var error by remember(data) { mutableStateOf(false) }
    LaunchedEffect(data) {
        try {
            loaded = withContext(Dispatchers.IO) { editor.groups.read() }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e is BookRequestFailure && e.problem == ServerProblem.Expired) session.close() else error = true
        }
    }
    val rows = loaded
    if (rows == null) {
        Label(if (error) "Grup tidak tersedia. Tutup dan buka kembali." else "Memuat grup…", 14)
        return
    }
    var selected by remember(rows) { mutableStateOf<BookGroup?>(null) }
    var creating by remember(rows) { mutableStateOf(false) }
    val group = selected
    if (group == null && !creating) {
        Action("Buat grup", full.testTag("group-create")) { creating = true }
        CatalogGroup {
            for (row in rows) {
                val members = data.accounts.filter { it.id in row.members }
                val parent = rows.find { it.id == row.parent }
                val total = members.fold(java.math.BigInteger.ZERO) { n, a -> n + a.balance.toBigInteger() }
                val title = (parent?.name?.plus(" / ") ?: "") + row.name
                CatalogRow(title, members.size.toString() + " rekening aktif IDR · " + style.grossMoney(total),
                    modifier = Modifier.testTag("group-" + row.id), open = if (row.managed) null else ({ selected = row }))
            }
        }
        return
    }
    fun review(action: GroupEdit) { editor.preview(CashAction.Group(rows, action)) }
    var name by remember(group) { mutableStateOf(group?.name.orEmpty()) }
    var parent by remember(group) { mutableStateOf(group?.parent) }
    Field(name, "Nama grup", "group-name",caption=true) { name = it }
    val parents = rows.filter { !it.managed && groupParentValid(rows, group?.id, it.id) }
    BookChoice("Grup induk", "group-parent", mapOf("" to "Tanpa induk") + parents.associate { it.id to it.name },
        parent.orEmpty()) { parent = it.takeIf { key -> key.isNotEmpty() } }
    val dirty = name.trim() != group?.name || parent != group?.parent
    val duplicate = rows.any { it.id != group?.id && it.parent == parent && it.name.equals(name.trim(), true) }
    if (duplicate) Label("Nama sudah dipakai di tingkat ini.", 14, color = style.red)
    Action("Tinjau grup", full.testTag("group-review"), true, dirty && !duplicate &&
        name.trim().length in 1..100 && name.none { it.isISOControl() }) { review(GroupEdit.Save(group, name, parent)) }
    if (group != null && !dirty) {
        for (account in data.accounts) {
            val prior = rows.find { account.id in it.members }
            val add = prior != group
            Action((if (add) "Masukkan · " else "Keluarkan · ") + account.name,
                full.testTag("group-member-" + account.id), enabled = prior?.managed != true) {
                review(GroupEdit.Member(group, account, add))
            }
        }
        if (group.members.isEmpty() && rows.none { it.parent == group.id })
            Action("Hapus grup kosong", full.testTag("group-delete")) { review(GroupEdit.Delete(group)) }
        else Label("Pindahkan anggota dan subgrup sebelum menghapus grup.", 14)
    }
    Action("Kembali ke grup", full) { selected = null; creating = false }
}
