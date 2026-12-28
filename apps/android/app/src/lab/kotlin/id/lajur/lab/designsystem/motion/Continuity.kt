package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs

private class ChangeRun {
    var mounted = false
    var phase: Animatable<Float, AnimationVector1D>? = null
}

// Only live content is ever composed. Keep the shared page clock for the first mount.
@Composable
internal fun changePhase(identity: Any?, duration: Int = Motion.ContextChangeDuration,
    easing: Easing = LinearEasing): State<Float>? {
    if (LocalReducedMotion.current) return null
    // Retargeting an unfinished entry keeps its current pose. Replacing the content must
    // never restart its displacement or retain a second, stale copy of the old value.
    val run = remember { ChangeRun() }
    val phase = remember(identity) {
        if (!run.mounted) null else run.phase?.takeIf { it.isRunning } ?: Animatable(0f)
    }
    SideEffect { run.mounted = true; run.phase = phase }
    if (phase != null) LaunchedEffect(phase) { phase.animateTo(1f, tween(duration, easing = easing)) }
    return phase?.asState()
}

internal fun Modifier.reform(phase: State<Float>?, slot: Int, side: Float = 1f): Modifier =
    if (phase == null) this else graphicsLayer {
        val t = componentPhase(phase.value, slot)
        val remaining = 1f - Motion.revealGeometry(t, 0)
        transformOrigin = TransformOrigin(if (side > 0) 0f else 1f, .35f)
        translationX = side * remaining * minOf(19.dp.toPx(), size.width*.12f)
        translationY = remaining * minOf(8.dp.toPx(), size.height*.12f)
        scaleX = 1f - .035f*remaining
        scaleY = 1f - .135f*remaining
        rotationY = -side * 9f * remaining
        cameraDistance = 750.dp.toPx()
    }

// Bounded free fall, contact, and two progressively smaller rebounds.
internal fun landing(t: Float): Float {
    val x = t.coerceIn(0f,1f)
    if (x < .62f) return (x/.62f)*(x/.62f)
    val first = x < .87f
    val v = if (first) (x-.62f)/.25f else (x-.87f)/.13f
    return 1f - (if(first) .086f else .016f)*4f*v*(1f-v)
}

// Close each gap separately. The front card anchors the stack and the rear
// cards catch up in sequence. Bound the displacement even for a long ledger.
internal fun magneticTravel(depth: Int, progress: Float, peek: Float, minimum: Float): Float {
    val room = (peek-minimum).coerceAtLeast(0f)
    var travel = 0f
    for (gap in 1..depth.coerceAtMost(6)) {
        val delay = (6-gap)*.065f
        travel += room*Motion.smooth((progress-delay)/.675f)
    }
    return travel
}

internal val LocalListMotion = staticCompositionLocalOf<ListMotion?> { null }

// Observe nested scroll after the list. Only a genuine top-edge drag can
// move the pocket. Horizontal and multitouch recognizers retain ownership.
internal class ListMotion(
    private val state: LazyListState, private val density: Float,
    private val pocket: Boolean, private val scope: CoroutineScope
) : NestedScrollConnection {
    private var drag by mutableFloatStateOf(0f)
    private var impulse by mutableFloatStateOf(0f)
    private var scattered by mutableStateOf(false)
    private var release: Job? = null
    private var last = 0L
    val speed get() = if (state.isScrollInProgress) impulse else 0f
    val stretch get() = (drag/132f).coerceIn(0f,1.45f)
    val scatter: Float get() {
        val retained = if (!scattered) 0f else if (state.firstVisibleItemIndex > 0) 1f
            else Motion.smooth(state.firstVisibleItemScrollOffset/(92f*density))
        return maxOf(retained, Motion.smooth((stretch-.78f)/.38f))
    }

    override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
        if (source != NestedScrollSource.UserInput) return Offset.Zero
        if (release != null) { release?.cancel(); release = null }
        if (drag > 0f && available.y < 0f) {
            val amount = minOf(drag, -available.y/density)
            drag -= amount
            return Offset(0f,-amount*density)
        }
        return Offset.Zero
    }

    override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
        val now = System.nanoTime()
        val dt = ((now-last)/1_000_000f).coerceIn(5f,50f)
        if (now-last > 100_000_000L) impulse = 0f
        last = now
        impulse = .55f*impulse + .45f*(consumed.y/(density*dt*2.5f)).coerceIn(-1f,1f)
        if (!state.canScrollBackward && scattered && release == null) scattered = false
        if (!pocket || source != NestedScrollSource.UserInput || state.canScrollBackward ||
            available.y <= 0f || abs(available.x) > available.y) return Offset.Zero
        drag = (drag + available.y/density).coerceAtMost(192f)
        return Offset(0f,available.y)
    }

    override suspend fun onPreFling(available: Velocity): Velocity {
        if (drag <= 0f) return Velocity.Zero
        settle(true)
        return Velocity(0f,available.y)
    }

    fun settle(allowScroll: Boolean) {
        if (drag <= 0f || release?.isActive == true) return
        val origin = drag
        val spill = allowScroll && origin >= 148f && state.canScrollForward
        release = scope.launch {
            if (spill) {
                scattered = true
                launch {
                    withFrameNanos { }
                    state.animateScrollBy(110f*density,tween(Motion.WalletDuration, easing=Motion.EnterEase))
                }
            }
            animate(origin,0f,animationSpec=Motion.deckToggleSpring()) { value,_ -> drag=value.coerceAtLeast(0f) }
            drag=0f
        }
    }

    fun dispose() { release?.cancel() }
}

