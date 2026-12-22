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
            Label(s("Transaksi terbaru","Recent activity"),17,true,modifier=Modifier.weight(1f).padding(start=4.dp))
            BareAction(s("Semua  ›","See all  ›"),Modifier.testTag("all-transactions")) {
                model.update { openJournal(JournalFilter()) }
            }
        }
        if(month.entries.isEmpty()) Label(s("Belum ada transaksi bulan ini.","No records this month."),
            13,color=s.muted,modifier=Modifier.padding(bottom=10.dp))
        month.entries.take(count).groupBy { it.date }.forEach { (day,rows) ->
            // A dashboard subset is not a complete day total. Use the
            // actual day heading without presenting a misleading subtotal.
            Label(s.day(day),12,true,s.muted,Modifier.padding(start=6.dp,top=8.dp,bottom=2.dp).semantics { heading() })
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(s.card)
                .padding(horizontal=LajurSpacing.inset)) {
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
    val ink=if(delta<0)s.red else if(delta>0)s.green else s.muted
    Column(Modifier.fillMaxWidth().testTag("widget-balance-trend").clip(RoundedCornerShape(22.dp))
        .background(s.card).padding(horizontal=LajurSpacing.inset,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Column(Modifier.fillMaxWidth().testTag("balance").motionClick { model.update { copy(panel=Panel.Trend) } },
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(s("Saldo rekening","Account balance"),14,true,s.muted,
                        Modifier.semantics { heading() })
                }
                ChoiceChevron()
            }
            BookBalanceAmount(month.closing.toBigInteger(), 36, Modifier.testTag("home-closing"))
            FlowRow(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),
                verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Box(Modifier.background(ink.copy(.10f),RoundedCornerShape(9.dp)).padding(horizontal=7.dp,vertical=3.dp)) {
                    RollingMoney(delta,12,ink,signed=true)
                }
                Label(s("sejak awal bulan","since month start"),11,color=s.muted,modifier=Modifier.padding(vertical=2.dp))
            }
        }
        // The actual observed balance line is the artwork, not an icon
        // placed atop a generic card. The opening observation anchors it.
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(s.field)
            .motionClick { model.update { copy(panel=Panel.Trend) } }.padding(10.dp),
            verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Trend(month,Modifier.fillMaxWidth().height(82.dp))
            ValuePair(s.money(month.opening),Modifier.fillMaxWidth(),s.muted,11) {
                Label(s("Saldo awal bulan","Opening balance"),11,color=s.muted)
            }
        }
        Hairline()
        @Composable fun Shortcut(label:String,mod:Modifier,go:()->Unit) {
            Row(mod.heightIn(min=48.dp).motionClick(onClick=go)
                .padding(horizontal=4.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.Center) {
                Label(label,12,true,align=TextAlign.Center)
                Spacer(Modifier.width(3.dp))
                ChoiceChevron()
            }
        }
        if (LocalDensity.current.fontScale>1.25f) Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Shortcut(s("Detail tren","Explore trend"),Modifier.fillMaxWidth()) { model.update { copy(panel=Panel.Trend) } }
            Shortcut(s("Akun","Accounts"),Modifier.fillMaxWidth()) { model.update { copy(tab=Tab.Accounts) } }
            Shortcut(s("Portofolio","Portfolio"),Modifier.fillMaxWidth()) { model.update { openFeature(FeatureRoute.Investments) } }
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            Shortcut(s("Detail tren","Trend"),Modifier.weight(1f).fillMaxHeight()) { model.update { copy(panel=Panel.Trend) } }
            Shortcut(s("Akun","Accounts"),Modifier.weight(1f).fillMaxHeight()) { model.update { copy(tab=Tab.Accounts) } }
            Shortcut(s("Portofolio","Portfolio"),Modifier.weight(1f).fillMaxHeight()) { model.update { openFeature(FeatureRoute.Investments) } }
        }
    }
}
