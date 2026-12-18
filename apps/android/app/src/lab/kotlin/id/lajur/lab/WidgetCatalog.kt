package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.time.YearMonth

// Exact registry IDs from web widget-registry.ts at 3f19afa. Mobile folds
// 3 columns into 2 rather than squeezing the content below its touch targets.
internal enum class WidgetId(val key: String, val defaultWidth: Int, val widths: Set<Int>, val tall: Boolean = false) {
    Balance("balance-trend", 2, setOf(1,2,3)),
    Pace("spending-pace", 1, setOf(1,2)),
    Spending("spending-categories", 2, setOf(1,2)),
    Tags("tag-analysis", 2, setOf(1,2)),
    Latest("latest-records", 1, setOf(1), true),
    CategoryTracker("category-spending-tracker", 1, setOf(1), true),
    CashFlow("cash-flow", 1, setOf(1,2)),
    Taxes("taxes", 1, setOf(1)),
    NetWorth("net-worth", 1, setOf(1,2)),
    CashAccounts("cash-accounts", 1, setOf(1)),
    Assets("assets-liabilities", 1, setOf(1)),
    Credit("credit-utilization", 1, setOf(1), true),
    Planned("planned-overview", 1, setOf(1,2)),
    Subscriptions("subscriptions-overview", 1, setOf(1,2)),
    Budget("budget", 1, setOf(1), true),
    Trackers("trackers", 1, setOf(1), true),
    Goals("goals", 1, setOf(1,2), true),
    Fire("fire-progress", 1, setOf(1,2))
}

@kotlinx.serialization.Serializable
internal data class WidgetPlacement(val id: WidgetId, val width: Int = id.defaultWidth, val rows: Int = 1,
    val categoryIds: Set<String> = emptySet(), val months: Int = 12) {
    init { require(width in id.widths && rows in 1..(if (id.tall) 2 else 1) && months in setOf(3,6,12)) }
}

// The approved native/fixture layout, not a forced reset of web preferences.
internal val defaultWidgets = listOf(WidgetPlacement(WidgetId.Balance, 2), WidgetPlacement(WidgetId.Spending, 1),
    WidgetPlacement(WidgetId.Subscriptions, 1), WidgetPlacement(WidgetId.Latest))

internal fun dashboardRows(widgets: List<WidgetPlacement>, paired: Boolean): List<List<WidgetPlacement>> {
    val result = mutableListOf<List<WidgetPlacement>>()
    var pending: WidgetPlacement? = null
    fun flush() { pending?.let { result.add(listOf(it)) }; pending = null }
    for (widget in widgets) {
        val full = !paired || widget.width > 1 || widget.id == WidgetId.Latest
        if (full) { flush(); result.add(listOf(widget)) }
        else if (pending == null) pending = widget
        else { result.add(listOf(requireNotNull(pending), widget)); pending = null }
    }
    flush()
    return result
}

internal data class WidgetLine(val title: String, val amount: Long, val color: String? = null, val sourceId: String? = null)
internal data class WidgetValue(val amount: Long?, val description: String, val rows: List<WidgetLine> = emptyList())

// Match elapsed days for partial months, and use the selected period
// instead of implicitly resetting the pace widget to the most recent one.
internal fun Ledger.spendingComparison(view: MonthView): Pair<Long,Long>? {
    val prior=months.firstOrNull { it.month==view.month.minusMonths(1) } ?: return null
    val days=minOf(view.points.size,prior.points.size)
    return periodFlow(view,days).expense to periodFlow(prior,days).expense
}

