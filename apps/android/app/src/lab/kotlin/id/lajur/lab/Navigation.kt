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
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal enum class FeatureFamily(val id: String, val en: String) {
    Assets("Akun & aset", "Accounts & assets"), Records("Transaksi", "Transactions"),
    Plans("Perencanaan", "Planning"), Personal("Pribadi", "Personal"), Workspace("Ruang kerja", "Workspace")
}
internal enum class FeatureRoute(val family: FeatureFamily, val id: String, val en: String, val target: Panel? = null) {
    AccountList(FeatureFamily.Assets, "Daftar akun", "Account list"),
    Loans(FeatureFamily.Assets, "Pinjaman", "Loans", Panel.Loans),
    Inventory(FeatureFamily.Assets, "Garasi", "Garage", Panel.Inventory),
    Investments(FeatureFamily.Assets, "Investasi", "Investments", Panel.Investments),
    Venture(FeatureFamily.Assets, "Pendanaan usaha", "Venture", Panel.Venture),
    Journal(FeatureFamily.Records, "Jurnal", "Journal"),
    Groups(FeatureFamily.Records, "Grup transaksi", "Transaction groups", Panel.Groups),
    Optimizations(FeatureFamily.Records, "Cek transaksi", "Optimizations", Panel.Optimizations),
    Automations(FeatureFamily.Records, "Aturan otomatis", "Automations", Panel.Automations),
    Trash(FeatureFamily.Records, "Sampah", "Trash", Panel.Trash),
    Budget(FeatureFamily.Plans, "Anggaran", "Budget", Panel.Budget),
    Goals(FeatureFamily.Plans, "Tujuan", "Goals", Panel.Goals),
    Trackers(FeatureFamily.Plans, "Pelacak", "Trackers", Panel.Trackers),
    Subscriptions(FeatureFamily.Plans, "Biaya berulang", "Recurring bills", Panel.Bills),
    Planned(FeatureFamily.Plans, "Jadwal transaksi", "Planned records", Panel.Planned),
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
    Spending("Pengeluaran", "Spending", "Lihat uang yang keluar per kategori atau pekan", "Category breakdown"),
    Trends("Tren saldo", "Trends", "Bandingkan saldo dari bulan ke bulan", "Balance over time"),
    CashFlow("Arus kas", "Cash flow", "Pemasukan dan pengeluaran", "Income and expense"),
    NetWorth("Kekayaan bersih", "Net worth", "Total aset dikurangi utang", "Account assets and liabilities"),
    Pivot("Tabel transaksi", "Pivot", "Kelompokkan menurut kategori, rekening atau penerima", "Category, account, payee, payment"),
    Drivers("Perubahan saldo", "Drivers", "Telusuri penyebab saldo naik atau turun", "Period net change"),
    Contributions("Kontribusi investasi", "Investment contributions", "Setoran investasi dikurangi penarikan", "Net portfolio contributions"),
    InvestmentCalculator("Kalkulator investasi", "Investment calculator", "Proyeksi, setoran dan inflasi", "Projection, contributions and inflation"),
    Fire("Bebas finansial", "FIRE", "Hitung target untuk hidup dari investasi", "Financial independence target")
}
internal fun Style.reportName(kind: ReportKind) = invoke(kind.id, kind.en)
internal fun Style.reportDescription(kind: ReportKind) = invoke(kind.idDetail, kind.enDetail)
internal fun Style.featureName(route: FeatureRoute) = invoke(route.id, route.en)
internal fun Session.openFeature(route: FeatureRoute): Session = when (route) {
    FeatureRoute.Connected -> copy(panel=Panel.BankConnections,feature=route,bankConnection=if(freeBeta)null else bankConnection?:ledger?.let(::sampleBank),bankConnectionId=null)
    FeatureRoute.AccountList, FeatureRoute.Journal -> copy(tab = requireNotNull(route.rootTab()), panel = null, groupReturnId = null)
    FeatureRoute.Automations -> copy(panel=Panel.Automations,feature=route,ledger=ledger?.pauseInvalidRules(),autoResult=null)
    else -> copy(panel = requireNotNull(route.target), feature = route,groupReturnId=null)
}

