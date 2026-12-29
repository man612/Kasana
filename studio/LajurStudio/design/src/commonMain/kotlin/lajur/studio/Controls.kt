package lajur.studio

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import lajur.kit.*

enum class Emphasis { Primary, Secondary, Destructive }
enum class MotionStyle(val label:String,val spec:LajurSpec) {
    Precise("Halus",LajurSpec.Precise), Smooth("Luwes",LajurSpec.Default),
    Expressive("Ekspresif",LajurSpec.Elastic), Reduced("Minim",LajurSpec.Default.copy(reduced=true))
}

@Composable fun StudioAction(
    title:String, onClick:()->Unit, modifier:Modifier=Modifier, enabled:Boolean=true,
    emphasis:Emphasis=Emphasis.Primary, compact:Boolean=false, bare:Boolean=false,
    icon:(@Composable ()->Unit)?=null
) {
    val theme=t
    val fg=when {
        !enabled->theme.dim
        emphasis==Emphasis.Destructive->theme.danger
        bare->theme.accent
        emphasis==Emphasis.Primary->theme.canvas
        else->theme.ink
    }
    val bg=when {
        bare->Color.Transparent
        !enabled->theme.raised
        emphasis==Emphasis.Destructive->theme.danger.copy(.12f)
        emphasis==Emphasis.Primary->theme.accent
        else->theme.raised
    }
    val shape=RoundedCornerShape(theme.buttonRadius)
    val spec=LocalLajur.current
    val pressedSpec=spec.copy(pressScale=(1f-if(compact)theme.compactPress else theme.widePress).coerceIn(.8f,1f))
    CompositionLocalProvider(LocalLajur provides pressedSpec){
        Row(modifier.heightIn(min=maxOf(theme.touch,if(compact)theme.fieldHeight else theme.actionHeight))
            .clip(shape).background(bg).lajurClick(enabled=enabled,onClick=onClick)
            .padding(horizontal=if(compact)theme.compactInset else theme.actionInset,vertical=theme.actionVertical),
            horizontalArrangement=Arrangement.spacedBy(theme.iconGap,Alignment.CenterHorizontally),
            verticalAlignment=Alignment.CenterVertically) {
            icon?.invoke()
            StudioText(title,TypeRole.Name,Modifier.weight(1f,fill=false),fg,TextAlign.Center)
        }
    }
}

@Composable fun StudioCard(modifier:Modifier=Modifier,content:@Composable ColumnScope.()->Unit){
    Column(modifier.clip(RoundedCornerShape(t.radius)).background(t.surface),content=content)
}

@Composable fun StudioSegments(
    labels:List<String>, active:Int, select:(Int)->Unit, modifier:Modifier=Modifier,
    enabled:(Int)->Boolean={true}, tag:((Int)->String)?=null
){
    if(labels.isEmpty())return
    val theme=t
    val motion=LocalLajur.current
    val scroll=rememberScrollState()
    val scopeDensity=LocalDensity.current
    BoxWithConstraints(modifier.fillMaxWidth().clip(RoundedCornerShape(theme.fieldRadius))
        .background(theme.raised).selectableGroup()) {
        val w=maxOf(if(constraints.hasBoundedWidth) maxWidth/labels.size else 0.dp,86.dp*scopeDensity.fontScale.coerceAtLeast(1f))
        LaunchedEffect(active,w,scroll.maxValue){
            val x=with(scopeDensity){(w*active+w/2).roundToPx()}-scroll.viewportSize/2
            val target=x.coerceIn(0,scroll.maxValue)
            if(target!=scroll.value) {
                if(motion.reduced)scroll.scrollTo(target)
                else scroll.animateScrollTo(target,motion.timed(Tempo.Select))
            }
        }
        Row(Modifier.horizontalScroll(scroll)) {
            labels.forEachIndexed { i,label->
                val selected=i==active
                val usable=enabled(i)
                val fill by animateColorAsState(if(selected)theme.accent else Color.Transparent,
                    motion.timed(Tempo.Fast),label="Terpilih")
                val text by animateColorAsState(if(selected)theme.canvas else if(usable)theme.ink else theme.dim,
                    motion.timed(Tempo.Fast),label="Label")
                Box(Modifier.width(w).heightIn(min=theme.fieldHeight).then(if(tag==null)Modifier else Modifier.testTag(tag(i)))
                    .semantics {this.selected=selected}.lajurClick(enabled=usable,role=Role.Tab){select(i)}
                    .padding(4.dp).background(fill,RoundedCornerShape(theme.fieldRadius-3.dp)).padding(8.dp),
                    contentAlignment=Alignment.Center) {
                    StudioText(label,TypeRole.Body,color=text,align=TextAlign.Center)
                }
            }
        }
    }
}

@Composable fun StudioForm(
    modifier:Modifier,gap:Dp,header:@Composable ColumnScope.()->Unit,
    body:@Composable ColumnScope.()->Unit,footer:@Composable ColumnScope.()->Unit
){
    Column(modifier,verticalArrangement=Arrangement.spacedBy(gap)) {
        header()
        body()
        footer()
    }
}
