package id.lajur.lab

import id.lajur.mobile.checkedSum
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

internal val scheduleDestinations=setOf(Panel.Budget,Panel.Bills,Panel.Trackers,Panel.Goals)

// Kept above the keyed panel, discarded on closing the sheet.
internal class ScheduleState {
    val scroll=ScrollState(0)
    var period by mutableStateOf(PlanPeriod.All)
    var query by mutableStateOf("")
    var filtering by mutableStateOf(false)
}

@Composable
internal fun <T> JournalSegments(items:List<T>, active:T, prefix:String, label:(T)->String, enabled:(T)->Boolean={true}, shortLabels:Boolean=false, select:(T)->Unit) {
    val s=style
    val choice=remember { ChoiceMotion() }
    BoxWithConstraints(Modifier.fillMaxWidth().background(s.field,RoundedCornerShape(17.dp)).padding(LajurSpacing.space(3))) {
        val scale = LocalDensity.current.fontScale
        val columns = when {
            shortLabels && maxWidth >= (64 * items.size * scale).dp -> items.size
            shortLabels && items.size == 3 -> 1
            maxWidth < 292.dp || scale > 1.12f -> 2
            else -> 4
        }
        Column(Modifier.fillMaxWidth().selectableGroup().then(choice.track(if(s.dark)lerp(s.field,s.text,.12f) else s.card,14.dp))) {
            items.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    row.forEach { item ->
                        val chosen=item==active
                        val available=enabled(item)
                        val identity=item ?: prefix
                        val lit=available && choice.covered(identity,chosen)
                        Box(Modifier.weight(1f).fillMaxHeight().heightIn(min=LajurSpacing.touchTarget).testTag(prefix+item)
                            .then(choice.field(identity,chosen)).motionSelect(chosen,enabled=available){select(item)}
                            .padding(LajurSpacing.caption),contentAlignment=Alignment.Center) {
                            Label(label(item),12,lit,if(lit)s.blue else s.muted,align=TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ScheduledEntries(ledger:Ledger,model:LabModel,state:ScheduleState) {
    androidx.activity.compose.BackHandler(state.filtering){state.filtering=false}
    val s=style
    val period=state.period
    val query=state.query
    val matching=remember(ledger,period,query){ledger.scheduled(period,query)}
    val active=period!=PlanPeriod.All || query.isNotBlank()
    @Composable fun ScheduleEntry() {
        Action(s("Jadwalkan transaksi","Schedule transaction"),Modifier.fillMaxWidth().testTag("plan-record"),true) {
            model.update { contextEntry(ledger,Panel.Planned) }
        }
    }
    if(ledger.planned.isEmpty()) {
        EmptyPanel(LajurGlyph.Calendar,s("Belum ada transaksi terencana","No planned records"),
            s("Saldo baru berubah saat transaksi dicatat.","Your balance changes only when you post an entry.")) { ScheduleEntry() }
    } else {
        val totals=remember(matching){matching.planTotals()}
        @Composable fun Money(value:java.math.BigInteger,size:Int,ink:Color,signed:Boolean=false) {
            if(value.abs().bitLength()<=63) FittedRollingMoney(value.toLong(),size,ink,signed=signed)
            else Label((if(signed && value.signum()>0) "+" else "")+s.grossMoney(value),14,true,ink)
        }
        JournalSlip(Modifier.componentEntrance(0)) {
            Column(Modifier.padding(horizontal=16.dp,vertical=7.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))) {
                ValuePair(matching.size.toString()+s(" rencana"," planned"),ink=s.symbolGold,size=12) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                        LajurIcon(LajurGlyph.Calendar,s.symbolGold,Modifier.size(18.dp))
                        Label(s("Selisih terencana","Planned net flow"),13,true,s.muted)
                    }
                }
                Money(totals.net,30,s.text,true)
                RatioRail(listOf(totals.income.toDouble() to s.green,totals.expense.toDouble() to s.red))
                AdaptiveMoneyPair(s("Masuk","In"),s.grossMoney(totals.income),s("Keluar","Out"),
                    s.grossMoney(totals.expense),s.green,s.red,cellPadding=9){
                    Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                        Column(Modifier.weight(1f).background(s.green.copy(.085f),RoundedCornerShape(13.dp)).padding(LajurSpacing.space(9))) {
                            Label(s("Masuk","In"),12,color=s.muted)
                            Money(totals.income,16,s.green)
                        }
                        Column(Modifier.weight(1f).background(s.red.copy(.085f),RoundedCornerShape(13.dp)).padding(LajurSpacing.space(9))) {
                            Label(s("Keluar","Out"),12,color=s.muted)
                            Money(totals.expense,16,s.red)
                        }
                    }
                }
                matching.minByOrNull{it.date}?.let{next->
                    ValuePair(s.day(next.date)+" "+next.date.year,Modifier.fillMaxWidth(),ink=s.symbolGold) {
                        Label(s("Terdekat · ","Next · ")+next.note.ifBlank{next.category.name},13,true)
                    }
                }
                val span=when(period){PlanPeriod.Week->7L;PlanPeriod.Month->30L;else->null}
                if(span!=null)Label(s.day(ledger.asOf.plusDays(1))+" – "+s.day(ledger.asOf.plusDays(span))+" "+ledger.asOf.plusDays(span).year,13,true)
                Label(s("Belum dihitung dalam saldo.","Excluded from actual balances."),12,color=s.muted)
            }
            SlipSeam()
            Column(Modifier.padding(horizontal=LajurSpacing.control)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                    Box(Modifier.weight(1f)){ ScheduleEntry() }
                    val control=Modifier.testTag("plan-filter").semantics {
                        selected=active
                        stateDescription=if(state.filtering)s("Terbuka","Expanded") else s("Tertutup","Collapsed")
                    }
                    val filter=s("Cari dan saring jadwal","Search and filter plans")
                    if(LocalDensity.current.fontScale>1.15f ||
                        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp<350) {
                        LajurIconButton(filter,{ state.filtering=!state.filtering },control,base=s.field) {
                            LajurIcon(LajurGlyph.Sliders,if(state.filtering || active)s.blue else s.text)
                        }
                    } else LajurIconAction(if(state.filtering)s("Tutup","Close") else s("Cari","Search"),
                        if(state.filtering)LajurGlyph.Clear else LajurGlyph.Search,
                        control.semantics { contentDescription=filter }) { state.filtering=!state.filtering }
                }
                MotionVisibility(state.filtering,follow=true) {
                    Column(Modifier.padding(top=10.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))) {
                        Box(Modifier.componentEntrance(0)) {
                            SearchEntry(query,s("Cari jadwal","Search plans"),"plan-search"){state.query=it}
                        }
                        Box(Modifier.componentEntrance(1)) {
                            JournalSegments(PlanPeriod.entries,period,"plan-period-", { when(it) {
                                PlanPeriod.All -> s("Semua","All")
                                PlanPeriod.Due -> s("Jatuh tempo","Due now")
                                PlanPeriod.Week -> s("7 hari","7 days")
                                PlanPeriod.Month -> s("30 hari","30 days")
                            } }) { state.period=it }
                        }
                    }
                }
                MotionVisibility(active && (!state.filtering || matching.isEmpty() || query.isNotBlank())) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        val status=when {
                            matching.isEmpty() -> s("Tidak ada jadwal yang cocok","No matching plans")
                            period==PlanPeriod.Due -> s("Hari ini dan tertunda","Today and overdue")
                            period==PlanPeriod.Week -> s("7 hari ke depan","Next 7 days")
                            period==PlanPeriod.Month -> s("30 hari ke depan","Next 30 days")
                            else -> s("Hasil pencarian","Search results")
                        }
                        Label(status+if(query.isBlank() || matching.isEmpty()) "" else " · "+query,12,true,s.muted,
                            Modifier.weight(1f).testTag("plan-filtered").reform(changePhase(status),0),lines=2)
                        BareAction(s("Reset","Reset"),Modifier.testTag("plan-reset")){
                            state.period=PlanPeriod.All; state.query=""; state.filtering=false
                        }
                    }
                }
            }
        }
        ReceiptStack(matching,ledger.asOf,scheduled=true) { index,entry ->
            Box(Modifier.componentEntrance(index+1)) { EntryLine(entry,model,Panel.Planned,slip=true) }
        }
    }
    SchedulePlanning(ledger,model)
}

