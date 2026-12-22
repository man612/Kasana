package id.lajur.lab

import id.lajur.mobile.checkedSum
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

// Keep the destination readable on the first frame. Stagger only the
// last part of the fade and a small displacement, using one page clock.
private fun Modifier.tabItem(progress:State<Float>,index:Int)=
    revealAt(progress,index,travel=15f,initialAlpha=.60f)

// A shared heading, with the contribution calculated by the owning ledger.
@Composable
internal fun JournalDayHeading(date: java.time.LocalDate, today: java.time.LocalDate,
    net: java.math.BigInteger, count: Int, transfersOnly: Boolean, modifier: Modifier = Modifier) {
    val s = style
    val amount = (if (net.signum() > 0) "+" else "") + s.grossMoney(net)
    val dayName = date.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL,
        if (s.english) java.util.Locale.ENGLISH else java.util.Locale.forLanguageTag("id-ID"))
    val dateLabel = if (date == today) s("Hari ini", "Today")
        else if (date == today.minusDays(1)) s("Kemarin", "Yesterday") else dayName
    val fullDate = s.day(date) + " " + date.year
    ValuePair(if (count > 1 && !transfersOnly) amount else "", modifier
        .padding(horizontal = 6.dp).padding(top = 7.dp, bottom = 9.dp)
        .testTag("journal-day-" + date).clearAndSetSemantics {
            heading()
            contentDescription = fullDate + if (transfersOnly) s(", transfer", ", transfers")
                else s(", arus bersih ", ", net flow ") + amount
        }, if (net.signum() > 0) s.green else s.muted, 12) {
        Label(dateLabel + "  ·  " + fullDate, 13, true, if (date == today) s.blue else s.muted)
    }
}

