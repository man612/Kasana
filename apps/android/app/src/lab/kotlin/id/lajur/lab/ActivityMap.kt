package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.YearMonth
import id.lajur.mobile.checkedSum

// A cell represents visible journal rows on a local calendar date. Never
// recompute postings from account balances, cash-flow totals or split counts.
internal data class ActivityMonth(val month:YearMonth) {
    val lead=month.atDay(1).dayOfWeek.value-1
    val weeks=(lead+month.lengthOfMonth()+6)/7
    fun dateAt(week:Int,weekday:Int): LocalDate? {
        if (week !in 0 until weeks || weekday !in 0..6) return null
        val d=week*7+weekday+1-lead
        return if (d in 1..month.lengthOfMonth()) month.atDay(d) else null
    }
}

internal data class ActivityTotals(val count:Int,val income:Long,val expense:Long)
internal fun JournalResult.activityTotals(month:YearMonth):ActivityTotals {
    var income=0L
    var expense=0L
    var count=0
    for ((date,rows) in groups) if (YearMonth.from(date)==month) for(row in rows) {
        count++
        val amount=contributions.getValue(row.id)
        if(amount>0) income=checkedSum(income,amount)
        if(amount<0) expense=checkedSum(expense,Math.negateExact(amount))
    }
    return ActivityTotals(count,income,expense)
}

