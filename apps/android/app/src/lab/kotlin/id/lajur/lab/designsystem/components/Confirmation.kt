package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun Discard(title: String, exit: () -> Unit, subject: String?, confirm: () -> Unit) {
    val s = style
    Confirmation(title, s("Perubahan ini belum disimpan.", "Your changes have not been saved."),
        s("Lanjut mengisi", "Keep editing"), s("Buang draf", "Discard draft"), "discard", true, false, exit, subject = subject, proceed = confirm)
}

@Composable
internal fun Confirmation(title: String, description: String, cancel: String, confirm: String,
    tag: String, enabled: Boolean, failed: Boolean, exit: () -> Unit, intent:ActionIntent=ActionIntent.Destructive,
    failureMessage: String? = null, subject: String? = null, symbol: LajurGlyph? = null,
    proceed: () -> Unit) {
    val s = style
    val large = LocalDensity.current.fontScale > 1.12f ||
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp<350 ||
        maxOf(cancel.length,confirm.length)>17
    val danger = intent == ActionIntent.Destructive
    val tone = if (danger) s.red else s.blue
    val icon = when {
        failed -> LajurGlyph.Shield
        symbol != null -> symbol
        danger -> LajurGlyph.Trash
        else -> LajurGlyph.Shield
    }
    val appear = LocalReveal.current ?: rememberReveal(tag,Motion.PickerDuration)
    Column(Modifier.fillMaxWidth().padding(top = if (subject.isNullOrBlank()) 22.dp else 8.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(17.dp)) {
        RevealItem(0) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Box(Modifier.size(56.dp).graphicsLayer {
                    val rest = 1f - Motion.revealGeometry(appear.value,1)
                    rotationZ = -8f * rest
                    scaleX = 1f - rest * .35f
                    scaleY = scaleX
                }.background(tone.copy(.14f),androidx.compose.foundation.shape.RoundedCornerShape(19.dp)),
                    contentAlignment=Alignment.Center) {
                    if(icon!=LajurGlyph.Trash) LajurIcon(icon,tone,Modifier.size(36.dp))
                    else Canvas(Modifier.size(40.dp)) {
                        val d=size.width/40
                        val a=Motion.revealGeometry(appear.value,2).coerceIn(0f,1f)
                        val stroke=2.25f*d
                        drawRoundRect(tone.copy(.16f),Offset(9*d,12*d),Size(22*d,24*d),CornerRadius(5*d))
                        drawRoundRect(tone,Offset(9*d,12*d),Size(22*d,24*d),CornerRadius(5*d),style=Stroke(stroke))
                        for(x in listOf(16f,24f)) drawLine(tone,Offset(x*d,18*d),Offset(x*d,29*d),stroke,StrokeCap.Round)
                        rotate(-24f*(1f-a),Offset(6*d,9*d)) {
                            drawLine(tone,Offset(6*d,8*d),Offset(34*d,8*d),stroke,StrokeCap.Round)
                            drawLine(tone,Offset(16*d,4*d),Offset(24*d,4*d),stroke,StrokeCap.Round)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                Label(title, 20, true, modifier = Modifier.semantics { heading() }, align = TextAlign.Center)
                Spacer(Modifier.height(LajurSpacing.related))
                if (!subject.isNullOrBlank()) {
                    Column(Modifier.fillMaxWidth().background(s.popup,
                        androidx.compose.foundation.shape.RoundedCornerShape(LajurSpacing.fieldRadius))
                        .padding(horizontal = LajurSpacing.inset, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Label(subject, 14, true, modifier = Modifier.fillMaxWidth().testTag("$tag-subject"),
                                align = TextAlign.Center)
                        Hairline()
                        Label(description, 14, color = s.text.copy(.86f), align = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth())
                    }
                } else Label(description, 14, color = s.text.copy(.86f), align = TextAlign.Center)
                if (failed) Label(failureMessage ?: s("Tindakan gagal.", "Action failed."), color = s.red,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
            }
        }
        RevealItem(1) {
            @Composable fun Cancel(m: Modifier) = Action(cancel, m.testTag("close"), enabled=enabled, onClick=exit)
            @Composable fun Confirm(m: Modifier) = IntentAction(confirm, m.testTag(tag), intent, enabled, proceed)
            if (large) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Cancel(Modifier.fillMaxWidth()); Confirm(Modifier.fillMaxWidth())
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cancel(Modifier.weight(1f)); Confirm(Modifier.weight(1f))
            }
        }
    }
}
