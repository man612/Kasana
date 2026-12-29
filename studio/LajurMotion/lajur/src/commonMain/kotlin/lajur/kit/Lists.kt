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

import androidx.compose.foundation.lazy.*
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.*

@Composable fun LajurSkeleton(
    loading:Boolean, modifier:Modifier=Modifier, rows:Int=3, label:String="Memuat", content:@Composable ()->Unit
) {
    require(rows in 1..100)
    val s=motion
    Crossfade(loading,modifier.lajurFlow(),animationSpec=s.timed(Tempo.Select),label="Skeleton") { busy ->
        if(!busy) content() else {
            val t=wave(true)
            Column(Modifier.fillMaxWidth().semantics {contentDescription=label;progressBarRangeInfo=ProgressBarRangeInfo.Indeterminate},
                verticalArrangement=Arrangement.spacedBy(8.dp)) {
                repeat(rows) { i ->
                    Row(Modifier.fillMaxWidth().height(48.dp)
                        .alpha(.65f+.25f*cos(6.28f*t-i)),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.size(38.dp).background(palette.hint,CircleShape))
                        Spacer(Modifier.width(12.dp))
                        Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Box(Modifier.fillMaxWidth(.7f).height(11.dp).background(palette.hint,pillShape))
                            Box(Modifier.fillMaxWidth(.44f).height(9.dp).background(palette.surface,pillShape))
                        }
                    }
                }
            }
        }
    }
}

@Composable fun <T> LajurStack(
    items:List<T>, expanded:Boolean, onChange:(Boolean)->Unit, modifier:Modifier=Modifier,
    keyOf:(T)->Any, item:@Composable (T)->Unit
) {
    val phase by fraction(expanded)
    Column(modifier.lajurClick {onChange(!expanded)}.lajurFlow()) {
        if(items.isNotEmpty()) {
            Box {
                for(i in min(2,items.lastIndex) downTo 1) {
                    Box(Modifier.fillMaxWidth().height(50.dp).offset(y=(i*8).dp)
                        .scale(1-i*.06f).alpha((1-phase).coerceIn(0f,1f))
                        .background(palette.hint.copy(alpha=.28f),palette.shape))
                }
                key(keyOf(items[0])) { item(items[0]) }
            }
            if(!expanded) Spacer(Modifier.height((min(2,items.lastIndex)*8).dp))
            items.drop(1).forEach { entry -> key(keyOf(entry)) {
                LajurPanel(expanded) { Column { Spacer(Modifier.height(7.dp));item(entry) } }
            } }
        }
    }
}

/** Give the list a bounded height. Stable unique keys keep row identity through inserts and moves. */
@Composable fun <T> LajurRows(
    items:List<T>, keyOf:(T)->Any, modifier:Modifier=Modifier, state:LazyListState=rememberLazyListState(),
    row:@Composable (T)->Unit
) {
    val s=motion
    LazyColumn(modifier,state=state,verticalArrangement=Arrangement.spacedBy(8.dp)) {
        items(items,key=keyOf) { data ->
            Box(Modifier.animateItem(s.timed(Tempo.Select),s.settle(),s.timed(Tempo.Fast))) { row(data) }
        }
    }
}

@Composable fun <T> LajurSort(
    items:List<T>, comparator:Comparator<T>, descending:Boolean, keyOf:(T)->Any,
    modifier:Modifier=Modifier, row:@Composable (T)->Unit
) {
    val sorted=items.sortedWith(if(descending) comparator.reversed() else comparator)
    LajurRows(sorted,keyOf,modifier,row=row)
}

