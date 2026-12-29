package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

private fun Style.windowTitle(w:JournalWindow)=if(w==JournalWindow.Current) invoke("Bulan ini","This month")
    else w.months.toString()+invoke(" bulan terakhir"," months back")

private fun Style.scopeName(source:JournalSource,book:Ledger):String {
    val missing=invoke("Sumber tidak tersedia","Source unavailable")
    return when(source) {
        is JournalSource.Grid -> gridLabel(book,source.by,source.key)
        is JournalSource.OutsideBudget -> book.catalog.periods().singleOrNull{it.id==source.plan}?.let { plan ->
            book.categories.singleOrNull{it.id==source.category && book.lineOwner(it.id,plan.categoryOwners())==null}?.let {
                plan.name+invoke(" · Di luar alokasi · "," · Outside allocations · ")+it.name
            }
        }
        is JournalSource.Budget -> book.catalog.planForLine(source.id)?.lines?.find { it.id==source.id }?.name?.let {
            invoke("Anggaran · ","Budget · ")+it
        }
        is JournalSource.Tracker -> book.catalog.trackers.find { it.id==source.id }?.name?.let {
            invoke("Pelacak · ","Tracker · ")+it
        }
        is JournalSource.Line -> book.catalog.trackers.singleOrNull{it.id==source.tracker}?.let{t->
            val label=if(source.line==null)invoke("Belum dibagi","Unallocated")
                else t.lines.singleOrNull{it.id==source.line}?.name
            label?.let{t.name+" · "+it}
        }
        is JournalSource.Import -> book.csvBatch(source.id)?.let { it.format.title+" · "+day(it.date)+" "+it.date.year }
    } ?: missing
}

private fun Style.detailName(detail:RecordDetail)=when(detail){
    RecordDetail.Split->invoke("Beberapa kategori","Split entries")
    RecordDetail.NoTags->invoke("Tanpa tag","Untagged")
    RecordDetail.NoNote->invoke("Tanpa catatan","No note")
    RecordDetail.Reference->invoke("Ada nomor referensi","With reference")
    RecordDetail.Link->invoke("Ada tautan","With link")
    RecordDetail.Correction->invoke("Koreksi saldo","Balance corrections")
    RecordDetail.Imported->invoke("Asal CSV tercatat","CSV origin recorded")
    RecordDetail.Bill->invoke("Pelunasan tagihan","Bill payments")
    RecordDetail.Loan->invoke("Transfer cicilan","Loan transfers")
    RecordDetail.OutsideWallet->invoke("Transfer luar buku","Outside-wallet transfers")
}

private data class Criterion(val id: String, val label: String, val remove: JournalFilter.() -> JournalFilter)

private fun Style.criteria(f: JournalFilter, book: Ledger): List<Criterion> = buildList {
    val unavailable = invoke("Tidak tersedia","Unavailable")
    f.detail?.let{add(Criterion("detail",detailName(it)){copy(detail=null)})}
    f.window?.let { add(Criterion("window",windowTitle(it)) { copy(window=null) }) }
    f.source?.let { add(Criterion("source",scopeName(it,book)) { copy(source=null) }) }
    f.accountId?.let { id -> add(Criterion("account",book.accounts.find { it.id==id }?.name ?: unavailable) { copy(accountId=null) }) }
    f.categoryId?.let { id -> add(Criterion("category",book.categories.find { it.id==id }?.name ?: unavailable) { copy(categoryId=null) }) }
    f.payeeId?.let { add(Criterion("payee",book.catalog.payee(it)?.name ?: unavailable) { copy(payeeId=null) }) }
    if (f.noPayee) add(Criterion("no-payee",invoke("Tanpa mitra","No payee")) { copy(noPayee=false) })
    f.tagId?.let { id -> add(Criterion("tag",book.catalog.tags.find { it.id==id }?.name ?: unavailable) { copy(tagId=null) }) }
    f.payment?.let { add(Criterion("payment",payment(it)) { copy(payment=null) }) }
    f.minimum?.let { add(Criterion("min","≥ "+money(it)) { copy(minimum=null) }) }
    f.maximum?.let { add(Criterion("max","≤ "+money(it)) { copy(maximum=null) }) }
    if (f.from!=null && f.from==f.until) {
        add(Criterion("day",day(f.from)+" "+f.from.year) { copy(from=null,until=null) })
    } else if(f.from!=null && f.until!=null) {
        val start=day(f.from)+(if(f.from.year!=f.until.year)" "+f.from.year else "")
        add(Criterion("range",start+" – "+day(f.until)+" "+f.until.year){copy(from=null,until=null)})
    } else {
        f.from?.let { add(Criterion("from",invoke("Dari ","From ")+day(it)+" "+it.year) { copy(from=null) }) }
        f.until?.let { add(Criterion("until",invoke("Sampai ","To ")+day(it)+" "+it.year) { copy(until=null) }) }
    }
    if (f.cashOnly) add(Criterion("cash",invoke("Arus kas","Cash flow")) { copy(cashOnly=false) })
}

