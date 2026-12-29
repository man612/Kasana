package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.*
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import java.text.NumberFormat
import java.util.Locale

// Separate denominators even when a liability offsets the entire positive balance.
// Either gross subtotal may exceed Long even for a representable net balance.
internal class AccountMix(balances: Map<Account,Long>) {
    val positive=balances.entries.filter { it.value>0 }.sortedByDescending { it.value }
    val negative=balances.entries.filter { it.value<0 }.sortedBy { it.value }
    val assets=positive.fold(BigInteger.ZERO) { n,e -> n+e.value.toBigInteger() }
    val deductions=negative.fold(BigInteger.ZERO) { n,e -> n+e.value.toBigInteger() }
    val net=assets+deductions
    fun share(balance:Long):Double = when {
        balance>0 && assets.signum()>0 -> balance.toDouble()/assets.toDouble()
        balance<0 && deductions.signum()<0 -> balance.toDouble()/deductions.toDouble()
        else -> 0.0
    }
}

// The weave belongs to the sleeve, independent of the cards' animated layers.
internal fun Modifier.portfolioWeave(s:Style, radius:androidx.compose.ui.unit.Dp = 20.dp) = drawWithCache {
    val pitch=5.dp.toPx()
    // Batch independent diagonals. A single intersecting path still has to
    // be tessellated when Android replays it during the tab transition.
    val count = kotlin.math.ceil((size.width + size.height) / pitch).toInt()
    val lines = FloatArray(count * 8)
    repeat(count) { i ->
        val end = i * pitch
        val start = end - size.height
        val j = i * 8
        lines[j] = start
        lines[j + 1] = 0f
        lines[j + 2] = end
        lines[j + 3] = size.height
        lines[j + 4] = start
        lines[j + 5] = size.height
        lines[j + 6] = end
        lines[j + 7] = 0f
    }
    val stitch = Paint().apply {
        color = s.text.copy(.035f)
        strokeWidth = .65.dp.toPx()
    }
    val rim = Stroke(1.5.dp.toPx())
    val half = rim.width / 2
    val edge = androidx.compose.ui.geometry.Offset(half, half)
    val bounds = androidx.compose.ui.geometry.Size((size.width-rim.width).coerceAtLeast(0f),
        (size.height-rim.width).coerceAtLeast(0f))
    val curve = androidx.compose.ui.geometry.CornerRadius((radius.toPx()-half).coerceAtLeast(0f))
    onDrawBehind {
        drawContext.canvas.drawRawPoints(PointMode.Lines, lines, stitch)
        drawRoundRect(s.text.copy(.14f),edge,bounds,curve,style=rim)
    }
}

