package id.lajur.mobile

// Disconnected lab protocol. One serial owner per view. The repository
// must scope storage to the installation, never to a transient screen.
// A null snapshot denotes unavailable evidence, never an empty journal.
fun interface PublicationGate {
    // Synchronous only. A denied operation must never invoke publish.
    fun runIfCurrent(publish: () -> Boolean): Boolean
}

interface CommandJournal {
    fun snapshot(): List<BookCommand>?
    // Atomically compare the complete ordered snapshot, commit, then verify.
    // Even a false result may mean the write landed. Never retry on its own.
    fun replace(expected: List<BookCommand>, next: List<BookCommand>): Boolean

    // A durable adapter checks at the final publication boundary after staging.
    // Simple in-memory stores can gate the whole synchronous replacement.
    fun replaceUnder(expected: List<BookCommand>, next: List<BookCommand>, gate: PublicationGate) =
        gate.runIfCurrent { replace(expected, next) }
}

data class BookCommand(
    val actor: String, val account: String, val id: String,
    val to: String? = null, val rupiah: Long? = null,
    val confirmed: Boolean = false, val pair: String? = null
) {
    fun touches(accountId: String) = account == accountId || to == accountId
}

internal class MemoryJournal : CommandJournal {
    private var rows = emptyList<BookCommand>()
    override fun snapshot() = rows.toList()
    override fun replace(expected: List<BookCommand>, next: List<BookCommand>): Boolean {
        if (rows != expected) return false
        rows = next.toList()
        return true
    }
}

// Tickets identify a particular authorized view, not credentials. Neither
// transport nor real identity is enabled. Android supplies its own encrypted command store.
class BookSync<T : Any>(private val journal: CommandJournal = MemoryJournal()) {
    class Scope internal constructor(val actor: String, val account: String, val writable: Boolean,
        destinations: Set<String>) {
        private val allowed = destinations.toSet()
        fun permits(to: String) = writable && to in allowed && to != account && to.isNotBlank()
    }
    class Read internal constructor(val scope: Scope, internal val before: List<BookCommand>)
    class Write internal constructor(val scope: Scope, val operation: BookCommand) {
        val command get() = operation.id
    }
    class Review internal constructor(val scope: Scope, val operation: BookCommand)
    data class Leg(val row: String, val account: String, val signedRupiah: Long, val pair: String)
    data class Receipt(val actor: String, val command: String, val legs: List<Leg>)

    private var active: Scope? = null
    private var reading: Read? = null
    private var writing: Write? = null
    private var reviewing: Review? = null
    private var cached: T? = null
    private var observed: List<BookCommand>? = null

    fun enter(actor: String, account: String, writable: Boolean, destinations: Set<String> = emptySet()): Scope {
        clear()
        require(actor.isNotBlank() && account.isNotBlank())
        return Scope(actor, account, writable, destinations).also { active = it }
    }

    fun invalidate(scope: Scope) {
        if (scope === active) clear()
    }

    private fun forgetRead() {
        reading = null
        cached = null
        observed = null
    }

    private fun clear() {
        // In-flight commands were reserved before handing out the ticket.
        active = null
        writing = null
        reviewing = null
        forgetRead()
    }

