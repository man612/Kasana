package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// The same attributed cash-flow legs as the summary. The curve starts at
// zero and ends at the displayed net, never at the account balance.
@Composable
internal fun JournalPulse(result:JournalResult): Unit = LajurSlot(UiPart.Activity) {
    val s=style
    val data=remember(result) {
        val days=result.groups.toSortedMap()
        var cumulative=0.0
        val first=days.firstKey().toEpochDay()-1
        listOf(0L to 0.0)+days.map { (date,entries) ->
            for(row in entries) if(row.isCashFlow) cumulative+=result.contributions.getValue(row.id).toDouble()
            (date.toEpochDay()-first) to cumulative
        }
    }
    val progress=rememberReveal(data, Motion.ChartDuration)
    val description=s("Masuk ","Income ")+s.money(result.income)+s(", keluar ",", spending ")+s.money(result.expense)
    val tone=when { result.net>0 -> s.green; result.net<0 -> s.red; else -> s.muted }
    val height=34.dp
    Spacer(Modifier.fillMaxWidth().height(height).semantics { contentDescription=description }.drawWithCache {
        val low=data.minOf { it.second }
        val span=data.maxOf { it.second }-low
        val path=Path()
        val inset=3.dp.toPx()
        val points=data.map { (day,amount) ->
            val x=inset+(size.width-2*inset)*day/data.last().first
            val y=if(span==0.0)size.height/2 else size.height-inset-(size.height-2*inset)*((amount-low)/span).toFloat()
            Offset(x,y)
        }
        path.moveTo(points.first().x,points.first().y)
        points.zipWithNext { a,b ->
            val middle=(a.x+b.x)*.5f
            path.cubicTo(middle,a.y,middle,b.y,b.x,b.y)
        }
        val fill=Path().apply {
            addPath(path)
            lineTo(points.last().x,size.height)
            lineTo(inset,size.height)
            close()
        }
        val shade=Brush.verticalGradient(listOf(tone.copy(.23f),tone.copy(0f)))
        val stroke=Stroke(1.6.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round)
        onDrawBehind {
            clipRect(right=size.width*Motion.smooth(progress.value)) {
                drawPath(fill,shade)
                drawPath(path,tone,style=stroke)
                drawCircle(tone,inset,points.last())
            }
        }
    })
}

// Rounded thermal paper with a cut edge and real holes at the tear seam.
// Cache the contour and grain so the sheet can move without regenerating it.
internal fun Modifier.receiptPaper(s:Style,sideCuts:Boolean=true)=drawWithCache {
    val w=size.width
    val h=size.height
    val radius=minOf(17.dp.toPx(),w/2,h/2)
    val notch=6.dp.toPx()
    val y=(h-61.dp.toPx()).coerceAtLeast(radius+notch)
    val zig=3.dp.toPx()
    val steps=(w/10.dp.toPx()).toInt().coerceAtLeast(1)
    val paper=Path().apply {
        moveTo(0f,radius)
        quadraticTo(0f,0f,radius,0f)
        lineTo(w-radius,0f)
        quadraticTo(w,0f,w,radius)
        if(sideCuts){
            lineTo(w,y-notch)
            cubicTo(w-notch*1.34f,y-notch,w-notch*1.34f,y+notch,w,y+notch)
        }
        lineTo(w,h-zig)
        for(i in steps downTo 1) {
            lineTo(w*(i-.5f)/steps,h)
            lineTo(w*(i-1)/steps,h-zig)
        }
        if(sideCuts){
            lineTo(0f,y+notch)
            cubicTo(notch*1.34f,y+notch,notch*1.34f,y-notch,0f,y-notch)
        }
        close()
    }
    val ink=s.card
    val fibers=Path()
    val random=kotlin.random.Random(211)
    repeat((size.width*size.height/(density*density*32f)).toInt().coerceAtMost(3000)) {
        val x=random.nextFloat()*w
        val y=random.nextFloat()*h
        fibers.moveTo(x,y)
        fibers.lineTo(x+1.2f*density,y+.18f*density)
    }
    onDrawBehind {
        drawPath(paper,ink)
        clipPath(paper) {
            drawPath(fibers,s.text.copy(.045f),style=Stroke(.54.dp.toPx()))
            drawPath(paper,s.text.copy(.18f),style=Stroke(1.4.dp.toPx()))
        }
    }
}
