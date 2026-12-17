package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun Workspace(source: State<Session>, ledger: Ledger, scroll: LazyListState, model: LabModel, renderTab: Tab) {
    val session by remember(source) { derivedStateOf(structuralEqualityPolicy()) { source.value.workspace() } }
    val s = style
    val month = ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)]
    val tab = renderTab
    val reveal = rememberReveal(tab)
    val filter = session.filter
    val filters = session.filters
    val paired = LocalConfiguration.current.screenWidthDp >= 360 && LocalDensity.current.fontScale <= 1.12f
    var refundsOnly by remember(tab, ledger.refunds.isEmpty()) { mutableStateOf(false) }
    val records = remember(ledger, filter, filters, month.month, tab, refundsOnly) {
        if (tab != Tab.Journal) emptyMap()
        else if (!filters.active && !refundsOnly) ledger.journal.groups(filter)
        else ledger.journal.groups(filter).mapValues { (_, rows) -> rows.filter { filters.accepts(it, month.month) && (!refundsOnly || ledger.refundIndex.linked(it.id)) } }
            .filterValues { it.isNotEmpty() }
    }
    LaunchedEffect(filter, filters, refundsOnly) { if (tab == Tab.Journal) scroll.scrollToItem(0) }
    LaunchedEffect(session.saved) { if (session.saved) scroll.scrollToItem(0) }
    val period = @Composable {
        PeriodRail(month, session.offset, ledger.months.lastIndex,
            open = { model.update { copy(panel = Panel.Period) } }) { n -> model.update { copy(offset = n) } }
    }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().testTag("workspace"),
        contentPadding = PaddingValues(top = 5.dp, bottom = 112.dp)) {
        when (tab) {
            Tab.Dashboard -> {
                item("dashboard-heading") {
                    WorkspaceHeading(s("Dasbor", "Dashboard"), period, s("Atur widget", "Customize widgets")) {
                        model.update { copy(panel = Panel.WidgetLayout, widgetDraft = widgets) }
                    }
                }
                if (session.widgets != defaultWidgets) {
                    val rows = dashboardRows(session.widgets, paired)
                    if (rows.isEmpty()) item("no-widgets") {
                        Action(s("Tambahkan widget", "Add widgets"), Modifier.fillMaxWidth()) {
                            model.update { copy(panel = Panel.WidgetLayout, widgetDraft = widgets) }
                        }
                    }
                    rows.forEachIndexed { index, row ->
                        item("widgets-" + row.joinToString("-") { it.id.key }) {
                            Row(Modifier.fillMaxWidth().revealAt(reveal, index).padding(bottom = 12.dp)
                                .height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                row.forEach { placement ->
                                    WidgetCard(placement, ledger, month, Modifier.weight(1f).fillMaxHeight(), model)
                                }
                            }
                        }
                    }
                } else {
                item("hero") {
                    Box(Modifier.revealAt(reveal, 0)) {
                        BalanceFolio(month, ledger, model)
                    }
                }
                item("highlights") {
                    Column(Modifier.revealAt(reveal, 1).padding(top = 12.dp)) {
                        Highlights(month, ledger,
                            onSpending = { model.update { copy(panel = Panel.Report, report = ReportKind.Spending) } },
                            onBills = { model.update { copy(panel = Panel.Bills) } })
                    }
                }
                item("recent") {
                    Column(Modifier.revealAt(reveal, 2).padding(top = 12.dp).fillMaxWidth()
                        .clip(RoundedCornerShape(20.dp)).background(s.card).padding(horizontal = 12.dp, vertical = 8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Label(s("Transaksi terbaru", "Recent activity"), 14, true, modifier = Modifier.weight(1f))
                            BareAction(s("Semua  ›", "See all  ›"), Modifier.testTag("all-transactions")) {
                                model.update { copy(tab = Tab.Journal, filter = "", filters = JournalFilter()) }
                            }
                        }
                        month.entries.firstOrNull()?.let { Label(s.day(it.date) + " " + it.date.year, 11, color = s.muted) }
                        month.entries.take(3).forEachIndexed { index, row ->
                            if (index > 0) Hairline()
                            EntryLine(row, model, refunds=ledger.refundIndex)
                        }
                    }
                }
                }
            }
            Tab.Accounts -> {
                item("account-folio") { Column(Modifier.revealAt(reveal, 0)) {
                    WorkspaceHeading(s("Akun", "Accounts"), null, s("Tambah akun", "Add account"), LajurGlyph.Plus) {
                        model.update { copy(panel = Panel.AccountCreate, saveFailed = false) }
                    }
                    PortfolioFolio(ledger)
                } }
                item("account-title") {
                    Row(Modifier.fillMaxWidth().revealAt(reveal,1).padding(top=12.dp,bottom=4.dp),verticalAlignment=Alignment.CenterVertically) {
                        Label(s("Rekening", "Account list"),15,true,modifier=Modifier.weight(1f))
                        Action(s("Urutkan", "Sort"),Modifier.testTag("account-sort")) {model.update{copy(panel=Panel.AccountSort)}}
                    }
                }
                item("account-rows") {
                    Column(Modifier.clip(RoundedCornerShape(20.dp)).background(s.card).padding(horizontal = 12.dp)) {
                        val sorted=ledger.sortedAccounts(session.accountSort)
                        val roots=ledger.childAccountGroups(null)
                        @Composable fun GroupRows(group:AccountGroup,depth:Int){
                            if(depth>0||group!=roots.firstOrNull())Hairline()
                            CatalogRow(group.name,s("Grup akun","Account group"),ledger.accountGroupBalance(group.id),glyph=LajurGlyph.Group,
                                modifier=Modifier.padding(start=(depth.coerceAtMost(3)*10).dp).testTag("accounts-group-"+group.id),
                                open={model.update{copy(panel=Panel.AccountGroupDetail,selectedAccountGroupId=group.id,accountGroupIssue=null)}})
                            ledger.childAccountGroups(group.id).forEach{GroupRows(it,depth+1)}
                            val members=sorted.filter{it.id in group.accountIds}+ledger.accounts.filter{it.id in group.accountIds&&(ledger.loan(it.id)!=null||ledger.vehicle(it.id)!=null)}
                            members.forEach{account->
                                Hairline();Box(Modifier.padding(start=((depth+1).coerceAtMost(3)*10).dp)){
                                    AccountLine(account,ledger.balances.getValue(account),ledger.catalog.accounts[account.id]){model.update{openGroupedAccount(account,group.id,ledger.loan(account.id)!=null)}}
                                }
                            }
                        }
                        roots.forEach{GroupRows(it,0)}
                        val ungrouped=sorted.filter{ledger.groupForAccount(it.id)==null}
                        if(roots.isNotEmpty()&&ungrouped.isNotEmpty()){Hairline();Label(s("Tanpa grup","Ungrouped"),12,true,s.muted,modifier=Modifier.padding(top=10.dp))}
                        ungrouped.forEachIndexed { index, account ->
                            if (index > 0) Hairline()
                            AccountLine(account, ledger.balances.getValue(account), ledger.catalog.accounts[account.id]) {
                                model.update { copy(panel = Panel.AccountDetail, selectedAccountId = account.id, groupReturnId=null) }
                            }
                        }
                    }
                }
                item("account-groups") {
                    Card{
                        CatalogRow(s("Grup akun","Account groups"),ledger.catalog.accountGroups.size.toString()+s(" grup"," groups"),glyph=LajurGlyph.Group,
                            modifier=Modifier.testTag("account-groups"),open={model.update{copy(panel=Panel.AccountGroups,selectedAccountGroupId=null,accountGroupIssue=null)}})
                    }
                }
                item("account-navigation") {
                    Column(Modifier.revealAt(reveal, 2)) {
                        Section(s("Akun & aset lainnya", "Accounts & assets"), Modifier.padding(top = 16.dp, bottom = 8.dp))
                        MenuGroup(FeatureRoute.entries.filter { it.family == FeatureFamily.Assets && it != FeatureRoute.AccountList }, model)
                    }
                }
            }
            Tab.Journal -> {
                item("journal-filters") {
                    Column(Modifier.revealAt(reveal, 0)) {
                    WorkspaceHeading(s("Transaksi", "Transactions"), period, s("Filter jurnal", "Journal filters")) {
                        model.update { copy(panel = Panel.Filters) }
                    }
                    CashSummary(month)
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f)) {
                            Field(filter, s("Cari transaksi", "Search transactions"), "search") {
                                model.update { copy(filter = it.take(100)) }
                            }
                        }
                        if (filter.isNotEmpty()) {
                            BareAction("×", Modifier.semantics { contentDescription = s("Hapus pencarian", "Clear search") }) {
                                model.update { copy(filter = "") }
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Action(if (filters.active) s("Filter aktif", "Filter active") else s("Filter", "Filters"),
                            Modifier.weight(1f).testTag("journal-filters"), primary = filters.active) {
                            model.update { copy(panel = Panel.Filters) }
                        }
                        Action(s("Terencana", "Planned"), Modifier.weight(1f).testTag("journal-planned")) {
                            model.update { copy(panel = Panel.Planned) }
                        }
                    }
                    if (ledger.refunds.isNotEmpty()) {
                        BareAction(if (refundsOnly) s("Tampilkan semua transaksi","Show all transactions")
                            else s("Hanya pengembalian","Refunds only"),
                            Modifier.testTag("journal-refunds").semantics { selected=refundsOnly }) { refundsOnly=!refundsOnly }
                    }
                    if (session.saved || session.canUndo) Row(Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically) {
                        if (session.saved) Label(s("Perubahan diterapkan", "Changes applied"),
                            12, true, s.green,
                            Modifier.weight(1f).testTag("saved").semantics { liveRegion = LiveRegionMode.Polite })
                        else Spacer(Modifier.weight(1f))
                        if (session.canUndo) BareAction(s("Urungkan", "Undo"), Modifier.testTag("undo")) { model.undo() }
                    }
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        val scope = if (filters.monthOnly) s.month(month.month) else s("semua bulan","all months")
                        Label(records.values.sumOf { it.size }.toString()+s(" catatan · "," entries · ")+scope,
                            12,color=s.muted,modifier=Modifier.weight(1f))
                        if (!refundsOnly && records.isNotEmpty()) BareAction(s("Pilih","Select"),Modifier.testTag("journal-select")) {
                            model.update { copy(panel=Panel.Batch,saveFailed=false,saved=false) }
                        }
                    }
                    }
                }
                val upcoming=upcomingRows(ledger,session.showUpcoming,filter,filters)
                if(!refundsOnly && upcoming.isNotEmpty())item("upcoming"){
                    val next=upcoming.first()
                    Column(Modifier.fillMaxWidth().padding(top=4.dp,bottom=6.dp).clip(RoundedCornerShape(18.dp)).background(s.card)){
                        CatalogRow(s("Mendatang","Upcoming"),upcoming.size.toString()+s(" terencana · "," planned · ")+s.day(next.date),
                            glyph=LajurGlyph.Calendar,modifier=Modifier.testTag("journal-upcoming"),open={model.update{copy(panel=Panel.Planned)}})
                    }
                }
                if (records.isEmpty()) item("empty") {
                    Label(s("Tidak ada transaksi yang cocok", "No matching transactions"), modifier = Modifier.padding(top = 24.dp))
                    BareAction(s("Hapus pencarian", "Clear search")) { refundsOnly=false; model.update { copy(filter = "", filters = JournalFilter()) } }
                }
                records.entries.forEachIndexed { groupIndex, (date, rows) ->
                    item(date.toString(), "day") {
                        Row(Modifier.revealAt(reveal, groupIndex + 1).fillMaxWidth().padding(top = 14.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Label(s.day(date) + " " + date.year, 12, true, s.muted, Modifier.semantics { heading() })
                            Box(Modifier.weight(1f)) { Hairline() }
                        }
                    }
                    itemsIndexed(rows, key = { _, it -> it.id }, contentType = { _, _ -> "entry" }) { index, e ->
                        val shape = RoundedCornerShape(topStart = if (index == 0) 16.dp else 0.dp,
                            topEnd = if (index == 0) 16.dp else 0.dp,
                            bottomStart = if (index == rows.lastIndex) 16.dp else 0.dp,
                            bottomEnd = if (index == rows.lastIndex) 16.dp else 0.dp)
                        Column(Modifier.revealAt(reveal, groupIndex + index + 2).clip(shape).background(s.card)
                            .padding(horizontal = 11.dp)) {
                            EntryLine(e, model, refunds=ledger.refundIndex)
                            if (index != rows.lastIndex) Hairline()
                        }
                    }
                }
            }
            Tab.Analysis -> {
                item("analysis-period") {
                    WorkspaceHeading(s("Analitik", "Analytics"), period, s("Pilih periode", "Select period"), LajurGlyph.Calendar) {
                        model.update { copy(panel = Panel.Period) }
                    }
                }
                item("cashflow") { Box(Modifier.revealAt(reveal, 1)) { CashFlow(month, ledger) } }
                item("analysis-reports") {
                    Column(Modifier.revealAt(reveal, 2)) {
                        Section(s("Laporan keuangan", "Financial reports"), Modifier.padding(top = 18.dp, bottom = 8.dp))
                        CatalogGroup { ReportKind.entries.forEachIndexed { index, report ->
                            if (index > 0) SheetRule()
                            CatalogRow(s.reportName(report), s.reportDescription(report), open = {
                                model.update { copy(panel = Panel.Report, report = report) }
                            })
                        } }
                    }
                }
            }
        }
    }
}

