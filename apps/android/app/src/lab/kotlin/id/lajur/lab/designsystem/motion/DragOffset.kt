package id.lajur.lab

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import kotlin.math.ln
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.runtime.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// A gesture writes straight to a drawing layer. Only release starts a spring.
internal class DragOffset(private val scope: CoroutineScope) {
    var value by mutableFloatStateOf(0f)
        private set
    private var settle: Job? = null

    fun track(distance: Float?) {
        if (distance != null) {
            settle?.cancel()
            settle = null
            value = distance
        } else if (value != 0f && settle?.isActive != true) {
            settle = scope.launch {
                animate(value, 0f, animationSpec = spring(Motion.TravelDamping, Motion.TravelStiffness)) { x, _ ->
                    value = x
                }
            }
        }
    }
}

// One clock per deck. These values drive transforms, never the ledger or
// selected account. A second contact cancels the child click / swipe.
internal class DeckTouch(private val scope:CoroutineScope) {
    var fan by mutableFloatStateOf(0f)
        private set
    var twist by mutableFloatStateOf(0f)
        private set
    var pull by mutableFloatStateOf(0f)
        private set
    private var settle:Job?=null
    fun track(spread:Float,angle:Float,lift:Float) {
        settle?.cancel()
        settle=null
        fan=spread.coerceIn(0f,1f)
        twist=angle.coerceIn(-44f,44f)
        pull=lift.coerceIn(0f,1f)
    }
    fun release() {
        if(settle?.isActive==true || (fan==0f && pull==0f && twist==0f)) return
        val a=fan
        val b=twist
        val c=pull
        settle=scope.launch {
            animate(1f,0f,animationSpec=Motion.deckToggleSpring()) { x,_ ->
                fan=a*x
                twist=b*x
                pull=c*x
            }
        }
    }
}

internal fun Modifier.handleDeck(touch:DeckTouch,enabled:Boolean,pocket:Boolean=false):Modifier {
    if(!enabled)return this
    return pointerInput(touch,pocket) {
        try {
            awaitEachGesture {
                val first=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                var multiple=false
                var lifting=false
                var zoom=0f
                var angle=touch.twist
                val slop=viewConfiguration.touchSlop
                do {
                    val event=awaitPointerEvent(PointerEventPass.Initial)
                    val count=event.changes.count { it.pressed }
                    val finger=event.changes.firstOrNull { it.id==first.id }
                    if(count>=2) {
                        multiple=true
                        zoom+=ln(event.calculateZoom().coerceIn(.4f,2.5f))
                        angle=(angle+event.calculateRotation()).coerceIn(-44f,44f)
                        val opening=(abs(zoom)*1.75f+abs(angle)/130f).coerceAtMost(1f)
                        touch.track(opening,angle,opening*.68f)
                    } else if(!multiple && finger!=null && finger.pressed && pocket) {
                        val delta=finger.position-first.position
                        if(!lifting && abs(delta.x)>slop) break
                        // Only an upward pull on the central card owns vertical
                        // motion. The edges and the rest of the page can scroll.
                        if(!lifting && delta.y>slop) break
                        if(first.position.x in size.width*.2f..size.width*.8f && -delta.y>slop) lifting=true
                        if(lifting) {
                            val y=(-delta.y-slop).coerceAtLeast(0f)/density
                            touch.track(0f,delta.x/density*.14f,y/(y+42f))
                        }
                    }
                    if(multiple || lifting) event.changes.forEach { it.consume() }
                } while(event.changes.any { it.pressed })
                if(multiple || lifting)touch.release()
            }
        } finally { touch.release() }
    }
}

// Keep unscaled input time. A held finger after a fast movement must not fling.
internal class MotionVelocity {
    private val tracker = VelocityTracker()
    private var last = 0L
    fun reset() {
        last = 0L
        tracker.resetTracking()
    }
    fun track(point: PointerInputChange, position: Offset = point.position) {
        tracker.addPosition(point.uptimeMillis, position)
        last = point.uptimeMillis
    }
    fun horizontal(density: Float, releasedAt: Long = last): Float {
        if (releasedAt - last > 55L) return 0f
        return finite(tracker.calculateVelocity().x, density)
    }
    fun vertical(density: Float) = finite(tracker.calculateVelocity().y, density)
    private fun finite(pixels: Float, density: Float) =
        (pixels / density).takeIf { it.isFinite() } ?: 0f
}
