package id.lajur.lab

import id.lajur.mobile.checkedSum
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant

/** Owned manual IDR accounts only. The legacy fixture remains cash only. A partial history must never stand in for a full balance. */
internal data class CashAccount(val id: String, val name: String, val balance: Long,
    val kind: String = "cash", val payment: String? = null, val credit: Long = 0)
internal data class SecondSource(val account: CashAccount, val amount: Long)
// A recipient grant must never be accepted by an owner command or added
// to the owner's total. Balance is requested separately each time it opens.
internal data class ReceivedAccount(val id: String, val name: String, val permission: String, val source: String)
internal data class PaymentShare(val id: String, val account: String, val amount: Long)
internal data class CashRecord(
    val id: String, val account: String, val category: String, val signed: Long,
    val note: String, val time: Instant, val payee: String? = null,
    val tags: Set<String> = emptySet(), val split: Boolean = false, val linked: Boolean = false,
    val pair: String? = null, val payment: String = "cash",
    val shares: List<PaymentShare> = emptyList(), val attachment: Boolean = false
) {
    val protectedDetails get() = shares.isNotEmpty() || attachment
}
internal class JournalCursor(val owner: Any, val ids: Set<String>, val tail: String)
internal data class CashSnapshot(
    val accounts: List<CashAccount>, val posted: List<CashRecord>, val trash: List<CashRecord>,
    val categories: List<ServerItem>, val truncated: Boolean,
    val payees: List<ServerItem> = emptyList(), val archived: List<CashAccount> = emptyList(),
    val opening: Map<String, Long> = emptyMap(), val plans: List<CashRecord> = emptyList(),
    val tags: List<ServerItem> = emptyList(),
    val expires: Map<String, Instant> = emptyMap(),
    val adjustments: List<AccountAdjustment> = emptyList(),
    val excludedAccounts: Int = 0,
    val excludedEntries: Int = 0,
    val revisions: Map<String, Instant> = emptyMap(),
    val versions: Map<String, String> = emptyMap(),
    val cursor: JournalCursor? = null,
    val received: List<ReceivedAccount> = emptyList(),
    val excludedTrashGroups: Int = 0
)

// Never add local amounts to a response or infer a balance from journal rows.
internal fun CashSnapshot.serverBalance(selection: CashAccount?): java.math.BigInteger {
    if (selection != null) {
        if (selection !in accounts) throw BookRequestFailure(ServerProblem.Conflict)
        return selection.balance.toBigInteger()
    }
    return accounts.fold(java.math.BigInteger.ZERO) { sum, a -> sum + a.balance.toBigInteger() }
}

// Android JSON can return a Double for a decimal token. Once rounded, it
// cannot be turned back into exact money, even when it looks like an integer.
internal fun JSONObject.exactRupiah(field: String): Long {
    val value = get(field)
    if (value is Double || value is Float) throw ArithmeticException("Inexact rupiah")
    return value.toString().toBigDecimal().longValueExact()
}

internal class ServerCash(private val http: BookTransport, windowed: Boolean) {
    constructor(http: BookTransport) : this(http, false)
    private val window = windowed && http is ReviewedWire
    private val ownerKey = Any()
    private var loadedLimit = if (window) 250 else 10_000
    private val pageSize = if (http is ReviewedWire) (if (window) 250 else 500) else 100
    val reviewed = (http as? ReviewedWire)?.let { ReviewedCommands(it) }
    private val manual = http is CashCommandChannel
    private fun JSONObject.key(field: String = "id") =
        getString(field).also { require(it.matches(Regex("[a-zA-Z0-9_-]{1,128}"))) }

    private fun array(path: String) = JSONObject(http.exchange("GET", path, null)).getJSONArray("response")
    private fun owner(row: JSONObject) = row.isNull("share") ||
        row.optJSONObject("share")?.opt("isOwner") == true

    private fun grant(row: JSONObject): ReceivedAccount? {
        val share = row.optJSONObject("share") ?: return null
        if (share.opt("isOwner") != false || row.optString("currencyCode") != "IDR" ||
            row.optString("type") != "system" || row.optString("status") != "active" ||
            row.optString("accountCategory") !in manualKinds) return null
        val permission = share.optString("permission")
        val source = share.optString("accessSource")
        if (permission !in setOf("read", "write", "manage") || source !in setOf("share", "household")) return null
        return ReceivedAccount(row.key(), row.getString("name"), permission, source)
    }

