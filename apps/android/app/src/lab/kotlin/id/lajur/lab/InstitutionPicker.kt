package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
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
        Institution.Bjb -> region(137,90,100)
        Institution.Bsi -> region(164)
        Institution.Jateng, Institution.Jatim, Institution.Danamon -> {
            // Warm emblems overlap the text bounds. Remove only the cool or neutral
            // lettering from the local copy before downsampling.
            val mark=when(brand) {
                Institution.Jateng -> region(125,143,26,19)
                Institution.Jatim -> region(180,88,180,47)
                else -> region(360,79)
            }
            mark.copy(Bitmap.Config.ARGB_8888,true).apply {
                for (y in 0 until height) for (x in 0 until width) {
                    val p=getPixel(x,y)
                    if(android.graphics.Color.red(p)-android.graphics.Color.blue(p)<48) setPixel(x,y,0)
                }
            }
        }
        Institution.Allo -> region(153)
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

// Full-size wordmarks use their original aspect ratios and clear space.
// A reverse treatment is reserved for the illustrated dark card surface.
@Composable
internal fun CardBrand(brand: Institution, modifier: Modifier, reverse: Boolean): Unit = LajurSlot(UiPart.Identity) {
    val resources = LocalContext.current.resources
    val bitmap = remember(brand,reverse) {
        if (!reverse) badgeImage(resources,RasterSize(brand.art,360,148))
        else {
            val original=BitmapFactory.decodeResource(resources,brand.art)
            val mark=when(brand) {
                Institution.Bri -> Bitmap.createBitmap(original,0,0,360,137)
                Institution.Bsi -> original.symbol(brand)
                Institution.Shopee -> Bitmap.createBitmap(original,0,58,360,73)
                else -> original
            }
            val copy=mark.copy(Bitmap.Config.ARGB_8888,true)
            val pixels=IntArray(copy.width*copy.height)
            copy.getPixels(pixels,0,copy.width,0,0,copy.width,copy.height)
            pixels.forEachIndexed { i,p ->
                val r=android.graphics.Color.red(p)
                val g=android.graphics.Color.green(p)
                val b=android.graphics.Color.blue(p)
                val rgb=when {
                    brand==Institution.Mandiri && r>b -> p
                    brand==Institution.Bni && r>b -> p
                    brand==Institution.Bsi && r>b -> p
                    brand==Institution.Gopay && i%copy.width<90 -> p
                    brand==Institution.Dana && r>155 && g>155 -> 0x0472cb
                    brand==Institution.Jago -> 0x39172a
                    else -> 0xffffff
                }
                pixels[i]=(p and -0x1000000) or (rgb and 0xffffff)
            }
            copy.setPixels(pixels,0,copy.width,0,0,copy.width,copy.height)
            copy.asImageBitmap()
        }
    }
    Image(bitmap,brand.title,modifier,contentScale=ContentScale.Fit,alignment=Alignment.CenterStart)
}

private fun plate(brand: Institution): Color = when (brand) {
    Institution.Mandiri -> Color(0xff112748)
    Institution.Gopay -> Color(0xff06343d)
    Institution.Jago, Institution.Allo, Institution.Danamon -> Color(0xff3c2013)
    Institution.Jateng -> Color(0xff182a53)
    Institution.Jatim -> Color(0xffffd2c5)
    Institution.Dana -> Color(0xff082c4a)
    Institution.Link, Institution.Shopee -> Color(0xff411f1b)
    Institution.Diy -> Color(0xff2a2860)
    Institution.Jenius, Institution.Super, Institution.Sea -> Color(0xff112b39)
    Institution.Bca, Institution.Bri, Institution.Bjb, Institution.Btn, Institution.Digital,
    Institution.Syariah, Institution.Panin -> Color(0xffa9cefa)
    Institution.Cimb, Institution.Uob, Institution.Ocbc, Institution.Hsbc, Institution.Dbs -> Color(0xffffcdce)
    Institution.Bni, Institution.Mega, Institution.Maybank, Institution.Neo -> Color(0xffecd3a6)
    Institution.Ovo, Institution.Permata -> Color(0xffc7bcf2)
    else -> Color(0xffc5ddd9)
}