@Composable
internal fun Workspace(source: State<Session>, ledger: Ledger, scroll: LazyListState, model: LabModel, renderTab: Tab) {
    val session by remember(source) { derivedStateOf(structuralEqualityPolicy()) { source.value.workspace() } }
    val month = ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)]
    val tab = renderTab
    val reveal = rememberReveal(tab,Motion.RevealDuration)
    val filter = session.filter
    val filters = session.filters
    val paired = usePairedWidgets()
    val result = remember(ledger, filter, filters, month.month, tab) {
        if(tab==Tab.Journal) ledger.journalResult(JournalQuery(filter,filters,month.month)) else null
    }
    LaunchedEffect(session.saved) { if (session.saved) scroll.scrollToItem(0) }
    var activityDay by remember(tab,filter,filters,session.offset,session.saved) { mutableStateOf<java.time.LocalDate?>(null) }
    val viewport=if(activityDay==null)scroll else androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.activity.compose.BackHandler(activityDay!=null && source.value.panel==null) { activityDay=null }
    val period = @Composable {
        PeriodRail(month, session.offset, ledger.months.lastIndex,
            open = { model.update { copy(panel = Panel.Period) } }) { n -> model.update { copy(offset = n) } }
    }
    CompositionLocalProvider(LocalIconProgress provides reveal) {
        Column(Modifier.fillMaxSize()) {
            WorkspaceToolbar(tab, session, model, period, activityDay!=null) {
                activityDay=if(activityDay!=null) null else result?.groups?.keys?.maxOrNull()?.coerceAtMost(ledger.asOf)
                    ?: if(filters.monthOnly) minOf(month.month.atEndOfMonth(),ledger.asOf) else ledger.asOf
            }
            WorkspaceList(viewport, tab, ledger, session, month, paired, result, reveal, model, activityDay) { activityDay=it }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceList(scroll: LazyListState, tab: Tab, ledger: Ledger, session: WorkspaceState,
    month: MonthView, paired: Boolean, result: JournalResult?, reveal: State<Float>, model: LabModel, activityDay:java.time.LocalDate?,
    activitySelect:(java.time.LocalDate?)->Unit) {
    val s = style
    val filter = session.filter
    val filters = session.filters
    val stream = if (tab == Tab.Journal) rememberReveal(filters, Motion.RevealDuration) else reveal
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize().softEdges(scroll,s.canvas,false).testTag("workspace"),
        contentPadding = PaddingValues(top = LajurSpacing.related, bottom = 104.dp)) {
        when (tab) {
            Tab.Dashboard -> {
                if (session.startedEmpty && session.offset == 0 && ledger.accounts.size == 1 &&
                    ledger.accounts.single().opening == 0L && ledger.entries.isEmpty() &&
                    ledger.planned.isEmpty() && ledger.bills.isEmpty() && ledger.deleted.isEmpty() &&
                    ledger.catalog.goals.isEmpty() && ledger.catalog.loans.isEmpty()) {
                    item("first-steps") { FirstSteps(ledger.accounts.single(), model) }
                    ledger.catalog.budget?.let { plan ->
                        item("first-budget") {
                            val current=month.month.atDay(1)>=plan.start && month.month.atDay(1)<plan.end
                            val label=if(current)s("Anggaran bulan ini","This month's budget") else s("Periksa periode anggaran","Review budget period")
                            val total=remember(plan) { plan.lines.fold(0L){n,l->checkedSum(n,l.assigned)} }
                            Column(Modifier.padding(top=10.dp)) {
                                CatalogGroup {
                                    CatalogRow(label,s.month(java.time.YearMonth.from(plan.start))+" · "+s("Alokasi","Assigned"),
                                        if(current)total else null,glyph=LajurGlyph.Target,modifier=Modifier.testTag("first-budget"),
                                        open={model.update{if(panel==null && this.ledger?.catalog?.budget==plan)copy(panel=Panel.Budget)else this}})
                                }
                            }
                        }
                    }
                    return@LazyColumn
                }
                val rows=dashboardRows(session.widgets,paired)
                if (rows.isEmpty()) item("no-widgets") {
                    EmptyPanel(LajurGlyph.Tiles,s("Susun dasbormu","Arrange your dashboard"),
                        s("Pilih ringkasan saldo, pengeluaran atau tagihan yang ingin kamu lihat.","Choose balances, spending or bills to display.")) {
                        Action(s("Tambahkan widget", "Add widgets"), Modifier.fillMaxWidth(),true) {
                            model.update { copy(panel = Panel.WidgetLayout, widgetDraft = widgets) }
                        }
                    }
                }
                rows.forEachIndexed { index,row ->
                    item("widgets-"+row.joinToString("-") { it.id.key }) {
                        val single=row.singleOrNull()
                        val surface=Modifier.fillMaxWidth().edgeResponse(scroll,"widgets-"+row.joinToString("-") { it.id.key })
                            .tabItem(reveal,index).padding(bottom=LajurSpacing.item)
                        when {
                            single?.id==WidgetId.Balance -> Box(surface) { BalanceFolio(month,model) }
                            single?.id==WidgetId.Latest -> Box(surface) {
                                RecentActivity(month,ledger,model,if(single.rows>1) 8 else 5)
                            }
                            else -> Row(surface.height(IntrinsicSize.Min),
                                horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                row.forEach { placement ->
                                    val pair=LocalConfiguration.current.screenWidthDp<600 && row.size==2 && row.all { it.id==WidgetId.Spending || it.id==WidgetId.Subscriptions }
                                    val tile=Modifier.weight(1f).then(if(pair) Modifier.aspectRatio(1f) else Modifier.fillMaxHeight())
                                    when(placement.id) {
                                        WidgetId.Spending -> SpendingTile(month,tile) {
                                            model.update { copy(panel=Panel.Report,report=ReportKind.Spending) }
                                        }
                                        WidgetId.Subscriptions -> BillsTile(ledger,tile) {
                                            model.update { copy(panel=Panel.Bills) }
                                        }
                                        else -> WidgetCard(placement,ledger,month,tile,model)
                                    }
                                }
                            }
                        }
                    }
                }
                if(session.offset==0 && ledger.planned.isNotEmpty())item("week-ahead"){WeekAhead(ledger,model)}
            }
            Tab.Accounts -> {
                item("account-folio") { Column(Modifier.tabItem(reveal, 0)) {
                    if (session.walletMode || session.walletHidden) Card {
                        val total = remember(ledger) { AccountMix(ledger.activeBalances()).net }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Label(if(ledger.catalog.accounts.values.any{it.archived})s("Saldo aktif","Active balance")else s("Saldo bersih","Net balance"), 13, true, s.muted, Modifier.weight(1f))
                            Label(ledger.activeBalances().size.toString()+s(" akun"," accounts"),12,color=s.muted)
                        }
                        if (session.walletHidden) Label("••••••",34,true)
                        else {
                            BookBalanceAmount(total, 34)
                            val mix=remember(ledger){AccountMix(ledger.activeBalances())}
                            AccountLayers(mix,Modifier.fillMaxWidth().height(44.dp))
                        }
                    } else AccountPortfolio(ledger) { account ->
                        model.update { openJournal(JournalFilter(accountId=account.id)).copy(groupReturnId=null) }
                    }
                } }
                item("account-title") {
                    Row(Modifier.fillMaxWidth().tabItem(reveal,1).padding(top=LajurSpacing.inset,bottom=LajurSpacing.related),verticalAlignment=Alignment.CenterVertically) {
                        Label(if (session.walletMode) s("Dompet","Wallet") else s("Rekening", "Account list"),
                            15,true,modifier=Modifier.weight(1f))
                        DeckToggle(session.walletMode) { model.update { copy(walletMode = !walletMode) } }
                        Spacer(Modifier.width(LajurSpacing.related))
                        Action(s("Urutkan", "Sort"),Modifier.testTag("account-sort")) {model.update{copy(panel=Panel.AccountSort)}}
                    }
                }
                if (session.walletMode) item("wallet") {
                    WalletDeck(ledger, session.accountSort, model,session.walletHidden)
                } else if (session.walletHidden) item("account-private-list") {
                    Card {
                        Label(s("Saldo dan rincian disembunyikan","Balances and details are hidden"),16,true)
                        Action(s("Tampilkan saldo","Show balances"),Modifier.fillMaxWidth().testTag("private-list-reveal"),true) {
                            model.update { copy(walletHidden=false) }
                        }
                    }
                } else item("account-rows") {
                    Column(Modifier.clip(RoundedCornerShape(LajurSpacing.cardRadius)).background(s.card).padding(horizontal = 12.dp)) {
                        val sorted=remember(ledger,session.accountSort) { ledger.sortedAccounts(session.accountSort) }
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
                if(!session.walletHidden && ledger.catalog.accounts.values.any{it.archived})item("archived-accounts"){
                    val archived=remember(ledger,session.accountSort){ledger.sortedAccounts(session.accountSort,true)}
                    Column(Modifier.padding(top=12.dp)){
                        InsightFold("accounts-archived",s("Rekening arsip","Archived accounts")+" · "+archived.size){
                            CatalogGroup{
                                archived.forEachIndexed{idx,account->
                                    if(idx>0)SheetRule()
                                    CatalogRow(account.name,ledger.groupForAccount(account.id)?.name,
                                        if(session.walletMode && session.walletHidden)null else ledger.balances.getValue(account),
                                        account=account,modifier=Modifier.testTag("archive-"+account.id),open={
                                            model.update{copy(panel=Panel.AccountDetail,selectedAccountId=account.id,groupReturnId=null)}
                                        })
                                }
                            }
                        }
                    }
                }
                if(!session.walletHidden) item("account-groups") {
                    Column(Modifier.padding(top=12.dp).clip(RoundedCornerShape(LajurSpacing.cardRadius)).background(s.card)
                        .padding(horizontal=4.dp,vertical=3.dp)) {
                        CatalogRow(s("Grup akun","Account groups"),ledger.catalog.accountGroups.size.toString()+s(" grup"," groups"),glyph=LajurGlyph.Group,
                            modifier=Modifier.testTag("account-groups"),open={model.update{copy(panel=Panel.AccountGroups,selectedAccountGroupId=null,accountGroupIssue=null)}})
                    }
                }
                if(!session.walletHidden && !session.walletMode && ledger.catalog.accounts.values.any { it.creditLimit>0 }) {
                    item("credit-usage") { Column(Modifier.padding(top=12.dp)) { CreditOverview(ledger,model) } }
                }
                if(ledger.planned.isNotEmpty() && !session.walletHidden)item("account-risk"){AccountRisk(ledger,model)}
                if(!session.walletHidden) item("account-navigation") {
                    Column(Modifier.tabItem(reveal, 2)) {
                        Section(s("Akun & aset lainnya", "Accounts & assets"), Modifier.padding(top = LajurSpacing.section, bottom = LajurSpacing.item))
                        MenuGroup(FeatureRoute.entries.filter { it.family == FeatureFamily.Assets && it != FeatureRoute.AccountList }, model)
                    }
                }
            }
            Tab.Journal -> {
                val summary = requireNotNull(result)
                val records = if(activityDay==null) summary.groups else summary.groups.filterKeys { it==activityDay }
                if (activityDay!=null) item("activity-map") {
                    Column(Modifier.fillMaxWidth().padding(bottom=12.dp)) {
                        ActivityMap(summary,ledger,activityDay,filters.active || filter.isNotBlank(),{ activitySelect(it) }) {
                            activitySelect(null)
                            model.update { copy(filters=filters.copy(monthOnly=false,window=null,from=activityDay,until=activityDay)) }
                        }
                    }
                } else item("journal-filters") {
                    Column(Modifier.tabItem(reveal, 0)) {
                    if (records.isNotEmpty() || filters.active || filter.isNotBlank())
                        JournalHeader(filter,filters,ledger,summary,model,session.showUpcoming)
                    if (session.saved || session.canUndo) JournalChange(model, session.saved, session.canUndo)
                    if (ledger.deleted.isNotEmpty() && (records.isEmpty() || session.canUndo)) {
                        Action(s("Buka sampah", "Open trash") + " · " + ledger.deleted.size,
                            Modifier.fillMaxWidth().padding(top = 8.dp).testTag("journal-trash")) {
                            model.update {
                                if (this.ledger !== ledger || panel != null) this
                                else copy(panel = Panel.Trash, selectedTrashId = null, trashFailed = false)
                            }
                        }
                    }
                    if (records.isNotEmpty()) JournalPeriods(JournalQuery(filter,filters,month.month),ledger,summary,model)
                    }
                }
                if (records.isEmpty() && activityDay==null) item("empty") {
                    val first = filter.isBlank() && !filters.active
                    val detail = when {
                        first && ledger.planned.isNotEmpty() -> s("Transaksi terencana belum mengubah saldo.",
                            "Planned transactions do not affect your balance yet.")
                        first -> s("Catat uang masuk atau keluar.",
                            "Record your first income or expense.")
                        filters.active && filter.isNotBlank() -> s("Coba kata lain atau ubah filter.", "Try a different search or edit filters.")
                        filters.active -> s("Periksa periode dan filter yang dipilih.", "Check the period and filters.")
                        else -> s("Coba kata lain atau hapus pencarian.", "Try another term or clear the search.")
                    }
                    EmptyPanel(if (first) LajurGlyph.List else LajurGlyph.Sliders,
                        if (first) s("Jurnal masih kosong", "No entries yet") else s("Tidak ada transaksi yang cocok", "No matching transactions"),
                        detail, Modifier.padding(top = if (first && !session.canUndo) 12.dp else 20.dp).testTag("journal-empty")) {
                        if (first) {
                            Action(s("Catat transaksi", "Record a transaction"),
                                Modifier.fillMaxWidth().testTag("empty-add"), primary = true, onClick = model::openEditor)
                            Action(s("Lihat rencana", "View plans"), Modifier.fillMaxWidth().testTag("journal-planned")) {
                                model.update { copy(panel = Panel.Planned) }
                            }
                        }
                        if (filter.isNotBlank()) Action(s("Hapus pencarian", "Clear search"),
                            Modifier.fillMaxWidth().testTag("clear-query")) { model.update { copy(filter = "") } }
                        if (filters.active && filters.source == null && filter.isBlank())
                            Action(s("Lihat semua transaksi", "Show all entries"),
                                Modifier.fillMaxWidth().testTag("empty-reset"), primary = true) {
                                model.update { copy(filters = JournalFilter()) }
                            }
                        if (filters.active) Action(s("Ubah filter", "Edit filters"),
                            Modifier.fillMaxWidth().testTag("empty-filters")) { model.update { copy(panel = Panel.Filters) } }
                    }
                }
                records.entries.forEachIndexed { groupIndex, (date, rows) ->
                    if(activityDay==null) item(date.toString(), "day") {
                        val net = remember(summary, date) { summary.netOn(date) }
                        JournalDayHeading(date, ledger.asOf, net.toBigInteger(), rows.size,
                            filters.kind == Kind.Transfer, Modifier.edgeResponse(scroll,date.toString())
                                .revealAt(stream,groupIndex+1,travel=5f,initialAlpha=.75f))
                    }
                    itemsIndexed(rows, key = { _, it -> it.id }, contentType = { _, _ -> "entry" }) { index, e ->
                        // Adjacent lazy items share a surface. Keep each receipt independently addressable.
                        val top=if(index==0)22.dp else 0.dp
                        val bottom=if(index==rows.lastIndex)22.dp else 0.dp
                        Column(Modifier.then(if(LocalReducedMotion.current) Modifier else Modifier.animateItem(fadeInSpec=null,fadeOutSpec=null,placementSpec=spring(Motion.TravelDamping,Motion.LayoutStiffness)))
                            .edgeResponse(scroll,e.id).fillMaxWidth()
                            .clip(RoundedCornerShape(top,top,bottom,bottom)).background(s.card)
                            .padding(horizontal=LajurSpacing.inset)) {
                            CompositionLocalProvider(LocalIconProgress provides stream, LocalBeat provides (groupIndex+index).coerceAtMost(5)*2) {
                            EntryLine(e, model, refunds=ledger.refundIndex,
                                contribution=summary.contributions[e.id]?.takeIf {
                                    e.isCashFlow && (filters.categoryId!=null || filters.source is JournalSource.Allocation || filters.source is JournalSource.Line) && it!=e.signed
                                })
                            }
                            if(index<rows.lastIndex) Box(Modifier.padding(start=52.dp)) { Hairline() }
                        }
                    }
                }
            }
            Tab.Analysis -> {
                item("cashflow") {
                    Box(Modifier.tabItem(reveal, 1)) {
                        if(session.startedEmpty && ledger.entries.isEmpty() && session.offset==0)
                            EmptyPanel(LajurGlyph.Chart,s("Belum ada arus kas","No cash flow yet"),
                                s("Setelah kamu mencatat transaksi, bandingkan pemasukan dan pengeluaran di sini.",
                                    "Record transactions to compare your income and spending here.")) {
                                Action(s("Catat transaksi","Record a transaction"),Modifier.fillMaxWidth().testTag("analysis-first-entry"),true,onClick=model::openEditor)
                            }
                        else CashFlow(month,ledger,model)
                    }
                }
                item("analysis-reports") {
                    Column(Modifier.tabItem(reveal, 2)) {
                        Section(s("Laporan keuangan", "Financial reports"), Modifier.padding(top = LajurSpacing.section, bottom = LajurSpacing.item))
                        val investment=ReportKind.Drivers.ordinal
                        for(group in listOf(ReportKind.entries.take(investment),ReportKind.entries.drop(investment))) {
                        if(group.first()==ReportKind.Drivers)
                            Section(s("Investasi dan target","Investing and goals"),Modifier.padding(top=LajurSpacing.section,bottom=LajurSpacing.item))
                        CatalogGroup { group.forEachIndexed { index, report ->
                            if (index > 0) Box(Modifier.padding(start=64.dp)){Hairline()}
                            CatalogRow(s.reportName(report),s.reportDescription(report),glyph=report.glyph(),
                                modifier=Modifier.testTag("report-"+report.name),open = {
                                model.update { copy(panel = Panel.Report, report = report) }
                            })
                        } }
                        }
                    }
                }
            }
        }
    }
}

internal data class WorkspaceState(val tab: Tab, val offset: Int, val filter: String, val saved: Boolean,
    val filters: JournalFilter, val widgets: List<WidgetPlacement>, val canUndo: Boolean, val accountSort: AccountSort,val showUpcoming:Boolean, val walletMode:Boolean = false,val walletHidden:Boolean=false,val startedEmpty:Boolean=false)

internal fun Session.workspace(): WorkspaceState =
    WorkspaceState(tab, offset, filter, tab == Tab.Journal && saved, filters, widgets, undoLedger != null, accountSort,general.showUpcoming,walletMode,walletHidden,startedEmpty)

@Composable
private fun Section(value: String, modifier: Modifier = Modifier) {
    Label(value, 17, true, modifier = modifier.semantics { heading() })
}

@Composable
internal fun BareAction(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, action: () -> Unit) {
    Box(modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp).componentEntrance(4).clip(CircleShape)
        .motionClick(enabled = enabled, onClick = action).padding(horizontal = 8.dp),
        contentAlignment = Alignment.Center) {
        Label(text, 13, true, if (enabled) style.text else style.muted)
    }
}

@Composable
private fun WorkspaceToolbar(tab: Tab, state: WorkspaceState, model: LabModel, period: @Composable () -> Unit,
    activity:Boolean, toggleActivity:()->Unit) {
    val s = style
    val monthly = state.filters.monthOnly
    val dated = tab == Tab.Dashboard || tab == Tab.Analysis || (tab == Tab.Journal && monthly)
    val hasTool = when (tab) {
        Tab.Dashboard -> true
        Tab.Analysis -> false
        else -> true
    }
    val title = when (tab) {
        Tab.Dashboard -> "Lajur."
        Tab.Journal -> if(activity) s("Aktivitas","Activity") else s("Jurnal","Journal")
        else -> s.tab(tab)
    }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("toolbar").padding(vertical = 4.dp)) {
        val scale = LocalDensity.current.fontScale
        val reserve = when (tab) {
            Tab.Dashboard -> 122
            Tab.Analysis -> 152
            else -> if (s.english) 231 else 214
        }
        // Reserve two full arrow targets plus the month label before allocating a title.
        val compactHome = (tab==Tab.Dashboard && scale<=1.35f && maxWidth<(192+reserve*scale).dp) ||
            (tab==Tab.Journal && monthly && scale<=1.25f && maxWidth>=310.dp && maxWidth<(192+reserve*scale).dp)
        val wrap = dated && !compactHome && maxWidth < ((if (hasTool) 192 else 144) + reserve * scale).dp
        Column {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                if (compactHome) {
                    period()
                    Spacer(Modifier.weight(1f))
                } else {
                    Label(title,26,true,modifier=Modifier.weight(1f).semantics { heading() })
                    if (dated && !wrap) period()
                }
                if (tab==Tab.Accounts) WalletVisibility(state.walletHidden) {
                    model.update { copy(walletHidden=!walletHidden) }
                }
                if (tab==Tab.Journal) ToolbarAction(
                    if(activity) s("Daftar transaksi","Transaction list") else s("Peta aktivitas","Activity map"),
                    if(activity) LajurGlyph.List else LajurGlyph.Activity,Modifier.testTag("journal-map"),toggleActivity)
                if (hasTool) when (tab) {
                    Tab.Dashboard -> WidgetAction(model)
                    Tab.Accounts -> ToolbarAction(s("Tambah akun", "Add account"), LajurGlyph.Plus) {
                        model.update { copy(panel = Panel.AccountCreate, saveFailed = false) }
                    }
                    Tab.Journal -> ToolbarAction(if (monthly) s("Semua tanggal", "All dates") else s("Pilih bulan", "Pick month"),
                        if (monthly && !activity) LajurGlyph.List else LajurGlyph.Calendar) {
                        model.update { if (filters.monthOnly) copy(filters = filters.copy(monthOnly = false))
                            else copy(panel = Panel.Period) }
                    }
                    else -> Unit
                }
                ToolbarAction(s("Menu", "Menu"), null, Modifier.testTag("directory")) {
                    model.update { copy(panel = Panel.Directory) }
                }
            }
            if (wrap) Box(Modifier.fillMaxWidth().padding(top=4.dp)) { period() }
        }
    }
}