    fun readReceived(account: ReceivedAccount): Long {
        require(account.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val row = JSONObject(http.exchange("GET", "/accounts/" + account.id, null)).optJSONObject("response")
        if (row == null || grant(row) != account) throw BookRequestFailure(ServerProblem.Forbidden)
        return row.exactRupiah("currentBalance")
    }

    private fun account(row: JSONObject, status: String = "active"): CashAccount? {
        if (!owner(row) || row.optString("type") != "system" || row.optString("currencyCode") != "IDR" ||
            row.optString("status") != status) return null
        val kind = row.optString("accountCategory")
        if (kind !in manualKinds || (!manual && kind != "cash")) return null
        return CashAccount(row.key(), row.getString("name"), row.exactRupiah("currentBalance"), kind,
            if (row.isNull("defaultPaymentType")) null else row.getString("defaultPaymentType"),
            if (row.isNull("creditLimit")) 0L else row.exactRupiah("creditLimit"))
    }
    private fun readAccount(id: String, status: String = "active"): CashAccount {
        val row = JSONObject(http.exchange("GET", "/accounts/$id", null)).getJSONObject("response")
        return requireNotNull(account(row, status)).also { check(it.id == id) }
    }
    // Only collapsed, same-currency, independent manual payments can be
    // expanded. A linked bank row has its own date and its own provenance.
    private fun payment(row: JSONObject, ids: Set<String>): List<CashRecord> {
        val parts = row.optJSONArray("paymentParts")
        if (parts == null || parts.length() == 0) {
            if (!row.isNull("paymentParentId") || !row.isNull("paymentTotal")) return emptyList()
            return listOfNotNull(record(row, ids, details = true))
        }
        if (parts.length() < 2 || !row.isNull("paymentParentId") || row.isNull("paymentTotal"))
            return emptyList()
        val main = record(row, ids, details = true) ?: return emptyList()
        if (main.pair != null || main.linked || main.split) return emptyList()
        val shares = List(parts.length()) { i ->
            val leg = parts.getJSONObject(i)
            if (leg.opt("isLinked") != false || leg.optString("currencyCode") != "IDR" ||
                leg.optString("accountId") !in ids) return emptyList()
            val amount = leg.exactRupiah("amount")
            if (amount <= 0 || leg.exactRupiah("paymentAmount") != amount) return emptyList()
            PaymentShare(leg.key("transactionId"), leg.key("accountId"), amount)
        }
        if (shares.distinctBy { it.id }.size != shares.size ||
            shares.distinctBy { it.account }.size != shares.size ||
            shares.first() != PaymentShare(main.id, main.account, kotlin.math.abs(main.signed)) ||
            shares.fold(java.math.BigInteger.ZERO) { a, b -> a + b.amount.toBigInteger() } !=
                row.exactRupiah("paymentTotal").toBigInteger()) throw BookRequestFailure(ServerProblem.Conflict)
        return shares.map {
            main.copy(id = it.id, account = it.account, signed = if (main.signed < 0) -it.amount else it.amount,
                payment = if (it.id == main.id) main.payment else "", shares = shares)
        }
    }

    private fun record(row: JSONObject, ids: Set<String>, planned: Boolean = false,
        details: Boolean = false): CashRecord? {
        val transfer = row.optString("transferNature") == "transfer_between_user_accounts"
        if (row.optString("accountId") !in ids || row.optString("currencyCode") != "IDR" ||
            (!transfer && row.optString("transferNature") != "not_transfer") || row.optBoolean("isPlanned") != planned ||
            row.optBoolean("isBalanceAdjustment") || (!details && row.optBoolean("hasAttachments")) ||
            (row.optJSONArray("transactionGroups")?.length() ?: 0) > 0 ||
            (!details && ((row.optJSONArray("paymentParts")?.length() ?: 0) > 0 || !row.isNull("paymentParentId"))) ||
            (!transfer && (row.isNull("categoryId") ||
                (if (manual) row.optString("paymentType") !in paymentKinds else row.optString("paymentType") != "cash")))) return null
        val amount = row.exactRupiah("amount")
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
            if (transfer) row.key("transferId") else null,
            if (row.isNull("paymentType")) "cash" else row.getString("paymentType"),
            attachment = row.optBoolean("hasAttachments"))
    }

    fun load(next: CashSnapshot? = null): CashSnapshot = read(next)

