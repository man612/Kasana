package lajur.studio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import lajur.kit.*
import kotlin.math.*

/** Immutable observations from the caller. No interpolation or future samples. */
data class BalancePoint(val label:String,val balance:Long)

@Composable fun BalanceFolio(
    balance:Long, change:Long, observations:List<BalancePoint>, hidden:Boolean,
    onOpen:()->Unit,modifier:Modifier=Modifier
) {
    val theme=t
    var active by remember(observations,hidden){mutableIntStateOf(observations.lastIndex)}
    var preview by remember(observations,hidden){mutableIntStateOf(-1)}
    val selected=if(preview in observations.indices)preview else active
    val reading=selected in observations.indices && selected!=observations.lastIndex && !hidden
    val value=if(reading)observations[selected].balance else balance
    Box(modifier.fillMaxWidth()){
        Column(Modifier.fillMaxWidth().clip(Recess(false,theme.radius)).background(theme.surface)
            .background(Brush.radialGradient(listOf(theme.lavender.copy(.13f),Color.Transparent),Offset.Zero,860f))
            .padding(horizontal=18.dp,vertical=16.dp)) {
            StudioText(if(reading)"Saldo · "+observations[selected].label else "Total saldo",TypeRole.Body,color=theme.dim)
            DisplayBalance(if(hidden)"••••••" else money(value),theme.ink,theme.ink,Modifier.padding(end=48.dp))
            if(hidden)StudioText("Saldo dan grafik disembunyikan",TypeRole.Note,color=theme.dim)
            else {
                if(reading)StudioText("Geser ke ujung kanan untuk hari ini",TypeRole.Note,color=theme.dim)
                else StudioText((if(change>0)"+" else "")+money(change)+"  ·  bulan ini",TypeRole.Note,
                    color=if(change>0)theme.positive else if(change<0)theme.danger else theme.dim)
                if(observations.size>1) {
                    Spacer(Modifier.height(10.dp))
                    val count=observations.lastIndex
                    val min=observations.minOf{it.balance}.toDouble()
                    val range=observations.maxOf{it.balance}.toDouble()-min
                    LajurMagnet(active.toFloat()/count,count,{ active=(it*count).roundToInt() },
                        Modifier.fillMaxWidth().semantics {
                            contentDescription="Tren saldo"
                            stateDescription=observations[selected].label+", "+money(value)
                        }) { pos,pressed->
                        SideEffect { preview=if(pressed)(pos*count).roundToInt() else -1 }
                        Canvas(Modifier.fillMaxWidth().height(78.dp)) {
                            val w=size.width
                            val h=size.height
                            val pad=5.dp.toPx()
                            val points=observations.mapIndexed{i,o->
                                val y=if(range==0.0).5f else ((o.balance-min)/range).toFloat()
                                Offset(pad+(w-2*pad)*i/count,h-pad-(h-2*pad)*y)
                            }
                            val edge=Path().apply{points.forEachIndexed{i,p->if(i==0)moveTo(p.x,p.y)else lineTo(p.x,p.y)}}
                            val area=Path().apply{addPath(edge);lineTo(w-pad,h);lineTo(pad,h);close()}
                            drawPath(area,Brush.verticalGradient(listOf(theme.lavender.copy(.38f),Color.Transparent)))
                            clipPath(area){
                                for(i in 1..19)translate(top=i*4.dp.toPx()){
                                    drawPath(edge,theme.lavender.copy(.13f),style=Stroke(.65.dp.toPx()))
                                }
                            }
                            drawPath(edge,theme.lavender,style=Stroke(2.4.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
                            val p=points[if(pressed)(pos*count).roundToInt() else active]
                            if(pressed||reading)drawLine(theme.ink.copy(.4f),Offset(p.x,0f),Offset(p.x,h),1.dp.toPx())
                            drawCircle(theme.lavender,pad,p)
                            drawCircle(theme.surface,pad*.54f,p)
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd)){
            StudioButton("Buka akun",Symbol.Up,onOpen,theme.accent,theme.canvas,54)
        }
    }
}

@Composable fun InsightTile(
    title:String,amount:String,caption:String,onOpen:()->Unit,modifier:Modifier=Modifier,
    illustration:@Composable ()->Unit
) {
    StudioCard(modifier.lajurClick(onClick=onOpen)){
        Column(Modifier.padding(14.dp)){
            Row(verticalAlignment=Alignment.CenterVertically){
                StudioText(title,TypeRole.Note,Modifier.weight(1f),t.dim)
                StudioIcon(Symbol.Up,t.dim,16)
            }
            Spacer(Modifier.height(6.dp))
            StudioText(amount,TypeRole.Heading)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.Bottom,horizontalArrangement=Arrangement.spacedBy(4.dp)){
                StudioText(caption,TypeRole.Small,Modifier.weight(1f).padding(bottom=3.dp),t.dim)
                illustration()
            }
        }
    }
}