internal data class WorkspaceState(val tab: Tab, val offset: Int, val filter: String, val saved: Boolean,
    val filters: JournalFilter, val widgets: List<WidgetPlacement>, val canUndo: Boolean, val accountSort: AccountSort,val showUpcoming:Boolean)

internal fun Session.workspace(): WorkspaceState =
    WorkspaceState(tab, offset, filter, tab == Tab.Journal && saved, filters, widgets, undoLedger != null, accountSort,general.showUpcoming)

@Composable
private fun PageTitle(value: String) {
    Label(value, 24, true, modifier = Modifier.semantics { heading() })
}

@Composable
private fun Section(value: String, modifier: Modifier = Modifier) {
    Label(value, 17, true, modifier = modifier.semantics { heading() })
}

@Composable
private fun BareAction(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, action: () -> Unit) {
    Box(modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).clip(CircleShape)
        .motionClick(enabled = enabled, onClick = action).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) {
        Label(text, 13, true, if (enabled) style.text else style.muted)
    }
}

@Composable
internal fun WorkspaceHeading(title: String, period: (@Composable () -> Unit)? = null,
    actionLabel: String, glyph: LajurGlyph = LajurGlyph.Sliders, action: () -> Unit) {
    val s = style
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 12.dp)) {
        val wide = maxWidth >= 330.dp && LocalDensity.current.fontScale <= 1.12f
        @Composable fun Tool() {
            Box(Modifier.size(48.dp).motionClick(onClick = action)
                .semantics { contentDescription = actionLabel }, contentAlignment = Alignment.Center) {
                Box(Modifier.size(36.dp).background(s.card, CircleShape), contentAlignment = Alignment.Center) {
                    LajurIcon(glyph, s.text)
                }
            }
        }
        if (wide || period == null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            Label(title, 20, true, modifier = Modifier.weight(1f).semantics { heading() })
            period?.invoke()
            Tool()
        } else Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label(title, 20, true, modifier = Modifier.weight(1f).semantics { heading() })
                Tool()
            }
            period?.invoke()
        }
    }
}