@Composable
internal fun MenuGroup(routes: List<FeatureRoute>, model: LabModel) {
    val s = style
    if (routes.isNotEmpty() && routes.all { it.family==FeatureFamily.Assets } && !LocalSheetContent.current) {
        val reveal=LocalIconProgress.current
        val columns=if(LocalDensity.current.fontScale>1.2f)1 else 2
        Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
            routes.chunked(columns).forEachIndexed { i,pair ->
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                    pair.forEach { route ->
                        val icon=route.glyph()
                        Column(Modifier.weight(1f).fillMaxHeight()
                            .then(if(reveal==null)Modifier else Modifier.revealAt(reveal,i+2))
                            .clip(RoundedCornerShape(20.dp)).background(s.card)
                            .testTag("feature-"+route.name).motionClick { model.update { openFeature(route) } }
                            .padding(LajurSpacing.content),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                Badge(icon, s.blue)
                                Spacer(Modifier.weight(1f))
                                ChoiceChevron()
                            }
                            Label(s.featureName(route),15,true)
                        }
                    }
                }
            }
        }
        return
    }
    CatalogGroup {
        routes.forEachIndexed { i, route ->
            if (i > 0) Hairline()
            CatalogRow(s.featureName(route), glyph = route.glyph(), tint = s.blue,
                modifier = Modifier.testTag("feature-" + route.name),
                open = { model.update { openFeature(route) } })
        }
    }
}

@Composable
internal fun CashSummary(month: MonthView) {
    val s = style
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(if(LocalSheetContent.current)s.sheetCard else s.card).padding(LajurSpacing.content),
        verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
        Label(s("Arus kas bersih", "Net cash flow"), 12, color = s.muted)
        FittedRollingMoney(month.income - month.expense, 26, signed = true)
        if(!s.masked)RatioRail(listOf(month.income.toDouble() to s.green,month.expense.toDouble() to s.red))
        @Composable fun Item(title: String, amount: Long, ink: androidx.compose.ui.graphics.Color, mod: Modifier) {
            Column(mod) {
                Label(title,11,color=s.muted)
                FittedRollingMoney(amount,15,ink)
            }
        }
        if (LocalDensity.current.fontScale>1.2f || maxOf(month.income,month.expense)>999999999L) {
            Item(s("Pemasukan","Income"),month.income,s.green,Modifier.fillMaxWidth())
            Item(s("Pengeluaran","Expenses"),month.expense,s.red,Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
            Item(s("Pemasukan","Income"),month.income,s.green,Modifier.weight(1f))
            Item(s("Pengeluaran","Expenses"),month.expense,s.red,Modifier.weight(1f))
        }
    }
}

