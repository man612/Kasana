package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.UUID

internal enum class FeatureFamily(val id: String, val en: String) {
    Assets("Akun & aset", "Accounts & assets"), Records("Transaksi", "Transactions"),
    Plans("Perencanaan", "Planning"), Personal("Pribadi", "Personal"), Workspace("Ruang kerja", "Workspace")
}
internal enum class FeatureRoute(val family: FeatureFamily, val id: String, val en: String, val target: Panel? = null) {
    AccountList(FeatureFamily.Assets, "Daftar akun", "Account list"),
    Loans(FeatureFamily.Assets, "Pinjaman", "Loans"),
    Inventory(FeatureFamily.Assets, "Inventaris", "Inventory"),
    Investments(FeatureFamily.Assets, "Investasi", "Investments"),
    Venture(FeatureFamily.Assets, "Usaha", "Venture"),
    Journal(FeatureFamily.Records, "Jurnal", "Journal"),
    Groups(FeatureFamily.Records, "Grup transaksi", "Transaction groups", Panel.Groups),
    Optimizations(FeatureFamily.Records, "Optimasi", "Optimizations"),
    Automations(FeatureFamily.Records, "Otomasi", "Automations"),
    Trash(FeatureFamily.Records, "Sampah", "Trash", Panel.Trash),
    Budget(FeatureFamily.Plans, "Anggaran", "Budget", Panel.Budget),
    Goals(FeatureFamily.Plans, "Tujuan", "Goals", Panel.Goals),
    Trackers(FeatureFamily.Plans, "Pelacak", "Trackers", Panel.Trackers),
    Subscriptions(FeatureFamily.Plans, "Biaya berulang", "Recurring bills", Panel.Bills),
    Planned(FeatureFamily.Plans, "Terencana", "Planned records", Panel.Planned),
    Appearance(FeatureFamily.Personal, "Tampilan", "Appearance", Panel.Appearance),
    Language(FeatureFamily.Personal, "Bahasa", "Language", Panel.Language),
    General(FeatureFamily.Personal, "Umum", "General"),
    Security(FeatureFamily.Personal, "Keamanan", "Security"),
    Billing(FeatureFamily.Personal, "Langganan Lajur", "Lajur subscription"),
    Currencies(FeatureFamily.Workspace, "Mata uang", "Currencies", Panel.Currencies),
    Categories(FeatureFamily.Workspace, "Kategori", "Categories", Panel.Categories),
    Tags(FeatureFamily.Workspace, "Tag", "Tags", Panel.TagDirectory),
    Payees(FeatureFamily.Workspace, "Penerima / pengirim", "Payees", Panel.PayeeDirectory),
    AccountGroups(FeatureFamily.Workspace, "Grup akun", "Account groups"),
    ImportExport(FeatureFamily.Workspace, "Impor / ekspor", "Import / export"),
    Ai(FeatureFamily.Workspace, "AI", "AI"),
    Connected(FeatureFamily.Workspace, "Koneksi", "Connections"),
    Sharing(FeatureFamily.Workspace, "Berbagi", "Sharing"),
    Household(FeatureFamily.Workspace, "Rumah tangga", "Household"),
    Administration(FeatureFamily.Workspace, "Administrasi", "Administration")
}
internal enum class ReportKind(val id: String, val en: String, val idDetail: String, val enDetail: String) {
    Spending("Pengeluaran", "Spending", "Komposisi kategori", "Category breakdown"),
    Trends("Tren", "Trends", "Perubahan saldo", "Balance over time"),
    CashFlow("Arus kas", "Cash flow", "Pemasukan dan pengeluaran", "Income and expense"),
    NetWorth("Kekayaan bersih", "Net worth", "Aset dan kewajiban akun", "Account assets and liabilities"),
    Pivot("Pivot", "Pivot", "Alokasi per kategori", "Category allocation"),
    Drivers("Penggerak", "Drivers", "Perubahan bersih periode", "Period net change"),
    Contributions("Kontribusi investasi", "Investment contributions", "Butuh portofolio investasi", "Requires investment portfolio"),
    InvestmentCalculator("Kalkulator investasi", "Investment calculator", "Proyeksi, setoran dan inflasi", "Projection, contributions and inflation"),
    Fire("FIRE", "FIRE", "Belum tersedia di lab", "Not available in lab")
}
internal fun Style.reportName(kind: ReportKind) = invoke(kind.id, kind.en)
internal fun Style.reportDescription(kind: ReportKind) = invoke(kind.idDetail, kind.enDetail)
internal fun Style.featureName(route: FeatureRoute) = invoke(route.id, route.en)
internal fun Session.openFeature(route: FeatureRoute): Session = when (route) {
    FeatureRoute.AccountList -> copy(tab = Tab.Accounts, panel = null)
    FeatureRoute.Journal -> copy(tab = Tab.Journal, panel = null, filters = JournalFilter(), filter = "")
    else -> copy(panel = route.target ?: Panel.Feature, feature = route)
}