    private fun read(next: CashSnapshot? = null, confirming: Boolean = false, firstPage: Boolean = false): CashSnapshot {
        val cursor = next?.cursor
        if (next != null && (cursor == null || cursor.owner !== ownerKey))
            throw BookRequestFailure(ServerProblem.Conflict)
        var all = array("/accounts")
        fun activeAccounts() = (0 until all.length()).mapNotNull { account(all.getJSONObject(it)) }
        val initialAccounts = activeAccounts()
        // A delayed commit can land between reading accounts and settling its receipt.
        val accounts = if (!confirming && reviewed?.resume(initialAccounts) == true) {
            all = array("/accounts")
            activeAccounts()
        } else initialAccounts
        if (next != null && next.accounts != accounts) throw BookRequestFailure(ServerProblem.Conflict)
        val versions = next?.versions?.toMutableMap() ?: mutableMapOf()
        next?.trash?.forEach { versions.remove(it.id) }
        val ids = accounts.map { it.id }.toSet()
        check(accounts.size == ids.size)
        val archived = (0 until all.length()).mapNotNull { account(all.getJSONObject(it), "archived") }
        if (archived.map { it.id }.toSet().size != archived.size || archived.any { it.id in ids })
            throw BookRequestFailure(ServerProblem.Conflict)
        val received = (0 until all.length()).mapNotNull { grant(all.getJSONObject(it)) }
        val receivedIds = received.map { it.id }.toSet()
        if (receivedIds.size != received.size || receivedIds.any { it in ids } || archived.any { it.id in receivedIds })
            throw BookRequestFailure(ServerProblem.Conflict)
        val posted = next?.posted?.toMutableList() ?: mutableListOf()
        val plans = next?.plans?.toMutableList() ?: mutableListOf()
        val adjustments = next?.adjustments?.toMutableList() ?: mutableListOf()
        val opening = (0 until all.length()).map { all.getJSONObject(it) }
            .filter { it.optString("id") in ids && !it.isNull("initialBalance") && account(it) != null }
            .associate { it.key() to it.exactRupiah("initialBalance") }
        val visited = cursor?.ids?.toMutableSet() ?: linkedSetOf()
        val revisions = next?.revisions?.toMutableMap() ?: mutableMapOf()
        val limit = when {
            cursor != null -> minOf(10_000, visited.size + pageSize)
            firstPage && window -> pageSize
            else -> loadedLimit
        }
        var more = true
        // Paginate by raw rows, including entries excluded from this cash projection.
        while (more && visited.size < limit) {
            val overlap = if (reviewed != null && visited.isNotEmpty()) 1 else 0
            val offset = visited.size - overlap
            val requested = minOf(pageSize, limit - visited.size) + overlap
            val entries = array("/transactions?limit=$requested" + if (offset == 0) "" else "&offset=$offset")
            check(entries.length() <= requested)
            if (overlap == 1) {
                val last = entries.optJSONObject(0)
                val tail = visited.last()
                if (last == null || last.key() != tail || last.optString("reviewVersion") != versions[tail])
                    throw BookRequestFailure(ServerProblem.Conflict)
            }
            for (i in overlap until entries.length()) {
                val row = entries.getJSONObject(i)
                val id = row.key()
                if (!visited.add(id)) throw BookRequestFailure(ServerProblem.Conflict)
                if (!row.isNull("reviewVersion")) versions[id] = row.getString("reviewVersion")
                if (!row.isNull("updatedAt")) revisions[id] = Instant.parse(row.getString("updatedAt"))
                if (manual && row.optBoolean("isBalanceAdjustment") && row.optString("accountId") in ids &&
                    row.optString("currencyCode") == "IDR" && !row.optBoolean("isPlanned")) {
                    adjustments.add(adjustment(row))
                } else if (row.optBoolean("isPlanned")) record(row, ids, true)?.let { plans.add(it) }
                else {
                    val rows = payment(row, ids)
                    if (rows.size == 2) {
                        val leg = row.getJSONArray("paymentParts").getJSONObject(1)
                        if (!leg.isNull("reviewVersion")) versions[rows.last().id] = leg.getString("reviewVersion")
                    }
                    posted.addAll(rows)
                }
            }
            more = entries.length() == requested
        }
        val extra = posted.filter { it.shares.isNotEmpty() && it.id != it.shares.first().id }
        val secondary = extra.map { it.id }.toSet()
        if (secondary.size != extra.size || secondary.any { it in visited })
            throw BookRequestFailure(ServerProblem.Conflict)
        val deleted = array("/transactions/trash")
        val trash = mutableListOf<CashRecord>()
        var includedGroups = 0
        val expires = mutableMapOf<String, Instant>()
        for (index in 0 until deleted.length()) {
            val group = deleted.getJSONObject(index)
            val legs = group.getJSONArray("transactions")
            val kept = group.optJSONObject("kept")
            val links = group.optJSONArray("links") ?: JSONArray()
            if (legs.length() !in 1..2 || (kept?.optInt("attachments") ?: 0) != 0 ||
                (0 until links.length()).any {
                    val link = links.getJSONObject(it)
                    link.optString("kind") != "refund" || link.optBoolean("counterpartInTrash")
                }) continue
            if ((0 until legs.length()).any { !legs.getJSONObject(it).isNull("paymentTotal") }) continue
            val recovered = (0 until legs.length()).mapNotNull { record(legs.getJSONObject(it), ids) }
            if (recovered.size != legs.length()) continue
            val previousSize = trash.size
            if (recovered.size == 2) {
                val (a, b) = recovered
                if (a.pair != null && a.pair == b.pair && a.signed == -b.signed && a.account != b.account &&
                    links.length() == 0 && (kept?.optInt("splits") ?: 0) == 0) trash.addAll(recovered)
            } else {
                val row = recovered.single()
                if (row.pair == null) trash.add(row.copy(split = (kept?.optInt("splits") ?: 0) > 0,
                    linked = links.length() > 0 || row.linked))
            }
            if (trash.size == previousSize) continue
            includedGroups++
            for (i in recovered.indices) {
                val leg = legs.getJSONObject(i)
                if (!leg.isNull("reviewVersion")) versions[recovered[i].id] = leg.getString("reviewVersion")
            }
            if (!group.isNull("expiresAt")) {
                val expiry = Instant.parse(group.getString("expiresAt"))
                for (row in recovered) expires[row.id] = expiry
            }
        }
        if (trash.any { it.id in visited || it.id in secondary } || trash.distinctBy { it.id }.size != trash.size)
            throw BookRequestFailure(ServerProblem.Conflict)
        val categories = next?.categories ?: ServerCatalog(http).list(ServerDirectory.Category).let { items ->
            if (http is SessionChannel && http is ReviewedWire) try {
                CategorySequence(http).sorted(items)
            } catch (cancel: java.util.concurrent.CancellationException) {
                throw cancel
            } catch (failure: Exception) {
                if (failure is BookRequestFailure && failure.problem == ServerProblem.Expired) throw failure
                // Ordering alone must not hide the ledger if preferences cannot be loaded.
                items
            } else items
        }.filterNot { it.locked }
        val payees = next?.payees ?: ServerCatalog(http).list(ServerDirectory.Payee)
        val tags = next?.tags ?: ServerCatalog(http).list(ServerDirectory.Tag)
        val continuation = if (window && more && visited.size < 10_000)
            JournalCursor(ownerKey, visited, visited.last()) else null
        if (window) loadedLimit = limit
        return CashSnapshot(accounts, posted, trash, categories, more, payees, archived, opening, plans, tags, expires, adjustments,
            all.length() - accounts.size, visited.size - (posted.size - secondary.size) - plans.size - adjustments.size, revisions, versions, continuation, received, deleted.length() - includedGroups)
    }

    private fun adjustment(row: JSONObject): AccountAdjustment {
        val amount = row.exactRupiah("amount")
        check(amount > 0)
        val delta = when (row.getString("transactionType")) {
            "income" -> amount
            "expense" -> -amount
            else -> throw BookRequestFailure(ServerProblem.Invalid)
        }
        return AccountAdjustment(row.key(), row.key("accountId"), delta,
            if (row.isNull("note")) "" else row.getString("note"), Instant.parse(row.getString("time")))
    }

