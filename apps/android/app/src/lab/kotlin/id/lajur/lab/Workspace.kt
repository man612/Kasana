package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun Workspace(source: State<Session>, ledger: Ledger, scroll: LazyListState, model: LabModel) {
    val session by remember(source) { derivedStateOf(structuralEqualityPolicy()) { source.value.workspace() } }
    val s = style
    val month = ledger.months[session.offset]
    val tab = session.tab
    val filter = session.filter
    val records = remember(ledger, filter, tab) {
        if (tab == Tab.Journal) ledger.journal.groups(filter) else emptyMap()
    }
    LaunchedEffect(filter) { if (tab == Tab.Journal) scroll.scrollToItem(0) }
    LaunchedEffect(session.saved) { if (session.saved) scroll.scrollToItem(0) }
    val period = @Composable {
        PeriodRail(month, session.offset, ledger.months.lastIndex) { n -> model.update { copy(offset = n) } }
    }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().testTag("workspace"),
        contentPadding = PaddingValues(top = 5.dp, bottom = 112.dp)) {
        when (tab) {
            Tab.Dashboard -> {
                item("hero") {
                    BalanceFolio(month, period) { model.update { copy(panel = Panel.Trend) } }
                }
                item("highlights") {
                    Section(s("Ringkasan", "Highlights"), Modifier.padding(top = 18.dp, bottom = 6.dp))
                    Highlights(month, ledger,
                        onSpending = { model.update { copy(tab = Tab.Analysis) } },
                        onBills = { model.update { copy(panel = Panel.Bills) } })
                }
                item("recent") {
                    Row(Modifier.padding(top = 16.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Section(s("Transaksi terbaru", "Recent activity"), Modifier.weight(1f))
                        BareAction(s("Semua  ›", "See all  ›"), Modifier.testTag("all-transactions")) {
                            model.update { copy(tab = Tab.Journal, filter = "") }
                        }
                    }
                }
                items(month.entries.take(3), key = { it.id }, contentType = { "entry" }) { row ->
                    EntryLine(row, model)
                    Hairline()
                }
            }
            Tab.Accounts -> {
                item("account-folio") { PortfolioFolio(ledger) }
                item("account-title") {
                    Section(s("Daftar akun", "Account list"), Modifier.padding(top = 18.dp, bottom = 5.dp))
                }
                items(ledger.accounts, key = { it.id }, contentType = { "account" }) { account ->
                    AccountLine(account, ledger.balances.getValue(account)) {
                        model.update { copy(tab = Tab.Journal, filter = account.name) }
                    }
                }
            }
            Tab.Journal -> {
                item("journal-filters") {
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
                    if (session.saved) {
                        Label(s("Simulasi tersimpan sementara", "Simulation saved in memory"), 13, true, s.green,
                            Modifier.padding(top = 8.dp).testTag("saved").semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    Label(records.values.sumOf { it.size }.toString() + s(" catatan · semua bulan", " entries · all months"),
                        12, color = s.muted, modifier = Modifier.padding(top = 12.dp, bottom = 3.dp))
                }
                if (records.isEmpty()) item("empty") {
                    Label(s("Tidak ada transaksi yang cocok", "No matching transactions"), modifier = Modifier.padding(top = 24.dp))
                    BareAction(s("Hapus pencarian", "Clear search")) { model.update { copy(filter = "") } }
                }
                records.forEach { (date, rows) ->
                    item(date.toString(), "day") {
                        Row(Modifier.fillMaxWidth().padding(top = 14.dp, bottom = 2.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Label(s.day(date) + " " + date.year, 12, true, s.muted, Modifier.semantics { heading() })
                            Box(Modifier.weight(1f)) { Hairline() }
                        }
                    }
                    items(rows, key = { it.id }, contentType = { "entry" }) { e ->
                        EntryLine(e, model)
                    }
                }
            }
            Tab.Analysis -> {
                item("analysis-period") {
                    PageTitle(s("Arus kas", "Cash flow"))
                    Box(Modifier.padding(top = 5.dp, bottom = 14.dp)) { period() }
                }
                item("cashflow") { CashFlow(month) }
                item("spending") {
                    Section(s("Komposisi pengeluaran", "Spending breakdown"), Modifier.padding(top = 18.dp, bottom = 8.dp))
                }
                items(month.spending, key = { it.first.id }, contentType = { "category" }) { (category, amount) ->
                    CategoryLine(category, amount, month.expense)
                }
            }
        }
    }
}

internal data class WorkspaceState(val tab: Tab, val offset: Int, val filter: String, val saved: Boolean)

internal fun Session.workspace(): WorkspaceState =
    WorkspaceState(tab, offset, filter, tab == Tab.Journal && saved)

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
        .clickable(enabled = enabled, role = Role.Button, onClick = action).padding(horizontal = 8.dp),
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
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(s.card).padding(14.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(s("Ringkasan saldo", "Balance overview"), 14, true,
                modifier = Modifier.padding(top = 12.dp).semantics { heading() })
            period()
        }
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).testTag("balance")
            .clickable(role = Role.Button, onClick = open).padding(top = 5.dp, bottom = 3.dp)) {
            Label(s.money(month.closing), 32, true)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Label(s.money(delta, true), 12, true, deltaInk)
                Label(s("sejak awal bulan", "since month start"), 12, color = s.muted)
            }
            Spacer(Modifier.height(12.dp))
            Trend(month, Modifier.fillMaxWidth().height(68.dp))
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
        val pair = maxWidth >= 302.dp && LocalDensity.current.fontScale <= 1.12f
        @Composable fun Expenses(mod: Modifier) {
            Insight(mod, s("Pengeluaran", "Spending"), s.money(month.expense), onSpending) {
                Canvas(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(s.field)) {
                    var start = 0f
                    month.spending.forEach { (category, value) ->
                        val width = (value.toDouble() / month.expense * size.width).toFloat()
                        drawRect(pigment(category.color), Offset(start, 0f), Size(width, size.height))
                        start += width
                    }
                }
                Label(month.spending.firstOrNull()?.first?.name ?: s("Per kategori", "By category"), 11, color = s.muted)
            }
        }
        @Composable fun Bills(mod: Modifier) {
            Insight(mod, s("Tagihan", "Bills"), s.money(ledger.bills.sumOf { it.amount }), onBills) {
                ledger.bills.firstOrNull()?.let { bill ->
                    Label(s.day(bill.due) + " · " + bill.name, 11, color = s.muted)
                }
                if (ledger.bills.size > 1) Label(s("Lihat jadwal  ›", "View schedule  ›"), 11, true)
            }
        }
        if (pair) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Expenses(Modifier.weight(1f))
            Bills(Modifier.weight(1f))
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Expenses(Modifier.fillMaxWidth())
            Bills(Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun Insight(modifier: Modifier, title: String, amount: String, open: () -> Unit,
    body: @Composable ColumnScope.() -> Unit) {
    Column(modifier.heightIn(min = 106.dp).clip(RoundedCornerShape(16.dp)).background(style.card)
        .clickable(role = Role.Button, onClick = open).padding(11.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Label(title, 12, true, style.muted)
        Label(amount, 18, true)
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
        Label(s.money(ledger.balances.values.sum()), 31, true)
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
        .clickable(role = Role.Button, onClick = open).padding(horizontal = 3.dp, vertical = 5.dp),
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
        Label(s.money(net, true), 30, true, if (net < 0) s.red else s.text)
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
        Box(Modifier.fillMaxWidth((amount.toDouble() / cap).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(tint))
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
internal fun EntryLine(e: Entry, model: LabModel) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = 53.dp).clip(RoundedCornerShape(9.dp))
        .clickable(role = Role.Button) { model.update { copy(panel = Panel.Receipt, receipt = e) } }.padding(vertical = 3.dp),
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
    val selectedState = rememberUpdatedState(selected)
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
            if (coords.size > 1) drawPath(area, wash)
            drawPath(path, s.blue, style = line)
            val dot = coords[selectedState.value]
            drawCircle(s.blue, outer, dot)
            drawCircle(s.card, inner, dot)
        }
    })
}