@Composable
private fun PeriodRail(month: MonthView, offset: Int, last: Int, open: () -> Unit, change: (Int) -> Unit) {
    val s = style
    Row(Modifier.clip(CircleShape).background(s.card), verticalAlignment = Alignment.CenterVertically) {
        BareAction("‹", Modifier.semantics { contentDescription = s("Bulan sebelumnya", "Previous month") },
            offset < last) { change(offset + 1) }
        Box(Modifier.heightIn(min = 48.dp).motionClick(onClick = open).testTag("period-picker"),
            contentAlignment = Alignment.Center) {
            Label(s.month(month.month), 11, true)
        }
        BareAction("›", Modifier.semantics { contentDescription = s("Bulan berikutnya", "Next month") },
            offset > 0) { change(offset - 1) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BalanceFolio(month: MonthView, ledger: Ledger, model: LabModel) {
    val s = style
    val delta = month.closing - month.opening
    val deltaInk = if (delta < 0) s.red else if (delta > 0) s.green else s.muted
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card).padding(15.dp)
        .heightIn(min = 180.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label(s("Tren saldo", "Balance trend"), 14, true, modifier = Modifier.weight(1f).semantics { heading() })
            BareAction("⚙", Modifier.testTag("balance-config")) {
                model.update { copy(panel = Panel.WidgetLayout, widgetDraft = widgets) }
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).testTag("balance")
            .motionClick { model.update { copy(panel = Panel.Trend) } }) {
            RollingMoney(month.closing, 30)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RollingMoney(delta, 12, deltaInk, signed = true)
                Label(s("sejak awal bulan", "since month start"), 11, color = s.muted)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            listOf(s("Total", "Total"), s("Akun", "Accounts"), s("Portofolio", "Portfolio")).forEachIndexed { index, name ->
                Box(Modifier.weight(1f).heightIn(min = 32.dp).clip(CircleShape)
                    .background(if (index == 0) s.field else s.canvas.copy(.48f)).motionClick {
                        model.update { when(index) {
                            0 -> copy(panel = Panel.Trend)
                            1 -> copy(tab = Tab.Accounts)
                            else -> openFeature(FeatureRoute.Investments)
                        } }
                    }, contentAlignment = Alignment.Center) { Label(name, 11, index == 0) }
            }
        }
        Trend(month, Modifier.fillMaxWidth().height(68.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Label(s.day(month.points.first().date), 11, color = s.muted)
            Label(s("Detail tren  ›", "Explore trend  ›"), 11, true,
                modifier = Modifier.motionClick { model.update { copy(panel = Panel.Trend) } }.padding(4.dp))
        }
    }
}

@Composable
private fun Highlights(month: MonthView, ledger: Ledger, onSpending: () -> Unit, onBills: () -> Unit) {
    val s = style
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val pair = maxWidth >= 328.dp && LocalDensity.current.fontScale <= 1.12f
        @Composable fun Expenses(mod: Modifier) {
            Insight(mod.testTag("insight-spending"), s("Pengeluaran", "Spending"), month.expense, onSpending) {
                val previous = ledger.months.firstOrNull { it.month == month.month.minusMonths(1) }?.expense
                val delta = previous?.takeIf { it > 0 }?.let { (month.expense - it).toDouble() * 100 / it }
                Label(delta?.let { String.format(java.util.Locale.ROOT, "%+.1f%%", it) + s(" vs sebelumnya", " vs previous") }
                    ?: s("Periode terpilih", "Selected period"), 10, color = s.muted)
                Box(Modifier.fillMaxWidth().height(78.dp), contentAlignment = Alignment.Center) {
                    SpendingDonut(month, Modifier.size(72.dp))
                }
                val top = month.spending.firstOrNull()
                if (top != null) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(pigment(top.first.color), CircleShape))
                    Label(top.first.name, 10, color = s.muted, modifier = Modifier.weight(1f).padding(start = 4.dp))
                    Label(((top.second.toDouble() / month.expense.coerceAtLeast(1)) * 100).toInt().toString() + "%", 10, color = s.muted)
                }
                Label(s("Rincian kategori  ›", "Category detail  ›"), 11, true)
            }
        }
        @Composable fun Bills(mod: Modifier) {
            Insight(mod.testTag("insight-bills"), s("Biaya berulang", "Recurring bills"), ledger.bills.monthly(), onBills) {
                Label(s("${ledger.activeBills().count{it.direction==Kind.Expense}} aktif", "${ledger.activeBills().count{it.direction==Kind.Expense}} active") + " · " +
                    s.money(ledger.bills.yearly()) + s("/thn", "/yr"), 10, color = s.muted)
                val days = ledger.activeBills().filter{it.direction==Kind.Expense}.mapNotNull { it.due?.dayOfMonth }.toSet()
                Column(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    repeat(2) { r -> Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        repeat(15) { c -> Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(2.dp))
                            .background(if (r * 15 + c + 1 in days) s.text else s.field)) }
                    } }
                }
                ledger.activeBills().filter{it.direction==Kind.Expense&&it.due!=null}.minByOrNull { requireNotNull(it.due) }?.let { bill ->
                    Label(s("Berikutnya", "Next due"), 10, color = s.muted)
                    Label(bill.name, 12, true)
                    Label(s.day(requireNotNull(bill.due)) + " · " + (bill.expectedAmount?.let{s.money(it)}?:s("Belum ditentukan","Not set")), 10, color = s.muted)
                }
                Spacer(Modifier.weight(1f))
                Label(s("Lihat pembayaran  ›", "View schedule  ›"), 11, true)
            }
        }
        if (pair) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Expenses(Modifier.weight(1f).fillMaxHeight())
            Bills(Modifier.weight(1f).fillMaxHeight())
        } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Expenses(Modifier.fillMaxWidth())
            Bills(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Insight(modifier: Modifier, title: String, amount: Long, open: () -> Unit,
    body: @Composable ColumnScope.() -> Unit) {
    Column(modifier.heightIn(min = 208.dp).motionClick(onClick = open)
        .clip(RoundedCornerShape(20.dp)).background(style.card).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label(title, 12, true, modifier = Modifier.weight(1f))
            ChoiceChevron()
        }
        RollingMoney(amount, 19)
        body()
    }
}

