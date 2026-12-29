package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.checkedSum
import java.time.LocalDate
import java.time.YearMonth

// All bounds are local book dates, inclusive. The last interval ends on
// the observation day, even for an incomplete month.
internal data class FlowInterval(val from:LocalDate,val through:LocalDate,val income:Long,val expense:Long){
    val net get()=income-expense
    val criteria get()=JournalFilter(from=from,until=through,cashOnly=true)
}
internal fun Ledger.flowIntervals(month:MonthView,width:Int):List<FlowInterval>{
    require(width in setOf(1,7))
    val days=month.entries.filter{it.isCashFlow}.map(refundIndex::net).groupBy{it.date}
    return month.points.chunked(width).map{block->
        var income=0L
        var expense=0L
        for(day in block)for(row in days[day.date].orEmpty()){
            if(row.signed>0)income=checkedSum(income,row.signed)
            else expense=checkedSum(expense,Math.negateExact(row.signed))
        }
        FlowInterval(block.first().date,block.last().date,income,expense)
    }
}
internal data class AccountPeriod(val account:Account,val start:Long,val end:Long,val flow:Long,val moves:Long,
    val adjustments:Long,val opened:Long,val date:LocalDate){
    val change get()=Math.subtractExact(end,start)
    val criteria get()=JournalFilter(accountId=account.id,from=date.withDayOfMonth(1),until=date)
}
internal fun Ledger.periodAccounts(month:MonthView):List<AccountPeriod>{
    val first=month.month.atDay(1)
    val last=month.points.last().date
    val before=accountValuesAt(first.minusDays(1))
    val posted=month.entries.groupBy{it.account.id}
    return accountValuesAt(last).map{(account,end)->
        val rows=posted[account.id].orEmpty()
        fun sum(match:(Entry)->Boolean)=rows.fold(0L){n,e->if(match(e))checkedSum(n,e.signed)else n}
        AccountPeriod(account,before[account]?:0L,end,sum{it.isCashFlow},sum{it.isTransfer && !it.balanceAdjustment},
            sum{it.balanceAdjustment},if(account in before)0L else account.opening,last)
    }.sortedByDescending{it.change.toBigInteger().abs()}
}

internal fun Ledger.pivotHistory(month:MonthView,axis:PivotAxis,key:String?):List<Pair<YearMonth,PivotLine>> =
    months.asSequence().filter{it.month<=month.month}.take(6).map{period->
        period.month to (pivot(period,axis).firstOrNull{it.key==key} ?: PivotLine(key,0,0,0))
    }.toList()

internal data class DueItem(val bill:Bill,val date:LocalDate){
    val signed get()=bill.expectedAmount?.let{if(bill.direction==Kind.Expense)-it else it}
}
// Replay only unconsumed periods. Overdue dates remain visible, but are
// never posted or advanced implicitly. An unknown amount stays unknown.
internal fun Bill.upcomingDates(count:Int):List<LocalDate>{
    require(count in 1..90)
    if(!active || completed || due==null || !canSchedule(due,maxOccurrences))return emptyList()
    val used=historicalPaid.toLong()+periods.size
    var day:LocalDate=due
    return buildList{
        for(i in 0 until count){
            if(end!=null && day>end || maxOccurrences!=null && used+i>=maxOccurrences)break
            add(day)
            if(i+1<count)day=runCatching{if(i==0)nextRegularDate() else frequency.after(day,anchorDay)}.getOrNull()?:break
        }
    }
}
// Allow one extra occurrence when a postponed date sits next to the next regular one.
internal fun Bill.windowLimit(days:Int):Int{
    val spacing=when{
        frequency==BillFrequency.Daily->1
        frequency.weeks>0->frequency.weeks.toInt()*7
        else->frequency.months.toInt()*28
    }
    return minOf(days,1+(days-1)/spacing+if(originalDue==null)0 else 1)
}
internal fun Ledger.billWindow():List<DueItem>{
    val last=asOf.plusDays(29)
    return activeBills().flatMap{b->
        // Show the first overdue item only until the user resolves it.
        val n=if(b.due!=null && b.due<asOf)1 else b.windowLimit(30)
        b.upcomingDates(n).takeWhile{it<=last}.map{DueItem(b,it)}
    }.sortedWith(compareBy<DueItem>{it.date}.thenBy{it.bill.id})
}