@Composable
internal fun AccountPortfolio(ledger:Ledger, corners:SheetCorners = SheetCorners.Soft, journal:(Account)->Unit) {
    val s=style
    val balances=remember(ledger) { ledger.activeBalances() }
    val mix=remember(balances) { AccountMix(balances) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val possible=mix.positive.isNotEmpty() || mix.negative.isNotEmpty()
    val reduced=LocalReducedMotion.current
    val turn=animateFloatAsState(if(expanded) -90f else 90f,
        if(reduced) snap() else spring(Motion.TravelDamping,Motion.TravelStiffness),label="Account composition")
    val percent=remember(s.english) {
        NumberFormat.getPercentInstance(if(s.english) Locale.ENGLISH else Locale.forLanguageTag("id-ID"))
            .apply { maximumFractionDigits=1 }
    }
    val count=balances.size
    // Preserve the original Soft sleeve. Card art and the pocket have their own geometry.
    val radius = LajurSpacing.cardRadius + (corners.radius - SheetCorners.Soft.radius).dp
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(radius)).background(s.card).portfolioWeave(s,radius)
        .resizeForContent().padding(horizontal=LajurSpacing.content)) {
        Column(Modifier.fillMaxWidth().padding(top=13.dp)) {
            val positive=mix.positive.isNotEmpty()
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Label(if(count==ledger.accounts.size)s("Saldo bersih","Net balance")else s("Saldo aktif","Active balance"),
                    15,true,s.muted,modifier=Modifier.weight(1f))
                Row(Modifier.background(s.blue.copy(.12f),CircleShape).padding(horizontal=9.dp,vertical=4.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
                    LajurIcon(LajurGlyph.Cards,s.blue,Modifier.size(16.dp))
                    Label(s("$count akun",if(count==1) "1 account" else "$count accounts"),12,true,s.blue)
                }
            }
            Spacer(Modifier.height(LajurSpacing.space(5)))
            BookBalanceAmount(mix.net,36)
            val assets = remember(ledger) { balances.keys.any { ledger.vehicle(it.id) != null } }
            val loans = remember(ledger) { balances.keys.any { ledger.loan(it.id) != null } }
            if (assets || loans) Label(when {
                assets && loans -> s("Termasuk kendaraan dan pinjaman","Includes vehicles and loans")
                assets -> s("Termasuk nilai kendaraan","Includes vehicle values")
                else -> s("Termasuk pinjaman","Includes loans")
            },12,color=s.muted)
            if (positive) AccountLayers(mix,Modifier.fillMaxWidth(),expanded)
            if (!possible) Spacer(Modifier.height(LajurSpacing.space(13)))
            if(possible) Spacer(Modifier.height(LajurSpacing.related))
            // Keep vertical drags with the list, including drags starting on this control.
            if(possible) Column(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget)
                .testTag("portfolio-summary")
                .semantics {
                    stateDescription=if(expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
                }.motionClick { expanded=!expanded }) {
                Spacer(Modifier.height(LajurSpacing.compact))
                Hairline()
                Row(Modifier.fillMaxWidth().padding(top=10.dp,bottom=13.dp),
                    horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),verticalAlignment=Alignment.CenterVertically) {
                    val caption=when {
                        mix.positive.isEmpty() -> s("Rincian saldo negatif","Negative balances")
                        mix.negative.isEmpty() -> s("Komposisi saldo","Balance breakdown")
                        else -> s("Porsi saldo positif","Positive balance shares")
                    }
                    LajurIcon(LajurGlyph.Dial, s.blue, Modifier.size(19.dp))
                    Label(caption,14,true,modifier=Modifier.weight(1f))
                    if (androidx.compose.ui.platform.LocalDensity.current.fontScale <= 1.15f) {
                        Label(if (expanded) s("Ringkas", "Less") else s("Rincian", "Details"), 12, true, s.blue)
                    }
                    Box(Modifier.graphicsLayer { rotationZ=turn.value }) { ChoiceChevron() }
                }
            }
        }
        MotionVisibility(expanded && possible) {
            Column {
            @Composable fun SectionRows(title:String,total:BigInteger,rows:List<Map.Entry<Account,Long>>) {
                if(rows.isEmpty()) return
                ValuePair(s.grossMoney(total),Modifier.fillMaxWidth().padding(vertical=LajurSpacing.related),
                    ink=if(total.signum()<0) s.red else s.text) { Label(title,12,true,s.muted) }
                rows.forEachIndexed { row,(account,balance) ->
                    val ratio=mix.share(balance)
                    val share=if(ratio<0.001) s("<0,1%","<0.1%") else percent.format(ratio)
                    Row(Modifier.fillMaxWidth().heightIn(min=50.dp).clip(RoundedCornerShape(12.dp))
                        .componentEntrance(row.coerceAtMost(5)*2).testTag("share-"+account.id).semantics { onClick(label=s("Lihat transaksi","View transactions"),action=null) }
                        .motionClick { journal(account) }.padding(vertical=LajurSpacing.space(5)),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                        Box(Modifier.size(9.dp).background(pigment(account.color),CircleShape))
                        ValuePair(s.money(balance),Modifier.weight(1f),size=12) {
                            Column {
                                Label(account.name,13,true,lines=2)
                                Label(if(s.masked) MASKED_AMOUNT else share,12,color=s.muted)
                            }
                        }
                        ChoiceChevron()
                    }
                }
            }
            Label(s("Pilih akun untuk melihat transaksinya.","Choose an account to view its transactions."),12,color=s.muted,
                modifier=Modifier.padding(top=4.dp,bottom=6.dp))
            SectionRows(s("Saldo positif","Positive balances"),mix.assets,mix.positive)
            SectionRows(s("Saldo negatif","Negative balances"),mix.deductions,mix.negative)
            Spacer(Modifier.height(LajurSpacing.related))
            }
        }
    }
}

