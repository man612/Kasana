package id.lajur.lab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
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
    glyph: @Composable () -> Unit
) {
    Box(modifier.size(LajurSpacing.touchTarget).motionIconClick(enabled, onClick)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        val progress = androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f,
            if (LocalReducedMotion.current) androidx.compose.animation.core.snap() else Motion.detent(),
            label = "Toolbar selection")
        val face = Modifier.size(faceSize).componentEntrance(beat, emblem = true).graphicsLayer {
            val p = progress.value.coerceIn(0f,1f)
            scaleX = 1f - .22f*p*(1f-p)
            scaleY = scaleX
        }
        Box(if (selected) face.controlFace(style.text, faceSize / 2f)
            else face.iconControlFace(base, faceSize / 2f), contentAlignment = Alignment.Center) {
            glyph()
        }
    }
}
