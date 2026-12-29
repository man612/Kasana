package lajur.motion

import kotlin.test.*

class ReorderTest {
    @Test fun consecutiveMoves() {
        val base = Touch()
        val first = base.committedOrder()
        assertEquals(listOf(1,2,0), first)
        val next = Touch(grab=1,slot=0,order=first)
        assertEquals(listOf(2,1,0), next.committedOrder())
        assertEquals(listOf(1,2,0), next.order)
        assertEquals(listOf(0,1,2), base.order)
    }
}
