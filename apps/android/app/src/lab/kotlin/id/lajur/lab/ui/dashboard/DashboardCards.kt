package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.lerp
import kotlin.math.roundToInt

@Composable
internal fun RecentActivity(month: MonthView,ledger: Ledger,model: LabModel,count: Int) {
    val s=style
    Column(Modifier.fillMaxWidth().testTag("widget-latest-records"),
        verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Label(s("Transaksi terbaru","Recent activity"),19,true,modifier=Modifier.weight(1f).padding(start=4.dp))
            BareAction(s("Semua  ›","See all  ›"),Modifier.testTag("all-transactions")) {
                model.update { openJournal(JournalFilter()) }
            }
        }
        if(month.entries.isEmpty()) Label(s("Belum ada transaksi bulan ini.","No records this month."),
            13,color=s.muted,modifier=Modifier.padding(bottom=10.dp))
        else Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(LajurSpacing.cardRadius))
            .background(s.card).padding(horizontal=LajurSpacing.inset, vertical=6.dp)) {
            val entries = month.entries.take(count)
            entries.forEachIndexed { index, row ->
                key(row.id) {
                    val newDay = index == 0 || entries[index - 1].date != row.date
                    if (index > 0) Box(Modifier.padding(start=if (newDay) 0.dp else LajurSpacing.transactionIndent)) {
                        Hairline()
                    }
                    if (newDay) Label(s.day(row.date),13,true,s.muted,
                        Modifier.padding(top=9.dp).semantics { heading() })
                    CompositionLocalProvider(LocalBeat provides (index*2).coerceAtMost(10)) {
                        EntryLine(row,model,refunds=ledger.refundIndex)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun BalanceFolio(month: MonthView, ledger: Ledger, order: AccountSort, model: LabModel) {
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
                var selected by remember(month) { mutableStateOf<Int?>(null) }
                val point=selected?.let { month.points[it] }
                val thread=lerp(leatherInk.muted,leatherInk.text,.52f)
                val delta = Math.subtractExact(month.closing, month.opening)
                val ink = when {
                    delta < 0 -> leatherInk.red
                    delta > 0 -> leatherInk.green
                    else -> leatherInk.muted
                }
                Column(Modifier.fillMaxWidth().testTag("balance")
                    .motionClick { model.update { copy(panel = Panel.Trend) } },
                    verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Label(point?.let { s.day(it.date) } ?: s("Saldo rekening","Account balance"), 14, true, thread,
                            Modifier.weight(1f).semantics { heading() })
                        ChoiceChevron()
                    }
                    FittedRollingMoney(point?.value ?: month.closing, 38, leatherInk.text,
                        Modifier.testTag("home-closing"), stamped=true)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related),
                        verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        RollingMoney(if(point==null) delta else Math.subtractExact(point.value,month.opening), 14, if(point==null) ink else thread, signed = true)
                        Label(s("sejak awal bulan","since month start"), 13, color = leatherInk.text.copy(.76f))
                    }
                    Trend(month, Modifier.fillMaxWidth().height(61.dp).testTag("folio-trend")
                        .pointerInput(month) {
                            fun inspect(x:Float) {
                                val inset=6.dp.toPx()
                                val ratio=(x-inset)/(size.width-inset*2).coerceAtLeast(1f)
                                selected=(ratio.coerceIn(0f,1f)*month.points.lastIndex).roundToInt()
                            }
                            detectHorizontalDragGestures(onDragStart={ inspect(it.x) },
                                onDragCancel={ selected=null },onDragEnd={ selected=null }) { change,_ ->
                                change.consume()
                                inspect(change.position.x)
                            }
                        }, selected=selected ?: month.points.lastIndex,
                        showGuide=point!=null,tracking=true,foil=true)
                    ValuePair(s.money(month.opening), Modifier.fillMaxWidth(),thread,13) {
                        Label(s("Saldo awal bulan","Opening balance"),
                            13, color = leatherInk.text.copy(.76f))
                    }
                }
            }
        }
    }
}