@Composable
private fun AppliedFilters(items: List<Criterion>, model: LabModel) {
    val s=style
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
            items.forEach { item -> key(item.id) {
                val reveal=rememberReveal(item.label,Motion.FilterChipDuration)
                Box(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("remove-"+item.id)
                    .semantics { contentDescription=s("Lepas filter ","Remove filter ")+item.label }
                    .motionClick { model.update { copy(filters=item.remove(filters)) } }
                    .revealAt(reveal,0,4f),contentAlignment=Alignment.Center) {
                    Row(Modifier.background(s.field,RoundedCornerShape(16.dp))
                        .padding(horizontal=10.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))) {
                        Label(item.label,12,true,s.text)
                        LajurIcon(LajurGlyph.Clear,s.muted,Modifier.size(15.dp))
                    }
                }
            } }
        }
        Box(Modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).testTag("journal-reset")
            .motionClick { model.update { copy(filters=JournalFilter()) } },contentAlignment=Alignment.Center) {
            Label(s("Hapus semua","Clear all"),12,true,s.blue)
        }
    }
}

internal enum class JournalFold { Closed, Kinds, Periods }

@Composable
internal fun JournalHeader(query:String,f:JournalFilter,book:Ledger,result:JournalResult,model:LabModel,
    showUpcoming:Boolean, month:java.time.YearMonth, fold:MutableState<JournalFold>, oldestFirst: MutableState<Boolean>): Unit = LajurSlot(UiPart.Header) {
    val s=style
    fun edit()=model.update { copy(panel=Panel.Filters) }
    val summary=remember(f,book,s,month) {
        s.criteria(f,book) + listOfNotNull(
            if (f.monthOnly) Criterion("month",s.month(month)){copy(monthOnly=false)} else null,
            f.kind?.let { Criterion("kind",s.kind(it)){copy(kind=null)} },
            if (f.refundsOnly) Criterion("refunds",s("Pengembalian","Refunds")){copy(refundsOnly=false)} else null
        )
    }
    var returnTo by remember(book,month,query) { mutableStateOf<Pair<JournalFilter,JournalFilter>?>(null) }
    LaunchedEffect(f) { if(returnTo?.second!=f) returnTo=null }
    val upcoming = remember(book,showUpcoming,query,f) { upcomingRows(book,showUpcoming,query,f) }
    var showTotals by remember { mutableStateOf(false) }
    val selectedKind=f.kind
    val (title,value) = when (selectedKind) {
        Kind.Income -> s("Total masuk","Total income") to result.income
        Kind.Expense -> s("Total keluar","Total spending") to result.expense
        Kind.Transfer -> s("Arus bersih","Net cash flow") to result.net
        else -> s("Arus kas bersih","Net cash flow") to result.net
    }
    val condensed=androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp<360
    val canExpand=result.count>0 && selectedKind!=Kind.Transfer
    val sheets=animateFloatAsState(if(showTotals && canExpand)1f else 0f,
        if(LocalReducedMotion.current)androidx.compose.animation.core.snap() else Motion.flowSpring(),label="Receipt stack")
    Box(Modifier.fillMaxWidth().padding(top=12.dp,bottom=if(condensed) 0.dp else 6.dp)) {
        for(layer in 2 downTo 1) {
            Spacer(Modifier.matchParentSize().padding(horizontal=(10*layer).dp).graphicsLayer {
                val pull=sheets.value
                translationY=-(5f+1.4f*pull)*layer*1.dp.toPx()
                rotationZ=(if(layer==1) -.65f else .75f)*(1f+pull)
                shadowElevation=3.dp.toPx()
                shape=RoundedCornerShape(15.dp)
                clip=true
            }.background(androidx.compose.ui.graphics.lerp(s.card,s.text,if(layer==1).17f else .09f)))
        }
        Column(Modifier.fillMaxWidth().receiptPaper(s)
            .padding(horizontal=16.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
        @Composable fun Net(modifier:Modifier) {
            if(result.count==0 || selectedKind==Kind.Transfer) {
                Column(modifier.heightIn(min=52.dp).semantics(mergeDescendants=true){}.testTag("journal-context"),
                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
                    if(result.count==0) {
                        Label(s("Hasil jurnal","Journal results"),12,color=s.muted)
                        Label(s("0 catatan","0 entries"),20,true)
                    } else {
                        Label(s("Perpindahan dana","Money moved"),12,color=s.muted)
                        Label(result.count.toString()+s(" catatan transfer"," transfer entries"),18,true)
                    }
                }
                return
            }
            Column(modifier.heightIn(min=52.dp),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5),Alignment.CenterVertically)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
                    LajurIcon(LajurGlyph.Activity,s.blue,Modifier.size(18.dp))
                    Label(title,14,true,s.muted,modifier=Modifier.weight(1f))
                    if (!condensed && LocalDensity.current.fontScale <= 1.15f)
                        Label(if (showTotals) s("Ringkas","Less") else s("Rincian","Details"),12,true,s.blue)
                    val rotation=animateFloatAsState(if(showTotals) -90f else 90f,
                        if(LocalReducedMotion.current) androidx.compose.animation.core.snap() else spring(Motion.TravelDamping,Motion.TravelStiffness),
                        label="Journal summary disclosure")
                    Box(Modifier.graphicsLayer { rotationZ=rotation.value }) { ChoiceChevron() }
                }
                FittedRollingMoney(value, 34, modifier = Modifier.testTag("journal-net"))
            }
        }
        @Composable fun Plans() {
            val next=upcoming.firstOrNull()
            val tag=if(next==null) "journal-planned" else "journal-upcoming"
            Row(Modifier.fillMaxWidth().testTag(tag).heightIn(min=LajurSpacing.touchTarget).motionClick { model.update { copy(panel=Panel.Planned) } },
                verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Box(Modifier.size(32.dp).background(s.symbolGold.copy(.12f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center) {
                    LajurIcon(LajurGlyph.Calendar, s.symbolGold, Modifier.size(18.dp))
                }
                Label(s("Terjadwal","Scheduled"),13,true,modifier=Modifier.padding(start=4.dp))
                if(next!=null) Box(Modifier.weight(1f),contentAlignment=Alignment.CenterEnd) {
                    Label("${upcoming.size} · ${s.day(next.date)}",13,true,s.symbolGold,
                        Modifier.padding(horizontal=6.dp,vertical=5.dp))
                }
                else Spacer(Modifier.weight(1f))
                ChoiceChevron()
            }
        }
        val more=if (showTotals) s("Ringkas","Collapse") else s("Rincian masuk dan keluar","Show income and spending")
        // The receipt measures the animated fold, including its seam. Only
        // the schedule row below is an independent touch target.
        val disclosure=if(canExpand) Modifier.testTag("journal-summary").semantics {
            onClick(more,null)
            stateDescription=if(showTotals)s("Terbuka","Expanded") else s("Tertutup","Collapsed")
        }.motionClick { showTotals=!showTotals } else Modifier
        Column(Modifier.fillMaxWidth().then(disclosure)) {
            Net(Modifier.fillMaxWidth())
            if(canExpand && !condensed) {
                Box(Modifier.fillMaxWidth().clipToBounds().layout { child,constraints ->
                    val placeable=child.measure(constraints)
                    val h=(placeable.height*(1f-sheets.value.coerceIn(0f,1f))).toInt()
                    layout(placeable.width,h) {
                        if(h>0) placeable.placeRelative(0,(h-placeable.height)/2)
                    }
                }.graphicsLayer { alpha=1f-sheets.value.coerceIn(0f,1f) }) { JournalPulse(result) }
            }
            if(selectedKind==Kind.Transfer && result.count>0) {
                Hairline()
                Label(s("Transfer mengubah saldo rekening tanpa menambah pemasukan atau pengeluaran.",
                    "Transfers change account balances without counting as income or spending."),12,color=s.muted,
                    modifier=Modifier.testTag("journal-transfer-note"))
            }
            if(canExpand) MotionVisibility(showTotals) {
                Column(Modifier.fillMaxWidth().testTag("journal-breakdown").padding(vertical=LajurSpacing.related),
                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(9))) {
                    Hairline()
                    if(result.income>0L || result.expense>0L)
                        RatioRail(listOf(result.income.toDouble() to s.green,result.expense.toDouble() to s.red))
                    @Composable fun Stat(label:String,amount:Long,ink:androidx.compose.ui.graphics.Color,beat:Int) {
                        Row(Modifier.fillMaxWidth().componentEntrance(beat),verticalAlignment=Alignment.CenterVertically,
                            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                            Box(Modifier.size(7.dp).background(ink,androidx.compose.foundation.shape.CircleShape))
                            Label(label,13,true,s.muted,Modifier.weight(1f))
                            FittedRollingMoney(amount,16,ink,Modifier.weight(1.7f),align=androidx.compose.ui.text.style.TextAlign.End)
                        }
                    }
                    Stat(s("Masuk","Income"),result.income,s.green,1)
                    Stat(s("Keluar","Spending"),result.expense,s.red,2)
                    if(selectedKind!=null) Stat(s("Selisih","Difference"),result.net,s.text,3)
                    Label(s("Transfer dan koreksi saldo tidak dihitung.","Excludes transfers and balance adjustments."),
                        12,color=s.muted,modifier=Modifier.componentEntrance(4))
                }
            }
        }
            Spacer(Modifier.fillMaxWidth().height(6.dp).drawWithCache {
                val perforation=androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(),4.dp.toPx()))
                onDrawBehind {
                    drawLine(s.muted.copy(.45f),Offset(0f,center.y),Offset(size.width,center.y),
                        1.dp.toPx(),pathEffect=perforation)
                }
            })
            Plans()
        }
    }
    JournalSlip(Modifier.padding(top=4.dp,bottom=4.dp).componentEntrance(2)) {
        val kinds=fold.value==JournalFold.Kinds
        val periods=fold.value==JournalFold.Periods
        JournalSearch(query,summary.size,model,::edit,
            f.kind,result.count,!f.refundsOnly,kinds,periods,oldestFirst,
            { fold.value=if(kinds) JournalFold.Closed else JournalFold.Kinds },
            { fold.value=if(periods) JournalFold.Closed else JournalFold.Periods })
        MotionVisibility(kinds) {
            Box(Modifier.fillMaxWidth().padding(horizontal=4.dp,vertical=5.dp)) {
                KindTrack(f.kind, includeAll=true) { type ->
                    model.update { copy(filters=filters.copy(kind=type, cashOnly=filters.cashOnly && type!=Kind.Transfer)) }
                }
            }
        }
        if (summary.isNotEmpty()) Box(Modifier.padding(horizontal=LajurSpacing.control)) { AppliedFilters(summary,model) }
        returnTo?.takeIf { it.second==f }?.let { (prior,_) ->
            BareAction(s("Kembali ke hasil sebelumnya","Back to previous results"),
                Modifier.fillMaxWidth().testTag("journal-return")) {
                model.update { if(filters==f && filter==query) copy(filters=prior) else this }
                returnTo=null
                fold.value=JournalFold.Closed
            }
        }
        MotionVisibility(periods && result.count>0,follow=true) {
            Box(Modifier.padding(horizontal=LajurSpacing.control)) {
                JournalPeriods(JournalQuery(query,f,month),book,result,model) { scope ->
                    if(scope!=f) returnTo=(returnTo?.first ?: f) to scope
                    fold.value=JournalFold.Closed
                }
            }
        }
    }
    if(book.refunds.isNotEmpty() || f.refundsOnly) ChoiceCheck(
        if(f.refundsOnly)s("Lepas filter pengembalian","Clear refund filter") else s("Hanya pengembalian","Refunds only"),
        f.refundsOnly, Modifier.testTag("journal-refunds")) {
        model.update { copy(filters=filters.copy(refundsOnly=!filters.refundsOnly)) }
    }
}

