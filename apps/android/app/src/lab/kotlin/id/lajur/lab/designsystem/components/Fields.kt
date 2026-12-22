package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import id.lajur.mobile.AmountInput

@Composable
internal fun Field(value: String, hint: String, tag: String, numeric: Boolean = false, amountSize: Int = 21, change: (String) -> Unit) {
    val s = style
    if (numeric) {
        AmountInput(value, hint, tag, s.text, s.field, s.muted, groupSeparator=if(s.english) ',' else '.', fieldFontSize=amountSize, fontFamily=FontFamily.SansSerif) { change(entryDigits(it, s.english)) }
        return
    }
    TextEntry(value, hint, tag, change=change)
}

@Composable
internal fun TextEntry(value: String, hint: String, tag: String, lines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    leading: (@Composable () -> Unit)? = null,
    fieldDescription: String = hint,
    change: (String) -> Unit) {
    val s = style
    val size = 15
    var focused by remember { mutableStateOf(false) }
    val target = if (focused) 1f else 0f
    val focus = if (LocalReducedMotion.current) rememberUpdatedState(target)
        else animateFloatAsState(target, Motion.detent(), label="Field focus")
    BasicTextField(value, change, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = fieldDescription }
        .onFocusChanged { focused = it.isFocused }
        .componentEntrance(3).heightIn(min = 52.dp).background(s.field, RoundedCornerShape(LajurSpacing.fieldRadius))
        .drawWithContent {
            drawContent()
            val progress = focus.value.coerceIn(0f,1f)
            if (progress > 0f) {
                val stroke = (1.5.dp.toPx() * progress)
                drawRoundRect(s.blue.copy(.78f * progress), Offset(stroke,stroke),
                    Size((this.size.width - stroke*2).coerceAtLeast(0f),(this.size.height - stroke*2).coerceAtLeast(0f)), CornerRadius(16.dp.toPx()), style=Stroke(stroke))
            }
        },
        textStyle = lajurType(size, color = s.text),
        cursorBrush = SolidColor(s.text), singleLine = lines == 1, maxLines = lines,
        keyboardOptions = keyboard, visualTransformation = transformation,
        decorationBox = { editor ->
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) { leading(); Spacer(Modifier.width(10.dp)) }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Label(hint, size, color = s.muted, lines=1)
                    editor()
                }
            }
        })
}

@Composable
internal fun MultilineField(value:String,hint:String,tag:String,change:(String)->Unit){
    val s=style
    var focused by remember{mutableStateOf(false)}
    BasicTextField(value,change,Modifier.fillMaxWidth().testTag(tag).semantics{contentDescription=hint}
        .onFocusChanged{focused=it.isFocused}.heightIn(min=110.dp,max=180.dp)
        .background(s.field,RoundedCornerShape(LajurSpacing.fieldRadius))
        .border(1.5.dp,if(focused)s.blue.copy(.78f)else Color.Transparent,RoundedCornerShape(LajurSpacing.fieldRadius)).padding(14.dp),
        textStyle=lajurType(13, color=s.text),
        cursorBrush=SolidColor(s.text),singleLine=false,minLines=4,maxLines=8,
        decorationBox={editor->Box{if(value.isEmpty())Label(hint,13,color=s.muted);editor()}})
}

// The parent sheet supplies a finite safe-area height. Only the content is
// scrollable; the action and error state occupy the bottom of the same material.
// Read only during drawing/placement, never recompose the form per animation frame.
internal val LocalSheetDelta = staticCompositionLocalOf<() -> Int> { { 0 } }

@Composable
internal fun FormWithPinnedAction(body:@Composable ColumnScope.()->Unit,footer:@Composable ()->Unit) {
    ScrollableFormWithPinnedAction(rememberScrollState(),body,footer)
}

@Composable
internal fun ScrollableFormWithPinnedAction(scroll:ScrollState,body:@Composable ColumnScope.()->Unit,
                                            footer:@Composable ()->Unit,fadeEdges:Boolean=true) {
    val delta = LocalSheetDelta.current
    var bodyHeight by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        Column(Modifier.weight(1f,fill=false).onSizeChanged { bodyHeight=it.height }.drawWithContent {
            clipRect(bottom=(size.height + delta()).coerceIn(0f,size.height)) { this@drawWithContent.drawContent() }
        }.then(if(fadeEdges) Modifier.fadedScroll(scroll) else Modifier.verticalScroll(scroll)).fillMaxWidth(),
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.item),content=body)
        Column(Modifier.fillMaxWidth().offset { IntOffset(0,delta().coerceAtLeast(-bodyHeight)) }
            .then(if(LocalSheetContent.current) Modifier.background(style.popup) else Modifier),
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) { footer() }
    }
}
