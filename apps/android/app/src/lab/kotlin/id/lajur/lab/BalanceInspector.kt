package id.lajur.lab

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun BalanceInspector(month: MonthView, selected: Int, model: LabModel, change: (Int) -> Unit) {
    val s=style
    val days=month.points
    if(days.isEmpty())return
    var history by rememberReading("Explorer.history",month.month){mutableStateOf(false)}
    val point=days[selected]
    var changes by rememberReading("trend.changes",month.month){mutableStateOf(false)}
    val deltas=remember(month){days.mapIndexed{i,p->Math.subtractExact(p.value,days.getOrNull(i-1)?.value ?: month.opening)}}
    val peak=remember(month,changes){days.indices.maxByOrNull{if(changes)deltas[it] else days[it].value} ?: 0}
    val low=remember(month,changes){days.indices.minByOrNull{if(changes)deltas[it] else days[it].value} ?: 0}
    val active by rememberUpdatedState(selected)
    val last=days.lastIndex
    var tracking by remember(month) { mutableStateOf(false) }
    val current by rememberUpdatedState(change)
    fun pick(x:Float,width:Int,inset:Float) {
        val fraction=((x-inset)/(width-2*inset).coerceAtLeast(1f)).coerceIn(0f,1f)
        if(changes){
            val bar=(fraction*days.size).toInt().coerceIn(0,last)
            if(bar!=active)current(bar)
            return
        }
        val index=(fraction*last).roundToInt()
        if(index!=active)current(index)
    }
    val counts=remember(month) { month.entries.groupingBy { it.date }.eachCount() }
    val count=counts[point.date] ?: 0
    ChoiceSegments(listOf(s("Saldo","Balance"),s("Perubahan","Change"),s("Harian","Daily")),
        if(history)2 else if(changes)1 else 0,tag={if(it==2)"daily-history" else "trend-mode-$it"}){
        history=it==2
        if(!history)changes=it==1
    }
    fun openDay(index:Int){
        val date=days[index].date
        model.update{
            if(panel!=Panel.Trend && !(panel==Panel.Report && report==ReportKind.Trends))this
            else openJournal(JournalFilter(from=date,until=date))
        }
    }
    if(history){
        androidx.activity.compose.BackHandler{history=false}
        Label(s("Saldo akhir hari · ","Daily closing balance · ")+s.month(month.month),15,true)
        Label(s("Pilih tanggal dengan transaksi untuk membuka jurnal.","Select a day with activity to open the journal."),13,color=s.muted)
        CatalogGroup{
            days.forEachIndexed{i,p->
                val n=counts[p.date]?:0
                if(i>0)SheetRule()
                val subtitle=(if(n==0)s("Tanpa transaksi","No entries") else n.toString()+s(" transaksi"," entries"))+
                    if(s.masked)"" else " · "+if(deltas[i]==0L)s("Tetap","Unchanged")else s.money(deltas[i],true)
                CatalogRow(s.day(p.date),subtitle,p.value,modifier=Modifier.testTag("balance-day-$i"),
                    open=if(n>0)({change(i);openDay(i)})else null)
            }
        }
        return
    }
    Card {
        val movement=deltas[selected]
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            @Composable fun Step(back:Boolean) {
                val enabled=if(back)selected>0 else selected<last
                PeriodStep(!back,if(back)s("Hari sebelumnya","Previous day") else s("Hari berikutnya","Next day"),
                    Modifier.testTag(if(back)"day-prev" else "day-next"),enabled) {
                    change((selected+if(back)-1 else 1).coerceIn(0,last))
                }
            }
            Step(true)
            Label(s.day(point.date)+" "+point.date.year,15,true,modifier=Modifier.weight(1f).testTag("day-label"),
                align=TextAlign.Center)
            Step(false)
        }
        val reduced=LocalReducedMotion.current
        CompositionLocalProvider(LocalReducedMotion provides (tracking || reduced)) {
            FittedRollingMoney(if(changes)movement else point.value,32,
                if(s.masked || !changes || movement==0L)s.text else if(movement>0)s.green else s.red,
                signed=changes,modifier=Modifier.testTag("day-balance"),align=TextAlign.Center)
        }
        Label(when{
            s.masked->s("Nominal disembunyikan","Amounts hidden")
            changes->s("Saldo akhir hari · ","Closing balance · ")+s.money(point.value)
            movement==0L->s("Saldo akhir hari tidak berubah","Closing balance unchanged")
            else->s.money(movement,true)+if(selected==0)s(" dari saldo awal"," vs opening balance")else s(" dari kemarin"," vs yesterday")
        },
            13,true,if(s.masked || changes)s.muted else if(movement>0)s.green else if(movement<0)s.red else s.muted,
            modifier=Modifier.fillMaxWidth(),align=TextAlign.Center)
        if(!s.masked){
            val graph=Modifier.fillMaxWidth().height(146.dp).testTag("daily-chart")
                .semantics {
                    if (last>0) {
                        progressBarRangeInfo=ProgressBarRangeInfo(selected.toFloat(),0f..last.toFloat(),last-1)
                        setProgress { raw ->
                            val next=raw.roundToInt().coerceIn(0,last)
                            if (next==selected) false else { change(next);true }
                        }
                    }
                }
                .pointerInput(month,changes) {
                    detectTapGestures { pick(it.x,size.width,6.dp.toPx()) }
                }.pointerInput(month,changes) {
                    detectHorizontalDragGestures(
                        onDragStart={tracking=true;pick(it.x,size.width,6.dp.toPx())},
                        onDragEnd={tracking=false},onDragCancel={tracking=false}
                    ) { event,_ -> event.consume();pick(event.position.x,size.width,6.dp.toPx()) }
                }
            if(!changes) Trend(month,graph,selected,showGuide=true,tracking=tracking,foil=true)
            else {
                val limit=remember(deltas){deltas.maxOf{kotlin.math.abs(it.toDouble())}.coerceAtLeast(1.0)}
                androidx.compose.foundation.Canvas(graph.semantics{contentDescription=s.day(point.date)+" · "+s.money(movement,true)}.padding(LajurSpacing.compact)){
                    val w=minOf(18.dp.toPx(),size.width/days.size*.66f)
                    val mid=size.height/2
                    drawLine(s.muted,androidx.compose.ui.geometry.Offset(0f,mid),androidx.compose.ui.geometry.Offset(size.width,mid),1.dp.toPx())
                    deltas.forEachIndexed{i,v->
                        val x=size.width*(i+.5f)/days.size
                        val h=(v/limit*mid).toFloat()
                        if(i==selected)drawLine(s.blue.copy(.20f),androidx.compose.ui.geometry.Offset(x,0f),androidx.compose.ui.geometry.Offset(x,size.height),w+5.dp.toPx())
                        val color=if(v==0L)s.muted else if(v>0)s.green else s.red
                        drawRoundRect(color.copy(if(i==selected)1f else .72f),androidx.compose.ui.geometry.Offset(x-w/2,minOf(mid,mid-h)),
                            androidx.compose.ui.geometry.Size(w,kotlin.math.abs(h).coerceAtLeast(2.dp.toPx())),androidx.compose.ui.geometry.CornerRadius(w*.25f))
                    }
                }
            }
            if(last>0)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
                Label(s.day(days.first().date),11,color=s.muted)
                Label(s.day(days.last().date),11,color=s.muted)
            }
            val caption=when{
                last==0->s("Baru satu hari tercatat.","Only one day recorded.")
                peak==low && changes->s("Perubahan sama setiap hari.","Same change each day.")
                peak==low->s("Saldo sama setiap akhir hari.","Same closing balance each day.")
                changes->s("Perubahan harian (Rp) · Garis tengah berarti nol.","Daily change (Rp) · The middle line is zero.")
                else->s("Saldo akhir hari (Rp) · Geser atau gunakan panah.","Daily closing balance (Rp) · Drag or use the arrows.")
            }
            Label(caption,12,color=s.muted,modifier=Modifier.testTag("trend-caption"))
            @Composable fun Jump(index:Int,high:Boolean,mod:Modifier){
                val text=if(high)s("Tertinggi","High")else s("Terendah","Low")
                Column(mod.heightIn(min=56.dp).controlFace(s.field,LajurSpacing.fieldRadius)
                    .testTag(if(high)"trend-high"else "trend-low").motionClick{if(selected!=index)change(index)}
                    .padding(horizontal=10.dp,vertical=8.dp)){
                    Label(text+" · "+s.day(days[index].date),12,true,if(selected==index)s.blue else s.muted)
                    FittedRollingMoney(if(changes)deltas[index] else days[index].value,15,signed=changes)
                }
            }
            if(peak!=low)if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.18f){
                Jump(low,false,Modifier.fillMaxWidth())
                Jump(peak,true,Modifier.fillMaxWidth())
            } else Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                Jump(low,false,Modifier.weight(1f));Jump(peak,true,Modifier.weight(1f))
            }
        }
        val opening=if(selected==0)month.opening else days[selected-1].value
        val other=remember(month,selected){
            movement.toBigInteger()-month.entries.filter{it.date==point.date}.sumOf{it.signed.toBigInteger()}
        }
        if(!s.masked && other.signum()!=0)ValuePair(s.grossMoney(other)){
            Label(s("Saldo awal rekening baru","Opening balances of new accounts"),13,color=s.muted)
        }
        if(changes)ValuePair(s.money(opening)){Label(s("Saldo awal hari","Opening balance"),13,color=s.muted)}
        Action(if (count==0) s("Tidak ada transaksi","No transactions") else
            s("Lihat $count transaksi","View $count transactions"),Modifier.fillMaxWidth().testTag("day-journal"),primary=true,enabled=count>0) {
            openDay(selected)
        }
    }
}
