package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun Ledger.unassigned(plan:BudgetPlan):List<Pair<Category,BigInteger>>{
    val owners=plan.categoryOwners()
    val missing=categories.filter{lineOwner(it.id,owners)==null}.toSet()
    val sums=mutableMapOf<Category,BigInteger>()
    for(row in entries){
        if(!row.isCashFlow || row.date<plan.start || row.date>=plan.end)continue
        for((c,n) in refundIndex.budgetParts(row,plan))if(c in missing)
            sums[c]=(sums[c]?:BigInteger.ZERO)+n.toBigInteger()
    }
    return sums.toList().sortedBy{it.second}
}

// Keep the budget's attribution date. A general category search nets a
// refund against its purchase, even when the credit belongs to another plan.
internal fun Ledger.outsideBudgetRows(source:JournalSource.OutsideBudget):Map<String,Long>{
    val plan=catalog.periods().singleOrNull{it.id==source.plan}?:return emptyMap()
    val category=categories.singleOrNull{it.id==source.category}?:return emptyMap()
    if(lineOwner(category.id,plan.categoryOwners())!=null)return emptyMap()
    return buildMap{
        for(row in this@outsideBudgetRows.entries){
            if(!row.isCashFlow || row.date<plan.start || row.date>=plan.end)continue
            val amount=refundIndex.budgetParts(row,plan).filter{it.first==category}.sumOf{it.second}
            if(amount!=0L)put(row.id,amount)
        }
    }
}

internal fun Ledger.accountBudget(plan:BudgetPlan):Map<Account,Map<BudgetLine,BigInteger>>{
    val owners=plan.categoryOwners()
    val lines=plan.lines.associateBy{it.id}
    val byCategory=categories.associateWith{lines[lineOwner(it.id,owners)]}
    val sums=linkedMapOf<Account,MutableMap<BudgetLine,BigInteger>>()
    for(row in entries){
        if(!row.isCashFlow || row.date<plan.start || row.date>=plan.end)continue
        for((c,n) in refundIndex.budgetParts(row,plan)){
            val line=byCategory[c]?:continue
            val group=sums.getOrPut(row.account){linkedMapOf()}
            group[line]=(group[line]?:BigInteger.ZERO)+n.toBigInteger()
        }
    }
    return sums
}

@Composable internal fun BudgetReview(book:Ledger,plan:BudgetPlan,model:LabModel){
    val s=style
    InsightFold("budget-unassigned",s("Di luar alokasi","Outside allocations")){
        val rows=remember(book,plan){book.unassigned(plan)}
        if(rows.isEmpty())Label(s("Semua aktivitas sudah dialokasikan.","No unallocated activity."),14)
        else Label(s("Aktivitas bersih ","Net activity ")+s.grossMoney(rows.sumOf{it.second}),15,true)
        for((category,n) in rows)CatalogRow(category.name,s.grossMoney(n),modifier=Modifier.testTag("outside-row-"+category.id),open={
            model.update{if(ledger!==book || !sectionReady())this else openJournal(JournalFilter(cashOnly=true,
                source=JournalSource.OutsideBudget(plan.id,category.id)))}
        })
    }
    InsightFold("budget-account",s("Alokasi per rekening","Allocation activity by account")){
        val parts=remember(book,plan){book.accountBudget(plan)}
        var account by rememberReading("PlanReview.account",book,plan){mutableStateOf<Account?>(null)}
        if(parts.isEmpty())Label(s("Belum ada aktivitas.","No activity yet."),14)
        androidx.activity.compose.BackHandler(account!=null){account=null}
        for((a,lines) in parts){
            val amount=s.grossMoney(lines.values.sumOf{it})
            if(account==null) CatalogRow(a.name,amount,account=a,
                modifier=Modifier.testTag("alloc-account-"+a.id),open={account=a})
            if(a!=account)continue
            DetailHeading(a.name,"alloc-back",amount){account=null}
            CatalogGroup{
                for((line,n) in lines)CatalogRow(line.name,s.grossMoney(n),modifier=Modifier.testTag("alloc-line-"+line.id),open={
                    model.update{if(ledger!==book || !sectionReady())this else openJournal(
                        JournalFilter(accountId=a.id,source=JournalSource.Budget(line.id)))}
                })
            }
        }
    }
}