@Composable
private fun WidgetAction(model: LabModel) {
    ToolbarAction(style("Atur widget", "Customize widgets"), LajurGlyph.Sliders, Modifier.testTag("balance-config")) {
        model.update { copy(panel = Panel.WidgetLayout, widgetDraft = widgets) }
    }
}

@Composable
private fun ToolbarAction(label: String, glyph: LajurGlyph?, modifier: Modifier = Modifier, action: () -> Unit) {
    val s = style
    Box(modifier.size(48.dp).motionIconClick(onClick = action)
        .semantics { contentDescription = label }, contentAlignment = Alignment.Center) {
        Box(Modifier.size(LajurSpacing.iconFace).componentEntrance(if(glyph==null)4 else 2,true).iconControlFace(s.card, 21.dp), contentAlignment = Alignment.Center) {
            if (glyph != null) LajurIcon(glyph, s.text)
            else Canvas(Modifier.size(20.dp)) {
                val side = size.width * .37f
                val step = size.width * .55f
                for (i in 0..3) drawRoundRect(s.text,
                    topLeft = Offset(size.width * .04f + (i % 2) * step, size.height * .04f + (i / 2) * step),
                    size = Size(side, side), cornerRadius = CornerRadius(1.8.dp.toPx()),
                    style = Stroke(1.6.dp.toPx()))
            }
        }
    }
}

