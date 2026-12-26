package id.lajur.lab

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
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

// Preserve a full touch target and the previous/next semantics at any font scale.
@Composable
internal fun PeriodStep(next:Boolean, label:String, modifier:Modifier=Modifier,
    enabled:Boolean=true, grouped:Boolean=false, onClick:()->Unit) {
    Box(modifier.size(LajurSpacing.touchTarget).motionClick(enabled=enabled,onClick=onClick)
        .semantics { contentDescription=label }, contentAlignment=Alignment.Center) {
        Box(Modifier.graphicsLayer {
            scaleX=if(next) 1f else -1f
            alpha=if(enabled) 1f else .48f
        }) { ChoiceChevron(standalone = !grouped) }
    }
}

// Inline actions retain the same material, touch target and pressure as a round icon.
@Composable
internal fun LajurIconAction(title:String,glyph:LajurGlyph,modifier:Modifier=Modifier,onClick:()->Unit) {
    val s=style
    val energy=androidx.compose.runtime.remember(LocalReducedMotion.current) { androidx.compose.animation.core.Animatable(0f) }
    Box(modifier.heightIn(min=LajurSpacing.touchTarget).motionIconClick(energy,true,onClick),
        contentAlignment=Alignment.Center) {
        Row(Modifier.iconControlFace(s.field,19.dp,energy.asState(), optical = false).heightIn(min=38.dp)
            .padding(horizontal=12.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            androidx.compose.runtime.CompositionLocalProvider(LocalIconPressure provides energy.asState()) {
                LajurIcon(glyph,s.blue,Modifier.size(20.dp))
            }
            Label(title,13,true,s.text)
        }
    }
}
