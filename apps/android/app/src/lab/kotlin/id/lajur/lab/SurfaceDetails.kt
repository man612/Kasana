package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.unit.dp

// Fade only at edges with more content. No offscreen layer, layout change or input target.
internal fun Modifier.softEdges(state:ScrollableState, surface:Color, bottom:Boolean=true)=drawWithCache {
    val edge=minOf(size.height*.13f,26.dp.toPx())
    val clear=surface.copy(alpha=0f)
    val top=Brush.verticalGradient(listOf(surface,clear),0f,edge.coerceAtLeast(1f))
    val tail=Brush.verticalGradient(listOf(clear,surface),size.height-edge,size.height.coerceAtLeast(1f))
    onDrawWithContent {
        drawContent()
        if(edge>0f) {
            val distance=when(state) {
                is ScrollState -> state.value.toFloat()
                is LazyListState -> if(state.firstVisibleItemIndex==0) state.firstVisibleItemScrollOffset.toFloat() else edge
                else -> edge
            }
            if(state.canScrollBackward) drawRect(top,size=Size(size.width,edge),alpha=(distance/edge).coerceIn(0f,1f))
            if(bottom && state.canScrollForward) {
                val opacity=if(state is ScrollState) ((state.maxValue-state.value)/edge).coerceIn(0f,1f) else 1f
                drawRect(tail,Offset(0f,size.height-edge),Size(size.width,edge),alpha=opacity)
            }
        }
    }
}

// The visible item reacts only while crossing the viewport boundary.
 // Reads are in the graphics layer; scrolling does not recompose or restart
 // a per-row timer. No per-item blur, bitmap, or changes to hit targets.
@Composable internal fun Modifier.edgeResponse(state:LazyListState,key:Any):Modifier {
    if (LocalReducedMotion.current) return this
    return graphicsLayer {
        val info=state.layoutInfo
        val item=info.visibleItemsInfo.firstOrNull { it.key==key }
        val band=36.dp.toPx()
        // Only turn the row once it actually crosses an edge. A tall chart
        // remains readable while its head is outside the viewport.
        val height = (item?.size ?: 1).coerceAtLeast(1)
        val top = if(item==null || !state.canScrollBackward) 0f
            else ((info.viewportStartOffset - item.offset) / minOf(band, height*.8f)).coerceIn(0f,1f)
        val bottom = if(item==null || !state.canScrollForward) 0f
            else ((item.offset+height-info.viewportEndOffset) / minOf(band,height*.8f)).coerceIn(0f,1f)
        val p = Motion.smooth(maxOf(top,bottom)) * (88.dp.toPx()/height).coerceAtMost(1f)
        transformOrigin=TransformOrigin(.5f,if (top>bottom) 0f else 1f)
        scaleX=1f-.048f*p
        scaleY=1f-.034f*p
        translationY=(if(top>bottom) -3f else 3f)*density*p
        clip=false
    }
}

@Composable internal fun Modifier.fadedScroll(state:ScrollState)=softEdges(state,style.popup).verticalScroll(state)

@Composable internal fun PanelList(modifier:Modifier,verticalArrangement:Arrangement.Vertical=Arrangement.Top,
    content:LazyListScope.()->Unit) {
    val state=rememberLazyListState()
    LazyColumn(modifier.softEdges(state,style.popup),state=state,verticalArrangement=verticalArrangement,content=content)
}

@Composable internal fun Badge(glyph:LajurGlyph,tone:Color=style.blue) {
    Box(Modifier.size(36.dp).background(tone.copy(.13f),RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
        LajurIcon(glyph,tone,Modifier.size(19.dp))
    }
}

@Composable internal fun RatioRail(values:List<Pair<Double,Color>>,modifier:Modifier=Modifier) {
    val total=values.sumOf { it.first.coerceAtLeast(0.0) }
    val base=style.text.copy(.09f)
    val clock=rememberReveal(values,Motion.ChartDuration)
    val shares = remember(values) {
        values.map { (value, color) -> (if (total>0.0) (value.coerceAtLeast(0.0)/total).toFloat() else 0f) to color }
    }
    Canvas(modifier.fillMaxWidth().height(7.dp)) {
        val r=CornerRadius(size.height/2)
        drawRoundRect(base,cornerRadius=r)
        if(total>0.0) {
            var x=0f
            shares.forEachIndexed { index, (fraction,color) ->
                val width=fraction*size.width
                val w=width * Motion.reveal(clock.value,index)
                if(w>0f) drawRoundRect(color,Offset(x,0f),Size(w,size.height),r)
                x+=width
            }
        }
    }
}

@Composable internal fun symbolColor(glyph:LajurGlyph):Color {
    val s=style
    return when(glyph) {
        LajurGlyph.Dial,LajurGlyph.Tag,LajurGlyph.Trash -> s.red
        LajurGlyph.Chart,LajurGlyph.Transfer,LajurGlyph.Shield,LajurGlyph.Gauge -> s.green
        LajurGlyph.Tiles,LajurGlyph.Group,LajurGlyph.Spark,LajurGlyph.Layers ->
            s.symbolPurple
        LajurGlyph.Target,LajurGlyph.Clock,LajurGlyph.Loan,LajurGlyph.Calendar ->
            s.symbolGold
        else -> s.blue
    }
}

@Composable internal fun PanelHeading(icon:LajurGlyph,title:String,detail:String?=null,
    tone:Color=symbolColor(icon),modifier:Modifier=Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical=3.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(11.dp)) {
        Badge(icon,tone)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Label(title,15,true)
            if(detail!=null) Label(detail,12,color=style.muted)
        }
    }
}

@Composable internal fun StageIndicator(step:Int,count:Int,title:String) {
    val s=style
    Column(Modifier.fillMaxWidth().padding(horizontal=4.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        ValuePair("${step+1} / $count",ink=s.muted,size=12){Label(title,13,true)}
        Row(horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            repeat(count) { i ->
                val fill=androidx.compose.animation.core.animateFloatAsState(if(i<=step)1f else 0f,
                    if(LocalReducedMotion.current) androidx.compose.animation.core.snap()
                    else Motion.stageSpring(),label="Stage progress")
                Canvas(Modifier.weight(1f).height(4.dp)) {
                    drawRoundRect(s.field,cornerRadius=CornerRadius(size.height/2))
                    drawRoundRect(s.blue,size=Size(size.width*fill.value.coerceIn(0f,1f),size.height),cornerRadius=CornerRadius(size.height/2))
                }
            }
        }
    }
}

@Composable internal fun StatTile(title:String,value:String,tone:Color,modifier:Modifier) {
    Column(modifier.background(tone.copy(.09f),RoundedCornerShape(12.dp)).padding(10.dp)) {
        Label(value,18,true,tone)
        Label(title,12,color=style.text)
    }
}
