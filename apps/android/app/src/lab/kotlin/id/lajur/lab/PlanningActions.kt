package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.parseLabAmount
import java.time.temporal.ChronoUnit
import kotlin.math.abs

// Same half-interval, whole-day tolerance as subscriptions/period-match-window.
// Work on book-local dates. Exact IDR, account and direction are mandatory.
// Existing payments are linked only after a person's explicit choice.
internal fun Ledger.billMatches(b:Bill):List<Entry>{
    val date=b.due?:return emptyList()
    if(b.accountId==null || b.expectedAmount==null || b.direction==Kind.Transfer ||
        b.upcomingDates(1).isEmpty() || manualAccounts().none{it.id==b.accountId})return emptyList()
    val days=when(b.frequency){
        BillFrequency.Daily->0L
        BillFrequency.Weekly->3L
        BillFrequency.Biweekly->7L
        BillFrequency.Monthly->15L
        BillFrequency.Quarterly->45L
        BillFrequency.SemiAnnual->90L
        BillFrequency.Annual->182L
    }
    val next=b.upcomingDates(2).getOrNull(1)
    val amount=if(b.direction==Kind.Income)b.amount else -b.amount
    fun distance(row:Entry)=abs(ChronoUnit.DAYS.between(date,row.date))
    return entries.asSequence().filter{row->
        row.account.id==b.accountId && row.signed==amount && row.date<=asOf &&
        (b.payeeId==null || row.payeeId==b.payeeId) && protections.ordinary(row) &&
        distance(row)<=days && (next==null || distance(row)<=abs(ChronoUnit.DAYS.between(next,row.date)))
    }.sortedWith(compareBy<Entry>({distance(it)},{it.date},{it.id})).toList()
}

@Composable internal fun BillSettlement(book:Ledger,b:Bill,model:LabModel,busy:Boolean,choices:List<Entry>){
    val s=style
    key(b){
        if(b.active && !b.completed && b.due!=null && b.accountId!=null && b.expectedAmount!=null){
            InsightFold("bill-match",s("Cocokkan transaksi lama","Match existing entry")){
                var chosen by remember(book){mutableStateOf<Entry?>(null)}
                var shown by remember{mutableIntStateOf(8)}
                Label(s("Hanya nominal dan rekening yang sama di sekitar jatuh tempo. Periksa catatan sebelum memilih. Saldo tidak berubah.",
                    "Same amount and account near the due date. Check the note before selecting. Your balance will not change."),13,color=s.muted)
                if(choices.isEmpty())Label(s("Tidak ada transaksi yang cocok.","No matching entries."),14)
                for((index,row) in choices.take(shown).withIndex()){
                    CatalogRow(row.note.ifBlank{row.category.name},row.date.toString()+" · "+row.account.name,row.signed,
                        mode=RowMode.Radio(chosen==row),modifier=Modifier.testTag("bill-candidate-"+index),open={chosen=row})
                }
                if(shown<choices.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){shown+=8}
                val row=chosen
                if(row!=null)Card{
                    Label(b.name+" · "+b.due,15,true)
                    Label(row.date.toString()+" · "+s.money(row.signed),15,true)
                    Action(if(b.direction==Kind.Income)s("Tautkan dan tandai diterima","Link and mark received")else s("Tautkan dan tandai lunas","Link and mark paid"),Modifier.fillMaxWidth().testTag("bill-match-confirm"),true,!busy){
                        model.applyBill(BillChange.Match(b.id,b.due,row.id),book)
                    }
                }
            }
        }
    }
}

@Composable internal fun ReopenPeriod(book:Ledger,b:Bill,model:LabModel,busy:Boolean){
    val s=style
    key(b){
        b.periods.lastOrNull()?.let{period->
            InsightFold("bill-reopen",s("Buka kembali periode terakhir","Reopen latest period")){
                Card{
                    Label(b.name+" · "+period.due,15,true)
                    Label(s("Periode kembali belum dibayar. Jadwal yang dijeda tetap dijeda. Tautkan pembayaran lama agar tidak tercatat dua kali.",
                        "The period becomes unpaid. Paused schedules stay paused. Relink an existing payment to avoid a duplicate."),13,color=s.muted)
                    Action(s("Buka kembali tanpa menghapus","Reopen and keep entries"),Modifier.fillMaxWidth().testTag("bill-reopen-confirm"),enabled=!busy){
                        model.applyBill(BillChange.Reopen(b.id,period),book)
                    }
                }
            }
        }
    }
}

@Composable internal fun MonthlyProposal(book:Ledger,goal:Goal,digits:String,model:LabModel){
    val s=style
    val amount=if(digits.isBlank())null else parseLabAmount(digits)?:return
    if(goal.plannedMonthly==amount || goal.status==GoalStatus.Archived)return
    key(goal,digits){
        InsightFold("goal-adopt",if(amount==null)s("Hapus rencana bulanan","Clear monthly plan")else
            s("Jadikan rencana bulanan","Use as monthly plan")){
            Card{
                Label(goal.name,16,true)
                Label(s("Saat ini · ","Now · ")+(goal.plannedMonthly?.let{s.money(it)}?:"—"),14)
                Label(s("Setelah disimpan · ","After saving · ")+(amount?.let{s.money(it)}?:"—"),16,true,s.blue)
                Label(s("Hanya rencana tabungan yang berubah. Tidak ada pemindahan uang otomatis.",
                    "Only the savings plan changes. No automatic transfer is created."),13,color=s.muted)
                Action(s("Simpan rencana","Save plan"),Modifier.fillMaxWidth().testTag("goal-adopt-save"),true){
                    model.applyGoal(GoalChange.Monthly(goal.id,amount),book)
                }
            }
        }
    }
}