@Composable internal fun CashOverview(book:Ledger,month:MonthView,model:LabModel){
    val s=style
    val any=month.income!=0L || month.expense!=0L
    val first=month.points.first().date
    val last=month.points.last().date
    Card{
        Label(s.day(first)+" – "+s.day(last)+" "+last.year,13,true,s.muted)
        for(incoming in listOf(true,false)){
            val amount=if(incoming)month.income else month.expense
            val kind=if(incoming)Kind.Income else Kind.Expense
            val label=if(incoming)s("Masuk","Income") else s("Keluar","Expenses")
            val active=amount>0L
            Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget)
                .testTag("cash-"+kind.name).motionClick(enabled=active){
                    model.update{if(ledger===book && panel==Panel.Report && report==ReportKind.CashFlow &&
                        book.months.getOrNull(offset)===month)openJournal(JournalFilter(monthOnly=true,cashOnly=true,kind=kind))else this}
                },verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                ValuePair(s.money(amount),Modifier.weight(1f),if(incoming)s.green else s.red,17){Label(label,15,true)}
                if(active)ChoiceChevron()
            }
        }
        Hairline()
        ValuePair(s.money(month.income-month.expense,true),size=19){Label(s("Arus bersih","Net flow"),15,true)}
        Label(if(!any)s("Belum ada arus kas bulan ini. Coba bulan lain.","No cash flow this month. Try another month.")
            else s("Pengembalian mengurangi belanja pada tanggal pembelian. Transfer dan koreksi tidak dihitung.",
                "Refunds reduce spending on the purchase date. Transfers and adjustments are excluded."),13,color=s.muted)
    }
    if(!s.masked)Card{
        Label(s("Masuk dan keluar per bulan (Rp)","Monthly income and expenses (Rp)"),15,true)
        Label(s("Masuk di kiri, keluar di kanan. Ketuk bulan untuk melihat angkanya.",
            "Income on the left, expenses on the right. Tap a month to see totals."),13,color=s.muted)
        MonthlyBars(book,month,model,columns=true)
    }
}

@Composable internal fun FlowDetails(book:Ledger,month:MonthView,model:LabModel,section:MutableState<String?>,
                                     interval:MutableState<Boolean>){
    val s=style
    var daily by interval
    key(month.month){InsightFold("flow-details",s("Rincian hari dan pekan","Daily and weekly detail"),group=section){
        val parts=remember(book,month,daily){book.flowIntervals(month,if(daily)1 else 7)}
        ChoiceSegments(listOf(s("Per pekan","Weekly"),s("Harian","Daily")),if(daily)1 else 0,
            tag={if(it==0)"flow-week" else "flow-day"}){ daily=it==1 }
        Label(s("Selisih uang masuk dan keluar setelah pengembalian dana.","Net cash flow after refunds."),12,color=s.muted)
        CatalogGroup{
            parts.forEachIndexed{i,part->
                if(i>0)SheetRule()
                val title=if(part.from==part.through)s.day(part.from)else part.from.dayOfMonth.toString()+"–"+s.day(part.through)
                val active=part.income!=0L || part.expense!=0L
                val click: (() -> Unit)?=if(!active)null else ({
                    model.update{if(ledger===book && panel==Panel.Report && report==ReportKind.CashFlow)openJournal(part.criteria)else this}
                })
                CatalogRow(title,if(active)s("Masuk ","In ")+s.money(part.income)+" · "+s("Keluar ","Out ")+s.money(part.expense)else s("Tanpa arus kas","No cash flow"),
                    part.net,modifier=Modifier.testTag("flow-range-"+i),open=click)
            }
        }
    }}
}

@Composable internal fun MovementByAccount(book:Ledger,month:MonthView,model:LabModel) {
    key(month.month) {
        InsightFold("account-movements",style("Perubahan tiap rekening","Account changes")) {
            AccountMovements(book,month,model,null)
        }
    }
}