@Composable
internal fun MonthlyBars(ledger: Ledger, month: MonthView, model: LabModel, showTrend:Boolean=true,columns:Boolean=false) {
    val s=style
    val months=ledger.months
    val active=months.indexOfFirst { it.month==month.month }.coerceAtLeast(0)
    val reduced=LocalReducedMotion.current
    // Keep the six-month frame stable as the selected period changes within it.
    // Earlier periods are reached using the same previous/next month toolbar.
    val start=(active/6)*6
    val periods=remember(ledger,start) { months.drop(start).take(6).reversed() }
    val maximum=periods.maxOf { maxOf(it.income,it.expense) }
    val showSeries=maximum>0L && showTrend
    val showColumns=maximum>0L && columns
    if(maximum==0L && (showTrend || columns))
        Label(s("Tidak ada arus kas pada rentang ini.","No cash flow in this range."),13,color=s.muted)
    val ceiling=maximum.coerceAtLeast(1L)
    val series=remember(periods){periods.map{Triple(it.month,it.income,it.expense)}}
    val reveal=rememberReveal(series,Motion.ChartDuration)
    val target=(periods.lastIndex-(active-start)).toFloat()
    val choice = remember(series) { ChoiceMotion() }
    val highlight=if (!showSeries) rememberUpdatedState(target) else animateFloatAsState(target,if(reduced)snap() else spring(Motion.TravelDamping,Motion.TravelStiffness),label="Selected bar pair")
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scroll=rememberScrollState()
        val scale=LocalDensity.current.fontScale
        val width=maxOf(maxWidth,(maxOf(48f,36f*scale)*periods.size).dp)
        LaunchedEffect(active,width,maxWidth,scroll.maxValue) {
            val edge=scroll.maxValue
            if(edge>0 && edge!=Int.MAX_VALUE) {
                val x=(edge*target/periods.lastIndex.coerceAtLeast(1)).toInt()
                if(reduced) scroll.scrollTo(x) else scroll.animateScrollTo(x)
            }
        }
        Row(Modifier.horizontalScroll(scroll).width(width).selectableGroup()
            .then(if (showSeries) Modifier else choice.track(s.field,14.dp,marker=s.blue)).drawBehind {
            if (!showSeries && !showColumns) return@drawBehind
            val cell=size.width/periods.size
            val position=highlight.value.coerceIn(0f,periods.lastIndex.toFloat())
            val x=if(layoutDirection==androidx.compose.ui.unit.LayoutDirection.Rtl) periods.lastIndex-position else position
            val height=124.dp.toPx()
            val bottom=height-4.dp.toPx()
            val step=if(layoutDirection==androidx.compose.ui.unit.LayoutDirection.Rtl) -cell else cell
            val first=if(step<0)size.width-cell*.5f else cell*.5f
            val cx=(x+.5f)*cell
            val dash=PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(),4.dp.toPx()))
            for(j in 0..3) {
                val y=bottom-j*(height-20.dp.toPx())/3
                drawLine(s.muted.copy(.20f),Offset(0f,y),Offset(size.width,y),1.dp.toPx(),pathEffect=dash)
            }
            drawLine(s.muted.copy(.58f),Offset(cx,7.dp.toPx()),Offset(cx,bottom),1.dp.toPx())
            val phase=Motion.smooth(reveal.value)
            if(showColumns){
                val w=minOf(11.dp.toPx(),cell*.24f)
                periods.forEachIndexed { i,view ->
                    val x0=first+i*step
                    for(j in 0..1){
                        val value=if(j==0)view.income else view.expense
                        val h=(value.toDouble()/ceiling*(height-20.dp.toPx())*phase).toFloat()
                        if(h>0) drawRoundRect((if(j==0)s.green else s.red).copy(if(i==target.toInt())1f else .68f),
                            Offset(x0+if(j==0)-w-1.dp.toPx() else 1.dp.toPx(),bottom-h),
                            androidx.compose.ui.geometry.Size(w,h),androidx.compose.ui.geometry.CornerRadius(w*.35f))
                    }
                }
                return@drawBehind
            }
            // Both series share a zero origin. Straight segments avoid inventing
            // peaks between actual month-end observations.
            for(incoming in listOf(true,false)) {
                val color=if(incoming)s.green else s.red
                val path=Path()
                periods.forEachIndexed { i,view ->
                    val value=if(incoming)view.income else view.expense
                    val y=bottom-(value.toDouble()/ceiling*(height-20.dp.toPx())*phase).toFloat()
                    val px=first+i*step
                    if(i==0)path.moveTo(px,y) else path.lineTo(px,y)
                    val focus=(1f-kotlin.math.abs(position-i)).coerceIn(0f,1f)
                    val point=Offset(px,y)
                    if(focus>0f) drawCircle(color.copy(.15f*focus),10.dp.toPx(),point)
                    drawCircle(color,(2.5f+2.8f*focus).dp.toPx(),point)
                }
                drawPath(path,color,style=Stroke(2.dp.toPx(),cap=StrokeCap.Round,join=StrokeJoin.Round))
            }
        }) {
            periods.forEach { view ->
                val selected=view.month==month.month
                val title=s.month(view.month)
                val income=s.money(view.income)
                val expense=s.money(view.expense)
                val description=title+s(", masuk ",", income ")+income+s(", keluar ",", expenses ")+expense
                Column(Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget).testTag("bar-"+view.month)
                    .then(if (showSeries) Modifier else choice.field(view.month, selected)).semantics { contentDescription=description }
                    .motionSelect(selected) {
                        model.update {
                            val index=this.ledger?.months?.indexOfFirst { it.month==view.month } ?: -1
                            if(index>=0 && index!=offset) copy(offset=index) else this
                        }
                    }.padding(vertical=LajurSpacing.space(7)),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5),Alignment.CenterVertically)) {
                    if(showSeries || showColumns) Spacer(Modifier.height(118.dp))
                    Box(Modifier.then(if(selected && showSeries) Modifier.background(s.field,RoundedCornerShape(12.dp)) else Modifier)
                        .padding(horizontal=7.dp,vertical=4.dp)) {
                        Label(title.substringBefore(' '),12,selected,if(if (showSeries) selected else choice.covered(view.month,selected)) s.text else s.muted)
                    }
                }
            }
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
        PeriodStep(false,s("Tahun sebelumnya","Previous year"),Modifier.testTag("year-prev"),enabled=year>0) { year-- }
        Label(focus.toString(),18,true,modifier=Modifier.weight(1f).semantics { heading() },align=TextAlign.Center)
        PeriodStep(true,s("Tahun berikutnya","Next year"),Modifier.testTag("year-next"),enabled=year<years.lastIndex) { year++ }
    }
    val progress=rememberReveal(focus,Motion.PeriodFocusDuration)
    Column(Modifier.fillMaxWidth().selectableGroup(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        (1..12).chunked(columns).forEachIndexed { index, group ->
            Row(Modifier.fillMaxWidth().revealAt(progress,index,6f),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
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
                        }.choiceFill(if(selected)s.choiceSurface(s.blue) else s.field,RoundedCornerShape(17.dp)),
                        contentAlignment=Alignment.Center) {
                        Column(horizontalAlignment=Alignment.CenterHorizontally,
                            verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)){
                            Label(name.substringBefore(' '),14,selected,
                                if(position==null)s.muted.copy(.5f) else s.text)
                            // Distinct mark, including in monochrome. Keep all labels on the same baseline.
                            Box(Modifier.width(18.dp).height(2.dp).background(s.blue.copy(alpha=if(selected)1f else 0f),
                                RoundedCornerShape(1.dp)))
                        }
                    }
                }
            }
        }
    }
}