@Composable
internal fun ActivityMap(result:JournalResult,book:Ledger,selected:LocalDate,filtered:Boolean,
    select:(LocalDate)->Unit, openList:()->Unit) {
    val s=style
    val month=YearMonth.from(selected)
    val today=book.asOf
    val floor=remember(result,book) {
        minOf(book.months.first().month.atDay(1),result.groups.keys.minOrNull() ?: today)
    }
    val totals=remember(result,month) { result.activityTotals(month) }
    val rows=result.groups[selected].orEmpty()
    val scale=LocalDensity.current.fontScale
    val small=scale>1.35f || LocalConfiguration.current.screenWidthDp<350
    // The view stays fixed when a day in a neighbouring month is touched.
    var end by remember(result) { mutableStateOf(month) }
    val blocks=remember(end,small) {
        ((if(small) 1 else 2) downTo 0).map { ActivityMonth(end.minusMonths(it.toLong())) }
    }
    val reveal=rememberReveal(end,Motion.ActivityMapDuration)
    fun choose(day:LocalDate) {
        if(day<floor || day>today)return
        val m=YearMonth.from(day)
        if(m<blocks.first().month || m>end)end=m
        select(day)
    }
    @Composable fun Arrow(next:Boolean,byMonth:Boolean) {
        val target=if(byMonth) selected.plusMonths(if(next) 1L else -1L)
            else selected.plusDays(if(next) 1L else -1L)
        val label=if(byMonth) {
            if(next)s("Bulan berikutnya","Next month") else s("Bulan sebelumnya","Previous month")
        } else if(next)s("Hari berikutnya","Next day") else s("Hari sebelumnya","Previous day")
        val available=if(byMonth) YearMonth.from(target) in YearMonth.from(floor)..YearMonth.from(today)
            else target in floor..today
        Box(Modifier.size(48.dp).testTag("activity-"+(if(byMonth)"month-" else "day-")+(if(next)"next" else "prev"))
            .semantics { contentDescription=label }.motionClick(available) {
                val date=target.coerceIn(floor,today)
                if(byMonth) end=YearMonth.from(date)
                choose(date)
            },contentAlignment=Alignment.Center) {
            Box(Modifier.size(33.dp).background(s.field,CircleShape),contentAlignment=Alignment.Center) {
                Label(if(next)"›" else "‹",20,true,if(available)s.text else s.muted.copy(.4f))
            }
        }
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(s.card)
        .padding(horizontal=14.dp,vertical=10.dp).testTag("activity-map")) {
        Row(verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Label(s.month(month),18,true)
                Label(totals.count.toString()+if(filtered)s(" hasil filter"," matches") else s(" catatan"," entries"),12,color=s.muted)
            }
            if(selected!=today) {
                val todayLabel=s("Kembali ke hari ini","Return to today")
                Box(Modifier.size(48.dp).testTag("activity-today").semantics { contentDescription=todayLabel;role=Role.Button }
                    .motionClick { end=YearMonth.from(today);choose(today) },contentAlignment=Alignment.Center) {
                    Box(Modifier.size(33.dp).background(s.blue.copy(.13f),CircleShape),contentAlignment=Alignment.Center) {
                        LajurIcon(LajurGlyph.Calendar,s.blue,Modifier.size(18.dp))
                    }
                }
            }
            Arrow(false,true)
            Arrow(true,true)
        }
        Spacer(Modifier.height(14.dp))
        val cellHeight=if(scale>1.3f) 25.dp else 21.dp
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(9.dp),
            verticalAlignment=Alignment.Bottom) {
            for ((i,b) in blocks.withIndex()) {
                Column(Modifier.weight(b.weeks.toFloat())) {
                    val name=s.month(b.month).substringBefore(' ')
                    Label(name,12,true,if(b.month==month)s.text else s.muted)
                    val description=s.month(b.month)+", "+s("jumlah catatan per hari","daily entry count")
                    Canvas(Modifier.padding(top=7.dp).fillMaxWidth().height(cellHeight*7)
                        .testTag("activity-"+b.month).semantics {
                            contentDescription=description
                            if(b.month==month) stateDescription=s.day(selected)+" · "+rows.size+s(" catatan"," entries")
                        }
                        .pointerInput(b,today,floor) {
                            detectTapGestures { point ->
                                val week=(point.x*b.weeks/size.width).toInt()
                                val dow=(point.y*7/size.height).toInt()
                                b.dateAt(week,dow)?.let { if(it in floor..today) select(it) }
                            }
                        }) {
                        val w=size.width/b.weeks
                        val h=size.height/7f
                        val progress=Motion.revealGeometry(reveal.value,i)
                        val side=(minOf(w,h)-3.dp.toPx())*(.86f+.14f*progress)
                        for (x in 0 until b.weeks) for (y in 0..6) {
                            val day=b.dateAt(x,y) ?: continue
                            val count=result.groups[day]?.size ?: 0
                            val center=Offset(w*(x+.5f),h*(y+.5f))
                            val corner=CornerRadius(side*.26f)
                            val edge=center-Offset(side/2f,side/2f)
                            val square=Size(side,side)
                            if(day>today || day<floor) {
                                drawRoundRect(s.muted.copy(.25f),edge,square,corner,style=Stroke(1.dp.toPx()))
                            } else {
                                val level=when(count) { 0 -> .02f; 1 -> .28f; 2 -> .47f; 3 -> .68f; else -> .94f }
                                drawRoundRect(if(day==selected) s.blue else lerp(s.field,s.text,level),edge,square,corner)
                                if(day==selected) {
                                    drawRoundRect(s.text.copy(.82f),edge,square,corner,style=Stroke(1.dp.toPx()))
                                    drawCircle(s.canvas,side*.19f,center)
                                }
                            }
                        }
                    }
                }
            }
            Column {
                val labels=if(s.english) listOf("Mo","Tu","We","Th","Fr","Sa","Su") else listOf("Sen","Sel","Rab","Kam","Jum","Sab","Min")
                labels.forEachIndexed { i,label ->
                    Box(Modifier.height(cellHeight),contentAlignment=Alignment.CenterStart) {
                        Label(if(scale<=1.5f) label else label.take(1),11,i+1==selected.dayOfWeek.value,s.muted)
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(vertical=13.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(5.dp)) {
            Label(s("Catatan per hari","Entries per day"),11,color=s.muted,modifier=Modifier.weight(1f))
            Label("0",11,color=s.muted)
            for (level in listOf(.02f,.28f,.47f,.68f,.94f)) {
                Spacer(Modifier.size(12.dp).background(lerp(s.field,s.text,level),RoundedCornerShape(3.dp)))
            }
            Label("4+",11,color=s.muted)
        }
        Hairline()
        @Composable fun Total(incoming:Boolean,modifier:Modifier) {
            Column(modifier) {
                Label(if(incoming)s("Masuk","Income") else s("Keluar","Spending"),12,color=s.muted)
                FittedRollingMoney(if(incoming)totals.income else totals.expense,16,if(incoming)s.green else s.text)
            }
        }
        if(scale>1.4f) Column(Modifier.padding(top=12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
            Total(false,Modifier.fillMaxWidth())
            Total(true,Modifier.fillMaxWidth())
        } else Row(Modifier.padding(vertical=10.dp),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Total(false,Modifier.weight(1f))
            Spacer(Modifier.width(1.dp).height(37.dp).background(s.text.copy(.11f)))
            Total(true,Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth().padding(vertical=12.dp),verticalAlignment=Alignment.CenterVertically) {
        Column(Modifier.weight(1f).testTag("activity-selected").semantics { liveRegion=LiveRegionMode.Polite }) {
            Label(s.day(selected)+" "+selected.year,16,true)
            Label(rows.size.toString()+s(" catatan"," entries")+" · "+s.money(result.netOn(selected),true),12,color=s.muted)
        }
        Arrow(false,false)
        Arrow(true,false)
    }
    if (rows.isEmpty()) Label(s("Tidak ada catatan pada tanggal ini.","No entries on this date."),14,color=s.muted)
    else Action(s("Buka di Jurnal","Open in journal"),Modifier.fillMaxWidth().testTag("activity-open"),onClick=openList)
}