@Composable internal fun AccountMovements(book:Ledger,month:MonthView,model:LabModel,only:Account?) {
    val s=style
    val items=remember(book,month,only){book.periodAccounts(month).filter{only==null||it.account==only}}
    var limit by rememberReading("report.movement.limit",month.month){mutableStateOf(6)}
    var open by rememberReading("report.movement",month.month,only){mutableStateOf(only?.id)}
    if(items.isEmpty())Label(s("Rekening belum dibuka.","Account not open yet."),13)
    for(item in items.take(limit)){
        val a=item.account
        CatalogGroup{
            if (only!=null) Column(Modifier.padding(start=14.dp,end=14.dp,top=14.dp),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
                Label(s("Perubahan bersih","Net change")+" · "+s.month(month.month),13,true,s.muted)
                FittedRollingMoney(item.change,30,signed=true,modifier=Modifier.testTag("account-change-total"))
                SheetRule()
            }
            else CatalogRow(a.name,s.month(month.month),item.change,account=a,modifier=Modifier.testTag("change-"+a.id),
                mode=RowMode.Disclosure(open==a.id),open={open=if(open==a.id)null else a.id})
            if(open==a.id){
                Column(Modifier.padding(horizontal=14.dp,vertical=8.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    @Composable fun amount(title:String,value:Long){ValuePair(s.money(value)){Label(title,13,color=s.muted)}}
                    amount(s("Saldo sebelumnya","Previous balance"),item.start)
                    if(item.opened!=0L)amount(s("Pembukaan","New balance"),item.opened)
                    amount(s("Transaksi tercatat","Posted activity"),item.flow)
                    amount(s("Transfer bersih","Net transfers"),item.moves)
                    if(item.adjustments!=0L)amount(s("Penyesuaian","Adjustments"),item.adjustments)
                    SheetRule()
                    amount(s("Saldo akhir","Closing balance"),item.end)
                    Action(s("Periksa jurnal","Inspect journal"),Modifier.fillMaxWidth().testTag("change-journal-"+a.id)){
                        model.update{if(ledger===book && panel in listOf(Panel.Report,Panel.AccountDetail))openJournal(item.criteria)else this}
                    }
                }
            }
        }
    }
    if(items.size>limit)Action(s("Lihat lainnya","Show more"),Modifier.fillMaxWidth()){limit+=6}
}

@Composable internal fun PivotMonths(book:Ledger,month:MonthView,axis:PivotAxis,id:String?,model:LabModel){
    val s=style
    InsightFold("pivot-months",s("Bandingkan hingga 6 bulan","Compare up to 6 months")){
        val trend=remember(book,month.month,axis,id){book.pivotHistory(month,axis,id)}
        for((m,line) in trend){
            val through=minOf(m.atEndOfMonth(),book.asOf)
            val filters=pivotFilter(axis,id).copy(monthOnly=false,from=m.atDay(1),until=through)
            val click:(()->Unit)?=if(line.count==0)null else ({
                model.update{if(ledger===book && panel==Panel.Report && report==ReportKind.Pivot)openJournal(filters)else this}
            })
            CatalogRow(s.month(m),s.money(line.income,true)+" · "+s.money(-line.expense),line.net,
                modifier=Modifier.testTag("pivot-month-"+m),open=click)
        }
    }
}

@Composable internal fun UpcomingBills(book:Ledger,model:LabModel){
    val s=style
    val items=remember(book){book.billWindow()}
    val due=items.filter{it.date>=book.asOf}
    val missing=due.count{it.signed==null}
    val outflow=due.mapNotNull{it.signed}.filter{it<0}.fold(java.math.BigInteger.ZERO){a,b->a-b.toBigInteger()}
    val inflow=due.mapNotNull{it.signed}.filter{it>0}.fold(java.math.BigInteger.ZERO){a,b->a+b.toBigInteger()}
    Card{
        val last=book.asOf.plusDays(29)
        Label(s.day(book.asOf)+" "+book.asOf.year+" – "+s.day(last)+" "+last.year,14,true)
        ValuePair(s.grossMoney(outflow)){Label(s("Harus dibayar","Due to pay"),13)}
        ValuePair(s.grossMoney(inflow)){Label(s("Akan diterima","Expected income"),13)}
        if(missing>0)Label(missing.toString()+s(" tanpa nominal belum dihitung."," without amounts excluded."),12,color=s.muted)
        if(items.size>due.size)Label(s("Jadwal tertunda ditampilkan sekali di luar total. Selesaikan untuk melihat periode berikutnya.",
            "Overdue schedules are shown once outside totals. Resolve to see following dates."),12,color=s.muted)
        if(book.activeBills().any{it.due==null})Label(s("Jadwal tanpa tanggal tidak masuk kalender.","Undated schedules excluded."),12,color=s.muted)
    }
    BillBalances(book)
    var count by remember(book){mutableIntStateOf(8)}
    CatalogGroup{
        items.take(count).forEachIndexed{i,item->
            if(i>0)SheetRule()
            val past=item.date<book.asOf
            val sub=when{
                past->s("Lewat tempo · ","Overdue · ")
                item.date==item.bill.due && item.bill.originalDue!=null->s("Ditunda · ","Postponed · ")
                item.date!=item.bill.due->s("Perkiraan · ","Expected · ")
                else->""
            }+s.day(item.date)+" "+item.date.year+" · "+
                (book.accounts.firstOrNull{it.id==item.bill.accountId}?.name ?: s("Tanpa rekening","No account"))+
                if(item.signed==null)s(" · Nominal belum ada"," · No amount")else ""
            CatalogRow(item.bill.name,sub,item.signed,captionColor=if(past)s.red else s.muted,
                modifier=Modifier.testTag("due-item-"+i),open={
                    model.update{if(panel!=Panel.Bills||ledger!==book)this else copy(panel=Panel.BillDetail,selectedBillId=item.bill.id,billIssue=null)}
                })
        }
    }
    if(items.size>count)Action(s("Lihat lainnya","Show more"),Modifier.fillMaxWidth()){count+=8}
}