// Suggest a link only if it is unambiguous in BOTH directions. Settlement
// still requires the existing review and the original ledger identity.
internal fun Ledger.billSuggestions():Map<String,Entry>{
    val choices=activeBills().associate{it.id to billMatches(it)}
    val counts=choices.values.flatten().groupingBy{it.id}.eachCount()
    return choices.mapNotNull{(id,rows)->rows.singleOrNull()?.takeIf{counts[it.id]==1}?.let{id to it}}.toMap()
}
// Validate the full set before publishing a new book. Even an unselected bill
// can make a transaction ambiguous, so match against all active schedules.
internal fun Ledger.matchPayments(review:List<BillChange.Match>):Ledger{
    require(review.size in 1..100 && review.distinctBy{it.id}.size==review.size &&
        review.distinctBy{it.row}.size==review.size)
    val allowed=billSuggestions()
    require(review.all{allowed[it.id]?.id==it.row && bills.single{b->b.id==it.id}.due==it.due})
    val result=review.fold(this){book,change->book.changeBill(change)}
    check(result.entries==entries && result.balances==balances)
    return result
}

internal data class PaymentTrace(val period:BillPeriod,val entry:Entry?,val offset:Long?)
internal fun Ledger.paymentTimeline(b:Bill):List<PaymentTrace>{
    val index=entries.associateBy{it.id}
    return b.periods.asReversed().map{p->
        val row=index[p.transactionId]
        PaymentTrace(p,row,row?.let{it.date.toEpochDay()-p.due.toEpochDay()})
    }
}

@Composable internal fun ScheduleReview(book:Ledger,model:LabModel){
    val s=style
    InsightFold("match-review",s("Usulan pembayaran","Payment suggestions")){
        key(book){
            val session by model.state.collectAsState()
            val results by produceState<Map<String,Entry>?>(null,book){value=withContext(Dispatchers.Default){book.billSuggestions()}}
            val rows=results
            if(rows==null)Label(s("Memeriksa…","Checking…"),14)
            else if(rows.isEmpty())Label(s("Tidak ada kecocokan tunggal.","No unique matches."),14)
            else{
                var selected by rememberReading("suggestions.selected",book){mutableStateOf(emptySet<String>())}
                var review by remember(book){mutableStateOf(false)}
                if(review)androidx.activity.compose.BackHandler{if(!session.saving)review=false}
                Label(s("Periksa sebelum menautkan. Belum ada jadwal yang diubah.","Review before linking. Schedules are unchanged."),13,color=s.muted)
                for(b in book.bills){
                    val e=rows[b.id] ?:continue
                    if(review && b.id !in selected)continue
                    CatalogRow(b.name+" · "+b.due,e.date.toString()+" · "+e.account.name+" · "+e.note,e.signed,
                        modifier=Modifier.testTag("suggested-bill-"+b.id),selected=b.id in selected,multiple=true,
                        open=if(review || session.saving)null else ({
                            selected=if(b.id in selected)selected-b.id else if(selected.size<100)selected+b.id else selected
                        }))
                    if(!review)CatalogRow(s("Buka jadwal","Open schedule"),b.name,open={
                        model.update{if(ledger!==book || panel!=Panel.Bills || !sectionReady())this else
                            copy(panel=Panel.BillDetail,selectedBillId=b.id,billIssue=null)}
                    })
                }
                if(selected.isNotEmpty()){
                    val choices=book.bills.filter{it.id in selected}.map{BillChange.Match(it.id,requireNotNull(it.due),rows.getValue(it.id).id)}
                    if(!review)Action(s("Tinjau pilihan","Review selection")+" · "+choices.size,
                        Modifier.fillMaxWidth().testTag("suggestions-review")){review=true}
                    else{
                        Label(s("Semua periode terpilih akan lunas. Tidak ada transaksi baru atau perubahan saldo.",
                            "Marks all selected periods paid. No new entries or balance changes."),14)
                        Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("suggestions-cancel"),enabled=!session.saving){review=false}
                        Action(s("Tautkan pilihan","Link selected"),Modifier.fillMaxWidth().testTag("suggestions-apply"),true,!session.saving){
                            model.confirmPayments(book,choices)
                        }
                    }
                }
                if(session.billIssue!=null)Label(s("Periksa kembali jadwal dan transaksi.","Check schedules and records again."),14,color=s.red)
            }
        }
    }
}

