package id.lajur.lab

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal data class BookCalendar(val today: LocalDate, val zone: ZoneId)

internal fun bookDay(text: String): LocalDate? = try {
    LocalDate.parse(text.trim()).takeIf { it.year in 1..9999 }
} catch (_: java.time.DateTimeException) { null }

// A date-only plan represents a local day. Avoid UTC midnight shifting it
// into a different day. Reject calendar dates skipped by regional changes.
internal fun plannedTime(text: String, zone: ZoneId): Instant? {
    val date = bookDay(text) ?: return null
    return date.atTime(12, 0).atZone(zone).takeIf { it.toLocalDate() == date }?.toInstant()
}

internal data class BookFilter(
    val start: String = "", val end: String = "", val type: String = "", val method: String = "",
    val tag: String? = null, val category: String? = null
) {
    private val from = bookDay(start)
    private val until = bookDay(end)
    val valid = (start.isBlank() || from != null) && (end.isBlank() || until != null) &&
        (from == null || until == null || from <= until)

    fun accepts(row: CashRecord, zone: ZoneId): Boolean {
        if (!valid || (method.isNotEmpty() && method != row.payment) ||
            (category != null && category != row.category) || (tag != null && tag !in row.tags)) return false
        val date = row.time.atZone(zone).toLocalDate()
        if ((from != null && date < from) || (until != null && date > until)) return false
        return when (type) {
            "" -> true
            "in" -> row.signed > 0 && row.pair == null
            "out" -> row.signed < 0 && row.pair == null
            "pair" -> row.pair != null
            "split" -> row.split
            "refund" -> row.linked
            else -> false
        }
    }
}

internal data class PlanDay(val date: LocalDate, val closing: java.math.BigInteger, val entries: List<CashRecord>)

internal fun CashSnapshot.planDays(account: CashAccount, start: LocalDate, days: Int, zone: ZoneId): List<PlanDay> {
    require(days in 1..366 && account in accounts)
    val end = start.plusDays(days.toLong() - 1)
    var balance = account.balance.toBigInteger()
    return plans.filter { it.account == account.id && it.pair == null }
        .groupBy { it.time.atZone(zone).toLocalDate() }
        .filterKeys { it in start..end }.toSortedMap().map { (day, entries) ->
            for (entry in entries) balance += entry.signed.toBigInteger()
            PlanDay(day, balance, entries.sortedBy { it.time })
        }
}

// For a server projection with actual cash movements only. Refunds stay on
// their own settlement date. No allocation, FX, opening or plan is inferred.
internal data class PostedFlow(val incoming: java.math.BigInteger, val outgoing: java.math.BigInteger) {
    val net get() = incoming - outgoing
}

internal fun List<CashRecord>.postedFlow(): PostedFlow {
    var incoming = java.math.BigInteger.ZERO
    var outgoing = java.math.BigInteger.ZERO
    for (row in this) {
        if (row.pair != null) continue
        if (row.signed < 0) outgoing -= row.signed.toBigInteger()
        else incoming += row.signed.toBigInteger()
    }
    return PostedFlow(incoming, outgoing)
}

internal fun CashSnapshot.monthToDate(today: LocalDate, zone: ZoneId): PostedFlow {
    val first = today.withDayOfMonth(1)
    return posted.filter { it.time.atZone(zone).toLocalDate() in first..today }.postedFlow()
}

internal fun List<CashRecord>.byBookDay(zone: ZoneId) =
    sortedByDescending { it.time }.groupBy { it.time.atZone(zone).toLocalDate() }
