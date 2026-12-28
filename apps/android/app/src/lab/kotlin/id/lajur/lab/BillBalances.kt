package id.lajur.lab

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import java.math.BigInteger
import java.time.LocalDate

internal data class BillDay(val date:LocalDate,val change:BigInteger,val closing:BigInteger,val causes:List<DueItem>)
internal data class BillProjection(val opening:Long,val days:List<BillDay>,val ignored:List<Bill>){
    val lowest=days.minBy{it.closing}
    val shortfall=days.firstOrNull{it.closing.signum()<0}
}

// Start with posted balances. Include only unconsumed bill dates, never a
// second copy of a plan. Daily schedules can fill the entire window.
internal fun Ledger.projectBills(account:Account,length:Int,includeIncome:Boolean):BillProjection{
    require(length in setOf(7,30,90) && account in manualAccounts())
    val opening=balances.getValue(account)
    val through=asOf.plusDays(length-1L)
    val ignored=mutableListOf<Bill>()
    val changes=mutableMapOf<LocalDate,MutableList<DueItem>>()
    for(b in activeBills()){
        if(b.accountId!=account.id || (!includeIncome && b.direction==Kind.Income))continue
        if(b.due!=null && b.due>through)continue
        val dates=b.upcomingDates(b.windowLimit(length))
        if(b.expectedAmount==null || dates.isEmpty() || dates.first()<asOf){
            ignored.add(b)
            continue
        }
        for(day in dates.takeWhile{it<=through}){
            changes.getOrPut(day){mutableListOf()}.add(DueItem(b,day))
        }
    }
    var balance=opening.toBigInteger()
    val days=List(length){i->
        val date=asOf.plusDays(i.toLong())
        val causes=changes[date].orEmpty()
        val change=causes.sumOf{requireNotNull(it.signed).toBigInteger()}
        balance+=change
        BillDay(date,change,balance,causes)
    }
    return BillProjection(opening,days,ignored)
}

@Composable internal fun BillBalances(book:Ledger){
    val s=style
    InsightFold("bill-simulation",s("Simulasi saldo per rekening","Balance by account")){
        val accounts=remember(book){book.manualAccounts()}
        if(accounts.isEmpty())return@InsightFold
        var selected by rememberReading("BillBalances.selected",book){mutableStateOf(accounts.first())}
        var length by rememberReading("BillBalances.length"){mutableIntStateOf(30)}
        var income by rememberReading("BillBalances.income"){mutableStateOf(true)}
        val projection=remember(book,selected,length,income){book.projectBills(selected,length,income)}
        val unassigned=remember(book){val ids=accounts.map{it.id}.toSet()
            book.activeBills().count{it.accountId !in ids}}
        Label(s("Saldo akhir hari dari jadwal berulang saja. Transaksi rencana terpisah. Simulasi tidak mencatat transaksi.",
            "End-of-day balances for recurring schedules only. Plans are separate. No transactions are posted."),13)
        if(unassigned>0)Label(unassigned.toString()+s(" jadwal aktif tanpa rekening yang cocok."," active schedules have no matching account."),13,color=s.muted)
        CatalogGroup(radioGroup=true){
            for(a in accounts)CatalogRow(a.name,amount=book.balances.getValue(a),mode=RowMode.Radio(a==selected),
                modifier=Modifier.testTag("simulate-"+a.id),open={selected=a})
        }
        val horizons=listOf(7,30,90)
        ChoiceSegments(horizons.map{it.toString()+s(" hari"," days")},horizons.indexOf(length),
            tag={"horizon-"+horizons[it]}){length=horizons[it]}
        ChoiceCheck(s("Sertakan pemasukan","Include income"),income,
            Modifier.fillMaxWidth().testTag("simulate-income")){income=!income}
        val tabs=listOf(s("Ringkasan","Summary"),s("Per hari","Daily"))
        var daily by remember{mutableStateOf(false)}
        ChoiceSegments(tabs,if(daily)1 else 0,tag={if(it==0)"simulated-summary" else "simulated-changes"}){daily=it==1}
        Card{
            Label(selected.name+" · "+if(income)s("Dengan pemasukan","With income")else s("Pengeluaran saja","Expenses only"),14,true)
            projection.ignored.forEach{Label(it.name+s(" belum dihitung. Periksa tanggal, nominal dan tunggakan.",
                " excluded. Check dates, amount and overdue payments."),13,color=s.muted)}
            if(!daily)CatalogRow(s("Saldo terkini","Current balance"),s.money(projection.opening))
            projection.shortfall?.let{day->
                Label(s("Kurang pada ","Short on ")+s.day(day.date)+" "+day.date.year+" · "+s.grossMoney(day.closing.abs()),14,true,color=s.red)
                ValuePair(s.grossMoney(day.closing-day.change)){Label(s("Saldo awal hari","Opening balance"),13)}
                for(item in day.causes)ValuePair(s.money(requireNotNull(item.signed),true)){Label(item.bill.name,13)}
                Label(s("Siapkan dana sebelum jatuh tempo. Buka jadwal di agenda jika perlu menunda.",
                    "Add funds before the due date. Open the schedule in the agenda to postpone."),13,color=s.muted)
            }
            if(!daily)CatalogRow(s("Terendah · ","Lowest · ")+projection.lowest.date,s.grossMoney(projection.lowest.closing))
            val last=projection.days.last()
            CatalogRow(s("Saldo akhir · ","Closing · ")+last.date,s.grossMoney(last.closing))
        }
        if(daily) {
            Label(s("Hari dengan perubahan saldo","Dates with balance changes"),14,true)
            val changes=projection.days.filter{it.change.signum()!=0}
            if(changes.isEmpty())Label(s("Tidak ada perubahan bersih.","No net changes."),13)
            else CatalogGroup{
                for(d in changes)CatalogRow(s.day(d.date)+" · "+s.grossMoney(d.change),s("Saldo akhir ","Closing balance ")+s.grossMoney(d.closing))
            }
        }
    }
}
