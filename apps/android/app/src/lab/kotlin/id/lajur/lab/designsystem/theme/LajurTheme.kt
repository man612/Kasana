package id.lajur.lab

import androidx.compose.runtime.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
    val iconFace=40.dp
    val rowHeight=64.dp
    val touchTarget = 48.dp
    val groupRadius = 22.dp
    val transactionIndent = 52.dp
}

internal class Style(val dark: Boolean, val english: Boolean, val accent: InterfaceAccent = InterfaceAccent.Blue) {
    // Native U0 graphite and saturated accents. The neutral faces keep
    // monetary information legible and distinct from artwork and glass rims.
    val canvas = if (dark) Color(0xff000000) else Color(0xfff2f2f7)
    val card = if (dark) Color(0xff1b1b19) else Color.White
    val field = if (dark) Color(0xff2a2b29) else Color(0xffe9eaf0)
    val text = if (dark) Color(0xffffffff) else Color(0xff1c1c1e)
    val muted = if (dark) Color(0xffbdbdb6) else Color(0xff575960)
    // Solid content tier inside a translucent control layer. Never refract
    // transaction text or amount cells; distinguish cards from the sheet face.
    val sheetCard = if(dark) Color(0xff222322) else Color(0xffffffff)
    val popup = if (dark) Color(0xff191a19) else Color(0xfff1f2f5)
    val actionText = if(dark) Color(0xff1c1c1e) else Color(0xfff4f4f5)
    // Saturated financial accents, with >= 4.5:1 ink contrast on solid
    // surfaces in both themes. Signs and labels retain financial meaning.
    val green = if (dark) Color(0xff2ad68b) else Color(0xff087746)
    val red = if (dark) Color(0xffff635f) else Color(0xffb52832)
    val blue = accent.ink(dark)
    val switchOff = if (dark) Color(0xff454549) else Color(0xffd5d5da)
    val switchThumb = Color(0xfff5f5f7)
    val selectionInk = if (dark) Color(0xff141418) else Color.White
    val symbolPurple = if (dark) Color(0xffa87eff) else Color(0xff6336a8)
    val symbolGold = if (dark) Color(0xfff3a43a) else Color(0xff8d4c00)
    val chartAmber = Color(0xfff3a43a)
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

// Packaged static faces keep metrics identical offline on every Android OEM.
internal val LajurFont = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_bold, FontWeight.Bold)
)

internal fun lajurType(size: Int, bold: Boolean = false, color: Color = Color.Unspecified,
    align: TextAlign = TextAlign.Unspecified): TextStyle = TextStyle(
    color = color, textAlign = align, fontFamily = LajurFont,
    fontSize = typeSize(size).sp, fontFeatureSettings = "tnum",
    fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
    letterSpacing = when {
        size >= 26 -> (-.85f).sp
        size >= 17 -> (-.42f).sp
        else -> (-.15f).sp
    }
)

internal fun typeSize(requested: Int): Int = when (requested) {
    in 0..11 -> 13
    in 12..16 -> requested + 2
    in 17..20 -> requested + 3
    in 21..25 -> requested + 2
    in 26..36 -> (requested + 4).coerceAtMost(39)
    else -> requested.coerceAtLeast(13)
}
