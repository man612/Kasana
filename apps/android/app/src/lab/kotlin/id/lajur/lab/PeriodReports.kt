package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.time.LocalDate

internal enum class PivotAxis { Category, Account, Payee, Payment }
internal data class PivotLine(val key: String?, val income: Long, val expense: Long, val count: Int) {
    val net get() = checkedSum(income, -expense)
}
private class Bucket {
    var income = 0L
    var expense = 0L
    var count = 0
    fun add(value: Long) {
        if (value == 0L) return
        if (value < 0) expense = checkedSum(expense, Math.negateExact(value))
        else income = checkedSum(income, value)
        count++
    }
}

internal fun Ledger.pivot(month: MonthView, axis: PivotAxis,
    collect: ((String?, Entry, Long) -> Unit)? = null): List<PivotLine> {
    val buckets = mutableMapOf<String?, Bucket>()
    fun add(key: String?, raw: Entry, amount: Long) {
        if (amount == 0L) return
        buckets.getOrPut(key) { Bucket() }.add(amount)
        collect?.invoke(key,raw,amount)
    }
    for (raw in month.entries) {
        if (!raw.isCashFlow) continue
        val e = refundIndex.net(raw)
        when (axis) {
            PivotAxis.Category -> e.categoryAllocations().groupBy { it.first.id }.forEach { (id, parts) ->
                add(id, raw, parts.fold(0L) { sum, part -> checkedSum(sum,part.second) })
            }
            PivotAxis.Account -> add(e.account.id,raw,e.signed)
            PivotAxis.Payee -> add(e.payeeId,raw,e.signed)
            PivotAxis.Payment -> add(e.payment,raw,e.signed)
        }
    }
    return buckets.map { (id,b) -> PivotLine(id,b.income,b.expense,b.count) }
        .sortedWith(compareByDescending<PivotLine> { it.expense }.thenByDescending { it.income }.thenBy { it.key })
}

internal fun Ledger.accountValuesAt(day: LocalDate): Map<Account,Long> {
    require(day <= asOf)
    val values = accounts.filter { it.openingDate == null || it.openingDate <= day }
        .associate { it.id to it.opening }.toMutableMap()
    for (e in entries) if (e.date <= day && e.account.id in values)
        values[e.account.id] = checkedSum(values.getValue(e.account.id),e.signed)
    return accounts.filter { it.id in values }.associateWith { values.getValue(it.id) }
}

internal data class BalanceChanges(val openings: Long, val adjustments: Long, val transfers: Long, val timing: Long)
internal fun Ledger.balanceChanges(view: MonthView): BalanceChanges {
    val openings = accounts.filter { it.openingDate?.let { date -> date >= view.month.atDay(1) && date <= view.points.last().date } == true }
        .fold(0L) { sum,a -> checkedSum(sum,a.opening) }
    fun sum(predicate: (Entry)->Boolean) = view.entries.filter(predicate).fold(0L) { n,e -> checkedSum(n,e.signed) }
    val gross = sum { it.isCashFlow }
    return BalanceChanges(openings, sum { it.balanceAdjustment }, sum { !it.balanceAdjustment && it.isTransfer },
        Math.subtractExact(gross,view.income-view.expense))
}

internal data class PeriodFlow(val income:Long, val expense:Long)
internal fun Ledger.periodFlow(view: MonthView, days: Int): PeriodFlow {
    val bucket=Bucket()
    for (row in view.entries) if (row.isCashFlow && row.date.dayOfMonth<=days) bucket.add(refundIndex.net(row).signed)
    return PeriodFlow(bucket.income,bucket.expense)
}

// Projection is anchored to the book's observation date. Posted amounts
// already participate in closing. Scheduled rows in later months do not.
internal data class MonthProjection(val count: Int, val closing: Long?)
internal fun Ledger.monthEndProjection(view: MonthView): MonthProjection? {
    if (view.month != java.time.YearMonth.from(asOf)) return null
    val end=view.month.atEndOfMonth()
    val pending=planned.filter { it.date > asOf && it.date <= end }
    if (pending.isEmpty()) return null
    val exact=pending.fold(java.math.BigInteger.valueOf(view.closing)) { total,row ->
        total.add(java.math.BigInteger.valueOf(row.signed))
    }
    return MonthProjection(pending.size,if(exact.bitLength()<=63) exact.toLong() else null)
}

// Compare the same observed days, including categories present on only one
// side. Attribute a split or refund exactly as in the expense-only journal.
internal data class SpendingChange(val category:Category,val current:Long,val previous:Long){
    val delta get()=current-previous
}
internal data class SpendingComparison(val now:ReportSpan,val before:ReportSpan,val rows:List<SpendingChange>){
    fun criteria(category:Category,current:Boolean)=(if(current)now else before).filter()
        .copy(kind=Kind.Expense,categoryId=category.id)
}
internal fun Ledger.compareSpending(view:MonthView):SpendingComparison?{
    val prior=months.firstOrNull{it.month==view.month.minusMonths(1)} ?:return null
    val n=minOf(view.points.size,prior.points.size)
    fun span(v:MonthView)=ReportSpan(v.month.atDay(1),v.month.atDay(n))
    fun totals(v:MonthView):Map<Category,Long>{
        if(v.points.size==n)return v.spending.toMap()
        val sums=linkedMapOf<Category,Long>()
        for(raw in v.entries){
            if(raw.date.dayOfMonth>n || !raw.isCashFlow) continue
            val row=refundIndex.net(raw)
            if(row.signed>=0)continue
            for((c,value) in row.categoryAllocations())
                sums[c]=checkedSum(sums[c]?:0L,Math.negateExact(value))
        }
        return sums
    }
    val now=totals(view)
    val before=totals(prior)
    val rows=(now.keys+before.keys).map{SpendingChange(it,now[it]?:0L,before[it]?:0L)}
        .sortedByDescending{kotlin.math.abs(it.delta)}
    return SpendingComparison(span(view),span(prior),rows)
}