private fun Modifier.frost(brand: Institution, radius: Dp): Modifier {
    val hue=plate(brand)
    val shape=RoundedCornerShape(radius)
    val light=androidx.compose.ui.graphics.lerp(hue,Color.White,.22f)
    val low=androidx.compose.ui.graphics.lerp(hue,Color.Black,.17f)
    return background(Brush.linearGradient(listOf(light,hue,low)),shape)
        .border(1.dp,Brush.linearGradient(listOf(Color.White.copy(.42f),
            Color.White.copy(.08f),Color.Black.copy(.18f),Color.White.copy(.26f))),shape)
}

@Composable
internal fun CompactMark(issuer: Institution, size: Dp, adjacent: String): Unit = LajurSlot(UiPart.Identity) {
    if (issuer==Institution.Diy) {
        val res=LocalContext.current.resources
        Image(remember(res) { badgeImage(res,RasterSize(R.drawable.bpd_diy_mobile,128,128)) },
            if(detectAccountMark(adjacent)==issuer.key) null else issuer.title,
            Modifier.size(size).componentEntrance(2, emblem = true).testTag("issuer-"+issuer.key).clip(RoundedCornerShape(size*.24f)),
            contentScale=ContentScale.Fit,filterQuality=androidx.compose.ui.graphics.FilterQuality.High)
        return@LajurSlot
    }
    val resources = LocalContext.current.resources
    val inset = size * when (issuer) {
        Institution.Mandiri, Institution.Jago, Institution.Ovo, Institution.Allo,
        Institution.Jateng, Institution.Jatim, Institution.Maybank, Institution.Danamon -> .09f
        else -> .14f
    }
    val side = with(LocalDensity.current) { (size.roundToPx()-2*inset.roundToPx()).coerceAtLeast(1) }
    val raster = RasterSize(issuer.art,side,side,issuer)
    val bitmap = remember(raster) { badgeImage(resources,raster) }
    Box(Modifier.size(size).componentEntrance(2, emblem = true).testTag("issuer-" + issuer.key).frost(issuer,size*.31f).padding(inset)) {
        Image(bitmap,if(detectAccountMark(adjacent)==issuer.key) null else issuer.title,
            Modifier.fillMaxSize(),contentScale=ContentScale.Fit)
    }
}

// Full, untinted local artwork, independent of font scale and account palette.
// A custom nickname needs an audible identity. Don't repeat adjacent text.
@Composable
internal fun IssuerLogo(issuer: Institution, width: Dp, height: Dp, adjacent: String): Unit = LajurSlot(UiPart.Identity) {
    val horizontal = width * .085f
    val vertical = height * .12f
    val resources = LocalContext.current.resources
    val raster = with(LocalDensity.current) {
        RasterSize(issuer.art, width.roundToPx()-2*horizontal.roundToPx(), height.roundToPx()-2*vertical.roundToPx())
    }
    val bitmap = remember(raster) { badgeImage(resources, raster) }
    val described = detectAccountMark(adjacent) == issuer.key
    Box(Modifier.size(width, height).testTag("issuer-" + issuer.key)
        .frost(issuer,height*.27f).background(Brush.verticalGradient(listOf(Color.White.copy(.91f),Color.White.copy(.62f))),RoundedCornerShape(height*.27f))
        .padding(horizontal = horizontal, vertical = vertical)) {
        Image(bitmap, if (described) null else issuer.title,
            Modifier.fillMaxSize(), contentScale = ContentScale.Fit)
    }
}

