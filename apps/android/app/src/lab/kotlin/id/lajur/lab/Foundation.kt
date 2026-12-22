package id.lajur.lab

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.ScrollState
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
import androidx.compose.ui.text.font.FontFamily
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

// Rhythm shared by sheets, form fields, summary cards and list cells.
// Inset belongs to the surface. Nested content must not add another full inset.
internal object LajurSpacing {
    val caption=4.dp
    val related=8.dp
    val item=12.dp
    val inset=16.dp
    val section=24.dp
    val cardRadius=24.dp
    val fieldRadius=16.dp
    val buttonRadius=18.dp
    val iconFace=42.dp
    val rowHeight=64.dp
}

internal class Style(val dark: Boolean, val english: Boolean, val accent: InterfaceAccent = InterfaceAccent.Blue) {
    // Native U0 graphite and saturated accents. The neutral faces keep
    // monetary information legible and distinct from artwork and glass rims.
    val canvas = if (dark) Color(0xff000000) else Color(0xfff2f2f7)
    val card = if (dark) Color(0xff1b1b19) else Color.White
    val field = if (dark) Color(0xff242422) else Color(0xffededf0)
    val text = if (dark) Color(0xffffffff) else Color(0xff1c1c1e)
    val muted = if (dark) Color(0xffa3a29b) else Color(0xff68686f)
    // Solid content tier inside a translucent control layer. Never refract
    // transaction text or amount cells; distinguish cards from the sheet face.
    val sheetCard = if(dark) Color(0xff1d1d1b) else Color(0xfff7f7fa)
    val popup = if (dark) Color(0xff111110) else Color.White
    val actionText = if(dark) Color(0xff1c1c1e) else Color(0xfff4f4f5)
    // Saturated financial accents, with >= 4.5:1 ink contrast on solid
    // surfaces in both themes. Signs and labels retain financial meaning.
    val green = if (dark) Color(0xff35c77d) else Color(0xff1b794b)
    val red = if (dark) Color(0xffff6c70) else Color(0xffb83742)
    val blue = accent.ink(dark)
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

// One native sans-serif family for headings, body text, exact money and fields.
// Display roles gain weight and optical hierarchy while compact cells keep
// their existing size budget. No network or bundled proprietary font required.
internal fun lajurType(size: Int, bold: Boolean = false, color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Unspecified): TextStyle = TextStyle(
    color = color, textAlign = align, fontFamily = FontFamily.SansSerif,
    fontSize = typeSize(size).sp, fontFeatureSettings = "tnum",
    fontWeight = when {
        bold && size >= 22 -> FontWeight.Bold
        bold -> FontWeight.SemiBold
        else -> FontWeight.Normal
    },
    letterSpacing = if (size >= 22) (-.35f).sp else 0.sp
)

@Composable
internal fun Label(value: String, size: Int = 14, bold: Boolean = false, color: Color = style.text, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Unspecified,
    lines: Int = Int.MAX_VALUE) {
    Text(value, modifier.componentEntrance(if (size >= 22) 0 else if (bold) 2 else 3), color = color, textAlign = align, maxLines = lines,
        overflow = if (lines < Int.MAX_VALUE) TextOverflow.Ellipsis else TextOverflow.Clip,
        style = lajurType(size, bold).copy(lineHeight = (typeSize(size) * (if (size >= 22) 1.22f else 1.30f)).sp))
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
        val gap = LajurSpacing.item.roundToPx()
        val width = constraints.maxWidth
        val inline = width - value.width - gap >= (102.dp.toPx() * fontScale)
        val label = children[0].measure(loose.copy(maxWidth=if (inline) width - value.width - gap else width))
        val height = (if (inline) maxOf(value.height,label.height)
            else label.height + LajurSpacing.caption.roundToPx() + value.height).coerceIn(constraints.minHeight,constraints.maxHeight)
        layout(width,height) {
            label.placeRelative(0, if (inline) (height-label.height)/2 else 0)
            value.placeRelative(width-value.width, if (inline) (height-value.height)/2 else height-value.height)
        }
    }
}

