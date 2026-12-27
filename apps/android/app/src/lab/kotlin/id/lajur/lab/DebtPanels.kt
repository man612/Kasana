package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.parseLabAmount
import java.util.Locale

private fun Style.debtPercent(n:Double)=String.format(if(english)Locale.US else Locale.forLanguageTag("id-ID"),"%.2f%%",n)

@Composable internal fun DebtSummary(book:Ledger,model:LabModel){
    val s=style
    InsightFold("debt-summary",s("Beban dan jadwal cicilan","Debt and payment dates")){
        val totals=remember(book){book.debtOverview()}
        Card{
            totals.repaid?.let{CatalogRow(s("Pokok terbayar · pinjaman aktif","Active principal repaid"),s.debtPercent(100*it))}
            totals.apr?.let{CatalogRow(s("Bunga rata-rata tertimbang","Balance-weighted annual rate"),s.debtPercent(it))}
            CatalogRow(s("Total rencana per bulan","Monthly plans"),s.grossMoney(totals.planned))
            if(totals.unplanned>0)Label(totals.unplanned.toString()+s(" tanpa rencana"," without a plan"),13,color=s.muted)
            totals.remainingInterest?.let{
                CatalogRow(s("Estimasi sisa bunga","Estimated remaining interest"),s.grossMoney(it))
            }
            val counted=totals.items.count{it.interest!=null}
            Label(s("Proyeksi bunga tersedia untuk ","Interest available for ")+counted+" / "+totals.items.size,13,color=s.muted)
        }
        var highest by rememberReading("DebtPanels.highest"){mutableStateOf(false)}
        Action(if(highest)s("Urutkan menurut jadwal","Order by due date")else s("Dahulukan bunga tertinggi","Highest rate first"),
            Modifier.fillMaxWidth().testTag("debt-order")){highest=!highest}
        val rows=if(highest)totals.items.sortedByDescending{it.loan.annualRate} else totals.items
        CatalogGroup{
            for(row in rows)CatalogRow(book.loanAccount(row.loan.id).name,
                (row.due?.toString()?:s("Tanpa tanggal","No date"))+" · "+s.debtPercent(row.loan.annualRate),
                row.amount,modifier=Modifier.testTag("debt-open-"+row.loan.id),open={
                    model.update{
                        if(ledger!==book || panel!=Panel.Loans || !sectionReady())this
                        else copy(panel=Panel.LoanDetail,selectedLoanId=row.loan.id,selectedLoanPaymentId=null,loanIssue=null,groupReturnId=null)
                    }
                })
        }
    }
}

@Composable internal fun PrincipalHistory(book:Ledger,p:LoanProfile){
    val s=style
    InsightFold("principal-history",s("Riwayat sisa pokok","Principal history")){
        val journey=remember(book,p){book.principalJourney(p)}
        Card{
            CatalogRow(s("Awal pencatatan","Opening snapshot"),p.anchor.toString(),-book.loanAccount(p.id).opening)
            journey.closed?.let{
                CatalogRow(s("Saldo menjadi nol","Balance reached zero"),it.toString())
                Label(journey.duration.toString()+s(" bulan sejak mulai"," months since start"),14,true)
                if((journey.early?:0)>0)Label(journey.early.toString()+s(" bulan sebelum akhir tenor"," months before term end"),13,color=s.muted)
            }
            Label(s("Koreksi mengubah sisa pokok tanpa mencatat pembayaran.","Corrections change outstanding principal without recording a payment."),13,color=s.muted)
        }
        var shown by remember(book){mutableIntStateOf(6)}
        for(row in journey.days.asReversed().take(shown))Card{
            CatalogRow(row.date.toString(),s("Sisa pokok","Outstanding"),row.closing)
            if(row.paid>0)CatalogRow(s("Jumlah pembayaran","Paid"),amount=row.paid)
            if(row.correction!=0L)CatalogRow(s("Perubahan karena koreksi","Correction impact"),amount=row.correction)
        }
        if(journey.days.size>shown)Action(s("Lebih lama","Older dates"),Modifier.fillMaxWidth()){shown+=6}
    }
}

