package id.lajur.lab

import java.util.UUID
import org.json.JSONArray
import org.json.JSONObject

/** A reviewed write cannot fall back to an unversioned endpoint. */
internal interface ReviewedWire : BookTransport {
    fun receipt(key: String): String
}

internal class ReviewedCommands(private val wire: ReviewedWire) {
    var journal: TransferRecovery? = null
    var retain = false
    private var settled = 0
    private var cancelled = 0
    fun takeOutcome(): Pair<Int, Int> {
        val result = settled to cancelled
        settled = 0
        cancelled = 0
        return result
    }
    private val pending = mutableMapOf<String, String>()

    private fun lookup(key: String, reply: String): JSONObject {
        val data = JSONObject(reply).getJSONObject("response")
        check(data.getString("command") == key)
        check(data.getString("operation") in setOf("adjust", "post", "configure", "tags", "edit", "trash", "restore", "purge"))
        val ids = data.getJSONArray("ids")
        check(ids.length() in 1..1000 && List(ids.length()) {
            UUID.fromString(ids.getString(it)).toString()
        }.distinct().size == ids.length())
        return data
    }

    private fun clear(source: String, key: String) {
        journal?.clear(source, key)
        if (pending[source] == key) pending.remove(source)
    }

    // Never replay a write. Only a definitive missing receipt permits a
    // settlement, which races a late delivery under the same database key.
    private fun reconcile(source: String, key: String): Boolean {
        val reply = try {
            wire.receipt(key)
        } catch (failure: BookRequestFailure) {
            if (failure.problem != ServerProblem.Missing) throw failure
            val response = wire.exchange("POST", "/transactions/reviewed/settle",
                JSONObject().put("command", key).put("source", source))
            val result = JSONObject(response).getJSONObject("response")
            if (result.getString("operation") == "cancelled") {
                check(result.getString("command") == key && result.getString("source") == source)
                check(result.getJSONArray("ids").length() == 0)
                return false
            }
            response
        }
        lookup(key, reply)
        return true
    }

    fun resume(accounts: List<CashAccount>): Boolean {
        var changed = false
        for (account in accounts) {
            val key = pending[account.id] ?: journal?.find(account.id) ?: continue
            try {
                val committed = reconcile(account.id, key)
                clear(account.id, key)
                if (committed) settled++ else cancelled++
                changed = true
            } catch (failure: Exception) {
                if (failure is java.util.concurrent.CancellationException ||
                    failure is BookRequestFailure && failure.problem == ServerProblem.Expired) throw failure
                throw BookRequestFailure(ServerProblem.Unconfirmed)
            }
        }
        return changed
    }

    fun request(op: String, shown: CashSnapshot, rows: List<CashRecord>, account: CashAccount? = null,
        payload: JSONObject? = null, second: CashAccount? = null): JSONObject {
        val balances = JSONArray()
        val revisions = JSONArray()
        val accounts = (rows.map { it.account } + listOfNotNull(account?.id, second?.id)).distinct().sorted()
        for (id in accounts) {
            val current = shown.accounts.singleOrNull { it.id == id } ?: throw BookRequestFailure(ServerProblem.Conflict)
            if ((account?.id == id && current != account) || (second?.id == id && current != second))
                throw BookRequestFailure(ServerProblem.Conflict)
            balances.put(JSONObject().put("id", id).put("balance", current.balance))
        }
        val source = if (op == "purge" || op == "restore") shown.trash else shown.posted
        for (row in rows) {
            val version = shown.versions[row.id]
            if (version == null || row !in source) throw BookRequestFailure(ServerProblem.Conflict)
            revisions.put(JSONObject().put("id", row.id).put("version", version))
        }
        return JSONObject().put("command", UUID.randomUUID().toString()).put("operation", op)
            .put("accounts", balances).put("rows", revisions).also { if (payload != null) it.put("payload", payload) }
    }

    fun send(request: JSONObject): String {
        val key = request.getString("command")
        val source = request.getJSONArray("accounts").getJSONObject(0).getString("id")
        if (pending.isNotEmpty() || journal?.find(source) != null) throw BookRequestFailure(ServerProblem.Unconfirmed)
        if (retain) requireNotNull(journal).reserveKey(source, key)
        pending[source] = key
        val result = try {
            wire.exchange("POST", "/transactions/reviewed", request)
        } catch (failure: java.io.IOException) {
            if (failure is BookRequestFailure && failure.problem !in setOf(ServerProblem.Unavailable, ServerProblem.Unconfirmed)) {
                clear(source, key)
                throw failure
            }
            // Never resend the POST. A missing receipt is not evidence of rollback.
            try { wire.receipt(key) } catch (read: java.io.IOException) {
                if (read is BookRequestFailure && read.problem == ServerProblem.Expired) throw read
                throw BookRequestFailure(ServerProblem.Unconfirmed)
            }
        }
        val proof = lookup(key, result)
        check(proof.getString("operation") == request.getString("operation"))
        val ids = proof.getJSONArray("ids")
        val expected = request.getJSONArray("rows")
        if (request.getString("operation") == "configure") {
            check(ids.length() == 1 && ids.getString(0) == source)
        } else if (request.getString("operation") in setOf("post", "adjust")) check(ids.length() == 1)
        else {
            check(ids.length() == expected.length())
            for (i in 0 until ids.length()) check(ids.getString(i) == expected.getJSONObject(i).getString("id"))
        }
        // The receipt acknowledges a commit. Keep the key until the caller
        // also validates the resulting accounts and affected records.
        return result
    }

    fun acknowledge(request: JSONObject) {
        val source = request.getJSONArray("accounts").getJSONObject(0).getString("id")
        val key = request.getString("command")
        check(pending[source] == key)
        clear(source, key)
    }
}
