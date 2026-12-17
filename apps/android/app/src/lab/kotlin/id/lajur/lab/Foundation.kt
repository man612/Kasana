package id.lajur.lab

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.VisualTransformation
import id.lajur.mobile.AmountInput
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.style.TextAlign
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

internal class Style(val dark: Boolean, val english: Boolean) {
    // Canonical mobile Lajur overrides in styles/worthful-lab.css, not the
    // warmer legacy theme-tokens.css palette. Keep content solid and use
    // material effects only on navigation and overlays.
    val canvas = if (dark) Color(0xff080809) else Color(0xfff2f2f7)
    val card = if (dark) Color(0xff1c1c1e) else Color.White
    val field = if (dark) Color(0xff29292c) else Color(0xffededf0)
    val text = if (dark) Color(0xfff5f5f7) else Color(0xff1c1c1e)
    val muted = if (dark) Color(0xffa1a1aa) else Color(0xff68686f)
    // Solid content tier inside a translucent control layer. Never refract
    // transaction text or amount cells; distinguish cards from the sheet face.
    val sheetCard = if(dark) Color(0xff232326) else Color(0xfff7f7fa)
    val popup = if (dark) Color(0xff1c1c1e) else Color.White
    val actionText = if(dark) Color(0xff1c1c1e) else Color(0xfff5f5f7)
    // Slightly adjust the original accent shades for normal-size text on
    // the densest field surface; hue/financial semantics stay unchanged.
    val green = if (dark) Color(0xff35b779) else Color(0xff1b794b)
    val red = if (dark) Color(0xffeb7275) else Color(0xffb83742)
    val blue = if (dark) Color(0xff6594f1) else Color(0xff2f68bf)
    private val locale = if (english) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    private val number = NumberFormat.getIntegerInstance(locale)
    private val date = DateTimeFormatter.ofPattern("d MMM", locale)
    private val period = DateTimeFormatter.ofPattern("MMM yyyy", locale)
    fun day(value: LocalDate) = value.format(date)
    fun month(value: YearMonth) = value.format(period)
    fun grossMoney(value: java.math.BigInteger) =
        (if (value.signum()<0) "−" else "") + "Rp" + number.format(value.abs())
    fun money(value: Long, sign: Boolean = false) =
        (if (value < 0) "−" else if (sign && value > 0) "+" else "") + "Rp" +
            if (value==Long.MIN_VALUE) number.format(value.toBigInteger().abs()) else number.format(kotlin.math.abs(value))
    operator fun invoke(id: String, en: String) = if (english) en else id
    fun tab(t: Tab) = when (t) {
        Tab.Dashboard -> invoke("Dasbor", "Home")
        Tab.Accounts -> invoke("Akun", "Accounts")
        Tab.Journal -> invoke("Jurnal", "Journal")
        Tab.Analysis -> invoke("Analisis", "Analysis")
    }
    fun kind(k: Kind) = when (k) {
        Kind.Income -> invoke("Masuk", "Income")
        Kind.Expense -> invoke("Keluar", "Expense")
        Kind.Transfer -> "Transfer"
    }
    fun payment(p: String) = when (p) {
        "qris" -> "QRIS"
        "cash" -> invoke("Tunai", "Cash")
        else -> invoke("Transfer bank", "Bank transfer")
    }
}
internal val LocalSheetContent = staticCompositionLocalOf { false }
internal val LocalStyle = staticCompositionLocalOf<Style> { error("Missing Lajur theme") }
internal val style: Style @Composable get() = LocalStyle.current

