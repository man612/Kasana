package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun Action(
    title: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true,
    onClick: () -> Unit
) {
    IntentAction(title, modifier, if (primary) ActionIntent.Primary else ActionIntent.Secondary, enabled, onClick)
}

internal enum class ActionIntent { Primary, Secondary, Destructive }
@Composable
internal fun IntentAction(title: String, modifier: Modifier, intent: ActionIntent, enabled: Boolean, onClick: () -> Unit) {
    val s = style
    val background = when { !enabled -> s.field; intent == ActionIntent.Primary -> s.text; intent == ActionIntent.Destructive -> s.red.copy(.13f); else -> s.field }
    val foreground = when { !enabled -> s.muted; intent == ActionIntent.Primary -> s.actionText; intent == ActionIntent.Destructive -> s.red; else -> s.text }
    val reduced = LocalReducedMotion.current
    val ready = if (intent == ActionIntent.Primary && !reduced)
        animateFloatAsState(if (enabled) 1f else 0f, Motion.detent(), label="Action readiness") else null
    val isPrimary = intent == ActionIntent.Primary
    Box(modifier.heightIn(min = if (intent == ActionIntent.Primary) 52.dp else LajurSpacing.touchTarget).componentEntrance(if (intent == ActionIntent.Primary) 6 else 4, byRow = true).motionClick(enabled = enabled, onClick = onClick)
        .then(if (ready == null) Modifier else Modifier.graphicsLayer {
            val pulse = ready.value.coerceIn(0f,1f)
            val t = 4f * pulse * (1f - pulse)
            scaleX = 1f - .012f * t
            scaleY = 1f - .04f * t
            translationY = 1.5.dp.toPx() * t
        })
        .controlFace(background)
        .then(if (isPrimary && enabled) Modifier else Modifier.drawBehind {
            val stroke=1.dp.toPx()
            drawRoundRect(foreground.copy(alpha=if(enabled) .085f else .055f),
                cornerRadius=CornerRadius(LajurSpacing.buttonRadius.toPx()),style=Stroke(stroke*2f))
        })
        .padding(horizontal = LajurSpacing.item, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Label(title, 14, true, foreground, align = TextAlign.Center)
    }
}