internal fun Ledger.widget(widget: WidgetPlacement, month: MonthView, english: Boolean): WidgetValue {
    fun t(id: String, en: String) = if (english) en else id
    fun Iterable<Long>.sumChecked() = fold(0L, ::checkedSum)
    fun categories(rows: List<Pair<Category, Long>>) = rows.map { WidgetLine(it.first.name, it.second, it.first.color, it.first.id) }
    fun net(rows: List<Entry>) = rows.filter { it.isCashFlow }.map { refundIndex.net(it).signed }.sumChecked()
    return when (widget.id) {
        WidgetId.Balance -> WidgetValue(month.closing, t("Saldo gabungan", "Combined balance"))
        WidgetId.Pace -> {
            val pair=spendingComparison(month)
            if (pair==null) WidgetValue(month.expense,t("Belum ada bulan pembanding","No prior month"))
            else WidgetValue(pair.first,t("Pengeluaran · hari setara","Spending · matched days"),
                listOf(WidgetLine(t("Bulan sebelumnya","Prior month"),pair.second)))
        }
        WidgetId.Spending -> WidgetValue(month.expense, t("Pengeluaran per kategori", "Spending by category"), categories(month.spending))
        WidgetId.Tags -> {
            val rows = catalog.tags.map { tag ->
                WidgetLine(tag.name, -net(month.entries.filter { tag.id in it.tagIds && it.signed < 0 }), tag.color, tag.id)
            }.filter { it.amount != 0L }.sortedByDescending { it.amount }
            // Multiple tags can overlap; never present their additive sum as unique spending.
            val tagged = month.entries.filter { it.tagIds.isNotEmpty() && it.isCashFlow && it.signed < 0 }
            WidgetValue(-net(tagged), t("Pengeluaran bertag · tanpa hitung ganda", "Tagged spend · unique records"), rows)
        }
        WidgetId.Latest -> WidgetValue(null, t("Transaksi terbaru", "Recent activity"))
        WidgetId.CategoryTracker -> {
            if (widget.categoryIds.isEmpty()) WidgetValue(null, t("Pilih kategori yang ingin dipantau", "Select categories to track"))
            else {
                val rows = categories(month.spending.filter { it.first.id in widget.categoryIds })
                WidgetValue(rows.map { it.amount }.sumChecked(), t("Kategori yang dipilih", "Selected categories"), rows)
            }
        }
        WidgetId.CashFlow -> WidgetValue(month.income - month.expense, t("Arus kas bersih", "Net cash flow"),
            listOf(WidgetLine(t("Pemasukan", "Income"), month.income, "#35b779"), WidgetLine(t("Pengeluaran", "Expense"), month.expense, "#e45c61")))
        WidgetId.Taxes -> {
            if (widget.categoryIds.isEmpty()) WidgetValue(null, t("Kategori pajak belum dikonfigurasi", "Tax categories not configured"))
            else {
                val from = YearMonth.from(asOf).minusMonths((widget.months - 1).toLong()).atDay(1)
                val paid = entries.filter { it.date >= from && it.signed < 0 && it.isCashFlow }
                    .flatMap { refundIndex.net(it).categoryAllocations() }.filter { it.first.id in widget.categoryIds }
                    .map { -it.second }.sumChecked()
                WidgetValue(paid, t("Pembayaran tercatat · bukan kewajiban pajak", "Recorded payments · not tax liability"))
            }
        }
        WidgetId.NetWorth -> WidgetValue(month.closing, t("Saldo rekening · IDR", "Account balances · IDR"))
        WidgetId.CashAccounts -> {
            // Cash widget uses account categories, not name guessing.
            val cash = accounts.filter { catalog.accounts[it.id]?.kind in setOf("cash", "current-account", "saving", "digital-wallet") }
            WidgetValue(cash.map { balances.getValue(it) }.sumChecked(), t("Rekening likuid", "Liquid accounts"),
                cash.map { WidgetLine(it.name, balances.getValue(it), it.color, it.id) })
        }
        WidgetId.Assets -> WidgetValue(balances.values.sumChecked(), t("Aset dan liabilitas akun", "Account assets and liabilities"),
            listOf(WidgetLine(t("Aset", "Assets"), balances.values.filter { it > 0 }.sumChecked()),
                WidgetLine(t("Liabilitas", "Liabilities"), -balances.values.filter { it < 0 }.sumChecked())))
        WidgetId.Credit -> {
            val rows = accounts.filter { (catalog.accounts[it.id]?.creditLimit ?: 0L) > 0L }
            if (rows.isEmpty()) WidgetValue(null, t("Belum ada rekening kredit", "No credit accounts"))
            else WidgetValue(rows.map { -balances.getValue(it).coerceAtMost(0) }.sumChecked(), t("Kredit terpakai", "Credit used"))
        }
        WidgetId.Planned -> WidgetValue(planned.map { it.signed }.sumChecked(), t("Arus kas terencana · bukan saldo aktual", "Planned flow · not actual balance"),
            planned.map { WidgetLine(it.note, it.signed, it.category.color) })
        WidgetId.Subscriptions -> WidgetValue(bills.monthly(), t("Jadwal berikutnya", "Upcoming schedule"), activeBills().filter{it.direction==Kind.Expense}.map { WidgetLine(it.name, it.amount) })
        WidgetId.Budget -> {
            val budget = catalog.periods().singleOrNull { it.start<=month.month.atEndOfMonth() && it.end>month.month.atDay(1) }
            if (budget == null) WidgetValue(null, t("Belum ada anggaran bulan ini", "No budget this month"))
            else {
                val rows = budget.lines.map { line -> WidgetLine(line.name, checkedSum(line.assigned, budgetNet(line,budget))) }
                WidgetValue(rows.map { it.amount }.sumChecked(), t("Anggaran tersisa", "Budget available"), rows)
            }
        }
        WidgetId.Trackers -> WidgetValue(null, t("Pemantauan pengeluaran", "Spending trackers"), catalog.trackers.filter{it.status!=TrackerStatus.Archived}.map {
            WidgetLine(it.name, trackerValue(it), it.color)
        })
        WidgetId.Goals -> WidgetValue(null, t("Tujuan tabungan", "Savings goals"), catalog.goals.filter{it.status!=GoalStatus.Archived}.map { WidgetLine(it.name, goalValue(it), it.color) })
        // The verified web fixture lacks FIRE entitlement/settings. Do not fake an
        // investment forecast or imply this lab has the complete calculator.
        WidgetId.Fire -> WidgetValue(null, t("Buka simulasi kebebasan finansial", "Open the financial independence planner"))
    }
}
