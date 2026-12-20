package id.lajur.lab

import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.UUID

/**
 * Optional crash marker for a single account. Only the random command UUID is
 * written. Never persist an amount, note, draft, URL, cookie or identity.
 * A marker is created before a POST and never authorizes a replay.
 */
internal class TransferRecovery(private val directory: File) {
    private fun file(source: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(source.toByteArray())
        return File(directory, "pending-" + hash.joinToString("") { "%02x".format(it) })
    }

    fun find(source: String): String? {
        val marker = file(source)
        if (!marker.exists()) return null
        check(marker.length() == 36L)
        return marker.readText().also { check(UUID.fromString(it).toString() == it) }
    }

    fun reserve(order: TransferOrder) = reserveKey(order.from.id, order.key)

    fun reserveKey(source: String, key: String) = synchronized(lock) {
        require(UUID.fromString(key).toString() == key)
        check(directory.isDirectory || directory.mkdirs())
        val marker = file(source)
        if (marker.exists()) throw BookRequestFailure(ServerProblem.Conflict)
        val temp = File.createTempFile("receipt", ".tmp", directory)
        try {
            FileOutputStream(temp).use {
                it.write(key.toByteArray())
                it.fd.sync()
            }
            check(temp.renameTo(marker))
        } finally { temp.delete() }
    }

    fun clear(source: String, key: String) = synchronized(lock) {
        if (find(source) == key) check(file(source).delete())
    }

    // An inaccessible source from another book is never queried. The server
    // scopes receipt lookup to the authenticated actor.
    fun reconcile(channel: CashCommandChannel, snapshot: CashSnapshot, server: ServerCash? = null): Set<String> {
        val unresolved = mutableSetOf<String>()
        for (source in snapshot.accounts) {
            try {
                val key = find(source.id) ?: continue
                val receipt = channel.command(key, null)
                val proof = server?.transferEvidence(snapshot, receipt, key, source.id) ?: snapshot
                val debit = verifyPostedTransfer(receipt, key, proof)
                check(debit.account == source.id)
                clear(source.id, key)
            } catch (failure: Exception) {
                if (failure is BookRequestFailure && failure.problem == ServerProblem.Expired) throw failure
                if (failure is java.util.concurrent.CancellationException) throw failure
                unresolved.add(source.id)
            }
        }
        return unresolved
    }

    private companion object { val lock = Any() }
}

internal fun verifyPostedTransfer(response: String, key: String, snapshot: CashSnapshot): CashRecord {
    val receipt = JSONObject(response).getJSONObject("response")
    check(receipt.getString("command") == key)
    val legs = receipt.getJSONArray("legs")
    check(legs.length() == 2)
    val actual = List(2) { index ->
        val leg = legs.getJSONObject(index)
        val row = snapshot.posted.single { it.id == leg.getString("row") }
        check(row.account == leg.getString("account") && row.pair != null && row.pair == leg.getString("pair"))
        // A cached leg is insufficient if an account left this actor's scope,
        // or the same record is now also shown in trash or in a plan.
        check(snapshot.accounts.count { it.id == row.account } == 1)
        check(snapshot.trash.none { it.id == row.id } && snapshot.plans.none { it.id == row.id })
        check(row.signed == leg.exactRupiah("signedRupiah"))
        row
    }
    check(actual.first().signed < 0 && snapshot.counterpart(actual.first()) == actual.last())
    return actual.first()
}
