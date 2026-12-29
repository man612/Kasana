package id.lajur.lab

import id.lajur.mobile.LocalLajurUi

import androidx.compose.animation.core.*
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.text
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter

// Observe the existing click path. No new pointer handler or delay to a write.
// A tap can emit Press + Release in one frame; retain its compression, never a cancelled drag.
@Composable
private fun Modifier.pressLight(source: MutableInteractionSource, enabled: Boolean, icon: Boolean = false,
    pressure: Animatable<Float,AnimationVector1D>? = null): Modifier {
    val focused by source.collectIsFocusedAsState()
    val face = if (enabled && focused) border(2.dp, style.blue, RoundedCornerShape(LajurSpacing.fieldRadius)) else this
    if (!enabled || LocalReducedMotion.current) return face
    val motion = LocalLajurUi.current.motion
    val energy = pressure ?: remember(source) { Animatable(0f) }
    val touch = remember(source) { mutableStateOf(Offset.Zero) }
    LaunchedEffect(source, energy) {
        // The icon may outlive a disabled or reduced-motion interval.
        // Never resume a stale compression after missing its release.
        if (energy.value!=0f) energy.snapTo(0f)
        source.interactions.filter { it is PressInteraction }.collectLatest { event ->
            if (event is PressInteraction.Press) {
                if (event.pressPosition.x.isFinite() && event.pressPosition.y.isFinite())
                    touch.value = event.pressPosition
                energy.animateTo(1f, Motion.pressSpec(true, false))
            } else {
                val cancelled = event is PressInteraction.Cancel
                // A quick tap can arrive without a single visible press frame.
                // Ease into its minimum compression, while cancel returns directly.
                val depth = Motion.releaseFrom(energy.value, cancelled)
                if (depth > energy.value) energy.animateTo(depth, tween(Motion.TapCompression))
                energy.animateTo(0f, if(icon && !cancelled) Motion.iconRebound() else spring(Motion.PressDamping, Motion.PressStiffness))
            }
        }
    }
    return face.graphicsLayer {
        val depth = if (size.width > 140.dp.toPx()) motion.widePress else motion.compactPress
        scaleX = 1f - depth * energy.value
        scaleY = scaleX
        if (!icon && size.width > 0f && size.height > 0f) {
            // Pressure leans into contact. The outside action still owns its full hit area.
            val bias = (touch.value.x / size.width - .5f).coerceIn(-.5f, .5f)
            val load = energy.value
            scaleY -= load * minOf(.018f, .8.dp.toPx() / size.height)
            rotationY = bias * load * minOf(4f, 480.dp.toPx() / size.width)
            cameraDistance = 850.dp.toPx()
            translationY = .65.dp.toPx() * load
        }
        if (icon) {
            val p = energy.value
            val side = (touch.value.x/size.width.coerceAtLeast(1f)-.5f).coerceIn(-.5f,.5f)
            val down = (touch.value.y/size.height.coerceAtLeast(1f)-.5f).coerceIn(-.5f,.5f)
            scaleX = 1f + .072f*p - .06f*kotlin.math.abs(side)*p
            scaleY = 1f - .17f*p
            cameraDistance = 520.dp.toPx()
            rotationX = (-8f+down*13f)*p
            rotationY = side*24f*p
            rotationZ = 5f * energy.value * (if (touch.value.x < size.width / 2f) -1f else 1f)
            translationX = (touch.value.x - size.width / 2f).coerceIn(-size.width/2f, size.width/2f) * .085f * energy.value
            translationY = (touch.value.y - size.height / 2f).coerceIn(-size.height/2f, size.height/2f) * .085f * energy.value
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

// Allow controls with a material change to observe the same press and cancellation.
internal fun Modifier.motionClick(
    source: MutableInteractionSource, enabled:Boolean, role: Role = Role.Button, onClick:()->Unit
): Modifier = composed {
    clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
        .pressLight(source, enabled)
}

internal val LocalIconPressure = staticCompositionLocalOf<State<Float>?> { null }

internal fun Modifier.motionIconClick(energy: Animatable<Float, AnimationVector1D>, enabled:Boolean, onClick:()->Unit):Modifier = composed {
    val source = remember { MutableInteractionSource() }
    clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .pressLight(source, enabled, icon = true, pressure=energy)
}

// Only explicit icon controls get the directional press treatment.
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
    val selection = changePhase(selected, Motion.FilterChipDuration)
    selectable(selected, interactionSource = source, indication = null, enabled = enabled,
        role = role, onClick = onClick).pressLight(source, enabled)
        .then(if (selection == null) Modifier else Modifier.graphicsLayer {
            val t = selection.value
            val pulse = 4f*t*(1f-t)
            // Keep the print and its siblings on a common baseline on wide rows.
            // Only compact controls get the elastic response of a pill.
            val depth = if(size.width > 140.dp.toPx()) .008f else .035f
            scaleX = 1f - depth*pulse
            scaleY = if(size.width > 140.dp.toPx()) scaleX else
                1f + (if(selected) .055f else -.035f)*pulse
        })
}

internal fun Modifier.motionToggle(value: Boolean, enabled: Boolean, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    toggleable(value, source, indication = null, enabled = enabled, role = Role.Switch,
        onValueChange = { onClick() }).pressLight(source, enabled)
}

internal fun Modifier.motionCheckbox(checked: Boolean, enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    toggleable(checked, source, indication = null, enabled = enabled, role = Role.Checkbox,
        onValueChange = { onClick() }).pressLight(source, enabled)
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
internal fun Modifier.cardPress(label: String, inspect: () -> Unit, click: () -> Unit): Modifier = composed {
    val source=remember { MutableInteractionSource() }
    combinedClickable(interactionSource=source, indication=null, role=Role.Button,
        onLongClickLabel=label, onLongClick=inspect, onClick=click).pressLight(source,true)
}

// Dynamic selectors (for example, template fields) share the same semantic
// distinction as fixed radio groups and independently toggleable checks.
internal fun Modifier.motionOption(
    checked: Boolean, multiple: Boolean, enabled: Boolean = true, onClick: () -> Unit
): Modifier = if (multiple) motionCheckbox(checked, enabled, onClick)
    else motionSelect(checked, enabled, onClick = onClick)
