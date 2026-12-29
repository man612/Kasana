package lajur.motion

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlin.math.*

val Paper=Color(0xFFF3F4EE)
val Mint=Color(0xFFBFF58C)
val Ink=Color(0xFF101210)
val Tile=Color(0xFF303433)
val Fog=Color(0xFFBAC1BB)
val Coral=Color(0xFFFF957F)
val Sky=Color(0xFFADC8FF)
private val background=Color(0xFF1C201F)

@Immutable data class Touch(val x:Float=.5f,val y:Float=.5f,val force:Float=0f,
    val origin:Float=0f,val target:Float=1f,val grab:Int=0,val slot:Int=2,val reverse:Boolean=false,val tracking:Boolean=false,
    val order:List<Int> = listOf(0,1,2)) {
    fun committedOrder() = order.toMutableList().apply { add(slot,removeAt(grab)) }.toList()
}
@Composable fun MotionStage(cue:Cue,modifier:Modifier=Modifier,
    touch:()->Touch={Touch()},blur:Boolean=true,progress:()->Float) {
    val measure=rememberTextMeasurer(cacheSize=100)
    val layers=List(6){rememberGraphicsLayer()}
    Canvas(modifier.graphicsLayer {
        clip=true
        if(cue==Cue.Tilt) {
            val u=touch()
            val phase=progress()
            val a=phase.pulse()*(1-u.force)
            rotationY=13*((u.x-.5f)*2*u.force+sin(phase*6.28f)*a)
            rotationX=-12*((u.y-.5f)*2*u.force+cos(phase*6.28f)*a)
            cameraDistance=14f*density
        }
    }) {
        val factor=min(size.width/320f,size.height/216f)
        if (factor>0f) {
            val c= center
            translate(c.x-factor*160f,c.y-factor*108f) {
                scale(factor,factor,Offset.Zero) {
                    Stage(this,measure,layers,blur,progress().unit(),touch()).render(cue)
                }
            }
        }
    }
}

internal class Stage(var g:DrawScope,val tm:TextMeasurer,val layers:List<GraphicsLayer>,
    val blur:Boolean,val t:Float,val touch:Touch) {
    val q=t.ease()
    val s=symmetric.transform(t)
    val b=t.pop()
    val u=touch
    val selected=mix(u.origin,u.target,q)
    var layerIndex=0
    fun rect(x:Float,y:Float,w:Float,h:Float,r:Float=14f,c:Color=Tile,a:Float=1f,edge:Float=0f) {
        if(w>0 && h>0 && a>0)g.drawRoundRect(c,Offset(x,y),Size(w,h),CornerRadius(min(r,min(w,h)/2)),alpha=a.unit(),style=if(edge>0)Stroke(edge) else Fill)
    }
    fun dot(x:Float,y:Float,r:Float,c:Color=Mint,a:Float=1f) {
        if (r>0 && a>0)g.drawCircle(c,r,Offset(x,y),a.unit())
    }
    fun line(x:Float,y:Float,xx:Float,yy:Float,w:Float=2f,c:Color=Paper,a:Float=1f) {
        if(a>0) g.drawLine(c,Offset(x,y),Offset(xx,yy),w,StrokeCap.Round,alpha=a.unit())
    }
    fun arc(x:Float,y:Float,r:Float,start:Float,angle:Float,w:Float,c:Color=Mint,a:Float=1f) {
        if(a>0) g.drawArc(c,start,angle,false,Offset(x-r,y-r),Size(r*2,r*2),alpha=a.unit(),style=Stroke(w,cap=StrokeCap.Round))
    }
    fun label(v:String,x:Float,y:Float,px:Int=15,c:Color=Paper,a:Float=1f,align:Int=0,bold:Boolean=true,brush:Brush?=null) {
        if(a<=0 || v.isEmpty()) return
        val layout=tm.measure(v, TextStyle(fontSize=px.sp,fontWeight=if(bold)FontWeight.SemiBold else FontWeight.Normal),
            softWrap=false,density=Density(1f),constraints=Constraints(maxWidth=1000))
        val offset=Offset(x-layout.size.width*(align+1)/2f,y-layout.size.height/2f)
        if(brush!=null)g.drawText(layout,brush,offset,alpha=a.unit())
        else g.drawText(layout,c,offset,alpha=a.unit())
    }
    fun txt(v:String,x:Float,y:Float,px:Int=14,c:Color=Paper,a:Float=1f)=label(v,x,y,px,c,a,-1)
    fun scaleAt(x:Float,y:Float,z:Float,block:()->Unit) {
        if(z>.001f)g.scale(z,z,Offset(x,y)){block()}
    }
    fun spin(x:Float,y:Float,z:Float,block:()->Unit)=g.rotate(z,Offset(x,y)){block()}
    // Crop before filtering, reuse each graphics layer once per frame.
    fun soft(x:Float,y:Float,w:Float,h:Float,r:Float,block:()->Unit) {
        if(!blur || r<.24f || layerIndex>=layers.size){block();return}
        val layer=layers[layerIndex++]
        val previous=g
        with(previous) { layer.record(size=IntSize(w.toInt(),h.toInt())) {
            g=this
            try { translate(-x,-y){block()} } finally {g=previous}
        } }
        layer.renderEffect=BlurEffect(r,r,TileMode.Decal)
        g.translate(x,y){drawLayer(layer)}
    }
    fun tick(x:Float,y:Float,p:Float=1f,c:Color=Ink,z:Float=1f) {
        val h=p.part(0f,.35f)
        val j=p.part(.35f,1f)
        if(h>0) line(x-8*z,y,x+(-8+5*h)*z,y+5*h*z,2.6f*z,c)
        if(j>0) line(x-3*z,y+5*z,x+(-3+12*j)*z,y+(5-11*j)*z,2.6f*z,c)
    }
    fun sparkle(x:Float,y:Float,p:Float,dist:Float,col:Color,n:Int=8) {
        repeat(n){ i->
            val phase=(i*2*PI/n).toFloat()
            val rad=dist*(.4f+.6f*p.ease())
            dot(x+cos(phase)*rad,y+sin(phase)*rad,(if(i%2==0)2.4f else 1.5f)*p.pulse(),col)
        }
    }
    fun pill(v:String,y:Float=108f,w:Float=162f,col:Color=Mint) {
        rect(160-w/2,y-22,w,44f,22f,col)
        label(v,160f,y,15,Ink)
    }
    fun row(y:Float,name:String,value:String,color:Color=Mint,x:Float=30f,a:Float=1f) {
        rect(x,y-22,260f,44f,13f,Tile,a)
        dot(x+22,y,5f,color,a)
        txt(name,x+38,y,14,Paper,a)
        label(value,x+242,y,14,color,a,1)
    }
    fun glint(p:Float)=Brush.linearGradient(listOf(Fog,Fog,Paper,Mint,Fog,Fog),Offset(p*420-280,0f),Offset(p*420-60,0f))
    fun render(c:Cue) {
        when(c.group){
            Family.Money,Family.Text -> type(c)
            Family.Surface -> surface(c)
            Family.Control -> control(c)
            Family.Feed -> feed(c)
            Family.Feedback -> feedback(c)
            Family.Extra -> extra(c)
        }
    }
}
