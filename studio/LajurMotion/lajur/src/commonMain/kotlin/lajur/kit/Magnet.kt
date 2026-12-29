package lajur.kit

import androidx.compose.animation.core.animate
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.abs

/**
 * Controlled horizontal selector. The track spans the full width of the content.
 * A new touch interrupts settling. The caller commits the new anchor in onValueChange.
 */
@Composable
fun LajurMagnet(
    value: Float, intervals: Int, onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    onPreview: (Float) -> Unit = {}, content: @Composable BoxScope.(position: Float, pressed: Boolean) -> Unit
) {
    require(value in 0f..1f && intervals in 1..10000)
    val rtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val spec = LocalLajur.current
    val latest by rememberUpdatedState(value)
    val commit by rememberUpdatedState(onValueChange)
    val preview by rememberUpdatedState(onPreview)
    var position by remember { mutableFloatStateOf(value) }
    var speed by remember { mutableFloatStateOf(0f) }
    var held by remember { mutableStateOf(false) }
    var release by remember { mutableIntStateOf(0) }
    fun choose(request: Float) {
        commit(magnetTarget(request, 0f, intervals))
    }
    LaunchedEffect(value, held, release, spec) {
        if (!held) {
            if (spec.reduced) position = value
            else animate(position, value, speed, spec.settle()) { x, v ->
                position = x.coerceIn(0f, 1f)
                speed = v
            }
            speed = 0f
        }
    }
    Box(modifier.heightIn(min = 48.dp)
        .semantics {
            progressBarRangeInfo = ProgressBarRangeInfo(value, 0f..1f, intervals - 1)
            setProgress {
                if (!it.isFinite()) false else {
                    val dest = magnetTarget(it, 0f, intervals)
                    if (dest == latest) false else { commit(dest); true }
                }
            }
        }
        .onKeyEvent {
            if (it.type != KeyEventType.KeyDown) return@onKeyEvent false
            val step = (if (rtl) -1f else 1f) / intervals
            when (it.key) {
                Key.DirectionLeft -> choose(latest - step)
                Key.DirectionRight -> choose(latest + step)
                Key.MoveHome -> choose(0f)
                Key.MoveEnd -> choose(1f)
                else -> return@onKeyEvent false
            }
            true
        }.focusable().pointerInput(intervals, rtl, spec) {
            awaitEachGesture {
                val first = awaitFirstDown()
                val width = size.width.coerceAtLeast(1).toFloat()
                val direction = if (rtl) -1f else 1f
                fun fraction(x: Float) = ((if (rtl) 1f else 0f) + direction * x / width).coerceIn(0f, 1f)
                val offset = (position - fraction(first.position.x)).takeIf { abs(it) * width < 24.dp.toPx() } ?: 0f
                val tracker = VelocityTracker()
                tracker.addPosition(first.uptimeMillis, first.position)
                held = true
                speed = 0f
                var dragging = false
                try {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == first.id } ?: break
                        if (change.isConsumed || event.changes.size > 1) break
                        val delta = change.position - first.position
                        if (!dragging && delta.getDistance() > viewConfiguration.touchSlop) {
                            if (abs(delta.x) < abs(delta.y)) break
                            dragging = true
                        }
                        tracker.addPosition(change.uptimeMillis, change.position)
                        if (dragging || !change.pressed) {
                            change.consume()
                            position = (fraction(change.position.x) + if (dragging) offset else 0f).coerceIn(0f, 1f)
                            preview(position)
                        }
                        if (!change.pressed) {
                            speed = if (dragging) (direction * tracker.calculateVelocity().x / width).coerceIn(-5f, 5f) else 0f
                            commit(magnetTarget(position, speed, intervals, spec.projectionMs))
                            break
                        }
                    }
                } finally {
                    held = false
                    release++
                }
            }
        }) {
        content(position, held)
    }
}