@Composable
private fun PeriodRail(month: MonthView, offset: Int, last: Int, open: () -> Unit, change: (Int) -> Unit) {
    val s = style
    val canGoBack = offset < last
    val canGoForward = offset > 0
    BookPeriodRail(month.month, s.month(month.month), "period-picker",
        s("Bulan sebelumnya", "Previous month"), s("Bulan berikutnya", "Next month"),
        canGoBack, canGoForward, open, { change(offset + 1) }, { change(offset - 1) })
}

// Navigation and motion are shared. Each surface decides its own calendar,
// eligibility, and whether the period opens a picker or an inline editor.
@Composable
internal fun BookPeriodRail(identity: Any, title: String, tag: String,
    backLabel: String, nextLabel: String, canBack: Boolean, canNext: Boolean,
    open: () -> Unit, previous: () -> Unit, next: () -> Unit, wide: Boolean = false) {
    val s = style
    Row(Modifier.controlFace(s.card, 48.dp), verticalAlignment = Alignment.CenterVertically) {
        BareAction("‹", Modifier.testTag(tag + "-back").semantics { contentDescription = backLabel },
            canBack, previous)
        val center = if (wide) Modifier.weight(1f) else Modifier
        Box(center.sizeIn(minWidth = 48.dp, minHeight = 48.dp)
            .motionClick(onClick = open).testTag(tag), contentAlignment = Alignment.Center) {
            val reveal = rememberReveal(identity, Motion.ChoiceDuration)
            Label(title, 11, true, modifier = Modifier.graphicsLayer {
                val p = reveal.value
                translationY = (1f - p) * 4.dp.toPx()
                alpha = .68f + .32f * p
            })
        }
        BareAction("›", Modifier.testTag(tag + "-next").semantics { contentDescription = nextLabel },
            canNext, next)
    }
}