    // A restored or backdated record can fall outside the visible window.
    // Fetch only its IDs for verification. Never splice that evidence into
    // the feed, its pagination cursor, forecasts or the user's flow totals.
    private fun evidence(snapshot: CashSnapshot, ids: Set<String>): CashSnapshot {
        if (!snapshot.truncated || ids.isEmpty()) return snapshot
        val known = snapshot.posted.mapTo(mutableSetOf()) { it.id }
        snapshot.plans.mapTo(known) { it.id }
        snapshot.adjustments.mapTo(known) { it.id }
        val missing = ids - known
        if (missing.isEmpty()) return snapshot
        check(snapshot.trash.none { it.id in missing })
        val accounts = snapshot.accounts.map { it.id }.toSet()
        val actual = mutableListOf<CashRecord>()
        val plans = mutableListOf<CashRecord>()
        val changes = mutableListOf<AccountAdjustment>()
        for (batch in missing.chunked(50)) {
            val expected = batch.toMutableSet()
            val result = array("/transactions/by-ids?ids=" + batch.joinToString(","))
            check(result.length() == expected.size)
            for (n in 0 until result.length()) {
                val row = result.getJSONObject(n)
                check(expected.remove(row.key()) && row.key("accountId") in accounts && row.getString("currencyCode") == "IDR")
                val planned = row.optBoolean("isPlanned")
                when {
                    row.optBoolean("isBalanceAdjustment") -> {
                        check(manual && !planned)
                        changes.add(adjustment(row))
                    }
                    planned -> plans.add(requireNotNull(record(row, accounts, true)))
                    else -> actual.add(requireNotNull(record(row, accounts)))
                }
            }
            check(expected.isEmpty())
        }
        return snapshot.copy(posted = snapshot.posted + actual, plans = snapshot.plans + plans,
            adjustments = snapshot.adjustments + changes, cursor = null)
    }

    fun transferEvidence(snapshot: CashSnapshot, receipt: String, key: String, source: String): CashSnapshot {
        if (reviewed == null || !snapshot.truncated) return snapshot
        val proof = JSONObject(receipt).getJSONObject("response")
        check(proof.getString("command") == key)
        val legs = proof.getJSONArray("legs")
        check(legs.length() == 2 && legs.getJSONObject(0).key("account") == source)
        val accounts = snapshot.accounts.map { it.id }.toSet()
        val ids = List(2) { i ->
            val leg = legs.getJSONObject(i)
            check(leg.key("account") in accounts)
            leg.key("row")
        }.toSet()
        check(ids.size == 2)
        return evidence(snapshot, ids)
    }

    private fun verifyWrite(request: JSONObject?, reply: String, snapshot: CashSnapshot): CashSnapshot {
        if (request == null || !snapshot.truncated) return snapshot
        val op = request.getString("operation")
        if (op == "trash" || op == "purge" || op == "configure") return snapshot
        val ids = JSONObject(reply).getJSONObject("response").getJSONArray("ids")
        val expected = List(ids.length()) { ids.getString(it) }.toMutableSet()
        if (op == "post") {
            val rows = request.getJSONArray("rows")
            for (i in 0 until rows.length()) expected.add(rows.getJSONObject(i).key())
        }
        return evidence(snapshot, expected)
    }

    private fun applyOnce(method: String, path: String, payload: JSONObject?,
        request: JSONObject? = null, verify: (String, CashSnapshot) -> Unit): CashSnapshot {
        var sent = false
        try {
            val reply = if (request != null) requireNotNull(reviewed).send(request) else http.exchange(method, path, payload)
            sent = true
            // A reviewed journal write invalidates the old cursor. Refresh the
            // first page and read touched IDs separately. Balance adjustments
            // still compare the entire previous projection before acceptance.
            val next = read(confirming = request != null,
                firstPage = request != null && request.getString("operation") !in setOf("adjust", "configure"))
            verify(reply, verifyWrite(request, reply, next))
            if (request != null) requireNotNull(reviewed).acknowledge(request)
            return next
        } catch (failure: Exception) {
            if (failure is java.util.concurrent.CancellationException) throw failure
            if (failure is BookRequestFailure && (failure.problem == ServerProblem.Expired ||
                (!sent && failure.problem != ServerProblem.Unavailable))) throw failure
            throw BookRequestFailure(ServerProblem.Unconfirmed)
        }
    }
    fun create(name: String, initial: Long, kind: String = "cash"): CashSnapshot {
        require(kind in manualKinds && (manual || kind == "cash"))
        require(initial in -999_999_999_999L..999_999_999_999L && name.trim().length in 1..100 && name.none { it.isISOControl() })
        val payload = JSONObject().put("type", "system").put("currencyCode", "IDR")
            .put("accountCategory", kind).put("initialBalance", initial).put("name", name.trim())
        return applyOnce("POST", "/accounts", payload) { reply, after ->
            val id = JSONObject(reply).getJSONObject("response").key()
            val saved = after.accounts.single { it.id == id }
            check(saved.name == name.trim() && saved.balance == initial && saved.kind == kind)
        }
    }
    fun configure(before: CashAccount, oldOpening: Long, update: AccountSettings): CashSnapshot {
        require(manual && update.kind in manualKinds &&
            (update.payment == null || update.payment in paymentKinds))
        require(update.credit in 0..999_999_999_999L && update.opening in -999_999_999_999L..999_999_999_999L)
        val expected = before.copy(kind = update.kind, payment = update.payment, credit = update.credit,
            balance = checkedSum(before.balance, Math.subtractExact(update.opening, oldOpening)))
        require(expected != before)
        val snapshot = load()
        if (before !in snapshot.accounts || snapshot.opening[before.id] != oldOpening)
            throw BookRequestFailure(ServerProblem.Conflict)
        val patch = JSONObject()
        if (update.kind != before.kind) patch.put("accountCategory", update.kind)
        if (update.payment != before.payment) patch.put("defaultPaymentType", update.payment ?: JSONObject.NULL)
        if (update.credit != before.credit) patch.put("creditLimit", update.credit)
        if (update.opening != oldOpening) patch.put("initialBalance", update.opening)
        fun encode(value: AccountSettings) = JSONObject().put("kind", value.kind)
            .put("payment", value.payment ?: JSONObject.NULL).put("credit", value.credit).put("opening", value.opening)
        val reviewedSettings = JSONObject()
            .put("before", encode(AccountSettings(before.kind, before.payment, before.credit, oldOpening)))
            .put("after", encode(update))
        val command = reviewed?.request("configure", snapshot, emptyList(), before, reviewedSettings)
        return applyOnce("PUT", "/accounts/" + before.id, patch, command) { _, after ->
            check(expected in after.accounts && after.opening[before.id] == update.opening)
            check(after.posted.filter { it.account == before.id }.toSet() ==
                snapshot.posted.filter { it.account == before.id }.toSet())
        }
    }

