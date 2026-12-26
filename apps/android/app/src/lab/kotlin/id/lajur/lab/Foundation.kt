package id.lajur.lab

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
internal fun Label(value: String, size: Int = 14, bold: Boolean = false, color: Color = style.text, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified,
    lines: Int = Int.MAX_VALUE, rollCount:Boolean=false) {
    val roll=if(rollCount) id.lajur.mobile.rememberDigitRoll(value,!LocalReducedMotion.current) else null
    Text(value, modifier.then(roll?.paint ?: Modifier).componentEntrance(if (size >= 22) 0 else if (bold) 2 else 3),
        onTextLayout=if(roll==null) null else { layout -> roll.layout=layout }, color = color, textAlign = align, maxLines = lines,
        overflow = if (lines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip,
        style = lajurType(size, bold).copy(lineHeight = (typeSize(size) * (if (size >= 22) 1.22f else 1.30f)).sp))
}

// Measure the actual formatted value first. Stacking leaves the entire width
// for both runs without an intrinsic pass or per-row subcomposition.
@Composable
internal fun ValuePair(amount: String, modifier: Modifier = Modifier, ink: Color = style.text,
    size: Int = 13, details: @Composable () -> Unit) {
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

@Composable
internal fun Modifier.resizeForContent(): Modifier =
    if (LocalReducedMotion.current) this else animateContentSize(spring(Motion.TravelDamping, Motion.LayoutStiffness))

// Shared graphite edge. Solid backing, no backdrop, blur or extra layer.
// Draw inside the existing clip so adjacent cells keep their full hit areas.
internal fun Modifier.ledgerEdge(ink:Color, radius:androidx.compose.ui.unit.Dp) = drawWithContent {
    drawContent()
    val stroke = .8.dp.toPx()
    if (size.minDimension > stroke) {
        drawRoundRect(ink,Offset(stroke/2,stroke/2),Size(size.width-stroke,size.height-stroke),
            CornerRadius((radius.toPx()-stroke/2).coerceAtLeast(0f)),style=Stroke(stroke))
    }
}

@Composable
internal fun Modifier.ledgerCard():Modifier {
    val s=style
    return clip(RoundedCornerShape(LajurSpacing.cardRadius))
        .background(if(LocalSheetContent.current)s.sheetCard else s.card)
        .ledgerEdge(s.text.copy(if(s.dark).084f else .095f),LajurSpacing.cardRadius)
}

@Composable
internal fun Card(modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().ledgerCard().padding(LajurSpacing.inset),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.related), content = body)
}
