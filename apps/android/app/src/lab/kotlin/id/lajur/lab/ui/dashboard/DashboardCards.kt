package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.lerp

@Composable
internal fun RecentActivity(month: MonthView,ledger: Ledger,model: LabModel,count: Int): Unit = LajurSlot(UiPart.Recent) {
    val s=style
    Column(Modifier.fillMaxWidth().testTag("widget-latest-records"),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Label(s("Transaksi terbaru","Recent activity"), 19, true,
                modifier = Modifier.weight(1f).semantics { heading() })
            Row(Modifier.testTag("all-transactions").heightIn(min=LajurSpacing.touchTarget)
                .motionClick { model.update { openJournal(JournalFilter()) } }
                .padding(horizontal=LajurSpacing.related),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(s("Semua","See all"),13,true,s.blue)
                ChoiceChevron()
            }
        }
        if(month.entries.isEmpty()) Label(s("Belum ada transaksi bulan ini.","No records this month."),
            13,color=s.muted,modifier=Modifier.padding(bottom=10.dp))
        else {
            val recent=remember(month,count){month.entries.take(count)}
            RecentReceipt(recent,{it.id}) { row ->
                EntryLine(row,model,refunds=ledger.refundIndex,showDate=true,slip=true)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BalanceFolio(month: MonthView, ledger: Ledger, order: AccountSort, model: LabModel): Unit = LajurSlot(UiPart.Balance) {
    val s = style
    val accounts = remember(ledger, order) { ledger.sortedAccounts(order) }
    val leatherInk = remember(s) { Style(dark = true, english = s.english, accent = s.accent, masked = s.masked, tone = s.tone) }
    Column(Modifier.fillMaxWidth().testTag("widget-balance-trend"),
        horizontalAlignment = Alignment.CenterHorizontally) {
        CompositionLocalProvider(LocalStyle provides leatherInk) {
            BalancePocket(accounts, open = { account ->
                model.update {
                    if (this.ledger !== ledger || panel != null || tab != Tab.Dashboard) this
                    else copy(panel = Panel.AccountDetail, selectedAccountId = account.id, groupReturnId = null)
                }
            }) {
                val thread=lerp(leatherInk.muted,leatherInk.text,.52f)
                val delta = Math.subtractExact(month.closing, month.opening)
                val ink = when {
                    leatherInk.masked -> leatherInk.muted
                    delta < 0 -> leatherInk.red
                    delta > 0 -> leatherInk.green
                    else -> leatherInk.muted
                }
                Column(Modifier.fillMaxWidth().testTag("balance")
                    .motionClick { model.update { copy(panel = Panel.Trend) } }
                    .padding(vertical = LajurSpacing.related),
                    verticalArrangement = Arrangement.spacedBy(LajurSpacing.compact)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Label(s("Saldo rekening","Account balance"), 14, true, thread,
                            Modifier.weight(1f).semantics { heading() })
                        if (LocalDensity.current.fontScale > 1.15f) ChoiceChevron()
                        else Row(Modifier.background(leatherInk.text.copy(.10f), CircleShape)
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                            Label(s("Tren", "Trend"), 12, true, thread)
                            ChoiceChevron()
                        }
                    }
                    FittedRollingMoney(month.closing, 38, leatherInk.text,
                        Modifier.testTag("home-closing"), stamped=true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related),
                        verticalArrangement = Arrangement.spacedBy(LajurSpacing.space(2))) {
                        Row(Modifier.background(ink.copy(.13f), CircleShape)
                            .padding(horizontal = 9.dp, vertical = 4.dp)) {
                            RollingMoney(delta, 14, ink, signed = true)
                        }
                        Label(s("sejak awal bulan","since month start"), 13,
                            color = leatherInk.text.copy(.76f), modifier = Modifier.padding(vertical = LajurSpacing.caption))
                    }
                    ValuePair(s.money(month.opening), Modifier.fillMaxWidth().padding(top=LajurSpacing.related),thread,13) {
                        Label(s("Saldo awal bulan","Opening balance"),
                            13, color = leatherInk.text.copy(.76f))
                    }
                }
            }
        }
    }
}
