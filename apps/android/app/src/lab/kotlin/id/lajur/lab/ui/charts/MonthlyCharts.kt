package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

// Keep the journal scope identical to the grouping used for the visible amount.
@Composable
internal fun SpendingReport(book:Ledger,month:MonthView,model:LabModel) {
    val s=style
    val total=month.expense
    val days=month.points.size.coerceAtLeast(1)
    val fmt=remember(s.english) {
        java.text.NumberFormat.getPercentInstance(if(s.english) java.util.Locale.US
            else java.util.Locale.forLanguageTag("id-ID")).apply { maximumFractionDigits=1 }
    }
    fun share(amount:Long)=if(s.masked || total<=0L)null else fmt.format(amount.toDouble()/total)
    fun journal(filter:JournalFilter) {
        model.update {
            if(ledger!==book || panel!=Panel.Report || report!=ReportKind.Spending) this
            else openJournal(filter.copy(kind=Kind.Expense,cashOnly=true))
        }
    }
    val largest=month.spending.firstOrNull()
    Card {
        Label(s("Pengeluaran bersih","Net spending")+" · "+s.day(month.points.first().date)+" – "+s.day(month.points.last().date),14,true,s.muted)
        FittedRollingMoney(total,29)
        if(total>0L) {
            ValuePair(s.money(total/days),Modifier.fillMaxWidth(),size=15) {
                Label(s("Rata-rata per hari","Daily average"),13,color=s.muted)
            }
        }
    }
    val earlier=remember(book,month.month){book.months.any{it.month==month.month.minusMonths(1)}}
    var page by rememberReading("SpendingReport.page",month.month){mutableStateOf(0)}
    val tabs=listOf(s("Kategori","Categories"),s("Pekan","Weekly"),s("Bandingkan","Compare"))
    ChoiceSegments(tabs,page,tag={listOf("spending-categories","spending-weeks","spending-compare")[it]},
        enabled={it!=2 || earlier}){page=it}
    if(page==2){
        val data=remember(book,month){book.compareSpending(month)} ?:return
        val days=data.now.days
        val delta=data.rows.sumOf{it.delta}
        Card {
            ValuePair(s.money(delta,true),size=17){
                Label(s("Selisih pengeluaran","Spending change"),15,true)
            }
            Label(s("Tanggal 1–","Days 1–")+days+s(" di kedua bulan, setelah pengembalian."," in both months, net of refunds."),13,color=s.muted)
            ValuePair(s.money(data.rows.sumOf{it.current})){Label(s.month(month.month),14,true)}
            ValuePair(s.money(data.rows.sumOf{it.previous})){Label(s.month(month.month.minusMonths(1)),14,color=s.muted)}
        }
        if(data.rows.isEmpty())Label(s("Tidak ada pengeluaran di kedua periode.","No spending in either period."),14,color=s.muted)
        else Label(s("Pilih kategori untuk memeriksa kedua bulan.","Choose a category to inspect both months."),13,color=s.muted)
        var open by rememberReading("SpendingReport.open",month.month){mutableStateOf<String?>(null)}
        androidx.activity.compose.BackHandler(open!=null){open=null}
        if(data.rows.isNotEmpty())CatalogGroup{
            data.rows.forEachIndexed{i,row->
                val selected=open==row.category.id
                if(i>0)SheetRule()
                val direction=when{
                    s.masked->null
                    row.delta>0->s("Naik","Up")
                    row.delta<0->s("Turun","Down")
                    else->s("Tetap","Unchanged")
                }
                CatalogRow(row.category.name,direction,row.delta,mode=RowMode.Disclosure(selected),
                    modifier=Modifier.testTag("spending-change-$i"),open={open=if(selected)null else row.category.id})
                if(selected)Column(Modifier.padding(start=12.dp)){
                    for(now in listOf(true,false)){
                        val span=if(now)data.now else data.before
                        val value=if(now)row.current else row.previous
                        CatalogRow(s.month(java.time.YearMonth.from(span.from)),s.day(span.from)+" – "+s.day(span.through),
                            value,modifier=Modifier.testTag(if(now)"spending-now" else "spending-before"),
                            open=if(value==0L)null else ({journal(data.criteria(row.category,now))}))
                    }
                }
            }
        }
        return
    }
    if(largest==null || total<=0L){
        EmptyPanel(LajurGlyph.Chart,s("Belum ada pengeluaran","No expenses yet"),
            s("Coba pilih bulan lain atau periksa perbandingan.","Choose another month or check the comparison."))
        return
    }
    @Composable fun Part(title:String,amount:Long,ink:Color,tag:String,click:()->Unit){
        Column(Modifier.fillMaxWidth()){
            CatalogRow(title,share(amount),amount,tint=ink,modifier=Modifier.testTag(tag),
                open=if(amount>0L)click else null)
            if(!s.masked) Box(Modifier.padding(horizontal=LajurSpacing.inset).padding(bottom=10.dp)
                .fillMaxWidth().height(5.dp).clip(CircleShape).background(s.field)){
                val fraction=(amount.toDouble()/total).toFloat().coerceIn(0f,1f)
                Box(Modifier.fillMaxWidth(fraction).fillMaxHeight().background(ink))
            }
        }
    }
    if(page==0){
        if(!s.masked) Card {
            @Composable fun Focus(m:Modifier){
                Column(m,verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)){
                    Label(s("Kategori terbesar","Largest category"),13,color=s.muted)
                    Label(largest.first.name,16,true)
                    FittedRollingMoney(largest.second,18)
                }
            }
            if(LocalDensity.current.fontScale>1.18f){
                Focus(Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth(),contentAlignment=Alignment.Center){
                    SpendingDonut(month,Modifier.size(138.dp),share(largest.second).orEmpty())
                }
            }else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.content)){
                SpendingDonut(month,Modifier.size(118.dp),share(largest.second).orEmpty())
                Focus(Modifier.weight(1f))
            }
        }
        Label(s("Rincian kategori","Category breakdown")+" · "+month.spending.size,14,true)
        CatalogGroup {
            month.spending.forEachIndexed { i,(category,amount) ->
                if(i>0)SheetRule()
                Part(category.name,amount,pigment(category.color),"spending-category-$i"){
                    journal(JournalFilter(categoryId=category.id,monthOnly=true))
                }
            }
        }
    }else{
        val weeks=remember(book,month){book.flowIntervals(month,7)}
        Label(s("Bagian dari total bulan ini","Share of monthly total"),14,true)
        CatalogGroup {
            weeks.forEachIndexed { i,week ->
                if(i>0)SheetRule()
                val title=if(week.from==week.through)s.day(week.from) else s.day(week.from)+" – "+s.day(week.through)
                Part(title,week.expense,s.blue,"spending-week-$i"){journal(week.criteria)}
            }
        }
    }
}

