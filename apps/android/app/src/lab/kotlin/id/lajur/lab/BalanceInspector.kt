package id.lajur.lab

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun BalanceInspector(month: MonthView, selected: Int, model: LabModel, change: (Int) -> Unit) {
    val s=style
    val days=month.points
    val point=days[selected]
    val last=days.lastIndex
    var tracking by remember(month) { mutableStateOf(false) }
    val current by rememberUpdatedState(change)
    fun pick(x:Float,width:Int,inset:Float) {
        val fraction=((x-inset)/(width-2*inset).coerceAtLeast(1f)).coerceIn(0f,1f)
        current((fraction*last).roundToInt())
    }
    val counts=remember(month) { month.entries.groupingBy { it.date }.eachCount() }
    val count=counts[point.date] ?: 0
    Card {
        val movement=Math.subtractExact(point.value,days.getOrNull(selected-1)?.value ?: month.opening)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            @Composable fun Step(back:Boolean) {
                val enabled=if(back)selected>0 else selected<last
                LajurIconButton(if(back)s("Hari sebelumnya","Previous day") else s("Hari berikutnya","Next day"),
                    { change((selected+if(back)-1 else 1).coerceIn(0,last)) },
                    Modifier.testTag(if(back)"day-prev" else "day-next"),base=s.field,enabled=enabled,faceSize=34.dp) {
                    Box(Modifier.graphicsLayer {
                        rotationZ=if(back)180f else 0f
                        alpha=if(enabled)1f else .36f
                    }) { ChoiceChevron() }
                }
            }
            Step(true)
            Label(s.day(point.date)+" "+point.date.year,15,true,modifier=Modifier.weight(1f).testTag("day-label"),
                align=TextAlign.Center)
            Step(false)
        }
        val reduced=LocalReducedMotion.current
        CompositionLocalProvider(LocalReducedMotion provides (tracking || reduced)) {
            FittedRollingMoney(point.value,34,modifier=Modifier.testTag("day-balance"),align=TextAlign.Center)
        }
        Label(if(movement==0L)s("Tidak berubah","No change") else s.money(movement,true)+s(" dari hari sebelumnya"," vs. previous day"),
            13,true,if(movement>0)s.green else if(movement<0)s.red else s.muted,
            modifier=Modifier.fillMaxWidth(),align=TextAlign.Center)
        Trend(month,Modifier.fillMaxWidth().height(118.dp).testTag("daily-chart")
            .semantics {
                if (last>0) {
                    progressBarRangeInfo=ProgressBarRangeInfo(selected.toFloat(),0f..last.toFloat(),last-1)
                    setProgress { raw ->
                        val next=raw.roundToInt().coerceIn(0,last)
                        if (next==selected) false else { change(next);true }
                    }
                }
            }
            .pointerInput(month) {
                detectTapGestures { pick(it.x,size.width,6.dp.toPx()) }
            }.pointerInput(month) {
                detectHorizontalDragGestures(
                    onDragStart={tracking=true;pick(it.x,size.width,6.dp.toPx())},
                    onDragEnd={tracking=false},onDragCancel={tracking=false}
                ) { event,_ -> event.consume();pick(event.position.x,size.width,6.dp.toPx()) }
            },selected,showGuide=true,tracking=tracking,foil=true)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Label(s.day(days.first().date),11,color=s.muted)
            Label(s.day(days.last().date),11,color=s.muted)
        }
        Action(if (count==0) s("Tidak ada transaksi","No transactions") else
            s("Lihat $count transaksi","View $count transactions"),Modifier.fillMaxWidth().testTag("day-journal"),primary=true,enabled=count>0) {
            model.update { openJournal(JournalFilter(from=point.date,until=point.date)) }
        }
    }
}