@Composable
internal fun SpendingDonut(month: MonthView, modifier: Modifier) {
    val s = style
    val progress = rememberReveal(month.month, 540)
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize().padding(4.dp)) {
            val stroke = 8.dp.toPx()
            val diameter = size.minDimension - stroke
            val top = Offset((size.width - diameter) / 2, (size.height - diameter) / 2)
            val arc = Size(diameter, diameter)
            drawArc(s.field, 0f, 360f, false, top, arc, style = Stroke(stroke))
            var start = -90f
            month.spending.forEach { (category, amount) ->
                val sweep = (amount.toDouble() / month.expense.coerceAtLeast(1) * 360).toFloat()
                val gap = minOf(3f, sweep * .19f)
                drawArc(pigment(category.color), start + gap / 2f, (sweep - gap).coerceAtLeast(0f) *
                    Motion.smooth(progress.value), false, top, arc,
                    style = Stroke(stroke, cap = StrokeCap.Round))
                start += sweep
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Label(month.spending.size.toString(), 16, true)
            Label(s("kategori", "categories"), 8, color = s.muted)
        }
    }
}

@Composable
private fun PortfolioFolio(ledger: Ledger) {
    val s = style
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
        .background(s.card).padding(14.dp)) {
        Label(s("Portofolio akun", "Account portfolio"), 13, true)
        RollingMoney(ledger.balances.values.sum(), 31)
        Spacer(Modifier.height(11.dp))
        // Positive balances alone form this bar; liabilities remain in the net headline and account rows.
        val positive = remember(ledger) { ledger.accounts.filter { ledger.balances.getValue(it) > 0 } }
        if (positive.isNotEmpty()) {
            val total = remember(ledger, positive) { positive.sumOf { ledger.balances.getValue(it) } }
            Canvas(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape)
                .semantics { contentDescription = s("Komposisi saldo positif", "Positive balance composition") }) {
                var start = 0f
                positive.forEach { account ->
                    val width = (ledger.balances.getValue(account).toDouble() / total * size.width).toFloat()
                    drawRect(pigment(account.color), Offset(start, 0f), Size(width, size.height))
                    start += width
                }
            }
        }
        Label(s("${ledger.accounts.size} akun", "${ledger.accounts.size} accounts"), 11, color = s.muted,
            modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun AccountLine(account: Account, balance: Long, info: AccountInfo?, open: () -> Unit) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(13.dp))
        .testTag("account-"+account.id).motionClick(onClick = open).padding(horizontal = 3.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        AccountMark(account)
        Column(Modifier.weight(1f)) { Label(account.name,13,true);Label(s.accountKind(info?.kind),11,color=s.muted) }
        AmountColumn(s.money(balance))
    }
}

