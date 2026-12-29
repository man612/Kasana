package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

// Keep the earliest outstanding expense visible, including overdue bills.
// A missing estimate is distinct from zero. Income never competes for this slot.
internal fun List<Bill>.firstExpenseDue():Bill? = asSequence()
    .filter { it.active && !it.completed && it.direction==Kind.Expense && it.due!=null }
    .minWithOrNull(compareBy<Bill> { it.due }.thenBy { it.id })

internal fun spendingShare(part:Long,total:Long):String {
    if(total<=0 || part<=0) return "0%"
    if(part>=total) return "100%"
    val percentage=part.toDouble()/total*100
    return when {
        percentage<1 -> "<1%"
        percentage>=99.5 -> ">99%"
        else -> percentage.roundToInt().toString()+"%"
    }
}

@Composable
internal fun ShareRing(amount:Long,total:Long,modifier:Modifier,tone:Color) {
    val ratio=if(total>0) (amount.toDouble()/total).toFloat().coerceIn(0f,1f) else 0f
    val arc=animateFloatAsState(ratio,if(LocalReducedMotion.current) snap() else Motion.shareSpring(),
        label="Largest expense share")
    val reveal=rememberReveal(Unit,Motion.ChartDuration)
    Box(modifier,contentAlignment=Alignment.Center) {
        Canvas(Modifier.matchParentSize()) {
            val width=size.minDimension*.105f
            val rect=Size(size.width-width,size.height-width)
            val start=Offset(width/2,width/2)
            drawArc(tone.copy(.20f),0f,360f,false,start,rect,style=Stroke(width))
            val sweep=360f*arc.value.coerceIn(0f,1f)*Motion.smooth(reveal.value).coerceIn(0f,1f)
            if(sweep>0) drawArc(tone,-90f,sweep,false,start,rect,
                style=Stroke(width,cap=if(sweep in 16f..342f) StrokeCap.Round else StrokeCap.Butt))
        }
        Label(spendingShare(amount,total),10,true,lines=1)
    }
}

@Composable
internal fun DueStamp(day:LocalDate,tone:Color,modifier:Modifier): Unit = LajurSlot(UiPart.Due) {
    val s=style
    val locale=if(s.english)Locale.ENGLISH else Locale.forLanguageTag("id-ID")
    val month=day.month.getDisplayName(TextStyle.SHORT,locale).uppercase(locale)
    val reveal=rememberReveal(day,Motion.ContextChangeDuration)
    Column(modifier.revealAt(reveal,0,3f).clip(RoundedCornerShape(12.dp)).background(tone.copy(.12f))
        .clearAndSetSemantics { contentDescription=s.day(day)+" "+day.year },
        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center) {
        Label(month,10,true,tone,lines=1)
        Label(day.dayOfMonth.toString(),17,true,lines=1)
    }
}

@Composable
internal fun SpendingTile(month:MonthView,modifier:Modifier,open:()->Unit) {
    val s=style
    val last=month.points.lastOrNull()?.date
    val period=if(last!=null) (if(last.dayOfMonth>1)"1–" else "")+s.day(last)+" "+last.year
        else s.month(month.month)
    val peak=month.spending.firstOrNull { it.second>0 }
    Insight("spending",modifier,s("Pengeluaran","Spending"),month.expense,period,
        LajurGlyph.Chart,s.red,open,peak?.first?.name,peak?.second,
        s("Kategori terbesar","Top category"),s("Belum ada pengeluaran","No spending yet"),
        strip = {
            val parts = remember(month) { month.spending.filter { it.second > 0 }
                .map { (category,amount) -> amount.toDouble() to pigment(category.color) } }
            if (parts.isNotEmpty()) SpendingStrip(parts) else Hairline()
        }) { mark ->
        ShareRing(peak?.second ?: 0L,month.expense,mark,peak?.let { pigment(it.first.color) } ?: s.red)
    }
}

@Composable
internal fun BillsTile(ledger:Ledger,modifier:Modifier,open:()->Unit) {
    val s=style
    val bills=remember(ledger) { ledger.activeBills().filter { it.direction==Kind.Expense && !it.completed } }
    val next=remember(bills) { bills.firstExpenseDue() }
    val date=next?.due
    val late=date!=null && date<ledger.asOf
    val today=date==ledger.asOf
    val caption=when {
        late -> s("Lewat jatuh tempo","Overdue")
        today -> s("Jatuh tempo hari ini","Due today")
        else -> s("Tagihan terdekat","Next bill")
    }
    Insight("bills",modifier,s("Tagihan rutin","Recurring bills"),ledger.bills.monthly(),
        s("Rata-rata per bulan","Monthly average"),LajurGlyph.Repeat,s.blue,open,
        next?.name,next?.expectedAmount,caption,
        if(bills.isEmpty()) s("Belum ada tagihan","No bills yet") else s("Belum ada jadwal","No due date"),
        urgent=late || today,unknown=bills.isNotEmpty() && bills.all { it.expectedAmount==null },
        strip = {
            if (date == null) Hairline() else {
                val due = remember(bills,date) { bills.mapNotNull { it.due }.filter {
                    it.year==date.year && it.month==date.month
                }.map { it.dayOfMonth }.toSet() }
                val clock = LocalIconProgress.current ?: rememberReveal(date)
                val description = s("Tanggal jatuh tempo: ","Due dates: ") + due.sorted().joinToString() +
                    " · " + s.month(java.time.YearMonth.from(date))
                Canvas(Modifier.fillMaxWidth().height(10.dp).semantics { contentDescription = description }) {
                    val step = size.width / date.lengthOfMonth()
                    for (day in 1..date.lengthOfMonth()) {
                        val h = if(day in due) size.height else size.height*.32f
                        val x = (day-.5f)*step
                        val rise = Motion.reveal(clock.value,day/6)
                        drawLine(if (day in due) (if (late && day == date.dayOfMonth) s.red else s.blue)
                            else s.muted.copy(.48f), Offset(x,size.height),Offset(x,size.height-h*rise),step*.63f)
                    }
                }
            }
        }) { mark ->
        if(date!=null) DueStamp(date,if(late)s.red else s.blue,mark)
    }
}

