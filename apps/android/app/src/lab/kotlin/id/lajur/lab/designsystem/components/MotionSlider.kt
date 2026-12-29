package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp

// Keep Material detents, keyboard and accessibility progress exact. Only the contact halo lags.
@Composable
internal fun MotionSlider(value: Float, onValueChange: (Float) -> Unit, valueRange: ClosedFloatingPointRange<Float>,
    steps: Int, modifier: Modifier = Modifier, colors: SliderColors = SliderDefaults.colors()): Unit = LajurSlot(UiPart.Slider) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val dragging by source.collectIsDraggedAsState()
    val engaged = pressed || dragging
    val reduced = LocalReducedMotion.current
    val amount = animateFloatAsState(if (engaged) 1f else 0f, Motion.pressSpec(engaged, reduced), label = "Contact")
    val tint = style.blue
    Slider(value, onValueChange, modifier.drawBehind {
        val p = amount.value.coerceIn(0f, 1f)
        if (p > 0f) {
            val ratio = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start)).coerceIn(0f, 1f)
            val x = if (layoutDirection == LayoutDirection.Rtl) 1f - ratio else ratio
            drawCircle(tint.copy(.12f * p), (14f + 8f * p).dp.toPx(), Offset(size.width * x, center.y))
        }
    }, valueRange = valueRange, steps = steps, interactionSource = source, colors = colors)
}
