package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class MotionPacingTest {
    @Test fun travelIsVisibleBeyondTheFirstFrames() {
        for (duration in listOf(Motion.DestinationEnter, Motion.SheetEnter, Motion.PickerDuration)) {
            val early = Motion.EnterEase.transform(100f / duration)
            val mid = Motion.EnterEase.transform(240f / duration)
            assertTrue(early in 0.08f..0.45f)
            assertTrue(mid in 0.45f..0.90f)
            assertTrue(early < mid)
        }
        assertTrue(Motion.revealGeometry(120f / Motion.RevealDuration, 0) < .5f)
    }

    @Test fun sheetBecomesLegibleBeforeSettlingAndCanReverseEarly() {
        assertEquals(0f, Motion.sheetOpacity(0f), 0f)
        assertEquals(1f, Motion.sheetOpacity(.5f), 0f)
        assertEquals(0, Motion.exitTime(0f))
        assertEquals(Motion.SheetExit, Motion.exitTime(1f))
        assertTrue(Motion.exitTime(.25f) in 1 until Motion.SheetExit)
        for (frame in 0 until 100) {
            val a = frame / 100f
            val b = (frame + 1) / 100f
            assertTrue(Motion.sheetOpacity(a) <= Motion.sheetOpacity(b))
            assertTrue(Motion.exitTime(a) <= Motion.exitTime(b))
        }
    }
}
