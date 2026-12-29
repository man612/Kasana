package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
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

@Composable
internal fun slipPaper():Color = if(LocalSheetContent.current) style.sheetCard else style.card

// A shared heading, with the contribution calculated by the owning ledger.
@Composable
internal fun JournalDayHeading(date: java.time.LocalDate, today: java.time.LocalDate,
    net: java.math.BigInteger?, count: Int, transfersOnly: Boolean, modifier: Modifier = Modifier,
    slip:Boolean=false, binding:Modifier?=null, landing:SlipLanding?=null, scheduled:Boolean=false): Unit = LajurSlot(UiPart.Day) {
    val s = style
    val positive = !s.masked && net!=null && net.signum()>0
    val amount = if(net==null) "" else (if (positive) "+" else "") + s.grossMoney(net)
    val relative = when (date) {
        today -> s("Hari ini", "Today")
        today.minusDays(1) -> s("Kemarin", "Yesterday")
        else -> null
    }
    val shortDate = s.day(date)
    val fullDate = shortDate + " " + date.year
    if(slip) {
        val calendarSize=40.dp*LocalDensity.current.fontScale.coerceAtLeast(1f)
        val weekday=relative ?: date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL,
            if(s.english) Locale.ENGLISH else Locale.forLanguageTag("id-ID")).replaceFirstChar { it.uppercase() }
        val overdue=scheduled && date<today
        val day=if(overdue)weekday+s(" · Tertunda"," · Overdue") else weekday
        val month=shortDate.substringAfter(' ').uppercase(Locale.ROOT)
        val accent=if(overdue)s.symbolGold else if(date==today)s.blue else s.muted
        Column(modifier.fillMaxWidth().padding(top=if(binding!=null) 13.dp else 9.dp)
            .then(binding ?: Modifier)
            .then(if(landing==null) Modifier else Modifier.unroll(landing,date.toString()))
            .background(slipPaper(),RoundedCornerShape(topStart=16.dp,topEnd=16.dp))
            .testTag("journal-day-"+date).clearAndSetSemantics {
                heading()
                contentDescription=day+", "+fullDate+when {
                    transfersOnly -> s(", transfer",", transfers")
                    net==null -> ""
                    else -> s(", arus bersih ",", net flow ")+amount
                }
            }) {
            ValuePair(if(count>1 && !transfersOnly)amount else "",
                Modifier.fillMaxWidth().padding(start=12.dp,end=14.dp,top=10.dp,bottom=3.dp),
                if(positive)s.green else s.muted,12) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                    Column(Modifier.size(calendarSize).testTag("journal-calendar-"+date)
                        .background(s.field,RoundedCornerShape(9.dp))) {
                        Box(Modifier.fillMaxWidth().weight(.42f)
                            .background(accent.copy(.16f),RoundedCornerShape(topStart=9.dp,topEnd=9.dp)),
                            contentAlignment=Alignment.Center) { Label(month,11,true,accent,lines=1) }
                        Box(Modifier.fillMaxWidth().weight(.58f),contentAlignment=Alignment.Center) {
                            Label(date.dayOfMonth.toString(),16,true,s.text,lines=1)
                        }
                    }
                    Column(Modifier.weight(1f)) {
                        Label(day,14,true,if(overdue || date==today)accent else s.text)
                        if(date.year!=today.year) Label(date.year.toString(),12,color=s.muted)
                    }
                }
            }
            SlipSeam()
        }
        return@LajurSlot
    }
    ValuePair(if (count > 1 && !transfersOnly) amount else "", modifier
        .padding(horizontal = LajurSpacing.space(3)).padding(top = 16.dp, bottom = 7.dp)
        .testTag("journal-day-" + date).clearAndSetSemantics {
            heading()
            contentDescription = fullDate + if (transfersOnly) s(", transfer", ", transfers")
                else s(", arus bersih ", ", net flow ") + amount
        }, if (positive) s.green else s.muted, 12) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))) {
            val caption=if(date.year==today.year) shortDate else fullDate
            Label(if(relative != null) relative+" · "+caption else caption,
                13,true,if(date==today)s.blue else s.muted,modifier=Modifier.componentEntrance(0))
        }
    }
}