    // A live owner may see an append or a pending -> confirmed transition.
    // A shorter, reordered or rewritten log is not a fresh installation.
    private var witnessed = emptyList<BookCommand>()
    private fun rows(): List<BookCommand>? {
        val all = try { journal.snapshot()?.toList() } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            null
        } ?: return null
        if (all.size < witnessed.size) return null
        witnessed.forEachIndexed { index, prior ->
            val row = all[index]
            if (prior != row && (prior.confirmed || !row.confirmed ||
                row.copy(confirmed=false,pair=null) != prior)) return null
        }
        val ids = mutableSetOf<Pair<String,String>>()
        val pairs = mutableSetOf<Pair<String,String>>()
        val locked = mutableSetOf<Pair<String,String>>()
        for (op in all) {
            if (op.actor.isBlank() || op.account.isBlank() || op.id.isBlank() || !ids.add(op.actor to op.id)) return null
            if (op.to == null) {
                if (op.rupiah != null || op.pair != null) return null
            } else {
                if (op.to.isBlank() || op.account == op.to || (op.rupiah ?: 0L) !in 1L..999_999_999_999L) return null
                if (op.confirmed != (op.pair != null)) return null
                if (op.pair != null && (op.pair.isBlank() || !pairs.add(op.actor to op.pair))) return null
            }
            if (!op.confirmed) {
                if (!locked.add(op.actor to op.account)) return null
                if (op.to != null && !locked.add(op.actor to op.to)) return null
            }
        }
        witnessed = all
        return all
    }

    private fun persist(before: List<BookCommand>, next: List<BookCommand>, gate: PublicationGate?): Boolean {
        // A throwing writer can have committed. Observe even a failed
        // acknowledgement, but never hand out a transport ticket for it.
        val acknowledged = try {
            if (gate == null) journal.replace(before, next) else journal.replaceUnder(before, next, gate)
        } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            false
        }
        val after = rows()
        return acknowledged && after == next
    }

    fun visible(scope: Scope): T? {
        if (scope !== active) return null
        if (observed != null && rows() != observed) forgetRead()
        return cached
    }

    fun request(scope: Scope): Read? {
        if (scope !== active || writing != null || reviewing != null) return null
        val before = rows() ?: run { forgetRead(); return null }
        return Read(scope, before).also { reading = it }
    }

    fun receive(ticket: Read, actor: String, account: String, value: T?): Boolean {
        val scope = ticket.scope
        if (scope !== active) return false
        if (scope.actor != actor || scope.account != account || value == null) {
            clear()
            return false
        }
        if (ticket !== reading) return false
        val current = rows()
        if (current != ticket.before) { forgetRead(); return false }
        reading = null
        observed = current
        cached = value
        return true
    }

    fun needsReview(scope: Scope): Boolean {
        if (scope !== active) return false
        val all = rows() ?: return true
        return all.any { !it.confirmed && it.actor == scope.actor && it.touches(scope.account) }
    }

    fun submit(scope: Scope, command: String) =
        reserve(scope, BookCommand(scope.actor, scope.account, command))

    fun transfer(scope: Scope, command: String, to: String, rupiah: Long, gate: PublicationGate? = null): Write? {
        if (!scope.permits(to) || rupiah !in 1L..999_999_999_999L) return null
        return reserve(scope, BookCommand(scope.actor, scope.account, command, to, rupiah), gate)
    }

    private fun reserve(scope: Scope, op: BookCommand, gate: PublicationGate? = null): Write? {
        if (scope !== active || !scope.writable || op.id.isBlank() || writing != null ||
            reviewing != null || cached == null) return null
        val before = observed ?: return null
        if (before.any { it.actor == op.actor && (it.id == op.id ||
            (!it.confirmed && (it.touches(op.account) || (op.to != null && it.touches(op.to))))) }) return null
        forgetRead()
        val next = before + op
        if (!persist(before, next, gate) || active !== scope) return null
        return Write(scope, op).also { writing = it }
    }

    private fun confirm(op: BookCommand, pair: String?, gate: PublicationGate? = null): Boolean {
        val before = rows() ?: return false
        if (op !in before || op.confirmed || (pair != null && before.any { it.actor == op.actor && it.pair == pair })) return false
        val next = before.map { if (it == op) op.copy(confirmed = true, pair = pair) else it }
        return persist(before, next, gate)
    }

    fun finish(ticket: Write, acknowledged: Boolean) {
        if (writing !== ticket || active !== ticket.scope) return
        writing = null
        forgetRead()
        // A transport acknowledgement cannot prove a transfer posted both legs.
        if (acknowledged && ticket.operation.to == null) confirm(ticket.operation, null)
    }

    fun review(scope: Scope): Review? {
        if (active !== scope || writing != null || !scope.writable) return null
        // Starting a replacement lookup retires the previous proof even if
        // the journal becomes unreadable before a new ticket can be issued.
        reviewing = null
        val op = rows()?.singleOrNull { !it.confirmed && it.actor == scope.actor && it.account == scope.account } ?: return null
        if (!scope.permits(op.to ?: return null)) return null
        forgetRead()
        return Review(scope, op).also { reviewing = it }
    }

    // A trusted, freshly authorized lookup by command must return precisely
    // one reciprocal pair. Timeouts, missing evidence and denials cannot unlock.
    fun reconcile(ticket: Review, receipt: Receipt?, gate: PublicationGate? = null): Boolean {
        if (active !== ticket.scope || reviewing !== ticket) return false
        reviewing = null
        forgetRead()
        val op = ticket.operation
        if (receipt == null || receipt.actor != op.actor) { clear(); return false }
        if (receipt.command != op.id || receipt.legs.size != 2) return false
        val debit = receipt.legs.singleOrNull { it.account == op.account } ?: return false
        val credit = receipt.legs.singleOrNull { it.account == op.to } ?: return false
        if (debit.row.isBlank() || credit.row.isBlank() || debit.row == credit.row ||
            debit.pair.isBlank() || debit.pair != credit.pair ||
            debit.signedRupiah != -requireNotNull(op.rupiah) || credit.signedRupiah != op.rupiah) return false
        return confirm(op, debit.pair, gate) && active === ticket.scope
    }
}
