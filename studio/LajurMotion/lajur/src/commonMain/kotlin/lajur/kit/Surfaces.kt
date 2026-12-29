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

import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties

/** Override once at the app or screen boundary. No dependency on Material or the gallery. */
@Immutable
data class LajurPalette(
    val surface: Color = Color(0xff292f2c),
    val ink: Color = Color(0xfff3f5ef),
    val hint: Color = Color(0xffbec7c0),
    val accent: Color = Color(0xffbff58c),
    val onAccent: Color = Color(0xff13200d),
    val alert: Color = Color(0xffff9d8c),
    val shape: Shape = RoundedCornerShape(18.dp),
    val text: TextStyle = TextStyle(fontSize=16.sp, fontWeight=FontWeight.Medium)
)
val LocalLajurPalette = compositionLocalOf { LajurPalette() }
internal val palette @Composable get() = LocalLajurPalette.current
internal val motion @Composable get() = LocalLajur.current
internal val pillShape = RoundedCornerShape(50)

@Composable internal fun Caption(
    text:String, modifier:Modifier=Modifier, color:Color=palette.ink, size:Int=16, lines:Int=2
) = BasicText(text, modifier, style=palette.text.copy(color=color, fontSize=size.sp),
    maxLines=lines, overflow=TextOverflow.Ellipsis)

@Composable internal fun fraction(on:Boolean):State<Float> =
    animateFloatAsState(if(on)1f else 0f, motion.settle(),label="Selection")

/** Main action with a content slot. Leave nested actions outside this click target. */
@Composable fun LajurButton(
    onClick:()->Unit, modifier:Modifier=Modifier, enabled:Boolean=true,
    label:String?=null, content:@Composable RowScope.()->Unit
) {
    Row(modifier.heightIn(min=48.dp).lajurClick(enabled,label,onClick=onClick)
        .alpha(if(enabled)1f else .55f).background(palette.accent,pillShape)
        .padding(horizontal=18.dp,vertical=10.dp),horizontalArrangement=Arrangement.Center,
        verticalAlignment=Alignment.CenterVertically,content=content)
}

@Composable fun LajurExpand(
    expanded:Boolean, onExpandedChange:(Boolean)->Unit, modifier:Modifier=Modifier,
    compactWidth:Dp=184.dp, content:@Composable (Boolean)->Unit
) {
    val ratio by fraction(expanded)
    BoxWithConstraints(modifier,contentAlignment=Alignment.Center) {
        val bound=if(constraints.hasBoundedWidth) maxWidth else compactWidth
        val width=androidx.compose.ui.unit.lerp(compactWidth.coerceAtMost(bound),bound,ratio.coerceIn(0f,1f))
        LajurMorph(expanded,Modifier.width(width).heightIn(min=48.dp)
            .lajurClick { onExpandedChange(!expanded) }.background(palette.surface,palette.shape).padding(16.dp),content)
    }
}

@Composable fun LajurMenu(
    expanded:Boolean, onExpandedChange:(Boolean)->Unit, modifier:Modifier=Modifier,
    anchor:@Composable ()->Unit, content:@Composable ColumnScope.()->Unit
) {
    Box(modifier) {
        Box(Modifier.heightIn(min=48.dp).lajurClick { onExpandedChange(!expanded) },contentAlignment=Alignment.Center) { anchor() }
        val show=remember { MutableTransitionState(false) }
        show.targetState=expanded
        if(show.currentState || show.targetState || !show.isIdle) {
            Popup(alignment=Alignment.BottomStart, onDismissRequest={onExpandedChange(false)},
                properties=PopupProperties(focusable=true)) {
                val s=motion
                AnimatedVisibility(show,enter=expandVertically(s.timed(Tempo.Select),Alignment.Top)+fadeIn(s.timed(Tempo.Fast)),
                    exit=shrinkVertically(s.timed(Tempo.Fast),Alignment.Top)+fadeOut(s.timed(Tempo.Fast))) {
                    Column(Modifier.widthIn(min=190.dp,max=320.dp).heightIn(max=360.dp)
                        .background(palette.surface,palette.shape).verticalScroll(rememberScrollState()).padding(8.dp),content=content)
                }
            }
        }
    }
}

/** Keeps the modal window alive through its exit. The owner handles confirmation. */
@Composable fun LajurDialog(
    visible:Boolean, onDismiss:()->Unit, modifier:Modifier=Modifier, content:@Composable ColumnScope.()->Unit
) {
    val show=remember { MutableTransitionState(false) }
    show.targetState=visible
    if(show.currentState || show.targetState || !show.isIdle) {
        Dialog(onDismissRequest=onDismiss) {
            val s=motion
            AnimatedVisibility(show,enter=fadeIn(s.timed(Tempo.Fast))+scaleIn(s.settle(),initialScale=.91f),
                exit=fadeOut(s.timed(Tempo.Fast))+scaleOut(s.timed(Tempo.Fast),targetScale=.96f)) {
                Column(modifier.background(palette.surface,palette.shape).padding(20.dp),
                    verticalArrangement=Arrangement.spacedBy(12.dp),content=content)
            }
        }
    }
}

