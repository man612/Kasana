package lajur.kit

import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import kotlin.math.roundToInt

/** Physical values use Compose spring units. Durations are milliseconds at 1x. */
@Immutable
data class LajurSpec(
    val stiffness: Float = 640f,
    val damping: Float = .84f,
    val pressScale: Float = .965f,
    val tempo: Float = 1f,
    val curve: Float = .32f,
    val reduced: Boolean = false,
    val haptics: Boolean = false,
    val projectionMs: Int = 85
) {
    init {
        require(stiffness in 50f..4000f && damping in .3f..2f)
        require(pressScale in .8f..1f && tempo in .25f..4f)
        require(curve in .05f.. .95f && projectionMs in 0..300)
    }
    fun ms(time: Tempo): Int = if (reduced) 0 else (time.ms / tempo).roundToInt()
    val ease get() = CubicBezierEasing(curve, 0f, .18f, 1f)
    fun <T> settle(): FiniteAnimationSpec<T> = if (reduced) snap()
        else spring(dampingRatio = damping, stiffness = stiffness * tempo * tempo)
    fun <T> timed(time: Tempo): FiniteAnimationSpec<T> =
        if (reduced) snap() else tween(ms(time), easing = ease)

    companion object {
        val Default = LajurSpec()
        val Precise = LajurSpec(stiffness = 920f, damping = 1f, pressScale = .98f, curve = .2f)
        val Elastic = LajurSpec(stiffness = 460f, damping = .66f, pressScale = .94f)
    }
}

enum class Tempo(val ms: Int) {
    Contact(76), Fast(140), Select(210), Layout(280), Morph(380), Emphasis(480)
}

val LocalLajur = compositionLocalOf { LajurSpec.Default }

@Composable
fun LajurMotion(spec: LajurSpec = LajurSpec.Default, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLajur provides spec, content = content)
}

/** Velocity is a fraction of the entire track per second. */
fun magnetTarget(position: Float, velocity: Float, intervals: Int, projectionMs: Int = 85): Float {
    require(position.isFinite() && velocity.isFinite() && intervals in 1..10000 && projectionMs in 0..300)
    val projected = (position.coerceIn(0f, 1f) + velocity.coerceIn(-5f, 5f) * projectionMs / 1000f)
    return (projected.coerceIn(0f, 1f) * intervals).roundToInt().toFloat() / intervals
}

fun groupedNumber(value: Long, separator: Char = '.'): String {
    val raw = value.toString().removePrefix("-")
    return buildString {
        if (value < 0) append('-')
        raw.forEachIndexed { index, digit ->
            if (index > 0 && (raw.length - index) % 3 == 0) append(separator)
            append(digit)
        }
    }
}