// Allocate a hypothetical monthly envelope once, soonest deadlines first.
// Paused and archived goals do not compete. Only explicit saves change a goal.
internal data class GoalFunding(val goal:Goal,val need:Long,val allocation:Long)
internal fun Ledger.fundingPreview(amount:Long):List<GoalFunding>{
    require(amount>=0)
    var available=amount
    return savingPlan().items.map{item->
        val need=minOf(item.remaining,if(item.near)item.remaining else item.demand)
        val allocation=minOf(available,need)
        available-=allocation
        GoalFunding(item.goal,need,allocation)
    }
}

@Composable internal fun FundingPreview(book:Ledger,model:LabModel){
    val s=style
    InsightFold("goals-funding",s("Bagi dana bulan ini","Allocate this month’s savings")){
        var digits by remember(book){mutableStateOf("")}
        Card{
            Label(s("Simulasi dari tenggat terdekat. Dana dihitung satu kali. Saldo tetap.",
                "Preview in deadline order. Each rupiah counts once. Balances stay unchanged."),13,color=s.muted)
            Field(digits,s("Dana yang tersedia","Available savings"),"funding-amount",true){digits=it}
            val amount=parseLabAmount(digits)
            if(amount!=null){
                val preview=remember(book,amount){book.fundingPreview(amount)}
                for((i,line) in preview.withIndex()){
                    val left=line.need-line.allocation
                    CatalogRow(line.goal.name,if(left>0L)s("Kurang ","Short by ")+s.money(left) else s("Terpenuhi","Covered"),
                        line.allocation,modifier=Modifier.testTag("funding-line-"+i),open={
                            model.update{if(ledger!==book || panel!=Panel.Goals || !sectionReady())this
                                else copy(panel=Panel.GoalDetail,selectedEntityId=line.goal.id,goalIssue=null)}
                        })
                }
                Label(s("Belum dibagi · ","Unallocated · ")+s.money(amount-preview.sumOf{it.allocation}),14,true,s.blue)
            }
        }
    }
}

@Composable internal fun PaymentHistoryActions(book:Ledger,b:Bill,model:LabModel,busy:Boolean){
    if(b.periods.isEmpty())return
    val s=style
    key(book,b){
        InsightFold("payment-history-actions",s("Koreksi riwayat pembayaran","Correct payment history")){
            var request by remember { mutableStateOf<BillChange?>(null) }
            var limit by remember { mutableIntStateOf(8) }
            val linked=remember(b){b.periods.asReversed().filter{it.transactionId!=null}}
            val records=remember(book){book.entries.associateBy{it.id}}
            val action=request
            if(action==null){
                val last=b.periods.last()
                if(last.generated!=null)Action(s("Batalkan pembayaran terakhir","Reverse last payment"),
                    Modifier.fillMaxWidth().testTag("payment-reverse"),enabled=!busy){
                    request=BillChange.Reverse(b.id,last)
                }
                if(linked.isEmpty())Label(s("Tidak ada transaksi tertaut.","No linked entries."),14)
                else Label(s("Pilih periode untuk melepas tautan tanpa mengubah saldo.",
                    "Choose a period to unlink without changing balances."),13)
                for((i,p) in linked.take(limit).withIndex()){
                    val e=records[p.transactionId]
                    CatalogRow(p.due.toString(),e?.let{it.account.name+" · "+it.note}
                        ?:s("Transaksi tidak tersedia","Entry unavailable"),e?.signed,
                        modifier=Modifier.testTag("payment-unlink-"+i),open={request=BillChange.Unlink(b.id,p)})
                }
                if(limit<linked.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=8}
            }else{
                androidx.activity.compose.BackHandler{if(!busy)request=null}
                val reverse=action is BillChange.Reverse
                val p=if(action is BillChange.Unlink)action.period else b.periods.last()
                val row=records[p.transactionId]?:book.deleted.singleOrNull{it.key==p.transactionId}?.entries?.singleOrNull()
                val preview=remember(book,action){runCatching{book.changeBill(action)}.getOrNull()}
                Card{
                    Label(b.name+" · "+p.due,15,true)
                    if(row!=null)CatalogRow(row.account.name,row.date.toString()+" · "+row.note,row.signed)
                    if(preview==null)Label(s("Catatan berubah atau masih terkait. Periksa tautannya terlebih dahulu.",
                        "Record changed or in use. Check its links first."),14,color=s.red)
                    else if(reverse && row!=null){
                        Label(s("Periode dibuka kembali. Transaksi otomatis dihapus permanen dan tidak bisa dipulihkan.",
                            "Reopens this period and permanently deletes the generated payment. This cannot be undone."),14)
                        Label(s.money(book.balances.getValue(row.account))+" → "+s.money(preview.balances.getValue(row.account)),15,true,
                            modifier=Modifier.testTag("payment-balance"))
                    }else Label(s("Periode tetap lunas. Transaksi dan saldo tetap sama.",
                        "The period stays paid. The entry and balances stay unchanged."),14)
                    Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("payment-cancel"),enabled=!busy){request=null}
                    IntentAction(if(reverse)s("Batalkan dan hapus permanen","Reverse and permanently delete")
                        else s("Lepas tautan","Unlink"),Modifier.fillMaxWidth().testTag("payment-commit"),
                        ActionIntent.Destructive,!busy && preview!=null){model.applyBill(action,book)}
                }
            }
        }
    }
}
