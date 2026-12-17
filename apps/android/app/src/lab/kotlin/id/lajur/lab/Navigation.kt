package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal enum class FeatureFamily(val id: String, val en: String) {
    Assets("Akun & aset", "Accounts & assets"), Records("Transaksi", "Transactions"),
    Plans("Perencanaan", "Planning"), Personal("Pribadi", "Personal"), Workspace("Ruang kerja", "Workspace")
}
internal enum class FeatureRoute(val family: FeatureFamily, val id: String, val en: String, val target: Panel? = null) {
    AccountList(FeatureFamily.Assets, "Daftar akun", "Account list"),
    Loans(FeatureFamily.Assets, "Pinjaman", "Loans", Panel.Loans),
    Inventory(FeatureFamily.Assets, "Inventaris", "Inventory", Panel.Inventory),
    Investments(FeatureFamily.Assets, "Investasi", "Investments", Panel.Investments),
    Venture(FeatureFamily.Assets, "Venture", "Venture", Panel.Venture),
    Journal(FeatureFamily.Records, "Jurnal", "Journal"),
    Groups(FeatureFamily.Records, "Grup transaksi", "Transaction groups", Panel.Groups),
    Optimizations(FeatureFamily.Records, "Optimasi", "Optimizations", Panel.Optimizations),
    Automations(FeatureFamily.Records, "Otomasi", "Automations", Panel.Automations),
    Trash(FeatureFamily.Records, "Sampah", "Trash", Panel.Trash),
    Budget(FeatureFamily.Plans, "Anggaran", "Budget", Panel.Budget),
    Goals(FeatureFamily.Plans, "Tujuan", "Goals", Panel.Goals),
    Trackers(FeatureFamily.Plans, "Pelacak", "Trackers", Panel.Trackers),
    Subscriptions(FeatureFamily.Plans, "Biaya berulang", "Recurring bills", Panel.Bills),
    Planned(FeatureFamily.Plans, "Terencana", "Planned records", Panel.Planned),
    Appearance(FeatureFamily.Personal, "Tampilan", "Appearance", Panel.Appearance),
    Language(FeatureFamily.Personal, "Bahasa", "Language", Panel.Language),
    General(FeatureFamily.Personal, "Umum", "General", Panel.General),
    Security(FeatureFamily.Personal, "Keamanan", "Security", Panel.Security),
    Billing(FeatureFamily.Personal, "Langganan Lajur", "Lajur subscription", Panel.Billing),
    Currencies(FeatureFamily.Workspace, "Mata uang", "Currencies", Panel.Currencies),
    Categories(FeatureFamily.Workspace, "Kategori", "Categories", Panel.Categories),
    Tags(FeatureFamily.Workspace, "Tag", "Tags", Panel.TagDirectory),
    Payees(FeatureFamily.Workspace, "Penerima / pengirim", "Payees", Panel.PayeeDirectory),
    AccountGroups(FeatureFamily.Workspace, "Grup akun", "Account groups", Panel.AccountGroups),
    ImportExport(FeatureFamily.Workspace, "Impor / ekspor", "Import / export", Panel.DataManagement),
    Ai(FeatureFamily.Workspace, "AI", "AI", Panel.AiSettings),
    Connected(FeatureFamily.Workspace, "Koneksi", "Connections", Panel.BankConnections),
    Sharing(FeatureFamily.Workspace, "Berbagi", "Sharing", Panel.SharedWithMe),
    Household(FeatureFamily.Workspace, "Rumah tangga", "Household", Panel.Household),
    Administration(FeatureFamily.Workspace, "Administrasi", "Administration", Panel.Administration)
}
internal enum class ReportKind(val id: String, val en: String, val idDetail: String, val enDetail: String) {
    Spending("Pengeluaran", "Spending", "Komposisi kategori", "Category breakdown"),
    Trends("Tren", "Trends", "Perubahan saldo", "Balance over time"),
    CashFlow("Arus kas", "Cash flow", "Pemasukan dan pengeluaran", "Income and expense"),
    NetWorth("Kekayaan bersih", "Net worth", "Aset dan kewajiban akun", "Account assets and liabilities"),
    Pivot("Pivot", "Pivot", "Kategori, rekening, mitra, pembayaran", "Category, account, payee, payment"),
    Drivers("Penggerak", "Drivers", "Perubahan bersih periode", "Period net change"),
    Contributions("Kontribusi investasi", "Investment contributions", "Setoran bersih portofolio", "Net portfolio contributions"),
    InvestmentCalculator("Kalkulator investasi", "Investment calculator", "Proyeksi, setoran dan inflasi", "Projection, contributions and inflation"),
    Fire("FIRE", "FIRE", "Target kebebasan finansial", "Financial independence target")
}
internal fun Style.reportName(kind: ReportKind) = invoke(kind.id, kind.en)
internal fun Style.reportDescription(kind: ReportKind) = invoke(kind.idDetail, kind.enDetail)
internal fun Style.featureName(route: FeatureRoute) = invoke(route.id, route.en)
internal fun Session.openFeature(route: FeatureRoute): Session = when (route) {
    FeatureRoute.Connected -> copy(panel=Panel.BankConnections,feature=route,bankConnection=bankConnection?:ledger?.let(::sampleBank),bankConnectionId=null)
    FeatureRoute.AccountList -> copy(tab = Tab.Accounts, panel = null,groupReturnId=null)
    FeatureRoute.Automations -> copy(panel=Panel.Automations,feature=route,ledger=ledger?.pauseInvalidRules(),autoResult=null)
    FeatureRoute.Journal -> copy(tab = Tab.Journal, panel = null, filters = JournalFilter(), filter = "")
    else -> copy(panel = route.target ?: Panel.Feature, feature = route,groupReturnId=null)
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
internal fun CashSummary(month: MonthView) {
    val s = style
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.card).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Label(s("Arus kas bersih", "Net cash flow"), 12, color = s.muted)
        FittedRollingMoney(month.income - month.expense, 26, signed = true)
        Hairline()
        @Composable fun Item(title: String, amount: Long, ink: androidx.compose.ui.graphics.Color, mod: Modifier) {
            Column(mod) {
                Label(title,11,color=s.muted)
                FittedRollingMoney(amount,15,ink)
            }
        }
        if (LocalDensity.current.fontScale>1.2f || maxOf(month.income,month.expense)>999999999L) {
            Item(s("Pemasukan","Income"),month.income,s.green,Modifier.fillMaxWidth())
            Item(s("Pengeluaran","Expenses"),month.expense,s.red,Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Item(s("Pemasukan","Income"),month.income,s.green,Modifier.weight(1f))
            Item(s("Pengeluaran","Expenses"),month.expense,s.red,Modifier.weight(1f))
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
private fun PeriodGrid(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val periods = ledger.months
    val active = periods[session.offset.coerceIn(periods.indices)].month
    val years = remember(periods) { periods.map { it.month.year }.distinct().sorted() }
    var year by remember(active,years) { mutableIntStateOf(years.indexOf(active.year)) }
    val focus = years[year]
    val columns = if (LocalDensity.current.fontScale > 1.25f) 2 else 3
    val lookup = remember(periods) { periods.withIndex().associate { it.value.month to it.index } }
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
        Action("‹",Modifier.width(48.dp).testTag("year-prev").semantics {
            contentDescription=s("Tahun sebelumnya","Previous year")
        },enabled=year>0) { year-- }
        Label(focus.toString(),18,true,modifier=Modifier.weight(1f).semantics { heading() },align=TextAlign.Center)
        Action("›",Modifier.width(48.dp).testTag("year-next").semantics {
            contentDescription=s("Tahun berikutnya","Next year")
        },enabled=year<years.lastIndex) { year++ }
    }
    val progress=rememberReveal(focus,210)
    Column(Modifier.fillMaxWidth().selectableGroup(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
        (1..12).chunked(columns).forEachIndexed { index, group ->
            Row(Modifier.fillMaxWidth().revealAt(progress,index,6f),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                group.forEach { number ->
                    val value=java.time.YearMonth.of(focus,number)
                    val position=lookup[value]
                    val selected=active==value
                    val name=s.month(value)
                    Box(Modifier.weight(1f).heightIn(min=54.dp).testTag("period-$value")
                        .semantics { contentDescription=name }
                        .motionSelect(selected,enabled=position!=null) {
                            if (position!=null) model.update {
                                if (panel!=Panel.Period || this.ledger?.months?.getOrNull(position)?.month!=value) this
                                else if(tab==Tab.Journal) copy(offset=position,panel=null,
                                    filters=filters.copy(monthOnly=true,window=null,from=null,until=null))
                                else copy(offset=position,panel=null)
                            }
                        }.background(if(selected)s.text else s.field,RoundedCornerShape(17.dp)),
                        contentAlignment=Alignment.Center) {
                        Label(name.substringBefore(' '),14,selected,
                            if(selected)s.actionText else if(position==null)s.muted.copy(.5f) else s.text)
                    }
                }
            }
        }
    }
}

@Composable
internal fun ExtendedPanel(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val month = ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)]
    when (session.panel) {
        Panel.Period -> PeriodGrid(session, ledger, model)
        Panel.Report -> {
            val report = session.report
            if(report in setOf(ReportKind.Pivot,ReportKind.NetWorth,ReportKind.Drivers,ReportKind.Trends,
                ReportKind.CashFlow,ReportKind.Spending)) ReportPeriod(ledger,month,model)
            when (report) {
                ReportKind.Pivot -> PivotPanel(ledger,month,model)
                ReportKind.Spending -> {
                    FittedRollingMoney(month.expense, 29)
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { SpendingDonut(month, Modifier.size(145.dp)) }
                    CatalogGroup { month.spending.forEachIndexed { i, (category, amount) ->
                        if (i > 0) SheetRule()
                        CatalogRow(category.name, amount = amount, tint = pigment(category.color),
                            open = { model.update { copy(tab = Tab.Journal, panel = null,
                                filters = JournalFilter(categoryId = category.id, monthOnly = true, kind=Kind.Expense, cashOnly=true), filter = "") } })
                    } }
                }
                ReportKind.CashFlow -> {
                    CashSummary(month)
                    MonthlyBars(ledger, month)
                    Action(s("Lihat transaksi arus kas","View cash flow entries"),Modifier.fillMaxWidth().testTag("flow-journal")) {
                        model.update { openJournal(JournalFilter(monthOnly=true,cashOnly=true)) }
                    }
                }
                ReportKind.Trends -> TrendsReport(ledger,month,model)
                ReportKind.NetWorth -> AccountHistory(ledger,month)
                ReportKind.InvestmentCalculator -> InvestmentCalculator(ledger)
                ReportKind.Fire -> FirePanel(session,ledger,model)
                ReportKind.Contributions -> ContributionsPanel(ledger,model)
                ReportKind.Drivers -> DriverReport(ledger,month)
            }
        }
        Panel.AccountDetail -> AccountDetails(session,ledger,model)
        Panel.AccountCreate, Panel.AccountEdit -> AccountEditor(session,ledger,model)
        Panel.AccountAdjust -> AccountAdjustment(session,ledger,model)
        Panel.AccountSort -> AccountSortPanel(session,model)
        Panel.Currencies -> CatalogGroup { CatalogRow("IDR · Rupiah", s("Mata uang fixture offline", "Offline fixture currency")) }
        Panel.Appearance -> {
            Action(s("Terang", "Light"), Modifier.fillMaxWidth(), session.dark == false) { model.update { copy(dark = false) } }
            Action(s("Gelap", "Dark"), Modifier.fillMaxWidth(), session.dark == true) { model.update { copy(dark = true) } }
            Action(s("Ikuti sistem", "System"), Modifier.fillMaxWidth(), session.dark == null) { model.update { copy(dark = null) } }
        }
        Panel.Language -> {
            Action("Indonesia", Modifier.fillMaxWidth(), session.english == false) { model.update { copy(english = false) } }
            Action("English", Modifier.fillMaxWidth(), session.english == true) { model.update { copy(english = true) } }
            Action(s("Ikuti sistem", "System"), Modifier.fillMaxWidth(), session.english == null) { model.update { copy(english = null) } }
        }
        Panel.Feature -> {
            Label(session.feature?.let(s::featureName).orEmpty(), 19, true)
            Label(s("Menu ini tetap tercatat. Modul asli belum tersambung ke versi percobaan offline.",
                "This route is preserved. Its original module is not connected in the offline trial."), color = s.muted)
        }
        else -> Unit
    }
}