@Composable
internal fun MenuGroup(routes: List<FeatureRoute>, model: LabModel) {
    val s = style
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card)) {
        routes.forEachIndexed { i, route ->
            if (i > 0) Hairline()
            CatalogRow(s.featureName(route), glyph = route.glyph(), tint = s.muted,
                modifier = Modifier.testTag("feature-" + route.name),
                open = { model.update { openFeature(route) } })
        }
    }
}

@Composable
internal fun DirectoryPanel(session: Session, model: LabModel) {
    val s = style
    RevealItem(0) {
        Label(s("Data simulasi · tanpa koneksi", "Synthetic data · offline"), 12, color = s.muted)
        CatalogGroup {
            CatalogRow(s("Atur dashboard", "Customize dashboard"), modifier = Modifier.testTag("customize-dashboard"),
                open = { model.update { copy(panel = Panel.WidgetLayout, widgetDraft = widgets) } })
            SheetRule()
            CatalogRow(s("Ganti tema", "Switch theme"), modifier = Modifier.testTag("theme"),
                open = { model.update { copy(dark = !s.dark) } })
            SheetRule()
            CatalogRow(s("Laboratorium desain", "Design Lab"), modifier = Modifier.testTag("lab"), open = { model.update { copy(panel = Panel.Lab) } })
            SheetRule()
            CatalogRow(s("Simulasi saldo", "Balance trial"), modifier = Modifier.testTag("trial"),
                open = { model.update { copy(panel = Panel.Trial) } })
        }
    }
    FeatureFamily.entries.forEachIndexed { i, family -> RevealItem(i+1) {
        Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Label(s(family.id, family.en), 12, true, s.muted)
            MenuGroup(FeatureRoute.entries.filter { it.family == family }, model)
        }
    } }
}

@Composable
internal fun CashSummary(month: MonthView) {
    val s = style
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(s("Arus kas bersih", "Net cash flow"), 12, color = s.muted)
        RollingMoney(month.income - month.expense, 26, signed = true)
        Hairline()
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Label(s("Pemasukan", "Income"), 11, color = s.muted)
                RollingMoney(month.income, 15, s.green)
            }
            Column(Modifier.weight(1f)) {
                Label(s("Pengeluaran", "Expenses"), 11, color = s.muted)
                RollingMoney(month.expense, 15, s.red)
            }
        }
    }
}