@Composable
private fun RecentActivity(month: MonthView,ledger: Ledger,model: LabModel,count: Int) {
    val s=style
    Column(Modifier.fillMaxWidth().testTag("widget-latest-records"),
        verticalArrangement=Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
            Label(s("Transaksi terbaru","Recent activity"),17,true,modifier=Modifier.weight(1f).padding(start=4.dp))
            BareAction(s("Semua  ›","See all  ›"),Modifier.testTag("all-transactions")) {
                model.update { openJournal(JournalFilter()) }
            }
        }
        if(month.entries.isEmpty()) Label(s("Belum ada transaksi bulan ini.","No records this month."),
            13,color=s.muted,modifier=Modifier.padding(bottom=10.dp))
        month.entries.take(count).groupBy { it.date }.forEach { (day,rows) ->
            // A dashboard subset is not a complete day total. Use the
            // actual day heading without presenting a misleading subtotal.
            Label(s.day(day),12,true,s.muted,Modifier.padding(start=6.dp,top=8.dp,bottom=2.dp).semantics { heading() })
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(s.card)
                .padding(horizontal=LajurSpacing.inset)) {
                rows.forEachIndexed { index,row ->
                    key(row.id) {
                        CompositionLocalProvider(LocalBeat provides (index*2).coerceAtMost(10)) {
                            if (index>0) Box(Modifier.padding(start=52.dp)) { Hairline() }
                            EntryLine(row,model,refunds=ledger.refundIndex)
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BalanceFolio(month: MonthView, model: LabModel) {
    val s=style
    val delta=Math.subtractExact(month.closing,month.opening)
    val ink=if(delta<0)s.red else if(delta>0)s.green else s.muted
    Column(Modifier.fillMaxWidth().testTag("widget-balance-trend").clip(RoundedCornerShape(22.dp))
        .background(s.card).padding(horizontal=LajurSpacing.inset,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Column(Modifier.fillMaxWidth().testTag("balance").motionClick { model.update { copy(panel=Panel.Trend) } },
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label(s("Saldo rekening","Account balance"),14,true,s.muted,
                        Modifier.semantics { heading() })
                }
                ChoiceChevron()
            }
            BookBalanceAmount(month.closing.toBigInteger(), 36, Modifier.testTag("home-closing"))
            FlowRow(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),
                verticalArrangement=Arrangement.spacedBy(2.dp)) {
                Box(Modifier.background(ink.copy(.10f),RoundedCornerShape(9.dp)).padding(horizontal=7.dp,vertical=3.dp)) {
                    RollingMoney(delta,12,ink,signed=true)
                }
                Label(s("sejak awal bulan","since month start"),11,color=s.muted,modifier=Modifier.padding(vertical=2.dp))
            }
        }
        // The actual observed balance line is the artwork, not an icon
        // placed atop a generic card. The opening observation anchors it.
        Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(s.field)
            .motionClick { model.update { copy(panel=Panel.Trend) } }.padding(10.dp),
            verticalArrangement=Arrangement.spacedBy(5.dp)) {
            Trend(month,Modifier.fillMaxWidth().height(82.dp))
            ValuePair(s.money(month.opening),Modifier.fillMaxWidth(),s.muted,11) {
                Label(s("Saldo awal bulan","Opening balance"),11,color=s.muted)
            }
        }
        Hairline()
        @Composable fun Shortcut(label:String,mod:Modifier,go:()->Unit) {
            Row(mod.heightIn(min=48.dp).motionClick(onClick=go)
                .padding(horizontal=4.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.Center) {
                Label(label,12,true,align=TextAlign.Center)
                Spacer(Modifier.width(3.dp))
                ChoiceChevron()
            }
        }
        if (LocalDensity.current.fontScale>1.25f) Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
            Shortcut(s("Detail tren","Explore trend"),Modifier.fillMaxWidth()) { model.update { copy(panel=Panel.Trend) } }
            Shortcut(s("Akun","Accounts"),Modifier.fillMaxWidth()) { model.update { copy(tab=Tab.Accounts) } }
            Shortcut(s("Portofolio","Portfolio"),Modifier.fillMaxWidth()) { model.update { openFeature(FeatureRoute.Investments) } }
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            Shortcut(s("Detail tren","Trend"),Modifier.weight(1f).fillMaxHeight()) { model.update { copy(panel=Panel.Trend) } }
            Shortcut(s("Akun","Accounts"),Modifier.weight(1f).fillMaxHeight()) { model.update { copy(tab=Tab.Accounts) } }
            Shortcut(s("Portofolio","Portfolio"),Modifier.weight(1f).fillMaxHeight()) { model.update { openFeature(FeatureRoute.Investments) } }
        }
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
private fun AccountLine(account: Account, balance: Long, info: AccountInfo?, open: () -> Unit) {
    val s = style
    BookAccountLine(account.name, account.withProvider(s.accountKind(info?.kind)), balance,
        "account-" + account.id, open) { AccountMark(account, captioned = true) }
}

@Composable
private fun CashFlow(month: MonthView, ledger: Ledger, model: LabModel) {
    val s=style
    val net=Math.subtractExact(month.income,month.expense)
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(LajurSpacing.cardRadius)).background(s.card).padding(LajurSpacing.inset),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        Column(Modifier.fillMaxWidth().testTag("analysis-net")
            .motionClick { model.update { copy(panel=Panel.Report,report=ReportKind.CashFlow) } },
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                Label(s("Arus kas bersih","Net cash flow"),14,true,s.muted,Modifier.weight(1f))
                ChoiceChevron()
            }
            FittedRollingMoney(net,34,if(net<0)s.red else s.text,signed=true)
            Label(s("Tanpa transfer dan koreksi saldo","Excludes transfers and balance corrections"),11,color=s.muted)
        }
        MonthlyBars(ledger,month,model)
        @Composable fun Metric(income:Boolean,mod:Modifier) {
            val kind=if(income)Kind.Income else Kind.Expense
            val tone=if(income)s.green else s.red
            Column(mod.heightIn(min=54.dp).testTag("flow-"+kind.name).motionClick {
                model.update { openJournal(JournalFilter(monthOnly=true,kind=kind,cashOnly=true)) }
            }.background(s.field,RoundedCornerShape(15.dp)).padding(horizontal=LajurSpacing.item,vertical=10.dp),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).background(tone,CircleShape))
                    Label(if(income)s("Pemasukan","Income") else s("Pengeluaran","Expenses"),11,
                        color=s.muted,modifier=Modifier.weight(1f))
                    ChoiceChevron()
                }
                FittedRollingMoney(if(income)month.income else month.expense,15,tone,minSize=12)
            }
        }
        if(LocalDensity.current.fontScale>1.15f || maxOf(month.income,month.expense)>999999999L) {
            Metric(true,Modifier.fillMaxWidth())
            Metric(false,Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Metric(true,Modifier.weight(1f).fillMaxHeight())
            Metric(false,Modifier.weight(1f).fillMaxHeight())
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
        ValuePair(style.money(amount), Modifier.weight(1f)) {
          Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Label(category.name, 13, true)
            if (total > 0) Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(style.field)) {
                Box(Modifier.fillMaxWidth((amount.toDouble() / total).toFloat().coerceIn(0f, 1f)).fillMaxHeight().background(tone))
            }
          }
        }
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
internal fun EntryLine(e: Entry, model: LabModel, origin: Panel? = null, refunds: RefundIndex? = null, contribution: Long? = null, showDate:Boolean=false) {
    val s = style
    BookJournalRow(JournalItem(e.note.ifBlank { e.category.name }, e.signed, e.isCashFlow),
        tag = "journal-record-" + e.id, mark = { Entity(e.category) },
        open = { model.update { copy(panel = Panel.Receipt, receipt = e, receiptOrigin = origin) } }) {
            if(e.outsideWallet)Label(s("Transfer luar buku","Outside-wallet transfer"),12,color=s.muted)
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                AccountMark(e.account,17.dp)
                val caption = if(showDate) s.day(e.date) + "  ·  " + e.account.name else e.account.name
                Label(caption, 12, color = s.muted, lines=2)
            }
            if (contribution!=null) Label(s("Porsi ","Share ")+s.money(contribution,true),12,color=s.muted)
            else if (refunds != null && refunds.linked(e.id)) {
                val net = refunds.net(e).signed
                Label(if (net == e.signed) s("Pengembalian ditangguhkan","Refund paused")
                    else s("Bersih ","Net ")+s.money(net,true), 12, color=s.muted,
                    modifier=Modifier.testTag("journal-net-"+e.id))
            }
    }
}

