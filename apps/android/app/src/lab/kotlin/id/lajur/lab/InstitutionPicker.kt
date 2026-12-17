package id.lajur.lab

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.ui.graphics.Brush
import android.content.res.Resources
import android.util.LruCache
import androidx.core.graphics.BitmapCompat
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import kotlin.math.roundToInt
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Large reductions in one draw lose thin strokes. Cache the final raster only,
// with a hard cap and no activity or configuration references. These assets
// are invariant nodpi resources and only the target pixel size changes.
private data class RasterSize(val art: Int, val w: Int, val h: Int, val compact: Institution? = null)
private val badgeCache = object : LruCache<RasterSize, ImageBitmap>(2 * 1024 * 1024) {
    override fun sizeOf(key: RasterSize, value: ImageBitmap) = value.width * value.height * 4
}

private fun badgeImage(resources: Resources, key: RasterSize): ImageBitmap {
    badgeCache.get(key)?.let { return it }
    val original = requireNotNull(BitmapFactory.decodeResource(resources, key.art))
    val source = original.symbol(key.compact)
    val ratio = minOf(key.w.toFloat()/source.width, key.h.toFloat()/source.height, 1f)
    val w = (source.width * ratio).roundToInt().coerceAtLeast(1)
    val h = (source.height * ratio).roundToInt().coerceAtLeast(1)
    val result = BitmapCompat.createScaledBitmap(source, w, h, null, false).asImageBitmap()
    badgeCache.put(key, result)
    return result
}

// Coordinates refer to the bundled nodpi files. Only isolate a complete emblem.
// A wordmark without a separate symbol stays intact. Never stretch to fill the tile.
private fun Bitmap.symbol(brand: Institution?): Bitmap {
    fun region(w: Int, h: Int = height, x: Int = 0, y: Int = 0) =
        Bitmap.createBitmap(this, x, y, w, h)
    return when (brand) {
        Institution.Bca -> region(113)
        Institution.Mandiri -> region(221, 46, 139).copy(Bitmap.Config.ARGB_8888, true).apply {
            // The dot of the i sits inside the bounding box of the gold ribbon.
            for (y in 0 until height) for (x in 0 until width) {
                val p = getPixel(x, y)
                if (android.graphics.Color.blue(p) > android.graphics.Color.red(p)) setPixel(x, y, 0)
            }
        }
        Institution.Bri -> region(135,135)
        Institution.Bni -> region(99)
        Institution.Gopay -> region(79,76,5,4)
        Institution.Dana -> region(103)
        Institution.Shopee -> region(67,71,0,59)
        Institution.Syariah -> region(50)
        Institution.Digital -> region(54)
        Institution.Cimb -> region(55)
        Institution.Sea -> region(106)
        Institution.Jenius -> region(101)
        Institution.Diy -> region(45, height,132)
        Institution.Bjb -> region(171,90,101)
        Institution.Permata -> region(69)
        Institution.Mega -> region(275,126,37)
        Institution.Neo -> region(230,98,38)
        Institution.Super -> region(75)
        Institution.Ocbc -> region(98)
        Institution.Panin -> region(47)
        Institution.Uob -> region(103)
        Institution.Hsbc -> region(194)
        Institution.Dbs -> region(103)
        else -> this
    }
}

