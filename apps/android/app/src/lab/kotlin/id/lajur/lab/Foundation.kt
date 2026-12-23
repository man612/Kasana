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
    lines: Int = Int.MAX_VALUE) {
    Text(value, modifier.componentEntrance(if (size >= 22) 0 else if (bold) 2 else 3), color = color, textAlign = align, maxLines = lines,
        overflow = if (lines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip,
        style = lajurType(size, bold).copy(lineHeight = (typeSize(size) * (if (size >= 22) 1.22f else 1.30f)).sp))
}

// Measure the actual formatted value first. Stacking leaves the entire width
// for both runs without an intrinsic pass or per-row subcomposition.
@Composable
internal fun ValuePair(amount: String, modifier: Modifier = Modifier, ink: Color = style.text,
    size: Int = 13, stack: Boolean = false, details: @Composable () -> Unit) {
    Layout(modifier=modifier, content={
        Box { details() }
        Label(amount, size, true, ink, align=TextAlign.End)
    }) { children, constraints ->
        val loose = constraints.copy(minWidth=0, minHeight=0)
        val value = children[1].measure(loose)
        val gap = LajurSpacing.item.roundToPx()
        val width = constraints.maxWidth
        val inline = !stack && width - value.width - gap >= (112.dp.toPx() * fontScale)
        val label = children[0].measure(loose.copy(maxWidth=if (inline) width - value.width - gap else width))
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

@Composable
internal fun Card(modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(LajurSpacing.cardRadius)).background(if(LocalSheetContent.current)style.sheetCard else style.card).padding(LajurSpacing.inset),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.related), content = body)
}

// Let each lazy item own just its visible corners, preserving scroll anchors.
@Composable
internal fun Modifier.ledgerSurface(first: Boolean = true, last: Boolean = true): Modifier {
    val top = if(first) LajurSpacing.groupRadius else 0.dp
    val bottom = if(last) LajurSpacing.groupRadius else 0.dp
    return clip(RoundedCornerShape(top,top,bottom,bottom))
        .background(if(LocalSheetContent.current) style.sheetCard else style.card)
        .padding(start=LajurSpacing.item,end=LajurSpacing.item,top=if(first) 3.dp else 0.dp,bottom=if(last) 3.dp else 0.dp)
}
