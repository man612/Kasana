package id.lajur.lab

import id.lajur.mobile.checkedSum
import id.lajur.mobile.parseLabAmount
import java.time.LocalDate
import java.time.YearMonth
import java.time.OffsetDateTime
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

// Lab only: positive, whole IDR API units. No conversion of DB cents or production writes.
internal data class Account(val id: String, val name: String, val color: String, val initials: String, val opening: Long)
internal data class Category(val id: String, val name: String, val color: String, val icon: String)
internal data class Bill(val name: String, val due: LocalDate, val amount: Long)
internal data class Entry(
    val id: String, val date: LocalDate, val account: Account, val category: Category,
    val note: String, val signed: Long, val payment: String, val transfer: String?
)
internal enum class Kind { Expense, Income, Transfer }
internal data class Draft(
    val key: String, val kind: Kind = Kind.Expense, val digits: String = "", val note: String = "",
    val from: Account, val to: Account? = null, val category: Category, val payment: String = "bankTransfer"
) {
    val amount get() = parseLabAmount(digits)
    val valid get() = amount != null && (kind != Kind.Transfer || (to != null && to != from))
}
private fun List<Entry>.signedSum(initial: Long = 0L) = fold(initial) { value, entry -> checkedSum(value, entry.signed) }

internal data class DayPoint(val date: LocalDate, val value: Long)
internal data class MonthView(
    val month: YearMonth, val opening: Long, val points: List<DayPoint>, val entries: List<Entry>
) {
    private val flows = entries.filter { it.transfer == null }
    val income = flows.filter { it.signed > 0 }.signedSum()
    val expense = -flows.filter { it.signed < 0 }.signedSum()
    val spending = flows.filter { it.signed < 0 }.groupBy { it.category }
        .map { (category, group) -> category to -group.signedSum() }.sortedByDescending { it.second }
    val closing get() = points.last().value
}
internal data class Ledger(
    val asOf: LocalDate, val accounts: List<Account>, val categories: List<Category>,
    val entries: List<Entry>, val planned: List<Entry>, val bills: List<Bill>
) {
    val journal = JournalIndex(entries)
    val balances = accounts.associateWith { account ->
        entries.filter { it.account == account }.signedSum(account.opening)
    }
    val months = entries.map { YearMonth.from(it.date) }.distinct().sortedDescending().map { month ->
        val start = month.atDay(1)
        val rows = entries.filter { YearMonth.from(it.date) == month }
        val initial = accounts.fold(0L) { value, account -> checkedSum(value, account.opening) }
        val opening = entries.filter { it.date < start }.signedSum(initial)
        val daily = rows.groupBy { it.date }
        var value = opening
        val points = (1..minOf(asOf, month.atEndOfMonth()).dayOfMonth).map { d ->
            val day = month.atDay(d)
            value = daily[day].orEmpty().signedSum(value)
            DayPoint(day, value)
        }
        MonthView(month, opening, points, rows)
    }
    fun begin() = Draft(java.util.UUID.randomUUID().toString(), from = accounts.first(), category = categories[2])

    // Both transfer legs are published together, or neither. A replay of the same draft is a no-op.
    fun simulate(draft: Draft): Ledger {
        require(draft.valid && draft.from in accounts && draft.category in categories)
        require(draft.payment in payments && draft.note.length <= 160)
        if (entries.any { it.id == draft.key }) return this
        val value = requireNotNull(draft.amount)
        val pair = draft.kind == Kind.Transfer
        val category = if (pair) categories.single { it.icon == "arrow-swap-20-filled" } else draft.category
        val primary = Entry(draft.key, asOf, draft.from, category, draft.note.trim(),
            if (draft.kind == Kind.Income) value else -value, draft.payment, draft.key.takeIf { pair })
        val next = if (pair) {
            val target = requireNotNull(draft.to)
            require(target in accounts)
            listOf(primary, primary.copy(id = draft.key + ":in", account = target, signed = value))
        } else listOf(primary)
        return copy(entries = next + entries)
    }
}

internal val payments = listOf("bankTransfer", "qris", "cash")
private fun <T> JSONArray.read(map: (JSONObject) -> T) = List(length()) { map(getJSONObject(it)) }
private val zone = ZoneId.of("Asia/Jakarta")
private fun date(value: String) = OffsetDateTime.parse(value).atZoneSameInstant(zone).toLocalDate()

internal fun parseLedger(text: String): Ledger {
    val json = JSONObject(text)
    val accountRows = json.getJSONArray("accounts")
    val accounts = accountRows.read {
        Account(it.getString("id"), it.getString("name"), it.getString("logoColor"),
            it.getString("logoInitials"), it.getLong("initialBalance"))
    }.associateBy { it.id }
    val categories = json.getJSONArray("categories").read {
        Category(it.getString("id"), it.getString("name"), it.getString("color"), it.getString("icon"))
    }.associateBy { it.id }
    fun rows(key: String) = json.getJSONArray(key).read {
        val amount = it.getLong("amount")
        require(amount > 0)
        val signed = when (it.getString("transactionType")) {
            "income" -> amount
            "expense" -> -amount
            else -> error("Unknown direction")
        }
        Entry(it.getString("id"), date(it.getString("time")), accounts.getValue(it.getString("accountId")),
            categories.getValue(it.getString("categoryId")), it.getString("note"), signed,
            it.getString("paymentType"), if (it.isNull("transferId")) null else it.getString("transferId"))
    }
    val bills = json.getJSONArray("subscriptions").read {
        Bill(it.getString("name"), LocalDate.parse(it.getString("dueDate")), it.getLong("expectedAmount"))
    }.sortedBy { it.due }
    val ledger = Ledger(date(json.getString("asOf")), accounts.values.toList(), categories.values.toList(),
        rows("transactions"), rows("planned"), bills)
    require(ledger.accounts.size == 6 && ledger.entries.size == 572 && ledger.entries.distinctBy { it.id }.size == 572)
    require(ledger.entries.all { it.date <= ledger.asOf } && ledger.planned.all { it.date > ledger.asOf })
    ledger.entries.filter { it.transfer != null }.groupBy { it.transfer }.values.forEach { legs ->
        require(legs.size == 2 && legs[0].account != legs[1].account && legs.signedSum() == 0L)
    }
    accountRows.read { require(ledger.balances.getValue(accounts.getValue(it.getString("id"))) == it.getLong("currentBalance")) }
    return ledger
}


// Built with the new immutable ledger on its existing worker. Blank/default journal
// reuses groups; searching no longer builds a temporary list for each transaction.
internal class JournalIndex(private val entries: List<Entry>) {
    private val defaultGroups = entries.groupBy { it.date }

    fun groups(filter: String): Map<LocalDate, List<Entry>> {
        val term = filter.trim()
        if (term.isEmpty()) return defaultGroups
        return entries.asSequence().filter {
            it.note.contains(term, true) || it.account.name.contains(term, true) || it.category.name.contains(term, true)
        }.groupBy { it.date }
    }
}