// Only a newly entering date can start an arrival. Arm it behind the dock
// before any paper is painted, then start the cord as it clears the dock.
internal class ReceiptArrivals(private val list:LazyListState) {
    private class Arrival {
        var previous=Long.MIN_VALUE
        var elapsed=0f
        var duration=0
        var phase by mutableFloatStateOf(0f)
    }
    private val active=mutableStateMapOf<Any,Arrival>()
    fun phase(day:String):Float = active[day]?.phase ?: 1f

    // One continuous cut across the lazy header and rows. No extra layout,
    // no fixed row heights and no collection of off-screen transactions.
    fun cut(day:String,key:String,padding:Float,density:Float,t:Float):Float {
        val layout=list.layoutInfo
        val items=layout.visibleItemsInfo
        val header=items.firstOrNull { it.key==day } ?: return Float.POSITIVE_INFINITY
        val top=header.offset+padding
        val start=if(key==day) top else items.firstOrNull { it.key==key }?.offset?.toFloat() ?: return 0f
        // Reveal the calendar and first line at a steady physical pace, then
        // clear the viewport. A new lazy row cannot move the cut backwards.
        val edge=174f*density*Motion.smooth(t/.68f)+layout.viewportSize.height*t*t*t*t*t
        return top+edge-start
    }

    suspend fun observe(inset:Int, motion:ListMotion?) = kotlinx.coroutines.coroutineScope {
        var previous=-1
        var ticker:Job?=null
        snapshotFlow { list.layoutInfo to list.isScrollInProgress }.collect { (layout,moving) ->
            val visible=layout.visibleItemsInfo
            val edge=layout.viewportEndOffset-inset
            val bottom=visible.lastOrNull()?.index ?: -1
            val old=previous
            previous=bottom
            if(old>=0 && bottom>old && moving && list.lastScrolledForward) {
                for(item in visible) {
                    if(item.index>old && item.contentType=="day" && item.offset>=edge-inset*2 &&
                        !active.containsKey(item.key)) active[item.key]=Arrival()
                }
            }
            if(active.isEmpty()) return@collect
            var run=false
            val iter=active.entries.iterator()
            while(iter.hasNext()) {
                val (key,a)=iter.next()
                val header=visible.firstOrNull { it.key==key }
                if(header==null) { iter.remove(); continue }
                if(a.duration==0 && (!moving || header.offset<edge)) {
                    val speed=abs(motion?.speed ?: 0f).coerceAtMost(1f)
                    a.duration=(Motion.ContextChangeDuration*(1f-.45f*speed)).toInt()
                }
                if(a.duration>0) run=true
            }
            if(run && ticker?.isActive!=true) ticker=launch {
                while(active.values.any { it.duration>0 }) {
                    val now=withFrameNanos { it }
                    val ticking=active.values.iterator()
                    while(ticking.hasNext()) {
                        val a=ticking.next()
                        if(a.duration==0) continue
                        if (a.previous != Long.MIN_VALUE) a.elapsed += coroutineContext.motionDeltaMillis(now-a.previous)
                        a.previous = now
                        val t = a.elapsed/a.duration
                        if(t>=1f) ticking.remove() else a.phase=t
                    }
                }
            }
        }
    }
}
