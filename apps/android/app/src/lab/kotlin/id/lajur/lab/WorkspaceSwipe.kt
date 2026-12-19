package id.lajur.lab

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs

// Mobile dashboard.vue thresholds in logical screen units. Watch the final
// pass without consuming events. Buttons, charts and scrollable children
// that claim any part of the gesture retain exclusive ownership.
internal fun Tab.swipeTarget(width:Float,start:Float,dx:Float,dy:Float):Tab? {
    if(!width.isFinite() || !start.isFinite() || !dx.isFinite() || !dy.isFinite() ||
        start<=62f || start>width-24f || abs(dx)<=100f || abs(dx)<1.8f*abs(dy))return null
    return Tab.entries.getOrNull(ordinal+if(dx<0)1 else -1)
}

internal fun Modifier.workspaceSwipe(tab:Tab,enabled:Boolean,model:LabModel):Modifier =
    pointerInput(tab,enabled,model) {
        if(!enabled)return@pointerInput
        awaitEachGesture {
            val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Final)
            if(down.isConsumed || down.type!=PointerType.Touch || currentEvent.changes.size!=1)return@awaitEachGesture
            val start=down.position
            val book=model.state.value.ledger ?: return@awaitEachGesture
            while(true){
                val change=awaitPointerEvent(PointerEventPass.Final).changes.singleOrNull() ?: break
                if(change.id!=down.id || change.isConsumed)break
                if(!change.pressed){
                    val distance=change.position-start
                    val dest=tab.swipeTarget(size.width/density,start.x/density,distance.x/density,distance.y/density)
                    if(dest!=null)model.update {
                        if(this.tab==tab && ledger===book && panel==null && sectionReady() && general.swipeTabs)
                            copy(tab=dest,saved=false) else this
                    }
                    break
                }
            }
        }
    }