/** A compact fixed-height priority list. No mutation occurs until pointer up. */
@Composable fun <T> LajurReorder(
    items:List<T>, keyOf:(T)->Any, onMove:(from:Int,to:Int)->Unit,
    modifier:Modifier=Modifier, rowHeight:Dp=58.dp, moveUp:String="Naik", moveDown:String="Turun",
    row:@Composable (T)->Unit
) {
    require(rowHeight>=48.dp)
    val keys=items.map(keyOf)
    val commit by rememberUpdatedState(onMove)
    val h=with(LocalDensity.current){rowHeight.toPx()}
    var held by remember { mutableIntStateOf(-1) }
    var offset by remember { mutableFloatStateOf(0f) }
    var slot by remember { mutableIntStateOf(-1) }
    val s=motion
    Box(modifier.fillMaxWidth().height(rowHeight*items.size).pointerInput(keys,h) {
        if(keys.isEmpty())return@pointerInput
        detectDragGestures(
            onDragStart={ start ->
                held=(start.y/h).toInt().coerceIn(keys.indices)
                slot=held; offset=0f
            },
            onDragEnd={
                if(held>=0 && held!=slot)commit(held,slot)
                held=-1
            },
            onDragCancel={held=-1}
        ) { change,delta ->
            if(held>=0) {
                change.consume()
                offset=(offset+delta.y).coerceIn(-held*h,(keys.lastIndex-held)*h)
                slot=(held+offset/h).roundToInt().coerceIn(keys.indices)
            }
        }
    }) {
        items.forEachIndexed { i,entry -> key(keys[i]) {
            val moving=held==i
            val target=when {
                moving -> i*h+offset
                held<0 -> i*h
                i in (held+1)..slot -> (i-1)*h
                i in slot until held -> (i+1)*h
                else -> i*h
            }
            val y by animateFloatAsState(target,if(moving)snap() else s.settle(),label="Row position")
            val lift by fraction(moving)
            Box(Modifier.fillMaxWidth().height(rowHeight).zIndex(if(moving)1f else 0f)
                .offset { IntOffset(0,y.roundToInt()) }.padding(vertical=3.dp)
                .scale(1+.02f*lift).semantics {
                    customActions=buildList {
                        if(i>0)add(CustomAccessibilityAction(moveUp){commit(i,i-1);true})
                        if(i<items.lastIndex)add(CustomAccessibilityAction(moveDown){commit(i,i+1);true})
                    }
                }) { row(entry) }
        } }
    }
}

@Composable fun <T> LajurCarousel(
    cards:List<T>, index:Int, onIndex:(Int)->Unit, modifier:Modifier=Modifier,
    keyOf:(T)->Any, card:@Composable (T)->Unit
) {
    if(cards.isEmpty()) return
    if(cards.size==1) { Box(modifier) { card(cards.first()) }; return }
    val last=cards.lastIndex
    val at=index.coerceIn(cards.indices)
    val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
    val s=motion
    var dx by remember { mutableFloatStateOf(0f) }
    var dragging by remember { mutableStateOf(false) }
    val current by rememberUpdatedState(at)
    val commit by rememberUpdatedState(onIndex)
    val target=if(dragging)dx else at.toFloat()
    val pos by animateFloatAsState(target,if(dragging)snap() else s.settle(),label="Card")
    val now by rememberUpdatedState(pos)
    BoxWithConstraints(modifier.fillMaxWidth().clipToBounds()
        .semantics {
            progressBarRangeInfo=ProgressBarRangeInfo(at.toFloat(),0f..last.toFloat(),last-1)
            setProgress { v -> if(v.isFinite()){commit(v.roundToInt().coerceIn(0,last)); true}else false }
        }.pointerInput(last,rtl,s) {
            val dir=if(rtl)1f else -1f
            val tracker=VelocityTracker()
            detectHorizontalDragGestures(
                onDragStart={ tracker.resetTracking(); dx=now; dragging=true },
                onDragCancel={dragging=false},
                onDragEnd={
                    val v=dir*tracker.calculateVelocity().x/(size.width*.85f)
                    val next=(dx+v.coerceIn(-4f,4f)*s.projectionMs/1000f).roundToInt().coerceIn(0,last)
                    dragging=false
                    commit(next)
                }
            ) { change,d ->
                tracker.addPosition(change.uptimeMillis,change.position)
                dx=(dx+dir*d/(size.width*.85f)).coerceIn(0f,last.toFloat())
                change.consume()
            }
        },contentAlignment=Alignment.Center) {
        val center=pos.roundToInt().coerceIn(0,last)
        for(i in max(0,center-1)..min(last,center+1)) key(keyOf(cards[i])) {
            val d=i-pos
            Box(Modifier.fillMaxWidth(.81f).offset(x=maxWidth*.85f*d)
                .scale(1-.08f*abs(d).coerceAtMost(1f))
                .then(if(i==current) Modifier else Modifier.lajurClick {onIndex(i)})) { card(cards[i]) }
        }
    }
}

