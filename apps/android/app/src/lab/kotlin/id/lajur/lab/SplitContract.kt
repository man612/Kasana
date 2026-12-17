package id.lajur.lab

import id.lajur.mobile.checkedSum
import id.lajur.mobile.parseLabAmount

// Whole-IDR projection of backend validate-splits.ts. The unsplit remainder
// remains on the primary category; individual split category amounts never
// create additional ledger entries, change the account balance, or double-count.
internal data class SplitDraft(val key: String = java.util.UUID.randomUUID().toString(),
    val category: Category? = null, val digits: String = "", val note: String = "") {
    val amount get() = parseLabAmount(digits)
}
@kotlinx.serialization.Serializable
internal data class SplitAllocation(val category: Category, val amount: Long, val note: String = "")

internal fun Draft.validSplits(categories: List<Category>): Boolean {
    if (splits.isEmpty()) return true
    if (kind == Kind.Transfer || splits.size > 10) return false
    if (splits.any { it.category == null || it.category !in categories || it.category.protected ||
        it.amount == null || it.note.length > 100 }) return false
    if (splits.map { it.category?.id }.distinct().size != splits.size) return false
    val cap = amount ?: return false
    return runCatching { splits.fold(0L) { sum, row -> checkedSum(sum, requireNotNull(row.amount)) } <= cap }.getOrDefault(false)
}

internal fun Entry.categoryAllocations(): List<Pair<Category, Long>> {
    if (splits.isEmpty()) return listOf(category to signed)
    val direction = if (signed < 0) -1 else 1
    val assigned = splits.fold(0L) { sum, row -> checkedSum(sum, row.amount) }
    val remainder = kotlin.math.abs(signed) - assigned
    check(remainder >= 0)
    return (if (remainder > 0) listOf(category to remainder * direction) else emptyList()) +
        splits.map { it.category to it.amount * direction }
}
