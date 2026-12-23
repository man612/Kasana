package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun SpendingDonut(month: MonthView, modifier: Modifier) {
    val s = style
    val progress = rememberReveal(month.month, Motion.SpendingChartDuration)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val stroke = 8.dp.toPx()
            val diameter = (size.minDimension - stroke).coerceAtLeast(0f)
            val top = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            val arc = Size(diameter, diameter)
            drawArc(s.field, 0f, 360f, false, top, arc, style = Stroke(stroke))
            var start = -90f
            val front = Motion.smooth(progress.value)*360f
            month.spending.forEach { (category, amount) ->
                val sweep = (amount.toDouble() / month.expense.coerceAtLeast(1) * 360).toFloat()
                val gap = minOf(3f, sweep * .19f)
                val span = minOf(sweep-gap,front-(start+90f)-gap/2f)
                if (span > 0f) drawArc(pigment(category.color), start + gap / 2f, span, false, top, arc,
                    style = Stroke(stroke, cap = StrokeCap.Butt))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(month.spending.size.toString(), 16, true)
            Label(s("kategori", "categories"), 8, color = s.muted)
        }
    }
}

@Composable
internal fun CashFlow(month: MonthView, ledger: Ledger, model: LabModel) {
    val s=style
    val net=Math.subtractExact(month.income,month.expense)
    Column(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.related),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        Column(Modifier.fillMaxWidth().testTag("analysis-net")
            .motionClick { model.update { copy(panel=Panel.Report,report=ReportKind.CashFlow) } },
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Label(s("Arus kas bersih","Net cash flow"),14,true,s.muted,Modifier.weight(1f))
                ChoiceChevron()
            }
            FittedRollingMoney(net,36,if(net<0)s.red else if(net>0)s.green else s.text,signed=true)
            Label(s("Tanpa transfer dan koreksi saldo","Excludes transfers and balance corrections"),12,color=s.muted)
        }
        MonthlyBars(ledger,month,model)
        @Composable fun Metric(income:Boolean,mod:Modifier) {
            val kind=if(income)Kind.Income else Kind.Expense
            val tone=if(income)s.green else s.red
            Column(mod.heightIn(min=54.dp).testTag("flow-"+kind.name).motionClick {
                model.update { openJournal(JournalFilter(monthOnly=true,kind=kind,cashOnly=true)) }
            }.background(s.card,RoundedCornerShape(LajurSpacing.groupRadius)).padding(horizontal=LajurSpacing.item,vertical=10.dp),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).background(tone,CircleShape))
                    Label(if(income)s("Pemasukan","Income") else s("Pengeluaran","Expenses"),12,
                        color=s.muted,modifier=Modifier.weight(1f))
                    ChoiceChevron()
                }
                FittedRollingMoney(if(income)month.income else month.expense,16,tone,minSize=13)
            }
        }
        if(LocalDensity.current.fontScale>1.15f || maxOf(month.income,month.expense)>999999999L) {
            Metric(true,Modifier.fillMaxWidth())
            Metric(false,Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Metric(true,Modifier.weight(1f).fillMaxHeight())
            Metric(false,Modifier.weight(1f).fillMaxHeight())
        }
    }
}

@Composable
private fun FlowRail(name: String, amount: Long, cap: Long, tint: Color) {
    val s = style
    Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(name, 12, true, modifier = Modifier.weight(1f))
        AmountColumn(s.money(amount))
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(6.dp).clip(CircleShape).background(s.field)) {
        val ratio = (amount.toDouble() / cap).toFloat().coerceIn(0f, 1f)
        val reduced = LocalReducedMotion.current
        val fraction = animateFloatAsState(ratio, if (reduced) snap() else Motion.flowSpring(), label = "Cash flow bar")
        Canvas(Modifier.fillMaxSize()) { drawRect(tint, size = Size(size.width * fraction.value.coerceIn(0f, 1f), size.height)) }
    }
}

@Composable
private fun CategoryLine(category: Category, amount: Long, total: Long) {
    val tone = pigment(category.color)
    Row(Modifier.fillMaxWidth().heightIn(min = 51.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Entity(category)
        ValuePair(style.money(amount), Modifier.weight(1f)) {
          Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(category.name, 13, true)
            if (total > 0) Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(style.field)) {
                Box(Modifier.fillMaxWidth((amount.toDouble() / total).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(tone))
            }
          }
        }
    }
    Hairline()
}

