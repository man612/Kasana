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
import androidx.compose.ui.graphics.Color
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
    Column(Modifier.fillMaxWidth().resizeForContent()) {
        BalanceSurface(true,Modifier.testTag("portfolio-summary")
            .then(if(possible) Modifier.semantics {
                stateDescription=if(expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
            }.motionClick { expanded=!expanded } else Modifier)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Label(if(count==ledger.accounts.size)s("Saldo bersih","Account portfolio")else s("Saldo aktif","Active balance"),14,true,Color.White,Modifier.weight(1f))
                LajurIcon(LajurGlyph.Wallet,Color.White,Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Label(s("$count akun",if(count==1) "1 account" else "$count accounts"),12,color=Color.White)
            }
            BookBalanceAmount(mix.net,34,color=Color.White)
            if(possible) {
                Spacer(Modifier.height(6.dp))
                BalanceRule()
            }
            if(possible) Row(Modifier.fillMaxWidth().padding(top=8.dp),verticalAlignment=Alignment.CenterVertically) {
                val caption=when {
                    mix.positive.isEmpty() -> s("Rincian saldo negatif","Negative balances")
                    mix.negative.isEmpty() -> s("Komposisi saldo","Balance breakdown")
                    else -> s("Porsi saldo positif","Positive balance shares")
                }
                Label(caption,13,true,Color.White,modifier=Modifier.weight(1f))
                Box(Modifier.graphicsLayer { rotationZ=turn.value }) { ChoiceChevron(Color.White) }
            }
        }
        MotionVisibility(expanded && possible) {
            Column(Modifier.padding(top=10.dp).ledgerSurface()) {
            @Composable fun SectionRows(title:String,total:BigInteger,rows:List<Map.Entry<Account,Long>>) {
                if(rows.isEmpty()) return
                ValuePair(s.grossMoney(total),Modifier.fillMaxWidth().padding(vertical=8.dp),
                    ink=if(total.signum()<0) s.red else s.text) { Label(title,12,true,s.muted) }
                rows.forEach { (account,balance) ->
                    val ratio=mix.share(balance)
                    val share=if(ratio<0.001) s("<0,1%","<0.1%") else percent.format(ratio)
                    val pigmentInk = pigment(account.color)
                    Row(Modifier.fillMaxWidth().heightIn(min=54.dp).clip(RoundedCornerShape(12.dp))
                        .testTag("share-"+account.id).semantics { onClick(label=s("Lihat transaksi","View transactions"),action=null) }
                        .motionClick { journal(account) }.padding(vertical=5.dp),
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(9.dp).background(pigmentInk,CircleShape))
                        ValuePair(s.money(balance),Modifier.weight(1f),size=12) {
                            Column {
                                Label(account.name,13,true,lines=2)
                                Label(share,12,color=s.muted)
                            }
                        }
                        ChoiceChevron()
                    }
                    val fraction = animateFloatAsState(ratio.toFloat().coerceIn(0f,1f),
                        if(reduced) snap() else Motion.shareSpring(),label="Balance share")
                    Canvas(Modifier.fillMaxWidth().padding(bottom=6.dp).height(3.dp)) {
                        drawRect(s.field)
                        drawRect(pigmentInk,size=Size(size.width*fraction.value,size.height))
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
