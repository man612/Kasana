package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.util.UUID
import kotlin.math.roundToLong

private fun Style.loanType(type:LoanKind)=when(type){
    LoanKind.Mortgage->invoke("KPR","Mortgage")
    LoanKind.Auto->invoke("Kendaraan","Auto")
    LoanKind.Student->invoke("Pendidikan","Education")
    LoanKind.Personal->invoke("Pribadi","Personal")
    LoanKind.Business->invoke("Usaha","Business")
    LoanKind.Medical->invoke("Kesehatan","Medical")
    LoanKind.Other->invoke("Lainnya","Other")
}
private fun Style.loanError(issue:LoanIssue)=when(issue){
    LoanIssue.Invalid->invoke("Periksa kembali isian pinjaman.","Check loan fields.")
    LoanIssue.Missing->invoke("Pinjaman atau pembayaran tidak ditemukan.","Loan or payment not found.")
    LoanIssue.Archived->invoke("Aktifkan kembali pinjaman yang diarsipkan.","Restore the archived loan first.")
    LoanIssue.Overpay->invoke("Nominal melebihi saldo pokok yang tercatat.","Amount exceeds the recorded outstanding principal.")
    LoanIssue.History->invoke("Pinjaman masih memiliki riwayat atau referensi. Arsipkan bila diperlukan.","The loan has history or references. Archive it instead.")
    LoanIssue.Source->invoke("Periksa rekening sumber dan tanggal pembayaran.","Check the source account and payment date.")
    LoanIssue.Date->invoke("Tanggal pinjaman tidak valid.","Invalid loan date.")
    LoanIssue.Linked->invoke("Lepaskan tautan pembayaran terlebih dahulu.","Unlink this payment first.")
    LoanIssue.Group->invoke("Lepaskan transaksi dari grup terlebih dahulu.","Remove the payment from its transaction group first.")
}
private fun parseLoanMoney(input:String):Long?=if(input.isNotEmpty()&&input.length<=12&&input.all{it=='0'})0L else parseLabAmount(input)
private fun Style.loanDate(date:LocalDate?)=date?.let{day(it)+" "+it.year}?:invoke("Tidak ditentukan","Not set")
private fun Style.loanRate(rate:Double):String=java.math.BigDecimal.valueOf(rate).stripTrailingZeros().toPlainString()
    .let{if(english)it else it.replace('.',',')}+"%"
private fun Style.loanStatus(p:LoanProfile,outstanding:Long)=when{
    p.archived->invoke("Diarsipkan","Archived")
    outstanding==0L->invoke("Lunas","Paid off")
    else->invoke("Aktif","Active")
}

