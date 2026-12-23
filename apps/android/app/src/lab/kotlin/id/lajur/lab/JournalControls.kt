package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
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
        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            items.forEach { item -> key(item.id) {
                val reveal=rememberReveal(item.label,Motion.FilterChipDuration)
                Box(Modifier.heightIn(min=48.dp).testTag("remove-"+item.id)
                    .semantics { contentDescription=s("Lepas filter ","Remove filter ")+item.label }
                    .motionClick { model.update { copy(filters=item.remove(filters)) } }
                    .revealAt(reveal,0,4f),contentAlignment=Alignment.Center) {
                    Row(Modifier.background(s.blue.copy(.11f),RoundedCornerShape(16.dp))
                        .padding(horizontal=10.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                        Label(item.label,12,true,s.blue)
                        Label("×",13,true,s.blue)
                    }
                }
            } }
        }
        Box(Modifier.sizeIn(minWidth=48.dp,minHeight=48.dp).testTag("journal-reset")
            .motionClick { model.update { copy(filters=JournalFilter()) } },contentAlignment=Alignment.Center) {
            Label(s("Reset","Reset"),12,true)
        }
    }
}

@Composable
internal fun JournalHeader(query:String,f:JournalFilter,book:Ledger,result:JournalResult,model:LabModel,
    showUpcoming:Boolean) {
    val s=style
    fun edit()=model.update { copy(panel=Panel.Filters) }
    val summary=remember(f,book,s.english) { s.criteria(f,book) }
    val upcoming = remember(book,showUpcoming,query,f) { upcomingRows(book,showUpcoming,query,f) }
    val scale = LocalDensity.current.fontScale
    var showTotals by remember { mutableStateOf(false) }
    val selectedKind=f.kind
    val (title,value) = when (selectedKind) {
        Kind.Income -> s("Total masuk","Total income") to result.income
        Kind.Expense -> s("Total keluar","Total spending") to result.expense
        Kind.Transfer -> s("Arus bersih","Net cash flow") to result.net
        else -> s("Arus kas bersih","Net cash flow") to result.net
    }
    val condensed=androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp<360 || query.isNotBlank()
    val sheets=animateFloatAsState(if(showTotals)1f else 0f,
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
        Column(Modifier.fillMaxWidth().resizeForContent().receiptPaper(s)
            .padding(horizontal=16.dp,vertical=6.dp),verticalArrangement=Arrangement.spacedBy(4.dp)) {
        @Composable fun Net(modifier:Modifier) {
            if(result.count==0 || selectedKind==Kind.Transfer) {
                Column(modifier.heightIn(min=52.dp).semantics(mergeDescendants=true){}.testTag("journal-context"),
                    verticalArrangement=Arrangement.spacedBy(5.dp)) {
                    if(result.count==0) {
                        Label(s("Hasil jurnal","Journal results"),12,color=s.muted)
                        Label(s("0 catatan","0 entries"),20,true)
                    } else {
                        Label(s("Antarrekening","Between accounts"),12,color=s.muted)
                        Label(s("Transfer","Transfers"),20,true)
                    }
                }
                return
            }
            Column(modifier.heightIn(min=52.dp),
                verticalArrangement=Arrangement.spacedBy(5.dp,Alignment.CenterVertically)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    Label(title,14,true,s.muted,modifier=Modifier.weight(1f,fill=false))
                    val rotation=animateFloatAsState(if(showTotals) -90f else 90f,
                        if(LocalReducedMotion.current) androidx.compose.animation.core.snap() else spring(Motion.TravelDamping,Motion.TravelStiffness),
                        label="Journal summary disclosure")
                    Box(Modifier.graphicsLayer { rotationZ=rotation.value }) { ChoiceChevron() }
                }
                FittedRollingMoney(value,32,modifier=Modifier.testTag("journal-net"))
            }
        }
        @Composable fun Plans() {
            val next=upcoming.firstOrNull()
            val tag=if(next==null) "journal-planned" else "journal-upcoming"
            Row(Modifier.fillMaxWidth().testTag(tag).heightIn(min=48.dp).motionClick { model.update { copy(panel=Panel.Planned) } },
                verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                LajurIcon(LajurGlyph.Calendar,s.blue,Modifier.size(16.dp))
                Label(s("Terjadwal","Scheduled"),13,true)
                if(next!=null) Label("${upcoming.size} · ${s.day(next.date)}",12,color=s.muted,
                    modifier=Modifier.weight(1f),align=androidx.compose.ui.text.style.TextAlign.End)
                else Spacer(Modifier.weight(1f))
                ChoiceChevron()
            }
        }
        val more=if (showTotals) s("Ringkas","Collapse") else s("Rincian masuk dan keluar","Show income and spending")
        val disclosure=if(result.count>0 && selectedKind!=Kind.Transfer)
            Modifier.testTag("journal-summary").semantics { onClick(more,null) }.motionClick { showTotals=!showTotals }
        else Modifier
        Column(disclosure) {
            Net(Modifier.fillMaxWidth())
            if (result.count>0 && selectedKind!=Kind.Transfer && !showTotals && !condensed) JournalPulse(result)
        }
        if(selectedKind==Kind.Transfer && result.count>0) {
            Hairline()
            Label(s("Transfer mengubah saldo rekening tanpa menambah pemasukan atau pengeluaran.",
                "Transfers change account balances without counting as income or spending."),12,color=s.muted,
                modifier=Modifier.testTag("journal-transfer-note"))
        } else if(showTotals && result.count>0) {
            Hairline()
            @Composable fun Stat(label:String,amount:Long,ink:androidx.compose.ui.graphics.Color) {
                ValuePair(s.money(amount),Modifier.fillMaxWidth(),ink) { Label(label,12,color=s.muted) }
            }
            if(result.income>0L || result.expense>0L)RatioRail(listOf(result.income.toDouble() to s.green,result.expense.toDouble() to s.red))
            Stat(s("Masuk","Income"),result.income,s.green)
            Stat(s("Keluar","Spending"),result.expense,s.red)
            if(selectedKind!=null) Stat(s("Selisih","Difference"),result.net,s.text)
            Label(s("Transfer dan koreksi saldo tidak dihitung.","Excludes transfers and balance adjustments."),12,color=s.muted)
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
    // Keep the same editable node mounted as search expands, preserving
    // native cursor, IME and selection through query changes.
    var focused by remember { mutableStateOf(false) }
    val focus = LocalFocusManager.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Four labels, two 48 dp icon targets and two 4 dp gaps. Use the
        // measured space after insets, including in split-screen windows.
        val trackWidth = (maxOf(48f, 60f * scale) * (Kind.entries.size + 1)).dp
        val useUnderline = maxWidth >= trackWidth
        val compact = !focused && query.isEmpty() && maxWidth >= trackWidth + 104.dp
        Column(Modifier.fillMaxWidth()) {
            @Composable fun Types() {
                KindTrack(f.kind, includeAll=true, inlineJournal=useUnderline) { type ->
                    model.update { copy(filters=filters.copy(kind=type, cashOnly=filters.cashOnly && type!=Kind.Transfer)) }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top=6.dp).resizeForContent(),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                if (compact) Box(Modifier.weight(1f)) { Types() }
                val search = s("Cari transaksi","Search transactions")
                BasicTextField(query, { text -> model.update { copy(filter=text.take(100)) } },
                    (if (compact) Modifier.size(48.dp) else Modifier.weight(1f).heightIn(min=48.dp))
                        .testTag("search").semantics { contentDescription=search }
                        .onFocusChanged { focused=it.isFocused }
                        .then(if(compact) Modifier.padding((LajurSpacing.touchTarget - LajurSpacing.iconFace) / 2).toolbarGlass()
                            else Modifier.clip(RoundedCornerShape(16.dp)).background(s.field)),
                    textStyle=lajurType(15,color=s.text),cursorBrush=SolidColor(s.text),singleLine=true,
                    decorationBox={ editor ->
                        Row(Modifier.fillMaxWidth().padding(horizontal=if(compact) 11.dp else 10.dp),
                            verticalAlignment=Alignment.CenterVertically) {
                            Canvas(Modifier.size(20.dp).componentEntrance(2,true)) {
                                val r=size.width
                                drawCircle(s.text,r*.33f,Offset(r*.42f,r*.42f),style=Stroke(1.8.dp.toPx()))
                                drawLine(s.text,Offset(r*.67f,r*.67f),Offset(r*.93f,r*.93f),1.8.dp.toPx(),StrokeCap.Round)
                            }
                            if (!compact) Spacer(Modifier.width(7.dp))
                            Box(Modifier.weight(1f)) {
                                if (!compact && query.isEmpty()) Label(search,14,color=s.muted,lines=1)
                                editor()
                            }
                        }
                    })
                if(query.isNotEmpty() || focused) LajurIconButton(
                    s("Hapus pencarian","Clear search"),
                    { model.update { copy(filter="") }; focus.clearFocus() }
                ) { Label("×",22) }
                LajurIconButton(s("Filter transaksi","Filter transactions"), { edit() },
                    Modifier.testTag("journal-filters"), selected = f.active) {
                    LajurIcon(LajurGlyph.Sliders,if (f.active) s.actionText else s.text,Modifier.size(22.dp))
                }
            }
            if (summary.isNotEmpty()) AppliedFilters(summary,model)
            if (!compact) Box(Modifier.fillMaxWidth().padding(top=2.dp)) { Types() }
        }
    }
    if(book.refunds.isNotEmpty() || f.refundsOnly) BareAction(
        if(f.refundsOnly)s("Lepas filter pengembalian","Clear refund filter") else s("Hanya pengembalian","Refunds only"),
        Modifier.testTag("journal-refunds").semantics { selected=f.refundsOnly }) {
        model.update { copy(filters=filters.copy(refundsOnly=!filters.refundsOnly)) }
    }
}

@Composable
internal fun FilterPanel(session:Session,ledger:Ledger,model:LabModel) {
    val s=style
    val month=ledger.months[session.offset].month
    var draft by remember { mutableStateOf(session.filters) }
    var panel by remember { mutableStateOf("") }
    val count=remember(draft,session.filter,month,ledger) {
        if(!draft.valid) null else ledger.journalResult(JournalQuery(session.filter,draft,month)).count
    }
    @Composable fun SectionRow(key:String,title:String,subtitle:String,body:@Composable ()->Unit) {
        val expanded=panel==key
        val target=if(expanded) 90f else 0f
        val angle=if(LocalReducedMotion.current) rememberUpdatedState(target)
            else animateFloatAsState(target,spring(Motion.TravelDamping,Motion.LayoutStiffness),label="Filter disclosure")
        Row(Modifier.fillMaxWidth().heightIn(min=53.dp).testTag("filter-"+key)
            .semantics { stateDescription=if(expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed") }
            .motionClick { panel=if(expanded) "" else key }.padding(horizontal=12.dp,vertical=8.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            val simple = subtitle.length<=14 && title.length<=16 && LocalDensity.current.fontScale<=1.12f
            if (subtitle==s("Semua","All")) {
                Label(title,14,color=if(expanded)s.blue else s.text,modifier=Modifier.weight(1f))
            } else if (simple) {
                Label(title,14,modifier=Modifier.weight(1f))
                Label(subtitle,12,color=if(expanded)s.blue else s.muted)
            } else Column(Modifier.weight(1f)) {
                Label(title,13,true)
                Label(subtitle,12,color=if(expanded)s.blue else s.muted)
            }
            Box(Modifier.graphicsLayer { rotationZ=angle.value }) { ChoiceChevron() }
        }
        Column(Modifier.fillMaxWidth().resizeForContent()) {
            if(panel==key) Column(Modifier.padding(horizontal=10.dp,vertical=6.dp),
                verticalArrangement=Arrangement.spacedBy(6.dp)) { body() }
        }
    }
    val all=s("Semua","All")
    @Composable fun Choices(key:String,title:String,items:List<Pair<String,String>>,selected:String?,
        change:(String?)->Unit) {
        SectionRow(key,title,items.find { it.first==selected }?.second ?: all) {
            var search by remember(key) { mutableStateOf("") }
            var page by remember(key,search) { mutableIntStateOf(0) }
            val accountMap = remember(ledger, key) { if (key == "account") ledger.accounts.associateBy { it.id } else emptyMap() }
            val matches=items.filter { it.second.contains(search.trim(),true) || accountMap[it.first]?.matchesAccount(search) == true }
            if(items.size>6) SearchEntry(search,s("Cari","Search"),"filter-search-"+key) { search=it.take(100) }
            CatalogRow(all,selected=selected==null,modifier=Modifier.testTag("filter-"+key+"-all"),
                open={ change(null); panel="" })
            matches.drop(page*6).take(6).forEach { (id,name) ->
                CatalogRow(name,account=accountMap[id],selected=selected==id,modifier=Modifier.testTag("filter-"+key+"-"+id),
                    open={ change(id); panel="" })
            }
            if(matches.isEmpty()) Label(s("Tidak ada hasil","No matches"),12,color=s.muted)
            if(matches.size>6) Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Action(s("Sebelumnya","Previous"),Modifier.weight(1f),enabled=page>0) { page-- }
                Action(s("Berikutnya","Next"),Modifier.weight(1f),enabled=(page+1)*6<matches.size) { page++ }
            }
        }
    }
    FormWithPinnedAction(body={
        draft.source?.let { ref ->
            Action(s("Lepas · ","Remove · ")+s.scopeName(ref,ledger),Modifier.fillMaxWidth()) {
                draft=draft.copy(source=null)
            }
        }
        CatalogGroup {
            SectionRow("views",s("Filter tersimpan","Saved filters"),session.journalViews.size.toString()) {
                JournalViewList(session,ledger,model,draft) { draft=it; panel="" }
            }
        }
        val period=when {
            draft.window!=null -> s.windowTitle(requireNotNull(draft.window))
            draft.monthOnly -> s.month(month)
            draft.from!=null || draft.until!=null -> (draft.from?.toString() ?: "…")+" – "+(draft.until?.toString()?:"…")
            else -> s("Semua tanggal","All dates")
        }
        CatalogGroup {
            SectionRow("dates",s("Periode","Period"),period) {
                Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Action(all,Modifier.weight(1f).testTag("filter-all-dates"),
                        draft.window==null && !draft.monthOnly && draft.from==null && draft.until==null) {
                        draft=draft.copy(window=null,monthOnly=false,from=null,until=null)
                    }
                    Action(s.month(month),Modifier.weight(1f).testTag("filter-month"),draft.monthOnly) {
                        draft=draft.copy(window=null,monthOnly=true,from=null,until=null)
                    }
                }
                JournalWindow.entries.chunked(2).forEach { pair ->
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        pair.forEach { w ->
                            Action(s.windowTitle(w),Modifier.weight(1f).testTag("filter-window-"+w.name),draft.window==w) {
                                draft=draft.copy(window=w,from=null,until=null,monthOnly=false)
                            }
                        }
                    }
                }
                val since=session.general.cycle(ledger.asOf).start
                Action(s("Sejak gajian · ","Since payday · ")+s.day(since),Modifier.fillMaxWidth().testTag("filter-payday"),
                    draft.from==since && draft.until==ledger.asOf && !draft.monthOnly && draft.window==null) {
                    draft=draft.sincePayday(session.general,ledger.asOf)
                }
                PlanningDate(draft.from,null,"filter-from",s("Mulai","From"),month.atDay(1)) {
                    draft=draft.copy(window=null,from=it,monthOnly=false)
                }
                PlanningDate(draft.until,null,"filter-until",s("Sampai","Through"),ledger.asOf) {
                    draft=draft.copy(window=null,until=it,monthOnly=false)
                }
            }
            SheetRule()
            SectionRow("amount",s("Nominal","Amount"),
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
            }
            SheetRule()
            Choices("kind",s("Jenis","Type"),Kind.entries.map { it.name to s.kind(it) },draft.kind?.name) { id ->
                draft=draft.copy(kind=id?.let { Kind.valueOf(it) },cashOnly=draft.cashOnly && id!=Kind.Transfer.name)
            }
        }
        CatalogGroup {
            Choices("account",s("Rekening","Account"),ledger.accounts.map { it.id to it.name },draft.accountId) {
                draft=draft.copy(accountId=it)
            }
            if(draft.source !is JournalSource.Allocation && draft.source !is JournalSource.Line) {
                SheetRule()
                Choices("category",s("Kategori","Category"),ledger.orderedCategories().map { it.id to ledger.categoryPath(it.id) },draft.categoryId) {
                    draft=draft.copy(categoryId=it)
                }
            }
            SheetRule()
            Choices("payee",s("Mitra transaksi","Payee"),listOf("" to s("Tanpa mitra","No payee"))+
                ledger.catalog.payees.map { it.id to it.name },if(draft.noPayee) "" else draft.payeeId) { id ->
                draft=draft.copy(payeeId=id?.takeIf { it.isNotEmpty() },noPayee=id=="")
            }
            SheetRule()
            Choices("tag",s("Tag","Tag"),ledger.catalog.tags.map { it.id to it.name },draft.tagId) {
                draft=draft.copy(tagId=it)
            }
            SheetRule()
            Choices("payment",s("Pembayaran","Payment"),payments.map { it to s.payment(it) },draft.payment) {
                draft=draft.copy(payment=it)
            }
            SheetRule()
            Choices("detail",s("Rincian transaksi","Record details"),RecordDetail.entries.map{it.name to s.detailName(it)},draft.detail?.name){key->
                draft=draft.copy(detail=key?.let{RecordDetail.valueOf(it)})
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            Label(s("Hanya arus kas bersih","Only nonzero cash flow"),13,true,modifier=Modifier.weight(1f))
            SmallToggle(draft.cashOnly,draft.kind!=Kind.Transfer,"filter-cash",s("Hanya arus kas bersih","Only nonzero cash flow")) { draft=draft.copy(cashOnly=!draft.cashOnly) }
        }
        if(ledger.refunds.isNotEmpty() || draft.refundsOnly) Row(verticalAlignment=Alignment.CenterVertically) {
            Label(s("Terkait pengembalian","Linked to refunds"),13,true,modifier=Modifier.weight(1f))
            SmallToggle(draft.refundsOnly,true,"filter-refunds",s("Terkait pengembalian","Linked to refunds")) { draft=draft.copy(refundsOnly=!draft.refundsOnly) }
        }
    },footer={
        Column {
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
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                BareAction(s("Reset","Reset"),Modifier.testTag("filter-reset")) { draft=JournalFilter(); panel="" }
                Action(if(count==null)s("Terapkan","Apply") else s("Lihat $count catatan","Show $count entries"),
                    Modifier.weight(1f).testTag("filter-apply"),true,count!=null) {
                    val chosen=draft
                    model.update { if(this.panel==Panel.Filters) copy(filters=chosen,panel=null) else this }
                }
            }
        }
    })
}
