package id.lajur.lab

import id.lajur.mobile.ButtonVariant
import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import id.lajur.mobile.checkedSum

// Keep the destination readable on the first frame. Stagger only the
// last part of the fade and a small displacement, using one page clock.
private fun Modifier.tabItem(progress:State<Float>,index:Int)=
    revealAt(progress,index,travel=15f,initialAlpha=.60f)

@Composable
internal fun Workspace(source: State<Session>, ledger: Ledger, model: LabModel, renderTab: Tab, backdrop:GlassSource? = null, retained: LazyListState? = null) {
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
    var activityDay by remember(tab,filter,filters,session.offset,session.saved) { mutableStateOf<java.time.LocalDate?>(null) }
    // Restore the visible lazy item before ReviewMemory rebinds the controls
    // inside it. Save only the index and pixel offset, never a row or its key.
    val viewport = retained ?: key(tab, activityDay != null) { rememberLazyListState() }
    OnScrollHome(viewport) { reduce ->
        if (reduce) viewport.scrollToItem(0) else viewport.animateScrollToItem(0)
    }
    if (tab == Tab.Journal) LaunchedEffect(filter,filters,session.offset.takeIf { filters.monthOnly },session.saved) {
        viewport.scrollToItem(0)
    }
    androidx.activity.compose.BackHandler(activityDay!=null && source.value.panel==null) { activityDay=null }
    val period = @Composable {
        PeriodRail(month, session.offset, ledger.months.lastIndex,
            open = { model.update { copy(panel = Panel.Period) } }) { n -> model.update { copy(offset = n) } }
    }
    var inspected by remember(ledger,tab) { mutableStateOf<Account?>(null) }
    val inspect: (Account)->Unit = remember(ledger,tab) { { account:Account ->
        val now=model.state.value
        if (now.ledger === ledger && now.panel==null) inspected=account
    } }
    inspected?.let { card ->
        val accounts=remember(ledger,session.accountSort) { ledger.sortedAccounts(session.accountSort) }
        if (card in accounts) CardInspector(ledger,accounts,card,{ inspected=null }) { chosen ->
            inspected=null
            model.update {
                if (this.ledger!==ledger || panel!=null) this
                else copy(panel=Panel.AccountDetail,selectedAccountId=chosen.id,groupReturnId=null)
            }
        }
    }
    val reduced = LocalReducedMotion.current
    val density = LocalDensity.current.density
    val scope = rememberCoroutineScope()
    val pocket = tab == Tab.Dashboard && session.widgets.firstOrNull()?.id == WidgetId.Balance && ledger.accounts.isNotEmpty()
    val impulse = if (reduced) null else remember(viewport, density, pocket) { ListMotion(viewport,density,pocket,scope) }
    DisposableEffect(impulse) { onDispose { impulse?.dispose() } }
    if (pocket && impulse != null) LaunchedEffect(viewport,impulse) {
        snapshotFlow { viewport.isScrollInProgress }.collect { moving ->
            if (!moving) {
                withFrameNanos { }
                if (!viewport.isScrollInProgress) impulse.settle(false)
            }
        }
    }
    CompositionLocalProvider(LocalIconProgress provides reveal,LocalInspectCard provides inspect,
        LocalListMotion provides impulse, LocalLeather provides session.leather, LocalInsightTint provides session.insightTint) {
        val header=@Composable {
            // Common toolbar controls keep their pose across page transitions.
            CompositionLocalProvider(LocalIconProgress provides null) {
                WorkspaceToolbar(tab, session, model, period, activityDay!=null) {
                    activityDay=if(activityDay!=null) null else result?.groups?.keys?.maxOrNull()?.coerceAtMost(ledger.asOf)
                        ?: if(filters.monthOnly) minOf(month.month.atEndOfMonth(),ledger.asOf) else ledger.asOf
                }
            }
        }
        WorkspaceGlassLayout(header,viewport,backdrop) { inset ->
            WorkspaceList(viewport,tab,ledger,session,month,paired,result,reveal,model,activityDay,inset,backdrop,source) { activityDay=it }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WorkspaceList(scroll: LazyListState, tab: Tab, ledger: Ledger, session: WorkspaceState,
    month: MonthView, paired: Boolean, result: JournalResult?, reveal: State<Float>, model: LabModel, activityDay:java.time.LocalDate?,
    barHeight:Dp, toolbarSource:GlassSource?, source:State<Session>, activitySelect:(java.time.LocalDate?)->Unit) {
    val s = style
    val filter = session.filter
    val filters = session.filters
    val motion = LocalListMotion.current
    val switching = if (tab == Tab.Journal) changePhase(activityDay != null) else null
    val mode = if (tab == Tab.Accounts) changePhase(session.walletMode) else null
    // Keep retained rows still when a different filter produces the same data.
    val previous = remember(tab,activityDay!=null) { arrayOfNulls<JournalResult>(1) }
    val before = remember(result,activityDay!=null) { previous[0] }
    SideEffect { previous[0]=result }
    // A fold belongs to this workspace, not to a recycled header or a result page.
    val oldestFirst = if (tab == Tab.Journal) rememberReading("journal.oldest"){ mutableStateOf(false) } else null
    // Order only the rendered groups. Report scope, contributions and exports stay in ledger order.
    val journalDays = remember(result, oldestFirst?.value, activityDay) {
        val days = result?.groups.orEmpty()
        when {
            activityDay != null -> days.filterKeys { it == activityDay }
            oldestFirst?.value == true -> days.toSortedMap().mapValues { it.value.asReversed() }
            else -> days
        }
    }
    val journalFold=if(tab==Tab.Journal) rememberReading("journal.fold"){mutableStateOf(JournalFold.Closed)} else null
    if (journalFold!=null) {
        androidx.activity.compose.BackHandler(activityDay==null && journalFold.value!=JournalFold.Closed &&
            source.value.panel==null) { journalFold.value=JournalFold.Closed }
    }
    val stream = if (tab == Tab.Journal) rememberReveal(result to (activityDay != null), Motion.RevealDuration) else reveal
    val arrivals=if(tab==Tab.Journal && activityDay==null && !LocalReducedMotion.current) {
        val flow=remember(scroll,result){ReceiptArrivals(scroll)}
        // Begin unspooling just above the dock.
        val inset=with(LocalDensity.current){104.dp.roundToPx()}
        LaunchedEffect(flow,inset,motion){flow.observe(inset,motion)}
        flow
    } else null
    // Opening a fold already repositions the list every frame. A second
    // spring on every row would make the paper lag and cover the controls.
    val relocating by remember(stream,before) {
        derivedStateOf { before!=null && stream.value<1f }
    }
    LazyColumn(state = scroll, modifier = Modifier.fillMaxSize()
        .then(if (motion == null) Modifier else Modifier.nestedScroll(motion))
        .reform(switching, 0, if (activityDay != null) 1f else -1f).testTag("workspace"),
        contentPadding = PaddingValues(top = LajurSpacing.related+barHeight, bottom = 104.dp)) {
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
                            single?.id==WidgetId.Balance -> Box(surface) { BalanceFolio(month, ledger, session.accountSort, model) }
                            single?.id==WidgetId.Latest -> Box(surface) {
                                RecentActivity(month,ledger,model,if(single.rows>1) 8 else 5)
                            }
                            else -> Row(surface.height(IntrinsicSize.Min),
                                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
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
                item("account-folio") { Column(Modifier.testTag("account-folio").edgeResponse(scroll,"account-folio").tabItem(reveal, 0).reform(mode,0).resizeForContent()) {
                    if (session.walletMode) Card {
                        val balances = remember(ledger) { ledger.activeBalances() }
                        val total = remember(ledger) { AccountMix(balances).net }
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Label(if(ledger.catalog.accounts.values.any{it.archived})s("Saldo aktif","Active balance")else s("Saldo bersih","Net balance"), 13, true, s.muted, Modifier.weight(1f))
                            LajurIcon(LajurGlyph.Cards,s.blue,Modifier.size(18.dp))
                            Spacer(Modifier.width(LajurSpacing.compact))
                            Label(balances.size.toString()+s(" akun"," accounts"),12,true,s.blue)
                        }
                        BookBalanceAmount(total, 34)
                    } else AccountPortfolio(ledger,session.corners) { account ->
                        model.update { openJournal(JournalFilter(accountId=account.id)).copy(groupReturnId=null) }
                    }
                } }
                item("account-title") {
                    // The list draws over an independent geometry-only backdrop. Scope it to these two tools.
                    CompositionLocalProvider(LocalToolbarSource provides toolbarSource) {
                        Row(Modifier.fillMaxWidth().tabItem(reveal,1).padding(top=LajurSpacing.inset,bottom=LajurSpacing.related),verticalAlignment=Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Label(if (session.walletMode) s("Dompet","Wallet") else s("Rekening", "Account list"),
                                    19,true,modifier=Modifier.semantics { heading() })
                                val listed=remember(ledger){ledger.sortedAccounts(AccountSort.Auto).size}
                                Label(s("$listed rekening aktif","$listed active accounts"),12,color=s.muted)
                            }
                            DeckToggle(session.walletMode) { model.update { copy(walletMode = !walletMode) } }
                            Spacer(Modifier.width(LajurSpacing.related))
                            val sortPress=remember { androidx.compose.animation.core.Animatable(0f) }
                            Box(Modifier.testTag("account-sort").heightIn(min=LajurSpacing.touchTarget)
                                .semantics {
                                    contentDescription = s("Urutkan akun", "Sort accounts")
                                    stateDescription = when(session.accountSort){
                                        AccountSort.Auto -> s("Otomatis","Automatic")
                                        AccountSort.Name -> s("Nama","Name")
                                        AccountSort.Balance -> s("Saldo","Balance")
                                    }
                                }
                                .motionIconClick(sortPress,true) { model.update { copy(panel=Panel.AccountSort) } },
                                contentAlignment=Alignment.Center) {
                                Spacer(Modifier.matchParentSize()
                                    .padding(vertical=(LajurSpacing.touchTarget-LajurSpacing.iconFace)/2).toolbarGlass(sortPress.asState()))
                                Row(Modifier.heightIn(min=LajurSpacing.touchTarget)
                                    .padding(horizontal=LajurSpacing.item),verticalAlignment=Alignment.CenterVertically,
                                    horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                                    LajurIcon(LajurGlyph.Sliders,s.text,Modifier.size(16.dp))
                                    val sort = when (session.accountSort) {
                                        AccountSort.Auto -> s("Urutkan", "Sort")
                                        AccountSort.Name -> s("Nama", "Name")
                                        AccountSort.Balance -> s("Saldo", "Balance")
                                    }
                                    Label(sort, 13, true, if (session.accountSort == AccountSort.Auto) s.text else s.blue)
                                }
                            }
                        }
                    }
                }
                if (session.walletMode) item("wallet") {
                    WalletDeck(ledger, session.accountSort, model,session.walletHidden,scroll)
                } else item("account-rows") {
                    Column(Modifier.reform(mode,2,-1f).ledgerCard().padding(horizontal = LajurSpacing.item)) {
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
                            if (index > 0) Box(Modifier.padding(start=58.dp)) { Hairline() }
                            CompositionLocalProvider(LocalBeat provides (index*2).coerceAtMost(10)) {
                                AccountLine(account, ledger.balances.getValue(account), ledger.catalog.accounts[account.id]) {
                                    model.update { copy(panel = Panel.AccountDetail, selectedAccountId = account.id, groupReturnId=null) }
                                }
                            }
                        }
                    }
                }
                if(ledger.catalog.accounts.values.any{it.archived})item("archived-accounts"){
                    val archived=remember(ledger,session.accountSort){ledger.sortedAccounts(session.accountSort,true)}
                    Column(Modifier.padding(top=12.dp)){
                        InsightFold("accounts-archived",s("Rekening arsip","Archived accounts")+" · "+archived.size){
                            CatalogGroup{
                                archived.forEachIndexed{idx,account->
                                    if(idx>0)SheetRule()
                                    CatalogRow(account.name,ledger.groupForAccount(account.id)?.name,
                                        ledger.balances.getValue(account),
                                        account=account,modifier=Modifier.testTag("archive-"+account.id),open={
                                            model.update{copy(panel=Panel.AccountDetail,selectedAccountId=account.id,groupReturnId=null)}
                                        })
                                }
                            }
                        }
                    }
                }
                item("account-groups") {
                    Column(Modifier.edgeResponse(scroll,"account-groups").padding(top=12.dp)
                        .clip(RoundedCornerShape(LajurSpacing.cardRadius)).background(s.card)
                        .padding(horizontal=4.dp,vertical=3.dp)) {
                        CatalogRow(s("Grup akun","Account groups"),ledger.catalog.accountGroups.size.toString()+s(" grup"," groups"),glyph=LajurGlyph.Group,
                            modifier=Modifier.testTag("account-groups"),open={model.update{copy(panel=Panel.AccountGroups,selectedAccountGroupId=null,accountGroupIssue=null)}})
                    }
                }
                if(!session.walletMode && ledger.catalog.accounts.values.any { it.creditLimit>0 }) {
                    item("credit-usage") { Column(Modifier.padding(top=12.dp)) { CreditOverview(ledger,model) } }
                }
                if(ledger.planned.isNotEmpty())item("account-risk"){
                    Column(Modifier.edgeResponse(scroll,"account-risk").padding(top=LajurSpacing.item)) { AccountRisk(ledger,model,source.value.panel==null) }
                }
                item("account-navigation") {
                    Column(Modifier.tabItem(reveal, 2)) {
                        Section(s("Akun & aset lainnya", "Accounts & assets"), Modifier.padding(top = LajurSpacing.section, bottom = LajurSpacing.item))
                        MenuGroup(FeatureRoute.entries.filter { it.family == FeatureFamily.Assets && it != FeatureRoute.AccountList }, model)
                    }
                }
            }
            Tab.Journal -> {
                val summary = requireNotNull(result)
                val records = journalDays
                if (activityDay!=null) item("activity-map") {
                    Column(Modifier.fillMaxWidth().tabItem(stream,0).padding(bottom=12.dp)) {
                        ActivityMap(summary,ledger,activityDay,filters.active || filter.isNotBlank(),{ activitySelect(it) }) {
                            activitySelect(null)
                            model.update { copy(filters=filters.copy(monthOnly=false,window=null,from=activityDay,until=activityDay)) }
                        }
                    }
                } else item("journal-filters") {
                    Column(Modifier.zIndex(1f).edgeResponse(scroll,"journal-filters").tabItem(reveal, 0)) {
                    val origin=source.value.reportReturn
                    if(origin!=null && origin.valid(source.value)){
                        DetailHeading(origin.title(s),
                            "journal-report-back",subtitle=when{
                                filters.monthOnly->s.month(month.month)
                                filters.from!=null && filters.until!=null->s.reportDates(ReportSpan(filters.from,filters.until))
                                else->null
                            }){
                            model.update{if(reportReturn===origin)origin.returnTo(this)else this}
                        }
                    }
                    if (records.isNotEmpty() || filters.active || filter.isNotBlank())
                        JournalHeader(filter,filters,ledger,summary,model,session.showUpcoming,month.month,requireNotNull(journalFold),requireNotNull(oldestFirst))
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
                var preceding:SlipLanding?=null
                records.entries.forEachIndexed { groupIndex, (date, rows) ->
                    val daily=activityDay==null
                    val prior=before?.groups?.get(date)
                    val dayPhase=if(prior!=null) reveal else stream
                    val above=preceding
                    val landing=SlipLanding(dayPhase,groupIndex,date.toString(),arrivals)
                    preceding=landing
                    if(daily) item(date.toString(), "day") {
                        val net = remember(summary, date) { summary.netOn(date) }
                        val placement=if(LocalReducedMotion.current || (daily && !relocating)) Modifier else Modifier.animateItem(
                            fadeInSpec=null,fadeOutSpec=null,placementSpec=spring(Motion.TravelDamping,Motion.LayoutStiffness))
                        JournalDayHeading(date, ledger.asOf, net.toBigInteger(), rows.size,
                            filters.kind == Kind.Transfer, placement.landSlip(landing),slip=true,
                            binding=above?.let { Modifier.slipTwine(s,it,landing) },landing=landing)
                    }
                    itemsIndexed(rows, key = { _, it -> it.id }, contentType = { _, _ -> "entry" }) { index, e ->
                        val phase=if(before?.contributions?.containsKey(e.id)==true) reveal else stream
                        val placement=if(LocalReducedMotion.current || (daily && !relocating)) Modifier else Modifier.animateItem(
                            fadeInSpec=null,fadeOutSpec=null,placementSpec=spring(Motion.TravelDamping,Motion.LayoutStiffness))
                        // Activity already owns the selected date and total. Only the printed
                        // lines and torn foot are needed below the map.
                        val surface=if(daily) Modifier.landSlip(landing).unroll(landing,e.id)
                            else if(index==0) Modifier.clip(RoundedCornerShape(topStart=16.dp,topEnd=16.dp))
                            else Modifier
                        Column(placement.then(surface).fillMaxWidth()) {
                            Column(Modifier.fillMaxWidth().background(s.card).padding(horizontal=LajurSpacing.item)) {
                                CompositionLocalProvider(LocalIconProgress provides phase, LocalBeat provides (groupIndex+index).coerceAtMost(5)*2) {
                                    EntryLine(e,model,refunds=ledger.refundIndex,slip=true,
                                        contribution=summary.contributions[e.id]?.takeIf {
                                            e.isCashFlow && (filters.categoryId!=null ||
                                                filters.source is JournalSource.Allocation ||
                                                filters.source is JournalSource.Line) && it!=e.signed
                                        })
                                }
                                if(index<rows.lastIndex) Box(Modifier.padding(start=LajurSpacing.transactionIndent)) { Hairline() }
                            }
                            if(index==rows.lastIndex) SlipFoot()
                        }
                    }
                }
            }
            Tab.Analysis -> {
                item("cashflow") {
                    Box(Modifier.edgeResponse(scroll,"cashflow").tabItem(reveal, 1)) {
                        if(session.startedEmpty && ledger.entries.isEmpty() && session.offset==0)
                            EmptyPanel(LajurGlyph.Chart,s("Belum ada arus kas","No cash flow yet"),
                                s("Setelah kamu mencatat transaksi, bandingkan pemasukan dan pengeluaran di sini.",
                                    "Record transactions to compare your income and spending here.")) {
                                Action(s("Catat transaksi","Record a transaction"),Modifier.fillMaxWidth().testTag("analysis-first-entry"),true,onClick=model::openEditor)
                            }
                        else CashFlow(month,ledger,model,session.analysisView)
                    }
                }
                item("analysis-reports") {
                    Column(Modifier.edgeResponse(scroll,"analysis-reports").tabItem(reveal, 2)) {
                        ReportDirectory(model)
                    }
                }
            }
        }
    }
}

internal data class WorkspaceState(val tab: Tab, val offset: Int, val filter: String, val saved: Boolean,
    val filters: JournalFilter, val widgets: List<WidgetPlacement>, val canUndo: Boolean, val accountSort: AccountSort,val showUpcoming:Boolean, val walletMode:Boolean = false,val walletHidden:Boolean=false,val startedEmpty:Boolean=false, val corners:SheetCorners=SheetCorners.Soft,
    val insightTint:Boolean=true,val leather:SurfaceTone=SurfaceTone.Classic,val analysisView:FlowView=FlowView.Summary)

internal fun Session.workspace(): WorkspaceState =
    WorkspaceState(tab, offset, filter, tab == Tab.Journal && saved, filters, widgets, undoLedger != null, accountSort,general.showUpcoming,walletMode,walletHidden,startedEmpty,general.sheetCorners,general.insightTint,general.leather,general.analysisView)

// Financial comparisons stay together. Long captions and large type use
// the same single-column catalog as narrow windows.
@Composable
private fun ReportDirectory(model: LabModel) {
    val s = style
    val paired = usePairedWidgets()
    val groups = remember {
        val boundary = ReportKind.Contributions.ordinal
        listOf(ReportKind.entries.take(boundary), ReportKind.entries.drop(boundary))
    }
    fun open(report: ReportKind) {
        model.update { copy(panel = Panel.Report, report = report) }
    }
    for (group in groups) {
        val investing = group.first() == ReportKind.Contributions
        Section(if (investing) s("Investasi dan target","Investing and goals")
            else s("Laporan keuangan", "Financial reports"),
            Modifier.padding(top = LajurSpacing.section, bottom = LajurSpacing.item))
        if (paired && !investing) {
            Column(verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
                val pairs = remember(group) { group.chunked(2) }
                pairs.forEachIndexed { line, pair ->
                    Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),
                        horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
                        for (report in pair) {
                            Column(Modifier.weight(1f).fillMaxHeight().ledgerCard()
                                .testTag("report-" + report.name).motionClick { open(report) }
                                .padding(LajurSpacing.item),
                                verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    CompositionLocalProvider(LocalBeat provides line * 2) {
                                        Badge(report.glyph(), symbolColor(report.glyph()))
                                    }
                                    Spacer(Modifier.weight(1f))
                                    ChoiceChevron()
                                }
                                Label(s.reportName(report), 15, true)
                                Label(s.reportDescription(report), 12, color = s.muted)
                            }
                        }
                    }
                }
            }
        } else CatalogGroup {
            group.forEachIndexed { index, report ->
                if (index > 0) Box(Modifier.padding(start=64.dp)) { Hairline() }
                CompositionLocalProvider(LocalBeat provides (index * 2).coerceAtMost(10)) {
                    CatalogRow(s.reportName(report), s.reportDescription(report), glyph = report.glyph(),
                        modifier = Modifier.testTag("report-" + report.name), open = { open(report) })
                }
            }
        }
    }
}

