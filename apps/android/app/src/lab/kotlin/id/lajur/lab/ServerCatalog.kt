package id.lajur.lab

import org.json.JSONObject
import java.io.IOException

/** Bound to one authenticated session. No credentials, raw HTTP errors or endpoints in UI state. */
internal fun interface BookTransport {
    fun exchange(method: String, path: String, body: JSONObject?): String
}

internal enum class ServerProblem { Expired, Forbidden, Missing, Conflict, Invalid, Unavailable, Unconfirmed }

internal class BookRequestFailure(val problem: ServerProblem) : IOException(problem.name)

internal fun httpFailure(status: Int) = BookRequestFailure(when (status) {
    401 -> ServerProblem.Expired
    403 -> ServerProblem.Forbidden
    404 -> ServerProblem.Missing
    409 -> ServerProblem.Conflict
    400, 422 -> ServerProblem.Invalid
    else -> ServerProblem.Unavailable
})

internal enum class ServerDirectory(val path: String, val update: String) {
    Tag("/tags", "PUT"),
    Payee("/payees", "PATCH"),
    Category("/categories", "PUT");

    val maxLength get() = if (this == Tag) 100 else 200
}

internal data class ServerItem(
    val id: String,
    val name: String,
    val color: String? = null,
    val locked: Boolean = false,
    val tagIds: Set<String> = emptySet(),
    val parent: String? = null
)

internal class ServerCatalog(private val transport: BookTransport) {
    private fun parse(kind: ServerDirectory, row: JSONObject): ServerItem {
        val id = row.getString("id")
        check(id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val name = row.getString("name")
        check(name.isNotBlank())
        val color = if (kind == ServerDirectory.Payee) null else
            row.optString("color").takeIf { it.matches(Regex("#[a-fA-F0-9]{6}")) }?.lowercase()
        val tags = row.optJSONArray("defaultTagIds")
        val ids = if (tags == null) emptySet() else List(tags.length()) { tags.getString(it) }.toSet()
        return ServerItem(id, name, color,
            (kind == ServerDirectory.Category && (row.optString("type") != "custom" ||
                row.optString("icon").startsWith("arrow-swap"))), ids,
            if (kind == ServerDirectory.Category && !row.isNull("parentId")) row.getString("parentId") else null)
    }

    fun list(kind: ServerDirectory): List<ServerItem> {
        val rows = JSONObject(transport.exchange("GET", kind.path, null)).getJSONArray("response")
        return List(rows.length()) { parse(kind, rows.getJSONObject(it)) }.also { result ->
            check(result.distinctBy { it.id }.size == result.size)
        }
    }

    fun detail(kind: ServerDirectory, id: String): ServerItem {
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        // This API has no GET /categories/:id.
        if (kind == ServerDirectory.Category) return list(kind).singleOrNull { it.id == id }
            ?: throw BookRequestFailure(ServerProblem.Missing)
        return parse(kind, JSONObject(transport.exchange("GET", "${kind.path}/$id", null))
            .getJSONObject("response")).also { check(it.id == id) }
    }

    // Preflight stale editors, send once and re-read. A lost acknowledgement is never retried.
    fun save(kind: ServerDirectory, before: ServerItem?, input: String, color: String? = null,
        tagIds: Set<String>? = null, parent: String? = before?.parent): List<ServerItem> {
        val name = input.trim()
        if (name.length !in 1..kind.maxLength || name.any { it.isISOControl() }) throw BookRequestFailure(ServerProblem.Invalid)
        if (before?.locked == true) throw BookRequestFailure(ServerProblem.Forbidden)
        if (before != null && kind == ServerDirectory.Tag && coreTag(before.name) && before.name != name)
            throw BookRequestFailure(ServerProblem.Forbidden)
        if (before != null && detail(kind, before.id) != before) throw BookRequestFailure(ServerProblem.Conflict)
        val payload = JSONObject().put("name", name)
        if (parent != before?.parent) {
            if (kind != ServerDirectory.Category || !allowedParent(list(kind), before?.id, parent))
                throw BookRequestFailure(ServerProblem.Invalid)
            payload.put("parentId", parent ?: JSONObject.NULL)
        }
        if (tagIds != null && tagIds != before?.tagIds) {
            if (kind == ServerDirectory.Tag || (kind == ServerDirectory.Category && tagIds.size > 20) ||
                tagIds.any { !it.matches(Regex("[a-zA-Z0-9_-]{1,128}")) })
                throw BookRequestFailure(ServerProblem.Invalid)
            payload.put("defaultTagIds", org.json.JSONArray(tagIds.toList()))
        }
        val chosen = when {
            kind == ServerDirectory.Payee -> null
            color != null -> color.lowercase()
            before == null -> "#0d9488"
            else -> before.color
        }
        if (chosen != null && chosen != before?.color) {
            if (!chosen.matches(Regex("#[0-9a-f]{6}"))) throw BookRequestFailure(ServerProblem.Invalid)
            payload.put("color", chosen)
        }
        return write { acknowledged ->
            val result = if (before == null) transport.exchange("POST", kind.path, payload)
                else transport.exchange(kind.update, "${kind.path}/${before.id}", payload)
            acknowledged()
            val id = before?.id ?: parse(kind, JSONObject(result).getJSONObject("response")).id
            list(kind).also { rows ->
                val saved = rows.single { it.id == id }
                check(saved.parent == parent)
                check(saved.tagIds == (tagIds ?: before?.tagIds.orEmpty()))
                check(saved.name == name && (chosen == null || saved.color == chosen))
            }
        }
    }

    fun remove(kind: ServerDirectory, before: ServerItem): List<ServerItem> {
        if (before.locked || (kind == ServerDirectory.Tag && coreTag(before.name))) throw BookRequestFailure(ServerProblem.Forbidden)
        if (detail(kind, before.id) != before) throw BookRequestFailure(ServerProblem.Conflict)
        return write { acknowledged ->
            transport.exchange("DELETE", "${kind.path}/${before.id}", null)
            acknowledged()
            list(kind).also { check(it.none { row -> row.id == before.id }) }
        }
    }

    private fun write(block: (() -> Unit) -> List<ServerItem>): List<ServerItem> {
        var acknowledged = false
        try {
            return block { acknowledged = true }
        } catch (failure: Exception) {
            // A failing verification GET must not turn a successful write into a safe retry.
            if (failure is BookRequestFailure && failure.problem == ServerProblem.Expired) throw failure
            if (!acknowledged && failure is BookRequestFailure && failure.problem != ServerProblem.Unavailable)
                throw failure
            throw BookRequestFailure(ServerProblem.Unconfirmed)
        }
    }
}

/** Check the entire moved subtree. A missing ancestor or pre-existing loop is unsafe. */
internal fun allowedParent(rows: List<ServerItem>, moving: String?, target: String?): Boolean {
    val byId = rows.associateBy { it.id }
    if (byId.size != rows.size || (moving != null && byId[moving]?.locked != false)) return false
    if (target == null) return true
    if (byId[target]?.locked != false) return false
    var depth = 0
    var current: String? = target
    while (current != null) {
        if (current == moving || ++depth >= CATEGORY_MAX_DEPTH) return false
        val node = byId[current] ?: return false
        current = node.parent
    }
    if (moving == null) return true
    val children = rows.groupBy { it.parent }
    var level = listOf(moving)
    while (level.isNotEmpty()) {
        if (++depth > CATEGORY_MAX_DEPTH) return false
        level = level.flatMap { parent -> children[parent].orEmpty().map { it.id } }
    }
    return true
}
