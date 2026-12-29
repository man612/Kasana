package id.lajur.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// The date axis is supplied by the caller. In particular, vehicle overrides
// can be irregularly spaced and must not be stretched into uniform months.
internal data class ProjectionSample(val fraction:Float,val value:Long,val label:String)

internal fun nearestProjection(points:List<ProjectionSample>,position:Float):Int =
    points.indices.minBy { abs(points[it].fraction-position) }

@Composable
internal fun ProjectionChart(points:List<ProjectionSample>,initial:Int,tag:String,fitRange:Boolean=false) {
    if(points.isEmpty()) return
    val s=style
    var index by remember(points) { mutableIntStateOf(initial.coerceIn(points.indices)) }
    val current=points[index]
    val peak=remember(points){points.maxOf{it.value}.coerceAtLeast(1)}
    val floor=remember(points,fitRange){
        if(fitRange)points.minOf{it.value}.takeIf{it<peak}?:0L else 0L
    }
    if(fitRange)Label(s("Skala ","Scale ")+s.money(floor)+" – "+s.money(peak),12,color=s.muted)
    val reveal=rememberReveal(points,Motion.ChartDuration)
    val marker=androidx.compose.animation.core.animateFloatAsState(
        if(index==initial) 1f else 0f,
        if(LocalReducedMotion.current) androidx.compose.animation.core.snap()
        else Motion.projectionSpring(),label="Projection origin")
    @Composable fun Step(delta:Int) {
        val available=index+delta in points.indices
        val title=if(delta<0)s("Titik sebelumnya","Previous point") else s("Titik berikutnya","Next point")
        Box(Modifier.size(48.dp).testTag(tag+if(delta<0)"-prev" else "-next").semantics {
            contentDescription=title
            role=Role.Button
        }.motionClick(enabled=available) { index=(index+delta).coerceIn(points.indices) }
            .padding(LajurSpacing.space(5)).background(s.field,CircleShape),contentAlignment=Alignment.Center) {
            val ink=if(available)s.text else s.muted.copy(alpha=.36f)
            Canvas(Modifier.size(16.dp)) {
                val turn=delta*size.width*.15f
                for(side in listOf(-1,1)) drawLine(ink,
                    Offset(center.x-turn,center.y+side*size.height*.30f),
                    Offset(center.x+turn,center.y),1.7.dp.toPx(),StrokeCap.Round)
            }
        }
    }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Step(-1)
        Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally) {
            Label(current.label,12,color=s.muted,modifier=Modifier.testTag("$tag-label"))
            FittedRollingMoney(current.value,21,s.blue,align=androidx.compose.ui.text.style.TextAlign.Center)
        }
        Step(1)
    }
    Canvas(Modifier.fillMaxWidth().height(108.dp).testTag(tag)
        .semantics {
            stateDescription=current.label+" · "+s.money(current.value)
            progressBarRangeInfo=ProgressBarRangeInfo(index.toFloat(),0f..points.lastIndex.toFloat(),
                (points.size-2).coerceAtLeast(0))
            setProgress { requested ->
                if(!requested.isFinite()) false else {
                    val next=kotlin.math.round(requested).toInt().coerceIn(points.indices)
                    val changed=index!=next
                    index=next
                    changed
                }
            }
        }
        .pointerInput(points) {
            val pad=9.dp.toPx()
            detectTapGestures { index=nearestProjection(points,(it.x-pad)/(size.width-2*pad).coerceAtLeast(1f)) }
        }
        .pointerInput(points) {
            val pad=9.dp.toPx()
            detectHorizontalDragGestures { change,_ ->
                index=nearestProjection(points,(change.position.x-pad)/(size.width-2*pad).coerceAtLeast(1f))
                change.consume()
            }
        }) {
        val pad=9.dp.toPx()
        val bottom=size.height-pad
        val w=(size.width-2*pad).coerceAtLeast(1f)
        fun pos(p:ProjectionSample)=Offset(pad+w*p.fraction,bottom-(bottom-pad)*((p.value-floor).toDouble()/(peak-floor)).toFloat())
        val progress=Motion.smooth(reveal.value).coerceIn(0f,1f)
        repeat(3) {
            val y=pad+it*(bottom-pad)*.5f
            drawLine(s.muted.copy(alpha=.14f),Offset(pad,y),Offset(pad+w,y),1.dp.toPx())
        }
        val first=pos(points.first())
        val line=Path().apply {
            moveTo(first.x,first.y)
            for(i in 1..points.lastIndex) { val p=pos(points[i]);lineTo(p.x,p.y) }
        }
        clipRect(right=pad+w*progress+2.dp.toPx()) {
            val fill=Path().apply {
                addPath(line)
                lineTo(pos(points.last()).x,bottom)
                lineTo(first.x,bottom)
                close()
            }
            drawPath(fill,Brush.verticalGradient(listOf(s.blue.copy(.28f),s.blue.copy(0f)),pad,bottom))
            drawPath(line,s.blue,style=Stroke(2.2.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
        }
        val pt=pos(current)
        if(progress>=current.fraction) {
            drawLine(s.blue.copy(.42f),Offset(pt.x,pad),Offset(pt.x,bottom),1.dp.toPx())
            drawCircle(s.blue.copy(.18f),(7+marker.value*2).dp.toPx(),pt)
            drawCircle(s.blue,4.5.dp.toPx(),pt)
            drawCircle(s.sheetCard,2.dp.toPx(),pt)
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
        Label(points.first().label,11,color=s.muted)
        if(points.size>1) Label(points.last().label,11,color=s.muted)
    }
}
