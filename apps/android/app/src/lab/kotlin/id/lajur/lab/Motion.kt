package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import kotlin.math.abs
import kotlin.math.min

// One motion vocabulary. Domain state and touch targets never wait for motion.
internal object Motion {
    // Common entry point for layout and modal hosts. Domain time never passes through it.
    fun surfaceTime(compact: Boolean) = if (compact) PickerDuration else SheetEnter
    fun layoutSpring() = spring<androidx.compose.ui.unit.IntSize>(TravelDamping, LayoutStiffness)
    const val QuickScale = .5f
    fun artworkSpring() = spring<Float>(.86f, 190f)
    fun waterSpring() = spring<Float>(.56f, 79f, visibilityThreshold = .006f)
    val VehicleEase = CubicBezierEasing(.18f, .8f, .25f, 1f)
    const val Turntable = 36 * 48
    const val BasisRow = 145
    const val SwatchRing = 150
    const val DateMark = 160
    const val ToneFlash = 185
    const val Scrim = 220
    const val PaletteRise = 230
    const val ChartSwitch = 240
    const val ChartBar = 260
    const val ChartArrival = 310
    const val VehicleLift = 435
    const val VehicleArrival = 500

    const val PressDamping = .84f
    const val PressStiffness = 245f
    const val TravelDamping = .88f
    const val TravelStiffness = 156f
    const val LayoutStiffness = 220f
    const val VehicleReturnDuration = 225
    const val VehicleTitleReturnDuration = 285
    const val PressDuration = 120
    const val ReleaseDuration = 335
    const val ChoiceDuration = 420
    const val TapCompression = 55

    // Apply this curve exactly once to distance. A second ease-out on a
    // translated sheet used to spend almost all its travel in the first 120 ms.
    val EnterEase = CubicBezierEasing(.27f, .11f, .22f, 1f)
    val ExitEase = CubicBezierEasing(.36f, .04f, .56f, 1f)
    fun releaseFrom(energy: Float, cancelled: Boolean): Float =
        energy.coerceIn(if (cancelled) 0f else .52f, 1f)
    const val ChoiceDamping = .78f
    const val ChoiceStiffness = 285f
    fun choiceSpec(): AnimationSpec<Float> = spring(ChoiceDamping,ChoiceStiffness)
    fun iconRebound() = spring<Float>(.54f, 345f)
    fun indicatorStretch(position: Float): Float {
        val t = position - kotlin.math.floor(position)
        return 4f*t*(1f-t)
    }
    const val DestinationEnter = 610
    const val DestinationExit = 350
    const val SheetEnter = 680
    const val SheetExit = 380
    const val PickerDuration = 490
    const val ExpansionDuration = 495
    const val ChartDuration = 820
    const val RevealDuration = 730

    // Local changes finish before page content and long chart traces.
    const val FilterChipDuration = 300
    const val PeriodFocusDuration = 360
    const val CalendarDuration = 375
    const val ThemeDuration = 385
    const val RecordDetailDuration = 405
    const val EditorIconDuration = 420
    const val IdentityStepDuration = 440
    const val ContextChangeDuration = 480
    const val EntryControlDuration = 515
    const val SeriesDuration = 545
    const val PlanDuration = 615
    const val ActivityMapDuration = 665
    const val WalletDuration = 720
    const val SpendingChartDuration = 790

    fun allocationSpring() = spring<Float>(0.9f, 212f)
    fun deckToggleSpring() = spring<Float>(0.8f, 146f)
    fun flowSpring() = spring<Float>(0.88f, 172f)
    fun progressSpring() = spring<Float>(0.91f, 182f)
    fun projectionSpring() = spring<Float>(0.97f, 205f)
    fun shareSpring() = spring<Float>(0.96f, 176f)
    fun stageSpring() = spring<Float>(0.94f, 189f)
    fun trendSpring() = spring<Float>(0.93f, 255f)

    fun pressSpec(pressed: Boolean, reduced: Boolean): AnimationSpec<Float> = when {
        reduced -> snap()
        pressed -> tween(PressDuration, easing = FastOutSlowInEasing)
        else -> spring(PressDamping, PressStiffness)
    }
    const val MaximumStagger = 5

    fun smooth(value: Float): Float {
        val x = value.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    // Bring the reading surface to full contrast before the content settles.
    // Position and opacity use the same mapping on a mid-gesture reversal.
    fun sheetOpacity(position: Float): Float = smooth(position / .42f)

    // Reversing a barely opened sheet must not hold the dismiss barrier for
    // the full duration. sqrt keeps a short, visible brake on partial travel.
    fun exitTime(position: Float): Int =
        (SheetExit * kotlin.math.sqrt(position.coerceIn(0f, 1f))).toInt()

    // One page clock, bounded stagger. Rows created while scrolling do not start
    // a new animation or hide content indefinitely.
    private fun localProgress(progress:Float,index:Int):Float {
        val delay=index.coerceIn(0,MaximumStagger)*.08f
        return ((progress-delay)/(1f-delay)).coerceIn(0f,1f)
    }
    fun reveal(progress: Float, index: Int): Float = smooth(localProgress(progress,index))

    // Analytic underdamped response; alpha stays monotonic while geometry
    // overshoots subtly. A single shared clock drives every visible item.
    fun revealGeometry(progress:Float,index:Int):Float {
        val x=localProgress(progress,index)
        if(x<=0f)return 0f
        if(x>=1f)return 1f
        // The first crest now falls after two thirds of the local clock.
        // Keep a small rebound in geometry only, never in text opacity.
        val d=4.8
        val w=4.55
        val response=1.0-kotlin.math.exp(-d*x)*(kotlin.math.cos(w*x)+(d/w)*kotlin.math.sin(w*x))
        // Blend to the exact terminal position to avoid a discontinuity.
        val terminal=smooth(((x-.82f)/.18f).coerceIn(0f,1f))
        return (response+(1.0-response)*terminal).toFloat()
    }
}

// A short fast downward gesture may close the sheet; incidental or upward
// motion always returns it to its original position via the existing guard.
internal fun sheetShouldDismiss(distanceDp:Float,velocityDp:Float):Boolean =
    distanceDp.isFinite() && velocityDp.isFinite() && velocityDp > -900f &&
        (distanceDp>=64f || distanceDp>=24f && velocityDp>=900f)

internal val LocalReducedMotion = staticCompositionLocalOf { false }
internal val LocalReveal = staticCompositionLocalOf<State<Float>?> { null }

// Semi-implicit integration in dp, using the study's 240 Hz maximum substep.
internal class StudioSpring(var x:Float, var v:Float) {
    fun advance(seconds:Float):Boolean {
        var left=seconds.coerceIn(0f,.048f)
        while(left>0) {
            val step=min(left,1f/240)
            v+=(-420f*x-39f*v)*step
            x+=v*step
            left-=step
        }
        return abs(x)<.35f && abs(v)<8
    }
}