@Composable internal fun LoanSimulator(book:Ledger,p:LoanProfile,model:LabModel,busy:Boolean){
    val s=style
    val balance=book.outstanding(p.id)
    key(book,p){
        InsightFold("debt-sim",s("Simulasi dan jadwal pelunasan","Payoff and installments")){
            var digits by rememberReading("DebtPanels.digits"){mutableStateOf(p.plannedPayment?.toString().orEmpty())}
            var term by rememberReading("DebtPanels.term"){mutableStateOf("")}
            var review by remember(digits){mutableStateOf(false)}
            val amount=parseLabAmount(digits)
            val rows=remember(amount){amount?.let{p.schedule(balance,book.asOf,it)}.orEmpty()}
            Card{
                Label(s("Perkiraan bunga tetap. Simulasi tidak memindahkan uang.",
                    "Fixed-rate estimate. Simulations never transfer money."),13,color=s.muted)
                Field(term,s("Target bulan dari sekarang","Months from now"),"debt-months",true){
                    if(it.length<=4)term=it
                }
                val target=remember(term){term.toIntOrNull()?.let{p.paymentBy(balance,it)}}
                if(target!=null)Action(s("Gunakan ","Use ")+s.money(target)+s(" per bulan"," per month"),
                    Modifier.fillMaxWidth().testTag("debt-suggest")){digits=target.toString()}
                else if(term.isNotEmpty())Label(s("Pilih 1–1.200 bulan dengan cicilan yang valid.","Choose 1–1,200 months with a valid installment."),13,color=s.red)
                Field(digits,s("Cicilan bulanan","Monthly payment"),"debt-payment",true){digits=it}
                if(amount!=null && amount<(p.minPayment?:0L))
                    Label(s("Di bawah minimum ","Below minimum ")+s.money(requireNotNull(p.minPayment)),13,color=s.red)
                if(digits.isNotEmpty() && rows.isEmpty())Label(s("Periksa nominal. Cicilan harus melunasi utang dalam 100 tahun.",
                    "Check the amount. Repayment must finish within 100 years."),13,color=s.red)
            }
            if(amount!=null && rows.isNotEmpty()){
                val interest=rows.sumOf{it.interest}
                val old=remember{p.plannedPayment?.let{p.schedule(balance,book.asOf,it)}.orEmpty()}
                Card(Modifier.testTag("debt-result")){
                    Label(rows.size.toString()+s(" bulan"," months"),20,true)
                    rows.last().date?.let{CatalogRow(s("Estimasi lunas","Estimated payoff"),it.toString())}
                    CatalogRow(s("Total bunga","Total interest"),amount=interest)
                    CatalogRow(s("Total pembayaran","Total payments"),amount=balance+interest)
                    if(old.isNotEmpty() && amount!=p.plannedPayment){
                        val delta=old.sumOf{it.interest}-interest
                        CatalogRow(if(delta<0)s("Tambahan bunga","Extra interest")else s("Hemat bunga","Interest saved"),amount=kotlin.math.abs(delta))
                        val gap=old.size-rows.size
                        if(gap!=0)Label(kotlin.math.abs(gap).toString()+if(gap>0)s(" bulan lebih cepat"," months sooner")else s(" bulan lebih lama"," months later"),14,true)
                    }
                }
                if(amount!=p.plannedPayment && amount>=(p.minPayment?:0L)){
                    if(!review)Action(s("Tinjau perubahan","Review plan"),Modifier.fillMaxWidth().testTag("debt-review")){review=true}
                    else Card{
                        androidx.activity.compose.BackHandler{if(!busy)review=false}
                        Label(book.loanAccount(p.id).name,16,true)
                        Label(s("Hanya rencana bulanan yang berubah. Pembayaran dan sisa utang tetap.",
                            "Only the monthly plan changes. Payments and outstanding debt stay unchanged."),13,color=s.muted)
                        Label((p.plannedPayment?.let{s.money(it)}?:"—")+" → "+s.money(amount),16,true)
                        Action(s("Simpan rencana","Save plan"),Modifier.fillMaxWidth().testTag("debt-save"),true,!busy){
                            model.applyLoan(LoanChange.Plan(p.id,amount),book)
                        }
                        Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("debt-cancel")){review=false}
                    }
                }
                var page by remember(amount){mutableIntStateOf(0)}
                for(row in rows.drop(page*6).take(6))Card{
                    Label(row.date?.toString()?:s("Bulan ","Month ")+row.number,15,true)
                    CatalogRow(s("Pokok","Principal"),amount=row.principal)
                    CatalogRow(s("Bunga","Interest"),amount=row.interest)
                    CatalogRow(s("Bayar","Installment"),amount=row.principal+row.interest)
                    CatalogRow(s("Sisa","Remaining"),amount=row.balance)
                }
                if(page>0)Action(s("Sebelumnya","Previous"),Modifier.fillMaxWidth()){page--}
                if((page+1)*6<rows.size)Action(s("Berikutnya","Next"),Modifier.fillMaxWidth().testTag("debt-next")){page++}
            }
        }
    }
}
