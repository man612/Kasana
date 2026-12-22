package id.lajur.mobile

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

// Keep the editable value and ledger parser unchanged. The separator is presentation
// only, and both offset directions are monotone so cursor/selection survive grouping.
internal class RupiahGrouping(private val separator: Char) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val raw=text.text
        if(raw.length<=3 || raw.any{it !in '0'..'9'}) return TransformedText(text,OffsetMapping.Identity)
        val output=StringBuilder()
        val forward=IntArray(raw.length+1)
        val reverse=mutableListOf(0)
        raw.forEachIndexed { i,digit->
            if(i>0 && (raw.length-i)%3==0) {
                output.append(separator)
                reverse.add(i)
            }
            forward[i]=output.length
            output.append(digit)
            reverse.add(i+1)
        }
        forward[raw.length]=output.length
        return TransformedText(AnnotatedString(output.toString()),object:OffsetMapping {
            override fun originalToTransformed(offset:Int)=forward[offset]
            override fun transformedToOriginal(offset:Int)=reverse[offset]
        })
    }
}

// The editable node and the accounting value change immediately. Paint only
// the current glyphs, even on interruption. Never keep an outgoing text layer.
private val DigitSettle = CubicBezierEasing(.20f,.74f,.23f,1f)
val LocalAmountMotion = staticCompositionLocalOf { false }

class DigitRoll internal constructor(
    private val current: String, private val first: Int,
    private val direction: Int, private val editing: Boolean,
    internal val progress: Animatable<Float, androidx.compose.animation.core.AnimationVector1D>
) {
    internal val animated get() = direction != 0
    var layout: TextLayoutResult? = null
    val paint: Modifier = if (direction == 0) Modifier else Modifier.drawWithContent {
        val phase = progress.value
        val run = layout
        if (phase >= 1f || run == null || run.layoutInput.text.text != current ||
            run.lineCount != 1 || run.size.width > size.width + 1f || run.didOverflowWidth ||
            first !in current.indices || size.height <= 0f) {
            drawContent()
        } else {
            // Group adjacent digits into at most three strips. Separators follow
            // their digits. A stable prefix and the currency sign stay fixed.
            val start = run.getBoundingBox(first).left.coerceIn(0f, size.width)
            if (start > 0f) clipRect(right = start) { this@drawWithContent.drawContent() }
            val count = minOf(3, current.length - first)
            var left = start
            for (i in 0 until count) {
                val next = first + (current.length - first) * (i + 1) / count
                val right = if (i == count - 1) size.width else
                    run.getBoundingBox(next).left.coerceIn(left, size.width)
                val t = ((phase - .055f * i) / (1f - .055f * i)).coerceIn(0f, 1f)
                // Keep the entire new glyph within its line box. If its
                // typographic bounds fill the line, use a stationary current
                // glyph with a small vertical compression. Never paint a second value.
                var upper = size.height
                var lower = 0f
                val from = first + (current.length-first)*i/count
                for (j in from until next) {
                    val box = run.getBoundingBox(j)
                    upper = minOf(upper, box.top)
                    lower = maxOf(lower, box.bottom)
                }
                val room = (if (direction > 0) size.height-lower else upper).coerceAtLeast(0f)
                val distance = minOf(size.height * (if (editing) .14f else .20f), room)
                val remaining = 1f-t
                val dy = direction * distance * remaining * remaining
                val compression = (if (editing) .07f else .12f) * remaining
                val pivot = androidx.compose.ui.geometry.Offset((left+right)/2f,
                    if(direction>0) lower else upper)
                clipRect(left = left, right = right) {
                    translate(top = dy) {
                        scale(1f, 1f-compression, pivot) { this@drawWithContent.drawContent() }
                    }
                }
                left = right
            }
        }
    }
}