@Composable
internal fun JournalOption(book:Ledger,field:String,id:String?,title:String,selected:Boolean?,modifier:Modifier,open:()->Unit) {
    val s=style
    Row(modifier.fillMaxWidth().heightIn(min=52.dp).clip(RoundedCornerShape(13.dp))
        .then(if(selected==null) Modifier.motionClick(onClick=open) else Modifier.motionSelect(selected,onClick=open))
        .padding(horizontal=8.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
        when {
            id==null -> Badge(LajurGlyph.Layers,s.muted)
            field=="account" -> book.accounts.find{it.id==id}?.let { AccountMark(it,36.dp) }
            field=="category" -> book.categories.find{it.id==id}?.let { Entity(it) }
            field=="tag" -> Badge(LajurGlyph.Tag,book.catalog.tags.find{it.id==id}?.let{pigment(it.color)} ?: s.symbolPurple)
            field=="payee" -> Badge(LajurGlyph.Person,book.catalog.payee(id)?.let{pigment(it.color)} ?: s.blue)
            field=="payment" -> Badge(LajurGlyph.Cards,s.symbolGold)
            field=="group" -> Badge(LajurGlyph.Group,s.symbolPurple)
            field=="kind" && id==Kind.Transfer.name -> Badge(LajurGlyph.Transfer,s.blue)
            field=="kind" -> {
                val out=id==Kind.Expense.name
                val color=if(out)s.red else s.green
                Canvas(Modifier.size(36.dp).background(color.copy(.13f),RoundedCornerShape(12.dp))
                    .padding(LajurSpacing.space(9)).graphicsLayer { rotationZ=if(out)0f else 180f }) {
                    val a=size.width*.17f
                    val b=size.width-a
                    fun line(x:Float,y:Float)=drawLine(color,Offset(b,a),Offset(x,y),2.dp.toPx(),StrokeCap.Round)
                    line(a,b); line(b,center.y); line(center.x,a)
                }
            }
            else -> Badge(LajurGlyph.List,s.blue)
        }
        Label(title,14,true,modifier=Modifier.weight(1f))
        if(selected==null) ChoiceChevron() else SelectionGlyph(selected)
    }
}

private class FilterPage(val key:String,val title:String,val subtitle:String,val options:Boolean=false,val body:@Composable ()->Unit)

@Composable
internal fun FilterPanel(session:Session,ledger:Ledger,model:LabModel): Unit = LajurSlot(UiPart.Filter) {
    val s=style
    val month=ledger.months[session.offset].month
    var draft by remember { mutableStateOf(session.filters) }
    var panel by remember { mutableStateOf("") }
    var managed by remember(panel,session.journalViews){mutableStateOf<Int?>(null)}
    fun goBack() { if(managed!=null) managed=null else panel="" }
    androidx.activity.compose.BackHandler(panel.isNotEmpty()) { goBack() }
    val formScroll=rememberScrollState()
    val dates=rememberFormPicker()
    val calendar=dates.value
    if(calendar!=null) {
        val start=calendar=="filter-from"
        DetailHeading(if(start)s("Tanggal mulai","Start date") else s("Tanggal akhir","End date"),
            "filter-calendar-back"){dates.value=null}
        Column(Modifier.fillMaxWidth().fadedScroll(rememberScrollState())) {
            CatalogGroup {
                PlanningCalendar(if(start)draft.from else draft.until,null,null,calendar,
                    if(start)month.atDay(1) else draft.from ?: ledger.asOf,false,dates) { value ->
                    draft=if(start)draft.copy(window=null,from=value,monthOnly=false)
                        else draft.copy(window=null,until=value,monthOnly=false)
                }
            }
        }
        return@LajurSlot
    }
    val count=remember(draft,session.filter,month,ledger) {
        if(!draft.valid) null else ledger.journalResult(JournalQuery(session.filter,draft,month)).count
    }
    @Composable fun SectionRow(page:FilterPage) {
        val key=page.key
        val title=page.title
        val subtitle=page.subtitle
        val glyph=when(key) {
            "views" -> LajurGlyph.Bookmark
            "dates" -> LajurGlyph.Calendar
            "amount" -> LajurGlyph.Banknote
            "kind" -> LajurGlyph.Transfer
            "account" -> LajurGlyph.Wallet
            "category" -> LajurGlyph.Tiles
            "payee" -> LajurGlyph.Person
            "tag" -> LajurGlyph.Tag
            "payment" -> LajurGlyph.Cards
            else -> LajurGlyph.List
        }
        val applied=when(key) {
            "views" -> false
            "dates" -> draft.from!=null || draft.until!=null || draft.monthOnly || draft.window!=null
            "amount" -> draft.minimum!=null || draft.maximum!=null
            "kind" -> draft.kind!=null
            "account" -> draft.accountId!=null
            "category" -> draft.categoryId!=null
            "payee" -> draft.noPayee || draft.payeeId!=null
            "tag" -> draft.tagId!=null
            "payment" -> draft.payment!=null
            else -> draft.detail!=null
        }
        val tone=when(key) {
            "amount" -> s.green
            "kind" -> when(draft.kind) {
                Kind.Expense -> s.red
                Kind.Income -> s.green
                else -> s.blue
            }
            "account" -> s.blue
            "tag" -> s.symbolPurple
            "views" -> s.symbolGold
            else -> symbolColor(glyph)
        }
        Row(Modifier.fillMaxWidth().padding(end=5.dp),verticalAlignment=Alignment.CenterVertically) {
            CatalogRow(title,when {
                key=="views" -> subtitle+s(" tersimpan"," saved")
                applied || key=="dates" -> subtitle
                else -> null
            },modifier=Modifier.weight(1f).testTag("filter-"+key),glyph=glyph,tint=tone,
                captionColor=if(applied)tone else s.muted,open={panel=key})
            if(applied) LajurIconButton(s("Lepas filter ","Clear filter ")+title,{
                draft=when(key) {
                    "dates" -> draft.copy(window=null,monthOnly=false,from=null,until=null)
                    "amount" -> draft.copy(minimum=null,maximum=null)
                    "kind" -> draft.copy(kind=null)
                    "account" -> draft.copy(accountId=null)
                    "category" -> draft.copy(categoryId=null)
                    "payee" -> draft.copy(noPayee=false,payeeId=null)
                    "tag" -> draft.copy(tagId=null)
                    "payment" -> draft.copy(payment=null)
                    else -> draft.copy(detail=null)
                }
            },Modifier.testTag("filter-clear-"+key).revealAt(rememberReveal(key,Motion.FilterChipDuration),0,5f),
                base=s.field, faceSize=34.dp) { LajurIcon(LajurGlyph.Clear,s.text,Modifier.size(17.dp)) }
        }
    }
    val all=s("Semua","All")
    fun choices(key:String,title:String,items:List<Pair<String,String>>,selected:String?,
        change:(String?)->Unit):FilterPage =
        FilterPage(key,title,items.find { it.first==selected }?.second ?: all, options=true) {
            var search by remember(key) { mutableStateOf("") }
            val accountMap = remember(ledger, key) { if (key == "account") ledger.accounts.associateBy { it.id } else emptyMap() }
            val matches = remember(items,accountMap,search) {
                val term=search.trim()
                items.filter { it.second.contains(term,true) || accountMap[it.first]?.matchesAccount(term) == true }
            }
            if(items.size>6) SearchEntry(search,s("Cari","Search")+" · "+title,"filter-search-"+key) { search=it.take(100) }
            key(key,search) {
                PanelList(Modifier.fillMaxWidth().heightIn(max=440.dp).selectableGroup().testTag("filter-options-"+key)){
                    item("all"){
                        JournalOption(ledger,key,null,all,selected==null,Modifier.testTag("filter-"+key+"-all")) {
                            change(null); panel=""
                        }
                    }
                    itemsIndexed(matches,key={_,row->"choice-"+row.first}) { _,(id,name) ->
                        SheetRule()
                        JournalOption(ledger,key,id,name,selected==id,Modifier.testTag("filter-"+key+"-"+id)) {
                            change(id); panel=""
                        }
                    }
                    if(matches.isEmpty()) item("empty"){
                        Label(s("Tidak ada hasil","No matches"),13,color=s.muted,modifier=Modifier.padding(LajurSpacing.item)
                            .semantics { liveRegion=LiveRegionMode.Polite })
                    }
                }
            }
        }
    val saved=FilterPage("views",s("Filter tersimpan","Saved filters"),session.journalViews.size.toString()) {
        JournalViewList(session,ledger,model,draft,managed,{managed=it}) { draft=it; panel="" }
    }

    val period=when {
        draft.window!=null -> s.windowTitle(requireNotNull(draft.window))
        draft.monthOnly -> s.month(month)
        draft.from!=null || draft.until!=null -> (draft.from?.let{s.day(it)+" "+it.year} ?: "…")+" – "+
            (draft.until?.let{s.day(it)+" "+it.year} ?: "…")
        else -> s("Semua tanggal","All dates")
    }
    val general=listOf(
        FilterPage("dates",s("Periode","Period"),period) {
            val since=session.general.cycle(ledger.asOf).start
            val windows=JournalWindow.entries
            val labels=listOf(s("Semua tanggal","All dates"),s("Bulan dasbor · ","Dashboard month · ")+s.month(month))+
                windows.map{s.windowTitle(it)}+(s("Sejak gajian · ","Since payday · ")+s.day(since))
            val tags=listOf("filter-all-dates","filter-month")+windows.map{"filter-window-"+it.name}+"filter-payday"
            val active=when{
                draft.monthOnly->1
                draft.window!=null->windows.indexOf(draft.window)+2
                draft.from==since && draft.until==ledger.asOf->labels.lastIndex
                draft.from==null && draft.until==null->0
                else->-1
            }
            ChoiceSegments(labels,active,tag={tags[it]},separated=true){i->
                draft=if(i==labels.lastIndex)draft.sincePayday(session.general,ledger.asOf)
                    else draft.copy(window=windows.getOrNull(i-2),monthOnly=i==1,from=null,until=null)
            }
            Label(s("Atau tentukan tanggal","Or set dates"),13,true,s.muted)
            CatalogGroup {
                @Composable fun DateLink(tag:String,title:String,value:java.time.LocalDate?) {
                    CatalogRow(title,value?.let { s.day(it)+" "+it.year } ?: s("Belum dipilih","Not set"),
                        modifier=Modifier.testTag(tag),glyph=LajurGlyph.Calendar,open={dates.value=tag})
                }
                DateLink("filter-from",s("Mulai","From"),draft.from)
                        DateLink("filter-until",s("Sampai","Through"),draft.until)
            }
        },
        FilterPage("amount",s("Nominal","Amount"),
            if(draft.minimum==null && draft.maximum==null) all else
                (draft.minimum?.let { s.money(it) } ?: "…")+" – "+(draft.maximum?.let { s.money(it) } ?: "…")) {
            Label(s("Minimum · Rp","Minimum · IDR"),12,color=s.muted)
            Field(draft.minimum?.toString().orEmpty(),"0","filter-min",true,16) {
                if(it.length<=15 && it.all { c -> c in '0'..'9' }) draft=draft.copy(minimum=it.toLongOrNull())
            }
            Label(s("Maksimum · Rp","Maximum · IDR"),12,color=s.muted)
            Field(draft.maximum?.toString().orEmpty(),s("Tanpa batas","No limit"),"filter-max",true,16) {
                if(it.length<=15 && it.all { c -> c in '0'..'9' }) draft=draft.copy(maximum=it.toLongOrNull())
            }
        },
        choices("kind",s("Jenis","Type"),Kind.entries.map { it.name to s.kind(it) },draft.kind?.name) { id ->
            draft=draft.copy(kind=id?.let { Kind.valueOf(it) },cashOnly=draft.cashOnly && id!=Kind.Transfer.name)
        }
    )
    val details=listOfNotNull(
        choices("account",s("Rekening","Account"),ledger.accounts.map { it.id to it.name },draft.accountId) {
            draft=draft.copy(accountId=it)
        },
        if(draft.source !is JournalSource.Allocation && draft.source !is JournalSource.Line) {
            choices("category",s("Kategori","Category"),ledger.orderedCategories().map { it.id to ledger.categoryPath(it.id) },draft.categoryId) {
                draft=draft.copy(categoryId=it)
            }
        } else null,
        choices("payee",s("Mitra transaksi","Payee"),listOf("" to s("Tanpa mitra","No payee"))+
            ledger.catalog.payees.map { it.id to it.name },if(draft.noPayee) "" else draft.payeeId) { id ->
            draft=draft.copy(payeeId=id?.takeIf { it.isNotEmpty() },noPayee=id=="")
        },
        choices("tag",s("Tag","Tag"),ledger.catalog.tags.map { it.id to it.name },draft.tagId) {
            draft=draft.copy(tagId=it)
        },
        choices("payment",s("Pembayaran","Payment"),payments.map { it to s.payment(it) },draft.payment) {
            draft=draft.copy(payment=it)
        },
        choices("detail",s("Rincian transaksi","Record details"),RecordDetail.entries.map{it.name to s.detailName(it)},draft.detail?.name){key->
            draft=draft.copy(detail=key?.let{RecordDetail.valueOf(it)})
        }
    )
    val page=(general+details+saved).firstOrNull { it.key==panel }
    val pageScroll=remember(panel,managed){androidx.compose.foundation.ScrollState(0)}
    if(page!=null) DetailHeading(if(managed==null)page.title else s("Kelola filter","Manage filter"),
        if(managed==null)"filter-back" else "view-back") { goBack() }
    @Composable fun FilterActions() {
        if(managed==null) Column(Modifier.resizeForContent()) {
            if(count==null) {
                val error = when {
                    (draft.minimum ?: 0L) > (draft.maximum ?: Long.MAX_VALUE) ->
                        s("Minimum melebihi maksimum.","Minimum exceeds maximum.")
                    draft.from!=null && draft.until!=null && requireNotNull(draft.from)>requireNotNull(draft.until) ->
                        s("Tanggal mulai melewati tanggal akhir.","Start date is after end date.")
                    else -> s("Periksa kembali pilihan filter.","Check your filters.")
                }
                Label(error,12,color=s.red,modifier=Modifier.padding(bottom=6.dp)
                    .testTag("filter-error").semantics { liveRegion=LiveRegionMode.Polite })
            }
            Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                BareAction(s("Atur ulang","Reset"),Modifier.testTag("filter-reset")) { draft=JournalFilter(); panel="" }
                CountAction(if(count==null)s("Terapkan","Apply") else s("Lihat $count catatan","Show $count entries"),
                    Modifier.weight(1f).testTag("filter-apply"),count!=null) {
                    val chosen=draft
                    model.update { if(this.panel==Panel.Filters) copy(filters=chosen,panel=null) else this }
                }
            }
        }
    }
    // Bound the lazy list independently from its pinned action. The search
    // stays visible, and applying here commits only choices already made.
    if(page?.options==true){
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
            Column(Modifier.weight(1f,fill=false),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                page.body()
            }
            FilterActions()
        }
        return@LajurSlot
    }
    ScrollableFormWithPinnedAction(if(page==null) formScroll else pageScroll,body={
        if(page!=null) {
            val reveal=rememberReveal(panel to managed,Motion.PickerDuration)
            Column(Modifier.fillMaxWidth().revealAt(reveal,0,travel=0f,initialAlpha=.7f,lateral=12f)){
                Card { page.body() }
            }
            return@ScrollableFormWithPinnedAction
        }
        JournalSlip {
            val summary=s.criteria(draft,ledger).map{it.label}+listOfNotNull(
                draft.kind?.let{s.kind(it)},s.month(month).takeIf{draft.monthOnly},
                s("Pengembalian","Refunds").takeIf{draft.refundsOnly})
            val active=summary.size
            SlipStamp(when {
                draft!=session.filters -> s("Draf · $active filter","Draft · $active filters")
                active==0 -> s("Semua transaksi","All transactions")
                else -> s("$active filter aktif","$active active filters")
            },
                if(count==null)s("Periksa rentang","Check range") else "$count "+s("catatan","entries"),
                LajurGlyph.Sliders,"filter-count")
            if(summary.isNotEmpty()) Label(summary.joinToString(" · "),13,true,
                modifier=Modifier.padding(horizontal=14.dp,vertical=4.dp).testTag("filter-summary"))
            if(session.filter.isNotBlank()) Label(s("Pencarian · ","Search · ")+session.filter,12,color=s.muted,
                modifier=Modifier.padding(horizontal=14.dp,vertical=4.dp))
            SlipSeam()
            SectionRow(saved)
        }
        draft.source?.let { ref ->
            Action(s("Lepas · ","Remove · ")+s.scopeName(ref,ledger),Modifier.fillMaxWidth()) {
                draft=draft.copy(source=null)
            }
        }
        Label(s("Waktu dan nominal","Date and amount"),13,true,s.muted,Modifier.padding(start=6.dp))
        CatalogGroup {
            general.forEachIndexed { i,item -> if(i>0) SheetRule(); SectionRow(item) }
        }
        Label(s("Rekening dan rincian","Accounts and details"),13,true,s.muted,Modifier.padding(start=6.dp))
        CatalogGroup {
            details.forEachIndexed { i,item -> if(i>0) SheetRule(); SectionRow(item) }
        }
        CatalogGroup {
            Row(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.content).heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
                Label(s("Hanya transaksi yang memengaruhi arus kas","Only entries affecting cash flow"),13,true,modifier=Modifier.weight(1f))
                SmallToggle(draft.cashOnly,draft.kind!=Kind.Transfer,"filter-cash",s("Hanya transaksi yang memengaruhi arus kas","Only entries affecting cash flow")) { draft=draft.copy(cashOnly=!draft.cashOnly) }
            }
            if(ledger.refunds.isNotEmpty() || draft.refundsOnly) Row(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.content).heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically) {
                Label(s("Terkait pengembalian","Linked to refunds"),13,true,modifier=Modifier.weight(1f))
                SmallToggle(draft.refundsOnly,true,"filter-refunds",s("Terkait pengembalian","Linked to refunds")) { draft=draft.copy(refundsOnly=!draft.refundsOnly) }
            }
        }
    },footer={ FilterActions() })
}
