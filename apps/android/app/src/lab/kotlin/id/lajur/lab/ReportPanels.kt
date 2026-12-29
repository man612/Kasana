package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// One track for both reports; disabled periods cannot be selected.
@Composable
internal fun ComparisonGap(tag: String, selected: Int, available: Int, choose: (Int) -> Unit): Unit = LajurSlot(UiPart.Selector) {
    val s=style
    val values = listOf(1,3,6)
    ChoiceSegments(values.map { it.toString()+s(" bln"," mo") }, values.indexOf(selected),
        { "$tag-gap-${values[it]}" }, enabled = { values[it] <= available }) { choose(values[it]) }
}

@Composable
internal fun ComparisonLine(title:String,current:Long,prior:Long,modifier:Modifier=Modifier) {
    val s=style
    val delta=Math.subtractExact(current,prior)
    Column(modifier.fillMaxWidth().padding(horizontal=12.dp,vertical=11.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
        ValuePair(s.money(delta,true),Modifier.fillMaxWidth(),size=14) { Label(title,13,true) }
        val peak = maxOf(kotlin.math.abs(current.toDouble()),kotlin.math.abs(prior.toDouble()))
        if (peak > 0.0 && !s.masked) {
            val plot = rememberReveal(current to prior, Motion.ChartDuration)
            val signed = current < 0 || prior < 0
            androidx.compose.foundation.Canvas(Modifier.fillMaxWidth().height(10.dp)) {
                val zero = if (signed) size.width/2f else 0f
                val span = size.width - zero
                if (signed) drawLine(s.muted, Offset(zero,0f),Offset(zero,size.height),1.dp.toPx())
                for (i in 0..1) {
                    val value = if (i == 0) current else prior
                    val y = size.height * (if (i==0) .23f else .77f)
                    val dx = (value.toDouble()/peak).toFloat()*span*Motion.reveal(plot.value,i*2)
                    drawLine(if (i==0) s.blue else s.muted.copy(.55f), Offset(zero,y),Offset(zero+dx,y),3.dp.toPx())
                }
            }
        }
        if(LocalDensity.current.fontScale>1.2f || maxOf(s.money(current).length,s.money(prior).length)>15) {
            Label(s.money(current),12,color=s.text)
            Label(s.money(prior),12,color=s.muted)
        } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            FittedRollingMoney(current,12,s.muted,modifier=Modifier.weight(1f),minSize=11)
            FittedRollingMoney(prior,12,s.muted,modifier=Modifier.weight(1f),minSize=11,align=TextAlign.End)
        }
    }
}

@Composable
internal fun ComparisonHeader(current:java.time.YearMonth, previous:java.time.YearMonth, days:Int) {
    val s=style
    Column(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.related),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
        Label(s("Selisih · tanggal 1–","Change · days 1–")+days,14,true)
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Label(s.month(current),12,true,color=s.muted)
            Label(s.month(previous),12,true,color=s.muted)
        }
    }
}

@Composable
internal fun ReportPeriod(ledger: Ledger, month: MonthView, model: LabModel, section:MutableState<String?>) {
    val s=style
    val index=ledger.months.indexOfFirst { it.month==month.month }
    val selecting=section.value=="report-period"
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        PeriodStep(false,s("Bulan sebelumnya","Previous month"),Modifier.testTag("report-prev"),enabled=index<ledger.months.lastIndex) {
            model.update { copy(offset=(offset+1).coerceAtMost(ledger.months.lastIndex)) }
        }
        Row(Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget).testTag("report-period")
            .disclosureState(selecting,s).motionClick{section.value=if(selecting)null else "report-period"}.reform(changePhase(month.month),0),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(7),Alignment.CenterHorizontally)) {
            LajurIcon(LajurGlyph.Calendar,s.blue,Modifier.size(18.dp))
            Label(s.month(month.month),15,true,align=TextAlign.Center,modifier=Modifier.weight(1f,fill=false))
            DisclosureArrow(selecting)
        }
        PeriodStep(true,s("Bulan berikutnya","Next month"),Modifier.testTag("report-next"),enabled=index>0) { model.update { copy(offset=(offset-1).coerceAtLeast(0)) } }
    }
    MotionVisibility(selecting,follow=true){
        var limit by remember(index){mutableIntStateOf(12)}
        CatalogGroup(picker=true){
            ledger.months.take(limit).forEachIndexed{i,item->
                CatalogRow(s.month(item.month),mode=RowMode.Radio(i==index),modifier=Modifier.testTag("report-month-$i"),open={
                    section.value=null
                    model.update{if(panel==Panel.Report && this.ledger===ledger)copy(offset=i)else this}
                })
            }
            if(limit<ledger.months.size)BareAction(s("Bulan lainnya","More months"),Modifier.fillMaxWidth()){limit+=12}
        }
    }
}