@Composable internal fun LoanPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val loan=ledger.loan(session.selectedLoanId)
    val account=loan?.let{ledger.loanAccount(it.id)}
    fun go(p:Panel)=model.update{copy(panel=p,loanIssue=null)}
    @Composable fun Error(){session.loanIssue?.let{Label(s.loanError(it),13,color=s.red)}}
    when(session.panel){
        Panel.Loans->{
            val all=ledger.catalog.loans
            val tracked=all.filterNot{it.archived}
            val total=tracked.fold(0L){sum,p->checkedSum(sum,ledger.outstanding(p.id))}
            var archivedOpen by rememberReading("LoanPanel.archivedOpen"){mutableStateOf(false)}
            @Composable fun Create() {
                Action(s("Tambah pinjaman","Add loan"),Modifier.fillMaxWidth().testTag("loan-create"),true){
                    model.update{copy(panel=Panel.LoanCreate,selectedLoanId=null,selectedLoanPaymentId=null,loanIssue=null)}
                }
            }
            if(all.isEmpty()) {
                RevealItem(0) {
                    EmptyPanel(LajurGlyph.Loan,s("Belum ada pinjaman","No loans yet"),
                        s("Pantau cicilan dan sisa pokok sejak pembayaran pertama.","Track payments and remaining principal from day one.")) { Create() }
                }
                return
            }
            RevealItem(0){Card{
                PanelHeading(LajurGlyph.Loan,s("Sisa pokok tercatat","Recorded outstanding"),s.loanDate(ledger.asOf))
                FittedRollingMoney(total,30)
                Label(s("Pinjaman aktif","Active loans")+" · "+tracked.count{ledger.outstanding(it.id)>0},13,color=s.muted)
                Create()
            }}
            @Composable fun Rows(rows:List<LoanProfile>,label:String,index:Int){
                if(rows.isNotEmpty())RevealItem(index){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(7))){
                    Label(label,13,true,s.muted)
                    CatalogGroup{rows.forEachIndexed{i,p->
                        if(i>0)SheetRule()
                        val a=ledger.loanAccount(p.id);val amount=ledger.outstanding(p.id)
                        CatalogRow(a.name,s.loanType(p.type)+" · "+s.loanRate(p.annualRate),amount,pigment(a.color),
                            modifier=Modifier.testTag("loan-row-"+p.id),open={model.update{copy(panel=Panel.LoanDetail,selectedLoanId=p.id,selectedLoanPaymentId=null,loanIssue=null,groupReturnId=null)}})
                        Meter((p.original-amount).coerceAtLeast(0),p.original,s.green)
                    }}
                }}
            }
            Rows(tracked.filter{ledger.outstanding(it.id)>0},s("Aktif","Active"),1)
            Rows(tracked.filter{ledger.outstanding(it.id)==0L},s("Lunas","Paid off"),2)
            if(total>0)DebtSummary(ledger,model)
            if(total>0)InsightFold("loan-calendar",s("Perkiraan cicilan 12 bulan","Next 12 months of instalments")){
                val plan=remember(ledger){ledger.loanCalendar()}
                Label(s("Pokok dan bunga, mulai bulan ini.","Principal and interest, starting this month."),13,color=s.muted)
                if(plan.missing>0)Label(s("Tanpa jadwal yang bisa dihitung · ","Unscheduled loans · ")+plan.missing,14,true)
                var shown by rememberReading("LoanPanel.shown",ledger){mutableStateOf<java.time.YearMonth?>(null)}
                androidx.activity.compose.BackHandler(shown!=null){shown=null}
                for((period,n) in plan.months){
                    if(shown==null) CatalogRow(s.month(period),s.grossMoney(n),
                        modifier=Modifier.testTag("instalment-"+period),open={shown=period})
                    if(shown!=period)continue
                    DetailHeading(s.month(period),"instalment-back",s.grossMoney(n)){shown=null}
                    for((p,step) in plan.details.getValue(period)){
                        CatalogRow(ledger.loanAccount(p.id).name,(step.date?.let{s.day(it)} ?: s.month(period))+" · "+s("Pokok ","Principal ")+
                            s.money(step.principal)+" · "+s("Bunga ","Interest ")+s.money(step.interest),
                            modifier=Modifier.testTag("instalment-loan-"+p.id),open={
                                model.update{if(this.ledger!==session.ledger || panel!=Panel.Loans || !sectionReady())this
                                    else copy(panel=Panel.LoanDetail,selectedLoanId=p.id,selectedLoanPaymentId=null,loanIssue=null,groupReturnId=null)}
                            })
                    }
                }
            }
            val archived=all.filter{it.archived}
            if(archived.isNotEmpty()){
                RevealItem(3){CatalogGroup{
                    CatalogRow(s("Diarsipkan","Archived"),archived.size.toString(),modifier=Modifier.testTag("loan-archived"),mode=RowMode.Disclosure(archivedOpen),open={archivedOpen=!archivedOpen})
                }}
                MotionVisibility(archivedOpen,follow=true){Rows(archived,s("Pinjaman diarsipkan","Archived loans"),4)}
            }
        }
        Panel.LoanDetail->{
            if(loan==null||account==null)return
            val outstanding=ledger.outstanding(loan.id)
            val projection=remember(loan,outstanding){projectLoan(outstanding,loan.original,loan.annualRate,loan.plannedPayment)}
            val rows=remember(ledger,loan.id){ledger.loanPayments(loan.id)}
            RevealItem(0){Card{
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(9)),verticalAlignment=Alignment.CenterVertically){
                    Badge(LajurGlyph.Loan,pigment(account.color))
                    Column(Modifier.weight(1f)){Label(account.name,21,true);Label(s.loanType(loan.type)+" · "+s.loanStatus(loan,outstanding),13,color=s.muted)}
                }
                Spacer(Modifier.height(LajurSpacing.caption))
                ValuePair(s.money(loan.original),ink=s.muted,size=12) {
                    Label(s("Pokok awal","Original principal"),12,color=s.muted)
                }
                Label(s("Sisa pokok","Outstanding principal"),13,color=s.muted)
                FittedRollingMoney(outstanding,33,if(outstanding==0L)s.green else s.text)
                Meter((loan.original-outstanding).coerceAtLeast(0L),loan.original,s.green)
                ValuePair(s.money((loan.original-outstanding).coerceAtLeast(0L)),size=13) {
                    Label(s("Pokok terbayar","Principal repaid"),13,color=s.muted)
                }
                if(outstanding>0&&!loan.archived)ValuePair(s.loanDate(nextLoanPayment(loan.paymentDay,loan.start,ledger.asOf))){
                    Label(s("Jadwal berikutnya","Next scheduled"),13,color=s.muted)
                }
                if(!loan.archived)Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Action(s("Catat cicilan","Record payment"),Modifier.weight(1.5f).fillMaxHeight().testTag("loan-pay"),true,outstanding>0){model.update{copy(panel=Panel.LoanPay,selectedLoanPaymentId=null,loanIssue=null,principalDraft=null)}}
                    Action(s("Ubah","Edit"),Modifier.weight(1f).fillMaxHeight().testTag("loan-edit")){go(Panel.LoanEdit)}
                }
                else Label(s("Kewajiban tercatat tetap dihitung pada kekayaan bersih.","Recorded debt remains included in net worth."),12,color=s.muted)
            }}
            RevealItem(1){Card{
                Label(s("Rencana cicilan","Repayment plan"),16,true)
                ValuePair(loan.plannedPayment?.let{s.money(it)}?:s("Belum diatur","Not set")){
                    Label(s("Cicilan per bulan","Monthly payment"),14,color=s.muted)
                }
                SheetRule()
                ValuePair(s.loanRate(loan.annualRate)){Label(s("Bunga per tahun","Annual interest"),14,color=s.muted)}
                if(projection!=null)ValuePair(s.money(projection.monthlyInterest.roundToLong())){
                    Label(s("Perkiraan bunga bulan ini","Est. interest this month"),14,color=s.muted)
                }
            }}
            if(projection!=null)RevealItem(2){
                Card{
                    Label(s("Proyeksi pelunasan","Payoff projection"),16,true)
                    when(projection.trajectory){
                        LoanTrajectory.Settled->Label(s("Pokok tercatat sudah lunas.","Recorded principal is settled."),14,true,s.green)
                        LoanTrajectory.NoPayment->Label(s("Atur rencana pembayaran bulanan untuk melihat proyeksi.","Set a planned monthly payment to see a projection."),13,color=s.muted)
                        LoanTrajectory.BelowInterest->Label(s("Rencana pembayaran tidak menutup estimasi bunga bulanan.","The planned payment does not cover estimated monthly interest."),13,color=s.red)
                        LoanTrajectory.BeyondHorizon->Label(s("Pelunasan berada di luar batas proyeksi 100 tahun.","Payoff is beyond the 100-year projection horizon."),13,color=s.muted)
                        LoanTrajectory.Amortizing->{
                            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
                                Column(Modifier.weight(1f)){Label(s("Perkiraan waktu","Estimated time"),12,color=s.muted)
                                    Label(projection.monthsRemaining.toString()+s(" bulan"," months"),19,true)}
                                Column(Modifier.weight(1f)){Label(s("Estimasi bunga tersisa","Est. remaining interest"),12,color=s.muted)
                                    FittedRollingMoney(requireNotNull(projection.estimatedInterest).roundToLong(),19)}
                            }
                            LoanChart(projection)
                            Label(s("Estimasi memakai bunga tetap. Jumlah tagihan sebenarnya bisa berbeda.","Fixed-rate illustration, not a lender bill or payoff quote."),12,color=s.muted)
                        }
                    }
                }
            }
            if(!loan.archived && outstanding>0)LoanSimulator(ledger,loan,model,session.saving)
            if(!loan.archived && outstanding>0 && loan.plannedPayment!=null)ExtraPrincipal(loan,outstanding,ledger,model)
            PrincipalHistory(ledger,loan)
            RevealItem(3){CatalogGroup{
                CatalogRow(s("Mulai pinjaman","Loan start"),s.loanDate(loan.start))
                SheetRule();CatalogRow(s("Saldo awal tercatat sejak","Opening snapshot from"),s.loanDate(loan.anchor))
                SheetRule();CatalogRow(s("Tenor","Term"),loan.term?.let{it.toString()+s(" bulan"," months")}?:s("Tidak ditentukan","Not set"))
                SheetRule();CatalogRow(s("Minimum pembayaran","Minimum payment"),loan.minPayment?.let{s.money(it)}?:s("Tidak ditentukan","Not set"))
                if(loan.lender.isNotBlank()){SheetRule();CatalogRow(s("Pemberi pinjaman","Lender"),loan.lender)}
                if(loan.accountNumber.isNotBlank()){SheetRule();CatalogRow(s("Nomor referensi","Account reference"),loan.accountNumber)}
            }}
            RevealItem(4){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Label(s("Pembayaran pokok","Principal payments"),16,true,modifier=Modifier.weight(1f))
                if(!loan.archived&&ledger.outstanding(loan.id)>0)Action(s("Tautkan","Link"),Modifier.testTag("loan-link")){go(Panel.LoanLink)}
                else Label(rows.size.toString(),13,color=s.muted)
            }}
            if(rows.isEmpty())RevealItem(5){Card{Label(s("Belum ada pembayaran di sesi ini","No payments in this session"),13,color=s.muted)}}
            else RevealItem(5){CatalogGroup{rows.forEachIndexed{i,row->
                if(i>0)SheetRule()
                CatalogRow(row.account.name,s.loanDate(row.date)+(if(row.id in loan.linkedCategories)s(" · Tertaut"," · Linked")else ""),-row.signed,modifier=Modifier.testTag("loan-payment-"+row.id),
                    open={model.update{copy(panel=Panel.LoanPaymentDetail,selectedLoanPaymentId=row.id,loanIssue=null)}})
            }}}
            RevealItem(6){Card{
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    Label(s("Linimasa","Timeline"),15,true,modifier=Modifier.weight(1f))
                    Action(s("Catatan","Note"),Modifier.testTag("loan-note")){go(Panel.LoanNote)}
                }
                if(loan.events.isEmpty())Label(s("Belum ada perubahan","No changes yet"),13,color=s.muted)
                loan.events.asReversed().forEach{e->
                    val title=when(e.kind){
                        LoanEventKind.Rate->s("Bunga diubah","Rate changed")
                        LoanEventKind.Term->s("Tenor diubah","Term changed")
                        LoanEventKind.PlannedPayment->s("Rencana pembayaran diubah","Payment plan changed")
                        LoanEventKind.Correction->s("Koreksi saldo","Balance correction")
                        LoanEventKind.Note->s("Catatan","Note")
                    }
                    val detail=when(e.kind){
                        LoanEventKind.PlannedPayment,LoanEventKind.Correction->listOf(e.before,e.after).joinToString(" → "){it?.toLongOrNull()?.let{s.money(it)}?:"—"}
                        LoanEventKind.Rate->listOf(e.before,e.after).joinToString(" → "){it?.toDoubleOrNull()?.let{s.loanRate(it)}?:"—"}
                        LoanEventKind.Term->listOf(e.before,e.after).joinToString(" → "){it?:"—"}
                        LoanEventKind.Note->e.after.orEmpty()
                    }
                    CatalogRow(title,s.loanDate(e.date)+" · "+detail)
                }
            }}
            RevealItem(7){CatalogGroup{
                if(!loan.archived){
                    CatalogRow(s("Koreksi saldo tercatat","Correct recorded balance"),modifier=Modifier.testTag("loan-correct"),open={go(Panel.LoanCorrect)})
                    SheetRule()
                }
                CatalogRow(if(loan.archived)s("Aktifkan kembali","Restore loan")else s("Arsipkan pinjaman","Archive loan"),
                    modifier=Modifier.testTag("loan-archive"),open={model.applyLoan(LoanChange.Archive(loan.id,!loan.archived))})
            }}
            RevealItem(8){IntentAction(s("Hapus pinjaman","Delete loan"),Modifier.fillMaxWidth().testTag("loan-delete"),ActionIntent.Destructive,!session.saving){go(Panel.LoanDelete)}}
            Error()
        }
        Panel.LoanCreate,Panel.LoanEdit->LoanForm(ledger,session,loan,account,model)
        Panel.LoanPay->{
            if(loan==null||account==null)return
            val previous=ledger.loanPayments(loan.id).firstOrNull{it.id==session.selectedLoanPaymentId}
            val maximum=ledger.loanMax(loan.id,previous?.id)
            val sources=remember(ledger){ledger.manualAccounts()}
            val key=remember{UUID.randomUUID().toString()}
            var selected by rememberReading("LoanPanel.form0.selected"){mutableStateOf(previous?.account?.id?:sources.firstOrNull()?.id)}
            val seed=session.principalDraft?.takeIf{it.first==loan.id && previous==null}?.second
            var amount by rememberReading("LoanPanel.form0.amount", loan.id,previous,seed){mutableStateOf(previous?.signed?.let{(-it).toString()}?:seed?.toString().orEmpty())}
            TrackPageChoices(selected,amount)
            var options by remember{mutableStateOf(false)}
            androidx.activity.compose.BackHandler(options){options=false}
            val source=sources.firstOrNull{it.id==selected}
            val parsed=parseLabAmount(amount)
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Loan,account.name,s("Sisa pokok sebelum pembayaran","Principal before payment"))
                    if(previous!=null)ValuePair(s.money(-previous.signed)){Label(s("Nilai lama","Previous amount"),13,color=s.muted)}
                    FittedRollingMoney(maximum,28)
                    Label(s("Pokok yang dibayar","Principal payment"),14,true)
                    Field(amount,s("Nominal pembayaran","Payment amount"),"loan-amount",true,28){amount=it}
                    Action(s("Isi sisa pokok","Fill outstanding"),Modifier.fillMaxWidth().testTag("loan-fill"),enabled=maximum>0){amount=maximum.toString()}
                    if(parsed!=null && parsed<=maximum) {
                        val after=maximum-parsed
                        RatioRail(listOf(parsed.toDouble() to s.green,after.toDouble() to s.text.copy(.11f)))
                        ValuePair(s.money(after),Modifier.testTag("loan-after"),s.green,15) {
                            Label(s("Sisa setelah bayar","After payment"),13,true)
                        }
                    } else if(parsed!=null) Label(s.loanError(LoanIssue.Overpay),13,color=s.red)
                }}
                RevealItem(1){CatalogGroup{
                    CatalogRow(s("Rekening sumber","Source account"),source?.name?:s("Pilih rekening","Choose account"),
                        account=source,modifier=Modifier.testTag("loan-source"),mode=RowMode.Disclosure(options),open={options=!options})
                    MotionVisibility(options){CatalogGroup(picker=true, radioGroup=true){sources.forEachIndexed{index,a->
                        if(index>0)SheetRule();CatalogRow(a.name,s.money(ledger.balances.getValue(a)),account=a,modifier=Modifier.testTag("loan-source-"+a.id),
                            mode=RowMode.Radio(selected==a.id),open={selected=a.id;options=false})
                    }}}
                    SheetRule();CatalogRow(s("Ke pinjaman","To loan"),account.name,glyph=LajurGlyph.Loan)
                    SheetRule();CatalogRow(s("Tanggal","Date"),s.loanDate(previous?.date?:ledger.asOf),glyph=LajurGlyph.Calendar)
                }}
                if(source!=null && parsed!=null && parsed<=maximum)RevealItem(2){
                    val restored=previous?.takeIf{it.account.id==source.id}?.let{-it.signed}?:0L
                    val after=ledger.balances.getValue(source).toBigInteger()+restored.toBigInteger()-parsed.toBigInteger()
                    Card{
                        CatalogRow(s("Saldo sumber setelah bayar","Source balance after payment"),s.grossMoney(after))
                        if(after.signum()<0)Label(s("Saldo sumber akan negatif.","Source balance will be negative."),13,color=s.red)
                        if(previous!=null && previous.account.id!=source.id)CatalogRow(previous.account.name,
                            s("Saldo setelah pengembalian · ","After reversal · ")+s.grossMoney(ledger.balances.getValue(previous.account).toBigInteger()-previous.signed.toBigInteger()))
                    }
                }
                RevealItem(3){Label(s("Ini hanya mencatat cicilan. Lajur tidak mengirim uang. Catat bunga secara terpisah.","Recorded as a principal transfer, not a new expense. Actual interest is not auto-billed."),13,color=s.muted)}
                Error()
            },footer={
                Action(s("Simpan cicilan","Save payment"),Modifier.fillMaxWidth().testTag("loan-pay-save"),true,
                    !session.saving&&!loan.archived&&source!=null&&parsed!=null&&parsed<=maximum){
                    model.applyLoan(LoanChange.Pay(loan.id,requireNotNull(source).id,requireNotNull(parsed),key,previous?.id))
                }
            })
        }
        Panel.LoanPaymentDetail->{
            if(loan==null||account==null)return
            val row=ledger.loanPayments(loan.id).firstOrNull{it.id==session.selectedLoanPaymentId}?:return
            RevealItem(0){Card{
                PanelHeading(LajurGlyph.Transfer,s("Pembayaran pokok","Principal payment"),row.account.name+" → "+account.name)
                FittedRollingMoney(-row.signed,30,s.green)
                Label(s.loanDate(row.date),13,color=s.muted)
            }}
            RevealItem(1){CatalogGroup{
                CatalogRow(s("Dari rekening","From account"),row.account.name,row.signed)
                SheetRule();CatalogRow(s("Ke pinjaman","To loan"),account.name,-row.signed)
            }}
            if(!loan.archived&&row.id in loan.linkedCategories)RevealItem(2){Card{
                Label(s("Pembayaran berasal dari pengeluaran tertaut. Lepas tautan untuk memulihkan kategori asal.","This payment was linked from an expense. Unlink to restore its original category."),13,color=s.muted)
                IntentAction(s("Lepas tautan","Unlink"),Modifier.fillMaxWidth().testTag("loan-unlink"),ActionIntent.Destructive,!session.saving){go(Panel.LoanUnlink)}
            }}
            else if(!loan.archived)RevealItem(2){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("loan-payment-edit"),true){go(Panel.LoanPay)}
                IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("loan-payment-delete"),ActionIntent.Destructive,!session.saving){go(Panel.LoanPaymentDelete)}
            }}
        }
        Panel.LoanLink->{
            if(loan==null)return
            val candidates=remember(ledger,loan.id){ledger.loanLinkCandidates(loan.id)}
            var selected by remember{mutableStateOf(emptySet<String>())}
            var query by remember{mutableStateOf("")}
            val total=candidates.filter{it.id in selected}.fold(0L){sum,e->checkedSum(sum,-e.signed)}
            val maximum=ledger.outstanding(loan.id)
            val rows=candidates.filter{query.isBlank()||it.note.contains(query,true)||it.account.name.contains(query,true)||it.category.name.contains(query,true)}
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Link,account?.name.orEmpty(),s("Nominal dipilih","Selected amount")+" · "+selected.size)
                    FittedRollingMoney(total,26)
                    Label(s("Sisa pokok","Outstanding")+" · "+s.money(maximum),12,color=s.muted)
                    if(total>maximum)Label(s.loanError(LoanIssue.Overpay),13,color=s.red)
                }}
                RevealItem(1){SearchEntry(query,s("Cari pengeluaran","Find expenses"),"loan-link-query"){query=it}}
                RevealItem(2){Label(s("Pengeluaran tunggal sejak tanggal saldo awal, di luar grup transaksi.","Non-split expenses since the opening snapshot, outside transaction groups."),12,color=s.muted)}
                if(rows.isEmpty())RevealItem(3){Card{Label(s("Tidak ada pengeluaran yang memenuhi syarat","No eligible expenses"),13,color=s.muted)}}
                else RevealItem(3){CatalogGroup{rows.forEachIndexed{i,row->
                    if(i>0)SheetRule()
                    val chosen=row.id in selected
                    CatalogRow(row.note.ifBlank{row.category.name},row.account.name+" · "+s.loanDate(row.date),-row.signed,
                        modifier=Modifier.testTag("loan-link-"+row.id),mode=RowMode.Check(chosen),
                        open={selected=if(chosen)selected-row.id else selected+row.id})
                }}}
                Error()
            },footer={
                if(selected.isNotEmpty())ValuePair(s.money(maximum-total),Modifier.fillMaxWidth().padding(bottom=6.dp)){
                    Label(s("Sisa setelah ditautkan","Remaining after linking"),12,true)
                }
                Action(s("Tautkan pembayaran","Link payments"),Modifier.fillMaxWidth().testTag("loan-link-save"),true,
                    !session.saving&&!loan.archived&&selected.size in 1..100&&total<=maximum){
                    model.applyLoan(LoanChange.Link(loan.id,selected))
                }
            })
        }
        Panel.LoanUnlink->{
            if(loan==null)return
            Error()
            Confirmation(s("Lepas tautan pembayaran?","Unlink payment?"),
                s("Pengeluaran dipulihkan dengan kategori asli. Sisa pokok bertambah tanpa mengubah saldo rekening sumber.","Restore the expense and its original category. Outstanding principal increases without changing the source account balance."),
                s("Batal","Cancel"),s("Lepas","Unlink"),"loan-unlink-confirm",!session.saving,false,{model.update{back()}},
                subject=ledger.loanPayments(loan.id).firstOrNull{it.id==session.selectedLoanPaymentId}?.let{
                    account?.name.orEmpty()+"\n"+s.entrySubject(it)
                },symbol=LajurGlyph.Link){
                session.selectedLoanPaymentId?.let{model.applyLoan(LoanChange.Unlink(loan.id,it))}
            }
        }
        Panel.LoanCorrect->{
            if(loan==null)return
            var amount by rememberReading("LoanPanel.form1.amount"){mutableStateOf(ledger.outstanding(loan.id).toString())}
            TrackPageChoices(amount)
            val value=parseLoanMoney(amount)
            val key=remember{UUID.randomUUID().toString()}
            RevealItem(0){Card{
                val before=ledger.outstanding(loan.id)
                PanelHeading(LajurGlyph.Loan,account?.name.orEmpty(),s.loanDate(ledger.asOf))
                ValuePair(s.money(before)){Label(s("Sisa pokok saat ini","Current outstanding"),13,color=s.muted)}
                Label(s("Sisa pokok baru","New recorded principal"),13,color=s.muted)
                Field(amount,s("Nominal","Amount"),"loan-correct-amount",true,28){amount=it}
                if(value!=null)ValuePair(s.money(value-before,true),Modifier.testTag("loan-correction-delta")){
                    Label(s("Perubahan pokok","Principal change"),13,true)
                }
                Label(s("Dicatat pada tanggal simulasi sebagai koreksi saldo, tanpa arus kas.","Recorded on this simulation date as a balance correction, without cash flow."),12,color=s.muted)
            }}
            Error()
            RevealItem(1){Action(s("Simpan koreksi","Save correction"),Modifier.fillMaxWidth().testTag("loan-correct-save"),true,
                !session.saving&&value!=null&&value!=ledger.outstanding(loan.id)){
                model.applyLoan(LoanChange.Correct(loan.id,requireNotNull(value),key))
            }}
        }
        Panel.LoanNote->{
            if(loan==null)return
            var note by rememberReading("LoanPanel.form2.note"){mutableStateOf("")}
            TrackPageChoices(note)
            RevealItem(0){Field(note,s("Catatan","Note"),"loan-note-input"){note=it.take(1000)}}
            Error()
            RevealItem(1){Action(s("Simpan catatan","Save note"),Modifier.fillMaxWidth().testTag("loan-note-save"),true,!session.saving&&note.isNotBlank()){model.applyLoan(LoanChange.Note(loan.id,note))}}
        }
        Panel.LoanDelete,Panel.LoanPaymentDelete->{
            if(loan==null)return
            val payment=session.panel==Panel.LoanPaymentDelete
            val protected=(ledger.entries+ledger.planned+ledger.deleted.flatMap{it.entries}).any{it.account.id==loan.id}
            Error()
            if(!payment&&protected){
                RevealItem(0){Card{Label(s("Pinjaman memiliki riwayat transaksi; arsipkan sebagai gantinya.","This loan has transaction history; archive it instead."),14,color=s.muted)
                    Action(s("Kembali","Back"),Modifier.fillMaxWidth(),true){model.update{back()}}}}
                return
            }
            Confirmation(if(payment)s("Hapus pembayaran?","Delete payment?")else s("Hapus pinjaman?","Delete loan?"),
                if(payment)s("Dua kaki transfer dipindahkan ke sampah. Saldo sumber dan pokok tercatat dihitung ulang.","Both transfer legs move to trash. Source and outstanding balances recalculate.")
                else s("Catatan utang ini akan dihapus dari perhitungan kekayaan bersih. Tidak ada uang yang dibayarkan.","Remove the liability account. Net worth changes, but no cash moves."),
                s("Batal","Cancel"),if(payment)s("Hapus pembayaran","Delete payment")else s("Hapus pinjaman","Delete loan"),"loan-confirm",!session.saving&&(payment||!protected),false,{model.update{back()}},
                subject=if(payment) ledger.loanPayments(loan.id).firstOrNull{it.id==session.selectedLoanPaymentId}?.let{
                    account?.name.orEmpty()+"\n"+s.entrySubject(it)
                } else account?.name.orEmpty()+" · "+s.money(ledger.outstanding(loan.id))){
                if(payment)session.selectedLoanPaymentId?.let{model.applyLoan(LoanChange.DeletePayment(loan.id,it))}
                else model.applyLoan(LoanChange.Delete(loan.id))
            }
        }
        else->Unit
    }
}

