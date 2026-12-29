package id.lajur.lab

import id.lajur.mobile.FormVariant
import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.input.TextFieldValue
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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import id.lajur.mobile.AmountInput

@Composable
internal fun Field(value: String, hint: String, tag: String, numeric: Boolean = false, amountSize: Int = 21,
    caption: Boolean = false, keyboardType: androidx.compose.ui.text.input.KeyboardType = androidx.compose.ui.text.input.KeyboardType.Text,
    issue: String? = null, change: (String) -> Unit) {
    val s = style
    if (numeric) {
        AmountInput(value, hint, tag, s.text, s.field, s.muted, groupSeparator=if(s.english) ',' else '.', fieldFontSize=amountSize, fontFamily=FontFamily.SansSerif) { change(entryDigits(it, s.english)) }
        return
    }
    val validation = changePhase(issue, Motion.PressDuration)
    @Composable fun input() {
        TextEntry(value, hint, tag, keyboard = KeyboardOptions(keyboardType = keyboardType), change = change)
    }
    if (!caption && issue == null) input() else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LocalLajurUi.current.metrics.captionGap)) {
            if (caption) Label(hint, 13, true, s.muted)
            input()
            if (issue != null) Label(issue, 13, color = s.red, modifier = Modifier.reform(validation, 0).semantics {
                liveRegion = LiveRegionMode.Polite
            })
        }
    }
}

// One focus ring for single and multi-line fields. Only the draw pass
// reads the spring, so typing never moves the surrounding form.
@Composable
private fun Modifier.fieldFace(s:Style): Modifier {
    var focused by remember { mutableStateOf(false) }
    val target = if (focused) 1f else 0f
    val focus = if (LocalReducedMotion.current) rememberUpdatedState(target)
        else animateFloatAsState(target, spring(Motion.TravelDamping, Motion.TravelStiffness), label="Field focus")
    return onFocusChanged { focused=it.isFocused }
        .background(s.field,RoundedCornerShape(LajurSpacing.fieldRadius))
        .drawWithContent {
            drawContent()
            val progress = focus.value.coerceIn(0f,1f)
            val stroke = (0.8f + 0.7f * progress).dp.toPx()
            if (progress > 0f && size.minDimension > stroke*2) {
                val ink=s.blue.copy(.9f * progress)
                drawRoundRect(ink, Offset(stroke,stroke),
                    Size(this.size.width - stroke * 2, this.size.height - stroke * 2), CornerRadius(LajurSpacing.fieldRadius.toPx()-stroke), style=Stroke(stroke))
            }
        }
}

@Composable
internal fun TextEntry(value: String, hint: String, tag: String, lines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    leading: (@Composable () -> Unit)? = null,
    fieldDescription: String = hint,
    change: (String) -> Unit): Unit = LajurSlot(UiPart.TextField) {
    val s = style
    val size = 15
    LedgerTextInput(value, change, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = fieldDescription }
        .componentEntrance(3).heightIn(min = LocalLajurUi.current.metrics.fieldHeight).fieldFace(s),
        textStyle = lajurType(size, color = s.text),
        cursorBrush = SolidColor(s.text), singleLine = lines == 1, maxLines = lines,
        keyboardOptions = keyboard, visualTransformation = transformation,
        decorationBox = { editor ->
            Row(Modifier.padding(LocalLajurUi.current.metrics.fieldPadding), verticalAlignment = Alignment.CenterVertically) {
                if (leading != null) { leading(); Spacer(Modifier.width(LocalLajurUi.current.metrics.fieldIconGap)) }
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) Label(hint, size, color = s.muted, lines=1)
                    editor()
                }
            }
        })
}

@Composable
internal fun MultilineField(value:String,hint:String,tag:String,change:(String)->Unit): Unit = LajurSlot(UiPart.Notes) {
    val s=style
    LedgerTextInput(value,change,Modifier.fillMaxWidth().testTag(tag).semantics{contentDescription=hint}
        .componentEntrance(3).heightIn(min=110.dp,max=180.dp).fieldFace(s).padding(LajurSpacing.content),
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
    val page = LocalPage.current
    var bodyHeight by remember { mutableIntStateOf(0) }
    LocalLajurUi.current.Form(FormVariant.Sheet, Modifier.fillMaxWidth(), LajurSpacing.item, body = {
        Column(Modifier.weight(1f,fill=page).onSizeChanged { bodyHeight=it.height }.drawWithContent {
            clipRect(bottom=(size.height + delta()).coerceIn(0f,size.height)) { this@drawWithContent.drawContent() }
        }.then(if(fadeEdges) Modifier.fadedScroll(scroll) else Modifier.verticalScroll(scroll)).fillMaxWidth(),
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.item),content=body)
    }) {
        Column(Modifier.fillMaxWidth().offset { IntOffset(0,delta().coerceAtLeast(-bodyHeight)) },
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) { footer() }
    }
}

// Single input boundary for the book, inline search and identity. Each variant
// supplies its own keyboard and decoration. Values never leave the caller.
@Composable
internal fun LedgerTextInput(
    value: String, change: (String) -> Unit, modifier: Modifier,
    textStyle: androidx.compose.ui.text.TextStyle, cursorBrush: Brush,
    enabled: Boolean = true, singleLine: Boolean = true, minLines: Int = 1,
    maxLines: Int = if (singleLine) 1 else Int.MAX_VALUE,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: androidx.compose.foundation.text.KeyboardActions = androidx.compose.foundation.text.KeyboardActions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    interactionSource: MutableInteractionSource? = null,
    decorationBox: @Composable (@Composable () -> Unit) -> Unit
) {
    BasicTextField(value, change, modifier, enabled = enabled, textStyle = LocalLajurUi.current.typography(UiPart.TextField, textStyle),
        cursorBrush = cursorBrush, singleLine = singleLine, minLines = minLines, maxLines = maxLines,
        keyboardOptions = keyboardOptions, keyboardActions = keyboardActions, interactionSource = interactionSource,
        visualTransformation = visualTransformation, decorationBox = decorationBox)
}

// Editors with a custom keypad own the selection, composing region and digit layout.
// Passing the complete value avoids losing the caret during grouping or a paste.
@Composable
internal fun LedgerTextInput(
    value: TextFieldValue, change: (TextFieldValue) -> Unit, modifier: Modifier,
    textStyle: androidx.compose.ui.text.TextStyle, cursorBrush: Brush, enabled: Boolean,
    keyboardOptions: KeyboardOptions, visualTransformation: VisualTransformation,
    onTextLayout: (TextLayoutResult) -> Unit
) {
    BasicTextField(value, change, modifier, enabled = enabled, singleLine = true,
        textStyle = LocalLajurUi.current.typography(UiPart.TextField, textStyle), cursorBrush = cursorBrush, keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation, onTextLayout = onTextLayout)
}
