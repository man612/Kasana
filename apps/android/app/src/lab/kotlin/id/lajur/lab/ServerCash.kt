package id.lajur.lab

import id.lajur.mobile.checkedSum
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Isolated IDR cash accounts only. A partial history must never stand in for a full balance. */
internal data class CashAccount(val id: String, val name: String, val balance: Long)
internal data class CashRecord(
    val id: String, val account: String, val category: String, val signed: Long,
    val note: String, val time: Instant
)
internal data class CashSnapshot(
    val accounts: List<CashAccount>, val posted: List<CashRecord>, val trash: List<CashRecord>,
    val categories: List<ServerItem>, val truncated: Boolean
)

internal class ServerCash(private val http: BookTransport) {
    private fun JSONObject.key(field: String = "id") =
        getString(field).also { require(it.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) }

    // The REST API returns decimal currency units. Never parse via floating point or round fractions.
    private fun JSONObject.rupiah(field: String) = get(field).toString().toBigDecimal().longValueExact()
    private fun array(path: String) = JSONObject(http.exchange("GET", path, null)).getJSONArray("response")
    private fun owner(row: JSONObject) = row.optJSONObject("share")?.getBoolean("isOwner") != false

    private fun account(row: JSONObject): CashAccount? {
        if (!owner(row) || row.optString("type") != "system" || row.optString("currencyCode") != "IDR" ||
            row.optString("accountCategory") != "cash" || row.optString("status") != "active") return null
        return CashAccount(row.key(), row.getString("name"), row.rupiah("currentBalance"))
    }
    private fun readAccount(id: String): CashAccount {
        val row = JSONObject(http.exchange("GET", "/accounts/$id", null)).getJSONObject("response")
        return requireNotNull(account(row)).also { check(it.id == id) }
    }
    private fun record(row: JSONObject, ids: Set<String>): CashRecord? {
        if (row.optString("accountId") !in ids || row.optString("currencyCode") != "IDR" ||
            row.optString("transferNature") != "not_transfer" || row.optBoolean("isPlanned") ||
            row.optBoolean("isBalanceAdjustment") || row.optBoolean("refundLinked") ||
            row.optBoolean("hasAttachments") || (row.optJSONArray("transactionGroups")?.length() ?: 0) > 0 ||
            (row.optJSONArray("paymentParts")?.length() ?: 0) > 0 ||
            row.optString("paymentType") != "cash" || row.isNull("categoryId") ||
            (row.optJSONArray("splits")?.length() ?: 0) > 0) return null
        val amount = row.rupiah("amount").also { require(it > 0) }
        val signed = when (row.getString("transactionType")) {
            "expense" -> -amount
            "income" -> amount
            else -> return null
        }
        return CashRecord(row.key(), row.key("accountId"), row.key("categoryId"), signed,
            if (row.isNull("note")) "" else row.getString("note"), Instant.parse(row.getString("time")))
    }

    fun load(): CashSnapshot {
        val all = array("/accounts")
        val accounts = (0 until all.length()).mapNotNull { account(all.getJSONObject(it)) }
        val ids = accounts.map { it.id }.toSet()
        check(accounts.size == ids.size)
        val entries = array("/transactions?limit=100")
        val posted = (0 until entries.length()).mapNotNull { record(entries.getJSONObject(it), ids) }
        val deleted = array("/transactions/trash")
        val trash = (0 until deleted.length()).mapNotNull {
            val group = deleted.getJSONObject(it)
            val legs = group.getJSONArray("transactions")
            val kept = group.optJSONObject("kept")
            if (legs.length() != 1 || (group.optJSONArray("links")?.length() ?: 0) > 0 ||
                (kept?.optInt("splits") ?: 0) > 0 || (kept?.optInt("attachments") ?: 0) > 0) null
            else record(legs.getJSONObject(0), ids)
        }
        val rows = posted + trash
        check(rows.distinctBy { it.id }.size == rows.size)
        val categories = ServerCatalog(http).list(ServerDirectory.Category).filterNot { it.locked }
        return CashSnapshot(accounts, posted, trash, categories, entries.length() == 100)
    }

    private fun applyOnce(method: String, path: String, payload: JSONObject?,
        verify: (String, CashSnapshot) -> Unit): CashSnapshot {
        var sent = false
        try {
            val reply = http.exchange(method, path, payload)
            sent = true
            return load().also { verify(reply, it) }
        } catch (failure: Exception) {
            if (failure is BookRequestFailure && (failure.problem == ServerProblem.Expired ||
                (!sent && failure.problem != ServerProblem.Unavailable))) throw failure
            throw BookRequestFailure(ServerProblem.Unconfirmed)
        }
    }
    fun create(name: String, initial: Long): CashSnapshot {
        require(initial in 0..999_999_999_999L && name.trim().length in 1..100 && name.none { it.isISOControl() })
        val payload = JSONObject().put("type", "system").put("currencyCode", "IDR")
            .put("accountCategory", "cash").put("initialBalance", initial).put("name", name.trim())
        return applyOnce("POST", "/accounts", payload) { reply, after ->
            val id = JSONObject(reply).getJSONObject("response").key()
            check(CashAccount(id, name.trim(), initial) in after.accounts)
        }
    }
    private fun checkCurrent(expected: CashAccount) {
        require(expected.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        if (readAccount(expected.id) != expected) throw BookRequestFailure(ServerProblem.Conflict)
    }
    fun post(before: CashAccount, category: ServerItem, signed: Long, note: String): CashSnapshot {
        require(signed != 0L && signed in -999_999_999_999L..999_999_999_999L && note.length <= 1000)
        require(!category.locked)
        val expected = checkedSum(before.balance, signed)
        checkCurrent(before)
        if (ServerCatalog(http).detail(ServerDirectory.Category, category.id) != category)
            throw BookRequestFailure(ServerProblem.Conflict)
        val payload = JSONObject().put("accountId", before.id).put("categoryId", category.id)
            .put("transactionType", if (signed < 0) "expense" else "income")
            .put("amount", kotlin.math.abs(signed))
            .put("transferNature", "not_transfer").put("paymentType", "cash").put("note", note.trim())
            .put("tagIds", JSONArray(category.tagIds.toList()))
        return applyOnce("POST", "/transactions", payload) { reply, after ->
            val saved = JSONObject(reply).getJSONArray("response")
            check(saved.length() == 1)
            val id = saved.getJSONObject(0).key()
            val row = after.posted.single { it.id == id }
            check(row.signed == signed && row.note == note.trim() && row.category == category.id && row.account == before.id)
            check(before.copy(balance = expected) in after.accounts)
        }
    }
    fun move(before: CashAccount, selected: CashRecord, restore: Boolean): CashSnapshot {
        require(selected.account == before.id && selected.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val expected = checkedSum(before.balance, if (restore) selected.signed else Math.negateExact(selected.signed))
        val latest = load()
        val source = if (restore) latest.trash else latest.posted
        if (before !in latest.accounts || selected !in source) throw BookRequestFailure(ServerProblem.Conflict)
        val payload = if (restore) JSONObject().put("transactionIds", JSONArray().put(selected.id)) else null
        return applyOnce(if (restore) "POST" else "DELETE",
            if (restore) "/transactions/trash/restore" else "/transactions/${selected.id}", payload) { _, after ->
            check(selected in (if (restore) after.posted else after.trash))
            check(before.copy(balance = expected) in after.accounts)
        }
    }
}
