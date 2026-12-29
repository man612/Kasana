package id.lajur.lab

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt
import kotlin.math.roundToLong

internal fun Style.elapsedMonths(month:Int):String = when {
    month==0 -> invoke("Sekarang","Now")
    else -> listOfNotNull((month/12).takeIf{it>0}?.let{it.toString()+invoke(" th"," yr")},
        (month%12).takeIf{it>0}?.let{it.toString()+invoke(" bln"," mo")}).joinToString(" ")
}

// The path only changes when the series, reference or size changes. Scrubbing
// reads the cursor at draw time, leaving vertical drags to the parent sheet.
@Composable internal fun ProjectionTrace(
    tag:String, points:List<Double>, title:String, reference:Double?=null, breakdown:(@Composable (Int)->Unit)?=null
){
    if(points.isEmpty() || style.masked)return
    val s=style
    val last=points.lastIndex
    var cursor by remember(tag,last){mutableIntStateOf(last)}
    val low=remember(points){minOf(0.0,points.min())}
    val high=remember(points,reference){maxOf(1.0,points.max(),reference?:0.0)}
    val value=s.money(points[cursor].roundToLong())
    val time=if(last==0)s("Bulan 0","Month 0")else s.elapsedMonths(cursor)
    fun select(raw:Float):Boolean{
        val i=raw.roundToInt().coerceIn(0,last)
        if(i==cursor)return false
        cursor=i
        return true
    }
    if(last>0)Row(Modifier.fillMaxWidth(),verticalAlignment=androidx.compose.ui.Alignment.CenterVertically){
        PeriodStep(false,s("Tahun sebelumnya","Previous year"),Modifier.testTag(tag+"-prev"),cursor>0){
            select(((cursor-1)/12*12).toFloat())
        }
        Label(time,15,true,modifier=Modifier.weight(1f).testTag(tag+"-time"),align=androidx.compose.ui.text.style.TextAlign.Center)
        PeriodStep(true,s("Tahun berikutnya","Next year"),Modifier.testTag(tag+"-next"),cursor<last){
            select(((cursor/12+1)*12).toFloat())
        }
    }
    ValuePair(value,Modifier.fillMaxWidth().testTag(tag+"-readout"),size=16){Label(if(last==0)time else title,13,true)}
    Box(Modifier.fillMaxWidth().height(146.dp).testTag(tag)
        .semantics{
            contentDescription=title
            stateDescription="$time · $value"
            if(last>0){
                progressBarRangeInfo=ProgressBarRangeInfo(cursor.toFloat(),0f..last.toFloat(),last-1)
                setProgress{select(it)}
            }
        }
        .padding(LajurSpacing.compact)
        .pointerInput(tag,points){detectTapGestures{select(it.x/size.width.coerceAtLeast(1)*last)}}
        .pointerInput(tag,points){detectHorizontalDragGestures{p,_->
            select(p.position.x/size.width.coerceAtLeast(1)*last)
        }}
        .drawWithCache {
            fun x(i:Int)=if(last==0)size.width/2 else size.width*i/last
            fun y(v:Double)=size.height*(1-(v-low)/(high-low)).toFloat()
            val path=Path().apply{
                moveTo(x(0),y(points.first()))
                for(i in 1..last)lineTo(x(i),y(points[i]))
            }
            val area=Path().apply{
                addPath(path)
                lineTo(x(last),size.height)
                lineTo(x(0),size.height)
                close()
            }
            val fill=Brush.verticalGradient(listOf(s.blue.copy(.28f),s.blue.copy(0f)))
            val dash=PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(),4.dp.toPx()))
            onDrawBehind {
                repeat(4){i->
                    val h=size.height*i/3
                    drawLine(s.muted.copy(.15f),Offset(0f,h),Offset(size.width,h),1.dp.toPx())
                }
                drawPath(area,fill)
                if(reference!=null)drawLine(s.muted,Offset(0f,y(reference)),Offset(size.width,y(reference)),1.dp.toPx(),pathEffect=dash)
                if(low<0)drawLine(s.red,Offset(0f,y(0.0)),Offset(size.width,y(0.0)),1.dp.toPx())
                drawPath(path,s.blue,style=Stroke(2.2.dp.toPx()))
                val center=Offset(x(cursor),y(points[cursor]))
                drawLine(s.muted,Offset(center.x,0f),Offset(center.x,size.height),1.dp.toPx())
                drawCircle(s.blue.copy(.22f),9.dp.toPx(),center)
                drawCircle(s.text,4.5.dp.toPx(),center)
                drawCircle(s.blue,2.5.dp.toPx(),center)
            }
        })
    if(last>0)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        Label(s.elapsedMonths(0),12,color=s.muted)
        Label(s.elapsedMonths(last),12,color=s.muted)
    }
    breakdown?.invoke(cursor)
}