internal fun Ledger.trackerAttention(t:Tracker):Boolean{
    if(t.status!=TrackerStatus.Active || t.periodOn(asOf) in setOf(TrackerPeriod.Upcoming,TrackerPeriod.Ended))return false
    val limit=t.limit?:return false
    val value=trackerValue(t)
    return if(t.kind==TrackerKind.IncomeTarget)value<limit && (t.end==asOf || trackerStats(t).onTrack==false)
        else value>limit || trackerStats(t).onTrack==false
}
internal fun Ledger.trackerTimeline(t:Tracker):List<Pair<LocalDate,BigInteger>>{
    var sum=BigInteger.ZERO
    return trackerRows(t).filter{it.isCashFlow && !it.isPlanned}.groupBy{it.date}.toSortedMap().map{(date,rows)->
        val n=rows.sumOf{refundIndex.net(it).signed.toBigInteger()}
        sum+=if(t.kind==TrackerKind.Spending)-n else n
        date to sum
    }
}

internal fun Ledger.goalOrder(query:String,archived:Boolean,byDeadline:Boolean):List<Goal>{
    val rows=catalog.goals.filter{(it.status==GoalStatus.Archived)==archived && it.name.contains(query.trim(),true)}
    if(!byDeadline)return rows
    return rows.sortedWith(compareBy<Goal>{it.status!=GoalStatus.Active}.thenBy{goalValue(it)>=it.target}
        .thenBy{it.due?:LocalDate.MAX}.thenBy{it.name})
}

// Estimate past closing values with today's allocation settings. No inferred
// creation date or automatic change to a goal's lifecycle.
internal fun Ledger.heldDays(g:Goal):Int{
    if(g.shares.isEmpty() || g.target<=0)return 0
    val count=g.holdDays.coerceIn(1,365)
    val daily=entries.filter{it.date>asOf.minusDays(count.toLong())}.groupBy{it.date}
    val balancesAt=balances.toMutableMap()
    for(i in 0 until count){
        val day=asOf.minusDays(i.toLong())
        val amount=g.shares.sumOf{goalContribution(g,it,balancesAt).toBigInteger()}
        if(amount<g.target.toBigInteger())return i
        if(i+1<count){
            for(e in daily[day].orEmpty())if(e.account in balancesAt)
                balancesAt[e.account]=Math.subtractExact(balancesAt.getValue(e.account),e.signed)
            balancesAt.keys.removeAll{it.openingDate==day}
        }
    }
    return count
}

@Composable internal fun HoldingReview(book:Ledger,g:Goal){
    val s=style
    if(g.status==GoalStatus.Archived || g.shares.isEmpty())return
    InsightFold("goal-hold",s("Ketahanan saldo","Time at target")){
        val days=remember(book,g){runCatching{book.heldDays(g)}.getOrNull()}
        val required=maxOf(1,g.holdDays)
        if(days==null)Label(s("Saldo historis di luar batas.","Historical balances out of range."),13)
        else{
            Label(if(days==required)s("Target bertahan","Target maintained")else s("Durasi belum terpenuhi","Holding period incomplete"),15,true)
            Label("$days / $required "+s("hari berturut-turut","consecutive days"),14)
            RatioRail(listOf(days.toDouble() to s.green,(required-days).toDouble() to s.field))
        }
        Label(s("Estimasi saldo penutupan dengan alokasi saat ini. Status tujuan tidak berubah.",
            "Estimated closes under current allocations. Goal status stays unchanged."),13,color=s.muted)
    }
}