@Composable
internal fun Trend(month: MonthView, modifier: Modifier, selected: Int = month.points.lastIndex,
    showGuide: Boolean = false, tracking: Boolean = false) {
    val points = month.points
    val s = style
    val description = s.day(points[selected].date) + ": " + s.money(points[selected].value)
    val reduced = LocalReducedMotion.current
    val chartReveal = rememberReveal(month.month, Motion.ChartDuration)
    val visualSelection = animateFloatAsState(selected.toFloat(),
        if (reduced || tracking) snap() else spring(.90f, 500f), label = "Trend marker")
    Spacer(modifier.semantics { contentDescription = description }.padding(6.dp).drawWithCache {
        val low = points.minOf { it.value }
        val range = points.maxOf { it.value } - low
        val coords = points.mapIndexed { index, point ->
            val x = size.width * index / maxOf(1, points.lastIndex)
            val y = if (range == 0L) size.height / 2 else size.height * (1f - (point.value - low).toFloat() / range)
            Offset(x, y)
        }
        // Ordinates equal the observations; no invented extrema between dates.
        val slopes=FloatArray(coords.size) { i ->
            val left=coords[i].y-coords[(i-1).coerceAtLeast(0)].y
            val right=coords[(i+1).coerceAtMost(coords.lastIndex)].y-coords[i].y
            if(left*right<=0f) 0f else 2f*left*right/(left+right)
        }
        val path = Path().apply {
            moveTo(coords[0].x, coords[0].y)
            // Monotone Hermite tangents preserve each observation and flatten at extrema.
            for (index in 1..coords.lastIndex) {
                val a = coords[index - 1]
                val b = coords[index]
                val dx=(b.x-a.x)/3f
                cubicTo(a.x+dx, a.y+slopes[index-1]/3f, b.x-dx, b.y-slopes[index]/3f, b.x, b.y)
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
        val wash = Brush.verticalGradient(listOf(s.blue.copy(.28f), s.blue.copy(.00f)))
        val edge=Brush.horizontalGradient(0f to s.blue.copy(.24f),.09f to s.blue,.91f to s.blue,1f to s.blue.copy(.55f))
        onDrawBehind {
            // Reveal the observed path rather than synthesizing intermediate financial data.
            val visible = Motion.smooth(chartReveal.value)
            clipRect(right = size.width * visible + outer) {
                if (coords.size > 1) drawPath(area, wash)
                drawPath(path, edge, style = line)
            }
            val v = visualSelection.value.coerceIn(0f, coords.lastIndex.toFloat())
            val index = v.toInt()
            val ratio = v - index
            val a = coords[index]
            val b = coords[(index + 1).coerceAtMost(coords.lastIndex)]
            val t=ratio
            val u=1f-t
            val dot=Offset(a.x+(b.x-a.x)*t,
                u*u*u*a.y+3*u*u*t*(a.y+slopes[index]/3f)+3*u*t*t*(b.y-slopes[(index+1).coerceAtMost(coords.lastIndex)]/3f)+t*t*t*b.y)
            val markerAlpha = Motion.smooth((visible - .70f) / .30f)
            if (showGuide) {
                drawLine(s.blue.copy(alpha=.38f*markerAlpha),Offset(dot.x,0f),Offset(dot.x,size.height),1.dp.toPx())
                drawCircle(s.blue.copy(alpha=.15f*markerAlpha),outer*2.4f,dot)
            }
            drawCircle(s.blue.copy(alpha = markerAlpha), outer, dot)
            drawCircle(s.card.copy(alpha = markerAlpha), inner, dot)
        }
    })
}
