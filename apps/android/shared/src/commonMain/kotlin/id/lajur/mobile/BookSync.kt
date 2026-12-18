package id.lajur.mobile

// Disconnected protocol model. One serial owner (including callbacks) per
// account view. Tickets are opaque capabilities, never authentication tokens.
// No credentials, disk queue, automatic resend or network transport here.
internal class BookSync<T : Any> {
    class Scope internal constructor(val actor: String, val account: String, val writable: Boolean)
    class Read internal constructor(val scope: Scope)
    class Write internal constructor(val scope: Scope, val command: String)

    private var active: Scope? = null
    private var reading: Read? = null
    private var writing: Write? = null
    private var cached: T? = null
    // Retain only synthetic operation IDs through switches. A lost response
    // cannot turn into a fresh operation when the same user signs in again.
    private data class Key(val actor: String, val account: String, val command: String)
    private val sent = mutableSetOf<Key>()
    private val uncertain = mutableSetOf<Pair<String, String>>()

    fun enter(actor: String, account: String, writable: Boolean): Scope {
        clear()
        require(actor.isNotBlank() && account.isNotBlank())
        return Scope(actor, account, writable).also { active = it }
    }

    fun invalidate(scope: Scope) {
        if (scope === active) clear()
    }

    private fun clear() {
        writing?.let { uncertain.add(it.scope.actor to it.scope.account) }
        active = null
        reading = null
        writing = null
        cached = null
    }

    fun visible(scope: Scope): T? = if (scope === active) cached else null

    fun request(scope: Scope): Read? {
        if (scope !== active || writing != null) return null
        return Read(scope).also { reading = it }
    }

    fun receive(ticket: Read, actor: String, account: String, value: T?): Boolean {
        val scope = ticket.scope
        if (scope !== active) return false
        // HTTP 200/null is a denial, including when a newer read is pending.
        if (scope.actor != actor || scope.account != account || value == null) {
            clear()
            return false
        }
        if (ticket !== reading) return false
        reading = null
        cached = value
        return true
    }

    fun needsReview(scope: Scope) = scope === active && (scope.actor to scope.account) in uncertain

    fun submit(scope: Scope, command: String): Write? {
        if (scope !== active || !scope.writable || command.isBlank() || writing != null ||
            cached == null || needsReview(scope)) return null
        if (!sent.add(Key(scope.actor, scope.account, command))) return null
        reading = null
        return Write(scope, command).also { writing = it }
    }

    // Acknowledgement invalidates prior reads. Only a new authorized read
    // can populate balances. A timeout requires separate reconciliation.
    fun finish(ticket: Write, acknowledged: Boolean) {
        if (writing !== ticket || active !== ticket.scope) return
        if (!acknowledged) uncertain.add(ticket.scope.actor to ticket.scope.account)
        writing = null
        cached = null
    }
}