@Composable
internal fun Label(value: String, size: Int = 14, bold: Boolean = false, color: Color = style.text, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified,
    lines: Int = Int.MAX_VALUE) {
    Text(value, modifier, color = color, textAlign = align, maxLines = lines,
        overflow = if (lines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip, style = TextStyle(
        fontSize = typeSize(size).sp, lineHeight = (typeSize(size) * 1.30f).sp, fontFeatureSettings = "tnum",
        fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal
    ))
}

// Measure the actual formatted value first. Stacking leaves the entire width
// for both runs without an intrinsic pass or per-row subcomposition.
@Composable
internal fun ValuePair(amount: String, modifier: Modifier = Modifier, ink: Color = style.text,
    size: Int = 13, details: @Composable () -> Unit) {
    Layout(modifier=modifier, content={
        Box { details() }
        Label(amount, size, true, ink, align=TextAlign.End)
    }) { children, constraints ->
        val loose = constraints.copy(minWidth=0, minHeight=0)
        val value = children[1].measure(loose)
        val gap = 8.dp.roundToPx()
        val width = constraints.maxWidth
        val inline = width - value.width - gap >= (102.dp.toPx() * fontScale)
        val label = children[0].measure(loose.copy(maxWidth=if (inline) width - value.width - gap else width))
        val height = (if (inline) maxOf(value.height,label.height)
            else label.height + 3.dp.roundToPx() + value.height).coerceIn(constraints.minHeight,constraints.maxHeight)
        layout(width,height) {
            label.placeRelative(0, if (inline) (height-label.height)/2 else 0)
            value.placeRelative(width-value.width, if (inline) (height-value.height)/2 else height-value.height)
        }
    }
}

@Composable
internal fun Modifier.resizeForContent(): Modifier =
    if (LocalReducedMotion.current) this else animateContentSize(spring(.9f, 510f))

@Composable
internal fun Action(
    title: String, modifier: Modifier = Modifier, primary: Boolean = false, enabled: Boolean = true,
    onClick: () -> Unit
) {
    IntentAction(title, modifier, if (primary) ActionIntent.Primary else ActionIntent.Secondary, enabled, onClick)
}

// Dense financial metadata is never the same size as a page title or input.
internal fun typeSize(requested: Int): Int = when (requested) {
    in 0..10 -> 11
    11 -> 12
    12 -> 13
    13 -> 14
    14 -> 15
    15 -> 16
    else -> requested
}
internal enum class ActionIntent { Primary, Secondary, Destructive }
@Composable
internal fun IntentAction(title: String, modifier: Modifier, intent: ActionIntent, enabled: Boolean, onClick: () -> Unit) {
    val s = style
    val background = when { !enabled -> s.field; intent == ActionIntent.Primary -> s.text; intent == ActionIntent.Destructive -> s.red.copy(.13f); else -> s.field }
    val foreground = when { !enabled -> s.muted; intent == ActionIntent.Primary -> s.actionText; intent == ActionIntent.Destructive -> s.red; else -> s.text }
    val reduced = LocalReducedMotion.current
    val ready = if (intent == ActionIntent.Primary && !reduced)
        animateFloatAsState(if (enabled) 1f else 0f, spring(.83f,510f), label="Action readiness") else null
    Box(modifier.heightIn(min = 48.dp).motionClick(enabled = enabled, onClick = onClick)
        .then(if (ready == null) Modifier else Modifier.graphicsLayer {
            val pulse = ready.value.coerceIn(0f,1f)
            scaleX = 1f - .05f * pulse * (1f - pulse)
            scaleY = scaleX
        })
        .clip(RoundedCornerShape(22.dp)).background(background).padding(horizontal = 12.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center) {
        Label(title, 14, true, foreground, align = TextAlign.Center)
    }
}

@Composable
internal fun Field(value: String, hint: String, tag: String, numeric: Boolean = false, amountSize: Int = 21, change: (String) -> Unit) {
    val s = style
    if (numeric) {
        AmountInput(value, hint, tag, s.text, s.field, s.muted, groupSeparator=if(s.english) ',' else '.', fieldFontSize=amountSize) { change(entryDigits(it, s.english)) }
        return
    }
    TextEntry(value, hint, tag, change=change)
}

@Composable
internal fun TextEntry(value: String, hint: String, tag: String, lines: Int = 1,
    keyboard: KeyboardOptions = KeyboardOptions.Default,
    transformation: VisualTransformation = VisualTransformation.None,
    change: (String) -> Unit) {
    val s = style
    val size = 15
    var focused by remember { mutableStateOf(false) }
    val target = if (focused) 1f else 0f
    val focus = if (LocalReducedMotion.current) rememberUpdatedState(target)
        else animateFloatAsState(target, spring(.9f, 600f), label="Field focus")
    BasicTextField(value, change, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = hint }
        .onFocusChanged { focused = it.isFocused }
        .heightIn(min = 52.dp).background(s.field, RoundedCornerShape(17.dp))
        .drawWithContent {
            drawContent()
            val progress = focus.value.coerceIn(0f,1f)
            if (progress > 0f) {
                val stroke = (1.dp.toPx() * progress)
                drawRoundRect(s.text.copy(.52f * progress), Offset(stroke,stroke),
                    Size(this.size.width - stroke * 2, this.size.height - stroke * 2), CornerRadius(16.dp.toPx()), style=Stroke(stroke))
            }
        },
        textStyle = TextStyle(color = s.text, fontSize = size.sp, fontFeatureSettings = "tnum"),
        cursorBrush = SolidColor(s.text), singleLine = lines == 1, maxLines = lines,
        keyboardOptions = keyboard, visualTransformation = transformation,
        decorationBox = { editor ->
            Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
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
        .background(s.field,RoundedCornerShape(17.dp))
        .border(1.dp,if(focused)s.text.copy(.4f)else Color.Transparent,RoundedCornerShape(17.dp)).padding(14.dp),
        textStyle=TextStyle(color=s.text,fontSize=13.sp,fontFeatureSettings="tnum"),
        cursorBrush=SolidColor(s.text),singleLine=false,minLines=4,maxLines=8,
        decorationBox={editor->Box{if(value.isEmpty())Label(hint,13,color=s.muted);editor()}})
}

// The parent sheet supplies a finite safe-area height. Only the content is
// scrollable; the action and error state occupy the bottom of the same material.
@Composable
internal fun FormWithPinnedAction(body:@Composable ColumnScope.()->Unit,footer:@Composable ()->Unit) {
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState()).fillMaxWidth(),
            verticalArrangement=Arrangement.spacedBy(10.dp),content=body)
        footer()
    }
}

