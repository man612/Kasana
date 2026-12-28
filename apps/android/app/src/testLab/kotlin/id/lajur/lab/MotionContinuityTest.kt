package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class MotionContinuityTest {
    @Test fun arrivalFallsAndReboundsWithDecreasingEnergy() {
        assertEquals(0f,landing(-.2f),0f)
        assertEquals(1f,landing(1.2f),.0001f)
        assertTrue(landing(.20f)<landing(.40f))
        assertTrue(landing(.745f)<landing(.935f))
        for(i in 0..1000) assertTrue(landing(i/1000f) in 0f..1.00001f)
    }

    @Test fun magneticHeadersPreserveTouchFloorDuringScroll() {
        for (peek in listOf(48f,64f,85f,116f)) for (step in -100..1200) {
            val positions = (0..8).map { slot ->
                slot*peek + magneticTravel(8-slot,step/100f,peek,48f)
            }
            assertEquals(8*peek,positions.last(),.001f)
            if (step >= 100) assertEquals(6*(peek-48f),positions.first(),.001f)
            if (step <= 0) assertEquals(0f,positions.first(),.001f)
            positions.zipWithNext().forEach { (a,b) -> assertTrue(b-a>=47.999f) }
        }
    }

    @Test fun elasticPillReturnsToExactRestAndReverses() {
        for (i in 0..10) assertEquals(0f,Motion.indicatorStretch(i.toFloat()),0f)
        for (i in 0..300) {
            val t=i/100f
            assertEquals(Motion.indicatorStretch(t),Motion.indicatorStretch(3f-t),.0001f)
            assertTrue(Motion.indicatorStretch(t) in 0f..1.00001f)
        }
    }
}
