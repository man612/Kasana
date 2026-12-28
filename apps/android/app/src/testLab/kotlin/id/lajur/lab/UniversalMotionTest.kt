package id.lajur.lab

import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.activity.compose.setContent
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.lifecycle.Lifecycle
import java.io.File
import kotlinx.coroutines.launch
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(application=RenderBookApplication::class, sdk=[35], qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
class UniversalMotionTest {
    @get:Rule val ui = motionComposeRule()

    @Test fun animatorMatrixAndInFlightDisable() {
        val clock = ui.activity.motionClock
        val phase = Animatable(0f)
        lateinit var play: () -> Unit
        ui.runOnIdle {
            ui.activity.setContent {
                MotionEnvironment(false) {
                    val scope = rememberCoroutineScope()
                    SideEffect {
                        play = {
                            scope.launch {
                                assertSame(clock, coroutineContext[androidx.compose.ui.MotionDurationScale])
                                phase.snapTo(0f)
                                phase.animateTo(1f, tween(Motion.ChoiceDuration, easing=LinearEasing))
                            }
                        }
                    }
                }
            }
        }
        ui.waitForIdle()
        ui.mainClock.autoAdvance = false
        fun scale(value: Float) {
            ui.runOnUiThread {
                // Only the Robolectric Settings shadow is written.
                for (key in listOf(Settings.Global.ANIMATOR_DURATION_SCALE, Settings.Global.WINDOW_ANIMATION_SCALE,
                    Settings.Global.TRANSITION_ANIMATION_SCALE)) {
                    assertTrue(Settings.Global.putFloat(ui.activity.contentResolver,key,value))
                }
            }
            ui.waitForIdle()
            ui.mainClock.advanceTimeByFrame()
            assertEquals(value,clock.animator,0f)
        }
        for (profile in MotionProfile.entries) {
            for (factor in listOf(0f,.5f,1f,2f)) {
                scale(factor)
                ui.runOnUiThread { clock.preferences.profile = profile; play() }
                ui.mainClock.advanceTimeByFrame()
                ui.mainClock.advanceTimeBy(96)
                val expected = when {
                    factor == 0f || profile == MotionProfile.Reduced -> 0f
                    profile == MotionProfile.Quick -> .5f
                    else -> factor
                }
                assertEquals(expected,clock.scaleFactor,0f)
                val progress = if (expected == 0f) 1f else 96f / (Motion.ChoiceDuration * expected)
                println("MOTION $profile $factor ${clock.scaleFactor} ${phase.value}")
                assertEquals("profile=$profile android=$factor",progress,phase.value,.085f)
                ui.mainClock.advanceTimeBy(1000)
                assertEquals(1f,phase.value,0f)
            }
        }
        ui.runOnUiThread { clock.preferences.profile=MotionProfile.Quick; play() }
        ui.mainClock.advanceTimeBy(96)
        assertTrue(phase.value in .1f.. .8f)
        scale(0f)
        ui.mainClock.advanceTimeByFrame()
        assertEquals(1f,phase.value,0f)
        ui.mainClock.autoAdvance=true
    }

    @Test fun studioReversalAndLifecycle() {
        ui.waitUntil(20000) { ui.activity.model.state.value.firstRun }
        ui.runOnIdle { ui.activity.model.exploreSample() }
        ui.waitUntil(20000) { ui.activity.model.state.value.ledger != null }
        val book = ui.activity.model.state.value.ledger
        ui.runOnIdle { ui.activity.model.update { copy(panel=Panel.Lab,english=false,dark=true) } }
        fun hit(tag: String) { ui.onNodeWithTag(tag).performScrollTo().performClick(); ui.waitForIdle() }
        hit("lab-open-Studio")
        val clock = ui.activity.motionClock
        assertEquals(.5f,clock.scaleFactor,0f)
        val reverse=ui.onNodeWithTag("studio-reverse").performScrollTo()
        ui.waitForIdle()
        fun shot(index: Int) {
            ui.waitForIdle()
            ui.runOnUiThread {
                val root=ui.activity.window.decorView
                val image=Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
                root.draw(Canvas(image))
                val file=File(requireNotNull(System.getProperty("lajur.previews")),"studio-%03d.png".format(index))
                requireNotNull(file.parentFile).mkdirs()
                file.outputStream().use { image.compress(Bitmap.CompressFormat.PNG,100,it) }
                image.recycle()
            }
        }
        ui.mainClock.autoAdvance=false
        for (frame in 1..44) {
            if (frame in listOf(1,6,10,26)) reverse.performClick()
            ui.mainClock.advanceTimeBy(32)
            if (frame == 3) shot(frame)
        }
        ui.mainClock.autoAdvance=true
        hit("studio-transfer")
        hit("motion-profile-2")
        assertEquals(0f,clock.scaleFactor,0f)
        hit("studio-reverse")
        hit("motion-profile-0")
        hit("studio-speed-1")
        hit("studio-Options")
        assertEquals(1f,clock.scaleFactor,0f)
        hit("lab-back")
        assertEquals(.5f,clock.scaleFactor,0f)
        ui.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        ui.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        ui.waitForIdle()
        assertEquals(book,ui.activity.model.state.value.ledger)
    }
}

// Exercise the real lifecycle-aware Android parent as well as the controlled test clock.
@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35], qualifiers="in-rID-w390dp-h844dp-port-night-mdpi")
class WindowMotionTest {
    @Test fun windowScaleSurvivesPauseAndRecreation() {
        val activity = org.robolectric.Robolectric.buildActivity(MainActivity::class.java).setup()
        try {
            val clock = activity.get().motionClock
            assertEquals(.5f,clock.scaleFactor,0f)
            clock.preferences.profile = MotionProfile.Reduced
            activity.pause().stop().restart().start().resume()
            assertEquals(0f,clock.scaleFactor,0f)
            activity.recreate()
            assertNotSame(clock, activity.get().motionClock)
            assertEquals(0f,activity.get().motionClock.scaleFactor,0f)
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun frameIntegrationAndFallback() {
        val clock = MotionClock()
        assertEquals(32f,clock.motionDeltaMillis(16_000_000),0f)
        clock.animator = .5f
        assertEquals(32f,clock.motionDeltaMillis(16_000_000),0f)
        clock.lightweight = true
        assertFalse(clock.motionDeltaMillis(16_000_000).isFinite())
        clock.lightweight = false
        clock.animator = Float.NaN
        assertEquals(0f,clock.scaleFactor,0f)
    }
}