@Composable
private fun SchedulePlanning(ledger:Ledger,model:LabModel) {
    val s=style
    val budget=ledger.catalog.budget
    fun open(route:FeatureRoute) = model.update {
        if(panel!=Panel.Planned || this.ledger!==ledger || !sectionReady()) this
        else openFeature(route).copy(fromSchedule=true)
    }
    Column(Modifier.fillMaxWidth().componentEntrance(3),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Label(s("Perencanaan","Planning"),14,true,s.muted,Modifier.padding(start=5.dp))
        JournalSlip {
            Row(Modifier.fillMaxWidth().testTag("planning-budget").motionClick { open(FeatureRoute.Budget) }
                .padding(horizontal=14.dp,vertical=10.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                Badge(LajurGlyph.Dial,s.symbolGold)
                Column(Modifier.weight(1f)) {
                    Label(if(budget==null)s("Atur anggaran","Set a budget") else s("Sisa sebelum rencana","Remaining before plans"),13,true,s.muted)
                    if(budget!=null) {
                        val remaining=remember(ledger,budget) {
                            val assigned=budget.lines.fold(0L){sum,line->checkedSum(sum,line.assigned)}
                            val net=budget.lines.fold(0L){sum,line->checkedSum(sum,ledger.budgetNet(line,budget))}
                            checkedSum(assigned,net)
                        }
                        FittedRollingMoney(remaining,24,if(remaining<0)s.red else s.text)
                    }
                }
                ChoiceChevron()
            }
            SlipSeam()
            val due=ledger.bills.firstExpenseDue()
            CatalogRow(s("Tagihan rutin","Recurring bills"),due?.let{s("Berikutnya · ","Next · ")+s.day(it.due!!)},
                glyph=LajurGlyph.Calendar,modifier=Modifier.testTag("planning-bills"),open={open(FeatureRoute.Subscriptions)})
            SheetRule()
            CatalogRow(s("Pelacak","Trackers"),glyph=LajurGlyph.Activity,modifier=Modifier.testTag("planning-trackers"),open={open(FeatureRoute.Trackers)})
            SheetRule()
            CatalogRow(s("Tujuan","Goals"),glyph=LajurGlyph.Target,modifier=Modifier.testTag("planning-goals"),open={open(FeatureRoute.Goals)})
        }
    }
}
