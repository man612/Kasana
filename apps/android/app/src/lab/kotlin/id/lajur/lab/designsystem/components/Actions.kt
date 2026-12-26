package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
    ActionFace(title,modifier,intent,enabled,false,onClick)
}

@Composable
internal fun CountAction(title:String,modifier:Modifier,enabled:Boolean,onClick:()->Unit) {
    ActionFace(title,modifier,ActionIntent.Primary,enabled,true,onClick)
}

@Composable
private fun ActionFace(title:String,modifier:Modifier,intent:ActionIntent,enabled:Boolean,count:Boolean,onClick:()->Unit) {
    val s = style
    val background = when { !enabled -> s.field; intent == ActionIntent.Primary -> s.text; intent == ActionIntent.Destructive -> s.red.copy(.13f); else -> s.field }
    val foreground = when { !enabled -> s.muted; intent == ActionIntent.Primary -> s.actionText; intent == ActionIntent.Destructive -> s.red; else -> s.text }
    val ready = changePhase(intent to enabled, Motion.FilterChipDuration)
    val caption = if(count)null else changePhase(title,Motion.FilterChipDuration)
    Box(modifier.heightIn(min = LajurSpacing.touchTarget).componentEntrance(if (intent == ActionIntent.Primary) 6 else 4, byRow = true).motionClick(enabled = enabled, onClick = onClick)
        .then(if (ready == null) Modifier else Modifier.graphicsLayer {
            val pulse = ready.value.coerceIn(0f,1f)
            scaleX = 1f - .05f * pulse * (1f - pulse)
            scaleY = scaleX
        })
        .controlFace(background)
        .then(if(enabled && intent==ActionIntent.Primary) Modifier else Modifier.ledgerEdge(
            if(enabled && intent==ActionIntent.Destructive) s.red.copy(.32f)
            else s.text.copy(if(enabled) .135f else .05f),LajurSpacing.buttonRadius))
        .padding(horizontal = LajurSpacing.item, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Label(title, if (intent==ActionIntent.Primary) 15 else 14, true, foreground, Modifier.reform(caption,1), align = TextAlign.Center,rollCount=count)
    }
}
