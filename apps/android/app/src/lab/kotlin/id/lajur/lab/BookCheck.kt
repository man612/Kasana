package id.lajur.lab

import java.math.BigInteger
import java.time.LocalDate
import java.time.YearMonth

// Cross-check from the original postings with independent, unbounded arithmetic.
// No account names, identifiers, notes or amounts are sent to a logger or server.
internal data class BookCheck(val accounts: Int, val entries: Int, val transfers: Int, val splitEntries: Int, val days: Int)

internal fun Ledger.verifyBalances(): BookCheck {
    val totals = accounts.associate { it.id to it.opening.toBigInteger() }.toMutableMap()
    val ids = HashSet<String>()
    val owners = accounts.associateBy { it.id }
    val kinds = categories.associateBy { it.id }
    val legs = HashMap<String, Entry>()
    val paired = HashSet<String>()
    check(owners.size == accounts.size && kinds.size == categories.size)
    val floor = YearMonth.from(asOf).minusMonths(11).atDay(1)
    val changes = HashMap<LocalDate, BigInteger>()
    val inflows = HashMap<YearMonth, BigInteger>()
    val outflows = HashMap<YearMonth, BigInteger>()
    fun record(date: LocalDate, value: BigInteger) {
        if (date >= floor) changes[date] = (changes[date] ?: BigInteger.ZERO) + value
    }
    for (account in accounts) account.openingDate?.let { date ->
        check(date <= asOf)
        record(date, account.opening.toBigInteger())
    }
    var splits = 0
    for (row in entries) {
        check(row.id.isNotBlank() && ids.add(row.id))
        check(owners[row.account.id] == row.account && kinds[row.category.id] == row.category)
        check(!row.isPlanned && row.date <= asOf && row.signed != Long.MIN_VALUE)
        val value = row.signed.toBigInteger()
        record(row.date, value)
        if (row.isCashFlow && row.date >= floor) {
            val month = YearMonth.from(row.date)
            val amount = refundIndex.net(row).signed.toBigInteger()
            val flow = if (amount.signum() < 0) outflows else inflows
            flow[month] = (flow[month] ?: BigInteger.ZERO) + amount.abs()
        }
        val id = row.account.id
        totals[id] = totals.getValue(id) + value
        val transfer = row.transfer
        if (transfer != null) {
            check(transfer.isNotBlank() && transfer !in paired && !row.balanceAdjustment && row.signed != 0L)
            val first = legs.remove(transfer)
            if (first == null) legs[transfer] = row else {
                check(first.account.id != id && first.date == row.date && first.signed.toBigInteger() + value == BigInteger.ZERO)
                paired.add(transfer)
            }
        }
        if (row.splits.isNotEmpty()) {
            splits++
            check(row.isCashFlow)
            val allocated = row.splits.fold(BigInteger.ZERO) { sum, part ->
                check(kinds[part.category.id] == part.category && part.amount > 0)
                sum + part.amount.toBigInteger()
            }
            check(allocated <= value.abs())
            val parts = row.categoryAllocations()
            check(parts.fold(BigInteger.ZERO) { sum, part -> sum + part.second.toBigInteger() } == value)
        }
    }
    check(legs.isEmpty() && totals.size == accounts.size)
    accounts.forEach { check(totals.getValue(it.id) == balances.getValue(it).toBigInteger()) }
    // Work backwards from the account totals. The chart is built forwards
    // from day buckets, so a bad intermediate point cannot hide in the close.
    var running = totals.values.fold(BigInteger.ZERO) { sum, value -> sum + value }
    var date = asOf
    var days = 0
    months.forEach { month ->
        check(month.month == YearMonth.from(date))
        check(month.income.toBigInteger() == (inflows[month.month] ?: BigInteger.ZERO))
        check(month.expense.toBigInteger() == (outflows[month.month] ?: BigInteger.ZERO))
        for (point in month.points.asReversed()) {
            check(point.date == date && point.value.toBigInteger() == running)
            running -= changes[date] ?: BigInteger.ZERO
            date = date.minusDays(1)
            days++
        }
        check(month.opening.toBigInteger() == running)
        check(month.spending.fold(BigInteger.ZERO) { sum, row -> sum + row.second.toBigInteger() } ==
            month.expense.toBigInteger())
    }
    check(date == floor.minusDays(1))
    return BookCheck(accounts.size, entries.size, paired.size, splits, days)
}

internal data class PlanTotals(val income: BigInteger, val expense: BigInteger) {
    val net get() = income - expense
}

internal fun List<Entry>.planTotals(): PlanTotals {
    var income = BigInteger.ZERO
    var expense = BigInteger.ZERO
    for (row in this) {
        if (!row.isCashFlow) continue
        if (row.signed > 0) income += row.signed.toBigInteger() else expense -= row.signed.toBigInteger()
    }
    return PlanTotals(income, expense)
}
