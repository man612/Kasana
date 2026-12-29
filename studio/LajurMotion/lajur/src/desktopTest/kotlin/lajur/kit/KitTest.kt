package lajur.kit

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.*
import kotlin.test.*

class KitTest {
    @Test fun extremeNumbers() {
        assertEquals("-9.223.372.036.854.775.808", groupedNumber(Long.MIN_VALUE))
        assertEquals("0", groupedNumber(0))
        assertEquals("1,000,000", groupedNumber(1000000, ','))
        assertEquals("999.000", groupedNumber(999000))
    }

    @Test fun momentum() {
        assertEquals(.5f, magnetTarget(.37f, 1f, 4))
        assertEquals(.25f, magnetTarget(.37f, -1f, 4))
        assertEquals(0f, magnetTarget(.04f, -100f, 8))
        assertEquals(1f, magnetTarget(.99f, 100f, 8))
        assertEquals(.25f, magnetTarget(.37f, 2f, 4, 0))
        assertFailsWith<IllegalArgumentException> { magnetTarget(Float.NaN, 0f, 5) }
    }

    @Test fun everyAnchor() {
        for (n in 1..100) for (i in 0..n) {
            val x = i.toFloat() / n
            assertEquals(x, magnetTarget(x, 0f, n))
        }
    }

    @Test fun springReversalKeepsVelocity() {
        fun flight(x: Float, v: Float, end: Float) = TargetBasedAnimation(
            LajurSpec.Default.settle<Float>(), Float.VectorConverter, x, end, AnimationVector1D(v)
        )
        val a = flight(0f, 0f, 1f)
        val t = 40_000_000L
        val x = a.getValueFromNanos(t)
        val v = a.getVelocityVectorFromNanos(t).value
        val b = flight(x, v, 0f)
        assertTrue(v > 0)
        assertEquals(x, b.getValueFromNanos(0))
        assertEquals(v, b.getVelocityVectorFromNanos(0).value, .001f)
        assertEquals(0f, b.getValueFromNanos(b.durationNanos))
    }

    @Test fun speedAndReduced() {
        assertEquals(190, LajurSpec(tempo = 2f).ms(Tempo.Morph))
        assertEquals(760, LajurSpec(tempo = .5f).ms(Tempo.Morph))
        for (t in Tempo.entries) assertEquals(0, LajurSpec(reduced = true).ms(t))
        assertFailsWith<IllegalArgumentException> { LajurSpec(damping = Float.NaN) }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun maskDisposesMovingDigits() {
        var amount by mutableLongStateOf(999000L)
        var hidden by mutableStateOf(false)
        val scene = ImageComposeScene(360, 80, Density(1f)) {
            LajurNumber(amount, TextStyle(color = Color.White, fontSize = 28.sp),
                Modifier.fillMaxSize().background(Color.Black), prefix = "Rp", hidden = hidden)
        }
        var time = 0L
        fun frame(): Int {
            Snapshot.sendApplyNotifications()
            time += 16_000_000L
            scene.render(time)
            return scene.render(time + 1L).encodeToData()!!.bytes.contentHashCode()
        }
        try {
            val initial = frame()
            amount = 1000000
            repeat(4) { frame() }
            hidden = true
            val masked = frame()
            assertNotEquals(initial, masked)
            amount = Long.MIN_VALUE
            repeat(24) { assertEquals(masked, frame()) }
            hidden = false
            assertNotEquals(masked, frame())
        } finally { scene.close() }
    }

    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun digitCountChangeShowsCompleteAmountImmediately() {
        var amount by mutableLongStateOf(0L)
        val scene = ImageComposeScene(360, 80, Density(1f)) {
            LajurNumber(amount, TextStyle(color = Color.White, fontSize = 26.sp),
                Modifier.fillMaxSize().background(Color.Black), prefix = "Rp")
        }
        var time = 0L
        fun frame(): ByteArray {
            Snapshot.sendApplyNotifications()
            time += 16_000_000L
            scene.render(time)
            return scene.render(time + 1).encodeToData()!!.bytes
        }
        try {
            var before = frame()
            for (next in listOf(845000L, 1000000L, -1000000L, 0L)) {
                amount = next
                val first = frame()
                assertFalse(before.contentEquals(first))
                repeat(24) { assertContentEquals(first, frame()) }
                before = first
            }
        } finally { scene.close() }
    }
}
