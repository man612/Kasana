package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun RecentActivity(month: MonthView,ledger: Ledger,model: LabModel,count: Int) {
    val s=style
    Column(Modifier.fillMaxWidth().testTag("widget-latest-records"),
        verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Label(s("Transaksi terbaru","Recent activity"),17,true,modifier=Modifier.weight(1f))
            BareAction(s("Semua  ›","See all  ›"),Modifier.testTag("all-transactions")) {
                model.update { openJournal(JournalFilter()) }
            }
        }
        if(month.entries.isEmpty()) Label(s("Belum ada transaksi bulan ini.","No records this month."),
            13,color=s.muted,modifier=Modifier.padding(bottom=10.dp))
        month.entries.take(count).groupBy { it.date }.forEach { (day,rows) ->
            // A dashboard subset is not a complete day total. Use the
            // actual day heading without presenting a misleading subtotal.
            Label(s.day(day),12,true,s.muted,Modifier.padding(top=LajurSpacing.item,bottom=LajurSpacing.caption).semantics { heading() })
            Column(Modifier.fillMaxWidth().ledgerSurface()) {
                rows.forEachIndexed { index,row ->
                    key(row.id) {
                        CompositionLocalProvider(LocalBeat provides (index*2).coerceAtMost(10)) {
                            if (index>0) Box(Modifier.padding(start=LajurSpacing.transactionIndent)) { Hairline() }
                            EntryLine(row,model,refunds=ledger.refundIndex)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BalanceFolio(month: MonthView, model: LabModel) {
    val s=style
    val delta=Math.subtractExact(month.closing,month.opening)
    Column(Modifier.fillMaxWidth().testTag("widget-balance-trend"),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        BalanceSurface(false, Modifier.testTag("balance").motionClick { model.update { copy(panel=Panel.Trend) } }) {
            Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically) {
                Label(s("Saldo rekening","Account balance"),15,true,Color.White,
                    Modifier.weight(1f).semantics { heading() })
                WalletVisibility(false,onArtwork=true) { model.update { copy(walletHidden=true) } }
            }
            BookBalanceAmount(month.closing.toBigInteger(),36,Modifier.testTag("home-closing"),Color.White)
            FlowRow(horizontalArrangement=Arrangement.spacedBy(8.dp),verticalArrangement=Arrangement.spacedBy(2.dp)) {
                RollingMoney(delta,13,Color.White,signed=true)
                Label(s("sejak awal bulan","since month start"),13,color=Color.White)
            }
            Spacer(Modifier.height(4.dp))
            BalanceRule()
            ValuePair(s.money(month.opening),Modifier.fillMaxWidth().padding(top=6.dp),Color.White,13) {
                Label(s("Saldo awal bulan","Opening balance"),12,color=Color.White)
            }
        }
        Row(Modifier.fillMaxWidth().heightIn(min=60.dp).motionClick { model.update { copy(panel=Panel.Trend) } },
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Label(s("Detail tren","Trend"),13,true,modifier=Modifier.weight(1f))
            Trend(month,Modifier.weight(1.6f).height(54.dp))
            ChoiceChevron()
        }
        @Composable fun Shortcut(label:String,mod:Modifier,go:()->Unit) {
            Row(mod.heightIn(min=LajurSpacing.touchTarget).motionClick(onClick=go)
                .background(s.field,RoundedCornerShape(LajurSpacing.fieldRadius))
                .padding(horizontal=4.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.Center) {
                Label(label,12,true,align=TextAlign.Center)
            }
        }
        if (LocalDensity.current.fontScale>1.25f) Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Shortcut(s("Anggaran","Budget"),Modifier.fillMaxWidth()) { model.update { openFeature(FeatureRoute.Budget) } }
            Shortcut(s("Akun","Accounts"),Modifier.fillMaxWidth()) { model.update { copy(tab=Tab.Accounts) } }
            Shortcut(s("Portofolio","Portfolio"),Modifier.fillMaxWidth()) { model.update { openFeature(FeatureRoute.Investments) } }
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            Shortcut(s("Anggaran","Budget"),Modifier.weight(1f).fillMaxHeight()) { model.update { openFeature(FeatureRoute.Budget) } }
            Shortcut(s("Akun","Accounts"),Modifier.weight(1f).fillMaxHeight()) { model.update { copy(tab=Tab.Accounts) } }
            Shortcut(s("Portofolio","Portfolio"),Modifier.weight(1f).fillMaxHeight()) { model.update { openFeature(FeatureRoute.Investments) } }
        }
    }
}

// Artwork is always local. The two finishes share only the safe text inset.
@Composable
internal fun BalanceSurface(emerald: Boolean, modifier: Modifier = Modifier, body: @Composable ColumnScope.() -> Unit) {
    val art = if (emerald) R.drawable.lajur_emerald else R.drawable.lajur_sapphire
    Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(if (emerald) 20.dp else 24.dp)).then(modifier)) {
        Image(androidx.compose.ui.res.painterResource(art), null, Modifier.matchParentSize(),
            contentScale=androidx.compose.ui.layout.ContentScale.Crop)
        Box(Modifier.matchParentSize().background(Color.Black.copy(alpha=.07f)))
        Column(Modifier.fillMaxWidth().padding(horizontal=18.dp,vertical=if(emerald) 16.dp else 14.dp),
            verticalArrangement=Arrangement.spacedBy(6.dp),content=body)
    }
}

@Composable
internal fun BalanceRule() {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Color.White.copy(alpha=.24f)))
}
