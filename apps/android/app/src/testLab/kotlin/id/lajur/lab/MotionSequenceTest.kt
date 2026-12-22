package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class MotionSequenceTest {
    @Test fun componentPhasesOverlapBoundAndSettle() {
        for (slot in 0..20) {
            assertEquals(0f, componentPhase(0f, slot), 0f)
            assertEquals(1f, componentPhase(1f, slot), 0f)
            for (step in 0..99) {
                val t = step / 100f
                assertTrue(componentPhase(t,slot) <= componentPhase(t+.01f,slot))
                assertTrue(componentPhase(t,slot) >= componentPhase(t,slot+1))
            }
        }
        assertTrue(componentPhase(.2f, 2) > componentPhase(.2f, 4))
        assertEquals(componentPhase(.6f,12), componentPhase(.6f,500),0f)
    }

    @Test fun opticalCaptureIsExplicitAndOpaqueAlwaysWins() {
        assertFalse(workspaceOpticsEnabled(false, false))
        assertFalse(workspaceOpticsEnabled(false, true))
        assertFalse(workspaceOpticsEnabled(true, true))
        assertTrue(workspaceOpticsEnabled(true, false))
    }

    @Test fun workspaceGesturePreviewIsBoundedAndDoesNotClaimEdgeOrVerticalInput() {
        assertNull(Tab.Dashboard.swipePreviewOffset(390f, 20f, -150f, 0f))
        assertNull(Tab.Dashboard.swipePreviewOffset(390f, 150f, 150f, 0f))
        assertNull(Tab.Dashboard.swipePreviewOffset(390f, 150f, -80f, 80f))
        assertNull(Tab.Dashboard.swipePreviewOffset(390f, 150f, -5f, 0f))
        assertEquals(-36f, Tab.Dashboard.swipePreviewOffset(390f, 150f, -100f, 0f)!!, .001f)
        assertEquals(-78f, Tab.Dashboard.swipePreviewOffset(390f, 150f, -500f, 0f)!!, .001f)
    }

    @Test fun quickReleaseRetainsFeedbackButCancelledScrollNeverAddsLight() {
        assertEquals(.52f, Motion.releaseFrom(0f, false), 0f)
        for (step in 0..100) {
            val p = step/100f
            assertEquals(p, Motion.releaseFrom(p, true), 0f)
            assertTrue(Motion.releaseFrom(p, false) in p..1f)
        }
    }

    @Test fun controlsSettleBeforePanelsAndCharts() {
        val times = listOf(Motion.PressDuration, Motion.ReleaseDuration, Motion.ChoiceDuration,
            Motion.ExpansionDuration, Motion.DestinationEnter, Motion.SheetEnter, Motion.ChartDuration)
        assertTrue(times.zipWithNext().all { (a,b) -> a < b })
        assertTrue(Motion.SheetExit < Motion.SheetEnter)
        assertTrue(Motion.DestinationExit < Motion.DestinationEnter)
        for (ease in listOf(Motion.EnterEase, Motion.ExitEase)) {
            val values = (0..100).map { ease.transform(it / 100f) }
            assertTrue(values.zipWithNext().all { (a,b) -> a <= b })
            assertEquals(0f, values.first(), 0f)
            assertEquals(1f, values.last(), 0f)
        }
    }

    @Test fun u0PressAndReleaseKeepTheirIntendedMotionFamilies() {
        assertTrue(Motion.pressSpec(true, false) is androidx.compose.animation.core.TweenSpec<*>)
        assertTrue(Motion.pressSpec(false, false) is androidx.compose.animation.core.SpringSpec<*>)
        assertTrue(Motion.pressSpec(true, true) is androidx.compose.animation.core.SnapSpec<*>)
        assertTrue(Motion.pressSpec(false, true) is androidx.compose.animation.core.SnapSpec<*>)
    }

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
    @Test fun deckGestureCommitsOnlyAfterDistanceOrVelocityThreshold() {
        assertNull(deckSwipeIndex(0,3,19f,2000f))
        assertNull(deckSwipeIndex(0,3,40f,300f))
        assertNull(deckSwipeIndex(0,1,-120f,-2000f))
        assertNull(deckSwipeIndex(3,3,100f,1000f))
        assertNull(deckSwipeIndex(0,3,Float.NaN,0f))
        assertEquals(1,deckSwipeIndex(0,3,-75f,0f))
        assertEquals(2,deckSwipeIndex(0,3,72f,0f))
        assertEquals(0,deckSwipeIndex(2,3,-28f,-1200f))
    }

    @Test fun sheetVelocityDoesNotDismissOnIncidentalOrUpwardTravel() {
        assertFalse(sheetShouldDismiss(23f,2000f))
        assertFalse(sheetShouldDismiss(40f,-1800f))
        assertFalse(sheetShouldDismiss(95f,-900f))
        assertFalse(sheetShouldDismiss(40f,899f))
        assertFalse(sheetShouldDismiss(Float.NaN,1200f))
        assertTrue(sheetShouldDismiss(64f,0f))
        assertTrue(sheetShouldDismiss(24f,900f))
    }

    @Test fun scrubbingIsContinuousAndClampedAcrossWidths() {
        for (width in listOf(190f, 238f, 290f, 360f)) {
            assertEquals(0f, dockScrubProgress(width, -100f), 0f)
            assertEquals(3f, dockScrubProgress(width, width + 100f), 0f)
            var previous = 0f
            for (step in 0..1000) {
                val progress = dockScrubProgress(width, width * step / 1000f)
                assertTrue(progress in 0f..3f && progress + .00001f >= previous)
                previous = progress
            }
            for (index in 0..3) {
                val g = DockGeometry(width, index.toFloat())
                assertEquals(index.toFloat(), dockScrubProgress(width, g.highlightLeft + g.highlightWidth / 2f), .001f)
            }
        }
    }
}