@Composable
internal fun Card(modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if(LocalSheetContent.current)style.sheetCard else style.card).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp), content = body)
}

internal fun pigment(hex: String) = Color(android.graphics.Color.parseColor(hex))

@Composable
internal fun Entity(category: Category) {
    val color = pigment(category.color)
    Canvas(Modifier.size(40.dp).background(color.copy(alpha = .06f), RoundedCornerShape(13.dp)).padding(8.dp)) {
        scale(size.width / 24, pivot = Offset.Zero) {
            fun shape(tone: Color) {
                fun box(x: Float, y: Float, w: Float, h: Float, r: Float = 2f) =
                    drawRoundRect(tone, Offset(x, y), Size(w, h), CornerRadius(r))
                when (category.icon.substringBefore("-20")) {
                    "food" -> { box(2f, 9f, 20f, 11f, 5f); box(4f, 5f, 16f, 2f); box(10f, 2f, 4f, 2f) }
                    "vehicle-car" -> { box(2f, 10f, 20f, 8f); box(5f, 5f, 14f, 7f); box(4f, 17f, 4f, 4f); box(16f, 17f, 4f, 4f) }
                    "shopping-bag", "briefcase" -> { box(2f, 7f, 20f, 15f, 4f); drawCircle(tone, 4f, Offset(12f, 7f), style = Stroke(2f)) }
                    "people" -> for (x in listOf(7f, 17f)) { drawCircle(tone, 4f, Offset(x, 7f)); box(x - 5f, 13f, 10f, 8f, 4f) }
                    "home" -> { box(4f, 10f, 16f, 11f); drawPath(Path().apply { moveTo(1f, 12f); lineTo(12f, 2f); lineTo(23f, 12f); close() }, tone) }
                    "heart-pulse" -> { box(9f, 2f, 6f, 20f); box(2f, 9f, 20f, 6f) }
                    "arrow-swap" -> for (a in listOf(0f, 180f)) rotate(a, Offset(12f, 12f)) {
                        box(2f, 6f, 17f, 3f)
                        drawPath(Path().apply { moveTo(15f, 2f); lineTo(22f, 7.5f); lineTo(15f, 13f); close() }, tone)
                    }
                    "movies-and-tv" -> { box(2f, 4f, 20f, 14f); box(8f, 20f, 8f, 2f) }
                    "money" -> { box(1f, 6f, 22f, 13f); drawCircle(Color.White.copy(.45f), 4f, Offset(12f, 12f)) }
                    else -> { box(2f, 4f, 19f, 17f, 4f); box(14f, 10f, 9f, 6f) }
                }
            }
            translate(1f, 1.6f) { shape(lerp(color, Color.Black, .35f)) }
            shape(color)
            if (!category.icon.startsWith("arrow")) drawLine(Color.White.copy(.55f), Offset(8f, 12f), Offset(15f, 12f), 1.6f, StrokeCap.Round)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AccountMark(account: Account, size: Dp = 35.dp, width: Dp = size * 1.62f) {
    val mark = remember(account) { account.markKey() }
    val brand = remember(mark) { Institution.entries.firstOrNull { it.key == mark } }
    if (brand != null) {
        IssuerLogo(brand, width, size, account.name)
        return
    }
    val s = style
    val tone = pigment(account.color)
    Box(Modifier.size(size).background(tone.copy(.10f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        // Scale only the monogram independently of the
        // adjacent account name, which follows the user's full font scale.
        val ink = if (s.dark) lerp(tone, Color.White, .42f) else lerp(tone, Color.Black, .28f)
        if (mark == CASH_MARK) CashGlyph(ink, size)
        else BasicText(account.initials, Modifier.padding(horizontal=2.dp),
            style=TextStyle(color=ink, fontSize=13.sp, fontWeight=FontWeight.SemiBold, textAlign=TextAlign.Center),
            maxLines=1, softWrap=false, overflow=TextOverflow.Ellipsis,
            autoSize=TextAutoSize.StepBased(minFontSize=6.sp,maxFontSize=13.sp,stepSize=.5.sp))
    }
}
