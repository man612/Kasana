package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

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
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.layout.layout
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.ImeAction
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
internal fun JournalSlip(modifier: Modifier=Modifier, content:@Composable ColumnScope.()->Unit): Unit = LajurSlot(UiPart.Sheet) {
    val s=style
    val paper=if(LocalSheetContent.current)s.sheetCard else s.card
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(17.dp)).resizeForContent()
        .background(paper).padding(vertical=LajurSpacing.compact),content=content)
}

@Composable
internal fun SlipSeam(): Unit = LajurSlot(UiPart.Rule) {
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
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item),verticalAlignment=Alignment.CenterVertically) {
        Badge(glyph,symbolColor(glyph))
        Column(Modifier.weight(1f)) {
            Label(label,12,true,s.muted,Modifier.reform(changePhase(label),0))
            Label(value,18,true,modifier=Modifier.testTag(tag).semantics { liveRegion=LiveRegionMode.Polite },rollCount=true)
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

// The same editor survives expansion, IME dismissal and result changes.
@Composable
internal fun JournalSearch(query:String, filterCount:Int, model:LabModel, edit:()->Unit,
    kind:Kind?, count:Int, selecting:Boolean, kindsOpen:Boolean, periodsOpen:Boolean, oldestFirst:MutableState<Boolean>,
    toggleKinds:()->Unit, togglePeriods:()->Unit): Unit = LajurSlot(UiPart.Search) {
    val s=style
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    var focused by remember { mutableStateOf(false) }
    val reduce=LocalReducedMotion.current
    @Composable fun phase(active:Boolean, name:String)=animateFloatAsState(if(active)1f else 0f,
        if(reduce)snap() else Motion.choiceSpec(),label=name)
    val press=phase(focused,"Journal search")
    val disclosure=phase(kindsOpen,"Entry type")
    val filterInk=phase(filterCount>0,"Active criteria")
    val period=phase(periodsOpen,"Period summary")
    val search=s("Cari transaksi","Search transactions")
    @Composable fun Tools(modifier:Modifier, explain:Boolean=false) {
        Row(modifier,verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(3))) {
            val type=kind?.let(s::kind) ?: s("Semua","All")
            val tone=when(kind) {
                Kind.Expense -> s.red
                Kind.Income -> s.green
                Kind.Transfer -> s.blue
                null -> s.text
            }
            Row(Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget).testTag("journal-kinds").semantics {
                contentDescription=s("Jenis transaksi","Transaction type")
                stateDescription=type+if(kindsOpen)s(", terbuka",", expanded") else s(", tertutup",", collapsed")
            }.motionClick { focus.clearFocus(); toggleKinds() }
                .clip(RoundedCornerShape(24.dp)).drawWithCache {
                    onDrawBehind { drawRect(lerp(s.field,tone.copy(.13f).compositeOver(s.field),disclosure.value.coerceIn(0f,1f))) }
                }.padding(horizontal=LajurSpacing.space(5)),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.caption,Alignment.CenterHorizontally)) {
                Label(type,13,true,tone,Modifier.weight(1f,fill=false).reform(changePhase(kind),0))
                Box(Modifier.graphicsLayer { rotationZ=90f-180f*disclosure.value }) { ChoiceChevron() }
            }
            if(count>0) {
                val total=count.toString()+s(" catatan"," entries")
                // The target stays fixed. The capsule has room for both end caps, even with one digit.
                Box(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("journal-periods")
                    .semantics {
                        contentDescription=s("Ringkasan periode","Period summary")+", "+total
                        stateDescription=if(periodsOpen)s("Terbuka","Expanded") else s("Tertutup","Collapsed")
                    }.motionClick { focus.clearFocus(); togglePeriods() },contentAlignment=Alignment.Center) {
                    Row(Modifier.sizeIn(minWidth=84.dp,minHeight=LajurSpacing.touchTarget)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .drawWithCache {
                            val active=s.blue.copy(.16f).compositeOver(s.field)
                            onDrawBehind { drawRect(lerp(s.field,active,period.value.coerceIn(0f,1f))) }
                        }.padding(horizontal=10.dp,vertical=4.dp),
                        verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(5),Alignment.CenterHorizontally)) {
                        Box(Modifier.size(22.dp).testTag("journal-period-icon"),contentAlignment=Alignment.Center) {
                            LajurIcon(LajurGlyph.Calendar,lerp(s.text,s.blue,period.value.coerceIn(0f,1f)),Modifier.size(19.dp))
                        }
                        Label(count.toString(),13,true,modifier=Modifier.testTag("journal-count"),rollCount=true)
                        if (explain) Label(s("hasil","results"),12,color=s.muted)
                        DisclosureArrow(periodsOpen)
                    }
                }
                if(selecting) LajurIconButton(s("Pilih","Select"),{
                    focus.clearFocus()
                    model.update { copy(panel=Panel.Batch,saveFailed=false,saved=false) }
                },Modifier.testTag("journal-select"),base=s.field) {
                    LajurIcon(LajurGlyph.Checklist,s.blue,Modifier.size(21.dp))
                }
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.compact)) {
        val scale=LocalDensity.current.fontScale
        val availableWidth=maxWidth
        val stacked=maxWidth<478.dp || scale>1.10f || count>=1000 || (kind!=null && maxWidth<395.dp) || (query.isNotEmpty() && !focused)
        val allocation=if(count==0) 112.dp else (if(selecting) 229.dp else 178.dp)
        Column {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                LedgerTextInput(query, { input -> model.update { copy(filter=input.take(100)) } },
                    Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget).testTag("search")
                        .semantics { contentDescription=search }.onFocusChanged { focused=it.isFocused }
                        .clip(RoundedCornerShape(24.dp)).background(s.field)
                        .drawWithCache {
                            val outline=Stroke(1.25.dp.toPx())
                            onDrawBehind {
                                drawRoundRect(s.blue.copy(.76f*press.value.coerceIn(0f,1f)),cornerRadius=CornerRadius(24.dp.toPx()),style=outline)
                            }
                        },
                    keyboardOptions=KeyboardOptions(imeAction=ImeAction.Search),
                    keyboardActions=KeyboardActions(onSearch={focus.clearFocus()}),
                    textStyle=lajurType(15,color=s.text),cursorBrush=SolidColor(s.blue),singleLine=true,
                    decorationBox={ editor ->
                        Row(Modifier.fillMaxWidth().padding(start=10.dp,end=3.dp),verticalAlignment=Alignment.CenterVertically) {
                            LajurIcon(LajurGlyph.Search,if(focused || query.isNotEmpty())s.blue else s.muted,
                                Modifier.size(20.dp).graphicsLayer { rotationZ=-16f*press.value })
                            Spacer(Modifier.width(LajurSpacing.caption))
                            Box(Modifier.weight(1f)) {
                                if(query.isEmpty() && (focused || stacked || availableWidth-allocation>=116.dp && scale<=1.05f))
                                    Label(if(stacked || focused) search else s("Cari","Find"),if(focused || stacked)14 else 13,color=s.muted,lines=1)
                                editor()
                            }
                            if(focused || (stacked && query.isNotEmpty())) Box(Modifier.size(48.dp).testTag("journal-clear")
                                .semantics { contentDescription=s("Hapus pencarian","Clear search") }
                                .motionIconClick { model.update { copy(filter="") }; focus.clearFocus() }
                                .graphicsLayer { rotationZ=60f*(1f-press.value) },
                                contentAlignment=Alignment.Center) { LajurIcon(LajurGlyph.Clear,s.text,Modifier.size(20.dp)) }
                        }
                    })
                Spacer(Modifier.width(LajurSpacing.space(3)))
                Box(Modifier.size(48.dp).testTag("journal-filters").semantics {
                    contentDescription=s("Filter transaksi","Filter transactions")
                    selected=filterCount>0
                    stateDescription=s("$filterCount filter aktif","$filterCount active filters")
                }.motionIconClick { focus.clearFocus(); edit() },contentAlignment=Alignment.Center) {
                    Spacer(Modifier.size(LajurSpacing.iconFace).background(
                        if (filterCount > 0) s.blue.copy(.15f) else s.field, RoundedCornerShape(50)))
                    LajurIcon(LajurGlyph.Sliders,if(filterCount>0)s.blue else s.text,Modifier.size(21.dp)
                        .graphicsLayer { rotationZ=-48f*filterInk.value*(1f-filterInk.value) })
                    if(filterCount>0) Box(Modifier.align(Alignment.TopEnd).reform(changePhase(filterCount),0)
                        .sizeIn(minWidth=17.dp,minHeight=17.dp).background(s.text,RoundedCornerShape(50))
                        .padding(horizontal=LajurSpacing.space(3)),contentAlignment=Alignment.Center) {
                        Label(filterCount.toString(),11,true,s.actionText)
                    }
                }
                if(count > 1 && !focused) {
                    val order = if (oldestFirst.value) s("Terlama","Oldest") else s("Terbaru","Newest")
                    val next = if (oldestFirst.value) s("Terbaru dahulu","Newest first") else s("Terlama dahulu","Oldest first")
                    Box(Modifier.heightIn(min = LajurSpacing.touchTarget).testTag("journal-order")
                        .semantics { contentDescription = s("Urutan transaksi","Entry order"); stateDescription = order; onClick(label = next, action = null) }
                        .motionClick { oldestFirst.value = !oldestFirst.value }
                        .padding(horizontal = LajurSpacing.space(7)), contentAlignment = Alignment.Center) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if(scale <= 1.3f) Label(order,13,true,if(oldestFirst.value)s.blue else s.text)
                            Box(Modifier.size(18.dp).graphicsLayer { rotationZ = if(oldestFirst.value) -90f else 90f },
                                contentAlignment = Alignment.Center) { ChoiceChevron() }
                        }
                    }
                }
                // Animate only the trailing allocation. Keep focus and cursor on the original node.
                if(!stacked) Tools(Modifier.clipToBounds().layout { child, c ->
                    val w=allocation.roundToPx().coerceAtMost(c.maxWidth-48.dp.roundToPx())
                    val placeable=child.measure(c.copy(minWidth=w,maxWidth=w))
                    val width=(w*(1f-press.value.coerceIn(0f,1f))).toInt()
                    layout(width,placeable.height) { if(width>0) placeable.placeRelative(0,0) }
                }.graphicsLayer { alpha=(1f-press.value*1.5f).coerceIn(0f,1f) })
            }
            if(stacked) Tools(Modifier.fillMaxWidth().padding(top=4.dp), scale <= 1.1f && availableWidth >= 305.dp && count < 10000)
        }
    }
}
