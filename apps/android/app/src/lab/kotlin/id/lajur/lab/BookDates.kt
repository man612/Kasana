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

// Indonesian dates are accepted alongside the ISO values used by saved reports.
internal fun reportDate(value:String):String {
    val text=value.trim()
    if('/' !in text)return text
    val parts=text.split('/')
    if(parts.size!=3 || parts[0].length>2 || parts[1].length>2 || parts[2].length!=4 || parts.any{it.isEmpty() || !it.all(Char::isDigit)})return text
    return parts[2]+"-"+parts[1].padStart(2,'0')+"-"+parts[0].padStart(2,'0')
}

internal data class BookFilter(
    val start: String = "", val end: String = "", val type: String = "", val method: String = "",
    val tag: String? = null, val category: String? = null
) {
    private val from = bookDay(reportDate(start))
    private val until = bookDay(reportDate(end))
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
    return flowFor(ReportSpan(today.withDayOfMonth(1), today), zone)
}

internal fun List<CashRecord>.byBookDay(zone: ZoneId) =
    sortedByDescending { it.time }.groupBy { it.time.atZone(zone).toLocalDate() }

// A relative choice rolls over with the book's local day. A reviewed range
// stays fixed until explicitly reset, even after the activity is recreated.
internal enum class FlowRange(val months: Long = 0) {
    Current(1), Three(3), Six(6), Twelve(12), Year, PreviousYear
}

internal data class FlowPeriod(val range: FlowRange = FlowRange.Current, val payday: Int = 1,
    val fixed: ReportWindow? = null) {
    init { require(payday in 1..28) }

    fun window(today: LocalDate): ReportWindow {
        fixed?.let { return it }
        val jan = today.withDayOfYear(1)
        return when (range) {
            FlowRange.Year -> ReportWindow(jan, jan.plusYears(1).minusDays(1), 12)
            FlowRange.PreviousYear -> ReportWindow(jan.minusYears(1), jan.minusDays(1), 12)
            else -> {
                val cycle = GeneralPrefs(payday = payday).cycle(today)
                ReportWindow(cycle.next.minusMonths(range.months), cycle.next.minusDays(1), range.months)
            }
        }
    }

    fun shift(forward: Boolean, today: LocalDate): FlowPeriod? {
        val current = window(today)
        if (forward && current.end >= today) return null
        val next = current.shift(forward, today) ?: return null
        return copy(fixed = next)
    }

    fun custom(start: String, end: String, today: LocalDate): FlowPeriod? {
        val a = bookDay(start) ?: return null
        val b = bookDay(end) ?: return null
        if (a > b || b > today) return null
        return copy(fixed = ReportSpan(a, b).window(payday))
    }
}

internal fun CashSnapshot.flowFor(span: ReportSpan, zone: ZoneId) =
    posted.filter { (span.account == null || it.account == span.account) &&
        it.time.atZone(zone).toLocalDate() in span.from..span.through }.postedFlow()