    fun adjust(shown: CashSnapshot, before: CashAccount, target: Long, note: String, day: java.time.LocalDate?): CashSnapshot {
        require(manual && (!shown.truncated || reviewed != null) && target != before.balance && target in -999_999_999_999L..999_999_999_999L)
        require(before in shown.accounts && note.length <= 1000)
        val delta = Math.subtractExact(target, before.balance)
        val body = JSONObject().put("targetBalance", target)
        if (note.isNotBlank()) body.put("note", note.trim())
        val zone = java.time.ZoneId.systemDefault()
        if (day != null) {
            val today = java.time.LocalDate.now(zone)
            require(day <= today)
            if (day < today) body.put("time", requireNotNull(plannedTime(day.toString(), zone)).toString())
        }
        val latest = if (reviewed != null) shown else load()
        if ((latest.truncated && reviewed == null) || before !in latest.accounts || shown.opening[before.id] != latest.opening[before.id] ||
            shown.adjustments.filter { it.account == before.id }.toSet() != latest.adjustments.filter { it.account == before.id }.toSet())
            throw BookRequestFailure(ServerProblem.Conflict)
        if (reviewed == null) checkCurrent(before)
        val request = reviewed?.request("adjust", shown, emptyList(), before, body)
        return applyOnce("POST", "/accounts/" + before.id + "/balance-adjustment", body, request) { reply, after ->
            val result = JSONObject(reply).getJSONObject("response")
            val changed = before.copy(balance = target)
            check(changed in after.accounts)
            val id = if (request != null) result.getJSONArray("ids").getString(0) else {
                check(result.exactRupiah("previousBalance") == before.balance && result.exactRupiah("newBalance") == target)
                check(account(result.getJSONObject("account")) == changed)
                result.getJSONObject("transaction").key()
            }
            val row = after.adjustments.single { it.id == id }
            check(row.account == before.id && row.signed == delta && (note.isBlank() || row.note == note.trim()))
            if (day != null) check(row.time.atZone(zone).toLocalDate() == day)
            check(after.opening == latest.opening)
            if (!latest.truncated) {
                check(after.posted.toSet() == latest.posted.toSet())
                check(after.adjustments.size == latest.adjustments.size + 1 && after.adjustments.containsAll(latest.adjustments))
            } else {
                check(request != null && latest.adjustments.none { it.id == id })
                check(after.posted.all { it in latest.posted } && after.adjustments.all { it.id == id || it in latest.adjustments })
            }
        }
    }

