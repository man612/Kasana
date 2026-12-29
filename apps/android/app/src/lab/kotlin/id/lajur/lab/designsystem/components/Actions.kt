package id.lajur.lab

import id.lajur.mobile.ButtonVariant
import id.lajur.mobile.LocalLajurUi

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign

@Composable
internal fun Action(
    title: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true,
    onClick: () -> Unit
) {
    IntentAction(title, modifier, if (primary) ActionIntent.Primary else ActionIntent.Secondary, enabled, onClick)
}

internal typealias ActionIntent = id.lajur.mobile.ButtonIntent
@Composable
internal fun IntentAction(title: String, modifier: Modifier, intent: ActionIntent, enabled: Boolean, onClick: () -> Unit) {
    TextAction(title,modifier,intent,enabled,false,onClick)
}

@Composable
internal fun CountAction(title:String,modifier:Modifier,enabled:Boolean,onClick:()->Unit) {
    TextAction(title,modifier,ActionIntent.Primary,enabled,true,onClick)
}

@Composable
private fun TextAction(title:String,modifier:Modifier,intent:ActionIntent,enabled:Boolean,count:Boolean,onClick:()->Unit) {
    ActionFace(title, modifier, intent, enabled, onClick) {
        val s = style
        val background = when {
            !enabled -> s.field
            intent == ActionIntent.Primary -> s.text
            intent == ActionIntent.Destructive -> s.red.copy(.13f)
            else -> s.field
        }
        val foreground = when {
            !enabled -> s.muted
            intent == ActionIntent.Primary -> s.actionText
            intent == ActionIntent.Destructive -> s.red
            else -> s.text
        }
        val ready = changePhase(intent to enabled, Motion.FilterChipDuration)
        val caption = if (count) null else changePhase(title, Motion.FilterChipDuration)
        Box(
            modifier.heightIn(min = LajurSpacing.touchTarget)
                .componentEntrance(if (intent == ActionIntent.Primary) 6 else 4, byRow = true)
                .motionClick(enabled = enabled, onClick = onClick)
                .then(if (ready == null) Modifier else Modifier.graphicsLayer {
                    val pulse = ready.value.coerceIn(0f, 1f)
                    scaleX = 1f - .05f * pulse * (1f - pulse)
                    scaleY = scaleX
                })
                .controlFace(background)
                .padding(horizontal = LajurSpacing.item, vertical = LocalLajurUi.current.metrics.actionVertical),
            contentAlignment = Alignment.Center
        ) {
            Label(title, if (intent == ActionIntent.Primary) 15 else 14, true, foreground,
                Modifier.reform(caption, 1), align = TextAlign.Center, rollCount = count)
        }
    }
}

// The original slot owns press semantics. A replacement button consumes onClick instead,
// never installs a second clickable over the original.
@Composable
internal fun ActionFace(
    title: String, modifier: Modifier, intent: ActionIntent, enabled: Boolean,
    onClick: () -> Unit, icon: (@Composable () -> Unit)? = null,
    variant: ButtonVariant = ButtonVariant.Standard, original: @Composable () -> Unit
) {
    LocalLajurUi.current.Action(title, modifier, intent, variant, enabled, onClick, icon, original)
}