/** A bounded, interruptible drag. Never commits on cancel. */
@Composable internal fun anchored(
    selected:Boolean, change:(Boolean)->Unit, vertical:Boolean, distance:Dp,
    modifier:Modifier=Modifier, reverse:Boolean=false,
    body:@Composable (Float, Modifier)->Unit
) {
    val s=motion
    val sign=if(reverse)-1f else 1f
    val px=with(LocalDensity.current) {distance.toPx().coerceAtLeast(1f)}
    var direct by remember { mutableStateOf(false) }
    var position by remember { mutableFloatStateOf(if(selected)1f else 0f) }
    var velocity by remember { mutableFloatStateOf(0f) }
    var serial by remember { mutableIntStateOf(0) }
    val commit by rememberUpdatedState(change)
    LaunchedEffect(selected,direct,serial,s) {
        if(!direct) {
            val end=if(selected)1f else 0f
            animate(position,end,velocity,s.settle()) { x,v -> position=x.coerceIn(0f,1f);velocity=v }
            velocity=0f
        }
    }
    val anchor=remember { arrayOfNulls<LayoutCoordinates>(1) }
    val drag=modifier.onGloballyPositioned {anchor[0]=it}.pointerInput(vertical,sign,px,s) {
        awaitEachGesture {
            val first=awaitFirstDown(requireUnconsumed=false)
            val initial=position
            val origin=anchor[0]?.localToRoot(first.position) ?: first.position
            val tracker=VelocityTracker()
            tracker.addPosition(first.uptimeMillis,origin)
            try {
                while(true) {
                    val evt=awaitPointerEvent()
                    val c=evt.changes.firstOrNull {it.id==first.id} ?: break
                    if(c.isConsumed || evt.changes.size>1) break
                    val current=anchor[0]?.localToRoot(c.position) ?: c.position
                    val delta=current-origin
                    val along=if(vertical)delta.y else delta.x
                    if(!direct && delta.getDistance()>viewConfiguration.touchSlop) {
                        if(abs(along)<abs(if(vertical)delta.x else delta.y))break
                        direct=true; velocity=0f
                    }
                    if(direct) {
                        c.consume()
                        tracker.addPosition(c.uptimeMillis,current)
                        position=(initial+sign*along/px).coerceIn(0f,1f)
                        if(!c.pressed) {
                            val v=tracker.calculateVelocity()
                            velocity=(sign*(if(vertical)v.y else v.x)/px).coerceIn(-5f,5f)
                            commit(magnetTarget(position,velocity,1,s.projectionMs)==1f)
                        }
                    }
                    if(!c.pressed)break
                }
            } finally {
                if(direct){direct=false;serial++}
            }
        }
    }
    body(position,drag)
}

/** In-layout sheet. Put this in a bounded Box, above the screen content. */
@Composable fun LajurSheet(
    open:Boolean, onOpenChange:(Boolean)->Unit, modifier:Modifier=Modifier,
    travel:Dp=150.dp, handleLabel:String="Buka atau tutup", content:@Composable ColumnScope.()->Unit
) {
    require(travel>0.dp)
    anchored(open,onOpenChange,true,travel,reverse=true) { p,drag ->
        Box(modifier.clipToBounds(),contentAlignment=Alignment.BottomCenter) {
            Column(Modifier.offset(y=travel*(1-p)).fillMaxWidth().height(travel+48.dp)
                .background(palette.surface,RoundedCornerShape(topStart=24.dp,topEnd=24.dp))) {
                Box(drag.fillMaxWidth().height(48.dp).lajurClick(label=handleLabel) {onOpenChange(!open)},
                    contentAlignment=Alignment.Center) {
                    Box(Modifier.width(56.dp).height(5.dp).background(palette.hint,pillShape))
                }
                if(open || p>.001f) Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(horizontal=16.dp),content=content)
            }
        }
    }
}

