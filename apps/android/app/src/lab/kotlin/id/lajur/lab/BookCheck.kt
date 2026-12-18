package id.lajur.lab

import java.math.BigInteger

// Cross-check from the original postings with independent, unbounded arithmetic.
// No account names, identifiers, notes or amounts are sent to a logger or server.
internal data class BookCheck(val accounts: Int, val entries: Int, val transfers: Int, val splitEntries: Int)

internal fun Ledger.verifyBalances(): BookCheck {
    val totals = accounts.associate { it.id to it.opening.toBigInteger() }.toMutableMap()
    val ids = HashSet<String>()
    val owners = accounts.associateBy { it.id }
    val kinds = categories.associateBy { it.id }
    val legs = HashMap<String, Entry>()
    val paired = HashSet<String>()
    var splits = 0
    for (row in entries) {
        check(row.id.isNotBlank() && ids.add(row.id))
        check(owners[row.account.id] == row.account && kinds[row.category.id] == row.category)
        check(!row.isPlanned && row.signed != Long.MIN_VALUE)
        val value = row.signed.toBigInteger()
        val id = row.account.id
        totals[id] = totals.getValue(id) + value
        val transfer = row.transfer
        if (transfer != null) {
            check(transfer.isNotBlank() && transfer !in paired && !row.balanceAdjustment && row.signed != 0L)
            val first = legs.remove(transfer)
            if (first == null) legs[transfer] = row else {
                check(first.account.id != id && first.signed.toBigInteger() + value == BigInteger.ZERO)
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
    check(totals.values.fold(BigInteger.ZERO) { sum, value -> sum + value } == months.first().closing.toBigInteger())
    months.forEach { month ->
        check(month.spending.fold(BigInteger.ZERO) { sum, row -> sum + row.second.toBigInteger() } ==
            month.expense.toBigInteger())
    }
    return BookCheck(accounts.size, entries.size, paired.size, splits)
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
