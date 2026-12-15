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
internal fun Workspace(source: State<Session>, ledger: Ledger, scroll: LazyListState, model: LabModel) {
    val session by remember(source) { derivedStateOf(structuralEqualityPolicy()) { source.value.workspace() } }
    val s = style
    val month = ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)]
    val tab = session.tab
    val reveal = rememberReveal(tab)
    val filter = session.filter
    val filters = session.filters
    val paired = LocalConfiguration.current.screenWidthDp >= 360 && LocalDensity.current.fontScale <= 1.12f
    val records = remember(ledger, filter, filters, month.month, tab) {
        if (tab != Tab.Journal) emptyMap()
        else if (!filters.active) ledger.journal.groups(filter)
        else ledger.journal.groups(filter).mapValues { (_, rows) -> rows.filter { filters.accepts(it, month.month) } }
            .filterValues { it.isNotEmpty() }
    }
    LaunchedEffect(filter, filters) { if (tab == Tab.Journal) scroll.scrollToItem(0) }
    LaunchedEffect(session.saved) { if (session.saved) scroll.scrollToItem(0) }
    val period = @Composable {
        PeriodRail(month, session.offset, ledger.months.lastIndex) { n -> model.update { copy(offset = n) } }
    }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().testTag("workspace"),
        contentPadding = PaddingValues(top = 5.dp, bottom = 112.dp)) {
        when (tab) {
            Tab.Dashboard -> {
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
                    Box(Modifier.revealAt(reveal, 0)) { BalanceFolio(month, period) { model.update { copy(panel = Panel.Trend) } } }
                }
                item("highlights") {
                    Column(Modifier.revealAt(reveal, 1)) {
                        Section(s("Ringkasan", "Highlights"), Modifier.padding(top = 18.dp, bottom = 8.dp))
                        Highlights(month, ledger,
                            onSpending = { model.update { copy(tab = Tab.Analysis) } },
                            onBills = { model.update { copy(panel = Panel.Bills) } })
                    }
                }
                item("recent") {
                    Row(Modifier.revealAt(reveal, 2).padding(top = 12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Section(s("Transaksi terbaru", "Recent activity"), Modifier.weight(1f))
                        BareAction(s("Semua  ›", "See all  ›"), Modifier.testTag("all-transactions")) {
                            model.update { copy(tab = Tab.Journal, filter = "", filters = JournalFilter()) }
                        }
                    }
                }
                itemsIndexed(month.entries.take(3), key = { _, it -> it.id }, contentType = { _, _ -> "entry" }) { index, row ->
                    Column(Modifier.revealAt(reveal, index + 3)) {
                        EntryLine(row, model)
                        Hairline()
                    }
                }
                }
            }
            Tab.Accounts -> {
                item("account-folio") { Box(Modifier.revealAt(reveal, 0)) { PortfolioFolio(ledger) } }
                item("account-title") {
                    Section(s("Daftar akun", "Account list"), Modifier.revealAt(reveal, 1).padding(top = 18.dp, bottom = 5.dp))
                }
                itemsIndexed(ledger.accounts, key = { _, it -> it.id }, contentType = { _, _ -> "account" }) { index, account ->
                    Column(Modifier.revealAt(reveal, index + 2)) {
                        AccountLine(account, ledger.balances.getValue(account)) {
                            model.update { copy(tab = Tab.Journal, filter = "", filters = JournalFilter(accountId = account.id)) }
                        }
                    }
                }
            }
            Tab.Journal -> {
                item("journal-filters") {
                    Column(Modifier.revealAt(reveal, 0)) {
                    PageTitle(s("Jurnal transaksi", "Transaction journal"))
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
                    if (session.saved) {
                        Label(s("Simulasi tersimpan sementara", "Simulation saved in memory"), 13, true, s.green,
                            Modifier.padding(top = 8.dp).testTag("saved").semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    Label(records.values.sumOf { it.size }.toString() + s(" catatan · semua bulan", " entries · all months"),
                        12, color = s.muted, modifier = Modifier.padding(top = 12.dp, bottom = 3.dp))
                    }
                }
                if (records.isEmpty()) item("empty") {
                    Label(s("Tidak ada transaksi yang cocok", "No matching transactions"), modifier = Modifier.padding(top = 24.dp))
                    BareAction(s("Hapus pencarian", "Clear search")) { model.update { copy(filter = "", filters = JournalFilter()) } }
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
                        Box(Modifier.revealAt(reveal, groupIndex + index + 2)) { EntryLine(e, model) }
                    }
                }
            }
            Tab.Analysis -> {
                item("analysis-period") {
                    Column(Modifier.revealAt(reveal, 0)) {
                        PageTitle(s("Arus kas", "Cash flow"))
                        Box(Modifier.padding(top = 5.dp, bottom = 14.dp)) { period() }
                    }
                }
                item("cashflow") { Box(Modifier.revealAt(reveal, 1)) { CashFlow(month) } }
                item("spending") {
                    Section(s("Komposisi pengeluaran", "Spending breakdown"), Modifier.revealAt(reveal, 2).padding(top = 18.dp, bottom = 8.dp))
                }
                itemsIndexed(month.spending, key = { _, it -> it.first.id }, contentType = { _, _ -> "category" }) { index, (category, amount) ->
                    Column(Modifier.revealAt(reveal, index + 3)) { CategoryLine(category, amount, month.expense) }
                }
            }
        }
    }
}

internal data class WorkspaceState(val tab: Tab, val offset: Int, val filter: String, val saved: Boolean,
    val filters: JournalFilter, val widgets: List<WidgetPlacement>, val canUndo: Boolean)