    private fun checkCurrent(expected: CashAccount) {
        require(expected.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        if (readAccount(expected.id) != expected) throw BookRequestFailure(ServerProblem.Conflict)
    }
    fun post(before: CashAccount, category: ServerItem, signed: Long, note: String,
        payee: ServerItem? = null, part: Pair<ServerItem, Long>? = null, refund: CashRecord? = null,
        payment: String = "cash", plan: Instant? = null, shown: CashSnapshot? = null,
        second: SecondSource? = null): CashSnapshot {
        require(plan == null || (manual && refund == null))
        require(payment in paymentKinds && (manual || payment == "cash"))
        require(signed != 0L && signed in -999_999_999_999L..999_999_999_999L && note.length <= 1000)
        require(!category.locked)
        if (second != null) {
            require(reviewed != null && manual && plan == null && part == null && refund == null)
            require(signed < 0 && second.amount in 1 until -signed && second.account.id != before.id)
            if (shown == null || second.account !in shown.accounts) throw BookRequestFailure(ServerProblem.Conflict)
            checkCurrent(second.account)
        }
        val primary = signed + (second?.amount ?: 0L)
        val expected = if (plan == null) checkedSum(before.balance, primary) else before.balance
        val otherBalance = second?.let { checkedSum(it.account.balance, -it.amount) }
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
            val latest = if (reviewed != null) requireNotNull(shown) else load()
            if (shown == null || refund !in latest.posted || before !in latest.accounts)
                throw BookRequestFailure(ServerProblem.Conflict)
            shown.checkPostedRevision(latest, listOf(refund))
        }
        val payload = JSONObject().put("accountId", before.id).put("categoryId", category.id)
            .put("transactionType", if (signed < 0) "expense" else "income")
            .put("amount", kotlin.math.abs(primary))
            .put("transferNature", "not_transfer").put("paymentType", payment).put("note", note.trim())
            .put("tagIds", JSONArray(tags.toList()))
        if (plan != null) payload.put("isPlanned", true).put("time", plan.toString())
        payee?.let { payload.put("payeeId", it.id).put("payeeLocked", true) }
        part?.let { payload.put("splits", JSONArray().put(JSONObject().put("categoryId", it.first.id).put("amount", it.second))) }
        refund?.let { payload.put("refundForTxId", it.id).put("refundForAmount", signed) }
        second?.let { payload.put("paymentLegs", JSONArray().put(JSONObject()
            .put("accountId", it.account.id).put("amount", it.amount))) }
        val request = reviewed?.request("post", requireNotNull(shown), listOfNotNull(refund), before, payload,
            second?.account)
        return applyOnce("POST", "/transactions", payload, request) { reply, after ->
            val id = if (request != null) JSONObject(reply).getJSONObject("response").getJSONArray("ids").getString(0)
            else {
                val saved = JSONObject(reply).getJSONArray("response")
                check(saved.length() == 1)
                saved.getJSONObject(0).key()
            }
            val row = (if (plan == null) after.posted else after.plans).single { it.id == id }
            if (plan != null) check(row.time == plan && after.posted.none { it.id == id })
            check(row.payment == payment && row.signed == primary && row.note == note.trim() && row.category == category.id && row.account == before.id)
            check(payee == null || row.payee == payee.id)
            check(row.tags.containsAll(tags))
            check(row.split == (part != null))
            if (second == null) check(row.shares.isEmpty())
            else {
                check(row.shares.size == 2)
                val other = after.posted.single { it.id == row.shares.last().id }
                check(other.account == second.account.id && other.signed == -second.amount &&
                    other.shares == row.shares && other.signed + row.signed == signed)
                check(second.account.copy(balance = requireNotNull(otherBalance)) in after.accounts)
            }
            if (refund != null) check(row.linked && after.posted.single { it.id == refund.id }.linked)
            check(before.copy(balance = expected) in after.accounts)
        }
    }
    fun moveSelection(shown: CashSnapshot, selected: List<CashRecord>, restore: Boolean): CashSnapshot {
        require(selected.size in 1..20 && selected.distinctBy { it.id }.size == selected.size)
        require(selected.all { it.simple() && it.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")) })
        val latest = if (reviewed != null) shown else load()
        if (restore) shown.checkTrashRevision(latest, selected)
        else shown.checkPostedRevision(latest, selected)
        val source = if (restore) latest.trash else latest.posted
        val expected = selected.groupBy { it.account }.map { (key, rows) ->
            val account = shown.accounts.single { it.id == key }
            if (account !in latest.accounts || !source.containsAll(rows))
                throw BookRequestFailure(ServerProblem.Conflict)
            val delta = rows.fold(java.math.BigInteger.ZERO) { total, row -> total + row.signed.toBigInteger() }
            val balance = account.balance.toBigInteger() + (if (restore) delta else -delta)
            account.copy(balance = balance.checkedBookLong())
        }
        val single = !restore && selected.size == 1
        val payload = if (single) null else JSONObject().put("transactionIds", JSONArray(selected.map { it.id }))
        val path = when {
            restore -> "/transactions/trash/restore"
            single -> "/transactions/" + selected.single().id
            else -> "/transactions/bulk-delete"
        }
        return applyOnce(if (single) "DELETE" else "POST", path, payload,
            reviewed?.request(if (restore) "restore" else "trash", shown, selected)) { _, after ->
            val destination = (if (restore) after.posted else after.trash).associateBy { it.id }
            for (row in selected) {
                // Trash contains counts instead of the journal's expanded tag records.
                check(destination[row.id]?.copy(tags = emptySet()) == row.copy(tags = emptySet()))
            }
            check(after.accounts.containsAll(expected))
        }
    }

    fun resolveTrash(shown: CashSnapshot, picked: List<CashRecord>, purge: Boolean): CashSnapshot {
        val legs = shown.expandedTrash(picked)
        val current = if (reviewed != null) shown else load()
        shown.checkTrashRevision(current, picked)
        val expected = legs.groupBy { it.account }.map { (id, changes) ->
            val account = shown.accounts.single { it.id == id }
            if (account !in current.accounts) throw BookRequestFailure(ServerProblem.Conflict)
            if (purge) account else account.copy(balance = changes.fold(account.balance.toBigInteger()) {
                sum, leg -> sum + leg.signed.toBigInteger()
            }.checkedBookLong())
        }
        // Use the reviewed IDs, never a wildcard that would affect new arrivals.
        val ids = legs.filter { it.pair == null || it.signed < 0 }.map { it.id }
        require(ids.size in 1..500)
        val path = if (purge) "/transactions/trash/delete" else "/transactions/trash/restore"
        return applyOnce("POST", path, JSONObject().put("transactionIds", JSONArray(ids)),
            reviewed?.request(if (purge) "purge" else "restore", shown, legs)) { reply, after ->
            val result = JSONObject(reply).getJSONObject("response")
            val returned = result.getJSONArray(if (reviewed != null) "ids" else if (purge) "deletedIds" else "restoredIds")
            check(returned.length() == legs.size && List(returned.length()) { returned.getString(it) }.toSet() ==
                legs.map { it.id }.toSet())
            if (!purge && reviewed == null) check(result.getInt("droppedRefundLinks") == 0)
            check(after.accounts.containsAll(expected))
            val active = after.posted.associateBy { it.id }
            val remaining = after.trash.map { it.id }.toSet()
            for (leg in legs) {
                check(leg.id !in remaining)
                if (purge) check(leg.id !in active)
                else check(active[leg.id]?.copy(tags = emptySet()) == leg.copy(tags = emptySet()))
            }
        }
    }

    fun tagSelection(selected: List<CashRecord>, tag: ServerItem, add: Boolean,
        shown: CashSnapshot): CashSnapshot {
        require(selected.size in 1..20 && selected.distinctBy { it.id }.size == selected.size)
        require(selected.all { !it.protectedDetails && it.pair == null && it.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")) &&
            (!add || tag.id in it.tags || it.tags.size < 20) })
        require(tag.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val before = if (reviewed != null) shown else load()
        shown.checkPostedRevision(before, selected)
        if (tag !in before.tags || !before.posted.containsAll(selected)) throw BookRequestFailure(ServerProblem.Conflict)
        val body = JSONObject().put("transactionIds", JSONArray(selected.map { it.id }))
        val payload = JSONObject().put("tag", tag.id).put("name", tag.name).put("add", add)
            .put("prior", JSONArray().also { prior -> selected.forEach { prior.put(JSONArray(it.tags.sorted())) } })
        val command = reviewed?.request("tags", shown, selected, payload = payload)
        return applyOnce(if (add) "POST" else "DELETE", "/tags/" + tag.id + "/transactions", body, command) { _, after ->
            check(before.accounts.toSet() == after.accounts.toSet())
            for (row in selected) {
                val ids = if (add) row.tags + tag.id else row.tags - tag.id
                check(row.copy(tags = ids) in after.posted)
            }
        }
    }

    // Transfer twins are expanded by the server. Submit one ID, verify both rows and both balances.
    fun moveLinked(shown: CashSnapshot, row: CashRecord, restore: Boolean): CashSnapshot {
        require(!row.protectedDetails && !row.simple() && row.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        val selected = shown.moveGroup(row, restore)
        val current = if (reviewed != null) shown else load()
        if (restore) shown.checkTrashRevision(current, listOf(row))
        else {
            shown.checkPostedRevision(current, selected)
            if (current.moveGroup(row, false) != selected) throw BookRequestFailure(ServerProblem.Conflict)
        }
        val expected = selected.map { leg ->
            val account = shown.accounts.single { it.id == leg.account }
            if (account !in current.accounts) throw BookRequestFailure(ServerProblem.Conflict)
            account.copy(balance = checkedSum(account.balance, if (restore) leg.signed else Math.negateExact(leg.signed)))
        }
        val payload = if (restore) JSONObject().put("transactionIds", JSONArray().put(row.id)) else null
        return applyOnce(if (restore) "POST" else "DELETE",
            if (restore) "/transactions/trash/restore" else "/transactions/" + row.id, payload,
            reviewed?.request(if (restore) "restore" else "trash", shown, selected)) { _, after ->
            val destination = if (restore) after.posted else after.trash
            for (leg in selected) {
                check(destination.single { it.id == leg.id }.copy(tags = emptySet()) == leg.copy(tags = emptySet()))
            }
            check(after.accounts.containsAll(expected))
        }
    }

    fun transfer(order: TransferOrder, readOnly: Boolean = false,
        recovery: TransferRecovery? = null, rememberCommand: Boolean = false): CashSnapshot {
        val channel = http as? CashCommandChannel ?: throw BookRequestFailure(ServerProblem.Forbidden)
        val debit = order.from.copy(balance = checkedSum(order.from.balance, -order.amount))
        val credit = order.to.copy(balance = checkedSum(order.to.balance, order.amount))
        if (!readOnly) {
            if (reviewed == null) {
                checkCurrent(order.from)
                checkCurrent(order.to)
            }
            val body = JSONObject().put("accountId", order.from.id).put("destinationAccountId", order.to.id)
                .put("transferNature", "transfer_between_user_accounts").put("paymentType", "cash")
                .put("amount", order.amount).put("destinationAmount", order.amount)
                .put("transactionType", "expense").put("note", order.note)
            if (recovery?.find(order.from.id) != null) throw BookRequestFailure(ServerProblem.Conflict)
            if (rememberCommand) requireNotNull(recovery).reserve(order)
            try {
                val payload = if (reviewed == null) body else JSONObject().put("payload", body)
                    .put("review", JSONObject().put("source", order.from.balance).put("destination", order.to.balance))
                channel.command(order.key, payload)
            } catch (e: BookRequestFailure) {
                if (e.problem != ServerProblem.Unavailable && e.problem != ServerProblem.Unconfirmed) {
                    recovery?.clear(order.from.id, order.key)
                    throw e
                }
            } catch (_: java.io.IOException) {
                // The response may have been lost after commit. Look up the original command only.
            }
        }
        try {
            val receipt = channel.command(order.key, null)
            val pair = verifyTransferReceipt(receipt, order)
            return read(firstPage = true).also { visible ->
                val snapshot = transferEvidence(visible, receipt, order.key, order.from.id)
                check(debit in snapshot.accounts && credit in snapshot.accounts)
                val legs = snapshot.posted.filter { it.pair == pair }
                check(legs.size == 2 && legs.single { it.account == debit.id }.signed == -order.amount &&
                    legs.single { it.account == credit.id }.signed == order.amount)
                verifyPostedTransfer(receipt, order.key, snapshot)
                recovery?.clear(order.from.id, order.key)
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

    fun correctPayment(shown: CashSnapshot, main: CashRecord, signed: Long, other: SecondSource, note: String): CashSnapshot {
        val commands = requireNotNull(reviewed)
        val leg = requireNotNull(shown.paymentPeer(main))
        val account = shown.accounts.single { it.id == main.account }
        require(other.account.id == leg.account && other.account in shown.accounts)
        require(signed in -999_999_999_999L..-1L && other.amount in 1..(999_999_999_999L + signed))
        require(note.length <= 1000)
        val payload = JSONObject().put("note", note.trim()).put("amount", -signed).put("secondAmount", other.amount)
        val request = commands.request("edit", shown, listOf(main, leg), payload = payload)
        val firstBalance = checkedSum(account.balance, Math.subtractExact(signed, main.signed))
        val secondBalance = checkedSum(other.account.balance, Math.subtractExact(-other.amount, leg.signed))
        return applyOnce("POST", "/transactions/reviewed", null, request) { _, after ->
            val shares = listOf(main.shares.first().copy(amount = -signed), main.shares.last().copy(amount = other.amount))
            check(main.copy(signed = signed, note = note.trim(), shares = shares) in after.posted)
            check(leg.copy(signed = -other.amount, note = note.trim(), shares = shares) in after.posted)
            check(account.copy(balance = firstBalance) in after.accounts)
            check(other.account.copy(balance = secondBalance) in after.accounts)
        }
    }

    fun correct(before: CashAccount, original: CashRecord, signed: Long, note: String, shown: CashSnapshot): CashSnapshot {
        require(!original.protectedDetails && original.account == before.id && (signed < 0) == (original.signed < 0))
        require(original.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")))
        require(!original.linked || signed == original.signed)
        require(signed != 0L && signed in -999_999_999_999L..999_999_999_999L && note.length <= 1000)
        val expected = checkedSum(before.balance, Math.subtractExact(signed, original.signed))
        val latest = if (reviewed != null) shown else load()
        if (before !in latest.accounts || original !in latest.posted) throw BookRequestFailure(ServerProblem.Conflict)
        val opposite = latest.counterpart(original)
        shown.checkPostedRevision(latest, listOfNotNull(original, opposite))
        val other = opposite?.let { peer -> latest.accounts.single { it.id == peer.account } }
        if (opposite != null && (shown.counterpart(original) != opposite || other == null || other !in shown.accounts))
            throw BookRequestFailure(ServerProblem.Conflict)
        val patch = JSONObject().put("note", note.trim())
        if (signed != original.signed) {
            patch.put("amount", kotlin.math.abs(signed))
            if (opposite != null) patch.put("destinationAmount", kotlin.math.abs(signed))
        }
        val request = reviewed?.request("edit", shown, listOfNotNull(original, opposite),
            payload = JSONObject(patch.toString()).apply { remove("destinationAmount") })
        return applyOnce("PUT", "/transactions/" + original.id, patch, request) { _, after ->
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
// Catch edits followed by an apparent return to the original values.
// Compare only the selected rows. The server still needs an atomic precondition.
private fun CashSnapshot.checkPostedRevision(current: CashSnapshot, rows: List<CashRecord>) {
    if (rows.any { it !in posted || revisions[it.id] != current.revisions[it.id] })
        throw BookRequestFailure(ServerProblem.Conflict)
}

// Another client may restore and delete the very same IDs between review
// and confirmation. Compare the deletion window on both legs when supplied.
// This preflight cannot replace an atomic version check on the server.
internal fun CashSnapshot.checkTrashRevision(current: CashSnapshot, picked: List<CashRecord>,
    now: Instant = Instant.now()) {
    val reviewed = expandedTrash(picked)
    if (current.expandedTrash(picked) != reviewed || reviewed.any {
            versions[it.id] != current.versions[it.id] ||
                expires[it.id] != current.expires[it.id] || expires[it.id]?.isAfter(now) == false
        })
        throw BookRequestFailure(ServerProblem.Conflict)
}

internal fun CashSnapshot.expandedTrash(picked: List<CashRecord>): List<CashRecord> {
    require(picked.size in 1..500 && picked.distinctBy { it.id }.size == picked.size)
    val rows = picked.flatMap { moveGroup(it, true) }.distinctBy { it.id }
    require(rows.all { !it.protectedDetails && it.id.matches(Regex("[a-zA-Z0-9_-]{1,128}")) })
    return rows
}

internal fun CashSnapshot.moveGroup(row: CashRecord, restore: Boolean): List<CashRecord> {
    val source = if (restore) trash else posted
    if (row !in source) throw BookRequestFailure(ServerProblem.Conflict)
    val other = counterpart(row, source)
    return if (other == null) listOf(row) else listOf(row, other)
}

internal fun CashSnapshot.counterpart(row: CashRecord, source: List<CashRecord> = posted): CashRecord? {
    val pair = row.pair ?: return null
    val both = source.filter { it.pair == pair }
    val other = both.singleOrNull { it.id != row.id }
    if (both.size != 2 || row !in both || other == null || other.account == row.account ||
        row.signed == Long.MIN_VALUE || other.signed != -row.signed)
        throw BookRequestFailure(ServerProblem.Conflict)
    return other
}

internal fun CashSnapshot.upcoming(today: java.time.LocalDate, zone: java.time.ZoneId) =
    plans.filter { it.pair == null && it.time.atZone(zone).toLocalDate() in today..today.plusDays(6) }
        .sortedBy { it.time }

internal fun CashRecord.simple() = !protectedDetails && !split && !linked && pair == null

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
    check(debit.exactRupiah("signedRupiah") == -order.amount)
    check(credit.exactRupiah("signedRupiah") == order.amount)
    return debit.getString("pair").also { check(it.isNotBlank() && it == credit.getString("pair")) }
}

// The owning main entry is the only edit point. A hidden, stale or linked leg
// must never be reconstructed from the total or sent as a single-row edit.
internal fun CashSnapshot.paymentPeer(main: CashRecord): CashRecord? {
    if (main !in posted || main.shares.size != 2 || main.id != main.shares.first().id) return null
    val shares = main.shares
    if (shares.first().account == shares.last().account || shares.first().id == shares.last().id) return null
    for (share in shares) {
        val part = posted.singleOrNull { it.id == share.id } ?: return null
        if (part.attachment || part.linked || part.split || part.pair != null || part.shares != shares ||
            share.amount !in 1..999_999_999_999L || part.signed != -share.amount || part.account != share.account ||
            accounts.none { it.id == part.account } || versions[part.id].isNullOrBlank()) return null
    }
    return posted.single { it.id == shares.last().id }
}
