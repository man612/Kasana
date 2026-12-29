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

@Composable fun LajurIconToggle(
    selected:Boolean, onChange:(Boolean)->Unit, label:String, modifier:Modifier=Modifier,
    icon:@Composable (Boolean)->Unit
) {
    val s=motion
    Box(modifier.sizeIn(minWidth=52.dp,minHeight=52.dp).toggleable(selected,role=Role.Checkbox,onValueChange=onChange)
        .semantics { contentDescription=label }.background(palette.surface,CircleShape),contentAlignment=Alignment.Center) {
        AnimatedContent(selected,transitionSpec={
            (scaleIn(s.settle(),initialScale=.28f)+fadeIn(s.timed(Tempo.Fast)))
                .togetherWith(scaleOut(s.timed(Tempo.Fast),targetScale=.3f)+fadeOut(s.timed(Tempo.Fast)))
        },label="Icon") { icon(it) }
    }
}

@Composable private fun SegmentStrip(
    labels:List<String>, selected:Int, onSelect:(Int)->Unit, compact:Boolean, modifier:Modifier
) {
    if(labels.isEmpty()) return
    val s=motion
    val c=palette
    val i=selected.coerceIn(labels.indices)
    val phase by animateFloatAsState(i.toFloat(),s.settle(),label="Indicator")
    val scroll=rememberScrollState()
    BoxWithConstraints(modifier.clip(pillShape).background(c.surface).selectableGroup()) {
        val minWidth=if(compact)48.dp else 84.dp
        val w=if(constraints.hasBoundedWidth) maxOf(minWidth,maxWidth/labels.size) else minWidth
        val px=with(LocalDensity.current){w.toPx()}
        LaunchedEffect(i,px) {
            val dest=(i*px-(scroll.viewportSize-px)/2).roundToInt().coerceIn(0,scroll.maxValue)
            if(dest!=scroll.value && scroll.maxValue>0) {
                if(s.reduced) scroll.scrollTo(dest) else scroll.animateScrollTo(dest,s.timed(Tempo.Layout))
            }
        }
        Box(if(w*labels.size>maxWidth) Modifier.horizontalScroll(scroll) else Modifier) {
            Box(Modifier.offset(x=w*phase).width(w).height(50.dp).padding(3.dp).background(c.accent,pillShape))
            Row {
                labels.forEachIndexed { index,label ->
                    Box(Modifier.width(w).height(50.dp).selectable(index==i,role=Role.Tab) { onSelect(index) }
                        .padding(horizontal=5.dp),contentAlignment=Alignment.Center) {
                        Caption(label,color=if(abs(phase-index)<.5f)c.onAccent else c.ink,size=14,lines=1)
                    }
                }
            }
        }
    }
}

@Composable fun LajurTabs(labels:List<String>, selected:Int, onSelect:(Int)->Unit, modifier:Modifier=Modifier) =
    SegmentStrip(labels,selected,onSelect,false,modifier)

@Composable fun LajurPager(count:Int, page:Int, onPage:(Int)->Unit, modifier:Modifier=Modifier) {
    require(count>=0)
    // Keep the window bounded even for a very large data source.
    val first=(page.coerceIn(0,(count-1).coerceAtLeast(0))-2).coerceIn(0,(count-5).coerceAtLeast(0))
    SegmentStrip(List(min(count,5)){(first+it+1).toString()},page-first,{onPage(first+it)},true,modifier)
}

@Composable fun LajurLink(label:String, onClick:()->Unit, modifier:Modifier=Modifier) {
    val c=palette
    val s=motion
    val push=remember { Animatable(0f) }
    var serial by remember { mutableIntStateOf(0) }
    LaunchedEffect(serial) {
        if(serial>0 && !s.reduced) {
            push.animateTo(7f,s.timed(Tempo.Fast))
            push.animateTo(0f,s.settle())
        }
    }
    Row(modifier.heightIn(min=48.dp).lajurClick { serial++; onClick() }.padding(horizontal=12.dp),
        verticalAlignment=Alignment.CenterVertically) {
        Caption(label,Modifier.weight(1f,fill=false),c.accent)
        Caption(" ↗",Modifier.offset(x=push.value.dp),c.accent,22)
    }
}

@Composable fun LajurCheck(checked:Boolean, onChange:(Boolean)->Unit, label:String, modifier:Modifier=Modifier) {
    val c=palette
    val k by fraction(checked)
    Row(modifier.heightIn(min=48.dp).toggleable(checked,role=Role.Checkbox,onValueChange=onChange),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Canvas(Modifier.size(24.dp)) {
            val p=k.coerceIn(0f,1f)
            val w=size.width
            drawRoundRect(lerp(c.surface,c.accent,p),cornerRadius=CornerRadius(w*.28f))
            drawRoundRect(c.accent,cornerRadius=CornerRadius(w*.28f),style=Stroke(1.5.dp.toPx()))
            val a=Offset(w*.22f,w*.5f);val b=Offset(w*.44f,w*.72f);val z=Offset(w*.8f,w*.31f)
            if(p>0)drawLine(c.onAccent,a,a+(b-a)*min(1f,p*3),w*.1f,StrokeCap.Round)
            if(p>1f/3)drawLine(c.onAccent,b,b+(z-b)*((p*3-1)/2),w*.1f,StrokeCap.Round)
        }
        Caption(label)
    }
}