@Composable
internal fun CashGlyph(ink: Color, size: Dp): Unit = LajurSlot(UiPart.Identity) {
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
internal fun InstitutionPicker(preview: Account, enabled: Boolean, expanded: Boolean,
    expand: (Boolean) -> Unit, choose: (String?) -> Unit) {
    val s = style
    val focus = LocalFocusManager.current
    val auto = s("Otomatis","Automatic")
    val fallback = s("Inisial","Initials")
    val cash = s("Tunai","Cash")
    val display = preview.institution()?.title ?: if (preview.markKey() == CASH_MARK) cash else fallback
    if(!expanded) {
        CatalogRow(s("Logo rekening", "Account logo"), if(preview.logoKey==null) "$auto · $display" else "$display · "+s("Tetap","Fixed"),
            account=preview,modifier=Modifier.testTag("logo-picker"),
            open=if(enabled) ({focus.clearFocus();expand(true)}) else null)
        return
    }
    PanelHeading(LajurGlyph.Wallet,s("Pilih logo","Choose a logo"),preview.name.ifBlank{display})
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
        var query by remember { mutableStateOf("") }
        var group by remember { mutableIntStateOf(0) }
        var page by remember(query, group) { mutableIntStateOf(0) }
        val rows = remember(query, group, preview.logoKey) {
            val words = query.trim().lowercase().split(' ').filter { it.isNotEmpty() }
            Institution.entries.filter { brand ->
                val matches = words.all { brand.terms.contains(it, ignoreCase = true) }
                matches && (words.isNotEmpty() || group == 0 || (group == 2) == brand.wallet)
            }.sortedByDescending { it.key == preview.logoKey }
        }
        fun select(value: String?) {
            if (enabled) { focus.clearFocus(); choose(value); expand(false) }
        }
        val detected=remember(preview){preview.copy(logoKey=null)}
        val autoName=detected.institution()?.title ?: if(detected.markKey()==CASH_MARK) cash else fallback
        if(query.isBlank()){
            CatalogGroup(radioGroup=true){
                CatalogRow("$auto · $autoName",s("Mengikuti nama akun","Follows the account name"),
                    account=detected,mode=RowMode.Radio(preview.logoKey==null),modifier=Modifier.testTag("logo-mode-auto"),open={select(null)})
            }
            Label(s("Logo tetap","Fixed logo"),14,true)
        }
        SearchEntry(query, s("Cari bank atau dompet", "Find bank or wallet"), "logo-search") { query = it }
        if(query.isBlank()) {
            ChoiceSegments(listOf(s("Semua","All"),"Bank",s("Dompet","Wallet")),group,{"logo-group-$it"},enabled={enabled}){group=it}
        }else{
            Label(s("Semua bank dan dompet","All banks and wallets"),12,true,s.muted)
        }
        if(query.isBlank() && group==0) {
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                for(value in listOf(INITIALS,CASH_MARK)){
                    val active=preview.logoKey==value
                    Row(Modifier.weight(1f).ledgerCard().testTag("logo-mode-"+value)
                        .choiceFill(s.blue.copy(if(active).14f else 0f))
                        .motionSelect(active,enabled){select(value)}
                        .heightIn(min=56.dp).padding(LajurSpacing.control),
                        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact),verticalAlignment=Alignment.CenterVertically){
                        if(androidx.compose.ui.platform.LocalDensity.current.fontScale<=1.1f)
                            AccountMark(preview.copy(logoKey=value),26.dp,captioned=true)
                        Label(if(value==INITIALS)fallback else cash,13,true,modifier=Modifier.weight(1f))
                        SelectionGlyph(active,Modifier.size(20.dp))
                    }
                }
            }
        }
        if(rows.isEmpty())Label(s("Logo tidak ditemukan. Coba nama lain.","No logo found. Try another name."),13,color=s.muted,
            modifier=Modifier.testTag("logo-empty").semantics { liveRegion = LiveRegionMode.Polite })
        else CatalogGroup {
            rows.take((page+1)*6).forEachIndexed { i,brand ->
                key(brand.key) {
                    if(i>0) SheetRule()
                    val active=preview.logoKey==brand.key
                    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).testTag("logo-choice-"+brand.key)
                        .choiceFill(s.blue.copy(if(active).15f else 0f))
                        .motionSelect(active,enabled){select(brand.key)}
                        .padding(horizontal=14.dp,vertical=8.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
                        CompactMark(brand,36.dp,brand.title)
                        Column(Modifier.weight(1f)){
                            Label(brand.title,14,true)
                            if(brand.key==detected.markKey() || active)
                                Label(s("Tetap meski nama berubah","Kept if you rename the account"),12,color=s.muted)
                        }
                        SelectionGlyph(active,Modifier.size(28.dp))
                    }
                }
            }
        }
        if(rows.size>(page+1)*6)Action(s("Tampilkan logo lainnya","Show more logos"),
            Modifier.fillMaxWidth().testTag("logo-next"),enabled=enabled){page++}
        Label(s("Logo hanya penanda. Rekening tidak terhubung ke bank.",
            "Logos identify accounts. No bank connection is made."),12,color=s.muted)
    }
}