@Composable
private fun AmountColumn(amount: String, ink: Color = style.text) {
    Label(amount, 13, true, ink, align = TextAlign.End)
}

@Composable
internal fun Trend(month: MonthView, modifier: Modifier, selected: Int = month.points.lastIndex,
    showGuide: Boolean = false, tracking: Boolean = false) {
    val points = month.points
    val s = style
    val description = s.day(points[selected].date) + ": " + s.money(points[selected].value)
    val reduced = LocalReducedMotion.current
    val chartReveal = rememberReveal(month.month, Motion.ChartDuration)
    val visualSelection = animateFloatAsState(selected.toFloat(),
        if (reduced || tracking) snap() else Motion.trendSpring(), label = "Trend marker")
    Spacer(modifier.semantics { contentDescription = description }.padding(6.dp).drawWithCache {
        val low = points.minOf { it.value }
        val range = points.maxOf { it.value } - low
        val coords = points.mapIndexed { index, point ->
            val x = size.width * index / maxOf(1, points.lastIndex)
            val y = if (range == 0L) size.height / 2 else size.height * (1f - (point.value - low).toFloat() / range)
            Offset(x, y)
        }
        // Ordinates equal the observations; no invented extrema between dates.
        val slopes=FloatArray(coords.size) { i ->
            val left=coords[i].y-coords[(i-1).coerceAtLeast(0)].y
            val right=coords[(i+1).coerceAtMost(coords.lastIndex)].y-coords[i].y
            if(left*right<=0f) 0f else 2f*left*right/(left+right)
        }
        val path = Path().apply {
            moveTo(coords[0].x, coords[0].y)
            // Monotone Hermite tangents preserve each observation and flatten at extrema.
            for (index in 1..coords.lastIndex) {
                val a = coords[index - 1]
                val b = coords[index]
                val dx=(b.x-a.x)/3f
                cubicTo(a.x+dx, a.y+slopes[index-1]/3f, b.x-dx, b.y-slopes[index]/3f, b.x, b.y)
            }
        }
        val line = Stroke(2.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outer = 4.dp.toPx()
        val inner = 1.6.dp.toPx()
        val area = Path().apply {
            addPath(path)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }
        val wash = Brush.verticalGradient(listOf(s.blue.copy(.28f), s.blue.copy(.00f)))
        val edge=Brush.horizontalGradient(0f to s.blue.copy(.24f),.09f to s.blue,.91f to s.blue,1f to s.blue.copy(.55f))
        onDrawBehind {
            // Reveal the observed path rather than synthesizing intermediate financial data.
            val visible = if (tracking) 1f else Motion.EnterEase.transform(chartReveal.value)
            clipRect(right = size.width * visible + outer) {
                if (coords.size > 1) drawPath(area, wash)
                drawPath(path, edge, style = line)
            }
            val v = visualSelection.value.coerceIn(0f, coords.lastIndex.toFloat())
            val index = v.toInt()
            val ratio = v - index
            val a = coords[index]
            val b = coords[(index + 1).coerceAtMost(coords.lastIndex)]
            val t=ratio
            val u=1f-t
            val dot=Offset(a.x+(b.x-a.x)*t,
                u*u*u*a.y+3*u*u*t*(a.y+slopes[index]/3f)+3*u*t*t*(b.y-slopes[(index+1).coerceAtMost(coords.lastIndex)]/3f)+t*t*t*b.y)
            val markerAlpha = if (tracking) 1f else Motion.smooth((visible - .8f) / .2f)
            if (showGuide) {
                drawLine(s.blue.copy(alpha=.38f*markerAlpha),Offset(dot.x,0f),Offset(dot.x,size.height),1.dp.toPx())
                drawCircle(s.blue.copy(alpha=.15f*markerAlpha),outer*2.4f,dot)
            }
            drawCircle(s.blue.copy(alpha = markerAlpha), outer, dot)
            drawCircle(s.card.copy(alpha = markerAlpha), inner, dot)
        }
    })
}
