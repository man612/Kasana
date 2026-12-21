package id.lajur.lab

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import kotlinx.coroutines.CancellationException

/** A parent owns its own sequence. Leave the positions of other families unchanged. */
internal fun orderSiblings(rows: List<ServerItem>, preferences: Map<String, List<String>>): List<ServerItem> {
    if (preferences.isEmpty()) return rows
    val queues = rows.groupBy { it.parent ?: "root" }.mapValues { (parent, children) ->
        val rank = preferences[parent].orEmpty().distinct().withIndex().associate { it.value to it.index }
        children.sortedBy { rank[it.id] ?: Int.MAX_VALUE }.iterator()
    }
    return rows.map { queues.getValue(it.parent ?: "root").next() }
}

internal class CategorySequence(private val wire: BookTransport) {
    private val path = "/user/settings"
    fun sorted(rows: List<ServerItem>) = orderSiblings(rows, preferences(rows))

    private fun preferences(rows: List<ServerItem>): Map<String, List<String>> {
        val settings = JSONObject(wire.exchange("GET", path, null)).getJSONObject("response")
        if (!settings.has("categoryOrder")) return emptyMap()
        val order = settings.getJSONObject("categoryOrder")
        val keys = rows.map { it.parent ?: "root" }.distinct().filter { order.has(it) }
        return keys.associateWith { key ->
            val ids = order.getJSONArray(key)
            List(ids.length()) { ids.get(it) as String }
        }
    }

    fun move(shown: List<ServerItem>, item: ServerItem, delta: Int): List<ServerItem> {
        require(item in shown && !item.locked && (delta == -1 || delta == 1))
        val peers = shown.filter { it.parent == item.parent }
        val index = peers.indexOf(item)
        require(index + delta in peers.indices)
        val catalog = ServerCatalog(wire)
        fun latest() = sorted(catalog.list(ServerDirectory.Category))
        val fresh = catalog.list(ServerDirectory.Category)
        val stored = preferences(fresh)
        if (orderSiblings(fresh, stored).filter { it.parent == item.parent } != peers)
            throw BookRequestFailure(ServerProblem.Conflict)
        val desired = peers.toMutableList()
        java.util.Collections.swap(desired, index, index + delta)
        val parent = item.parent ?: "root"
        val order = JSONObject().put(parent, JSONArray(desired.map { it.id }))
        val prior = JSONObject().put(parent, JSONArray(stored[parent].orEmpty()))
        try {
            wire.exchange("PATCH", path, JSONObject().put("categoryOrder", order)
                .put("mobileReview", JSONObject().put("categoryOrder", prior)))
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: IOException) {
            if (failure is BookRequestFailure && failure.problem !in
                setOf(ServerProblem.Unconfirmed, ServerProblem.Unavailable)) throw failure
        }
        return try {
            latest().also {
                if (it.filter { row -> row.parent == item.parent } != desired)
                    throw BookRequestFailure(ServerProblem.Unconfirmed)
            }
        } catch (cancel: CancellationException) {
            throw cancel
        } catch (failure: Exception) {
            if (failure is BookRequestFailure && failure.problem == ServerProblem.Expired) throw failure
            throw BookRequestFailure(ServerProblem.Unconfirmed)
        }
    }
}
