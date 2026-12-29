package id.lajur.lab

import id.lajur.mobile.UiSpacing

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

// Rhythm shared by sheets, form fields, summary cards and list cells.
// Inset belongs to the surface. Nested content must not add another full inset.
internal object LajurSpacing {
    fun space(steps: Int) = UiSpacing.space(steps)
    val compact = UiSpacing.compact
    val control = UiSpacing.control
    val content = UiSpacing.content
    val caption = UiSpacing.caption
    val related = UiSpacing.related
    val item = UiSpacing.item
    val inset = UiSpacing.inset
    val section = UiSpacing.section
    val cardRadius = UiSpacing.cardRadius
    val fieldRadius = UiSpacing.fieldRadius
    val buttonRadius = UiSpacing.buttonRadius
    val iconFace = UiSpacing.iconFace
    val rowHeight = UiSpacing.rowHeight
    val touchTarget = UiSpacing.touchTarget
    val groupRadius = UiSpacing.groupRadius
    val transactionIndent = UiSpacing.transactionIndent
}

internal const val MASKED_AMOUNT = "******"

// Preserve the original solid roles as an explicit option. The workspace
// supplies the book's choice, including when opening a pre-preference book.
internal data class SurfaceColors(
    val card:Color, val popup:Color, val sheetCard:Color, val field:Color
)

private fun classicSurfaces(dark:Boolean):SurfaceColors {
    val card = if (dark) Color(0xff1b1b19) else Color.White
    val field = if (dark) Color(0xff242422) else Color(0xffededf0)
    val sheetCard = if(dark) Color(0xff1d1d1b) else Color(0xfff7f7fa)
    val popup = if (dark) Color(0xff111110) else Color.White
    return SurfaceColors(card,popup,sheetCard,field)
}

// Precomputed sRGB stops. In OKLab the dark popup is 0.035 L below the
// supplied card, with inner cards and controls 0.023 / 0.052 L above it.
// Reverse that hierarchy in light mode and keep tinted whites in gamut.
@kotlinx.serialization.Serializable
internal enum class SurfaceTone(private val night:SurfaceColors,private val day:SurfaceColors) {
    Graphite(
        SurfaceColors(Color(0xff19191b),Color(0xff111113),Color(0xff1e1e20),Color(0xff252527)),
        SurfaceColors(Color(0xfff9f9fc),Color(0xfffefeff),Color(0xfff3f3f6),Color(0xffececef))),
    Ink(
        SurfaceColors(Color(0xff111113),Color(0xff0a0a0b),Color(0xff161618),Color(0xff1d1d1f)),
        SurfaceColors(Color(0xfffbfbfe),Color(0xfffefeff),Color(0xfff5f5f8),Color(0xffeeeef1))),
    Carbon(
        SurfaceColors(Color(0xff1d1d1d),Color(0xff151515),Color(0xff222222),Color(0xff292929)),
        SurfaceColors(Color(0xfff9f9f9),Color(0xfffefefe),Color(0xfff3f3f3),Color(0xffececec))),
    Slate(
        SurfaceColors(Color(0xff16191c),Color(0xff0e1114),Color(0xff1b1e21),Color(0xff222528)),
        SurfaceColors(Color(0xfff6faff),Color(0xfffcfeff),Color(0xfff0f4f9),Color(0xffe9edf2))),
    Classic(classicSurfaces(true),classicSurfaces(false));

    fun colors(dark:Boolean) = if(dark) night else day
}

// Format amounts once for text, charts and accessibility. Never send the
// original amount to an outgoing text animation when the eye is closed.
internal class Style(val dark: Boolean, val english: Boolean, val accent: InterfaceAccent = InterfaceAccent.Blue, val masked: Boolean = false,
    val tone:SurfaceTone = SurfaceTone.Classic) {
    private val surfaces=tone.colors(dark)
    val canvas = if (dark) Color(0xff000000) else Color(0xfff2f2f7)
    val card = surfaces.card
    val field = surfaces.field
    val text = if (dark) Color(0xffffffff) else Color(0xff1c1c1e)
    val muted = if (dark) Color(0xffa3a29b) else Color(0xff68686f)
    // Solid content tier inside a translucent control layer. Never refract
    // transaction text or amount cells; distinguish cards from the sheet face.
    val sheetCard = surfaces.sheetCard
    val popup = surfaces.popup
    val actionText = if(dark) Color(0xff1c1c1e) else Color(0xfff4f4f5)
    // Saturated financial accents, with >= 4.5:1 ink contrast on solid
    // surfaces in both themes. Signs and labels retain financial meaning.
    val green = if (dark) Color(0xff35c77d) else Color(0xff1b794b)
    val red = if (dark) Color(0xffff6c70) else Color(0xffb83742)
    val blue = accent.ink(dark)
    val switchOff = if (dark) Color(0xff454549) else Color(0xffd5d5da)
    val switchThumb = Color(0xfff5f5f7)
    val selectionInk = if (dark) Color(0xff141418) else Color.White
    val symbolPurple = if (dark) Color(0xffb199ed) else Color(0xff6946ad)
    val symbolGold = if (dark) Color(0xffedb466) else Color(0xff885308)
    val chartAmber = Color(0xffefa54e)
    private val locale = if (english) Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    private val number = NumberFormat.getIntegerInstance(locale)
    private val date = DateTimeFormatter.ofPattern("d MMM", locale)
    private val period = DateTimeFormatter.ofPattern("MMM yyyy", locale)
    fun day(value: LocalDate) = value.format(date)
    fun month(value: YearMonth) = value.format(period)
    fun grossMoney(value: java.math.BigInteger) = if (masked) MASKED_AMOUNT else
        (if (value.signum()<0) "−" else "") + "Rp" + number.format(value.abs())
    fun money(value: Long, sign: Boolean = false) = if (masked) MASKED_AMOUNT else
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