@Composable
private fun SpendingDonut(month: MonthView, modifier: Modifier, largestShare:String) {
    val progress = rememberReveal(month.month, Motion.SpendingChartDuration)
    val s = style
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(LajurSpacing.caption)) {
            val stroke = 11.dp.toPx()
            val diameter = size.minDimension - stroke
            val top = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            val arc = Size(diameter, diameter)
            drawArc(s.field, 0f, 360f, false, top, arc, style = Stroke(stroke))
            var start = -90f
            month.spending.forEach { (category, amount) ->
                val sweep = (amount.toDouble() / month.expense.coerceAtLeast(1) * 360).toFloat()
                val gap = if(month.spending.size==1)0f else minOf(4f, sweep * .26f)
                drawArc(pigment(category.color), start + gap / 2f, (sweep - gap).coerceAtLeast(0f) *
                    Motion.smooth(progress.value), false, top, arc,
                    style = Stroke(stroke, cap = StrokeCap.Butt))
                start += sweep
            }
        }
        Label(largestShare,16,true,align=TextAlign.Center)
    }
}

// Read from the larger amount to its two components. In deficit months the
// base is spending, so uncovered spending never masquerades as new income.
@Composable
private fun FlowSplit(month:MonthView) {
    val s=style
    val deficit=month.expense>month.income
    val total=maxOf(month.income,month.expense)
    val covered=minOf(month.income,month.expense)
    if(total==0L) {
        Label(s("Belum ada arus kas bulan ini","No cash flow this month"),14,color=s.muted)
        return
    }
    val share=covered.toDouble()/total
    val primary=if(deficit)s.green else s.red
    val rest=if(deficit)s.red else s.green
    val source=if(deficit)s("Pengeluaran","Expenses") else s("Pemasukan","Income")
    val used=if(deficit)s("Terbayar dari pemasukan","Covered by income") else s("Terpakai","Spent")
    val left=if(deficit)s("Defisit","Shortfall") else s("Tersisa","Remaining")
    val format=remember(s.english) {
        java.text.NumberFormat.getPercentInstance(if(s.english) java.util.Locale.US else java.util.Locale.forLanguageTag("id-ID"))
            .apply { maximumFractionDigits=1 }
    }
    fun percent(amount:Long):String {
        val ratio=amount.toDouble()/total
        return when {
            amount==0L || amount==total -> format.format(ratio)
            ratio<.001 -> if(s.english)"<0.1%" else "<0,1%"
            ratio>.999 -> if(s.english)">99.9%" else ">99,9%"
            else -> format.format(ratio)
        }
    }
    val a=percent(covered)
    val b=percent(total-covered)
    val reveal=rememberReveal(month.month,Motion.ChartDuration)
    Column(Modifier.fillMaxWidth().clearAndSetSemantics { contentDescription="$source. $used $a. $left $b" },
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
        Label(source,13,true,s.muted)
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
            Spacer(Modifier.weight(1.6f).height(112.dp).drawWithCache {
                val w=size.width
                val rail=5.dp.toPx()
                val h=size.height
                val band=h*.56f
                val part=(band*share).toFloat()
                val origin=(h-band)/2
                // Both ribbons preserve thickness from end to end.
                fun ribbon(y:Float,end:Float,thickness:Float)=Path().apply {
                    moveTo(rail,y)
                    cubicTo(w*.46f,y,w*.54f,end,w-rail,end)
                    lineTo(w-rail,end+thickness)
                    cubicTo(w*.54f,end+thickness,w*.46f,y+thickness,rail,y+thickness)
                    close()
                }
                val top=ribbon(origin,0f,part)
                val bottom=ribbon(origin+part,h-band+part,band-part)
                val topInk=Brush.horizontalGradient(listOf(primary.copy(.22f),primary.copy(.73f)))
                val bottomInk=Brush.horizontalGradient(listOf(rest.copy(.22f),rest.copy(.73f)))
                val radius=CornerRadius(2.dp.toPx())
                onDrawBehind {
                    clipRect(right=w*Motion.smooth(reveal.value)) {
                        drawPath(top,topInk)
                        drawPath(bottom,bottomInk)
                        drawRoundRect(s.text,Offset(0f,origin),Size(rail,band),radius)
                        if(part>0f) drawRoundRect(primary,Offset(w-rail,0f),Size(rail,part),radius)
                        if(part<band) drawRoundRect(rest,Offset(w-rail,h-band+part),Size(rail,band-part),radius)
                    }
                }
            })
            Column(Modifier.weight(1f).heightIn(min=112.dp),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.item,Alignment.CenterVertically)) {
                Column {
                    Label(used,12,color=s.muted)
                    Label(a,20,true,primary)
                }
                Column {
                    Label(left,12,color=s.muted)
                    Label(b,20,true,rest)
                }
            }
        }
    }
}

