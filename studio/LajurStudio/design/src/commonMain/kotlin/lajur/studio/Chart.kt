package lajur.studio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import lajur.kit.LajurMagnet

/** Null deliberately hides all progress, including the length of the arc. */
@Composable fun Orbit(progress:Float?, shift:Float, modifier:Modifier=Modifier) {
    val theme=t
    Box(modifier,contentAlignment=Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val r=min(size.width,size.height)*.344f
            val rect=Rect(center,r)
            val track=Stroke(r*.255f,cap=StrokeCap.Round)
            drawCircle(theme.raised,r,style=track)
            rotate(shift*19f) {
                for(i in 0 until 40) {
                    rotate(i*9f) {
                        drawLine(theme.dim.copy(.6f),center-Offset(0f,r*1.2f),center-Offset(0f,r*(if(i%5==0)1.4f else 1.27f)),1.2.dp.toPx())
                    }
                }
            }
            progress?.let {
                val arc=it.coerceIn(0f,1f)*360f
                val colors=listOf(theme.accent,theme.lavender,theme.peach,theme.accent)
                for(i in 0..3) {
                    val sweep=(arc-i*90f).coerceIn(0f,90f)
                    if(sweep>0)drawArc(colors[i],i*90f-80f,max(1f,sweep-20f),false,rect.topLeft,rect.size,style=track)
                }
            }
        }
        StudioIcon(Symbol.Brand,theme.ink,28)
    }
}

internal fun weekName(i:Int)=when(i){6->"Pekan ini";5->"Pekan lalu";else->"${6-i} pekan lalu"}

/** The seven columns run from oldest to newest. Selection is controlled by the caller. */
@Composable fun CapsuleChart(weeks:List<Long>,selected:Int,onSelect:(Int)->Unit,modifier:Modifier=Modifier,periodLabel:(Int)->String=::weekName,title:String="Pengeluaran") {
    require(weeks.size==7 && selected in 0..6 && weeks.all{it>=0L})
    val peak=weeks.max().coerceAtLeast(1L)
    val theme=t
    LajurMagnet(selected/6f,6,{onSelect((it*6).roundToInt())},modifier.fillMaxWidth().semantics {
        contentDescription=title
        stateDescription=periodLabel(selected)+", "+money(weeks[selected])
    }) { position, pressed ->
        val focus=if(pressed)(position*6).roundToInt() else selected
        Column(verticalArrangement=Arrangement.spacedBy(10.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                StudioText(title,TypeRole.Name,Modifier.weight(1f))
                StudioText(periodLabel(focus),TypeRole.Note,Modifier.background(theme.accent.copy(.1f),CircleShape).padding(horizontal=12.dp,vertical=6.dp),theme.accent)
            }
            StudioText(money(weeks[focus]),TypeRole.Title)
            Canvas(Modifier.fillMaxWidth().height(108.dp)){
                val w=size.width/7
                val bar=w*.67f
                val h=size.height
                val round=CornerRadius(bar/2)
                val notch=Path()
                for(i in 0..6) {
                    val accent=if(i==focus)theme.accent else Color(0xff676571)
                    val x=bar/2+(size.width-bar)*i/6f
                    val rect=Rect(x-bar/2,0f,x+bar/2,h)
                    drawRoundRect(theme.raised,rect.topLeft,rect.size,round)
                    notch.reset()
                    notch.addRoundRect(RoundRect(rect,round))
                    clipPath(notch) {
                        var y=0f
                        while(y<h+bar) {
                            drawLine(theme.ink.copy(.09f),Offset(rect.left,y),Offset(rect.right,y-bar),1.dp.toPx())
                            y+=6.dp.toPx()
                        }
                        val amount=h*weeks[i].toFloat()/peak
                        if(amount>0) {
                            val top=h-amount
                            drawRoundRect(Brush.verticalGradient(listOf(accent,lerp(accent,Color.Black,.32f)),top,h),
                                Offset(rect.left,top),Size(bar,amount),round)
                            if(i==focus && amount>bar)drawCircle(Color.Black,bar*.105f,Offset(x,top+bar/2))
                        }
                    }
                }
            }
            Canvas(Modifier.fillMaxWidth().height(5.dp)) {
                val w=size.width/7*.67f
                for(i in 0..6)drawCircle(theme.dim.copy(.46f),2.dp.toPx(),Offset(w/2+(size.width-w)*i/6f,center.y))
                drawRoundRect(theme.accent,Offset(w/2+(size.width-w)*position-7.dp.toPx(),0f),Size(14.dp.toPx(),size.height),CornerRadius(size.height))
            }
        }
    }
}
