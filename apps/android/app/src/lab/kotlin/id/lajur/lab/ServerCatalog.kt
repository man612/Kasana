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
    Payee("/payees", "PATCH")
}

internal data class ServerItem(val id: String, val name: String)

internal class ServerCatalog(private val transport: BookTransport) {
    private fun parse(row: JSONObject): ServerItem {
        val id = row.getString("id")
        check(id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val name = row.getString("name")
        check(name.isNotBlank())
        return ServerItem(id, name)
    }

    fun list(kind: ServerDirectory): List<ServerItem> {
        val rows = JSONObject(transport.exchange("GET", kind.path, null)).getJSONArray("response")
        return List(rows.length()) { parse(rows.getJSONObject(it)) }.also { result ->
            check(result.distinctBy { it.id }.size == result.size)
        }
    }

    fun detail(kind: ServerDirectory, id: String): ServerItem {
        require(id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        return parse(JSONObject(transport.exchange("GET", "${kind.path}/$id", null))
            .getJSONObject("response")).also { check(it.id == id) }
    }

    // Preflight stale editors, send once and re-read. A lost acknowledgement is never retried.
    fun save(kind: ServerDirectory, before: ServerItem?, input: String): List<ServerItem> {
        val name = input.trim()
        if (name.length !in 1..100 || name.any { it.isISOControl() }) throw BookRequestFailure(ServerProblem.Invalid)
        if (before != null && detail(kind, before.id) != before) throw BookRequestFailure(ServerProblem.Conflict)
        val payload = JSONObject().put("name", name)
        if (before == null && kind == ServerDirectory.Tag) payload.put("color", "#0d9488")
        return write {
            val result = if (before == null) transport.exchange("POST", kind.path, payload)
                else transport.exchange(kind.update, "${kind.path}/${before.id}", payload)
            val id = before?.id ?: parse(JSONObject(result).getJSONObject("response")).id
            list(kind).also { check(it.contains(ServerItem(id, name))) }
        }
    }

    fun remove(kind: ServerDirectory, before: ServerItem): List<ServerItem> {
        if (detail(kind, before.id) != before) throw BookRequestFailure(ServerProblem.Conflict)
        return write {
            transport.exchange("DELETE", "${kind.path}/${before.id}", null)
            list(kind).also { check(it.none { row -> row.id == before.id }) }
        }
    }

    private fun write(block: () -> List<ServerItem>): List<ServerItem> = try {
        block()
    } catch (failure: Exception) {
        if (failure is BookRequestFailure && failure.problem != ServerProblem.Unavailable) throw failure
        throw BookRequestFailure(ServerProblem.Unconfirmed)
    }
}
