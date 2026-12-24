package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.drawscope.Stroke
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
internal fun Modifier.portfolioWeave(s:Style) = drawWithCache {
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
    onDrawBehind {
        drawContext.canvas.drawRawPoints(PointMode.Lines, lines, stitch)
        drawRoundRect(s.text.copy(.14f),cornerRadius=androidx.compose.ui.geometry.CornerRadius(20.dp.toPx()),style=rim)
    }
}

@Composable
internal fun AccountPortfolio(ledger:Ledger, journal:(Account)->Unit) {
    val s=style
    val mix=remember(ledger) { AccountMix(ledger.activeBalances()) }
    var expanded by rememberSaveable { mutableStateOf(false) }
    val possible=mix.positive.isNotEmpty() || mix.negative.isNotEmpty()
    val reduced=LocalReducedMotion.current
    val turn=animateFloatAsState(if(expanded) -90f else 90f,
        if(reduced) snap() else spring(Motion.TravelDamping,Motion.TravelStiffness),label="Account composition")
    val percent=remember(s.english) {
        NumberFormat.getPercentInstance(if(s.english) Locale.ENGLISH else Locale.forLanguageTag("id-ID"))
            .apply { maximumFractionDigits=1 }
    }
    val count=ledger.balances.size-ledger.catalog.accounts.values.count{it.archived}
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card).portfolioWeave(s)
        .resizeForContent().padding(horizontal=14.dp)) {
        Column(Modifier.fillMaxWidth().testTag("portfolio-summary")
            .then(if(possible) Modifier.semantics {
                stateDescription=if(expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
            }.motionClick { expanded=!expanded } else Modifier)
            .padding(vertical=13.dp)) {
            val positive=mix.positive.isNotEmpty()
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Label(if(count==ledger.accounts.size)s("Saldo bersih","Account portfolio")else s("Saldo aktif","Active balance"),
                    15,true,s.muted,modifier=Modifier.weight(1f))
                Label(s("$count akun",if(count==1) "1 account" else "$count accounts"),13,color=s.muted)
            }
            Spacer(Modifier.height(5.dp))
            BookBalanceAmount(mix.net,36)
            if (positive) AccountLayers(mix,Modifier.fillMaxWidth(),expanded)
            if(possible) {
                Spacer(Modifier.height(14.dp))
                Hairline()
            }
            if(possible) Row(Modifier.fillMaxWidth().padding(top=10.dp),
                horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                val caption=when {
                    mix.positive.isEmpty() -> s("Rincian saldo negatif","Negative balances")
                    mix.negative.isEmpty() -> s("Komposisi saldo","Balance breakdown")
                    else -> s("Porsi saldo positif","Positive balance shares")
                }
                Label(caption,14,true,modifier=Modifier.weight(1f))
                Box(Modifier.graphicsLayer { rotationZ=turn.value }) { ChoiceChevron() }
            }
        }
        MotionVisibility(expanded && possible) {
            Column {
            @Composable fun SectionRows(title:String,total:BigInteger,rows:List<Map.Entry<Account,Long>>) {
                if(rows.isEmpty()) return
                ValuePair(s.grossMoney(total),Modifier.fillMaxWidth().padding(vertical=8.dp),
                    ink=if(total.signum()<0) s.red else s.text) { Label(title,12,true,s.muted) }
                rows.forEachIndexed { row,(account,balance) ->
                    val ratio=mix.share(balance)
                    val share=if(ratio<0.001) s("<0,1%","<0.1%") else percent.format(ratio)
                    Row(Modifier.fillMaxWidth().heightIn(min=50.dp).clip(RoundedCornerShape(12.dp))
                        .componentEntrance(row.coerceAtMost(5)*2).testTag("share-"+account.id).semantics { onClick(label=s("Lihat transaksi","View transactions"),action=null) }
                        .motionClick { journal(account) }.padding(vertical=5.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(9.dp).background(pigment(account.color),CircleShape))
                        ValuePair(s.money(balance),Modifier.weight(1f),size=12) {
                            Column {
                                Label(account.name,13,true,lines=2)
                                if (!LocalMaskedBalances.current) Label(share,12,color=s.muted)
                            }
                        }
                        ChoiceChevron()
                    }
                }
            }
            SectionRows(s("Saldo positif","Positive balances"),mix.assets,mix.positive)
            SectionRows(s("Saldo negatif","Negative balances"),mix.deductions,mix.negative)
            Spacer(Modifier.height(8.dp))
            }
        }
    }
}

// A physical stack of actual positive account shares, not a manufactured
// bank card or decorative logo. Negative balances remain a separate total.
@Composable
internal fun AccountLayers(mix:AccountMix,modifier:Modifier=Modifier,expanded:Boolean=false) {
    val s=style
    val reduced=LocalReducedMotion.current
    val entries=remember(mix){mix.positive.take(4).reversed()}
    val spread=animateFloatAsState(if(expanded)1f else 0f,
        if(reduced)snap() else spring(Motion.TravelDamping,Motion.TravelStiffness),label="Account fan")
    val clock=rememberReveal(mix,Motion.WalletDuration)
    // A sample of actual accounts, never a second quantitative scale.
    BoxWithConstraints(modifier.padding(top=10.dp).height(93.dp).clip(RoundedCornerShape(13.dp))
        .background(s.canvas.copy(.46f)).clearAndSetSemantics {},contentAlignment=Alignment.TopCenter) {
        val cardWidth=maxWidth*.47f
        entries.forEachIndexed { index,entry ->
            val slot=if(entries.size==1) 0f else 2f*index/entries.lastIndex-1f
            val shape=RoundedCornerShape(9.dp)
            FolioCard(entry.key,Modifier.width(cardWidth).aspectRatio(1.586f,true).graphicsLayer {
                val arrival=if(reduced)1f else Motion.revealGeometry(clock.value,index)
                val offset = kotlin.math.abs(slot)
                val expandedPhase = Motion.smooth((spread.value-offset*.14f)/(1f-offset*.14f))
                val arc = expandedPhase * (1f-expandedPhase)*4f
                val fan=(.87f+.28f*expandedPhase+.09f*arc)*arrival
                transformOrigin=TransformOrigin(.5f,1f)
                translationX=slot*size.width*.554f*fan
                translationY=(20f-17f*expandedPhase + (9f+16f*expandedPhase)*offset
                    -9f*arc+65f*(1f-arrival)).dp.toPx()
                rotationZ=slot*(10f+14f*arc-16f*expandedPhase)*arrival
                rotationY=-slot*arc*26f
                scaleX=1f-.20f*expandedPhase-.045f*arc
                scaleY=1f-.15f*expandedPhase+.055f*arc
                cameraDistance=700.dp.toPx()
                rotationX=(1f-arrival)*-26f+21f*arc
            }.shadow(6.dp,shape).clip(shape))
        }
    }
    Spacer(Modifier.height(14.dp))
    val weights=remember(mix){mix.positive.map{it.value.toDouble() to pigment(it.key.color)}}
    RatioRail(if (LocalMaskedBalances.current) emptyList() else weights)
}
