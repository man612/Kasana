package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class MotionSequenceTest {
    @Test fun revealIsBoundedOrderedAndMonotone() {
        for (index in -2..200) {
            var previous = 0f
            for (step in 0..1000) {
                val progress = step / 1000f
                val present = Motion.reveal(progress, index)
                assertTrue(present in 0f..1f)
                assertTrue(present + .00001f >= previous)
                if (index > 0) assertTrue(present <= Motion.reveal(progress, index - 1) + .00001f)
                previous = present
            }
            assertEquals(0f, Motion.reveal(0f, index), 0f)
            assertEquals(1f, Motion.reveal(1f, index), .00001f)
        }
    }

    @Test fun lateLazyRowsShareBoundedStagger() {
        for (step in 0..100) {
            val p = step / 100f
            assertEquals(Motion.reveal(p, Motion.MaximumStagger), Motion.reveal(p, 572), 0f)
        }
    }
}