@Composable
private fun Insight(id:String,modifier:Modifier,title:String,amount:Long,period:String,glyph:LajurGlyph,
    tone:Color,open:()->Unit,detail:String?,value:Long?,context:String,empty:String,
    urgent:Boolean=false,unknown:Boolean=false,strip:@Composable ()->Unit,mark:@Composable (Modifier)->Unit) {
    val s=style
    val scale=LocalDensity.current.fontScale
    val compact=LocalConfiguration.current.screenWidthDp<390 && scale<=1.05f
    val visual=when {
        scale>1.15f -> (48*scale).dp
        compact -> 40.dp
        else -> 44.dp
    }
    Column(modifier.testTag("insight-$id").ledgerCard()
        .then(if(LocalInsightTint.current) Modifier.background(Brush.verticalGradient(listOf(tone.copy(if(s.dark).12f else .085f),tone.copy(0f)))) else Modifier)
        .motionClick(onClick=open).padding(if(compact)12.dp else 14.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
            LajurIcon(glyph,tone,Modifier.size(17.dp))
            Label(title,if(compact)13 else 14,true,modifier=Modifier.weight(1f))
            if(!compact) ChoiceChevron()
        }
        Spacer(Modifier.height(if(compact)6.dp else 8.dp))
        if(unknown) Label(s("Belum diisi","Not set"),18,true)
        else FittedRollingMoney(amount,if(compact)20 else 22)
        Spacer(Modifier.height(LajurSpacing.space(3)))
        Label(period,11,color=s.muted)
        Spacer(Modifier.height(if(compact)5.dp else 7.dp))
        Spacer(Modifier.weight(1f))
        strip()
        Spacer(Modifier.height(if(compact)6.dp else 8.dp))
        Row(Modifier.fillMaxWidth().heightIn(min=(53*scale.coerceAtLeast(1f)).dp).testTag("highlight-$id"),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(if(compact) LajurSpacing.related else LajurSpacing.control)) {
            if(detail==null) {
                Label(empty,12,color=s.muted)
            } else {
                mark(Modifier.size(visual).testTag("mark-$id"))
                Column(Modifier.weight(1f).semantics { stateDescription=context },
                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(3))) {
                    Label(detail,12,true,lines=2)
                    if(value!=null) FittedRollingMoney(value,12,if(urgent)s.red else s.muted,minSize=11)
                    else Label(s("Belum diisi","Not set"),11,color=s.muted)
                }
            }
        }
    }
}

// Use the same breakpoints in the layout editor and the dashboard. Above the
// square's text budget the widgets reflow rather than shrinking the type.
@Composable
internal fun usePairedWidgets():Boolean {
    val width=LocalConfiguration.current.screenWidthDp
    val scale=LocalDensity.current.fontScale
    return width>=360 && scale<=when {
        width<390 -> 1f
        width<412 -> 1.05f
        else -> 1.12f
    }
}

// Sorted amounts run left to right. Collapse the long tail into a neutral
// remainder instead of stretching tiny categories into equal-width dots.
@Composable
private fun SpendingStrip(parts:List<Pair<Double,Color>>): Unit = LajurSlot(UiPart.Activity) {
    val s=style
    val total=parts.sumOf { it.first }
    val progress=rememberReveal(parts,Motion.SpendingChartDuration)
    val slices=remember(parts,s) {
        val shown=parts.take(3).takeWhile { it.first>=total*.06 }
        val rest=total-shown.sumOf { it.first }
        if(rest>0)shown+(rest to s.muted.copy(.65f)) else shown
    }
    Canvas(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(4.dp))) {
        var x=0f
        val head=size.width*Motion.smooth(progress.value)
        val seam=1.6.dp.toPx()
        slices.forEachIndexed { i,(amount,tone) ->
            val end=if(i==slices.lastIndex) size.width else x+(amount/total*size.width).toFloat()
            val width=minOf(head,end)-x
            if(width>0f) drawRect(tone,Offset(x,0f),Size(width,size.height))
            if(i>0 && x<head) drawLine(s.card,Offset(x,0f),Offset(x,size.height),seam)
            x=end
        }
    }
}
