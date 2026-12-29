package lajur.motion

import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.*

/** Coordinates in bar units. Keeps velocity when the pointer reverses mid-flight. */
class ChartPicker(initial:Float=0f, visible:Float=0f) {
    var position=initial.coerceIn(0f,6f)
        private set
    var reveal=visible.unit()
        private set
    private var velocity=0f
    private var goal=position
    private var held=true
    private var remaining=0f
    private var magnet=false
    fun follow(x:Float) {
        held=true
        val raw=((x*320-51)/36).coerceIn(0f,6f)
        val center=raw.roundToInt()
        goal=raw+.11f*sin(2*PI.toFloat()*(center-raw))
        magnet=false
    }
    fun release(x:Float,cancel:Boolean=false) {
        held=false
        magnet=true
        remaining=if(cancel)0f else .64f
        goal=if(cancel)position else ((x*320-51)/36).roundToInt().coerceIn(0,6).toFloat()
    }
    fun advance(seconds:Float,speed:Float=1f,reduced:Boolean=false):Boolean {
        val dt=seconds.coerceIn(0f,.064f)
        if(!held)remaining=(remaining-dt).coerceAtLeast(0f)
        val show=held||remaining>0f
        val rate=if(magnet)46f*speed.coerceAtLeast(.65f) else 96f
        val offset=position-goal
        val a=velocity+rate*offset
        val fall=exp(-rate*dt)
        position=(goal+(offset+a*dt)*fall).coerceIn(0f,6f)
        velocity=(velocity-rate*a*dt)*fall
        if(reduced || (abs(offset)<.0002f && abs(velocity)<.01f)){
            position=goal
            velocity=0f
        }
        reveal=if(reduced)if(show)1f else 0f
               else (reveal+dt*speed.coerceAtLeast(.65f)*(if(show)8.5f else -6.25f)).unit()
        return held || remaining>0f || reveal>0f
    }
    companion object {
        fun preview(t:Float):Pair<Float,Float>{
            val ms=2120*t.unit()
            val step=((ms-160)/270).coerceIn(0f,6f)
            val base=floor(step)
            val position=base+smooth((step-base).part(.08f,.88f))
            val reveal=ms.part(0f,155f)*(1-ms.part(1930f,2120f))
            return position to reveal
        }
    }
}

private val values=intArrayOf(37,51,65,79,36,50,64)
private val days=listOf("Sen","Sel","Rab","Kam","Jum","Sab","Min")
internal fun Stage.chartPicker(){
    val (p,amount)=if(u.tracking)u.x*6 to u.force else ChartPicker.preview(t)
    val pos=p.coerceIn(0f,6f)
    val k=amount.ease()
    val x=51+36*pos
    val i=floor(pos).toInt()
    val j=min(6,i+1)
    val f=smooth(pos-i)
    val y=176-mix(values[i].toFloat(),values[j].toFloat(),f)-10*k
    rect(x-16,68f,32f,118f,16f,Mint,.054f*k)
    line(x,57f,x,y-9,1f,Mint,.52f*k)
    dot(x,y-7,2.8f,Mint,k)
    repeat(7){ index->
        val col=51+36f*index
        val weight=smooth((1-abs(pos-index)).unit())*k
        val h=values[index]+9*weight
        val w=20+4*weight
        rect(col-w/2,176-h,w,h,8f,lerp(Tile,Mint,weight))
        label(days[index],col,196-2*weight,11,lerp(Fog,Mint,weight))
    }
    if(k<=0f)return
    val jump=4*sin(PI.toFloat()*f)
    val cy=38+9*(1-k)-jump
    scaleAt(x,cy,.90f+.10f*k){
        rect(x-45,cy-17,90f,34f,14f,Paper,k)
        g.clipRect(x-44,cy-15,x+44,cy+15){
            label("Rp"+values[i]+".000",x,cy-19*f,14,Ink,k*(1-f))
            label("Rp"+values[j]+".000",x,cy+19*(1-f),14,Ink,k*f)
        }
    }
}
