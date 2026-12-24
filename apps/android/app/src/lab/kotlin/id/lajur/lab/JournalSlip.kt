package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// A detachable stub shares the receipt's paper tint. Perforations are
// confined to the divider so the controls can reflow independently.
@Composable
internal fun JournalSlip(modifier: Modifier=Modifier, content:@Composable ColumnScope.()->Unit) {
    val s=style
    val paper=if(LocalSheetContent.current)s.sheetCard else s.card
    Column(modifier.fillMaxWidth().resizeForContent().clip(RoundedCornerShape(17.dp))
        .background(paper).padding(vertical=6.dp),content=content)
}

@Composable
internal fun SlipSeam() {
    val s=style
    val background=if(LocalSheetContent.current) s.popup else s.canvas
    Spacer(Modifier.fillMaxWidth().height(12.dp).drawWithCache {
        val seam=PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),4.dp.toPx()))
        val edge=6.dp.toPx()
        onDrawBehind {
            drawLine(s.muted.copy(.4f),Offset(edge*2,center.y),Offset(size.width-edge*2,center.y),
                1.dp.toPx(),pathEffect=seam)
            drawCircle(background,edge,Offset(0f,center.y))
            drawCircle(background,edge,Offset(size.width,center.y))
        }
    })
}

@Composable
internal fun SlipStamp(label:String, value:String, glyph:LajurGlyph, tag:String) {
    val s=style
    val phase=changePhase(value,Motion.FilterChipDuration)
    Row(Modifier.fillMaxWidth().padding(horizontal=14.dp,vertical=6.dp),
        horizontalArrangement=Arrangement.spacedBy(12.dp),verticalAlignment=Alignment.CenterVertically) {
        Box(Modifier.size(38.dp).background(s.field,RoundedCornerShape(13.dp)),
            contentAlignment=Alignment.Center) { LajurIcon(glyph,s.text,Modifier.size(22.dp)) }
        Column(Modifier.weight(1f)) {
            Label(label,12,true,s.muted,Modifier.reform(changePhase(label),0))
            Label(value,18,true,modifier=Modifier.testTag(tag).reform(phase,0).semantics { liveRegion=LiveRegionMode.Polite })
        }
        // Short printed bars are decoration, never derived from a transaction.
        Canvas(Modifier.size(44.dp,26.dp).graphicsLayer { scaleY=.82f+.18f*(phase?.value ?: 1f) }) {
            var x=0f
            repeat(13) { i ->
                val width=if(i%5==1)3.dp.toPx() else if(i%3==0)2.dp.toPx() else 1.dp.toPx()
                drawRect(s.muted.copy(.50f),Offset(x,0f),Size(width,size.height))
                x+=width+1.6.dp.toPx()
            }
        }
    }
}

@Composable
internal fun JournalSearch(query:String, filterCount:Int, model:LabModel, edit:()->Unit) {
    val s=style
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val reduce=LocalReducedMotion.current
    val open=focused || query.isNotEmpty()
    val press=animateFloatAsState(if(open)1f else 0f,if(reduce)snap() else Motion.choiceSpec(),label="Journal search")
    val filterPhase=animateFloatAsState(if(filterCount>0)1f else 0f,if(reduce)snap() else Motion.choiceSpec(),label="Filter ink")
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=8.dp)) {
        val wide=maxWidth>=300.dp && LocalDensity.current.fontScale<=1.2f
        val search=s("Cari transaksi","Search transactions")
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            androidx.compose.foundation.text.BasicTextField(query, { input -> model.update { copy(filter=input.take(100)) } },
                Modifier.weight(1f).heightIn(min=48.dp).testTag("search")
                    .semantics { contentDescription=search }.onFocusChanged { focused=it.isFocused }
                    .clip(RoundedCornerShape(24.dp)).background(s.field)
                    .drawWithCache {
                        val outline=Stroke(1.25.dp.toPx())
                        onDrawBehind {
                            drawRoundRect(s.blue.copy(.76f*press.value.coerceIn(0f,1f)),cornerRadius=CornerRadius(24.dp.toPx()),style=outline)
                        }
                    },
                textStyle=lajurType(15,color=s.text),cursorBrush=SolidColor(s.blue),singleLine=true,
                decorationBox={ editor ->
                    Row(Modifier.fillMaxWidth().padding(start=12.dp,end=4.dp),verticalAlignment=Alignment.CenterVertically) {
                        LajurIcon(LajurGlyph.Search,if(open)s.blue else s.muted,
                            Modifier.size(20.dp).graphicsLayer { rotationZ=-16f*press.value })
                        Spacer(Modifier.width(8.dp))
                        Box(Modifier.weight(1f)) {
                            if(query.isEmpty()) Label(if(wide) search else s("Cari","Search"),14,color=s.muted,lines=1)
                            editor()
                        }
                        if(open) Box(Modifier.size(48.dp).testTag("journal-clear")
                            .semantics { contentDescription=s("Hapus pencarian","Clear search") }
                            .motionIconClick { model.update { copy(filter="") }; focus.clearFocus() }
                            .graphicsLayer { alpha=press.value.coerceIn(0f,1f); rotationZ=60f*(1f-press.value) },
                            contentAlignment=Alignment.Center) { LajurIcon(LajurGlyph.Clear,s.text,Modifier.size(20.dp)) }
                    }
                })
            val title=s("Filter transaksi","Filter transactions")
            val ink=s.text
            Row(Modifier.testTag("journal-filters").semantics {
                contentDescription=title
                selected=filterCount>0
                stateDescription=s("$filterCount filter aktif","$filterCount active filters")
            }.motionIconClick { focus.clearFocus(); edit() }
                .sizeIn(minHeight=48.dp,minWidth=48.dp).drawWithCache {
                    onDrawBehind {
                        drawRoundRect(lerp(s.field,s.text.copy(.065f).compositeOver(s.field),filterPhase.value.coerceIn(0f,1f)),cornerRadius=CornerRadius(24.dp.toPx()))
                    }
                }.resizeForContent().padding(horizontal=12.dp),
                horizontalArrangement=Arrangement.spacedBy(7.dp,Alignment.CenterHorizontally),verticalAlignment=Alignment.CenterVertically) {
                LajurIcon(LajurGlyph.Sliders,ink,Modifier.size(20.dp).graphicsLayer { rotationZ=-12f*filterPhase.value*(1f-filterPhase.value)*4f })
                if(wide && !open) Label("Filter",13,true,ink)
                val numberPhase=changePhase(filterCount,Motion.FilterChipDuration)
                if(filterCount>0) Box(Modifier.reform(numberPhase,0).sizeIn(minWidth=20.dp,minHeight=20.dp)
                    .background(s.text,RoundedCornerShape(50)).padding(horizontal=4.dp),
                    contentAlignment=Alignment.Center) {
                    Label(filterCount.toString(),12,true,s.actionText)
                }
            }
        }
    }
}
