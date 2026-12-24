package id.lajur.lab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp

// The hit region stays fixed while its face and glyph move.
@Composable
internal fun LajurIconButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    base: Color = style.card,
    faceSize: Dp = LajurSpacing.iconFace,
    selected: Boolean = false,
    enabled: Boolean = true,
    beat: Int = 2,
    keepRound: Boolean = false,
    glyph: @Composable () -> Unit
) {
    val reduced = LocalReducedMotion.current
    val energy = androidx.compose.runtime.remember(enabled,reduced) { androidx.compose.animation.core.Animatable(0f) }
    val target = modifier.size(LajurSpacing.touchTarget)
    val press = if (keepRound) target.motionClick(enabled=enabled, onClick=onClick)
        else target.motionIconClick(energy,enabled,onClick)
    Box(press
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        val face = Modifier.size(faceSize).componentEntrance(beat, emblem = true)
        Box(if (selected) face.controlFace(style.text, faceSize / 2f)
            else face.iconControlFace(base, faceSize / 2f, energy.asState()), contentAlignment = Alignment.Center) {
            androidx.compose.runtime.CompositionLocalProvider(LocalIconPressure provides energy.asState()) { glyph() }
        }
    }
}
