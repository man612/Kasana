package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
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
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card)
        .resizeForContent().padding(horizontal=14.dp)) {
        Column(Modifier.fillMaxWidth().testTag("portfolio-summary")
            .then(if(possible) Modifier.semantics {
                stateDescription=if(expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
            }.motionClick { expanded=!expanded } else Modifier)
            .padding(vertical=13.dp)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Label(if(count==ledger.accounts.size)s("Saldo bersih","Account portfolio")else s("Saldo aktif","Active balance"),13,true,s.muted,Modifier.weight(1f))
                Label(s("$count akun",if(count==1) "1 account" else "$count accounts"),12,color=s.muted)
            }
            if(mix.net.bitLength()<=63) FittedRollingMoney(mix.net.toLong(),35)
            else Label(s.grossMoney(mix.net),20,true)
            if (mix.positive.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                AccountLayers(mix,Modifier.fillMaxWidth().height(48.dp))
            }
            if(possible) Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                val caption=when {
                    mix.positive.isEmpty() -> s("Rincian saldo negatif","Negative balances")
                    mix.negative.isEmpty() -> s("Komposisi saldo","Balance breakdown")
                    else -> s("Porsi saldo positif","Positive balance shares")
                }
                Label(caption,12,true,modifier=Modifier.weight(1f))
                Box(Modifier.graphicsLayer { rotationZ=turn.value }) { ChoiceChevron() }
            }
        }
        MotionVisibility(expanded && possible) {
            Column {
            @Composable fun SectionRows(title:String,total:BigInteger,rows:List<Map.Entry<Account,Long>>) {
                if(rows.isEmpty()) return
                ValuePair(s.grossMoney(total),Modifier.fillMaxWidth().padding(vertical=8.dp),
                    ink=if(total.signum()<0) s.red else s.text) { Label(title,12,true,s.muted) }
                rows.forEach { (account,balance) ->
                    val ratio=mix.share(balance)
                    val share=if(ratio<0.001) s("<0,1%","<0.1%") else percent.format(ratio)
                    Row(Modifier.fillMaxWidth().heightIn(min=50.dp).clip(RoundedCornerShape(12.dp))
                        .testTag("share-"+account.id).semantics { onClick(label=s("Lihat transaksi","View transactions"),action=null) }
                        .motionClick { journal(account) }.padding(vertical=5.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(9.dp).background(pigment(account.color),CircleShape))
                        ValuePair(s.money(balance),Modifier.weight(1f),size=12) {
                            Column {
                                Label(account.name,13,true,lines=2)
                                Label(share,12,color=s.muted)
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
internal fun AccountLayers(mix:AccountMix,modifier:Modifier=Modifier) {
    val s=style
    val shares=remember(mix){mix.positive.map{mix.share(it.value).toFloat() to pigment(it.key.color)}}
    val clock=rememberReveal(mix,Motion.ChartDuration)
    val description=s("Komposisi saldo positif","Positive balance composition")
    Canvas(modifier.semantics { contentDescription=description }) {
        val gap=2.dp.toPx()
        val r=androidx.compose.ui.geometry.CornerRadius(5.dp.toPx())
        val h=size.height*.56f
        val top=4.dp.toPx()
        val progress=Motion.reveal(clock.value,0)
        // Widths represent real shares, with no minimum-width inflation.
        // Thin slices remain visible in the accessible breakdown below.
        var x=0f
        shares.forEachIndexed{ index,(fraction,color)->
            val width=fraction.coerceIn(0f,1f)*size.width
            val visible=(width-gap).coerceAtLeast(0f)*progress
            if(visible>0f){
                val lift=Motion.revealGeometry(clock.value,index.coerceAtMost(4))
                val y=top+(1f-lift)*size.height*.18f
                drawRoundRect(color.copy(alpha=.30f),Offset(x,y+6.dp.toPx()),Size(visible,h),r)
                drawRoundRect(color,Offset(x,y),Size(visible,h),r)
                drawLine(s.text.copy(alpha=.20f),Offset(x+minOf(gap,visible/2),y+gap),Offset(x+visible-minOf(gap,visible/2),y+gap),1.dp.toPx())
            }
            x+=width
        }
        if(shares.isEmpty()) drawRoundRect(s.field,Offset(0f,top),Size(size.width,h),r)
    }
}
