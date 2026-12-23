package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.sp
import id.lajur.mobile.rememberDigitRoll

@Composable
internal fun RollingMoney(
    value: Long, size: Int, color: Color = style.text, signed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val amount = style.money(value, signed)
    val roll = rememberDigitRoll(amount, !LocalReducedMotion.current)
    Box(modifier.componentEntrance(2).clearAndSetSemantics {
        text = AnnotatedString(amount)
    }) {
        BasicText(amount, roll.paint, style = lajurType(size, true, color), onTextLayout = { roll.layout = it })
    }
}

// Fit a whole financial number to its measured card, without wrapping a digit
// or claiming a rounded/abbreviated number is the exact balance.
// Both sources retain exact totals. Only the representation is shared.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookBalanceAmount(total: java.math.BigInteger, size: Int, modifier: Modifier = Modifier, color: Color = style.text) {
    if (total.bitLength() <= 63) {
        FittedRollingMoney(total.checkedBookLong(), size, color, modifier = modifier)
    } else {
        val s = style
        BasicText(s.grossMoney(total), modifier.fillMaxWidth(),
            style = lajurType(size, true, color), autoSize = TextAutoSize.StepBased(
                    minFontSize = 13.sp, maxFontSize = typeSize(size).sp, stepSize = .5.sp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FittedRollingMoney(value: Long, size: Int, color: Color = style.text,
    modifier: Modifier = Modifier, minSize: Int = 13, signed: Boolean = false,
    align: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start) {
    val s=style
    val maximum=typeSize(size).coerceAtLeast(minSize)
    val reduced=LocalReducedMotion.current
    val amount = s.money(value, signed)
    val roll = rememberDigitRoll(amount, !reduced)
    Box(modifier.fillMaxWidth().componentEntrance(2).clearAndSetSemantics {
        text = AnnotatedString(amount)
    }) {
        BasicText(amount, Modifier.fillMaxWidth().then(roll.paint),
            style=lajurType(size,true,color,align).copy(fontSize=maximum.sp),
            onTextLayout = { roll.layout = it }, maxLines=if (amount.length>17 || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.25f) Int.MAX_VALUE else 1,softWrap=true,
            autoSize=TextAutoSize.StepBased(minFontSize=minSize.sp,maxFontSize=maximum.sp,stepSize=.5.sp))
    }
}