internal fun ReportKind.hasRangePage()=when(this) {
    ReportKind.InvestmentCalculator, ReportKind.Fire, ReportKind.Contributions -> false
    else -> true
}

@Composable
internal fun ExtendedPanel(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val month = ledger.months[session.offset.coerceIn(0, ledger.months.lastIndex)]
    when (session.panel) {
        Panel.Period -> PeriodGrid(session, ledger, model)
        Panel.Report -> {
            val report = session.report
            val section=rememberReading("report.section",report,month.month){mutableStateOf<String?>(null)}
            androidx.activity.compose.BackHandler(section.value!=null){section.value=null}
            val interval=rememberReading("ReportDrilldown.daily",month.month){mutableStateOf(false)}
            @Composable fun Overview(){
                if(report.hasRangePage()) ReportPeriod(ledger,month,model,section)
                when (report) {
                    ReportKind.Pivot -> PivotPanel(ledger,month,model)
                    ReportKind.Spending -> SpendingReport(ledger,month,model)
                    ReportKind.CashFlow -> {
                        CashOverview(ledger,month,model)
                        FlowDetails(ledger,month,model,section,interval)
                        if(month.income!=0L || month.expense!=0L)CatalogRow(
                            s("Semua transaksi arus kas","All cash flow entries"),s.month(month.month),
                            glyph=LajurGlyph.List,modifier=Modifier.testTag("flow-journal")) {
                            model.update { if(this.ledger===ledger && panel==Panel.Report && this.report==report)
                                openJournal(JournalFilter(monthOnly=true,cashOnly=true)) else this }
                        }
                    }
                    ReportKind.Trends -> TrendsReport(ledger,month,model)
                    ReportKind.NetWorth -> AccountHistory(ledger,month,model)
                    ReportKind.InvestmentCalculator -> InvestmentCalculator(ledger,model)
                    ReportKind.Fire -> FirePanel(session,ledger,model)
                    ReportKind.Contributions -> ContributionsPanel(ledger,model)
                    ReportKind.Drivers -> DriverReport(ledger,month,model)
                }
            }
            if(report.hasRangePage()) {
                val overview=rememberScrollState()
                val range=section.value=="range-open"
                if(range) DetailHeading(s("Laporan periode lain","Report for another period"),"range-return") {
                    section.value=null
                }
                val scroll=if(range) rememberScrollState() else overview
                Column(Modifier.fillMaxWidth().fadedScroll(scroll),
                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                    if(!range) Overview()
                    // Keep the date draft in composition while switching back to the overview.
                    RangePanel(ledger,month,report,model,section)
                }
            } else Overview()
        }
        Panel.AccountDetail -> AccountDetails(session,ledger,model)
        Panel.AccountCreate, Panel.AccountEdit -> AccountEditor(session,ledger,model)
        Panel.AccountAdjust -> AccountAdjustment(session,ledger,model)
        Panel.AccountSort -> AccountSortPanel(session,model)
        Panel.Currencies -> CurrencyPanel(ledger)
        Panel.Appearance, Panel.Language -> DisplayPreferences(session, ledger, model)
        Panel.Feature -> {
            Label(session.feature?.let(s::featureName).orEmpty(), 19, true)
            Label(s("Menu ini tetap tercatat. Modul asli belum tersambung ke versi percobaan offline.",
                "This route is preserved. Its original module is not connected in the offline trial."), color = s.muted)
        }
        else -> Unit
    }
}
