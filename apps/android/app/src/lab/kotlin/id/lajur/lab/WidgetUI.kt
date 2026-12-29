package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

internal fun Style.widgetName(id: WidgetId): String = when (id) {
    WidgetId.Balance -> invoke("Tren saldo", "Balance trend")
    WidgetId.Pace -> invoke("Laju pengeluaran", "Spending pace")
    WidgetId.Spending -> invoke("Kategori pengeluaran", "Spending categories")
    WidgetId.Tags -> invoke("Analisis tag", "Tag analysis")
    WidgetId.Latest -> invoke("Transaksi terbaru", "Recent activity")
    WidgetId.CategoryTracker -> invoke("Pantau kategori", "Category tracker")
    WidgetId.CashFlow -> invoke("Arus kas", "Cash flow")
    WidgetId.Taxes -> invoke("Pajak", "Taxes")
    WidgetId.NetWorth -> invoke("Kekayaan bersih", "Net worth")
    WidgetId.CashAccounts -> invoke("Akun likuid", "Cash accounts")
    WidgetId.Assets -> invoke("Aset & utang", "Assets & liabilities")
    WidgetId.Credit -> invoke("Penggunaan kredit", "Credit utilization")
    WidgetId.Planned -> invoke("Transaksi terencana", "Planned records")
    WidgetId.Subscriptions -> invoke("Tagihan & langganan", "Bills & subscriptions")
    WidgetId.Budget -> invoke("Anggaran", "Budget")
    WidgetId.Trackers -> invoke("Pelacak", "Trackers")
    WidgetId.Goals -> invoke("Tujuan", "Goals")
    WidgetId.Fire -> reportName(ReportKind.Fire)
}

internal fun Session.openWidget(id: WidgetId): Session = when (id) {
    WidgetId.Balance -> copy(panel = Panel.Trend)
    WidgetId.Spending -> copy(panel=Panel.Report,report=ReportKind.Spending)
    WidgetId.CashFlow -> copy(panel=Panel.Report,report=ReportKind.CashFlow)
    WidgetId.Fire -> copy(panel=Panel.Report,report=ReportKind.Fire,fireDraft=null)
    WidgetId.Latest -> copy(tab = Tab.Journal, panel = null, filters = JournalFilter(), filter = "")
    WidgetId.Planned -> copy(panel = Panel.Planned)
    WidgetId.Subscriptions -> copy(panel = Panel.Bills)
    WidgetId.Budget -> copy(panel = Panel.Budget)
    WidgetId.Goals -> copy(panel = Panel.Goals)
    WidgetId.Trackers -> copy(panel = Panel.Trackers)
    else -> copy(panel = Panel.WidgetDetail, widgetDetail = id)
}

@Composable
internal fun WidgetCard(placement: WidgetPlacement, ledger: Ledger, month: MonthView,
    modifier: Modifier, model: LabModel) {
    val s = style
    val data = remember(placement, ledger, month, s.english) { ledger.widget(placement, month, s.english) }
    Column(modifier.heightIn(min = if (placement.rows > 1) 216.dp else 124.dp)
        .testTag("widget-${placement.id.key}").motionClick { model.update { openWidget(placement.id) } }
        .clip(RoundedCornerShape(20.dp)).background(s.card).padding(LajurSpacing.space(15)),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))) {
            LajurIcon(placement.id.icon(),s.blue,Modifier.size(18.dp))
            Label(s.widgetName(placement.id),13,true,modifier=Modifier.weight(1f))
            ChoiceChevron()
        }
        data.amount?.let { FittedRollingMoney(it, if (placement.width > 1) 26 else 18,
            signed=placement.id==WidgetId.Planned || placement.id==WidgetId.CashFlow) }
        Label(data.description, 12, color = s.muted)
        val count=if(placement.rows>1) 5 else 2
        if(data.rows.isNotEmpty()) {
            val tones=listOf(s.blue,s.green,s.chartAmber,s.muted)
            if(data.rows.all { it.amount>=0 }) RatioRail(data.rows.mapIndexed { i,r ->
                r.amount.toDouble() to (r.color?.let { pigment(it) } ?: tones[i%tones.size])
            })
        }
        data.rows.take(count).forEachIndexed { index,row ->
            ValuePair(s.money(row.amount),Modifier.fillMaxWidth().componentEntrance(2+index),size=12) {
                Label(row.title,12,true,lines=2)
            }
        }
        if(data.rows.size>count) Label("+"+(data.rows.size-count)+s(" lainnya"," more"),11,color=s.muted)
    }
}