@Composable
private fun CashFlow(month: MonthView, ledger: Ledger) {
    val s = style
    val net = month.income - month.expense
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card).padding(14.dp)) {
        Label(s("Arus kas bersih", "Net cash flow"), 12, true, s.muted)
        RollingMoney(net, 30, if (net < 0) s.red else s.text, signed = true)
        Label(s("Tanpa transfer dan koreksi saldo", "Excludes transfers and balance corrections"), 11, color = s.muted)
        Spacer(Modifier.height(12.dp))
        MonthlyBars(ledger, month)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Label(s("● Pemasukan", "● Income"), 11, color = s.green)
            Label(s("● Pengeluaran", "● Expenses"), 11, color = s.red)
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
    Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).height(6.dp).clip(CircleShape).background(s.field)) {
        val ratio = (amount.toDouble() / cap).toFloat().coerceIn(0f, 1f)
        val reduced = LocalReducedMotion.current
        val fraction = animateFloatAsState(ratio, if (reduced) snap() else spring(.86f, 350f), label = "Cash flow bar")
        Canvas(Modifier.fillMaxSize()) { drawRect(tint, size = Size(size.width * fraction.value.coerceIn(0f, 1f), size.height)) }
    }
}

@Composable
private fun CategoryLine(category: Category, amount: Long, total: Long) {
    val tone = pigment(category.color)
    Row(Modifier.fillMaxWidth().heightIn(min = 51.dp).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Entity(category)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(category.name, 12, true)
            if (total > 0) Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(style.field)) {
                Box(Modifier.fillMaxWidth((amount.toDouble() / total).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(tone))
            }
        }
        AmountColumn(style.money(amount))
    }
    Hairline()
}

