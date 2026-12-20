package id.lajur.lab

import id.lajur.mobile.checkedSum
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Isolated IDR cash accounts only. A partial history must never stand in for a full balance. */
internal data class CashAccount(val id: String, val name: String, val balance: Long)
internal data class CashRecord(
    val id: String, val account: String, val category: String, val signed: Long,
    val note: String, val time: Instant, val payee: String? = null,
    val tags: Set<String> = emptySet(), val split: Boolean = false, val linked: Boolean = false,
    val pair: String? = null
)
internal data class CashSnapshot(
    val accounts: List<CashAccount>, val posted: List<CashRecord>, val trash: List<CashRecord>,
    val categories: List<ServerItem>, val truncated: Boolean,
    val payees: List<ServerItem> = emptyList(), val archived: List<CashAccount> = emptyList(),
    val opening: Map<String, Long> = emptyMap(), val plans: List<CashRecord> = emptyList()
)

internal class ServerCash(private val http: BookTransport) {
    private fun JSONObject.key(field: String = "id") =
        getString(field).also { require(it.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) }

    // The REST API returns decimal currency units. Never parse via floating point or round fractions.
    private fun JSONObject.rupiah(field: String) = get(field).toString().toBigDecimal().longValueExact()
    private fun array(path: String) = JSONObject(http.exchange("GET", path, null)).getJSONArray("response")
    private fun owner(row: JSONObject) = row.optJSONObject("share")?.getBoolean("isOwner") != false

    private fun account(row: JSONObject, status: String = "active"): CashAccount? {
        if (!owner(row) || row.optString("type") != "system" || row.optString("currencyCode") != "IDR" ||
            row.optString("accountCategory") != "cash" || row.optString("status") != status) return null
        return CashAccount(row.key(), row.getString("name"), row.rupiah("currentBalance"))
    }
    private fun readAccount(id: String, status: String = "active"): CashAccount {
        val row = JSONObject(http.exchange("GET", "/accounts/$id", null)).getJSONObject("response")
        return requireNotNull(account(row, status)).also { check(it.id == id) }
    }
    private fun record(row: JSONObject, ids: Set<String>, planned: Boolean = false): CashRecord? {
        val transfer = row.optString("transferNature") == "transfer_between_user_accounts"
        if (row.optString("accountId") !in ids || row.optString("currencyCode") != "IDR" ||
            (!transfer && row.optString("transferNature") != "not_transfer") || row.optBoolean("isPlanned") != planned ||
            row.optBoolean("isBalanceAdjustment") || row.optBoolean("hasAttachments") ||
            (row.optJSONArray("transactionGroups")?.length() ?: 0) > 0 ||
            (row.optJSONArray("paymentParts")?.length() ?: 0) > 0 ||
            (!transfer && (row.optString("paymentType") != "cash" || row.isNull("categoryId")))) return null
        val amount = row.rupiah("amount")
        if (amount == 0L) return null
        require(amount > 0)
        val tags = row.optJSONArray("tags") ?: JSONArray()
        val signed = when (row.getString("transactionType")) {
            "expense" -> -amount
            "income" -> amount
            else -> return null
        }
        return CashRecord(row.key(), row.key("accountId"), if (row.isNull("categoryId")) "" else row.key("categoryId"), signed,
            if (row.isNull("note")) "" else row.getString("note"), Instant.parse(row.getString("time")),
            if (row.isNull("payeeId")) null else row.key("payeeId"),
            List(tags.length()) { tags.getJSONObject(it).key() }.toSet(),
            (row.optJSONArray("splits")?.length() ?: 0) > 0, row.optBoolean("refundLinked"),
            if (transfer) row.key("transferId") else null)
    }

