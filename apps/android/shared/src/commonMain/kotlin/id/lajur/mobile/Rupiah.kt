package id.lajur.mobile

/** The synthetic cash contract is whole IDR; not a decimal codec for transport or investments. */
fun parseLabAmount(input: String): Long? {
    if (input.length !in 1..12 || input.any { it !in '0'..'9' }) return null
    return input.toLongOrNull()?.takeIf { it > 0 }
}

fun checkedSum(left: Long, right: Long): Long {
    if ((right > 0 && left > Long.MAX_VALUE - right) || (right < 0 && left < Long.MIN_VALUE - right)) {
        throw ArithmeticException("IDR overflow")
    }
    return left + right
}

fun rupiah(units: Long): String {
    val magnitude = units.toString().removePrefix("-")
    return (if (units < 0) "−Rp" else "Rp") + magnitude.reversed().chunked(3).joinToString(".").reversed()
}

/** Separate, explicitly temporary cross-platform editor trial, not a second ledger. */
internal data class Trial(val balance: Long = 1_250_000L, val input: String = "", val applied: Boolean = false) {
    val amount get() = parseLabAmount(input)
    fun edit(value: String) = copy(input = value, applied = false)
    fun applyExpense(): Trial {
        val amount = amount ?: return this
        return Trial(checkedSum(balance, -amount), applied = true)
    }
}