@Composable
internal fun PivotPanel(ledger:Ledger,month:MonthView,model:LabModel) {
    val s=style
    var axis by rememberReading("report.pivot.axis") { mutableStateOf(PivotAxis.Category) }
    var shown by rememberReading("report.pivot.shown",axis,month.month) { mutableStateOf(10) }
    val compact=LocalDensity.current.fontScale<=1.15f
    val columns=if(compact)4 else 2
    val track = remember { ChoiceMotion() }
    Column(Modifier.fillMaxWidth().background(s.sheetCard,RoundedCornerShape(17.dp)).padding(LajurSpacing.caption).then(track.track(s.blue.copy(.14f),13.dp))) {
        for (pair in PivotAxis.entries.chunked(columns)) {
            Row {
                for (item in pair) {
                    val (label,icon)=when(item) {
                        PivotAxis.Category -> s("Kategori","Category") to LajurGlyph.Tag
                        PivotAxis.Account -> s("Rekening","Account") to LajurGlyph.Wallet
                        PivotAxis.Payee -> s("Mitra","Payee") to LajurGlyph.Person
                        PivotAxis.Payment -> s("Metode","Method") to LajurGlyph.Cards
                    }
                    val active=axis==item
                    val ink=if(track.covered(item, active))s.blue else s.muted
                    Column(Modifier.weight(1f).heightIn(min=54.dp).testTag("pivot-"+item.name)
                        .then(track.field(item, active))
                        .motionSelect(active,true){axis=item}.padding(vertical=LajurSpacing.compact),
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                        LajurIcon(icon,ink,Modifier.size(19.dp))
                        Label(label,12,active,ink)
                    }
                }
            }
        }
    }
    var expanded by rememberReading("report.pivot.open",ledger,month.month,axis) { mutableStateOf(-1) }
    val (rows,details)=remember(ledger,month.month,axis) {
        val byKey = mutableMapOf<String?, MutableList<Pair<Entry,Long>>>()
        val summary = ledger.pivot(month,axis) { key,entry,amount ->
            byKey.getOrPut(key) { mutableListOf() }.add(entry to amount)
        }
        summary to byKey
    }
    if(rows.isNotEmpty())ValuePair(rows.size.toString()+s(" kelompok"," groups"),Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.related)){
        Label(when(axis){
            PivotAxis.Category->s("Per kategori","By category")
            PivotAxis.Account->s("Per rekening","By account")
            PivotAxis.Payee->s("Per mitra","By payee")
            PivotAxis.Payment->s("Per metode","By method")
        },14,true)
    }
    val names=remember(ledger,axis) {
        when(axis) {
            PivotAxis.Category -> ledger.categories.associate { it.id to it.name }
            PivotAxis.Account -> ledger.accounts.associate { it.id to it.name }
            PivotAxis.Payee -> ledger.catalog.payees.associate { it.id to it.name }
            PivotAxis.Payment -> emptyMap()
        }
    }
    if(rows.isEmpty()) {
        EmptyPanel(LajurGlyph.Chart,s("Belum ada arus kas","No cash flow yet"),
            s("Coba pilih bulan lain. Transfer antar rekening tidak dihitung sebagai pemasukan atau pengeluaran.",
                "Try another month. Transfers between accounts do not count as income or spending."))
        return
    }
    CashSummary(month)
    CatalogGroup {
        rows.take(shown).forEachIndexed { i,line ->
            if(i>0) SheetRule()
            val label=if(axis==PivotAxis.Payment && line.key in payments) s.payment(requireNotNull(line.key))
                else names[line.key] ?: s("Tanpa rincian","Unspecified")
            Column(Modifier.fillMaxWidth().testTag("pivot-row-"+i)
                .motionClick { expanded=if(expanded==i) -1 else i }
                .semantics { stateDescription=if(expanded==i) s("Terbuka","Expanded") else s("Tertutup","Collapsed") }
                .padding(LajurSpacing.item),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                    val category=if(axis==PivotAxis.Category)ledger.categories.find{it.id==line.key} else null
                    val account=if(axis==PivotAxis.Account)ledger.accounts.find{it.id==line.key} else null
                    when {
                        category!=null -> Entity(category)
                        account!=null -> AccountMark(account,36.dp)
                        else -> Badge(if(axis==PivotAxis.Payee)LajurGlyph.Person else LajurGlyph.Cards)
                    }
                    ValuePair(s.money(line.net,true),Modifier.weight(1f),if(!s.masked && line.net>0)s.green else s.text,14) {
                        Column {
                            Label(label,14,true)
                            Label(line.count.toString()+s(" transaksi"," transactions"),12,color=s.muted)
                        }
                    }
                    DisclosureArrow(expanded==i)
                }
                if (line.income>0 && line.expense>0) {
                    Label(s("Masuk  ","In  ")+s.money(line.income),13,color=s.green)
                    Label(s("Keluar  ","Out  ")+s.money(line.expense),13,color=s.red)
                }
            }
            Column(Modifier.fillMaxWidth().resizeForContent()) {
              if (expanded==i) {
                val items=details[line.key].orEmpty()
                var count by remember(line) { mutableIntStateOf(5) }
                Column(Modifier.fillMaxWidth().testTag("pivot-detail").background(s.field,RoundedCornerShape(14.dp)).padding(LajurSpacing.item)) {
                    items.take(count).forEachIndexed { index,(row,amount) ->
                        if(index>0) Hairline()
                        ValuePair(s.money(amount,true),Modifier.fillMaxWidth().padding(vertical=LajurSpacing.control),
                            if(amount>0)s.green else s.text) {
                            Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                                Label(row.note.ifBlank { row.category.name },13,true)
                                Label(s.day(row.date)+" · "+row.account.name,12,color=s.muted)
                                if (amount!=row.signed) Label(s("Nominal asli ","Original amount ")+s.money(row.signed,true),12,color=s.muted)
                            }
                        }
                    }
                    Spacer(Modifier.height(LajurSpacing.related))
                    Action(s("Buka di jurnal","Open in journal"),Modifier.fillMaxWidth().testTag("pivot-journal"),true) {
                        model.update { openJournal(pivotFilter(axis,line.key)) }
                    }
                    PivotMonths(ledger,month,axis,line.key,model)
                    if (items.size>count) Action(s("Muat lagi","Load more"),Modifier.fillMaxWidth()) { count+=5 }
                }
              }
            }
        }
    }
    if(rows.size>shown) Action(s("Lihat lainnya","Show more"),Modifier.fillMaxWidth()) { shown+=10 }
}