internal enum class FlowView { Summary, Bars, Distribution }

@Composable
internal fun CashFlow(month: MonthView, ledger: Ledger, model: LabModel, view:FlowView=FlowView.Summary): Unit = LajurSlot(UiPart.Flow) {
    val s=style
    val net=Math.subtractExact(month.income,month.expense)
    Column(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=8.dp),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        Row(Modifier.fillMaxWidth().testTag("analysis-net")
            .motionClick { model.update { copy(panel=Panel.Report,report=ReportKind.CashFlow) } },
            verticalAlignment=Alignment.CenterVertically) {
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                    LajurIcon(LajurGlyph.Activity,s.blue,Modifier.size(19.dp))
                    Label(s("Arus kas bersih","Net cash flow"),15,true,s.muted,Modifier.weight(1f))
                    if (LocalDensity.current.fontScale <= 1.15f)
                        Label(s("Rincian", "Details"), 12, true, s.blue)
                    ChoiceChevron()
                }
                FittedRollingMoney(net,34,if(!s.masked && net<0)s.red else s.text,signed=true)

            }

        }
        val base=maxOf(month.income,month.expense)
        if(base>0 && !s.masked && view!=FlowView.Distribution){
            val share=(kotlin.math.abs(net).toDouble()/base).coerceIn(0.0,1.0)
            val ink=if(net<0)s.red else s.green
            val percent=spendingShare(kotlin.math.abs(net),base)
            val description=when{
                net==0L -> s("Pemasukan dan pengeluaran seimbang","Income matched spending")
                net<0 -> s("$percent pengeluaran belum tertutup pemasukan","$percent of expenses exceeded income")
                else -> s("$percent pemasukan tersisa","$percent of income left")
            }
            RatioRail(listOf((1.0-share) to s.field,share to ink))
            Label(description,13,true,if(net==0L)s.muted else ink)
        }
        @Composable fun Metric(income:Boolean,mod:Modifier) {
            val kind=if(income)Kind.Income else Kind.Expense
            val tone=if(income)s.green else s.red
            Column(mod.heightIn(min=54.dp).background(tone.copy(if(s.dark).095f else .068f),RoundedCornerShape(16.dp))
                .testTag("flow-"+kind.name).motionClick {
                model.update { openJournal(JournalFilter(monthOnly=true,kind=kind,cashOnly=true)) }
            }.padding(horizontal=10.dp,vertical=9.dp),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                    Box(Modifier.size(7.dp).background(tone,CircleShape))
                    Label(if(income)s("Pemasukan","Income") else s("Pengeluaran","Expenses"),13,
                        color=s.muted,modifier=Modifier.weight(1f))
                    ChoiceChevron()
                }
                FittedRollingMoney(if(income)month.income else month.expense,17,tone,minSize=12)
            }
        }
        if(LocalDensity.current.fontScale>1.15f || maxOf(month.income,month.expense)>999999999L) {
            Metric(true,Modifier.fillMaxWidth())
            Metric(false,Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            Metric(true,Modifier.weight(1f).fillMaxHeight())
            Metric(false,Modifier.weight(1f).fillMaxHeight())
        }
        ChoiceSegments(listOf(s("Tren","Trend"),s("Batang","Bars"),s("Aliran","Flow")),view.ordinal,
            {"analysis-view-"+FlowView.entries[it].name},role=Role.Tab){i->
            if(i!=view.ordinal)model.update{
                if(tab==Tab.Analysis && panel==null && this.ledger===ledger)
                    copy(general=general.copy(analysisView=FlowView.entries[i])) else this
            }
        }
        if(s.masked)Label(s("Tampilkan nominal untuk melihat grafik.","Reveal amounts to see the chart."),13,color=s.muted)
        else if(view==FlowView.Distribution) FlowSplit(month)
        else {
            MonthlyBars(ledger,month,model,showTrend=view==FlowView.Summary,columns=view==FlowView.Bars)
            Label(if(base==0L)s("Belum ada arus kas bulan ini. Pilih bulan lain.","No cash flow this month. Choose another month.")
                else s("Ketuk bulan untuk melihat angkanya.","Tap a month to see its totals."),12,color=s.muted)
        }
    }
}