@Composable fun LajurPanel(visible:Boolean, modifier:Modifier=Modifier, content:@Composable ()->Unit) {
    val s=motion
    AnimatedVisibility(visible,modifier,
        enter=slideInVertically(s.settle()){it}+fadeIn(s.timed(Tempo.Select)),
        exit=slideOutVertically(s.timed(Tempo.Layout)){it}+fadeOut(s.timed(Tempo.Select))) { content() }
}

@Composable fun LajurPage(
    page:Int, modifier:Modifier=Modifier, content:@Composable (Int)->Unit
) {
    val s=motion
    val rtl=LocalLayoutDirection.current==LayoutDirection.Rtl
    AnimatedContent(page,modifier.clipToBounds(),transitionSpec={
        val sign=if((targetState>initialState) xor rtl) 1 else -1
        (slideInHorizontally(s.timed(Tempo.Layout)){sign*it}+fadeIn(s.timed(Tempo.Select)))
            .togetherWith(slideOutHorizontally(s.timed(Tempo.Layout)){-sign*it/2}+fadeOut(s.timed(Tempo.Fast)))
    }, label="Page") { i ->
        Box(if(page==i)Modifier else Modifier.clearAndSetSemantics {}) { content(i) }
    }
}

@Composable fun LajurTransformMenu(
    expanded:Boolean, onExpandedChange:(Boolean)->Unit, modifier:Modifier=Modifier,
    trigger:@Composable (Boolean)->Unit, items:@Composable ColumnScope.()->Unit
) {
    val s=motion
    Column(modifier.clip(palette.shape).background(palette.surface).lajurFlow(),
        horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.lajurClick { onExpandedChange(!expanded) }.heightIn(min=48.dp)
            .padding(horizontal=18.dp),contentAlignment=Alignment.Center) { trigger(expanded) }
        AnimatedVisibility(expanded,enter=expandVertically(s.settle(),Alignment.Top)+fadeIn(s.timed(Tempo.Select)),
            exit=shrinkVertically(s.timed(Tempo.Select),Alignment.Top)+fadeOut(s.timed(Tempo.Fast))) {
            Column(Modifier.padding(8.dp),content=items)
        }
    }
}

@Composable fun LajurFold(
    expanded:Boolean, onExpandedChange:(Boolean)->Unit, modifier:Modifier=Modifier,
    header:@Composable ()->Unit, details:@Composable ColumnScope.()->Unit
) {
    val phase by fraction(expanded)
    val s=motion
    Column(modifier.clip(palette.shape).background(palette.surface)) {
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp).lajurClick { onExpandedChange(!expanded) }
            .padding(horizontal=16.dp),verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { header() }
            Caption("⌄",Modifier.rotate(180*phase),palette.accent,22)
        }
        AnimatedVisibility(expanded,enter=expandVertically(s.settle(),Alignment.Top)+fadeIn(s.timed(Tempo.Layout)),
            exit=shrinkVertically(s.timed(Tempo.Layout),Alignment.Top)+fadeOut(s.timed(Tempo.Fast))) {
            Column(Modifier.padding(16.dp),content=details)
        }
    }
}

@Composable fun LajurTilt(
    modifier:Modifier=Modifier, maxDegrees:Float=12f, onPosition:(Offset?)->Unit={},
    content:@Composable ()->Unit
) {
    var point by remember { mutableStateOf<Offset?>(null) }
    val callback by rememberUpdatedState(onPosition)
    val s=motion
    val orientation by animateOffsetAsState(point ?: Offset.Zero,
        if(point!=null || s.reduced) snap() else s.settle(),label="Tilt")
    Box(modifier.pointerInput(Unit) {
        awaitEachGesture {
            val down=awaitFirstDown()
            var next=down
            try {
                while(next.pressed && !next.isConsumed) {
                    point=Offset((next.position.x/size.width*2-1).coerceIn(-1f,1f),
                        (next.position.y/size.height*2-1).coerceIn(-1f,1f))
                    callback(point)
                    if((next.position-down.position).getDistance()>viewConfiguration.touchSlop) next.consume()
                    next=awaitPointerEvent().changes.firstOrNull{it.id==down.id} ?: break
                }
            } finally { point=null; callback(null) }
        }
    }.graphicsLayer {
        val angle=if(s.reduced) 0f else maxDegrees.coerceIn(0f,30f)
        rotationX=-orientation.y*angle
        rotationY=orientation.x*angle
        cameraDistance=density*16f
    }) { content() }
}