private fun WidgetId.icon()=when(this) {
    WidgetId.Spending -> LajurGlyph.Chart
    WidgetId.Budget,WidgetId.Goals,WidgetId.CategoryTracker -> LajurGlyph.Target
    WidgetId.Subscriptions -> LajurGlyph.Repeat
    WidgetId.Latest -> LajurGlyph.List
    WidgetId.Planned -> LajurGlyph.Calendar
    WidgetId.Credit,WidgetId.CashAccounts,WidgetId.NetWorth -> LajurGlyph.Wallet
    WidgetId.Tags -> LajurGlyph.Tag
    WidgetId.Pace,WidgetId.Trackers -> LajurGlyph.Gauge
    WidgetId.CashFlow -> LajurGlyph.Transfer
    else -> LajurGlyph.Chart
}

@Composable
internal fun WidgetDetail(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val id = requireNotNull(session.widgetDetail)
    val placement = session.widgets.firstOrNull { it.id == id } ?: WidgetPlacement(id)
    val data = ledger.widget(placement, ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)], s.english)
    RevealItem(0) {
        Column(verticalArrangement = Arrangement.spacedBy(LajurSpacing.space(5))) {
            data.amount?.let { FittedRollingMoney(it, 30, signed = id == WidgetId.Planned || id == WidgetId.CashFlow) }
            Label(data.description, 13, color = s.muted)
        }
    }
    if (id == WidgetId.NetWorth) RevealItem(1) {
        Trend(ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)], Modifier.fillMaxWidth().height(160.dp))
    }
    data.rows.forEachIndexed { index, row ->
        val filter = when (id) {
            WidgetId.Tags -> ledger.catalog.tags.firstOrNull { it.id == row.sourceId }?.let { JournalFilter(tagId = it.id, monthOnly = true, kind=Kind.Expense, cashOnly=true) }
            WidgetId.CategoryTracker, WidgetId.Spending -> ledger.categories.firstOrNull { it.id == row.sourceId }?.let { JournalFilter(categoryId = it.id, monthOnly = true, kind=Kind.Expense, cashOnly=true) }
            WidgetId.CashAccounts -> ledger.accounts.firstOrNull { it.id == row.sourceId }?.let { JournalFilter(accountId = it.id) }
            else -> null
        }
        RevealItem(index + 1) {
            CatalogGroup {
                CatalogRow(row.title, amount = row.amount, tint = row.color?.let(::pigment),
                    open = filter?.let { selected -> { model.update { copy(panel = null, tab = Tab.Journal, filter = "", filters = selected) } } })
            }
        }
    }
    if (id == WidgetId.CategoryTracker || id == WidgetId.Taxes) {
        Action(s("Atur widget", "Configure widget"), Modifier.fillMaxWidth(), primary = true) {
            model.update { copy(panel = Panel.WidgetLayout, widgetDraft = widgets) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ColumnScope.WidgetLayoutEditor(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val draft = session.widgetDraft ?: session.widgets
    var expanded by remember { mutableStateOf<WidgetId?>(null) }
    fun edit(transform: (List<WidgetPlacement>) -> List<WidgetPlacement>) = model.update {
        if (panel != Panel.WidgetLayout) this else copy(widgetDraft = transform(widgetDraft ?: widgets))
    }
    fun update(id: WidgetId, transform: (WidgetPlacement) -> WidgetPlacement) = edit { rows ->
        rows.map { if (it.id == id) transform(it) else it }
    }
    fun move(id: WidgetId, by: Int) = edit { rows ->
        val from = rows.indexOfFirst { it.id == id }
        val to = from + by
        if (from < 0 || to !in rows.indices) rows else rows.toMutableList().apply { add(to, removeAt(from)) }
    }
    val state=rememberLazyListState()
    val scope=rememberCoroutineScope()
    val reduced=LocalReducedMotion.current
    var browse by remember { mutableStateOf(false) }
    val available=WidgetId.entries.filter { id -> draft.none { it.id==id } }
    val paired=usePairedWidgets()
    var search by remember { mutableStateOf("") }
    LaunchedEffect(search) { if (browse) state.scrollToItem(0) }
    val term = search.trim()
    val matches = if (!browse || term.isEmpty()) available
        else available.filter { s.widgetName(it).contains(term,true) }
    fun switch(toBrowse:Boolean) {
        browse=toBrowse
        search=""
        scope.launch { state.scrollToItem(0) }
    }
    ChoiceSegments(listOf(s("Aktif","Active")+" · "+draft.size, s("Tambah","Add")+" · "+available.size),
        if (browse) 1 else 0, { if (it == 0) "layout-active" else "layout-browse" },
        inverse = true, role = Role.Tab) { switch(it == 1) }
    if (browse) SearchEntry(search,s("Cari widget","Find widget"),"layout-search") { search=it }
    LazyColumn(Modifier.softEdges(state,s.popup).weight(1f,fill=false).fillMaxWidth().testTag("layout-list"),state=state,
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.control),contentPadding=PaddingValues(bottom=LajurSpacing.related)) {
        if (browse) {
            if (matches.isEmpty()) item("empty") {
                Label(if(available.isEmpty()) s("Semua widget sudah aktif.","All widgets are active.")
                    else s("Tidak ada hasil.","No matches."),13,color=s.muted)
            }
            items(matches,key={ "add-"+it.key }) { id ->
                CatalogGroup {
                    CatalogRow(s.widgetName(id),glyph=LajurGlyph.Plus,modifier=Modifier.testTag("add-widget-"+id.key),open={
                        edit { rows -> if (rows.any { it.id==id }) rows else rows+WidgetPlacement(id) }
                        expanded=id
                        browse=false
                        search=""
                        scope.launch {
                            withFrameNanos { }
                            state.scrollToItem(draft.size+1)
                        }
                    })
                }
            }
        } else {
            item("overview") {
                val rows=dashboardRows(draft,paired)
                if (rows.isEmpty()) Label(s("Tambahkan widget untuk mengisi dasbor.","Add widgets to fill your dashboard."),13,color=s.muted)
                else Column(Modifier.fillMaxWidth().testTag("layout-preview").resizeForContent(),
                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                    val month=ledger.months[session.offset]
                    Label(s("Pratinjau","Preview")+"  ·  "+s.month(month.month),12,true,s.muted,Modifier.padding(vertical=LajurSpacing.space(5)))
                    rows.forEach { row ->
                        val pairedRow = row.size > 1
                        val width = Modifier.fillMaxWidth()
                        Row(if (pairedRow) width.height(IntrinsicSize.Min) else width,
                            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                            row.forEach { p ->
                                val active=expanded==p.id
                                val slot = Modifier.weight(1f)
                                Box((if (pairedRow) slot.fillMaxHeight() else slot).heightIn(min=if (p.rows>1) 74.dp else 48.dp)
                                    .testTag("layout-preview-"+p.id.key)
                                    .motionClick {
                                        expanded=p.id
                                        val position=draft.indexOfFirst { it.id==p.id }+1
                                        scope.launch { if(reduced) state.scrollToItem(position) else state.animateScrollToItem(position) }
                                    }.choiceFill(if(active)s.blue.copy(.16f) else s.field,RoundedCornerShape(14.dp))
                                    .padding(LajurSpacing.related),contentAlignment=Alignment.Center) {
                                    Column(Modifier.fillMaxWidth().padding(LajurSpacing.space(3)),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                                            LajurIcon(p.id.icon(),if(p.id==WidgetId.Spending)s.red else s.blue,Modifier.size(16.dp))
                                            Label(s.widgetName(p.id),11,true,if(active)s.blue else s.muted)
                                        }
                                        if(p.id==WidgetId.Balance) Trend(month,Modifier.fillMaxWidth().height(34.dp))
                                        else if(p.id==WidgetId.Latest) month.entries.firstOrNull()?.let {
                                            Label(it.note.ifBlank { it.category.name },13,true,lines=1)
                                        }
                                        else {
                                            val data=remember(p,ledger,month,s.english) { ledger.widget(p,month,s.english) }
                                            data.amount?.let { Label(s.money(it),14,true) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            itemsIndexed(draft,key={ _,p -> p.id.key }) { index,placement ->
                val id=placement.id
                val label=s.widgetName(id)
                val isOpen=expanded==id
                Column(Modifier.fillMaxWidth().then(if(reduced) Modifier else Modifier.animateItem(
                    fadeInSpec=androidx.compose.animation.core.tween(Motion.ChoiceDuration),
                    placementSpec=androidx.compose.animation.core.spring(Motion.TravelDamping,Motion.LayoutStiffness),
                    fadeOutSpec=androidx.compose.animation.core.tween(Motion.DestinationExit)))
                    .clip(RoundedCornerShape(18.dp)).background(s.field).resizeForContent()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.compact),verticalAlignment=Alignment.CenterVertically) {
                        Box(Modifier.padding(start=6.dp,end=4.dp)) { Badge(id.icon()) }
                        Column(Modifier.weight(1f).heightIn(min=62.dp).testTag("configure-"+id.key)
                            .semantics { stateDescription=if(isOpen)s("Terbuka","Expanded") else s("Tertutup","Collapsed") }
                            .motionClick { expanded=if(isOpen)null else id }.padding(horizontal=6.dp,vertical=7.dp),
                            verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption,Alignment.CenterVertically)) {
                            Label(label,13,true)
                            Label(if(isOpen)s("Tutup rincian","Hide details") else
                                "${placement.width} × ${placement.rows}  ·  "+s("Sesuaikan","Customize"),11,color=s.muted)
                        }
                        for(step in listOf(-1,1)) {
                            val up=step<0
                            Action(if(up)"↑" else "↓",Modifier.width(48.dp)
                                .testTag((if(up)"up-" else "down-")+id.key)
                                .semantics { contentDescription=(if(up)s("Naikkan ","Move up ") else s("Turunkan ","Move down "))+label },
                                enabled=index+step in draft.indices) { move(id,step) }
                        }
                    }
                    if(isOpen) Column(Modifier.padding(horizontal=12.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                        Label(s("Ukuran", "Size"), 12, color = s.muted)
                        val sizes = placement.id.widths.sorted().map { it to 1 } +
                            (if (placement.id.tall) listOf(1 to 2) else emptyList())
                        ChoiceSegments(sizes.map { (w,h) -> "$w × $h" },
                            sizes.indexOf(placement.width to placement.rows), { "widget-size-${id.key}-$it" },
                            inverse=true, separated=true) { index ->
                            val (width, rows) = sizes[index]
                            update(placement.id) { it.copy(width=width, rows=rows) }
                        }
                        if (placement.id == WidgetId.CategoryTracker || placement.id == WidgetId.Taxes) {
                            Label(s("Kategori", "Categories"), 12, true, s.muted)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(LajurSpacing.compact), verticalArrangement = Arrangement.spacedBy(LajurSpacing.compact)) {
                                ledger.categories.filterNot { it.icon.startsWith("arrow-swap") }.forEach { category ->
                                    ChoiceCheck(category.name, category.id in placement.categoryIds) {
                                        update(placement.id) { row -> row.copy(categoryIds = if (category.id in row.categoryIds)
                                            row.categoryIds - category.id else row.categoryIds + category.id) }
                                    }
                                }
                            }
                        }
                        if (placement.id == WidgetId.Taxes) {
                            val periods = listOf(3,6,12)
                            ChoiceSegments(periods.map { it.toString()+s(" bln"," mo") },
                                periods.indexOf(placement.months), { "widget-months-${periods[it]}" },
                                inverse=true, separated=true) { index ->
                                update(placement.id) { it.copy(months = periods[index]) }
                            }
                        }
                        IntentAction(s("Lepas dari dasbor","Remove from home"),Modifier.fillMaxWidth().testTag("remove-widget-"+id.key),
                            ActionIntent.Destructive,true) {
                            edit { rows -> rows.filterNot { it.id==id } }
                            expanded=null
                        }
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Action(s("Reset","Reset"),Modifier.testTag("layout-reset")) {
            edit { defaultWidgets }
            expanded=null
            switch(false)
        }
        Action(s("Simpan susunan","Save layout"),Modifier.weight(1f).testTag("save-layout"),primary=true) {
            model.update { if(panel==Panel.WidgetLayout) copy(widgets=widgetDraft ?: widgets,widgetDraft=null,panel=null) else this }
        }
    }
}
