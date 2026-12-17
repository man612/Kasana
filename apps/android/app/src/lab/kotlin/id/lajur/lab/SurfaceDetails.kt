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
    val edge=minOf(size.height*.13f,22.dp.toPx())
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
    val clock=rememberReveal(values,390)
    Canvas(modifier.fillMaxWidth().height(7.dp)) {
        val r=CornerRadius(size.height/2)
        drawRoundRect(base,cornerRadius=r)
        if(total>0.0) {
            var x=0f
            for ((value,color) in values) {
                val w=(value.coerceAtLeast(0.0)/total).toFloat()*size.width*Motion.smooth(clock.value)
                if(w>0f) drawRoundRect(color,Offset(x,0f),Size(w,size.height),r)
                x+=w
            }
        }
    }
}