@Composable
internal fun Hairline() {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(style.text.copy(alpha = .09f)))
}

@Composable
private fun AmountColumn(amount: String, ink: Color = style.text) {
    Label(amount, 13, true, ink, align = TextAlign.End)
}

@Composable
internal fun EntryLine(e: Entry, model: LabModel, origin: Panel? = null, refunds: RefundIndex? = null) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = 53.dp).clip(RoundedCornerShape(9.dp))
        .motionClick { model.update { copy(panel = Panel.Receipt, receipt = e, receiptOrigin = origin) } }.padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Entity(e.category)
        Column(Modifier.weight(1f)) {
            Label(e.note.ifEmpty { e.category.name }, 13, true)
            Label(e.account.name, 11, color = s.muted)
            if (refunds != null && refunds.linked(e.id)) {
                val net = refunds.net(e).signed
                Label(if (net == e.signed) s("Pengembalian ditangguhkan","Refund paused")
                    else s("Bersih ","Net ")+s.money(net,true), 12, color=s.muted,
                    modifier=Modifier.testTag("journal-net-"+e.id))
            }
        }
        AmountColumn(s.money(e.signed, true), if (!e.isCashFlow) s.muted else if (e.signed > 0) s.green else s.text)
    }
}

@Composable
internal fun Trend(month: MonthView, modifier: Modifier, selected: Int = month.points.lastIndex) {
    val points = month.points
    val s = style
    val description = s.day(points[selected].date) + ": " + s.money(points[selected].value)
    val reduced = LocalReducedMotion.current
    val chartReveal = rememberReveal(month.month, 300)
    val visualSelection = animateFloatAsState(selected.toFloat(),
        if (reduced) snap() else spring(.90f, 500f), label = "Trend marker")
    Spacer(modifier.semantics { contentDescription = description }.padding(6.dp).drawWithCache {
        val low = points.minOf { it.value }
        val range = points.maxOf { it.value } - low
        val coords = points.mapIndexed { index, point ->
            val x = size.width * index / maxOf(1, points.lastIndex)
            val y = if (range == 0L) size.height / 2 else size.height * (1f - (point.value - low).toFloat() / range)
            Offset(x, y)
        }
        // Ordinates equal the observations; no invented extrema between dates.
        val path = Path().apply {
            moveTo(coords[0].x, coords[0].y)
            for (index in 1..coords.lastIndex) {
                val a = coords[index - 1]
                val b = coords[index]
                val mid = (a.x + b.x) / 2
                cubicTo(mid, a.y, mid, b.y, b.x, b.y)
            }
        }
        val line = Stroke(2.35.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        val outer = 4.dp.toPx()
        val inner = 1.6.dp.toPx()
        val area = Path().apply {
            addPath(path)
            lineTo(coords.last().x, size.height)
            lineTo(coords.first().x, size.height)
            close()
        }
        val wash = Brush.verticalGradient(listOf(s.blue.copy(.16f), s.blue.copy(.02f)))
        onDrawBehind {
            // Reveal the observed path rather than synthesizing intermediate financial data.
            val visible = Motion.smooth(chartReveal.value)
            clipRect(right = size.width * visible + outer) {
                if (coords.size > 1) drawPath(area, wash)
                drawPath(path, s.blue, style = line)
            }
            val v = visualSelection.value.coerceIn(0f, coords.lastIndex.toFloat())
            val index = v.toInt()
            val ratio = v - index
            val a = coords[index]
            val b = coords[(index + 1).coerceAtMost(coords.lastIndex)]
            // Match the cubic used for the drawn series: the x controls are both midpoint.
            val t = ratio
            val u = 1f - t
            val middle = (a.x + b.x) / 2f
            val dot = Offset(u*u*u*a.x + 3*u*u*t*middle + 3*u*t*t*middle + t*t*t*b.x,
                u*u*u*a.y + 3*u*u*t*a.y + 3*u*t*t*b.y + t*t*t*b.y)
            val markerAlpha = Motion.smooth((visible - .70f) / .30f)
            drawCircle(s.blue.copy(alpha = markerAlpha), outer, dot)
            drawCircle(s.card.copy(alpha = markerAlpha), inner, dot)
        }
    })
}
