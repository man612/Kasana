package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.rotate
import id.lajur.mobile.DigitRoll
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
    if (style.masked) {
        PrivateDigits(size, color, modifier)
        return
    }
    val amount = style.money(value, signed)
    val roll = rememberDigitRoll(amount, !LocalReducedMotion.current)
    Box(modifier.componentEntrance(2).clearAndSetSemantics {
        text = AnnotatedString(amount)
    }) {
        BasicText(amount, Modifier.revealDigits(roll).then(roll.paint), style = lajurType(size, true, color), onTextLayout = { roll.layout = it },
            maxLines = if (singleLine) 1 else Int.MAX_VALUE,
            overflow = if (singleLine) androidx.compose.ui.text.style.TextOverflow.Ellipsis else androidx.compose.ui.text.style.TextOverflow.Clip)
    }
}

// Fit a whole financial number to its measured card, without wrapping a digit
// or claiming a rounded/abbreviated number is the exact balance.
// Both sources retain exact totals. Only the representation is shared.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookBalanceAmount(total: java.math.BigInteger, size: Int, modifier: Modifier = Modifier): Unit = LajurSlot(UiPart.Money) {
    if (style.masked) {
        PrivateDigits(size,modifier=modifier)
        return@LajurSlot
    }
    if (total.bitLength() <= 63) {
        FittedRollingMoney(total.checkedBookLong(), size, modifier = modifier)
    } else {
        val s = style
        val amount = s.grossMoney(total)
        val roll = rememberDigitRoll(amount,!LocalReducedMotion.current)
        BasicText(amount, modifier.fillMaxWidth().revealDigits(roll).then(roll.paint), onTextLayout={ roll.layout=it },
            style = lajurType(size, true, s.text), autoSize = TextAutoSize.StepBased(
                    minFontSize = 13.sp, maxFontSize = typeSize(size).sp, stepSize = .5.sp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FittedRollingMoney(value: Long, size: Int, color: Color = style.text,
    modifier: Modifier = Modifier, minSize: Int = 13, signed: Boolean = false,
    align: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start, stamped:Boolean=false): Unit = LajurSlot(UiPart.Money) {
    val s=style
    if (s.masked) {
        Box(modifier.fillMaxWidth(),contentAlignment=if (align == androidx.compose.ui.text.style.TextAlign.End)
            androidx.compose.ui.Alignment.CenterEnd else if (align == androidx.compose.ui.text.style.TextAlign.Center)
            androidx.compose.ui.Alignment.Center else androidx.compose.ui.Alignment.CenterStart) { PrivateDigits(size,color) }
        return@LajurSlot
    }
    val maximum=typeSize(size).coerceAtLeast(minSize)
    val reduced=LocalReducedMotion.current
    val amount = s.money(value, signed)
    val roll = rememberDigitRoll(amount, !reduced)
    Box(modifier.fillMaxWidth().componentEntrance(2).clearAndSetSemantics {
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
        BasicText(label, Modifier.fillMaxWidth().revealDigits(roll).then(roll.paint),
            style=if(!stamped) type else type.copy(letterSpacing=(-.025).em,fontFeatureSettings="tnum",
                shadow=Shadow(s.canvas.copy(.95f),Offset(0f,2f),2f)),

            onTextLayout = { roll.layout = it }, maxLines=1,softWrap=false,
            autoSize=TextAutoSize.StepBased(minFontSize=minSize.sp,maxFontSize=maximum.sp,stepSize=.5.sp))
    }
}

// Masking replaces financial nodes immediately. Only synthetic stars remain while hiding.
internal val LocalPrivacyPhase = staticCompositionLocalOf<State<Float>?> { null }

@Composable
internal fun Modifier.revealDigits(roll: DigitRoll): Modifier {
    val phase = LocalPrivacyPhase.current ?: return this
    if (LocalReducedMotion.current) return this
    return drawWithContent {
        val t = 1f - phase.value.coerceIn(0f,1f)
        val run = roll.layout
        if (t >= 1f || run == null || run.lineCount != 1 || run.didOverflowWidth) {
            drawContent()
        } else if (t > 0f) {
            // Paint the settled prefix once, then roll in just the leading glyph.
            val count = run.layoutInput.text.length
            val cursor = t * count
            val index = cursor.toInt()
            if (index < count) {
                val cell = run.getBoundingBox(index)
                val dy = cell.height * (1f - Motion.smooth(cursor-index))
                clipRect(right=cell.left) { this@drawWithContent.drawContent() }
                clipRect(left=cell.left, right=cell.right) {
                    translate(top=dy) { this@drawWithContent.drawContent() }
                }
            } else drawContent()
        }
    }
}

@Composable
internal fun PrivateDigits(fontSize: Int = 34, ink: Color = style.text, modifier: Modifier = Modifier): Unit = LajurSlot(UiPart.Privacy) {
    val phase = LocalPrivacyPhase.current
    val label = style("Saldo disembunyikan","Balances hidden")
    val em = with(androidx.compose.ui.platform.LocalDensity.current) { typeSize(fontSize).sp.toDp() }
    Canvas(modifier.size(em*4.1f,em*1.25f).clearAndSetSemantics { contentDescription=label }) {
        val pitch = size.width/6f
        for (i in 0..5) {
            val p = Motion.smooth(((phase?.value ?: 1f) - i*.114f)/.43f)
            val origin = Offset((i+.5f)*pitch, center.y + (1f-p)*pitch*.32f)
            val radius = pitch*(.055f+.255f*p)
            rotate((1f-p)*55f,origin) {
                for (ray in 0..2) {
                    rotate(ray*60f,origin) {
                        val a = origin.copy(y=origin.y-radius)
                        val b = origin.copy(y=origin.y+radius)
                        drawLine(ink,a,b,pitch*.147f,StrokeCap.Round)
                    }
                }
            }
        }
    }
}