@Composable
internal fun TrendsReport(ledger:Ledger,month:MonthView,model:LabModel) {
    val s=style
    val older=ledger.months.filter { it.month<month.month }
    var distance by rememberReading("report.gap",month.month) { mutableStateOf(1) }
    var selected by rememberReading("report.trend.day",month) { mutableStateOf(month.points.lastIndex) }
    BalanceInspector(month,selected,model) { selected=it }
    if (older.isEmpty()) {
        Label(s("Riwayat pembanding belum tersedia.","No earlier history."),color=s.muted)
        return
    }
    Label(s("Bandingkan dengan berapa bulan lalu?","Compare with how many months ago?"),14,true)
    ComparisonGap("trend",distance,older.size) { distance=it }
    val other=older[distance-1]
    val days=minOf(month.points.size,other.points.size)
    val current=remember(ledger,month.month,days) { ledger.periodFlow(month,days) }
    val previous=remember(ledger,other.month,days) { ledger.periodFlow(other,days) }
    PanelHeading(LajurGlyph.Calendar,s("Periode sebanding","Matched periods"),
        s.day(month.month.atDay(1))+" – "+s.day(month.month.atDay(days))+" "+month.month.year)
    ComparisonHeader(month.month,other.month,days)
    CatalogGroup {
        ComparisonLine(s("Pemasukan","Income"),current.income,previous.income)
        SheetRule()
        ComparisonLine(s("Pengeluaran","Expenses"),current.expense,previous.expense)
        SheetRule()
        ComparisonLine(s("Saldo","Balance"),month.points[days-1].value,other.points[days-1].value)
        SheetRule()
        ComparisonLine(s("Arus bersih","Net flow"),current.income-current.expense,previous.income-previous.expense)
    }
    CatalogGroup {
        for(period in listOf(month,other)){
            CatalogRow(s.month(period.month),s("Arus kas tanggal 1–","Cash flow on days 1–")+days,
                glyph=LajurGlyph.List,modifier=Modifier.testTag("trend-journal-"+period.month),open={
                    model.update{
                        if(this.ledger!==ledger || panel!=Panel.Report || report!=ReportKind.Trends)this
                        else openJournal(JournalFilter(cashOnly=true,from=period.month.atDay(1),until=period.month.atDay(days)))
                    }
                })
        }
    }
}

