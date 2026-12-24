package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.layout.layout
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.format.DateTimeFormatter
import java.util.Locale

private val rowTime = DateTimeFormatter.ofPattern("HH:mm", Locale.ROOT)

// A shared heading, with the contribution calculated by the owning ledger.
@Composable
internal fun JournalDayHeading(date: java.time.LocalDate, today: java.time.LocalDate,
    net: java.math.BigInteger, count: Int, transfersOnly: Boolean, modifier: Modifier = Modifier, slip:Boolean=false, binding:Modifier?=null) {
    val s = style
    val amount = (if (!s.masked && net.signum() > 0) "+" else "") + s.grossMoney(net)
    val relative = when (date) {
        today -> s("Hari ini", "Today")
        today.minusDays(1) -> s("Kemarin", "Yesterday")
        else -> null
    }
    val shortDate = s.day(date)
    val fullDate = shortDate + " " + date.year
    if(slip) {
        val large=LocalDensity.current.fontScale>1.25f
        val day=relative ?: date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL,
            if(s.english) Locale.ENGLISH else Locale.forLanguageTag("id-ID")).replaceFirstChar { it.uppercase() }
        val month=shortDate.substringAfter(' ').uppercase(Locale.ROOT)
        val accent=if(date==today)s.blue else s.muted
        Column(modifier.fillMaxWidth().padding(top=if(binding!=null) 13.dp else 9.dp)
            .background(s.card,RoundedCornerShape(topStart=16.dp,topEnd=16.dp))
            .then(binding ?: Modifier)
            .testTag("journal-day-"+date).clearAndSetSemantics {
                heading()
                contentDescription=day+", "+fullDate+if(transfersOnly)s(", transfer",", transfers")
                    else s(", arus bersih ",", net flow ")+amount
            }) {
            ValuePair(if(count>1 && !transfersOnly)amount else "",
                Modifier.fillMaxWidth().padding(start=12.dp,end=14.dp,top=10.dp,bottom=3.dp),
                if(!s.masked && net.signum()>0)s.green else s.muted,12) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    Column(Modifier.background(s.field,RoundedCornerShape(9.dp)).widthIn(min=39.dp),
                        horizontalAlignment=Alignment.CenterHorizontally) {
                        Box(Modifier.background(accent.copy(.16f),RoundedCornerShape(topStart=9.dp,topEnd=9.dp))
                            .widthIn(min=if(large)54.dp else 39.dp).padding(horizontal=3.dp),
                            contentAlignment=Alignment.Center) { Label(month,11,true,accent) }
                        Label(date.dayOfMonth.toString(),16,true,s.text)
                    }
                    Column(Modifier.weight(1f)) {
                        Label(day,14,true,if(date==today)s.blue else s.text)
                        if(date.year!=today.year) Label(date.year.toString(),12,color=s.muted)
                    }
                }
            }
            SlipSeam()
        }
        return
    }
    ValuePair(if (count > 1 && !transfersOnly) amount else "", modifier
        .padding(horizontal = 3.dp).padding(top = 16.dp, bottom = 7.dp)
        .testTag("journal-day-" + date).clearAndSetSemantics {
            heading()
            contentDescription = fullDate + if (transfersOnly) s(", transfer", ", transfers")
                else s(", arus bersih ", ", net flow ") + amount
        }, if (!s.masked && net.signum() > 0) s.green else s.muted, 12) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
            val caption=if(date.year==today.year) shortDate else fullDate
            Label(if(relative != null) relative+" · "+caption else caption,
                13,true,if(date==today)s.blue else s.muted,modifier=Modifier.componentEntrance(0))
        }
    }
}

