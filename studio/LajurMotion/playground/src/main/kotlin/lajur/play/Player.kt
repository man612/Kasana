package lajur.play

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import kotlinx.coroutines.*
import lajur.motion.*
import lajur.kit.magnetTarget
import kotlin.math.*

private fun Float.limit()=coerceIn(0f,1f)

class Player(private val scope:CoroutineScope,private val ctx:Context){
    var item by mutableStateOf(Cue.Expand)
    var speed by mutableFloatStateOf(1f)
    val clock=MotionClock()
    var end by mutableStateOf(true)
    var touch by mutableStateOf(Touch())
    var blur by mutableStateOf(true)
    var testing by mutableStateOf(false)
    private var animationsEnabled=true
    private var job:Job?=null
    private var decay:Job?=null
    private var picker:ChartPicker?=null
    private fun pick(x:Float){
        job?.cancel()
        val (initial,opacity)=if(touch.tracking)touch.x*6 to touch.force else ChartPicker.preview(clock.progress)
        val model=picker?:ChartPicker(if(opacity>.01f)initial else ((x*320-51)/36).coerceIn(0f,6f),opacity)
        model.follow(x)
        picker=model
        job=scope.launch{
            var last=withFrameNanos{it}
            while(isActive){
                val now=withFrameNanos{it}
                val moving=model.advance((now-last)*1e-9f,speed,!animationsEnabled)
                last=now
                touch=Touch(x=model.position/6,force=model.reveal,tracking=true)
                if(!moving){picker=null;break}
            }
        }
    }
    private var previousTouch=Touch()
    private var startX=0f
    private var startY=0f
    private var startValue=0f
    private val duration=object:MotionDurationScale{
        override val scaleFactor:Float
            get()=if(animationsEnabled)1f else 0f
    }
    fun readScale(){
        animationsEnabled=Settings.Global.getFloat(ctx.contentResolver,Settings.Global.ANIMATOR_DURATION_SCALE,1f)>0f
    }
    val position get()=touch.origin+(touch.target-touch.origin)*CubicBezierEasing(.22f,1f,.36f,1f).transform(clock.progress)
    val progress get()=if(item==Cue.Chip && touch.tracking)touch.x else clock.progress
    private fun pressure(to:Float) {
        decay?.cancel()
        decay=scope.launch(duration){
            animate(touch.force,to,animationSpec=tween(if(to>0f)72 else 100)){v,_->touch=touch.copy(force=v)}
        }
    }
    fun show(c:Cue, replay:Boolean=false){
        if(testing)return
        stop()
        item=c
        touch=Touch()
        play(c!=Cue.Chip || replay,true)
    }
    fun step(d:Int)=show(Cue.entries[(item.ordinal+d+Cue.entries.size)%Cue.entries.size])
    fun stop(){job?.cancel();decay?.cancel();picker=null;touch=touch.copy(force=0f)}
    fun seek(at:Float){
        if(testing)return
        job?.cancel()
        if(item==Cue.Tip || item==Cue.Chip){picker=null;decay?.cancel();touch=Touch()}
        end=at>=.5f
        job=scope.launch{clock.seek(at)}
    }
    fun play(forward:Boolean=true,reset:Boolean=false){
        if(testing)return
        end=forward
        job?.cancel()
        job=scope.launch(duration){clock.run(item,forward,speed,reset)}
    }
    suspend fun loop(){
        stop()
        withContext(duration){
            if(duration.scaleFactor==0f)return@withContext
            while(isActive) {
                end=true
                clock.run(item,true,speed,true)
                if(!item.replayOnly){ end=false;clock.run(item,false,speed) }
                yield()
            }
        }
    }
    fun down(x:Float,y:Float){
        if(testing)return
        decay?.cancel()
        if(item==Cue.Tip){pick(x);return}
        previousTouch=touch
        startX=x;startY=y
        if(item==Cue.Chip){
            job?.cancel()
            startValue=progress
            touch=touch.copy(x=startValue,tracking=true)
            pressure(1f)
            return
        }
        startValue=position
        if(item==Cue.Reorder) {
            val from=((y*216-55)/53).roundToInt().coerceIn(0,2)
            val order=if(clock.progress>=.5f || touch.force>0f) touch.committedOrder() else touch.order
            touch=Touch(grab=from,slot=from,order=order)
        }
        if(item==Cue.Sheet || item==Cue.Swipe) startValue=CubicBezierEasing(.22f,1f,.36f,1f).transform(clock.progress)
        if(item in listOf(Cue.Carousel,Cue.Sheet,Cue.Swipe,Cue.Magnet,Cue.Reorder))job?.cancel()
        move(x,y)
    }
    fun move(x:Float,y:Float){
        if(testing)return
        if(item==Cue.Tip){picker?.follow(x);return}
        if(item==Cue.Chip){
            touch=touch.copy(x=FilterMotion.drag(startValue,(y-startY)*216))
            return
        }
        val hit=touch.copy(x=x.limit(),y=y.limit(),force=1f)
        touch=when(item){
            Cue.People -> hit.copy(x=((x*320-58)/204).limit())
            Cue.Chart -> hit.copy(x=((x*320-34)/252).limit())
            Cue.Magnet -> hit.copy(x=((x*320-46)/228).limit())
            Cue.Reorder -> {
                val row=touch.grab+(y-startY)*216/53
                hit.copy(y=(55+row*53)/216,slot=row.roundToInt().coerceIn(0,2))
            }
            Cue.Sheet -> hit.copy(y=(1-startValue+(y-startY)*216/153).limit())
            Cue.Carousel -> hit.copy(x=(startValue+(startX-x)*320/476).limit())
            Cue.Swipe -> hit.copy(x=(startValue+(startX-x)*320/74).limit())
            else -> hit
        }
    }
    fun up(x:Float,y:Float,vx:Float,vy:Float,cancelled:Boolean){
        if(testing)return
        if(item==Cue.Tip){picker?.release(x,cancelled);return}
        if(item==Cue.Chip){
            val at=progress
            val dragging=abs(y-startY)*216>5
            val dest=when {
                cancelled -> end
                dragging -> FilterMotion.destination(at,vy*216)
                else -> !end
            }
            pressure(0f)
            end=dest
            job=scope.launch(duration){
                clock.seek(at)
                touch=touch.copy(tracking=false)
                clock.run(Cue.Chip,dest,speed)
            }
            return
        }
        val hit=touch
        touch=hit.copy(force=0f)
        val drag=abs(x-startX)>.025f || abs(y-startY)>.037f
        fun snap(a:Float,z:Float){
            job?.cancel()
            end=true
            job=scope.launch(duration){
                clock.seek(0f)
                touch=touch.copy(origin=a,target=z)
                clock.run(item,true,speed)
            }
        }
        fun choose(n:Int) {
            val i=((x*320-28)/264*n).toInt().coerceIn(0,n-1)
            val z=i.toFloat()/(n-1)
            snap(position,z)
        }
        fun settle() {
            touch=hit
            decay=scope.launch(duration){
                animate(1f,0f,animationSpec=tween(if(item==Cue.Tilt)470 else 200)){v,_->touch=hit.copy(force=v)}
            }
        }
        if(cancelled){
            touch=previousTouch.copy(force=0f)
            play(end)
            return
        }
        when(item){
            Cue.Tabs->choose(3)
            Cue.Pager->choose(5)
            Cue.Focus->choose(2)
            Cue.Radio->play(x>.5f)
            Cue.Stars->snap(position,(((x*320-35)/50).toInt()+1).coerceIn(1,5)/5f)
            Cue.Magnet->snap(hit.x,magnetTarget(hit.x,vx*320/228,4))
            Cue.Carousel->{
                val z=if(drag) {
                    magnetTarget(hit.x,-vx*320/476,2)
                } else if(startValue>.75f)0f else (startValue+.5f).limit()
                snap(hit.x,z)
            }
            Cue.Reorder->{
                if(drag){
                    touch=hit.copy(grab=hit.grab,force=1f)
                    decay=scope.launch(duration) {
                        animate(0f,1f,animationSpec=tween((260/speed).toInt())){
                            p,_->touch=hit.copy(y=hit.y+((55+53*hit.slot)/216f-hit.y)*p,force=1f-p)
                        }
                        clock.seek(1f)
                        touch=hit.copy(force=0f)
                        end=true
                    }
                }else{
                    touch=hit.copy(grab=hit.grab,slot=(hit.grab+1)%3,force=0f)
                    play(true,true)
                }
            }
            Cue.Sheet,Cue.Swipe->{
                val k=if(item==Cue.Sheet)1-hit.y else hit.x
                val velocity=if(item==Cue.Sheet) -vy*216/153 else -vx*320/74
                val dest=if(!drag)!end else magnetTarget(k,velocity,1)>.5f
                if(drag) {
                    end=dest
                    job=scope.launch(duration){
                        clock.seek(inverseEase(k))
                        clock.run(item,dest,speed)
                    }
                }else play(dest)
            }
            Cue.Tilt,Cue.Press -> if(drag || item==Cue.Press)settle() else play(true,true)
            Cue.Chart,Cue.People->if(drag)settle() else play(!end)
            else -> if(item.replayOnly || item==Cue.Reveal || item==Cue.Stream)play(true,true) else play(!end)
        }
    }
}
private fun inverseEase(y:Float):Float{
    var a=0f;var b=1f
    val easing=CubicBezierEasing(.22f,1f,.36f,1f)
    repeat(12){
        val mid=(a+b)*.5f
        if(easing.transform(mid)<y)a=mid else b=mid
    }
    return (a+b)*.5f
}
fun Modifier.gestures(p:Player)=pointerInput(p.item,p.testing){
    if(p.testing)return@pointerInput
    awaitEachGesture {
        val first=awaitFirstDown()
        first.consume()
        val v=VelocityTracker()
        v.addPosition(first.uptimeMillis,first.position)
        var x=first.position.x/size.width
        var y=first.position.y/size.height
        p.down(x,y)
        var cancel=false
        while(true){
            val change=awaitPointerEvent().changes.firstOrNull{it.id==first.id}
            if(change==null || change.isConsumed){ cancel=true;break }
            x=change.position.x/size.width
            y=change.position.y/size.height
            v.addPosition(change.uptimeMillis,change.position)
            change.consume()
            p.move(x,y)
            if(!change.pressed)break
        }
        val speed=v.calculateVelocity()
        p.up(x,y,(speed.x/size.width).coerceIn(-3f,3f),(speed.y/size.height).coerceIn(-3f,3f),cancel)
    }
}