@Composable
internal fun EntryLine(e: Entry, model: LabModel, origin: Panel? = null, refunds: RefundIndex? = null, contribution: Long? = null, showDate:Boolean=false, slip:Boolean=false,
    pickIndex:Int?=null, picked:Boolean=false, enabled:Boolean=true, onPick:()->Unit={}): Unit = LajurSlot(UiPart.Transaction) {
    val s = style
    BookJournalRow(JournalItem(e.note.ifBlank { e.category.name }, e.signed, e.isCashFlow),
        tag = if(pickIndex==null) "journal-record-"+e.id else "batch-row-$pickIndex",
        mark = {
            if(pickIndex==null) Entity(e.category) else Row(
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
                SelectionGlyph(picked,Modifier.size(32.dp).testTag("batch-check-$pickIndex"),multiple=true)
                Box(Modifier.testTag("batch-category-$pickIndex")) { Entity(e.category,32.dp) }
            }
        }, printed=slip, selected=if(pickIndex!=null)picked else null, enabled=enabled,
        open = {
            if(pickIndex!=null) onPick()
            else model.update { copy(panel = Panel.Receipt, receipt = e, receiptOrigin = origin) }
        }) {
            if(e.outsideWallet)Label(s("Transfer luar buku","Outside-wallet transfer"),12,color=s.muted)
            if(slip) {
                val time=if(showDate)s.day(e.date) else e.time.format(rowTime)
                val account=e.account
                val brand=remember(account){ account.institution() }
                val nickname=remember(account,brand) {
                    val prefix=brand?.title+" - "
                    if(brand!=null && account.name.startsWith(prefix,true))
                        account.name.drop(prefix.length).takeIf { it.isNotBlank() } else null
                }
                val separateTime=pickIndex!=null && LocalDensity.current.fontScale>1.2f
                if(separateTime) Label(time,12,color=s.muted,modifier=Modifier.clearAndSetSemantics {})
                Row(Modifier.clearAndSetSemantics { contentDescription=time+", "+e.account.name },
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                    if(!separateTime) Label(time,12,color=s.muted)
                    // Nicknames affect only the caption, never the chosen issuer, cash or initials.
                    AccountMark(account,18.dp,captioned=true)
                    Label(nickname ?: account.name,12,color=s.muted,lines=if(LocalDensity.current.fontScale>1.2f)2 else 1)
                }
            } else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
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

// Bounded pages and the dashboard widget share the same receipt cut.
// A page can split a day, so never derive a subtotal from the visible slice.
@Composable
internal fun ReceiptStack(entries:List<Entry>, today:java.time.LocalDate,
    scheduled:Boolean=false, picking:Boolean=false, line:@Composable (Int,Entry)->Unit) {
    ReceiptPages(entries,{it.id},{it.date},picking=picking,heading={date,link ->
        JournalDayHeading(date,today,null,0,false,slip=true,binding=link,scheduled=scheduled)
    },line=line)
}

// A widget is one short receipt. Each line carries its own date.
@Composable
internal fun <T> RecentReceipt(entries:List<T>,id:(T)->String,line:@Composable (T)->Unit) {
    if(entries.isEmpty()) return
    Column(Modifier.fillMaxWidth().testTag("recent-receipt")) {
        Column(Modifier.fillMaxWidth().background(slipPaper(),RoundedCornerShape(topStart=16.dp,topEnd=16.dp))
            .padding(top=5.dp,start=12.dp,end=12.dp)) {
            entries.forEachIndexed { index,row ->
                key(id(row)) {
                    CompositionLocalProvider(LocalBeat provides index.coerceAtMost(5)*2) { line(row) }
                    if(index<entries.lastIndex) Box(Modifier.padding(start=LajurSpacing.transactionIndent)) { Hairline() }
                }
            }
        }
        SlipFoot()
    }
}

// Keep the input order, original identity and click handler in the owning book.
@Composable
internal fun <T> ReceiptPages(entries:List<T>, id:(T)->String, date:(T)->java.time.LocalDate,
    picking:Boolean=false, heading:@Composable (java.time.LocalDate,Modifier?)->Unit, line:@Composable (Int,T)->Unit) {
    val s=style
    val paper=slipPaper()
    Column(Modifier.fillMaxWidth()) {
        entries.forEachIndexed { index,entry ->
            key(id(entry)) {
                val day=date(entry)
                val first=index==0 || date(entries[index-1])!=day
                val last=index==entries.lastIndex || date(entries[index+1])!=day
                if(first) heading(day,if(index==0)null else Modifier.slipTwine(s))
                Column(Modifier.fillMaxWidth().background(paper).padding(horizontal=if(picking)6.dp else 12.dp)) {
                    CompositionLocalProvider(LocalBeat provides (index*2).coerceAtMost(10)) { line(index,entry) }
                    if(!last) Box(Modifier.padding(start=if(picking)84.dp else LajurSpacing.transactionIndent)) { Hairline() }
                }
                if(last) SlipFoot()
            }
        }
    }
}

// Two short loops join consecutive daily slips. Paint the entire bridge in
// the heading so recycling the previous row never changes its measured size.
internal fun Modifier.slipTwine(s:Style,above:SlipLanding?=null,here:SlipLanding?=null)=drawWithCache {
    val ring=Stroke(1.dp.toPx())
    val pin=3.5.dp.toPx()
    val edge=26.dp.toPx()
    val bend=3.dp.toPx()
    val end=6.dp.toPx()
    val cord=Path()
    val twist=Stroke(2.5.dp.toPx(),cap=StrokeCap.Round)
    onDrawWithContent {
        drawContent()
        val length=here?.cord() ?: 1f
        if(length<=0f) return@onDrawWithContent
        // The upper knot travels with the preceding slip during stagger.
        val delta=if(above==null || here==null) Offset.Zero else
            above.offset(density)-here.offset(density)
        val top=delta.y-20.dp.toPx()
        val slack=bend*(1f+delta.y/(14.dp.toPx())).coerceIn(.22f,1.65f)
        cord.rewind()
        repeat(2) { side ->
            val x=if(side==0)edge else size.width-edge
            val start=x+delta.x
            val a=Offset(start,top)
            val b=Offset(start+(x-start)*length,top+(end-top)*length)
            drawCircle(s.canvas,pin,a)
            drawCircle(s.muted.copy(.45f),pin,a,style=ring)
            val knot=Motion.smooth((length-.78f)/.22f)
            if(knot>0f) {
                drawCircle(s.canvas,pin*knot,b)
                drawCircle(s.muted.copy(.45f),pin*knot,b,style=ring)
            }
            cord.moveTo(start,top)
            cord.cubicTo(start-slack*length,top+end*length,b.x+slack*length,b.y-end*length,b.x,b.y)
        }
        drawPath(cord,s.muted.copy(.80f),style=twist)
        drawPath(cord,s.text.copy(.42f),style=ring)
    }
}

// Keep the page entrance separate from forward scrolling. The latter
// extends both cords before uncovering any of the printed surface.
internal class SlipLanding(private val page:State<Float>,private val index:Int,
    private val key:String,private val arrivals:ReceiptArrivals?) {
    private val lead=if(index==0)0f else .26f
    fun cord()=if(lead==0f)1f else Motion.smooth((arrivals?.phase(key) ?: 1f)/lead)
    fun bottom(item:String,density:Float):Float {
        val p=arrivals?.phase(key) ?: return Float.POSITIVE_INFINITY
        if(p>=1f) return Float.POSITIVE_INFINITY
        if(p<=lead) return 0f
        val t=(p-lead)/(1f-lead)
        return arrivals.cut(key,item,(if(index==0)9f else 13f)*density,density,t)
    }
    fun offset(density:Float):Offset {
        val side=if(index%2==0) -1f else 1f
        if(page.value>=1f) return Offset.Zero
        val beat=(index+1).coerceAtMost(Motion.MaximumStagger)
        val factor=(1f-Motion.revealGeometry(page.value,beat))*density
        return Offset(side*5f*factor,-(24+beat*6)*factor)
    }
}

// Draw-only reveal. All parts of a date share one moving edge, including
// the serrated foot. Text, icons and amounts retain their final geometry.
internal fun Modifier.unroll(landing:SlipLanding,key:String)=drawWithContent {
    val end=landing.bottom(key,density)
    if(end>=size.height) drawContent()
    else if(end>0f) clipRect(bottom=end) { this@drawWithContent.drawContent() }
}

// The sawtooth is a continuation of the final lazy row, not a second card.
@Composable internal fun SlipFoot(): Unit = LajurSlot(UiPart.Row) {
    val paper=slipPaper()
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
internal fun Modifier.landSlip(landing:SlipLanding)=layout { child, constraints ->
    val part=child.measure(constraints)
    // Translate the whole piece at placement. A separate translucent layer
    // per row clips its upper edge and the two cords on software renderers.
    layout(part.width,part.height) {
        val offset=landing.offset(density)
        part.placeRelative(offset.x.toInt(),offset.y.toInt())
    }
}
