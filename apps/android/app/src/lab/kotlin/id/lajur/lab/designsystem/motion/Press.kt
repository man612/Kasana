package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

// Observe the existing click path. No new pointer handler or delay to a write.
// A tap can emit Press + Release in one frame; retain its glint, never a cancelled drag.
@Composable
private fun Modifier.pressLight(source: MutableInteractionSource, enabled: Boolean, icon: Boolean = false): Modifier {
    if (!enabled || LocalReducedMotion.current) return this
    val energy = remember(source) { Animatable(0f) }
    val optical = icon && !LocalFlatControls.current
    val touch = remember(source) { mutableStateOf(Offset.Zero) }
    val ink = style.text
    LaunchedEffect(source, optical) {
        source.interactions.filter { it is PressInteraction }.collectLatest { event ->
            if (event is PressInteraction.Press) {
                if (optical && event.pressPosition.x.isFinite() && event.pressPosition.y.isFinite())
                    touch.value = event.pressPosition
                energy.animateTo(1f, Motion.pressSpec(true, false))
            } else {
                val cancelled = event is PressInteraction.Cancel
                energy.snapTo(Motion.releaseFrom(energy.value, cancelled))
                energy.animateTo(0f, spring(Motion.PressDamping, Motion.PressStiffness))
            }
        }
    }
    val response = graphicsLayer {
        val depth = if (size.width > 140.dp.toPx()) .022f else .046f
        scaleX = 1f - depth * energy.value
        scaleY = scaleX - if (optical) .026f * energy.value else 0f
        if (optical) {
            translationX = (touch.value.x - size.width / 2f).coerceIn(-size.width/2f, size.width/2f) * .085f * energy.value
            translationY = (touch.value.y - size.height / 2f).coerceIn(-size.height/2f, size.height/2f) * .085f * energy.value
        }
    }
    // Plain controls need tactile response, not an optical draw pass.
    return if (!optical) response else response.drawWithContent {
        drawContent()
        val p = energy.value
        if (p > 0f && size.minDimension > 0f) {
            drawRoundRect(ink.copy(alpha = .10f * p),
                cornerRadius = CornerRadius(size.minDimension / 2f))
        }
    }
}

internal fun Modifier.motionClick(
    enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
        .pressLight(source, enabled)
}

// Only explicit icon controls get the optical press treatment.
internal fun Modifier.motionIconClick(
    enabled: Boolean = true, onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .pressLight(source, enabled, icon = true)
}

internal fun Modifier.motionSelect(
    selected: Boolean, enabled: Boolean = true, role: Role = Role.RadioButton,
    onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val view = androidx.compose.ui.platform.LocalView.current
    selectable(selected, interactionSource = source, indication = null, enabled = enabled,
        role = role, onClick = {
            if (!selected) view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        }).pressLight(source, enabled)
}

internal fun Modifier.motionToggle(value: Boolean, enabled: Boolean, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val view = androidx.compose.ui.platform.LocalView.current
    toggleable(value, source, indication = null, enabled = enabled, role = Role.Switch,
        onValueChange = {
            view.performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
            onClick()
        }).pressLight(source, enabled)
}

internal fun Modifier.motionCheckbox(checked: Boolean, enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    toggleable(checked, source, indication = null, enabled = enabled, role = Role.Checkbox,
        onValueChange = { onClick() }).pressLight(source, enabled)
}
