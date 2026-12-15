package id.lajur.mobile

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNull

class RupiahTest {
    @Test fun portableTrial() {
        val before = Trial()
        assertEquals("Rp1.250.000", rupiah(before.balance))
        val after = before.edit("12500").applyExpense()
        assertEquals("Rp1.237.500", rupiah(after.balance))
        assertEquals(after, after.applyExpense())
        assertEquals("−Rp12.500", rupiah(Trial(0).edit("12500").applyExpense().balance))
    }

    @Test fun limitsAndOverflow() {
        assertEquals("−Rp9.223.372.036.854.775.808", rupiah(Long.MIN_VALUE))
        assertEquals(-1L, checkedSum(Long.MIN_VALUE, Long.MAX_VALUE))
        assertFailsWith<ArithmeticException> { checkedSum(Long.MAX_VALUE, 1L) }
        assertFailsWith<ArithmeticException> { checkedSum(Long.MIN_VALUE, -1L) }
        assertEquals(999999999999L, parseLabAmount("999999999999"))
    }

    @Test fun invalidIsNotZeroOrCleanedInput() {
        for (invalid in listOf("", "0", "-1", "1e3", "90.", "2,", "−5", " 123", "9999999999999")) {
            assertNull(parseLabAmount(invalid))
            val entered = Trial().edit(invalid)
            assertEquals(entered, entered.applyExpense())
        }
    }
}
