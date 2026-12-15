package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

@Composable
internal fun Workspace(session: Session, ledger: Ledger, scroll: LazyListState, model: LabModel) {
    val s = style
    val month = ledger.months[session.offset]
    val tab = session.tab
    val filter = session.filter
    val filtered = remember(ledger, filter, tab) {
        if (tab != Tab.Journal) emptyMap() else ledger.entries.filter { e ->
            filter.isBlank() || listOf(e.note, e.account.name, e.category.name).any { it.contains(filter.trim(), true) }
        }.groupBy { it.date }
    }
    LaunchedEffect(filter) { if (tab == Tab.Journal) scroll.scrollToItem(0) }
    LaunchedEffect(session.saved) { if (session.saved) scroll.scrollToItem(0) }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().testTag("workspace"),
        contentPadding = PaddingValues(bottom = 112.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item("heading") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label(s.tab(tab), 20, true, modifier = Modifier.weight(1f).semantics { heading() })
                if (tab == Tab.Dashboard || tab == Tab.Analysis) {
                    val prev = s("Bulan sebelumnya", "Previous month")
                    val next = s("Bulan berikutnya", "Next month")
                    Action("‹", Modifier.width(48.dp).semantics { contentDescription = prev }, enabled = session.offset < ledger.months.lastIndex) {
                        model.update { copy(offset = offset + 1) }
                    }
                    Label(s.month(month.month), 13, true, modifier = Modifier.padding(horizontal = 6.dp))
                    Action("›", Modifier.width(48.dp).semantics { contentDescription = next }, enabled = session.offset > 0) {
                        model.update { copy(offset = offset - 1) }
                    }
                }
            }
        }
        when (tab) {
            Tab.Dashboard -> {
                item("balance") {
                    Card(Modifier.testTag("balance").clickable(role = Role.Button) { model.update { copy(panel = Panel.Trend) } }) {
                        Label(s("Saldo akun", "Account balance"), 14, true)
                        Label(s.money(month.closing), 30, true)
                        val delta = month.closing - month.opening
                        Label(s.money(delta, true) + s(" sejak awal bulan", " since month start"), 13,
                            color = if (delta < 0) s.red else s.green)
                        Trend(month, Modifier.fillMaxWidth().height(74.dp))
                        Label(s("Detail tren  ›", "Explore trend  ›"), 13, true)
                    }
                }
                item("insights") {
                    BoxWithConstraints(Modifier.fillMaxWidth()) {
                        if (maxWidth >= 318.dp && LocalDensity.current.fontScale <= 1.1f) {
                            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                Spending(month, model, Modifier.weight(1f).fillMaxHeight())
                                Bills(ledger, model, Modifier.weight(1f).fillMaxHeight())
                            }
                        } else Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Spending(month, model, Modifier)
                            Bills(ledger, model, Modifier)
                        }
                    }
                }
                item("recent") {
                    Card {
                        Label(s("Transaksi terbaru", "Recent activity"), 16, true)
                        month.entries.take(3).forEach { EntryLine(it, model) }
                        Action(s("Semua transaksi", "All transactions"), Modifier.fillMaxWidth()) {
                            model.update { copy(tab = Tab.Journal, filter = "") }
                        }
                    }
                }
            }
            Tab.Accounts -> {
                item("total") {
                    Label(s("Total enam akun", "All six accounts"), color = s.muted)
                    Label(s.money(ledger.balances.values.sum()), 29, true)
                }
                items(ledger.accounts, key = { it.id }, contentType = { "account" }) { account ->
                    Card(Modifier.clickable(role = Role.Button) {
                        model.update { copy(tab = Tab.Journal, filter = account.name) }
                    }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            val tone = pigment(account.color)
                            Box(Modifier.size(52.dp).background(tone.copy(.14f), RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                                Label(account.initials, 15, true, if (s.dark) lerp(tone, Color.White, .42f) else lerp(tone, Color.Black, .28f))
                            }
                            Spacer(Modifier.width(14.dp))
                            Column {
                                Label(account.name, color = s.muted)
                                Label(s.money(ledger.balances.getValue(account)), 21, true)
                            }
                        }
                    }
                }
            }
            Tab.Journal -> {
                if (session.saved) item("saved") {
                    Label(s("Simulasi tersimpan sementara", "Simulation saved in memory"), 14, true, s.green,
                        Modifier.testTag("saved").semantics { liveRegion = LiveRegionMode.Polite })
                }
                item("search") {
                    Field(filter, s("Cari catatan, akun, kategori", "Search notes, accounts, categories"), "search") {
                        model.update { copy(filter = it.take(100)) }
                    }
                }
                item("count") {
                    Label(filtered.values.sumOf { it.size }.toString() + s(" catatan · semua bulan", " entries · all months"), color = s.muted)
                }
                if (filtered.isEmpty()) item("empty") {
                    Action(s("Tidak ditemukan · hapus pencarian", "No matches · clear search")) { model.update { copy(filter = "") } }
                }
                filtered.forEach { (date, rows) ->
                    item(date.toString(), "day") { Label(s.day(date) + " " + date.year, 13, true, s.muted) }
                    items(rows, key = { it.id }, contentType = { "entry" }) { e ->
                        Box(Modifier.fillMaxWidth().background(s.card, RoundedCornerShape(16.dp)).padding(horizontal = 12.dp)) {
                            EntryLine(e, model)
                        }
                    }
                }
            }
            Tab.Analysis -> {
                item("cashflow") {
                    Card {
                        Label(s("Arus kas bersih", "Net cash flow"), 15, true)
                        Label(s.money(month.income - month.expense, true), 26, true)
                        Label(s("Tanpa transfer internal", "Excludes internal transfers"), 12, color = s.muted)
                        val limit = maxOf(month.income, month.expense, 1L)
                        for ((key, value) in listOf(Kind.Income to month.income, Kind.Expense to month.expense)) {
                            Label(s.kind(key) + "  " + s.money(value), 14, true, modifier = Modifier.padding(top = 8.dp))
                            Box(Modifier.fillMaxWidth(value.toFloat() / limit).height(9.dp)
                                .background(if (key == Kind.Income) s.green else s.red, RoundedCornerShape(5.dp)))
                        }
                    }
                }
                item("breakdown") {
                    Card {
                        Label(s("Pengeluaran", "Spending"), 17, true)
                        month.spending.forEach { (category, amount) ->
                            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                                Entity(category)
                                Label(category.name, 13, modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                                Label(s.money(amount), 14, true)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Spending(month: MonthView, model: LabModel, modifier: Modifier) {
    val s = style
    Card(modifier.clickable(role = Role.Button) { model.update { copy(tab = Tab.Analysis) } }) {
        Label(s("Pengeluaran", "Expenses"), 13, true)
        Label(s.money(month.expense), 18, true)
        Canvas(Modifier.padding(vertical = 8.dp).size(76.dp).align(Alignment.CenterHorizontally)) {
            var angle = -90f
            month.spending.forEach { (category, value) ->
                val sweep = 360f * (value.toDouble() / month.expense).toFloat()
                drawArc(pigment(category.color), angle, sweep, false, style = Stroke(11.dp.toPx()))
                angle += sweep
            }
        }
        Label(s("Per kategori  ›", "By category  ›"), 12, true, s.muted)
    }
}

@Composable
private fun Bills(ledger: Ledger, model: LabModel, modifier: Modifier) {
    val s = style
    Card(modifier.clickable(role = Role.Button) { model.update { copy(panel = Panel.Bills) } }) {
        Label(s("Biaya berulang", "Recurring"), 13, true)
        Label(s.money(ledger.bills.sumOf { it.amount }), 18, true)
        ledger.bills.take(2).forEach { bill ->
            Label(s.day(bill.due), 12, color = s.muted, modifier = Modifier.padding(top = 5.dp))
            Label(bill.name, 13, true)
        }
        Label(s("Jadwal  ›", "Schedule  ›"), 12, true, s.muted)
    }
}

@Composable
internal fun EntryLine(e: Entry, model: LabModel) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable(role = Role.Button) {
        model.update { copy(panel = Panel.Receipt, receipt = e) }
    }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
        Entity(e.category)
        Column(Modifier.weight(1f).padding(horizontal = 9.dp)) {
            Label(e.note.ifEmpty { e.category.name }, 14, true)
            Label(e.account.name, 12, color = s.muted)
        }
        Label(s.money(e.signed, true), 14, true, if (e.transfer != null) s.muted else if (e.signed > 0) s.green else s.text)
    }
}

@Composable
internal fun Trend(month: MonthView, modifier: Modifier, selected: Int = month.points.lastIndex) {
    val points = month.points
    val s = style
    val description = s.day(points[selected].date) + ": " + s.money(points[selected].value)
    Canvas(modifier.semantics { contentDescription = description }.padding(6.dp)) {
        val low = points.minOf { it.value }
        val range = points.maxOf { it.value } - low
        val coords = points.mapIndexed { index, point ->
            val x = size.width * index / maxOf(1, points.lastIndex)
            val y = if (range == 0L) size.height / 2 else size.height * (1f - (point.value - low).toFloat() / range)
            Offset(x, y)
        }
        // Control ordinates equal the observations: no invented extrema between dates.
        val path = Path().apply {
            moveTo(coords[0].x, coords[0].y)
            coords.zipWithNext().forEach { (a, b) ->
                val mid = (a.x + b.x) / 2
                cubicTo(mid, a.y, mid, b.y, b.x, b.y)
            }
        }
        drawPath(path, s.blue, style = Stroke(2.7.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawCircle(s.blue, 5.dp.toPx(), coords[selected])
        drawCircle(s.card, 2.dp.toPx(), coords[selected])
    }
}