@Composable
fun rememberDigitRoll(formatted: String, enabled: Boolean, editing: Boolean = false): DigitRoll {
    val history = remember { arrayOf(formatted) }
    val last = history[0]
    val phase = remember(editing) { Animatable(1f) }
    val roll = remember(formatted, enabled, editing) {
        val before = last.filter { it in '0'..'9' }.trimStart('0')
        val after = formatted.filter { it in '0'..'9' }.trimStart('0')
        val sign = if (formatted.startsWith("−") || formatted.startsWith("-")) -1 else 1
        val priorSign = if (last.startsWith("−") || last.startsWith("-")) -1 else 1
        val direction = when {
            !enabled || formatted == last || formatted.isEmpty() -> 0
            priorSign != sign -> sign
            after.length != before.length -> sign * after.length.compareTo(before.length)
            else -> sign * after.compareTo(before).coerceIn(-1, 1)
        }
        val digit = formatted.indexOfFirst { it in '0'..'9' }.coerceAtLeast(0)
        val common = formatted.commonPrefixWith(last).length
        val first = if (direction < 0 && editing && common == formatted.length)
            formatted.lastIndex else maxOf(digit, common.coerceAtMost(formatted.lastIndex))
        DigitRoll(formatted, first, direction, editing, phase)
    }
    LaunchedEffect(roll) {
        history[0] = formatted
        if (roll.animated) {
            // Retarget a live run without restarting from an empty/clipped
            // line. Value, cursor and semantics are already the new amount.
            val start = if (phase.value < 1f) phase.value.coerceIn(.30f,.68f) else 0f
            phase.snapTo(start)
            phase.animateTo(1f,tween(if (editing) 235 else 350, easing = DigitSettle))
        } else phase.snapTo(1f)
    }
    return roll
}

@Composable
fun AmountInput(
    value: String, label: String, tag: String, ink: Color, field: Color, muted: Color,
    centered: Boolean = false, enabled: Boolean = true, groupSeparator: Char? = null, fieldFontSize: Int = if (centered) 32 else 30,
    fontFamily: FontFamily? = null, displayWeight: FontWeight? = if (centered) FontWeight.SemiBold else null,
    change: (String) -> Unit
) {
    val grouping=remember(groupSeparator){groupSeparator?.let(::RupiahGrouping) ?: VisualTransformation.None}
    val formatted = remember(grouping, value) { grouping.filter(AnnotatedString(value)).text.text }
    val roll = rememberDigitRoll(formatted, LocalAmountMotion.current && enabled, editing = true)
    val type = TextStyle(color = ink, fontSize = fieldFontSize.sp, fontFeatureSettings = "tnum",
        fontFamily = fontFamily, fontWeight = displayWeight)
    // Center the editable run, not a mirror of its value. Preserve the full-width touch
    // target, native selection and horizontal scrolling for long numbers / large type.
    // Keep the input semantics and gesture area outside the decoration inset.
    var focused by remember { mutableStateOf(false) }
    val surface = if (centered) Modifier else Modifier.background(field, RoundedCornerShape(18.dp))
    // Focus ownership is immediate and follows native IME/selection. Keep this
    // static outline on the portable input; the Android sheet handles travel.
    val focusOutline = Modifier.border(1.dp, if(focused) ink.copy(alpha=.44f) else Color.Transparent,
        RoundedCornerShape(18.dp))
    BasicTextField(value, change, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = label }
        .onFocusChanged { focused = it.isFocused }.heightIn(min = 52.dp).then(surface).then(focusOutline), enabled = enabled,
        textStyle = type, cursorBrush = SolidColor(ink), singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        visualTransformation = grouping, onTextLayout = { roll.layout = it },
        decorationBox = { editor ->
            if (centered) {
                val measurer = rememberTextMeasurer()
                val density = LocalDensity.current
                val prefix = "Rp "
                val prefixStyle = type.copy(fontWeight = displayWeight ?: FontWeight.SemiBold)
                val prefixWidth = with(density) {
                    measurer.measure(AnnotatedString(prefix), prefixStyle, maxLines = 1, softWrap = false).size.width.toDp()
                }
                val digitsWidth = with(density) {
                    measurer.measure(grouping.filter(AnnotatedString(value.ifEmpty { "0" })).text, type, maxLines = 1, softWrap = false).size.width.toDp()
                }
                BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical = 6.dp), contentAlignment = Alignment.Center) {
                    val available = (maxWidth - prefixWidth).coerceAtLeast(12.dp)
                    val measured = (digitsWidth + 3.dp).coerceIn(12.dp, available)
                    Row(Modifier.testTag("$tag-run"), verticalAlignment = Alignment.CenterVertically) {
                        BasicText(prefix, style = prefixStyle)
                        Box(Modifier.width(measured).then(roll.paint)) {
                            if (value.isEmpty()) BasicText("0", style = type.copy(color = muted))
                            editor()
                        }
                    }
                }
            } else Row(Modifier.padding(horizontal = 14.dp, vertical = if (fieldFontSize <= 23) 11.dp else 14.dp),
                verticalAlignment = Alignment.CenterVertically) {
                BasicText("Rp ", style = type.copy(fontWeight = FontWeight.SemiBold))
                Box(Modifier.weight(1f).then(roll.paint)) {
                    if (value.isEmpty()) BasicText("0", style = type.copy(color = muted))
                    editor()
                }
            }
        })
}