@Composable fun LajurSwipe(
    revealed:Boolean, onRevealChange:(Boolean)->Unit, actionLabel:String, onAction:()->Unit,
    modifier:Modifier=Modifier, actionWidth:Dp=90.dp, content:@Composable ()->Unit
) {
    require(actionWidth>=48.dp)
    val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
    anchored(revealed,onRevealChange,false,actionWidth,reverse=!rtl) { p,drag ->
        Box(modifier.clip(palette.shape).then(drag).semantics {
            customActions=listOf(CustomAccessibilityAction(actionLabel){onAction();true})
        }) {
            if(p>0f) Box(Modifier.matchParentSize(),contentAlignment=Alignment.CenterEnd) {
                Box(Modifier.width(actionWidth).fillMaxHeight().background(palette.alert)
                    .lajurClick(enabled=revealed && p>.95f,onClick=onAction),contentAlignment=Alignment.Center) {
                    Caption(actionLabel,color=palette.onAccent,size=14)
                }
            }
            Box(Modifier.offset(x=-actionWidth*p).fillMaxWidth().heightIn(min=52.dp)
                .background(palette.surface),contentAlignment=Alignment.CenterStart) { content() }
        }
    }
}

/** The touch target travels with the chip. Drag deltas use root coordinates. */
@Composable fun LajurFilter(
    active:Boolean, onChange:(Boolean)->Unit, label:String, modifier:Modifier=Modifier,
    before:@Composable ()->Unit={}, after:@Composable ()->Unit={}
) {
    val c=palette
    anchored(!active,{onChange(!it)},true,76.dp) { p,drag ->
        fun ramp(a:Float,b:Float):Float {
            val t=((p-a)/(b-a)).coerceIn(0f,1f)
            return t*t*(3-2*t)
        }
        val fold=ramp(0f,.42f)
        val reveal=ramp(.61f,.94f)
        val fall=ramp(.2f,.8f)
        val gap=96.dp*(1-ramp(.49f,.9f))
        BoxWithConstraints(modifier.fillMaxWidth().height(110.dp),contentAlignment=Alignment.TopCenter) {
            Row(Modifier.fillMaxWidth().height(48.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd) { before() }
                Spacer(Modifier.width(gap+8.dp))
                Box(Modifier.weight(1f),contentAlignment=Alignment.CenterStart) { after() }
            }
            Box(Modifier.offset(y=58.dp*fall).width(96.dp).height(48.dp).then(drag)
                .semantics { contentDescription=label; this.selected=active }
                .lajurClick { onChange(!active) }) {
                val width=90.dp-50.dp*fold+48.dp*reveal
                val color=lerp(c.onAccent,c.accent,fall)
                Box(Modifier.align(Alignment.TopCenter).width(width).height(48.dp)
                    .background(lerp(c.accent,c.surface,fall),pillShape).clearAndSetSemantics {}) {
                    if(fold<1)Caption(label,Modifier.align(Alignment.Center).offset(x=(-10).dp)
                        .widthIn(max=52.dp).alpha(1-fold),color,14,1)
                    if(reveal>0)Caption(label,Modifier.align(Alignment.Center).offset(x=10.dp)
                        .widthIn(max=52.dp).alpha(reveal),color,14,1)
                    Caption("+",Modifier.align(Alignment.Center).offset(x=26.dp*(1-fold-reveal))
                        .rotate(45f+45f*ramp(.18f,.72f)),color,22)
                }
            }
        }
    }
}
