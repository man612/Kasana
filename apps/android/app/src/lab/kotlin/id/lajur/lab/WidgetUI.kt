package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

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
    WidgetId.Assets -> invoke("Aset & liabilitas", "Assets & liabilities")
    WidgetId.Credit -> invoke("Penggunaan kredit", "Credit utilization")
    WidgetId.Planned -> invoke("Transaksi terencana", "Planned records")
    WidgetId.Subscriptions -> invoke("Tagihan & langganan", "Bills & subscriptions")
    WidgetId.Budget -> invoke("Anggaran", "Budget")
    WidgetId.Trackers -> invoke("Tracker", "Trackers")
    WidgetId.Goals -> invoke("Tujuan", "Goals")
    WidgetId.Fire -> "FIRE"
}

internal fun Session.openWidget(id: WidgetId): Session = when (id) {
    WidgetId.Balance -> copy(panel = Panel.Trend)
    WidgetId.Spending, WidgetId.CashFlow -> copy(tab = Tab.Analysis, panel = null)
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
        .clip(RoundedCornerShape(20.dp)).background(s.card).padding(13.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Label(s.widgetName(placement.id), 12, true, s.muted)
        data.amount?.let { RollingMoney(it, if (placement.width > 1) 26 else 18) }
        Label(data.description, 12, color = s.muted)
        data.rows.take(if (placement.rows > 1) 5 else 2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Label(row.title, 12, modifier = Modifier.weight(1f))
                Label(s.money(row.amount), 12, true)
            }
        }
        if (placement.id == WidgetId.Latest) {
            month.entries.take(3).forEach { row ->
                Row {
                    Label(row.note.ifEmpty { row.category.name }, 12, modifier = Modifier.weight(1f))
                    Label(s.money(row.signed, true), 12, true)
                }
            }
        }
    }
}

@Composable
internal fun WidgetDetail(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val id = requireNotNull(session.widgetDetail)
    val placement = session.widgets.firstOrNull { it.id == id } ?: WidgetPlacement(id)
    val data = ledger.widget(placement, ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)], s.english)
    RevealItem(0) {
        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            data.amount?.let { RollingMoney(it, 30, signed = id == WidgetId.Planned || id == WidgetId.CashFlow) }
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
internal fun WidgetLayoutEditor(session: Session, ledger: Ledger, model: LabModel) {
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
    RevealItem(0) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Action(s("Reset", "Reset"), Modifier.weight(1f)) { edit { defaultWidgets } }
            Action(s("Simpan", "Save"), Modifier.weight(1f).testTag("save-layout"), primary = true) {
                model.update { copy(widgets = widgetDraft ?: widgets, widgetDraft = null, panel = null) }
            }
        }
    }
    Label(s("Widget aktif", "Active widgets"), 13, true, s.muted)
    draft.forEachIndexed { index, placement ->
        RevealItem(index + 1) {
            CatalogGroup {
                CatalogRow(s.widgetName(placement.id), placement.width.toString() + " × " + placement.rows,
                    open = { expanded = if (expanded == placement.id) null else placement.id })
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    Action("↑", Modifier.weight(1f), enabled = index > 0) { move(placement.id, -1) }
                    Action("↓", Modifier.weight(1f), enabled = index < draft.lastIndex) { move(placement.id, 1) }
                    Action(s("Hapus", "Remove"), Modifier.weight(1.7f)) { edit { it.filterNot { p -> p.id == placement.id } } }
                }
                if (expanded == placement.id) {
                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        Label(s("Ukuran", "Size"), 12, color = s.muted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            placement.id.widths.sorted().forEach { width ->
                                Action(width.toString() + " × 1", primary = width == placement.width && placement.rows == 1) {
                                    update(placement.id) { it.copy(width = width, rows = 1) }
                                }
                            }
                            if (placement.id.tall) Action("1 × 2", primary = placement.rows == 2) {
                                update(placement.id) { it.copy(width = 1, rows = 2) }
                            }
                        }
                        if (placement.id == WidgetId.CategoryTracker || placement.id == WidgetId.Taxes) {
                            Label(s("Kategori", "Categories"), 12, true, s.muted)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                ledger.categories.filterNot { it.icon.startsWith("arrow-swap") }.forEach { category ->
                                    Action(category.name, primary = category.id in placement.categoryIds) {
                                        update(placement.id) { row -> row.copy(categoryIds = if (category.id in row.categoryIds)
                                            row.categoryIds - category.id else row.categoryIds + category.id) }
                                    }
                                }
                            }
                        }
                        if (placement.id == WidgetId.Taxes) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf(3,6,12).forEach { months ->
                                Action(months.toString() + s(" bln", " mo"), primary = placement.months == months) {
                                    update(placement.id) { it.copy(months = months) }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
    Label(s("Tambahkan widget", "Add widgets"), 13, true, s.muted)
    CatalogGroup {
        WidgetId.entries.filter { id -> draft.none { it.id == id } }.forEach { id ->
            CatalogRow(s.widgetName(id), if (id == WidgetId.Fire) s("Tidak tersedia di fixture", "Unavailable in fixture") else null,
                modifier = Modifier.testTag("add-widget-${id.key}"),
                open = { edit { rows -> if (rows.any { it.id == id }) rows else rows + WidgetPlacement(id) } })
            SheetRule()
        }
    }
}
