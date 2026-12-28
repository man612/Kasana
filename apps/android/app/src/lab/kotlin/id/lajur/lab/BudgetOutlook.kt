package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import java.time.temporal.ChronoUnit

internal data class BudgetOutlook(
    val elapsed:Long,val days:Long,val daysIncludingToday:Long,
    val allocation:BigInteger,val activity:BigInteger,val scheduled:List<Pair<Entry,Long>>
) {
    val incoming=scheduled.fold(BigInteger.ZERO){a,r->a+r.second.coerceAtLeast(0L).toBigInteger()}
    val outgoing=scheduled.fold(BigInteger.ZERO){a,r->a-r.second.coerceAtMost(0L).toBigInteger()}
    val spent=(-activity).max(BigInteger.ZERO)
    val balance=allocation+activity+incoming-outgoing
    val daily=if(daysIncludingToday>0)(allocation+activity-outgoing).max(BigInteger.ZERO)/daysIncludingToday.toBigInteger() else null
}

internal fun Ledger.budgetOutlook(plan:BudgetPlan,line:BudgetLine?,assigned:Long,net:Long):BudgetOutlook {
    require(line==null || line in plan.lines)
    val days=ChronoUnit.DAYS.between(plan.start,plan.end)
    require(days>0)
    val elapsed=(ChronoUnit.DAYS.between(plan.start,asOf)+1).coerceIn(0L,days)
    val remaining=ChronoUnit.DAYS.between(asOf,plan.end).coerceIn(0L,days)
    val owners=plan.categoryOwners()
    val eligible=categories.filter { c ->
        val owner=lineOwner(c.id,owners)
        owner!=null && (line==null || owner==line.id)
    }.mapTo(hashSetOf()){it.id}
    // Include open past-due plans in this period. A split contributes only
    // its covered amount. Posting removes the row from the planned list.
    val rows=planned.asSequence().filter{
        it.isCashFlow && it.isPlanned && it.date>=plan.start && it.date<plan.end
    }.mapNotNull{e->
        val amount=e.categoryAllocations().filter{it.first.id in eligible}.sumOf{it.second}
        if(amount!=0L)e to amount else null
    }.sortedWith(compareBy<Pair<Entry,Long>>({it.first.date},{it.first.time},{it.first.id})).toList()
    return BudgetOutlook(elapsed,days,remaining,assigned.toBigInteger(),net.toBigInteger(),rows)
}

@Composable internal fun BudgetPace(book:Ledger,plan:BudgetPlan,line:BudgetLine?,assigned:Long,net:Long){
    val s=style
    var expanded by rememberReading("budget.pace",book,plan,line){mutableStateOf(false)}
    Action(s("Laju belanja dan rencana","Spending pace and plans"),Modifier.fillMaxWidth().testTag("budget-pace")) {
        expanded=!expanded
    }
    if(!expanded)return
    androidx.activity.compose.BackHandler{expanded=false}
    val outlook=remember(book,plan,line,assigned,net){book.budgetOutlook(plan,line,assigned,net)}
    with(outlook){
        Card(Modifier.testTag("budget-outlook")){
            val percent=contributionPercent(spent,allocation)
            Label(s("Terpakai","Spent")+" · "+(percent?.let{"$it%"} ?: s("Belum dialokasikan","Unfunded")),14,true)
            if(percent!=null)RatioRail(listOf(spent.min(allocation).toDouble() to s.blue,
                (allocation-spent).max(BigInteger.ZERO).toDouble() to s.field))
            Label(s("Waktu berjalan","Elapsed")+" · "+elapsed+"/"+days+s(" hari"," days"),13,color=s.muted)
            RatioRail(listOf(elapsed.toDouble() to s.muted,(days-elapsed).toDouble() to s.field))
            Hairline()
            ValuePair(s.grossMoney(allocation+activity)){Label(s("Sisa saat ini","Available now"),14,true)}
            ValuePair(s.grossMoney(outgoing)){Label(s("Rencana keluar","Planned outflows"),13,color=s.muted)}
            ValuePair(s.grossMoney(incoming)){Label(s("Rencana masuk","Planned inflows"),13,color=s.muted)}
            SheetRule()
            val short=balance.signum()<0
            Label(if(short)s("Kurang setelah rencana","Short after plans")else s("Sisa setelah rencana","Remaining after plans"),13,true,s.muted)
            Label(s.grossMoney(balance.abs()),21,true,if(short)s.red else s.text)
            if(short)Label(s("Kurangi rencana keluar atau tambah alokasi. Saldo rekening tetap.",
                "Reduce planned spending or increase the allocation. Account balances are unchanged."),13)
            daily?.let { amount ->
                Label(s.grossMoney(amount)+s(" per hari · "," per day · ")+daysIncludingToday+s(" hari termasuk hari ini"," days including today"),14,true)
                Label(s("Batas harian menyisihkan pengeluaran terencana dan belum menghitung pemasukan mendatang.",
                    "Daily allowance reserves planned spending and excludes future income."),12,color=s.muted)
            }
            Label(s("Hanya rencana di kategori anggaran. Tagihan berulang yang belum menjadi rencana tidak dihitung.",
                "Only planned entries in budget categories. Recurring bills without planned entries are excluded."),12,color=s.muted)
        }
        if(scheduled.isEmpty())Label(s("Tidak ada rencana dalam periode ini.","No planned entries in this period."),13,color=s.muted)
        else {
            var visible by remember(outlook){mutableIntStateOf(6)}
            CatalogGroup {
                for((index,item) in scheduled.take(visible).withIndex()){
                    val (e,amount)=item
                    if(index>0)SheetRule()
                    CatalogRow(e.note.ifBlank{e.category.name},s.day(e.date)+" · "+e.account.name+
                        if(e.date<book.asOf)s(" · terlewat"," · overdue") else "",amount)
                }
            }
            if(visible<scheduled.size)Action(s("Tampilkan lainnya","Show more"),Modifier.fillMaxWidth()){visible+=6}
        }
    }
}
