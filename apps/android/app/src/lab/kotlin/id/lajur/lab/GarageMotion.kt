package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.*
import lajur.motion.Cue
import lajur.motion.motionPose
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// Keep a single live node during changes, especially when masking or correcting financial data.
// Only the decoration reads progress. No timeline is allowed to delay the input or save callback.
@Composable
internal fun Modifier.garageCue(cue: Cue, identity: Any?, entering: Boolean = false): Modifier {
    if (LocalReducedMotion.current || !LocalLajurUi.current.motion.vehicleEffects) return this
    if (entering) {
        val elapsed = garageTime(Motion.ReleaseDuration, identity)
        return motionPose(cue, { elapsed.value / Motion.ReleaseDuration }, blur = false)
    }
    val phase = changePhase(identity, cue.ms) ?: return this
    return motionPose(cue, { phase.value }, blur = false)
}

/** A header owns the drag, never the scrolling body. Keep pixels out of layout. */
@Stable
internal class GaragePull(private val scope: CoroutineScope, private val reduced: Boolean) {
    private var rebound: Job? = null
    var pixels by mutableFloatStateOf(0f)
        private set
    private var distance=0f

    fun start() {
        rebound?.cancel()
        distance=pixels
    }
    fun move(dy:Float) {
        distance=(distance+dy).coerceAtLeast(0f)
        if(!reduced) pixels=distance
    }
    fun finish(threshold:Float, cancelled:Boolean, guarded:Boolean, close:()->Unit) {
        if(!cancelled && distance>threshold) {
            close()
            // Editors may keep the sheet open to confirm a dirty draft.
            if(!guarded)return
        }
        val from=pixels
        if(from==0f)return
        rebound=scope.launch {
            animate(from,0f,animationSpec=spring(Motion.TravelDamping,Motion.LayoutStiffness)) { value,_ ->
                pixels=value.coerceAtLeast(0f)
            }
            pixels=0f
        }
    }
    fun stop() { rebound?.cancel() }
}

@Composable
internal fun rememberGaragePull(key:Any?=Unit): GaragePull {
    val scope=rememberCoroutineScope()
    val reduced=LocalReducedMotion.current
    val pull=remember(key,reduced){GaragePull(scope,reduced)}
    DisposableEffect(pull){onDispose{pull.stop()}}
    return pull
}

@Composable
internal fun Modifier.garageHandle(pull:GaragePull, enabled:Boolean=true, threshold:Dp=52.dp, guarded:Boolean=false, close:()->Unit):Modifier {
    val dismiss by rememberUpdatedState(close)
    return pointerInput(pull,enabled,threshold,guarded) {
        if(!enabled)return@pointerInput
        detectVerticalDragGestures(
            onDragStart={pull.start()},
            onDragCancel={pull.finish(threshold.toPx(),true,guarded,dismiss)},
            onDragEnd={pull.finish(threshold.toPx(),false,guarded,dismiss)}
        ){change,dy->change.consume();pull.move(dy)}
    }
}

// Retarget a live label or icon. Never keep an outgoing amount, photo, or error string.
@Composable
internal fun Modifier.garageChange(key:Any?, distance:Dp=3.dp):Modifier {
    val phase=changePhase(key,Motion.FilterChipDuration,Motion.VehicleEase) ?: return this
    return graphicsLayer {
        val remaining=1f-phase.value
        alpha=1f-.42f*remaining
        translationY=distance.toPx()*remaining
    }
}

@Composable
internal fun Modifier.garageFocus(invalid:Boolean=false,previewFocus:Boolean=false):Modifier {
    var focused by remember{mutableStateOf(false)}
    val progress=animateFloatAsState(if(focused || invalid || previewFocus)1f else 0f,
        if(LocalReducedMotion.current)snap() else tween(Motion.PressDuration,easing=Motion.VehicleEase),label="Garage field")
    val color=if(invalid)garageError else snow.copy(.68f)
    return onFocusChanged{focused=it.isFocused}.drawBehind {
        val p=progress.value
        if(p>0f) {
            val half=size.width*.5f*p
            val y=size.height-.5.dp.toPx()
            drawLine(color,Offset(center.x-half,y),Offset(center.x+half,y),1.dp.toPx(),alpha=p)
        }
    }
}

@Composable
internal fun garageColor(target:Color):State<Color> =
    animateColorAsState(target,if(LocalReducedMotion.current)snap() else tween(Motion.PressDuration,easing=Motion.VehicleEase),label="Garage state")

/** The exiting layer is decorative. Only the current destination can act or expose semantics. */
@Composable
internal fun GarageOverlay(visible:Boolean, modifier:Modifier=Modifier, content:@Composable BoxScope.()->Unit): Unit = LajurSlot(UiPart.Overlay) {
    if(LocalReducedMotion.current) {
        if(visible) Box(modifier,contentAlignment=Alignment.BottomCenter,content=content)
        return@LajurSlot
    }
    val guard=if(visible)Modifier else Modifier.clearAndSetSemantics{}.pointerInput(Unit) {
        awaitPointerEventScope {
            while(true)awaitPointerEvent(PointerEventPass.Initial).changes.forEach{ it.consume() }
        }
    }
    AnimatedVisibility(visible,modifier.then(guard),
        enter=fadeIn(tween(Motion.PressDuration)),
        exit=fadeOut(tween(Motion.VehicleReturnDuration)) + slideOutVertically(tween(Motion.VehicleReturnDuration,easing=Motion.VehicleEase)){it/18},
        label="Garage overlay") {
        Box(contentAlignment=Alignment.BottomCenter,content=content)
    }
}