    fun load(): CashSnapshot {
        val all = array("/accounts")
        val accounts = (0 until all.length()).mapNotNull { account(all.getJSONObject(it)) }
        val ids = accounts.map { it.id }.toSet()
        check(accounts.size == ids.size)
        val archived = (0 until all.length()).mapNotNull { account(all.getJSONObject(it), "archived") }
        val posted = mutableListOf<CashRecord>()
        val plans = mutableListOf<CashRecord>()
        val opening = (0 until all.length()).map { all.getJSONObject(it) }
            .filter { it.optString("id") in ids && !it.isNull("initialBalance") && account(it) != null }
            .associate { it.key() to it.rupiah("initialBalance") }
        val visited = mutableSetOf<String>()
        var more = true
        // Paginate by raw rows, including entries excluded from this cash projection.
        while (more && visited.size < 10_000) {
            val offset = visited.size
            val entries = array("/transactions?limit=100" + if (offset == 0) "" else "&offset=$offset")
            check(entries.length() <= 100)
            for (i in 0 until entries.length()) {
                val row = entries.getJSONObject(i)
                if (!visited.add(row.key())) throw BookRequestFailure(ServerProblem.Conflict)
                if (row.optBoolean("isPlanned")) record(row, ids, true)?.let { plans.add(it) }
                else record(row, ids)?.let { posted.add(it) }
            }
            more = entries.length() == 100
        }
        val deleted = array("/transactions/trash")
        val trash = (0 until deleted.length()).mapNotNull {
            val group = deleted.getJSONObject(it)
            val legs = group.getJSONArray("transactions")
            val kept = group.optJSONObject("kept")
            if (legs.length() != 1 || (group.optJSONArray("links")?.length() ?: 0) > 0 ||
                (kept?.optInt("splits") ?: 0) > 0 || (kept?.optInt("attachments") ?: 0) > 0) null
            else record(legs.getJSONObject(0), ids)
        }
        val rows = posted + trash + plans
        check(rows.distinctBy { it.id }.size == rows.size)
        val categories = ServerCatalog(http).list(ServerDirectory.Category).filterNot { it.locked }
        val payees = ServerCatalog(http).list(ServerDirectory.Payee)
        return CashSnapshot(accounts, posted, trash, categories, more, payees, archived, opening, plans)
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
    fun post(before: CashAccount, category: ServerItem, signed: Long, note: String,
        payee: ServerItem? = null, part: Pair<ServerItem, Long>? = null, refund: CashRecord? = null): CashSnapshot {
        require(signed != 0L && signed in -999_999_999_999L..999_999_999_999L && note.length <= 1000)
        require(!category.locked)
        val expected = checkedSum(before.balance, signed)
        checkCurrent(before)
        if (ServerCatalog(http).detail(ServerDirectory.Category, category.id) != category)
            throw BookRequestFailure(ServerProblem.Conflict)
        val catalog = ServerCatalog(http)
        if (payee != null && catalog.detail(ServerDirectory.Payee, payee.id) != payee)
            throw BookRequestFailure(ServerProblem.Conflict)
        val tags = category.tagIds + payee?.tagIds.orEmpty()
        require(tags.size <= 20)
        if (part != null) {
            require(part.first.id != category.id && !part.first.locked && part.second in 1 until kotlin.math.abs(signed))
            if (catalog.detail(ServerDirectory.Category, part.first.id) != part.first)
                throw BookRequestFailure(ServerProblem.Conflict)
        }
        if (refund != null) {
            require(refund.account == before.id && refund.simple() && signed in 1..-refund.signed && part == null)
            if (refund !in load().posted) throw BookRequestFailure(ServerProblem.Conflict)
        }
        val payload = JSONObject().put("accountId", before.id).put("categoryId", category.id)
            .put("transactionType", if (signed < 0) "expense" else "income")
            .put("amount", kotlin.math.abs(signed))
            .put("transferNature", "not_transfer").put("paymentType", "cash").put("note", note.trim())
            .put("tagIds", JSONArray(tags.toList()))
        payee?.let { payload.put("payeeId", it.id).put("payeeLocked", true) }
        part?.let { payload.put("splits", JSONArray().put(JSONObject().put("categoryId", it.first.id).put("amount", it.second))) }
        refund?.let { payload.put("refundForTxId", it.id).put("refundForAmount", signed) }
        return applyOnce("POST", "/transactions", payload) { reply, after ->
            val saved = JSONObject(reply).getJSONArray("response")
            check(saved.length() == 1)
            val id = saved.getJSONObject(0).key()
            val row = after.posted.single { it.id == id }
            check(row.signed == signed && row.note == note.trim() && row.category == category.id && row.account == before.id)
            check(payee == null || row.payee == payee.id)
            check(row.tags.containsAll(tags))
            check(row.split == (part != null))
            if (refund != null) check(row.linked && after.posted.single { it.id == refund.id }.linked)
            check(before.copy(balance = expected) in after.accounts)
        }
    }
    fun move(before: CashAccount, selected: CashRecord, restore: Boolean): CashSnapshot {
        return moveSelection(listOf(before), listOf(selected), restore)
    }

    fun moveSelection(accounts: List<CashAccount>, selected: List<CashRecord>, restore: Boolean): CashSnapshot {
        require(selected.size in 1..20 && selected.distinctBy { it.id }.size == selected.size)
        require(selected.all { it.simple() && it.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")) })
        val latest = load()
        val source = if (restore) latest.trash else latest.posted
        val expected = selected.groupBy { it.account }.map { (key, rows) ->
            val account = accounts.single { it.id == key }
            if (account !in latest.accounts || !source.containsAll(rows))
                throw BookRequestFailure(ServerProblem.Conflict)
            val delta = rows.fold(java.math.BigInteger.ZERO) { total, row -> total + row.signed.toBigInteger() }
            val balance = account.balance.toBigInteger() + (if (restore) delta else -delta)
            account.copy(balance = balance.longValueExact())
        }
        val single = !restore && selected.size == 1
        val payload = if (single) null else JSONObject().put("transactionIds", JSONArray(selected.map { it.id }))
        val path = when {
            restore -> "/transactions/trash/restore"
            single -> "/transactions/" + selected.single().id
            else -> "/transactions/bulk-delete"
        }
        return applyOnce(if (single) "DELETE" else "POST", path, payload) { _, after ->
            val destination = (if (restore) after.posted else after.trash).associateBy { it.id }
            for (row in selected) {
                // Trash contains counts instead of the journal's expanded tag records.
                check(destination[row.id]?.copy(tags = emptySet()) == row.copy(tags = emptySet()))
            }
            check(after.accounts.containsAll(expected))
        }
    }

    fun transfer(order: TransferOrder, readOnly: Boolean = false): CashSnapshot {
        val channel = http as? CashCommandChannel ?: throw BookRequestFailure(ServerProblem.Forbidden)
        val debit = order.from.copy(balance = checkedSum(order.from.balance, -order.amount))
        val credit = order.to.copy(balance = checkedSum(order.to.balance, order.amount))
        if (!readOnly) {
            checkCurrent(order.from)
            checkCurrent(order.to)
            val body = JSONObject().put("accountId", order.from.id).put("destinationAccountId", order.to.id)
                .put("transferNature", "transfer_between_user_accounts").put("paymentType", "cash")
                .put("amount", order.amount).put("destinationAmount", order.amount)
                .put("transactionType", "expense").put("note", order.note)
            try {
                channel.command(order.key, body)
            } catch (e: BookRequestFailure) {
                if (e.problem != ServerProblem.Unavailable && e.problem != ServerProblem.Unconfirmed) throw e
            } catch (_: java.io.IOException) {
                // The response may have been lost after commit. Look up the original command only.
            }
        }
        try {
            val pair = verifyTransferReceipt(channel.command(order.key, null), order)
            return load().also { snapshot ->
                check(debit in snapshot.accounts && credit in snapshot.accounts)
                val legs = snapshot.posted.filter { it.pair == pair }
                check(legs.size == 2 && legs.single { it.account == debit.id }.signed == -order.amount &&
                    legs.single { it.account == credit.id }.signed == order.amount)
            }
        } catch (e: Exception) {
            if (e is BookRequestFailure && e.problem == ServerProblem.Expired) throw e
            throw BookRequestFailure(ServerProblem.Unconfirmed)
        }
    }

    fun updateAccount(before: CashAccount, name: String = before.name, archive: Boolean? = null): CashSnapshot {
        require(name.trim().length in 1..100 && name.none { it.isISOControl() })
        require(before.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val source = if (archive == false) "archived" else "active"
        if (readAccount(before.id, source) != before) throw BookRequestFailure(ServerProblem.Conflict)
        val change = JSONObject()
        if (archive == null) change.put("name", name.trim())
        else change.put("status", if (archive) "archived" else "active")
        return applyOnce("PUT", "/accounts/" + before.id, change) { _, after ->
            val expected = if (archive == null) before.copy(name = name.trim()) else before
            check(expected in (if (archive == true) after.archived else after.accounts))
            check((after.accounts + after.archived).count { it.id == before.id } == 1)
        }
    }

    fun correct(before: CashAccount, original: CashRecord, signed: Long, note: String, shown: CashSnapshot? = null): CashSnapshot {
        require(original.account == before.id && (signed < 0) == (original.signed < 0))
        require(original.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        require(!original.linked || signed == original.signed)
        require(signed != 0L && signed in -999_999_999_999L..999_999_999_999L && note.length <= 1000)
        val expected = checkedSum(before.balance, Math.subtractExact(signed, original.signed))
        val latest = load()
        if (before !in latest.accounts || original !in latest.posted) throw BookRequestFailure(ServerProblem.Conflict)
        val opposite = latest.counterpart(original)
        val other = opposite?.let { peer -> latest.accounts.single { it.id == peer.account } }
        if (opposite != null && (shown == null || shown.counterpart(original) != opposite || other == null || other !in shown.accounts))
            throw BookRequestFailure(ServerProblem.Conflict)
        val patch = JSONObject().put("note", note.trim())
        if (signed != original.signed) {
            patch.put("amount", kotlin.math.abs(signed))
            if (opposite != null) patch.put("destinationAmount", kotlin.math.abs(signed))
        }
        return applyOnce("PUT", "/transactions/" + original.id, patch) { _, after ->
            check(original.copy(signed = signed, note = note.trim()) in after.posted)
            if (opposite != null && other != null) {
                val change = Math.subtractExact(original.signed, signed)
                check(other.copy(balance = checkedSum(other.balance, change)) in after.accounts)
                val peer = after.posted.single { it.id == opposite.id }
                check(peer.pair == original.pair && peer.account == other.id && peer.signed == -signed)
            }
            check(before.copy(balance = expected) in after.accounts)
        }
    }
}
internal fun CashSnapshot.counterpart(row: CashRecord): CashRecord? {
    val pair = row.pair ?: return null
    val both = posted.filter { it.pair == pair }
    val other = both.singleOrNull { it.id != row.id }
    if (both.size != 2 || row !in both || other == null || other.account == row.account ||
        row.signed == Long.MIN_VALUE || other.signed != -row.signed)
        throw BookRequestFailure(ServerProblem.Conflict)
    return other
}

internal fun CashSnapshot.upcoming(today: java.time.LocalDate, zone: java.time.ZoneId) =
    plans.filter { it.pair == null && it.time.atZone(zone).toLocalDate() in today..today.plusDays(6) }
        .sortedBy { it.time }

internal fun CashRecord.simple() = !split && !linked && pair == null

/** Only a transport that can send Idempotency-Key may enable a two-account transfer. */
internal interface CashCommandChannel : BookTransport {
    fun command(key: String, payload: JSONObject?): String
}

internal class TransferOrder(val from: CashAccount, val to: CashAccount, val amount: Long, val note: String) {
    val key = java.util.UUID.randomUUID().toString()
    init {
        require(from.id != to.id && amount in 1..999_999_999_999L && note.length <= 1000)
    }
}

internal fun verifyTransferReceipt(response: String, order: TransferOrder): String {
    val receipt = JSONObject(response).getJSONObject("response")
    check(receipt.getString("command") == order.key)
    val legs = receipt.getJSONArray("legs")
    check(legs.length() == 2)
    val debit = legs.getJSONObject(0)
    val credit = legs.getJSONObject(1)
    check(debit.getString("account") == order.from.id && credit.getString("account") == order.to.id)
    check(debit.getString("row").isNotBlank() && credit.getString("row").isNotBlank())
    check(debit.getString("row") != credit.getString("row"))
    check(debit.get("signedRupiah").toString().toBigDecimal().longValueExact() == -order.amount)
    check(credit.get("signedRupiah").toString().toBigDecimal().longValueExact() == order.amount)
    return debit.getString("pair").also { check(it.isNotBlank() && it == credit.getString("pair")) }
}