@Composable fun LajurSwitch(checked:Boolean, onChange:(Boolean)->Unit, label:String, modifier:Modifier=Modifier) {
    val c=palette
    val k by fraction(checked)
    val p=k.coerceIn(0f,1f)
    Row(modifier.heightIn(min=48.dp).toggleable(checked,role=Role.Switch,onValueChange=onChange),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Caption(label,Modifier.weight(1f,fill=false))
        Box(Modifier.width(58.dp).height(34.dp).background(lerp(c.surface,c.accent,p),pillShape).padding(4.dp)) {
            val stretch=8.dp*sin(PI.toFloat()*p)
            Box(Modifier.offset(x=24.dp*k-stretch/2).width(26.dp+stretch).height(26.dp)
                .background(lerp(c.ink,c.onAccent,p),pillShape))
        }
    }
}

@Composable fun LajurRadio(labels:List<String>, selected:Int, onSelect:(Int)->Unit, modifier:Modifier=Modifier) {
    Column(modifier.selectableGroup()) {
        labels.forEachIndexed { i,label ->
            val k by fraction(selected==i)
            Row(Modifier.fillMaxWidth().heightIn(min=50.dp).selectable(selected==i,role=Role.RadioButton) { onSelect(i) }
                .padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(22.dp).border(1.5.dp,if(selected==i)palette.accent else palette.hint,CircleShape),
                    contentAlignment=Alignment.Center) {
                    Box(Modifier.size(12.dp).scale(k.coerceAtLeast(0f)).background(palette.accent,CircleShape))
                }
                Caption(label)
            }
        }
    }
}

@Composable fun LajurFocusGroup(
    labels:List<String>, selected:Int, onSelect:(Int)->Unit, modifier:Modifier=Modifier
) {
    Row(modifier.focusGroup().horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        labels.forEachIndexed { i,label ->
            val c=palette
            val k by fraction(i==selected)
            val requester=remember { FocusRequester() }
            Box(Modifier.widthIn(min=106.dp).heightIn(min=54.dp).focusRequester(requester)
                .onFocusChanged { if(it.isFocused && selected!=i) onSelect(i) }
                .selectable(selected==i,role=Role.Tab) { if(!requester.requestFocus()) onSelect(i) }
                .border(2.dp,lerp(c.surface,c.accent,k.coerceIn(0f,1f)),c.shape).padding(14.dp),
                contentAlignment=Alignment.Center) {
                Caption(label)
                Box(Modifier.align(Alignment.BottomCenter).offset(y=6.dp).width(28.dp*k.coerceAtLeast(0f))
                    .height(2.dp).background(c.accent))
            }
        }
    }
}

@Composable fun LajurStars(
    rating:Int, onRate:(Int)->Unit, modifier:Modifier=Modifier, count:Int=5,
    description:(Int)->String={ "$it / $count" }
) {
    require(count in 1..20)
    Row(modifier.selectableGroup().horizontalScroll(rememberScrollState())) {
        for(i in 1..count) {
            val k by fraction(i<=rating)
            Box(Modifier.size(48.dp).selectable(i==rating,role=Role.RadioButton){onRate(i)}
                .semantics {contentDescription=description(i)},contentAlignment=Alignment.Center) {
                Caption(if(i<=rating)"★" else "☆",Modifier.scale(.85f+.21f*k)
                    .rotate(12f*sin(PI.toFloat()*k)),if(i<=rating)palette.accent else palette.hint,30)
            }
        }
    }
}

@Composable fun LajurSlider(
    value:Float, intervals:Int, onChange:(Float)->Unit, label:String, modifier:Modifier=Modifier,
    onPreview:(Float)->Unit={}
) {
    val c=palette
    LajurMagnet(value,intervals,onChange,modifier.padding(horizontal=16.dp)
        .semantics { contentDescription=label }) { x,down ->
        LaunchedEffect(x) { onPreview(x) }
        val k by fraction(down)
        Canvas(Modifier.fillMaxWidth().height(54.dp)) {
            val rtl=layoutDirection==LayoutDirection.Rtl
            fun at(pos:Float)=Offset((if(rtl)1-pos else pos)*size.width,center.y)
            drawLine(c.surface,at(0f),at(1f),8.dp.toPx(),StrokeCap.Round)
            drawLine(c.accent,at(0f),at(x),8.dp.toPx(),StrokeCap.Round)
            if(intervals<=32) for(i in 0..intervals) drawCircle(c.hint,1.6.dp.toPx(),at(i.toFloat()/intervals))
            drawCircle(c.ink,(12+3*k).dp.toPx(),at(x))
            drawCircle(c.onAccent,4.dp.toPx(),at(x))
        }
    }
}