@Composable
internal fun MonthlyBars(ledger: Ledger, month: MonthView) {
    val s = style
    val periods = ledger.months.filter { it.month <= month.month }.take(6).reversed()
    val ceiling = periods.maxOfOrNull { maxOf(it.income, it.expense) }?.coerceAtLeast(1L) ?: 1L
    val reveal = rememberReveal(month.month, 550)
    Column {
        Canvas(Modifier.fillMaxWidth().height(125.dp)) {
            val cell = size.width / periods.size.coerceAtLeast(1)
            val width = minOf(13.dp.toPx(), cell * .23f)
            repeat(4) { i ->
                val y = size.height * i / 3
                drawLine(s.muted.copy(alpha = .13f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
            }
            periods.forEachIndexed { i, p ->
                val center = cell * (i + .5f)
                val scale = Motion.smooth(reveal.value)
                listOf(p.income to s.green, p.expense to s.red).forEachIndexed { j, (amount, ink) ->
                    val h = (amount.toDouble() / ceiling * size.height * scale).toFloat()
                    if (h > 0) drawRoundRect(ink, Offset(center + (j - 1) * (width + 2.dp.toPx()), size.height - h),
                        Size(width, h), CornerRadius(3.dp.toPx()))
                }
            }
        }
        Row(Modifier.fillMaxWidth()) {
            periods.forEach { Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Label(s.month(it.month).substringBefore(' '), 10, color = s.muted)
            } }
        }
    }
}

@Composable
internal fun ExtendedPanel(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val month = ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)]
    when (session.panel) {
        Panel.Period -> ledger.months.forEachIndexed { i, value ->
            RevealItem(i) { Action(s.month(value.month), Modifier.fillMaxWidth(), i == session.offset) {
                model.update { copy(offset = i, panel = null) }
            } }
        }
        Panel.Report -> {
            val report = session.report
            RevealItem(0) { Label(s.reportName(report), 19, true) }
            when (report) {
                ReportKind.Spending, ReportKind.Pivot -> {
                    RollingMoney(month.expense, 29)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SpendingDonut(month, Modifier.size(145.dp)) }
                    CatalogGroup { month.spending.forEachIndexed { i, (category, amount) ->
                        if (i > 0) SheetRule()
                        CatalogRow(category.name, amount = amount, tint = pigment(category.color),
                            open = { model.update { copy(tab = Tab.Journal, panel = null,
                                filters = JournalFilter(categoryId = category.id, monthOnly = true), filter = "") } })
                    } }
                }
                ReportKind.CashFlow -> { CashSummary(month); MonthlyBars(ledger, month) }
                ReportKind.Trends -> { RollingMoney(month.closing, 29); Trend(month, Modifier.fillMaxWidth().height(150.dp)) }
                ReportKind.NetWorth -> {
                    RollingMoney(ledger.balances.values.sum(), 29)
                    CatalogGroup { ledger.accounts.forEachIndexed { i, a ->
                        if (i > 0) SheetRule()
                        CatalogRow(a.name, amount = ledger.balances.getValue(a), tint = pigment(a.color))
                    } }
                }
                ReportKind.InvestmentCalculator -> InvestmentCalculator(ledger)
                ReportKind.Drivers -> {
                    CashSummary(month)
                    CatalogGroup {
                        CatalogRow(s("Saldo awal", "Opening balance"), amount = month.opening)
                        SheetRule()
                        CatalogRow(s("Saldo akhir", "Closing balance"), amount = month.closing)
                    }
                }
                else -> Label(s("Data atau modul laporan ini belum tersedia dalam sesi offline.",
                    "This report's data or module is not available in the offline session."), color = s.muted)
            }
        }
        Panel.AccountDetail -> {
            val account = ledger.accounts.firstOrNull { it.id == session.selectedAccountId }
            if (account != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AccountMark(account, 62.dp)
                    Column(Modifier.weight(1f)) { Label(account.name, 17, true); RollingMoney(ledger.balances.getValue(account), 26) }
                }
                Action(s("Lihat transaksi akun", "View account transactions"), Modifier.fillMaxWidth(), true) {
                    model.update { copy(tab = Tab.Journal, panel = null, filter = "", filters = JournalFilter(accountId = account.id)) }
                }
                Action(s("Tambah transaksi", "Add transaction"), Modifier.fillMaxWidth()) {
                    model.update {
                        val new = ledger.begin().copy(from = account)
                        copy(panel = Panel.Editor, draft = new, original = new, receipt = null, saved = false)
                    }
                }
                Label(s("Riwayat transaksi", "Transaction history"), 13, true, s.muted)
                CatalogGroup { ledger.entries.filter { it.account == account }.take(12).forEachIndexed { i, e ->
                    if (i > 0) SheetRule()
                    CatalogRow(e.note.ifBlank { e.category.name }, s.day(e.date), e.signed,
                        open = { model.update { copy(panel = Panel.Receipt, receipt = e, receiptOrigin = Panel.AccountDetail) } })
                } }
            }
        }
        Panel.AccountCreate -> {
            var name by remember { mutableStateOf("") }
            Label(s("Akun baru · saldo awal Rp0", "New account · opening balance Rp0"), color = s.muted)
            Field(name, s("Nama akun", "Account name"), "account-name") { name = it.take(60) }
            Action(s("Simpan akun", "Save account"), Modifier.fillMaxWidth(), true, enabled = name.isNotBlank()) {
                model.update {
                    val current = this.ledger ?: return@update this
                    val value = name.trim()
                    if (value.isEmpty() || current.accounts.any { it.name.equals(value, true) }) return@update this
                    val account = Account(UUID.randomUUID().toString(), value, "#6789B5", value.take(2).uppercase(), 0)
                    copy(ledger = current.copy(accounts = current.accounts + account, catalog = current.catalog.copy(accounts = current.catalog.accounts + (account.id to AccountInfo("cash", 0)))), panel = Panel.AccountDetail, selectedAccountId = account.id)
                }
            }
        }
        Panel.Categories -> CatalogGroup { ledger.categories.forEachIndexed { i, c ->
            if (i > 0) SheetRule()
            CatalogRow(c.name, tint = pigment(c.color), open = { model.update {
                copy(tab = Tab.Journal, panel = null, filter = "", filters = JournalFilter(categoryId = c.id))
            } })
        } }
        Panel.Currencies -> CatalogGroup { CatalogRow("IDR · Rupiah", s("Mata uang fixture offline", "Offline fixture currency")) }
        Panel.Appearance -> {
            Action(s("Terang", "Light"), Modifier.fillMaxWidth(), !s.dark) { model.update { copy(dark = false) } }
            Action(s("Gelap", "Dark"), Modifier.fillMaxWidth(), s.dark) { model.update { copy(dark = true) } }
            Action(s("Ikuti sistem", "System"), Modifier.fillMaxWidth(), session.dark == null) { model.update { copy(dark = null) } }
        }
        Panel.Language -> {
            Action("Indonesia", Modifier.fillMaxWidth(), !s.english) { model.update { copy(english = false) } }
            Action("English", Modifier.fillMaxWidth(), s.english) { model.update { copy(english = true) } }
            Action(s("Ikuti sistem", "System"), Modifier.fillMaxWidth(), session.english == null) { model.update { copy(english = null) } }
        }
        Panel.Trash -> {
            if (ledger.deleted.isEmpty()) Label(s("Sampah kosong", "Trash is empty"), color = s.muted)
            ledger.deleted.forEach { batch -> CatalogGroup {
                val row = batch.entries.first()
                CatalogRow(row.note.ifBlank { row.category.name }, s.day(row.date), row.signed)
                Action(s("Pulihkan", "Restore"), Modifier.fillMaxWidth()) {
                    model.update { copy(ledger = ledger.restore(batch), undoLedger = null) }
                }
            } }
        }
        Panel.Feature -> {
            Label(session.feature?.let(s::featureName).orEmpty(), 19, true)
            Label(s("Menu ini tetap tercatat. Modul asli belum tersambung ke versi percobaan offline.",
                "This route is preserved. Its original module is not connected in the offline trial."), color = s.muted)
        }
        else -> Unit
    }
}
