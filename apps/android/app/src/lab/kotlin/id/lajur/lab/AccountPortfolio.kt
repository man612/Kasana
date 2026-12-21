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
                Spacer(Modifier.height(12.dp))
                Canvas(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape)) {
                    var left=0f
                    mix.positive.forEach { (account,amount) ->
                        val w=(mix.share(amount)*size.width).toFloat()
                        drawRect(pigment(account.color),Offset(left,0f),Size(w,size.height))
                        left+=w
                    }
                }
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
        if(expanded && possible) {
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