// A physical stack of actual positive account shares, not a manufactured
// bank card or decorative logo. Negative balances remain a separate total.
@Composable
internal fun AccountLayers(mix:AccountMix,modifier:Modifier=Modifier,expanded:Boolean=false): Unit = LajurSlot(UiPart.Layers) {
    val s=style
    val reduced=LocalReducedMotion.current
    val entries=remember(mix){mix.positive.take(4).reversed()}
    val spread=animateFloatAsState(if(expanded)1f else 0f,
        if(reduced)snap() else Motion.choiceSpec(),label="Account fan")
    val clock=rememberReveal(mix,Motion.WalletDuration)
    // A sample of actual accounts, never a second quantitative scale.
    BoxWithConstraints(modifier.padding(top=10.dp).height(93.dp).clip(RoundedCornerShape(13.dp))
        .background(s.canvas.copy(.46f)).clearAndSetSemantics {},contentAlignment=Alignment.TopCenter) {
        val cardWidth=minOf(maxWidth*.44f,139.dp)
        entries.forEachIndexed { index,entry ->
            val slot=if(entries.size==1) 0f else 2f*index/entries.lastIndex-1f
            val shape=RoundedCornerShape(9.dp)
            FolioCard(entry.key,Modifier.width(cardWidth).aspectRatio(1.586f,true).graphicsLayer {
                val arrival=if(reduced)1f else Motion.revealGeometry(clock.value,index)
                val distance = kotlin.math.abs(slot)
                val delay = .055f * index
                val t = Motion.smooth((spread.value-delay)/(1f-delay))
                val arc = 4f*t*(1f-t)
                val reach = (maxWidth.toPx()-size.width)*.46f
                transformOrigin=TransformOrigin(.5f,.82f)
                translationX=slot*reach*(.86f+.14f*t+.05f*arc)*arrival
                translationY=(13f-8f*t + distance*(7f+4f*t) -
                    (7f+index)*arc + 46f*(1f-arrival)).dp.toPx()
                rotationZ=slot*(8f + 4f*t + 4f*arc)*arrival
                rotationY=-slot*arc*14f
                scaleX=.97f-.06f*distance-.09f*t+.035f*arc
                scaleY=scaleX
                cameraDistance=800.dp.toPx()
                rotationX=(1f-arrival)*-18f + 11f*arc
            }.shadow(6.dp,shape).clip(shape))
        }
        // Shallow curved pocket in front of the real cards. Move only its lip
        // as the fan opens, independently of the proportional rail below.
        Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(21.dp).graphicsLayer {
            translationY=spread.value.coerceIn(0f,1f)*10.dp.toPx()
        }.drawWithCache {
            val w=size.width
            val h=size.height
            val edge=androidx.compose.ui.graphics.Path().apply {
                moveTo(0f,0f)
                cubicTo(w*.28f,0f,w*.34f,h*.62f,w*.5f,h*.62f)
                cubicTo(w*.66f,h*.62f,w*.72f,0f,w,0f)
            }
            val pocket=androidx.compose.ui.graphics.Path().apply {
                addPath(edge); lineTo(w,h); lineTo(0f,h); close()
            }
            val thread=Stroke(.9.dp.toPx(),pathEffect=androidx.compose.ui.graphics.PathEffect.dashPathEffect(
                floatArrayOf(3.dp.toPx(),3.dp.toPx())))
            onDrawBehind {
                drawPath(pocket,s.field)
                drawPath(edge,s.text.copy(.23f),style=Stroke(1.dp.toPx()))
                translate(top=3.dp.toPx()) { drawPath(edge,s.muted.copy(.58f),style=thread) }
            }
        })
    }
    Spacer(Modifier.height(LajurSpacing.content))
    val weights=remember(mix){mix.positive.map{it.value.toDouble() to pigment(it.key.color)}}
    RatioRail(weights,privacy=LocalPrivacyPhase.current)
}