@Composable
internal fun CompactMark(issuer: Institution, size: Dp, adjacent: String) {
    val shape = RoundedCornerShape(size * .31f)
    val resources = LocalContext.current.resources
    val inset = size * when (issuer) {
        Institution.Mandiri, Institution.Jago, Institution.Ovo, Institution.Bsi, Institution.Allo,
        Institution.Jateng, Institution.Jatim, Institution.Maybank, Institution.Danamon -> .085f
        else -> .145f
    }
    val side = with(LocalDensity.current) { (size.roundToPx() - 2 * inset.roundToPx()).coerceAtLeast(1) }
    val raster = RasterSize(issuer.art, side, side, issuer)
    val bitmap = remember(raster) { badgeImage(resources, raster) }
    val tint = when (issuer) {
        Institution.Mandiri -> Color(0xff102540)
        Institution.Gopay -> Color(0xff092d36)
        Institution.Jago -> Color(0xff392210)
        Institution.Dana -> Color(0xff102b45)
        Institution.Bca, Institution.Bri -> Color(0xffc1dafa)
        Institution.Link, Institution.Shopee -> Color(0xff391e1b)
        else -> if (style.dark) Color(0xffdce1e9) else Color(0xfff5f6f9)
    }
    val sheen = Brush.verticalGradient(listOf(androidx.compose.ui.graphics.lerp(tint, Color.White, .105f), tint))
    Box(Modifier.size(size).testTag("issuer-" + issuer.key).background(sheen, shape)
        .border(1.dp, if (style.dark) Color.White.copy(.10f) else Color.Black.copy(.09f), shape)
        .padding(inset)) {
        Image(bitmap, if (detectAccountMark(adjacent) == issuer.key) null else issuer.title,
            Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

// Full, untinted local artwork, independent of font scale and account palette.
// A custom nickname needs an audible identity. Don't repeat adjacent text.
@Composable
internal fun IssuerLogo(issuer: Institution, width: Dp, height: Dp, adjacent: String) {
    val shape = RoundedCornerShape(height * .27f)
    val horizontal = width * .085f
    val vertical = height * .12f
    val resources = LocalContext.current.resources
    val raster = with(LocalDensity.current) {
        RasterSize(issuer.art, width.roundToPx()-2*horizontal.roundToPx(), height.roundToPx()-2*vertical.roundToPx())
    }
    val bitmap = remember(raster) { badgeImage(resources, raster) }
    val described = detectAccountMark(adjacent) == issuer.key
    Box(Modifier.size(width, height).testTag("issuer-" + issuer.key)
        .background(Color.White, shape).border(1.dp, Color.Black.copy(.08f), shape)
        .padding(horizontal = horizontal, vertical = vertical)) {
        Image(bitmap, if (described) null else issuer.title,
            Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

@Composable
internal fun CashGlyph(ink: Color, size: Dp) {
    Canvas(Modifier.size(size * .75f).testTag("issuer-cash")) {
        val d = this.size.minDimension
        val line = Stroke(d * .063f)
        val r = CornerRadius(d * .09f)
        drawRoundRect(ink.copy(.18f), Offset(.12f*d, .32f*d), Size(.84f*d, .52f*d), r)
        drawRoundRect(ink, Offset(.05f*d, .17f*d), Size(.85f*d, .53f*d), r, style = line)
        drawCircle(ink, d*.115f, Offset(d*.475f, d*.435f), style = line)
        for (x in listOf(.19f,.76f)) drawCircle(ink, .04f*d, Offset(x*d, .435f*d))
    }
}

@Composable
internal fun InstitutionPicker(preview: Account, enabled: Boolean, choose: (String?) -> Unit) {
    val s = style
    val focus = LocalFocusManager.current
    val auto = s("Otomatis","Automatic")
    val fallback = s("Inisial","Initials")
    val cash = s("Tunai","Cash")
    val display = preview.institution()?.title ?: if (preview.markKey() == CASH_MARK) cash else fallback
    var expanded by remember { mutableStateOf(false) }
    val state = if (expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
    CatalogRow(s("Logo rekening", "Account logo"), if (preview.logoKey == null) "$auto · $display" else display,
        modifier = Modifier.testTag("logo-picker").semantics { stateDescription = state },
        open = if (enabled) ({ focus.clearFocus(); expanded = !expanded }) else null)
    if (!expanded) return
    var query by remember { mutableStateOf("") }
    var group by remember { mutableIntStateOf(0) }
    var page by remember(query, group) { mutableIntStateOf(0) }
    val rows = remember(query, group) {
        val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
        Institution.entries.filter { brand ->
            val matches = words.all { brand.terms.contains(it, ignoreCase = true) }
            matches && (words.isNotEmpty() || group == 0 || (group == 2) == brand.wallet)
        }
    }
    fun select(value: String?) {
        if (enabled) { focus.clearFocus(); choose(value); expanded = false }
    }
    SearchEntry(query, s("Cari bank atau dompet", "Find bank or wallet"), "logo-search") { query = it }
    if (query.isBlank()) {
        @Composable fun Tab(title: String, id: Int, modifier: Modifier) {
            Box(modifier.heightIn(min = 48.dp).testTag("logo-group-$id")
                .background(if (group == id) s.field else Color.Transparent, RoundedCornerShape(14.dp))
                .motionSelect(group == id, enabled) { group = id }.padding(6.dp),
                contentAlignment = Alignment.Center) { Label(title, 13, group == id) }
        }
        val tabs = listOf(s("Semua", "All"), "Bank", s("Dompet","Wallet"))
        if (LocalDensity.current.fontScale > 1.3f) {
            Column { tabs.forEachIndexed { i, title -> Tab(title, i, Modifier.fillMaxWidth()) } }
        } else Row(Modifier.fillMaxWidth()) { tabs.forEachIndexed { i, title -> Tab(title, i, Modifier.weight(1f)) } }
    }
    val pages = (rows.size + 5) / 6
    if (rows.isEmpty()) Label(s("Logo tidak ditemukan. Coba nama lain atau gunakan inisial.",
        "No logo found. Try another name or use initials."), 13, color = s.muted,
        modifier = Modifier.testTag("logo-empty").semantics { liveRegion = LiveRegionMode.Polite })
    rows.drop(page*6).take(6).forEach { brand ->
        key(brand.key) {
            Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("logo-choice-"+brand.key)
                .motionSelect(preview.logoKey == brand.key, enabled) { select(brand.key) }
                .padding(horizontal = 4.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                IssuerLogo(brand, 66.dp, 40.dp, brand.title)
                Label(brand.title, 14, true, modifier = Modifier.weight(1f))
                SelectionGlyph(preview.logoKey == brand.key, Modifier.size(24.dp))
            }
        }
    }
    if (pages > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action(s("Kembali","Previous"), Modifier.weight(1f).testTag("logo-prev"), enabled = enabled && page > 0) {
            page = (page - 1).coerceAtLeast(0)
        }
        Label("${page+1} / $pages", 12, color = s.muted)
        Action(s("Lanjut","Next"), Modifier.weight(1f).testTag("logo-next"), enabled = enabled && page+1 < pages) {
            page = (page + 1).coerceAtMost(pages-1)
        }
    }
    SheetRule()
    listOf(null to auto, INITIALS to fallback, CASH_MARK to cash).forEach { (value, label) ->
        CatalogRow(label, selected = preview.logoKey == value, modifier = Modifier.testTag("logo-mode-"+(value ?: "auto")),
            open = if (enabled) ({ select(value) }) else null)
    }
    Label(s("Logo hanya penanda rekening. Tidak ada koneksi ke penyedia.",
        "Logos identify accounts. No provider is connected."), 12, color = s.muted)
}