@Composable
private fun FlowRail(name: String, amount: Long, cap: Long, tint: Color) {
    val s = style
    Row(Modifier.fillMaxWidth().padding(top = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(name, 12, true, modifier = Modifier.weight(1f))
        AmountColumn(s.money(amount))
    }
    Box(Modifier.fillMaxWidth().padding(vertical = LajurSpacing.space(5)).height(6.dp).clip(CircleShape).background(s.field)) {
        val ratio = (amount.toDouble() / cap).toFloat().coerceIn(0f, 1f)
        val reduced = LocalReducedMotion.current
        val fraction = animateFloatAsState(ratio, if (reduced) snap() else Motion.flowSpring(), label = "Cash flow bar")
        Canvas(Modifier.fillMaxSize()) { drawRect(tint, size = Size(size.width * fraction.value.coerceIn(0f, 1f), size.height)) }
    }
}

@Composable
private fun CategoryLine(category: Category, amount: Long, total: Long) {
    val tone = pigment(category.color)
    Row(Modifier.fillMaxWidth().heightIn(min = 51.dp).padding(vertical = LajurSpacing.caption),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.space(7))) {
        Entity(category)
        ValuePair(style.money(amount), Modifier.weight(1f)) {
          Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
            Label(category.name, 13, true)
            if (total > 0) Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(style.field)) {
                Box(Modifier.fillMaxWidth((amount.toDouble() / total).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(tone))
            }
          }
        }
    }
    Hairline()
}

@Composable
private fun AmountColumn(amount: String, ink: Color = style.text) {
    Label(amount, 13, true, ink, align = TextAlign.End)
}