@Composable
internal fun EntryLine(e: Entry, model: LabModel, origin: Panel? = null, refunds: RefundIndex? = null, contribution: Long? = null, showDate:Boolean=false, slip:Boolean=false) {
    val s = style
    BookJournalRow(JournalItem(e.note.ifBlank { e.category.name }, e.signed, e.isCashFlow),
        tag = "journal-record-" + e.id, mark = { Entity(e.category) }, printed=slip,
        open = { model.update { copy(panel = Panel.Receipt, receipt = e, receiptOrigin = origin) } }) {
            if(e.outsideWallet)Label(s("Transfer luar buku","Outside-wallet transfer"),12,color=s.muted)
            if(slip) {
                val time=e.time.format(rowTime)
                val account=e.account
                val brand=remember(account){ account.institution() }
                val nickname=remember(account,brand) {
                    val prefix=brand?.title+" - "
                    if(brand!=null && account.name.startsWith(prefix,true))
                        account.name.drop(prefix.length).takeIf { it.isNotBlank() } else null
                }
                Row(Modifier.clearAndSetSemantics { contentDescription=time+", "+e.account.name },
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Label(time,12,color=s.muted)
                    if(brand!=null && nickname!=null) CompactMark(brand,17.dp,account.name)
                    else {
                        val ink=remember(account.color,s.dark){ categoryInk(pigment(account.color),s.dark) }
                        Box(Modifier.size(5.dp).background(ink,androidx.compose.foundation.shape.CircleShape))
                    }
                    Label(nickname ?: account.name,12,color=s.muted,lines=if(LocalDensity.current.fontScale>1.2f)2 else 1)
                }
            } else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                val caption = (if(showDate) s.day(e.date) else e.time.format(rowTime)) + "  ·  " + e.account.name
                Label(caption, 12, color = s.muted, lines=2)
            }
            if (contribution!=null) Label(s("Porsi ","Share ")+s.money(contribution,true),12,color=s.muted)
            else if (refunds != null && refunds.linked(e.id)) {
                val net = refunds.net(e).signed
                Label(if (net == e.signed) s("Pengembalian ditangguhkan","Refund paused")
                    else s("Bersih ","Net ")+s.money(net,true), 12, color=s.muted,
                    modifier=Modifier.testTag("journal-net-"+e.id))
            }
    }
}

// Two short loops join consecutive daily slips. Paint the entire bridge in
// the heading so recycling the previous row never changes its measured size.
internal fun Modifier.slipTwine(s:Style,above:State<Float>,here:State<Float>,index:Int)=drawWithCache {
    val ring=Stroke(1.dp.toPx())
    val pin=3.5.dp.toPx()
    val edge=26.dp.toPx()
    val bend=3.dp.toPx()
    val end=6.dp.toPx()
    val cord=Path()
    val twist=Stroke(2.5.dp.toPx(),cap=StrokeCap.Round)
    onDrawBehind {
        // The upper knot travels with the preceding slip during stagger.
        val delta=slipOffset(above.value,index-1,density)-slipOffset(here.value,index,density)
        val top=delta.y-20.dp.toPx()
        cord.rewind()
        repeat(2) { side ->
            val x=if(side==0)edge else size.width-edge
            val start=x+delta.x
            val a=Offset(start,top)
            val b=Offset(x,end)
            drawCircle(s.canvas,pin,a)
            drawCircle(s.canvas,pin,b)
            drawCircle(s.muted.copy(.45f),pin,a,style=ring)
            drawCircle(s.muted.copy(.45f),pin,b,style=ring)
            cord.moveTo(start,top)
            cord.cubicTo(start-bend,top+end,x+bend,0f,x,end)
        }
        drawPath(cord,s.muted.copy(.80f),style=twist)
        drawPath(cord,s.text.copy(.42f),style=ring)
    }
}

private fun slipOffset(progress:Float,index:Int,density:Float):Offset {
    if(progress>=1f) return Offset.Zero
    val beat=(index+1).coerceAtMost(Motion.MaximumStagger)
    val factor=(1f-Motion.revealGeometry(progress,beat))*density
    return Offset((if(index%2==0)-5 else 5)*factor,-(24+beat*6)*factor)
}

// The sawtooth is a continuation of the final lazy row, not a second card.
@Composable internal fun SlipFoot() {
    val paper=style.card
    Spacer(Modifier.fillMaxWidth().height(12.dp).drawWithCache {
        val teeth=(size.width/9.dp.toPx()).toInt().coerceAtLeast(1)
        val path=Path().apply {
            lineTo(size.width,0f)
            lineTo(size.width,size.height-3.dp.toPx())
            for(i in teeth downTo 1) {
                lineTo(size.width*(i-.5f)/teeth,size.height)
                lineTo(size.width*(i-1)/teeth,size.height-3.dp.toPx())
            }
            close()
        }
        onDrawBehind { drawPath(path,paper) }
    })
}

// Date, rows and foot share the same translation. Never start a per-row
// animation when lazy content is composed during ordinary scrolling.
internal fun Modifier.landSlip(progress:State<Float>,index:Int)=layout { child, constraints ->
    val part=child.measure(constraints)
    // Translate the whole piece at placement. A separate translucent layer
    // per row clips its upper edge and the two cords on software renderers.
    layout(part.width,part.height) {
        val offset=slipOffset(progress.value,index,density)
        part.placeRelative(offset.x.toInt(),offset.y.toInt())
    }
}