@Composable
internal fun Modifier.resizeForContent(): Modifier =
    if (LocalReducedMotion.current) this else animateContentSize(spring(Motion.TravelDamping, Motion.LayoutStiffness))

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
    in 22..40 -> requested + 2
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
        animateFloatAsState(if (enabled) 1f else 0f, spring(Motion.TravelDamping,Motion.TravelStiffness), label="Action readiness") else null
    Box(modifier.heightIn(min = 48.dp).componentEntrance(if (intent == ActionIntent.Primary) 6 else 4, byRow = true).motionClick(enabled = enabled, onClick = onClick)
        .then(if (ready == null) Modifier else Modifier.graphicsLayer {
            val pulse = ready.value.coerceIn(0f,1f)
            scaleX = 1f - .05f * pulse * (1f - pulse)
            scaleY = scaleX
        })
        .controlFace(background)
        .padding(horizontal = LajurSpacing.item, vertical = 10.dp),
        contentAlignment = Alignment.Center) {
        Label(title, 14, true, foreground, align = TextAlign.Center)
    }
}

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
        else animateFloatAsState(target, spring(Motion.TravelDamping, Motion.TravelStiffness), label="Field focus")
    BasicTextField(value, change, Modifier.fillMaxWidth().testTag(tag).semantics { contentDescription = fieldDescription }
        .onFocusChanged { focused = it.isFocused }
        .componentEntrance(3).heightIn(min = 52.dp).background(s.field, RoundedCornerShape(LajurSpacing.fieldRadius))
        .drawWithContent {
            drawContent()
            val progress = focus.value.coerceIn(0f,1f)
            if (progress > 0f) {
                val stroke = (1.dp.toPx() * progress)
                drawRoundRect(s.text.copy(.52f * progress), Offset(stroke,stroke),
                    Size(this.size.width - stroke * 2, this.size.height - stroke * 2), CornerRadius(16.dp.toPx()), style=Stroke(stroke))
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
        .border(1.dp,if(focused)s.text.copy(.4f)else Color.Transparent,RoundedCornerShape(17.dp)).padding(14.dp),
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
        Column(Modifier.fillMaxWidth().offset { IntOffset(0,delta().coerceAtLeast(-bodyHeight)) },
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) { footer() }
    }
}

@Composable
internal fun Card(modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(LajurSpacing.cardRadius)).background(if(LocalSheetContent.current)style.sheetCard else style.card).padding(LajurSpacing.inset),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.related), content = body)
}

internal fun pigment(hex: String) = Color(android.graphics.Color.parseColor(hex))

@Composable
internal fun Entity(category: Category) {
    val color = pigment(category.color)
    val dark = style.dark
    val ink = remember(color, dark) { categoryInk(color, dark) }
    val key = remember(category.icon) { category.icon.substringBefore("-20") }
    Canvas(Modifier.size(40.dp).componentEntrance(1, emblem = true).background(color.copy(alpha = .09f), RoundedCornerShape(13.dp))) {
        val factor = size.minDimension / 40f
        translate((size.width - 24f * factor) / 2f, (size.height - 24f * factor) / 2f) {
            scale(factor, pivot = Offset.Zero) { categoryArtwork(key, ink, dark) }
        }
    }
}

// Only lighten a dark-mode custom monogram as much as the actual tinted
// surface requires. This preserves its identity and avoids blanket pastel ink.
internal fun accountMarkInk(tone: Color, surface: Color): Color {
    val backing = tone.copy(.10f).compositeOver(surface)
    var ink = tone
    repeat(16) {
        if ((ink.luminance() + .05f) / (backing.luminance() + .05f) >= 4.5f) return ink
        ink = lerp(ink, Color.White, .12f)
    }
    return Color.White
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AccountMark(account: Account, size: Dp = 35.dp, captioned: Boolean = false) {
    val mark = remember(account) { account.markKey() }
    val brand = remember(mark) { Institution.entries.firstOrNull { it.key == mark } }
    if (brand != null) {
        CompactMark(brand, size, if (captioned) brand.title else account.name)
        return
    }
    val s = style
    val tone = pigment(account.color)
    Box(Modifier.size(size).componentEntrance(2, emblem = true).background(tone.copy(.10f), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
        // Scale only the monogram independently of the
        // adjacent account name, which follows the user's full font scale.
        val ink = if (s.dark) accountMarkInk(tone, s.field) else lerp(tone, Color.Black, .28f)
        if (mark == CASH_MARK) CashGlyph(ink, size)
        else BasicText(account.initials, Modifier.padding(horizontal=2.dp),
            style=TextStyle(color=ink, fontFamily=FontFamily.SansSerif, fontSize=13.sp, fontWeight=FontWeight.SemiBold, textAlign=TextAlign.Center),
            maxLines=1, softWrap=false, overflow=TextOverflow.Ellipsis,
            autoSize=TextAutoSize.StepBased(minFontSize=6.sp,maxFontSize=13.sp,stepSize=.5.sp))
    }
}