@Composable
internal fun AccountHistory(ledger:Ledger,month:MonthView,model:LabModel) {
    val s=style
    val values=remember(ledger,month.month) { ledger.accountValuesAt(month.points.last().date) }
    val active=remember(month){month.entries.mapTo(hashSetOf()){it.account.id}}
    Label(s("Saldo rekening per ","Account balances at ")+s.day(month.points.last().date)+" "+month.month.year,13,color=s.muted)
    FittedRollingMoney(month.closing,28)
    CatalogGroup {
        CatalogRow(s("Aset rekening","Account assets"), amount=values.values.filter { it>0 }.sum())
        SheetRule()
        CatalogRow(s("Kewajiban","Liabilities"),amount=values.values.filter { it<0 }.sum())
    }
    InvestmentHistory(ledger,month)
    MovementByAccount(ledger,month,model)
    CatalogGroup {
        values.entries.sortedByDescending { it.value }.forEachIndexed { i,(account,balance) ->
            if(i>0) SheetRule()
            val hasRows=account.id in active
            CatalogRow(account.name,amount=balance,account=account,
                modifier=Modifier.testTag("worth-account-"+account.id),
                open=if(!hasRows)null else ({
                    model.update{if(this.ledger===ledger && panel==Panel.Report && report==ReportKind.NetWorth)
                        openJournal(JournalFilter(accountId=account.id,from=month.month.atDay(1),until=month.points.last().date))else this}
                }))
        }
    }
}

@Composable
internal fun DriverReport(ledger: Ledger, month: MonthView, model:LabModel) {
    val s=style
    val changes=remember(ledger,month.month) { ledger.balanceChanges(month) }
    Card {
        val delta=Math.subtractExact(month.closing,month.opening)
        PanelHeading(LajurGlyph.Activity,s("Perubahan saldo","Balance change"),s.month(month.month))
        FittedRollingMoney(delta,28,if(s.masked)s.text else if(delta>0)s.green else if(delta<0)s.red else s.text,signed=true)
        Label(s("Arus kas di luar transfer dan koreksi","Cash flow excluding transfers and adjustments"),13,color=s.muted)
        if(!s.masked)RatioRail(listOf(month.income.toDouble() to s.green,month.expense.toDouble() to s.red))
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween) {
            Label(s("Masuk","Income"),12,true,s.green)
            Label(s("Keluar","Spending"),12,true,s.red)
        }
    }
    CatalogGroup {
        CatalogRow(s("Saldo awal","Opening balance"),amount=month.opening,glyph=LajurGlyph.Wallet)
        SheetRule()
        CatalogRow(s("Pemasukan bersih","Net income"),amount=month.income,tint=s.green)
        SheetRule()
        CatalogRow(s("Pengeluaran bersih","Net expenses"),amount= -month.expense,tint=s.red)
        if (changes.timing!=0L) {
            SheetRule()
            CatalogRow(s("Pengembalian lintas bulan","Cross-period refunds"),amount=changes.timing)
        }
        if (changes.openings!=0L) {
            SheetRule()
            CatalogRow(s("Rekening baru","New accounts"),amount=changes.openings)
        }
        if (changes.transfers!=0L) {
            SheetRule()
            CatalogRow(s("Transfer bersih","Net transfers"),amount=changes.transfers)
        }
        if (changes.adjustments!=0L) {
            SheetRule()
            CatalogRow(s("Koreksi dan penilaian","Adjustments and valuations"),amount=changes.adjustments)
        }
        SheetRule()
        CatalogRow(s("Saldo akhir","Closing balance"),amount=month.closing,glyph=LajurGlyph.Wallet)
    }
    MovementByAccount(ledger,month,model)
}
