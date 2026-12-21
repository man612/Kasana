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

internal val payeeModes = mapOf("enforce" to "Terapkan", "hint" to "Sarankan", "off" to "Nonaktif")

internal data class PayeePoint(val lat: Double, val lon: Double) {
    init { require(lat in -90.0..90.0 && lon in -180.0..180.0) }
    fun json() = JSONObject().put("latitude", lat).put("longitude", lon)
    companion object {
        fun read(latitude: String, longitude: String): PayeePoint? {
            val lat = latitude.trim().replace(',', '.').toDoubleOrNull() ?: return null
            val lon = longitude.trim().replace(',', '.').toDoubleOrNull() ?: return null
            if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
            return PayeePoint(lat, lon)
        }
    }
}

internal data class DirectoryInfo(
    val icon: String? = null, val description: String? = null, val category: String? = null,
    val mode: String = "enforce", val point: PayeePoint? = null,
    val initials: String? = null, val ink: String? = null
) {
    fun fields() = mapOf("icon" to icon, "description" to description,
        "defaultCategoryId" to category, "categorizationMode" to mode,
        "logoInitials" to initials, "logoColor" to ink)

    fun validLogo() = if (initials == null) ink == null else
        initials.isNotBlank() && initials == initials.trim() && initials.none { it.isISOControl() } &&
            initials.codePointCount(0, initials.length) <= 16 &&
            java.text.BreakIterator.getCharacterInstance(java.util.Locale.ROOT).run {
                setText(initials)
                next(3) == java.text.BreakIterator.DONE
            } &&
            (ink == null || ink.matches(Regex("#[a-f0-9]{6}")))

    fun valid(kind: ServerDirectory) = when (kind) {
        ServerDirectory.Payee -> icon == null && description == null && validLogo() && mode in payeeModes &&
            (category == null || category.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        else -> initials == null && ink == null && point == null && category == null && mode == "enforce" && icon.orEmpty().length <= 50 &&
            icon?.startsWith("arrow-swap") != true && (kind == ServerDirectory.Tag || description == null) &&
            description.orEmpty().length <= 500
    }
}

internal data class ServerItem(
    val id: String,
    val name: String,
    val color: String? = null,
    val locked: Boolean = false,
    val tagIds: Set<String> = emptySet(),
    val parent: String? = null,
    val aliases: Map<String, String> = emptyMap(),
    val info: DirectoryInfo = DirectoryInfo()
)

internal fun ServerItem.payeeReview(includeReferences: Boolean = false): JSONObject {
    val result = JSONObject().put("id", id).put("name", name).put("mode", info.mode)
    if (includeReferences) result.put("category", info.category ?: JSONObject.NULL)
        .put("aliases", org.json.JSONArray(aliases.keys.sorted()))
        .put("tags", org.json.JSONArray(tagIds.sorted()))
    return result
}

internal data class PayeeTotals(val count: Int, val net: java.math.BigDecimal, val first: java.time.Instant?,
    val last: java.time.Instant?, val category: String?)

internal class ServerCatalog(private val transport: BookTransport) {
    fun totals(payee: ServerItem): PayeeTotals? {
        require(payee.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val item = JSONObject(transport.exchange("GET", "/payees/" + payee.id, null)).getJSONObject("response")
        if (parse(ServerDirectory.Payee, item) != payee) throw BookRequestFailure(ServerProblem.Conflict)
        if (item.isNull("stats")) return null
        val stats = item.getJSONObject("stats")
        if (stats.getString("payeeId") != payee.id) throw BookRequestFailure(ServerProblem.Conflict)
        fun time(key: String) = if (stats.isNull(key)) null else java.time.Instant.parse(stats.getString(key))
        val count = stats.getInt("transactionCount")
        check(count >= 0)
        return PayeeTotals(count, stats.get("netFlowRef").toString().toBigDecimal(),
            time("firstSeenAt"), time("lastSeenAt"), if (stats.isNull("topCategoryId")) null else stats.getString("topCategoryId"))
    }

    private fun parse(kind: ServerDirectory, row: JSONObject): ServerItem {
        val id = row.getString("id")
        check(id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val name = row.getString("name")
        check(name.isNotBlank())
        val color = if (kind == ServerDirectory.Payee) null else
            row.optString("color").takeIf { it.matches(Regex("#[a-fA-F0-9]{6}")) }?.lowercase()
        val tags = row.optJSONArray("defaultTagIds")
        val ids = if (tags == null) emptySet() else List(tags.length()) { tags.getString(it) }.toSet()
        val aliases = mutableMapOf<String, String>()
        if (kind == ServerDirectory.Payee) row.optJSONArray("aliases")?.let { entries ->
            for (index in 0 until entries.length()) {
                val alias = entries.getJSONObject(index)
                check(alias.getString("payeeId") == id)
                if (alias.getBoolean("isCanonical")) continue
                val key = alias.getString("id")
                check(key.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
                check(aliases.put(key, alias.getString("rawName")) == null)
            }
        }
        fun optional(key: String) = if (row.isNull(key)) null else row.getString(key)
        val info = when (kind) {
            ServerDirectory.Tag -> DirectoryInfo(optional("icon"), optional("description"))
            ServerDirectory.Category -> DirectoryInfo(optional("icon"))
            ServerDirectory.Payee -> DirectoryInfo(category = optional("defaultCategoryId"),
                mode = optional("categorizationMode") ?: "enforce",
                initials = optional("logoInitials"),
                ink = if (row.isNull("logoInitials")) null else optional("logoColor")
                    ?.lowercase()?.takeIf { it.matches(Regex("#[a-f0-9]{6}")) },
                point = row.optJSONObject("defaultLocation")?.let { PayeePoint(it.getDouble("latitude"), it.getDouble("longitude")) })
        }
        return ServerItem(id, name, color,
            (kind == ServerDirectory.Category && (row.optString("type") != "custom" ||
                row.optString("icon").startsWith("arrow-swap"))), ids,
            if (kind == ServerDirectory.Category && !row.isNull("parentId")) row.getString("parentId") else null, aliases, info)
    }

    fun list(kind: ServerDirectory): List<ServerItem> {
        val found = linkedMapOf<String, ServerItem>()
        while (true) {
            val path = if (found.isEmpty()) kind.path else kind.path + "?limit=200&offset=" + found.size
            val rows = JSONObject(transport.exchange("GET", path, null)).getJSONArray("response")
            for (i in 0 until rows.length()) {
                val item = parse(kind, rows.getJSONObject(i))
                check(found.put(item.id, item) == null)
            }
            // /payees defaults to 50; subsequent requests explicitly ask for 200.
            if (kind != ServerDirectory.Payee || rows.length() < (if (path == kind.path) 50 else 200)) break
        }
        return found.values.toList()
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
        tagIds: Set<String>? = null, parent: String? = before?.parent,
        info: DirectoryInfo = before?.info ?: DirectoryInfo()): List<ServerItem> {
        val name = input.trim()
        if (name.length !in 1..kind.maxLength || name.any { it.isISOControl() }) throw BookRequestFailure(ServerProblem.Invalid)
        if (before?.locked == true) throw BookRequestFailure(ServerProblem.Forbidden)
        if (before != null && kind == ServerDirectory.Tag && coreTag(before.name) && before.name != name)
            throw BookRequestFailure(ServerProblem.Forbidden)
        if (before != null && detail(kind, before.id) != before) throw BookRequestFailure(ServerProblem.Conflict)
        val payload = JSONObject().put("name", name)
        if (!info.valid(kind)) throw BookRequestFailure(ServerProblem.Invalid)
        if (before?.info?.point != info.point) payload.put("defaultLocation", info.point?.json() ?: JSONObject.NULL)
        val prior = (before?.info ?: DirectoryInfo()).fields()
        val changes = info.fields().filter { (key, value) -> prior[key] != value }
        if (info.category != null && "defaultCategoryId" in changes &&
            list(ServerDirectory.Category).none { it.id == info.category && !it.locked })
            throw BookRequestFailure(ServerProblem.Invalid)
        for ((field, value) in changes) payload.put(field, value ?: JSONObject.NULL)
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
                if (before?.info?.point != info.point) check(saved.info.point == info.point)
                val fresh = saved.info.fields()
                check(changes.all { (key, value) -> fresh[key] == value })
                check(saved.tagIds == (tagIds ?: before?.tagIds.orEmpty()))
                check(saved.name == name && (chosen == null || saved.color == chosen))
            }
        }
    }

    fun categoryCount(item: ServerItem): Int {
        require(!item.locked && item.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        return JSONObject(transport.exchange("GET", "/categories/" + item.id + "/transaction-count", null))
            .getJSONObject("response").getInt("transactionCount").also { check(it >= 0) }
    }

    fun remove(kind: ServerDirectory, before: ServerItem, replacement: ServerItem? = null): List<ServerItem> {
        if (before.locked || (kind == ServerDirectory.Tag && coreTag(before.name))) throw BookRequestFailure(ServerProblem.Forbidden)
        if (detail(kind, before.id) != before) throw BookRequestFailure(ServerProblem.Conflict)
        val body = replacement?.let {
            require(kind == ServerDirectory.Category && !it.locked && it.id != before.id)
            if (detail(kind, it.id) != it) throw BookRequestFailure(ServerProblem.Conflict)
            JSONObject().put("replaceWithCategoryId", it.id)
        }
        return write { acknowledged ->
            transport.exchange("DELETE", "${kind.path}/${before.id}", body)
            acknowledged()
            list(kind).also { check(it.none { row -> row.id == before.id }) }
        }
    }

    fun changePayee(before: ServerItem, change: PayeeAction): List<ServerItem> {
        val kind = ServerDirectory.Payee
        if (detail(kind, before.id) != before) throw BookRequestFailure(ServerProblem.Conflict)
        val path = kind.path + "/" + before.id
        val books = ServerCash(transport)
        val snapshot = if (change is PayeeAction.Merge || change == PayeeAction.Apply) books.load() else null
        if (change is PayeeAction.Merge) {
            require(change.target.id != before.id)
            if (detail(kind, change.target.id) != change.target) throw BookRequestFailure(ServerProblem.Conflict)
        }
        if (change is PayeeAction.AddAlias) require(change.name.isNotBlank() && change.name.length <= 500 &&
            change.name.none { it.isISOControl() })
        if (change is PayeeAction.DropAlias) require(change.id in before.aliases &&
            change.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        if (change == PayeeAction.Apply) require(before.tagIds.isNotEmpty())
        return write { acknowledged ->
            when (change) {
                is PayeeAction.AddAlias -> transport.exchange("POST", "$path/aliases", JSONObject().put("rawName", change.name))
                is PayeeAction.DropAlias -> transport.exchange("DELETE", "$path/aliases/" + change.id, null)
                is PayeeAction.Merge -> {
                    val body = JSONObject().put("targetPayeeId", change.target.id)
                    if (transport is ReviewedWire) body.put("reviewed", org.json.JSONArray()
                        .put(before.payeeReview(true)).put(change.target.payeeReview(true)))
                    transport.exchange("POST", "$path/merge", body)
                }
                PayeeAction.Apply -> transport.exchange("POST", "$path/apply-tags", JSONObject())
            }
            acknowledged()
            val result = list(kind)
            val saved = result.singleOrNull { it.id == before.id }
            when (change) {
                is PayeeAction.AddAlias -> check(change.name in requireNotNull(saved).aliases.values)
                is PayeeAction.DropAlias -> check(change.id !in requireNotNull(saved).aliases)
                is PayeeAction.Merge -> check(saved == null && result.any { it.id == change.target.id })
                PayeeAction.Apply -> check(saved == before)
            }
            if (snapshot != null) {
                val after = books.load()
                check(snapshot.accounts.toSet() == after.accounts.toSet())
                val next = (after.posted + after.plans).associateBy { it.id }
                for (row in (snapshot.posted + snapshot.plans).filter { it.payee == before.id }) {
                    val expected = when (change) {
                        is PayeeAction.Merge -> row.copy(payee = change.target.id)
                        else -> row.copy(tags = row.tags + before.tagIds)
                    }
                    check(next[row.id] == expected)
                }
            }
            result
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

internal sealed interface PayeeAction {
    data class AddAlias(val name: String) : PayeeAction
    data class DropAlias(val id: String) : PayeeAction
    data class Merge(val target: ServerItem) : PayeeAction
    data object Apply : PayeeAction
}
