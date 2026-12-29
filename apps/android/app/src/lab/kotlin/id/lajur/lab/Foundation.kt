package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Label(value: String, size: Int = 14, bold: Boolean = false, color: Color = style.text, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified,
    lines: Int = Int.MAX_VALUE, rollCount:Boolean=false): Unit = LajurSlot(UiPart.Label) {
    val roll=if(rollCount) id.lajur.mobile.rememberDigitRoll(value,!LocalReducedMotion.current) else null
    Text(value, modifier.then(roll?.paint ?: Modifier).componentEntrance(if (size >= 22) 0 else if (bold) 2 else 3),
        onTextLayout=if(roll==null) null else { layout -> roll.layout=layout }, color = color, textAlign = align, maxLines = lines,
        overflow = if (lines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip,
        style = LocalLajurUi.current.typography(UiPart.Label, lajurType(size, bold)
            .copy(lineHeight = (typeSize(size) * (if (size >= 22) 1.22f else 1.30f)).sp)))
}

// Measure the actual formatted value first. Stacking leaves the entire width
// for both runs without an intrinsic pass or per-row subcomposition.
@Composable
internal fun ValuePair(amount: String, modifier: Modifier = Modifier, ink: Color = style.text,
    size: Int = 13, details: @Composable () -> Unit): Unit = LajurSlot(UiPart.ValuePair) {
    Layout(modifier=modifier, content={
        Box { details() }
        if (amount.isEmpty()) Spacer(Modifier)
        else if (amount == MASKED_AMOUNT) PrivateDigits(size,ink)
        else {
            val roll = id.lajur.mobile.rememberDigitRoll(amount, !LocalReducedMotion.current)
            Text(amount, (if (amount.contains("Rp")) Modifier.revealDigits(roll) else Modifier).then(roll.paint).componentEntrance(2),
                color=ink, textAlign=TextAlign.End, onTextLayout={ roll.layout=it },
                style=lajurType(size,true).copy(lineHeight=(typeSize(size)*(if(size>=22)1.22f else 1.30f)).sp))
        }
    }) { children, constraints ->
        val loose = constraints.copy(minWidth=0, minHeight=0)
        val value = children[1].measure(loose)
        val gap = LajurSpacing.item.roundToPx()
        val width = constraints.maxWidth
        val inline = amount.isEmpty() || width - value.width - gap >= (102.dp.toPx() * fontScale)
        val label = children[0].measure(loose.copy(maxWidth=if (inline && amount.isNotEmpty()) width - value.width - gap else width))
        val height = (if (inline) maxOf(value.height,label.height)
            else label.height + LajurSpacing.caption.roundToPx() + value.height).coerceIn(constraints.minHeight,constraints.maxHeight)
        layout(width,height) {
            label.placeRelative(0, if (inline) (height-label.height)/2 else 0)
            value.placeRelative(width-value.width, if (inline) (height-value.height)/2 else height-value.height)
        }
    }
}

// Measure the actual formatted values at a readable size before allocating half a row.
// When space runs out, ValuePair can use the full line and wrap without losing digits.
@Composable
internal fun AdaptiveMoneyPair(firstLabel:String,firstAmount:String,secondLabel:String,secondAmount:String,
    firstInk:Color=style.text,secondInk:Color=style.text,cellPadding:Int=0,inline:@Composable ()->Unit){
    val s=style
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val available=(maxWidth.value-12f)/2f-2*cellPadding
        if(fitsEntryRow(listOf(firstAmount,secondAmount),14,available))inline()
        else Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
            ValuePair(firstAmount,ink=firstInk,size=14){Label(firstLabel,12,color=s.muted)}
            ValuePair(secondAmount,ink=secondInk,size=14){Label(secondLabel,12,color=s.muted)}
        }
    }
}

@Composable
internal fun Modifier.resizeForContent(): Modifier =
    if (LocalReducedMotion.current) this else animateContentSize(Motion.layoutSpring())

// Sheet content follows the outer curve minus the regular 16 dp inset.
internal val LocalSheetCardRadius = staticCompositionLocalOf { LajurSpacing.cardRadius }

@Composable
internal fun Modifier.ledgerCard():Modifier {
    val s=style
    val sheet = LocalSheetContent.current
    return clip(RoundedCornerShape(if (sheet) LocalSheetCardRadius.current else LajurSpacing.cardRadius))
        .background(if(sheet)s.sheetCard else s.card)
}

@Composable
internal fun Card(modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) =
    LocalLajurUi.current.Card(UiPart.Card, modifier, body) {
    Column(modifier.fillMaxWidth().ledgerCard().padding(LajurSpacing.inset),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.related), content = body)
}
