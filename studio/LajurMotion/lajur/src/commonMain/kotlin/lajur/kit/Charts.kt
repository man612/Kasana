package lajur.kit

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.focus.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlin.math.*

/** Shared horizontal inspection. Charts follow the finger and settle on the nearest observation. */
@Composable private fun Tracker(
    count:Int, index:Int, onSelect:(Int)->Unit, label:String, modifier:Modifier,
    content:@Composable BoxScope.(Float,Boolean)->Unit
) {
    if(count==0)return
    val last=(count-1).coerceAtLeast(1)
    val zeroProjection=motion.copy(projectionMs=0)
    LajurMotion(zeroProjection) {
        LajurMagnet(index.coerceIn(0,count-1).toFloat()/last,last,
            {onSelect((it*last).roundToInt().coerceIn(0,count-1))},
            modifier.semantics { contentDescription=label }) { x,down ->
            content(x*(count-1),down)
        }
    }
}

@Composable fun <T> LajurPeople(
    members:List<T>, index:Int, onSelect:(Int)->Unit, label:String,
    modifier:Modifier=Modifier, avatar:@Composable (T,Float)->Unit
) {
    Tracker(members.size,index,onSelect,label,modifier.padding(horizontal=24.dp)) { pos,_ ->
        BoxWithConstraints(Modifier.fillMaxWidth().height(82.dp),contentAlignment=Alignment.CenterStart) {
            val span=maxWidth
            members.forEachIndexed { i,member ->
                val center=if(members.size==1) span/2 else span*i/members.lastIndex
                val w=(1-abs(pos-i)).coerceIn(0f,1f)
                Box(Modifier.offset(x=center-24.dp,y=(-7).dp*w).size(48.dp).zIndex(w)
                    .scale(.9f+w*.23f),contentAlignment=Alignment.Center) { avatar(member,w) }
            }
        }
    }
}

@Composable fun LajurChartPicker(
    values:List<Long>, index:Int, onSelect:(Int)->Unit, modifier:Modifier=Modifier,
    label:String="Grafik", prefix:String="", axis:(Int)->String={ (it+1).toString() }
) {
    if(values.isEmpty())return
    val maxV=values.maxOrNull()!!.coerceAtLeast(0)
    val minV=values.minOrNull()!!.coerceAtMost(0)
    val span=(maxV.toDouble()-minV.toDouble()).coerceAtLeast(1.0)
    val base=(maxV.toDouble()/span).toFloat()
    val c=palette
    val s=motion
    val indexSafe=index.coerceIn(values.indices)
    Tracker(values.size,indexSafe,onSelect,"$label, ${axis(indexSafe)}, $prefix${groupedNumber(values[indexSafe])}",
        modifier.padding(horizontal=16.dp)) { pos,held ->
        val k by fraction(held)
        val i=pos.roundToInt().coerceIn(values.indices)
        BoxWithConstraints(Modifier.fillMaxWidth().height(188.dp)) {
            val w=maxWidth
            val step=w/max(1,values.lastIndex)
            val bar=minOf(22.dp,step*.66f)
            val x=if(values.size==1)w/2 else step*pos
            val tip=minOf(w,136.dp)
            Box(Modifier.offset(x=(x-tip/2).coerceIn(0.dp,w-tip)).width(tip).height(42.dp)
                .alpha(k.coerceIn(0f,1f)).background(c.surface,pillShape),contentAlignment=Alignment.Center) {
                if(held || k>.01f)Caption(prefix+groupedNumber(values[i]),size=15,lines=1)
            }
            values.forEachIndexed { j,v ->
                val weight=(1-abs(j-pos)).coerceIn(0f,1f)
                val top=if(values.size==1) w/2 else step*j
                val lift by animateFloatAsState(weight*k,s.settle(),label="Bar")
                val h=96.dp*(abs(v.toDouble())/span).toFloat()+8.dp*lift.coerceAtLeast(0f)+3.dp
                Box(Modifier.offset(x=top-bar/2,y=58.dp+96.dp*base-if(v>=0)h else 0.dp)
                    .width(bar).height(h).background(lerp(c.surface,c.accent,weight),RoundedCornerShape(6.dp)))
                if(step>=32.dp || i==j) Box(Modifier.offset(x=top-20.dp,y=166.dp).width(40.dp),contentAlignment=Alignment.Center) {
                    Caption(axis(j),color=if(i==j)c.accent else c.hint,size=11,lines=1)
                }
            }
        }
    }
}

@Composable fun LajurLineChart(
    values:List<Long>, index:Int, onSelect:(Int)->Unit, modifier:Modifier=Modifier,
    label:String="Arus kas", prefix:String="", axis:(Int)->String={ (it+1).toString() }
) {
    if(values.isEmpty())return
    val minV=values.minOrNull()!!.toDouble()
    val span=(values.maxOrNull()!!.toDouble()-minV).coerceAtLeast(1.0)
    val c=palette
    val at=index.coerceIn(values.indices)
    Tracker(values.size,at,onSelect,"$label, ${axis(at)}, $prefix${groupedNumber(values[at])}",
        modifier.padding(horizontal=12.dp)) { pos,held ->
        val i=pos.roundToInt().coerceIn(values.indices)
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Caption(axis(i),Modifier.weight(1f),c.hint,14)
                Caption(prefix+groupedNumber(values[i]),lines=1)
            }
            Canvas(Modifier.fillMaxWidth().height(126.dp).padding(vertical=12.dp)) {
                val end=values.lastIndex
                val rtl=layoutDirection==LayoutDirection.Rtl
                fun point(j:Int):Offset {
                    val f=if(end==0).5f else j.toFloat()/end
                    return Offset(size.width*(if(rtl)1-f else f),
                        size.height*(1-((values[j]-minV)/span).toFloat()))
                }
                for(j in 1..end)drawLine(if(j<=pos)c.accent else c.hint,point(j-1),point(j),2.dp.toPx(),StrokeCap.Round)
                val low=floor(pos).toInt().coerceIn(0,end)
                val spot=androidx.compose.ui.geometry.lerp(point(low),point(min(end,low+1)),pos-low)
                drawLine(c.hint,spot,Offset(spot.x,size.height),1.dp.toPx())
                drawCircle(c.accent.copy(alpha=.2f),(if(held)12 else 8).dp.toPx(),spot)
                drawCircle(c.accent,5.dp.toPx(),spot)
            }
        }
    }
}
