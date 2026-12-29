package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.drawscope.clipRect
import kotlin.math.round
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
    if (LocalReducedMotion.current || !LocalLajurUi.current.motion.edgeResponse) return this
    val motion = LocalListMotion.current
    return graphicsLayer {
        val info=state.layoutInfo
        val item=info.visibleItemsInfo.firstOrNull { it.key==key }
        val speed = motion?.speed ?: 0f
        val force = kotlin.math.abs(speed)
        val band=(48f+force*23f).dp.toPx()
        val top=info.viewportStartOffset.toFloat()
        val bottom=info.viewportEndOffset.toFloat()
        val start=if (item==null || !state.canScrollBackward) 0f
            else ((top+band-item.offset-item.size)/band).coerceIn(0f,1f)
        val end=if (item==null || !state.canScrollForward) 0f
            else ((item.offset-bottom+band)/band).coerceIn(0f,1f)
        val p=Motion.smooth(maxOf(start,end))
        transformOrigin=TransformOrigin(.5f,if(start>end)1f else 0f)
        val side = end-start
        val outgoing = (side*speed).coerceAtLeast(0f)
        scaleX=1f-(.058f+.037f*force)*p
        scaleY=1f-(.14f+.15f*outgoing)*p
        rotationX=side*(4f+7f*force)*p
        cameraDistance=900.dp.toPx()
        translationY=side*(4f+6f*outgoing).dp.toPx()*p
        clip=false
    }
}

@Composable internal fun Modifier.fadedScroll(state:ScrollState)=softEdges(state,style.popup).verticalScroll(state)

@Composable internal fun PanelList(modifier:Modifier,verticalArrangement:Arrangement.Vertical=Arrangement.Top,
    content:LazyListScope.()->Unit): Unit = LajurSlot(UiPart.Section) {
    val state=rememberLazyListState()
    LazyColumn(modifier.softEdges(state,style.popup),state=state,verticalArrangement=verticalArrangement,content=content)
}

@Composable internal fun Badge(glyph:LajurGlyph,tone:Color=style.blue) {
    Box(Modifier.size(36.dp).reflectTone(tone, 36.dp).background(tone.copy(if (style.dark) .13f else .095f), RoundedCornerShape(12.dp)),contentAlignment=Alignment.Center) {
        LajurIcon(glyph,tone,Modifier.size(21.dp))
    }
}

@Composable internal fun RatioRail(values:List<Pair<Double,Color>>,modifier:Modifier=Modifier,privacy:State<Float>?=null): Unit = LajurSlot(UiPart.Ratio) {
    val total=values.sumOf { it.first.coerceAtLeast(0.0) }
    val base=style.text.copy(.09f)
    val clock=rememberReveal(values,Motion.ChartDuration)
    val shares = remember(values) {
        values.map { (value, color) -> (if (total>0.0) (value.coerceAtLeast(0.0)/total).toFloat() else 0f) to color }
    }
    // One outer silhouette. Adjacent shares meet on the same physical pixel.
    val shine = style.text.copy(if (style.dark) .16f else .04f)
    Canvas(modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(50))) {
        drawRect(base)
        val visible = 1f-(privacy?.value ?: 0f).coerceIn(0f,1f)
        if (total > 0.0 && visible > 0f) clipRect(right = size.width * Motion.smooth(clock.value) * visible) {
            var cumulative = 0f
            var start = 0f
            shares.forEach { (fraction, color) ->
                cumulative += fraction
                val end = round(cumulative * size.width).coerceAtMost(size.width)
                if (end > start) drawRect(color, Offset(start, 0f), Size(end - start, size.height))
                start = end
            }
            drawRect(shine, size = Size(size.width, size.height * .2f))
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
        LajurGlyph.Bell,LajurGlyph.Target,LajurGlyph.Clock,LajurGlyph.Loan,LajurGlyph.Calendar ->
            s.symbolGold
        else -> s.blue
    }
}

@Composable internal fun PanelHeading(icon:LajurGlyph,title:String,detail:String?=null,
    tone:Color=symbolColor(icon),modifier:Modifier=Modifier) {
    Row(modifier.fillMaxWidth().padding(vertical=LajurSpacing.space(3)),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(11))) {
        Badge(icon,tone)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
            Label(title,15,true)
            if(detail!=null) Label(detail,12,color=style.muted)
        }
    }
}

@Composable internal fun StageIndicator(step:Int,count:Int,title:String) {
    val s=style
    Column(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.caption),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        ValuePair("${step+1} / $count",ink=s.muted,size=12){Label(title,13,true)}
        Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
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
    Column(modifier.background(tone.copy(.09f),RoundedCornerShape(12.dp)).padding(LajurSpacing.control)) {
        Label(value,18,true,tone)
        Label(title,12,color=style.text)
    }
}
