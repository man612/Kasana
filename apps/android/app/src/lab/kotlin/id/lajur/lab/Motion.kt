package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.runtime.*

// One motion vocabulary. Domain state and touch targets never wait for motion.
internal object Motion {
    const val DockDamping = .86f
    const val DockStiffness = 330f
    fun dockTail() = spring<Float>(.92f, 224f)
    fun detent() = spring<Float>(.83f, 510f)
    fun sheetResize() = spring<androidx.compose.ui.unit.IntSize>(.96f, 288f)
    const val PressDamping = .80f
    const val PressStiffness = 490f
    const val TravelDamping = .87f
    const val TravelStiffness = 355f
    const val LayoutStiffness = 388f
    const val PressDuration = 100
    const val ReleaseDuration = 275
    const val ChoiceDuration = 275
    val EnterEase = CubicBezierEasing(.20f, .80f, .18f, 1f)
    val ExitEase = CubicBezierEasing(.40f, 0f, .80f, .48f)
    fun releaseFrom(energy: Float, cancelled: Boolean): Float =
        energy.coerceIn(if (cancelled) 0f else .52f, 1f)
    fun choiceSpec(): AnimationSpec<Float> = tween(ChoiceDuration, easing = EnterEase)
    const val DestinationEnter = 380
    const val DestinationExit = 255
    const val SheetEnter = 520
    const val SheetTravel = 460

    // One reversible timeline for the full sheet. Keep smaller pickers on
    // their own clock and never schedule work after a dismissal.
    fun sheetPhase(progress: Float, slot: Int): Float {
        val start = when (slot) {
            -1 -> 60
            0 -> 110
            1 -> 145
            2 -> 190
            3 -> 230
            4 -> 265
            else -> 300
        }
        return ((progress * SheetEnter - start) / 210f).coerceIn(0f, 1f)
    }
    const val SheetExit = 310
    const val PickerDuration = 330
    const val ExpansionDuration = 340
    const val ChartDuration = 610
    const val RevealDuration = 490

    // Role-specific timing preserves the existing cadence of each interaction.
    const val FilterChipDuration = 160
    const val PeriodFocusDuration = 210
    const val CalendarDuration = 215
    const val ThemeDuration = 220
    const val RecordDetailDuration = 230
    const val EditorIconDuration = 225
    const val IdentityStepDuration = 280
    const val ContextChangeDuration = 300
    const val EntryControlDuration = 360
    const val SeriesDuration = 460
    const val PlanDuration = 420
    const val ActivityMapDuration = 430
    const val WalletDuration = 460
    const val SpendingChartDuration = 510

    fun allocationSpring() = spring<Float>(.89f, 435f)
    fun deckTravel() = spring<Float>(.92f, 230f)
    fun deckLift() = spring<Float>(.86f, 265f)
    fun deckToggleSpring() = spring<Float>(.76f, 430f)
    fun flowSpring() = spring<Float>(.86f, 350f)
    fun progressSpring() = spring<Float>(.84f, 370f)
    fun projectionSpring() = spring<Float>(.95f, 415f)
    fun shareSpring() = spring<Float>(.96f, 360f)
    fun stageSpring() = spring<Float>(.96f, 390f)
    fun trendSpring() = spring<Float>(.90f, 500f)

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

    // One page clock, bounded stagger. Rows created while scrolling do not start
    // a new animation or hide content indefinitely.
    private fun localProgress(progress:Float,index:Int):Float {
        val delay=index.coerceIn(0,MaximumStagger)*.065f
        return ((progress-delay)/(1f-delay)).coerceIn(0f,1f)
    }
    fun reveal(progress: Float, index: Int): Float = smooth(localProgress(progress,index))

    // Analytic underdamped response; alpha stays monotonic while geometry
    // overshoots subtly. A single shared clock drives every visible item.
    fun revealGeometry(progress:Float,index:Int):Float {
        val x=localProgress(progress,index)
        if(x<=0f)return 0f
        if(x>=1f)return 1f
        val d=6.2
        val w=7.6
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