@Composable
private fun Section(value: String, modifier: Modifier = Modifier) {
    Label(value, 19, true, modifier = modifier.semantics { heading() })
}

@Composable
internal fun BareAction(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, action: () -> Unit) =
    ActionFace(text, modifier, ActionIntent.Secondary, enabled, action, variant = ButtonVariant.Bare) {
    Box(modifier.sizeIn(minWidth=LajurSpacing.touchTarget,minHeight=LajurSpacing.touchTarget).componentEntrance(4)
        .clip(RoundedCornerShape(LajurSpacing.buttonRadius))
        .motionClick(enabled = enabled, onClick = action).padding(horizontal = LajurSpacing.related),
        contentAlignment = Alignment.Center) {
        Label(text, 13, true, if (enabled) style.text else style.muted, align=androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun AccountLine(account: Account, balance: Long, info: AccountInfo?, open: () -> Unit) {
    val s = style
    BookAccountLine(account.name, account.withProvider(s.accountKind(info?.kind)), balance,
        "account-" + account.id, open) { AccountMark(account, 42.dp, captioned = true) }
}

@Composable
internal fun Hairline(): Unit = LajurSlot(UiPart.Rule) {
    Spacer(Modifier.fillMaxWidth().height(1.dp).background(style.text.copy(alpha = .09f)))
}