@Composable
internal fun Trend(month: MonthView, modifier: Modifier, selected: Int = month.points.lastIndex,
    showGuide: Boolean = false, tracking: Boolean = false, foil: Boolean = false): Unit = LajurSlot(UiPart.Trend) {
    val points = month.points
    val s = style
    val strokeInk=if (foil) lerp(s.blue,s.text,.18f) else s.blue
    val description = s("Saldo akhir hari · ","Closing balance · ")+s.day(points[selected].date)+" "+points[selected].date.year+" · "+s.money(points[selected].value)
    if(s.masked){
        Spacer(modifier.semantics{contentDescription=description})
        return@LajurSlot
    }
    val reduced = LocalReducedMotion.current
    val chartReveal = rememberReveal(month.month, Motion.ChartDuration)
    val visualSelection = animateFloatAsState(selected.toFloat(),
        if (reduced || tracking) snap() else Motion.trendSpring(), label = "Trend marker")
    Spacer(modifier.semantics { contentDescription = description }.padding(LajurSpacing.compact).drawWithCache {
        val low = points.minOf { it.value }
        val range = points.maxOf { it.value }.toDouble() - low.toDouble()
        val coords = points.mapIndexed { index, point ->
            val x = if(points.size==1)size.width/2 else size.width * index / points.lastIndex
            val y = if (range == 0.0) size.height / 2 else size.height * (1f - ((point.value.toDouble() - low)/range).toFloat())
            Offset(x, y)
        }
        // Ordinates equal the observations; no invented extrema between dates.
        val slopes=FloatArray(coords.size) { i ->
            val left=coords[i].y-coords[(i-1).coerceAtLeast(0)].y
            val right=coords[(i+1).coerceAtMost(coords.lastIndex)].y-coords[i].y
            if(left*right<=0f) 0f else 2f*left*right/(left+right)
        }
        val path = Path().apply {
            moveTo(coords[0].x, coords[0].y)
            // Monotone Hermite tangents preserve each observation and flatten at extrema.
            for (index in 1..coords.lastIndex) {
                val a = coords[index - 1]
                val b = coords[index]
                val dx=(b.x-a.x)/3f
                cubicTo(a.x+dx, a.y+slopes[index-1]/3f, b.x-dx, b.y-slopes[index]/3f, b.x, b.y)
            }
        }
        val line = Stroke((if (foil) 1.85.dp else 2.35.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outer = 4.dp.toPx()
        val inner = 1.6.dp.toPx()
        val area = Path().apply {
            addPath(path)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }
        val wash = Brush.verticalGradient(listOf(strokeInk.copy(if(foil).32f else .28f), strokeInk.copy(.00f)))
        val edge=Brush.horizontalGradient(0f to strokeInk.copy(.24f),.09f to strokeInk,.91f to strokeInk,1f to strokeInk.copy(.55f))
        onDrawBehind {
            if(showGuide) for(i in 0..4){
                val y=size.height*i/4
                drawLine(s.muted.copy(.17f),Offset(0f,y),Offset(size.width,y),1.dp.toPx())
            }
            // Reveal the observed path rather than synthesizing intermediate financial data.
            val visible = Motion.smooth(chartReveal.value)
            clipRect(right = size.width * visible + outer) {
                if (coords.size > 1) drawPath(area, wash)
                if (foil) {
                    drawPath(path,s.canvas.copy(.52f),style=Stroke(3.5.dp.toPx(),cap=StrokeCap.Round))
                }
                drawPath(path, edge, style = line)
                if(showGuide)coords.forEach{drawCircle(strokeInk,1.9.dp.toPx(),it)}
            }
            val v = visualSelection.value.coerceIn(0f, coords.lastIndex.toFloat())
            val index = v.toInt()
            val ratio = v - index
            val a = coords[index]
            val b = coords[(index + 1).coerceAtMost(coords.lastIndex)]
            val t=ratio
            val u=1f-t
            val dot=Offset(a.x+(b.x-a.x)*t,
                u*u*u*a.y+3*u*u*t*(a.y+slopes[index]/3f)+3*u*t*t*(b.y-slopes[(index+1).coerceAtMost(coords.lastIndex)]/3f)+t*t*t*b.y)
            val markerAlpha = Motion.smooth((visible - .70f) / .30f)
            if (showGuide) {
                drawLine(strokeInk.copy(alpha=.38f*markerAlpha),Offset(dot.x,0f),Offset(dot.x,size.height),1.dp.toPx())
                drawCircle(strokeInk.copy(alpha=.15f*markerAlpha),outer*2.4f,dot)
            }
            drawCircle(strokeInk.copy(alpha = markerAlpha), outer, dot)
            drawCircle(s.card.copy(alpha = markerAlpha), inner, dot)
        }
    })
}