@Composable
fun BalanceTrial(dark: Boolean, english: Boolean = false,
    content: (@Composable (String, String, Boolean, Boolean, (String)->Unit, ()->Unit)->Unit)? = null) {
    val ink = if (dark) Color(0xfff5f5f7) else Color(0xff1c1c1e)
    val canvas = if (dark) Color(0xff080809) else Color(0xfff2f2f7)
    val card = if (dark) Color(0xff1c1c1e) else Color.White
    val muted = if (dark) Color(0xffa1a1aa) else Color(0xff68686f)
    var state by remember { mutableStateOf(Trial()) }
    val valid = state.amount != null
    if (content != null) {
        content(rupiah(state.balance),state.input,valid,state.applied,
            { state=state.edit(it) },{ if(state.amount!=null) state=state.applyExpense() })
        return
    }
    fun copy(id: String, en: String) = if (english) en else id
    Column(Modifier.fillMaxWidth().background(canvas).windowInsetsPadding(WindowInsets.safeDrawing)
        .imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)) {
        BasicText("Lajur. Lab", style = TextStyle(color = ink, fontSize = 23.sp, fontWeight = FontWeight.Bold))
        BasicText(copy("Simulasi terpisah · IDR", "Separate simulation · IDR"), style = TextStyle(color = muted, fontSize = 14.sp))
        Column(Modifier.fillMaxWidth().background(card, RoundedCornerShape(20.dp)).padding(18.dp)) {
            BasicText(copy("Saldo latihan", "Practice balance"), style = TextStyle(color = muted, fontSize = 15.sp))
            BasicText(rupiah(state.balance), Modifier.testTag("trial-balance"),
                TextStyle(color = ink, fontSize = 30.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"))
        }
        AmountInput(state.input, copy("Jumlah", "Amount"), "trial-amount", ink, card, muted, groupSeparator=if(english) ',' else '.') { state = state.edit(it) }
        if (state.input.isNotEmpty() && !valid) {
            BasicText(copy("Gunakan 1–12 digit di atas nol", "Use 1–12 digits above zero"), style = TextStyle(color = ink))
        }
        Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).testTag("trial-apply")
            .clip(RoundedCornerShape(26.dp)).background(if (valid) ink else card)
            .clickable(enabled = valid, role = Role.Button) { state = state.applyExpense() }.padding(14.dp),
            contentAlignment = Alignment.Center) {
            BasicText(copy("Catat pengeluaran", "Record expense"),
                style = TextStyle(color = if (valid) canvas else muted, fontSize = 16.sp, fontWeight = FontWeight.SemiBold))
        }
        if (state.applied) BasicText(copy("Tercatat di simulasi", "Recorded in simulation"),
            Modifier.testTag("trial-applied"), TextStyle(color = ink))
    }
}