internal fun Session.workspace(): WorkspaceState =
    WorkspaceState(tab, offset, filter, tab == Tab.Journal && saved, filters, widgets, undoLedger != null)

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
private fun PeriodRail(month: MonthView, offset: Int, last: Int, change: (Int) -> Unit) {
    val s = style
    Row(Modifier.clip(CircleShape).background(s.field), verticalAlignment = Alignment.CenterVertically) {
        BareAction("‹", Modifier.semantics { contentDescription = s("Bulan sebelumnya", "Previous month") },
            offset < last) { change(offset + 1) }
        Label(s.month(month.month), 12, true, modifier = Modifier.padding(horizontal = 2.dp))
        BareAction("›", Modifier.semantics { contentDescription = s("Bulan berikutnya", "Next month") },
            offset > 0) { change(offset - 1) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BalanceFolio(month: MonthView, period: @Composable () -> Unit, open: () -> Unit) {
    val s = style
    val delta = month.closing - month.opening
    val deltaInk = if (delta < 0) s.red else if (delta > 0) s.green else s.muted
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(s.card).padding(16.dp)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 292.dp && LocalDensity.current.fontScale <= 1.12f
            if (wide) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Label(s("Ringkasan saldo", "Balance overview"), 14, true,
                    modifier = Modifier.weight(1f).semantics { heading() })
                period()
            } else Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(s("Ringkasan saldo", "Balance overview"), 14, true,
                    modifier = Modifier.semantics { heading() })
                period()
            }
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).testTag("balance")
            .motionClick(onClick = open).padding(top = 5.dp, bottom = 3.dp)) {
            RollingMoney(month.closing, 32)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RollingMoney(delta, 12, deltaInk, signed = true)
                Label(s("sejak awal bulan", "since month start"), 12, color = s.muted)
            }
            Spacer(Modifier.height(12.dp))
            Trend(month, Modifier.fillMaxWidth().height(72.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically) {
                Label(s.day(month.points.first().date), 11, color = s.muted)
                Label(s("Detail tren  ↗", "Explore trend  ↗"), 12, true)
            }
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
                Canvas(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(s.field)) {
                    var start = 0f
                    month.spending.forEach { (category, value) ->
                        val width = (value.toDouble() / month.expense.coerceAtLeast(1) * size.width).toFloat()
                        drawRect(pigment(category.color), Offset(start, 0f), Size(width, size.height))
                        start += width
                    }
                }
                Label(month.spending.firstOrNull()?.first?.name ?: s("Per kategori", "By category"), 11, color = s.muted)
            }
        }
        @Composable fun Bills(mod: Modifier) {
            Insight(mod.testTag("insight-bills"), s("Tagihan", "Bills"), ledger.bills.sumOf { it.amount }, onBills) {
                ledger.bills.firstOrNull()?.let { bill ->
                    Label(s.day(bill.due) + " · " + bill.name, 11, color = s.muted)
                }
                if (ledger.bills.size > 1) Label(s("Lihat jadwal  ›", "View schedule  ›"), 11, true)
            }
        }
        if (pair) Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Expenses(Modifier.weight(1f).fillMaxHeight())
            Bills(Modifier.weight(1f).fillMaxHeight())
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Expenses(Modifier.fillMaxWidth())
            Bills(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Insight(modifier: Modifier, title: String, amount: Long, open: () -> Unit,
    body: @Composable ColumnScope.() -> Unit) {
    Column(modifier.heightIn(min = 124.dp).motionClick(onClick = open)
        .clip(RoundedCornerShape(20.dp)).background(style.card).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Label(title, 12, true, style.muted)
        RollingMoney(amount, 18)
        Spacer(Modifier.height(5.dp))
        body()
    }
}

@Composable
private fun PortfolioFolio(ledger: Ledger) {
    val s = style
    PageTitle(s("Portofolio akun", "Account portfolio"))
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).clip(RoundedCornerShape(20.dp))
        .background(s.card).padding(14.dp)) {
        Label(s("Saldo gabungan", "Combined balance"), 12, true, s.muted)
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
private fun AccountLine(account: Account, balance: Long, open: () -> Unit) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).clip(RoundedCornerShape(13.dp))
        .motionClick(onClick = open).padding(horizontal = 3.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
        AccountMark(account)
        Label(account.name, 13, true, modifier = Modifier.weight(1f))
        AmountColumn(s.money(balance))
    }
    Hairline()
}

@Composable
private fun CashFlow(month: MonthView) {
    val s = style
    val net = month.income - month.expense
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card).padding(14.dp)) {
        Label(s("Arus kas bersih", "Net cash flow"), 12, true, s.muted)
        RollingMoney(net, 30, if (net < 0) s.red else s.text, signed = true)
        Label(s("Tanpa transfer internal", "Excludes internal transfers"), 11, color = s.muted)
        Spacer(Modifier.height(12.dp))
        val cap = maxOf(month.income, month.expense, 1L)
        FlowRail(s.kind(Kind.Income), month.income, cap, s.green)
        FlowRail(s.kind(Kind.Expense), month.expense, cap, s.red)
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
internal fun EntryLine(e: Entry, model: LabModel, origin: Panel? = null) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = 53.dp).clip(RoundedCornerShape(9.dp))
        .motionClick { model.update { copy(panel = Panel.Receipt, receipt = e, receiptOrigin = origin) } }.padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Entity(e.category)
        Column(Modifier.weight(1f)) {
            Label(e.note.ifEmpty { e.category.name }, 13, true)
            Label(e.account.name, 11, color = s.muted)
        }
        AmountColumn(s.money(e.signed, true), if (e.transfer != null) s.muted else if (e.signed > 0) s.green else s.text)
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