@Composable private fun LoanForm(ledger:Ledger,session:Session,loan:LoanProfile?,account:Account?,model:LabModel){
    val s=style
    val creating=session.panel==Panel.LoanCreate
    if(!creating&&(loan==null||account==null))return
    val id=remember{loan?.id?:UUID.randomUUID().toString()}
    var name by rememberReading("LoanPanel.form3.name"){mutableStateOf(account?.name.orEmpty())}
    var type by rememberReading("LoanPanel.form3.type"){mutableStateOf(loan?.type?:LoanKind.Personal)}
    val picker=rememberFormPicker()
    val typesOpen=picker.value=="type"
    var original by rememberReading("LoanPanel.form3.original"){mutableStateOf(loan?.original?.toString().orEmpty())}
    var outstanding by rememberReading("LoanPanel.form3.outstanding"){mutableStateOf(loan?.let{ledger.outstanding(it.id).toString()}.orEmpty())}
    var rate by rememberReading("LoanPanel.form3.rate"){mutableStateOf(loan?.annualRate?.let{java.math.BigDecimal.valueOf(it).stripTrailingZeros().toPlainString()}.orEmpty())}
    var term by rememberReading("LoanPanel.form3.term"){mutableStateOf(loan?.term?.toString().orEmpty())}
    var start by rememberReading("LoanPanel.form3.start"){mutableStateOf<LocalDate?>(loan?.start?:ledger.asOf)}
    var minimum by rememberReading("LoanPanel.form3.minimum"){mutableStateOf(loan?.minPayment?.toString().orEmpty())}
    var planned by rememberReading("LoanPanel.form3.planned"){mutableStateOf(loan?.plannedPayment?.toString().orEmpty())}
    var day by rememberReading("LoanPanel.form3.day"){mutableStateOf(loan?.paymentDay?.toString().orEmpty())}
    var lender by rememberReading("LoanPanel.form3.lender"){mutableStateOf(loan?.lender.orEmpty())}
    var number by rememberReading("LoanPanel.form3.number"){mutableStateOf(loan?.accountNumber.orEmpty())}
    TrackPageChoices(name,type,original,outstanding,rate,term,start,minimum,planned,day,lender,number)
    val p=parseLabAmount(original)
    val b=parseLoanMoney(outstanding)
    val annual=rate.replace(',','.').toDoubleOrNull()?.takeIf{it.isFinite()&&it in 0.0..99.9999}
    val months=term.toIntOrNull()?.takeIf{it in 1..1200}
    val min=parseLoanMoney(minimum)
    val plan=parseLoanMoney(planned)
    val paymentDay=day.toIntOrNull()?.takeIf{it in 1..31}
    val recommended=remember(b,annual,months,start,ledger.asOf){
        if(b==null||annual==null||months==null||start==null)null else{
            val elapsed=ChronoUnit.MONTHS.between(YearMonth.from(requireNotNull(start)),YearMonth.from(ledger.asOf)).coerceAtLeast(0).toInt()
            estimateLoanPayment(b.toDouble(),annual,(months-elapsed).coerceAtLeast(1))?.roundToLong()?.takeIf{it in 1..ACCOUNT_INPUT_LIMIT}
        }
    }
    FormWithPinnedAction(body={
        RevealItem(0){Card{
            PanelHeading(LajurGlyph.Loan,s("Nama pinjaman","Loan name"),
                loan?.let{s("Sisa pokok · ","Outstanding · ")+s.money(ledger.outstanding(it.id))})
            Field(name,s("Nama","Name"),"loan-name",caption=true){name=it.take(200)}
            CatalogRow(s("Jenis","Type"),s.loanType(type),modifier=Modifier.testTag("loan-type"),mode=(if(creating)typesOpen else null)?.let { RowMode.Disclosure(it) } ?: RowMode.Plain,open=if(creating)({picker.value=if(typesOpen)null else "type"})else null)
            MotionVisibility(typesOpen,follow=true){CatalogGroup(picker=true, radioGroup=true){LoanKind.entries.forEachIndexed{i,k->
                if(i>0)SheetRule()
                CatalogRow(s.loanType(k),mode=RowMode.Radio(k==type),modifier=Modifier.testTag("loan-type-"+k.key),open={type=k;picker.value=null})
            }}}
            if(creating){
                Label(s("Pokok awal","Original principal"),12,true,s.muted)
                Field(original,s("Nominal","Amount"),"loan-original",true,24){original=it}
                Label(s("Sisa pokok saat ini","Current outstanding"),12,true,s.muted)
                Field(outstanding,s("Nominal","Amount"),"loan-outstanding",true,24){outstanding=it}
                Action(s("Sama dengan pokok awal","Same as original"),Modifier.fillMaxWidth().testTag("loan-same"),enabled=p!=null){outstanding=original}
                Label(s("Saldo awal dicatat sebagai utang. Uang masuk tetap sama.","Opening amount is recorded as a negative liability, not new income."),12,color=s.muted)
            }else{
                Label(s("Pokok awal","Original principal"),12,color=s.muted)
                FittedRollingMoney(requireNotNull(loan).original,22)
            }
        }}
        RevealItem(1){Card{
            PanelHeading(LajurGlyph.Calendar,s("Bunga dan tenor","Interest and term"))
            Label(s("Bunga tahunan (%)","Annual interest (%)"),12,true,s.muted)
            Field(rate,"0","loan-rate",keyboardType=androidx.compose.ui.text.input.KeyboardType.Decimal){rate=it.filter{c->c.isDigit()||c=='.'||c==','}.take(8)}
            Label(s("Tenor (bulan)","Term (months)"),12,true,s.muted)
            Field(term,s("Opsional","Optional"),"loan-term",keyboardType=androidx.compose.ui.text.input.KeyboardType.Number){term=it.filter(Char::isDigit).take(4)}
            PlanningDate(start,null,"loan-start",s("Tanggal mulai","Start date"),ledger.asOf,picker,latest=ledger.asOf,required=true){start=it?:ledger.asOf}
        }}
        RevealItem(2){Card{
            PanelHeading(LajurGlyph.Repeat,s("Jadwal pembayaran","Payment schedule"))
            Label(s("Pembayaran minimum","Minimum payment"),12,true,s.muted)
            Field(minimum,s("Opsional","Optional"),"loan-minimum",true,21){minimum=it}
            if(recommended!=null)Action(s("Gunakan estimasi ","Use estimate ")+s.money(recommended),Modifier.fillMaxWidth().testTag("loan-estimate")){minimum=recommended.toString()}
            Label(s("Rencana pembayaran bulanan","Planned monthly payment"),12,true,s.muted)
            Field(planned,s("Opsional","Optional"),"loan-planned",true,24){planned=it}
            Label(s("Tanggal pembayaran (1–31)","Payment day (1–31)"),12,true,s.muted)
            Field(day,s("Opsional","Optional"),"loan-day"){day=it.filter(Char::isDigit).take(2)}
        }}
        RevealItem(3){Card{
            Label(s("Pemberi pinjaman","Lender"),12,true,s.muted)
            Field(lender,s("Opsional","Optional"),"loan-lender"){lender=it.take(200)}
            Label(s("Nomor referensi","Account reference"),12,true,s.muted)
            Field(number,s("Opsional","Optional"),"loan-number"){number=it.take(100)}
        }}
        session.loanIssue?.let{Label(s.loanError(it),13,color=s.red)}
    },footer={
        val valid=name.isNotBlank()&&p!=null&&b!=null&&annual!=null&&start!=null&&requireNotNull(start)<=ledger.asOf&&
            (term.isBlank()||months!=null)&&(minimum.isBlank()||min!=null)&&(planned.isBlank()||plan!=null)&&(day.isBlank()||paymentDay!=null)
        Action(s("Simpan pinjaman","Save loan"),Modifier.fillMaxWidth().testTag("loan-save"),true,valid&&!session.saving){
            model.applyLoan(LoanChange.Save(id,name,type,requireNotNull(p),requireNotNull(b),requireNotNull(annual),months,requireNotNull(start),
                min,plan,paymentDay,lender,number,creating))
        }
    })
}

@Composable private fun LoanChart(projection:LoanProjection): Unit = LajurSlot(UiPart.Trend) {
    val s=style
    val samples=remember(projection,s.english) {
        val end=projection.points.last().month.coerceAtLeast(1)
        projection.points.map { p ->
            ProjectionSample(p.month.toFloat()/end,p.outstanding.roundToLong(),
                if(p.month==0) s("Sekarang","Now") else s("Bulan ","Month ")+p.month)
        }
    }
    ProjectionChart(samples,0,"loan-chart")
}
