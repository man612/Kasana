package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import id.lajur.mobile.rememberDigitRoll

@Composable
internal fun RollingMoney(
    value: Long, size: Int, color: Color = style.text, signed: Boolean = false,
    modifier: Modifier = Modifier, singleLine: Boolean = false
) {
    val amount = style.money(value, signed)
    val roll = rememberDigitRoll(amount, !LocalReducedMotion.current)
    Box(modifier.componentEntrance(2).unmask().clearAndSetSemantics {
        text = AnnotatedString(amount)
    }) {
        BasicText(amount, roll.paint, style = lajurType(size, true, color), onTextLayout = { roll.layout = it },
            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            overflow = if (singleLine) androidx.compose.ui.text.style.TextOverflow.Ellipsis else androidx.compose.ui.text.style.TextOverflow.Clip)
    }
}

// Fit a whole financial number to its measured card, without wrapping a digit
// or claiming a rounded/abbreviated number is the exact balance.
// Both sources retain exact totals. Only the representation is shared.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookBalanceAmount(total: java.math.BigInteger, size: Int, modifier: Modifier = Modifier) {
    if (total.bitLength() <= 63) {
        FittedRollingMoney(total.checkedBookLong(), size, modifier = modifier)
    } else {
        val s = style
        val amount = s.grossMoney(total)
        val roll = rememberDigitRoll(amount,!LocalReducedMotion.current)
        BasicText(amount, modifier.fillMaxWidth().unmask().then(roll.paint), onTextLayout={ roll.layout=it },
            style = lajurType(size, true, s.text), autoSize = TextAutoSize.StepBased(
                    minFontSize = 13.sp, maxFontSize = typeSize(size).sp, stepSize = .5.sp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FittedRollingMoney(value: Long, size: Int, color: Color = style.text,
    modifier: Modifier = Modifier, minSize: Int = 13, signed: Boolean = false,
    align: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start, stamped:Boolean=false) {
    val s=style
    val maximum=typeSize(size).coerceAtLeast(minSize)
    val reduced=LocalReducedMotion.current
    val amount = s.money(value, signed)
    val roll = rememberDigitRoll(amount, !reduced)
    Box(modifier.fillMaxWidth().componentEntrance(2).unmask().clearAndSetSemantics {
        text = AnnotatedString(amount)
    }) {
        val label=remember(amount,stamped,color) {
            buildAnnotatedString {
                append(amount)
                if(stamped) {
                    val first=amount.indexOfFirst { it.isDigit() }
                    if(first>0) addStyle(SpanStyle(fontSize=.57.em,color=color.copy(.78f),
                        letterSpacing=.065.em,fontWeight=FontWeight.Medium),0,first)
                }
            }
        }
        val type=lajurType(size,true,color,align).copy(fontSize=maximum.sp)
        BasicText(label, Modifier.fillMaxWidth().then(roll.paint),
            style=if(!stamped) type else type.copy(letterSpacing=(-.025).em,fontFeatureSettings="tnum",
                shadow=Shadow(s.canvas.copy(.95f),Offset(0f,2f),2f)),

            onTextLayout = { roll.layout = it }, maxLines=1,softWrap=false,
            autoSize=TextAutoSize.StepBased(minFontSize=minSize.sp,maxFontSize=maximum.sp,stepSize=.5.sp))
    }
}

// The mask is synthetic. No amount, digit count or previous text survives hiding.
internal val LocalPrivacyPhase = staticCompositionLocalOf<State<Float>?> { null }

@Composable
private fun Modifier.unmask(): Modifier {
    val veil = LocalPrivacyPhase.current ?: return this
    if (LocalReducedMotion.current) return this
    return graphicsLayer {
        val hidden = veil.value.coerceIn(0f,1f)
        scaleY = 1f-.72f*hidden
        translationY = 7.dp.toPx()*hidden
        alpha = 1f-hidden
    }
}

@Composable
internal fun PrivateDigits() {
    val phase = LocalPrivacyPhase.current
    val ink = style.text
    val label = style("Saldo disembunyikan","Balances hidden")
    Canvas(Modifier.size(132.dp,42.dp).clearAndSetSemantics { contentDescription=label }) {
        for (i in 0..5) {
            val x = (i+.55f)*size.width/6f
            val p = Motion.smooth(componentPhase(phase?.value ?: 1f,i))
            val radius = (2.5f+2.6f*p).dp.toPx()
            drawCircle(ink, radius, Offset(x,center.y))
            if (p<1f) for(j in 0..3) {
                val spread = (1f-p)*size.height*.38f
                drawCircle(ink.copy(alpha=(1f-p)*.72f),1.6.dp.toPx(),
                    Offset(x+(if(j%2==0) 1f else -1f)*spread*.52f,
                        center.y+(if(j<2) -1f else 1f)*spread))
            }
        }
    }
}
