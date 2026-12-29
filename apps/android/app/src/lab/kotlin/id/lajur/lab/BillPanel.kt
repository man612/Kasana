package id.lajur.lab

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.parseLabAmount
import java.time.LocalDate
import java.util.UUID

private fun Style.billType(t:BillType)=when(t){
    BillType.Subscription->invoke("Langganan","Subscription")
    BillType.Bill->invoke("Tagihan","Bill")
    BillType.Installment->invoke("Cicilan","Installment")
}
private fun Style.frequency(f:BillFrequency)=when(f){
    BillFrequency.Daily->invoke("Harian","Daily")
    BillFrequency.Weekly->invoke("Mingguan","Weekly")
    BillFrequency.Biweekly->invoke("Dua mingguan","Biweekly")
    BillFrequency.Monthly->invoke("Bulanan","Monthly")
    BillFrequency.Quarterly->invoke("Triwulan","Quarterly")
    BillFrequency.SemiAnnual->invoke("Enam bulanan","Semiannual")
    BillFrequency.Annual->invoke("Tahunan","Annual")
}
private fun Style.fullDate(d:LocalDate?)=d?.let{day(it)+" "+it.year}?:invoke("Tidak ditentukan","Not set")
private fun Style.billIssue(issue:BillIssue)=when(issue){
    BillIssue.Invalid->invoke("Periksa kembali pengaturan jadwal.","Check schedule settings.")
    BillIssue.Missing->invoke("Jadwal tidak ditemukan.","Schedule no longer exists.")
    BillIssue.Schedule->invoke("Periksa tanggal, status, atau batas periode.","Check dates, status or period count.")
    BillIssue.Record->invoke("Transaksi tidak dapat dicatat. Periksa akun, kategori dan nominal.","Could not record the entry. Check account, category and amount.")
}

internal enum class ScheduleSort(val idText:String,val enText:String){
    Due("Jatuh tempo","Due date"),Amount("Nominal terbesar","Highest amount"),Name("Nama A–Z","Name A–Z")
}

internal fun List<Bill>.visibleSchedules(from:LocalDate?,through:LocalDate?,sort:ScheduleSort):List<Bill>{
    if(from!=null && through!=null && from>through)return emptyList()
    val rows=filter{b->(from==null || b.due!=null && b.due>=from) && (through==null || b.due!=null && b.due<=through)}
    val tie=compareBy<Bill>{it.name.lowercase()}.thenBy{it.id}
    return rows.sortedWith(when(sort){
        ScheduleSort.Name->tie
        ScheduleSort.Due->compareBy<Bill>{!it.active || it.completed}.thenBy{it.due==null}.thenBy{it.due}.then(tie)
        ScheduleSort.Amount->compareByDescending<Bill>{it.expectedAmount}.then(tie)
    })
}

@Composable internal fun BillPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val b=ledger.bills.firstOrNull{it.id==session.selectedBillId}
    fun navigate(p:Panel)=model.update{copy(panel=p,billIssue=null)}
    @Composable fun Error(){session.billIssue?.let{Label(s.billIssue(it),13,color=s.red)}}
    when(session.panel){
        Panel.Bills->{
            var query by rememberReading("BillPanel.query"){mutableStateOf("")}
            var activeOnly by rememberReading("BillPanel.activeOnly"){mutableStateOf(true)}
            var type by rememberReading("BillPanel.type"){mutableStateOf<BillType?>(null)}
            val section=rememberFormPicker("BillPanel.section")
            val typesOpen=section.value=="type"
            @Composable fun Create() {
                Action(s("Tambah jadwal","Add schedule"),Modifier.fillMaxWidth().testTag("bill-create"),true){
                    model.update{copy(panel=Panel.BillCreate,selectedBillId=null,billIssue=null)}
                }
            }
            if(ledger.bills.isEmpty()) {
                RevealItem(0) {
                    EmptyPanel(LajurGlyph.Calendar,s("Belum ada jadwal","No schedules yet"),
                        s("Atur tanggal tagihan rutin agar mudah melihat jatuh temponya.","Set up a recurring bill to see when it falls due.")) { Create() }
                }
                return
            }
            val active=remember(ledger){ledger.activeBills()}
            var agenda by rememberReading("BillPanel.agenda",ledger){mutableStateOf(false)}
            if(active.isNotEmpty()){
                val title=s("Agenda 30 hari","30-day agenda")
                if(agenda){
                    androidx.activity.compose.BackHandler{agenda=false}
                    Box(Modifier.testTag("bill-calendar").semantics{selected=true}){
                        DetailHeading(title,"bill-list"){agenda=false}
                    }
                    UpcomingBills(ledger,model)
                    return
                }
                val upcoming=remember(ledger){ledger.billWindow().filter{it.date>=ledger.asOf}}
                val overdue=active.count{it.due?.isBefore(ledger.asOf)==true}
                val totals=remember(upcoming){
                    val known=upcoming.mapNotNull{it.signed}
                    known.filter{it<0}.sumOf{-it.toBigInteger()} to known.filter{it>0}.sumOf{it.toBigInteger()}
                }
                Card{
                    Label(s("Perlu dibayar dalam 30 hari","Due in the next 30 days"),14,true,s.muted)
                    if(totals.first.bitLength()<64)FittedRollingMoney(totals.first.toLong(),30)
                    else Label(s.grossMoney(totals.first),24,true)
                    ValuePair(s.grossMoney(totals.second)){Label(s("Perkiraan pemasukan","Expected income"),13,color=s.muted)}
                    if(overdue>0)Label(overdue.toString()+s(" jadwal lewat tempo di luar total"," overdue schedules excluded"),13,true,s.red)
                    if(upcoming.any{it.signed==null})Label(s("Nominal kosong belum dihitung.","Unspecified amounts excluded."),13,color=s.muted)
                    SheetRule()
                    CatalogRow(s("Buka agenda 30 hari","Open 30-day agenda"),
                        modifier=Modifier.testTag("bill-calendar"),glyph=LajurGlyph.Calendar,open={section.value=null;agenda=true})
                }
            }
            val expenses=remember(active){active.filter{it.direction==Kind.Expense}}
            Create()
            SearchEntry(query,s("Cari jadwal","Search schedules"),"bill-search"){query=it.take(100)}
            var from by rememberReading("BillPanel.from"){mutableStateOf("")}
            var through by rememberReading("BillPanel.through"){mutableStateOf("")}
            var sort by rememberReading("BillPanel.sort"){mutableStateOf(ScheduleSort.Due)}
            val start=bookDay(reportDate(from))
            val last=bookDay(reportDate(through))
            val valid=(from.isEmpty() || start!=null) && (through.isEmpty() || last!=null) &&
                (start==null || last==null || start<=last)
            val restricted=from.isNotBlank() || through.isNotBlank()
            val window=section.value=="bill-window"
            Card{
                @Composable fun Filter(modifier:Modifier){
                    DetailChoice(s("Saring","Filter"),listOfNotNull(
                        if(activeOnly)s("Aktif","Active")else s("Semua","All"),
                        type?.let{s.billType(it)}).joinToString(" · "),
                        modifier.testTag("bill-type-filter"),expanded=typesOpen,stacked=true){section.value=if(typesOpen)null else "type"}
                }
                @Composable fun Sort(modifier:Modifier){
                    DetailChoice(s("Urutkan","Sort"),s(sort.idText,sort.enText),
                        modifier.testTag("bill-window"),expanded=window,stacked=true){section.value=if(window)null else "bill-window"}
                }
                if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f || type!=null){
                    Filter(Modifier.fillMaxWidth())
                    Sort(Modifier.fillMaxWidth())
                }else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                    Filter(Modifier.weight(1f).fillMaxHeight())
                    Sort(Modifier.weight(1f).fillMaxHeight())
                }
                if(restricted)Label(s("Tanggal jatuh tempo ","Due dates ")+from.ifEmpty{"…"}+" – "+through.ifEmpty{"…"},13,true)
            }
            MotionVisibility(typesOpen,follow=true){Card{
                ChoiceCheck(s("Hanya jadwal aktif","Active schedules only"),activeOnly,Modifier.fillMaxWidth().testTag("bill-active-filter")){activeOnly=!activeOnly}
                Label(s("Jenis jadwal","Schedule type"),13,true,s.muted)
                val types=listOf(null)+BillType.entries
                ChoiceSegments(types.map{it?.let{s.billType(it)}?:s("Semua","All")},types.indexOf(type),
                    tag={"bill-filter-"+(types[it]?.name?:"all")},vertical=true){type=types[it]}
                Action(s("Lihat daftar","Show list"),Modifier.fillMaxWidth().testTag("bill-filter-done")){section.value=null}
            }}
            MotionVisibility(window,follow=true){Card{
                Label(s("Urutkan berdasarkan","Sort by"),13,true,s.muted)
                ChoiceSegments(listOf(s("Tempo","Due"),s("Nominal","Amount"),s("Nama","Name")),sort.ordinal,
                    spoken=ScheduleSort.entries.map{s(it.idText,it.enText)},tag={"bill-sort-"+ScheduleSort.entries[it].name}){
                    sort=ScheduleSort.entries[it]
                }
                Label(s("Jatuh tempo mulai","Due from"),14,true)
                Field(from,s("HH/BB/TTTT","YYYY-MM-DD"),"bill-from"){from=it.trim().take(10)}
                Label(s("Sampai dengan","Through"),14,true)
                Field(through,s("HH/BB/TTTT","YYYY-MM-DD"),"bill-through"){through=it.trim().take(10)}
                Action(s("30 hari ke depan","Next 30 days"),Modifier.fillMaxWidth().testTag("bill-next-30")){
                    fun date(d:LocalDate)=if(s.english)d.toString() else d.toString().split('-').reversed().joinToString("/")
                    from=date(ledger.asOf)
                    through=date(ledger.asOf.plusDays(29))
                }
                Action(s("Semua tanggal","Any date"),Modifier.fillMaxWidth().testTag("bill-any")){from="";through=""}
                if(valid)Action(s("Lihat daftar","Show list"),Modifier.fillMaxWidth().testTag("bill-window-done")){section.value=null}
            }}
            if(!valid)Label(s("Periksa tanggal jatuh tempo.","Check the due date range."),14,color=s.red)
            val rows=if(!valid)emptyList()else ledger.bills.filter{(!activeOnly||it.active && !it.completed)&&(type==null||it.type==type)&&it.name.contains(query.trim(),true)}
                .visibleSchedules(start,last,sort)
            if(restricted && valid){
                val known=rows.filter{it.active && !it.completed && it.expectedAmount!=null}
                val net=known.sumOf{if(it.direction==Kind.Income)it.amount.toBigInteger() else -it.amount.toBigInteger()}
                Label(s("Bersih jatuh tempo aktif ","Active next payments ")+s.grossMoney(net),14,true,modifier=Modifier.testTag("bill-visible-total"))
                if(rows.any{it.active && !it.completed && it.expectedAmount==null})
                    Label(s("Nominal kosong tidak dihitung.","Unspecified amounts excluded."),13,color=s.muted)
            }
            if(rows.isNotEmpty()){
                Label(s("Daftar jadwal · ","Schedules · ")+rows.size,13,true,s.muted)
                CatalogGroup{
                    rows.forEachIndexed{i,row->
                        if(i>0)SheetRule()
                        val late=row.active && !row.completed && row.due?.isBefore(ledger.asOf)==true
                        val status=when{
                            row.stopped->s("Dihentikan","Stopped")
                            row.completed->s("Selesai","Completed")
                            !row.active->s("Dijeda","Paused")
                            row.due==null->s("Tanpa tanggal","No date")
                            late->s("Lewat tempo · ","Overdue · ")+s.fullDate(row.due)
                            row.originalDue!=null->s("Ditunda · ","Postponed · ")+s.fullDate(row.due)
                            else->s.fullDate(row.due)
                        }
                        CatalogRow(row.name,status+" · "+s.frequency(row.frequency),
                            row.expectedAmount?.let{if(row.direction==Kind.Expense)-it else it},pigment(row.color),
                            glyph=if(row.direction==Kind.Expense)LajurGlyph.Repeat else LajurGlyph.Calendar,
                            captionColor=if(late)s.red else s.muted,modifier=Modifier.testTag("bill-row-"+row.id),
                            open={model.update{copy(panel=Panel.BillDetail,selectedBillId=row.id,billIssue=null)}})
                    }
                }
            }else if(valid)Card{
                Label(s("Tidak ada jadwal yang cocok","No matching schedules"),14,true)
                Action(s("Tampilkan semua","Show all"),Modifier.fillMaxWidth().testTag("bill-reset")){
                    query="";activeOnly=false;type=null;from="";through="";section.value=null
                }
            }
            if(!restricted && query.isBlank() && type==null && active.isNotEmpty()){
                InsightFold("bill-estimate",s("Perkiraan semua jadwal aktif","Estimates for all active schedules"),group=section){
                    Card {
                        if(expenses.isNotEmpty() && expenses.all{it.expectedAmount==null}){
                            Label(s("Nominal belum diisi","Amounts not set"),15,true)
                        } else {
                            ValuePair(s.money(ledger.bills.monthly())){Label(s("Rata-rata per bulan","Monthly average"),13)}
                            ValuePair(s.money(ledger.bills.yearly())){Label(s("Per tahun","Per year"),13)}
                        }
                        if(expenses.any{it.expectedAmount==null})Label(s("Tagihan tanpa nominal belum dihitung.",
                            "Bills without an amount are excluded."),12,color=s.muted)
                        if(ledger.bills.monthly(Kind.Income)>0)ValuePair(s.money(ledger.bills.monthly(Kind.Income))){
                            Label(s("Pemasukan bulanan","Monthly income"),13)
                        }
                    }
                }
            }
            if(!restricted && query.isBlank() && type==null)ScheduleReview(ledger,model)
        }
        Panel.BillDetail->{
            if(b==null)return
            val income=b.direction==Kind.Income
            val payer=ledger.accounts.firstOrNull{it.id==b.accountId}
            val live=b.active && !b.completed
            val status=when{
                b.stopped->s("Dihentikan","Stopped")
                b.completed->s("Selesai","Completed")
                !b.active->s("Dijeda","Paused")
                b.due==null->s("Tanggal belum diatur","Date not set")
                b.due<ledger.asOf->s("Lewat tempo","Overdue")
                b.originalDue!=null->s("Ditunda ke","Postponed to")
                b.due==ledger.asOf->s("Hari ini","Today")
                else->s("Berikutnya","Up next")
            }
            Card{
                PanelHeading(LajurGlyph.Repeat,b.name,(if(income)s("Pemasukan","Income")else s.billType(b.type))+" · "+s.frequency(b.frequency))
                if(b.expectedAmount==null)Label(s("Nominal belum ditentukan","Amount not set"),18,true)
                else FittedRollingMoney(b.amount,30,if(income)s.green else s.text)
                if(b.due!=null && !b.stopped)ValuePair(s.fullDate(b.due)){Label(status,14,true,if(live && b.due<ledger.asOf)s.red else s.muted)}
                else Label(status,14,true,s.muted)
                if(!b.stopped && b.originalDue!=null)ValuePair(s.fullDate(b.originalDue)){Label(s("Tanggal semula","Originally due"),13,color=s.muted)}
                ValuePair(payer?.name ?: s("Belum dipilih","Not selected")){
                    Label(if(income)s("Masuk ke","Into")else s("Dari rekening","From account"),13,color=s.muted)
                }
                b.maxOccurrences?.let{
                    ValuePair((it-b.historicalPaid-b.periods.size).coerceAtLeast(0).toString()+" / "+it){
                        Label(s("Sisa periode","Periods left"),13,color=s.muted)
                    }
                }
            }
            var page by rememberReading("BillPanel.page",b.id){mutableIntStateOf(0)}
            ChoiceSegments(listOf(s("Jadwal","Schedule"),s("Riwayat","History"),s("Kelola","Manage")),page,
                tag={"bill-tab-"+it},role=androidx.compose.ui.semantics.Role.Tab){page=it}
            when(page){
                0->{
                    if(live && b.due!=null){
                        Label(s("Hanya periode ini","This period only")+" · "+s.fullDate(b.due),15,true)
                        val matches=remember(ledger,b){ledger.billMatches(b)}
                        if(matches.isNotEmpty())Label(s("Ada transaksi serupa. Periksa sebelum mencatat lagi.",
                            "Similar entries found. Check before recording again."),13,true,s.blue)
                        else Label(s("Catat setelah uang berpindah. Tidak ada transfer otomatis.","Record after funds move. No automatic transfers."),13,color=s.muted)
                        BillSettlement(ledger,b,model,session.saving,matches)
                        Action(if(income)s("Catat penerimaan","Record income")else s("Catat pembayaran","Record payment"),
                            Modifier.fillMaxWidth().testTag("bill-pay"),true){navigate(Panel.BillPay)}
                        PostponePeriod(ledger,b,model,session.saving)
                        BareAction(s("Lewati periode ini","Skip this period"),Modifier.fillMaxWidth().testTag("bill-skip")){navigate(Panel.BillSkip)}
                    }else if(!b.stopped && !b.completed){
                        Label(if(!b.active)s("Jadwal dijeda. Buka Kelola untuk mengaktifkan kembali.","Paused. Resume under Manage.")
                            else s("Atur jatuh tempo di Kelola agar masuk agenda.","Set a due date under Manage to see it in the agenda."),14)
                    }
                    if(!b.stopped)ReopenPeriod(ledger,b,model,session.saving)
                    if(b.active && !b.completed && b.due!=null)InsightFold("bill-future",s("Tanggal berikutnya","Upcoming dates")){
                        Card{
                            Label(s("Termasuk periode yang sedang berjalan. Tidak ada pembayaran otomatis.",
                                "Includes the current period. Nothing is paid automatically."),12,color=s.muted)
                            b.upcomingDates(6).forEachIndexed{i,date->
                                ValuePair(s.fullDate(date),Modifier.testTag("bill-date-"+i)){Label(s("Periode ","Period ")+(i+1),13)}
                            }
                        }
                    }
                    RevealItem(2){CatalogGroup{

                        CatalogRow(s("Kategori","Category"),ledger.categories.firstOrNull{it.id==b.categoryId}?.name?:s("Tidak ditentukan","Not set"),glyph=LajurGlyph.Tag)
                        SheetRule();CatalogRow(s("Mulai","Start"),s.fullDate(b.start),glyph=LajurGlyph.Calendar)
                        SheetRule();CatalogRow(s("Berakhir","End"),s.fullDate(b.end),glyph=LajurGlyph.Clock)
                        if(b.notes.isNotBlank()){SheetRule();CatalogRow(s("Catatan","Notes"),b.notes)}
                        b.maxOccurrences?.let{SheetRule();CatalogRow(s("Jumlah periode","Periods"),it.toString())}
                    }}
                }
                1->{
                    val records=remember(ledger,b){ledger.paymentTimeline(b)}
                    val paid=records.filter{it.period.status==BillPeriodStatus.Paid}
                    val amounts=paid.mapNotNull{it.entry?.signed?.toBigInteger()?.abs()}
                    val overdue=records.count{(it.offset?:0)>0}
                    var late by rememberReading("BillPanel.late",b.id,overdue){mutableStateOf(false)}
                    Card{
                        ValuePair((paid.size+b.historicalPaid).toString()){Label(s("Periode lunas","Paid periods"),14,true)}
                        ValuePair(s.grossMoney(amounts.sumOf{it})){Label(s("Total transaksi tertaut","Linked total"),14,true)}
                        if(amounts.size<paid.size+b.historicalPaid)Label(s("Periode tanpa transaksi tidak masuk total.","Unlinked periods excluded."),13,color=s.muted)
                        if(records.isEmpty() && b.historicalPaid==0)Label(s("Riwayat muncul setelah periode dicatat atau dilewati.","Record or skip a period to see it here."),13,color=s.muted)
                        if(overdue>0)ChoiceCheck(s("Hanya yang terlambat","Late only")+" · "+overdue,late,
                            Modifier.fillMaxWidth().testTag("bill-timing")){late=!late}
                    }
                    if(records.isNotEmpty())CatalogGroup{
                        for(item in records){
                            val days=item.offset
                            if(late && (days==null || days<=0L))continue
                            val note=when{
                                item.period.status==BillPeriodStatus.Skipped->s("Dilewati","Skipped")
                                item.period.transactionId==null->s("Ditandai saja","Marked only")
                                days==null->s("Transaksi tidak tersedia","Entry unavailable")
                                days==0L->s("Tepat waktu","On time")
                                days<0L->(-days).toString()+s(" hari lebih awal"," days early")
                                else->days.toString()+s(" hari terlambat"," days late")
                            }
                            val entry=item.entry
                            val source=if(entry==null)note else
                                (if(item.period.generated==null)s("Dicocokkan","Matched")else s("Dicatat","Recorded"))+
                                    " · "+s.fullDate(entry.date)+" · "+entry.account.name+" · "+note
                            val delta=entry?.let{e->item.period.expected?.let{e.signed.toBigInteger().abs()-it.toBigInteger()}}
                            val detail=if(delta==null || delta.signum()==0)source else source+" · "+
                                (if(delta.signum()>0)s("lebih ","over by ")else s("kurang ","under by "))+s.grossMoney(delta.abs())
                            CatalogRow(s.fullDate(item.period.due),detail+(item.period.originalDue?.let{s(" · semula "," · originally ")+s.fullDate(it)}?:""),entry?.signed,
                                modifier=if(entry!=null)Modifier.testTag("bill-paid-"+entry.id)else Modifier,
                                open=entry?.let{e->{model.update{if(panel!=Panel.BillDetail || selectedBillId!=b.id || this.ledger!==session.ledger)this else
                                    copy(panel=Panel.Receipt,receipt=e,receiptOrigin=Panel.BillDetail)}}})
                        }
                    }
                    PaymentHistoryActions(ledger,b,model,session.saving)
                }
                else->{
                    var stopping by remember(b){mutableStateOf(false)}
                    if(stopping)StopSchedule(ledger,b,model,session.saving){stopping=false}
                    else{
                        Label(s("Seluruh jadwal","Entire schedule"),15,true)
                        if(!b.completed && !b.stopped){
                            Label(s("Perubahan berlaku mulai periode terbuka. Transaksi lama dan saldo tetap.",
                                "Changes start with the open period. Past entries and balances stay unchanged."),14,color=s.muted)
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                                Action(s("Ubah jadwal","Edit schedule"),Modifier.weight(1f).fillMaxHeight().testTag("bill-edit")){navigate(Panel.BillEdit)}
                                Action(if(b.active)s("Jeda","Pause")else s("Aktifkan","Resume"),Modifier.weight(1f).fillMaxHeight().testTag("bill-toggle"),enabled=!session.saving){
                                    model.applyBill(BillChange.Toggle(b.id),ledger)
                                }
                            }
                            Action(s("Hentikan jadwal","Stop schedule"),Modifier.fillMaxWidth().testTag("bill-stop"),enabled=!session.saving){stopping=true}
                        }
                        RevealItem(4){IntentAction(s("Hapus jadwal","Delete schedule"),Modifier.fillMaxWidth().testTag("bill-delete"),ActionIntent.Destructive,!session.saving){
                            navigate(Panel.BillDelete)
                        }}
                    }
                }
            }
            Error()
        }
        Panel.BillCreate,Panel.BillEdit->{
            val creating=session.panel==Panel.BillCreate
            if(!creating&&b==null)return
            val id=remember{b?.id?:UUID.randomUUID().toString()}
            var name by rememberReading("schedule.name",b){mutableStateOf(b?.name.orEmpty())}
            var amount by rememberReading("schedule.amount",b){mutableStateOf(b?.expectedAmount?.toString().orEmpty())}
            var type by rememberReading("schedule.type",b){mutableStateOf(b?.type?:BillType.Bill)}
            var kind by rememberReading("schedule.kind",b){mutableStateOf(b?.direction?:Kind.Expense)}
            var frequency by rememberReading("schedule.frequency",b){mutableStateOf(b?.frequency?:BillFrequency.Monthly)}
            var start by rememberReading("schedule.start",b){mutableStateOf<LocalDate?>(b?.start?:ledger.asOf)}
            var end by rememberReading("schedule.end",b){mutableStateOf(b?.end)}
            var due by rememberReading("schedule.due",b){mutableStateOf(b?.due)}
            var account by rememberReading("schedule.account",b){mutableStateOf(b?.accountId)}
            var category by rememberReading("schedule.category",b){mutableStateOf(b?.categoryId)}
            var notes by rememberReading("schedule.notes",b){mutableStateOf(b?.notes.orEmpty())}
            var color by rememberReading("schedule.color",b){mutableStateOf(b?.color?:"#467fe0")}
            var occurrences by rememberReading("schedule.occurrences",b){mutableStateOf(b?.maxOccurrences?.toString().orEmpty())}
            TrackPageChoices(name,amount,type,kind,frequency,start,end,due,account,category,notes,color,occurrences)
            val picker=rememberFormPicker()
            var open by picker
            fun expand(value:String){open=if(open==value)null else value}
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    if(!creating)Label(s("Berlaku untuk periode ini dan seterusnya. Riwayat tetap.",
                        "Applies to this and future periods. History stays unchanged."),13,color=s.muted)
                    Label(s("1. Apa yang berulang?","1. What repeats?"),16,true)
                    Field(name,s("Nama jadwal","Schedule name"),"bill-name"){name=it.take(100)}
                    ChoiceSegments(listOf(s("Pengeluaran","Expense"),s("Pemasukan","Income")),
                        if(kind==Kind.Expense)0 else 1,tag={"bill-direction-$it"}){
                        kind=if(it==0)Kind.Expense else Kind.Income
                    }
                    Label(s("Nominal yang diperkirakan","Expected amount"),12,true,s.muted)
                    Field(amount,s("Opsional","Optional"),"bill-amount",true,24){amount=it}
                }}
                Label(s("2. Kapan berulang?","2. When does it repeat?"),16,true)
                RevealItem(1){CatalogGroup{
                    CatalogRow(s("Jenis","Type"),s.billType(type),modifier=Modifier.testTag("bill-type"),mode=RowMode.Disclosure(open=="type"),open={expand("type")})
                    MotionVisibility(open=="type",follow=true){CatalogGroup(picker=true, radioGroup=true){BillType.entries.forEachIndexed{index,t->if(index>0)SheetRule();CatalogRow(s.billType(t),mode=RowMode.Radio(type==t),modifier=Modifier.testTag("bill-type-"+t.name),open={type=t;open=null})}}}
                    SheetRule()
                    CatalogRow(s("Frekuensi","Frequency"),s.frequency(frequency),modifier=Modifier.testTag("bill-frequency"),mode=RowMode.Disclosure(open=="frequency"),open={expand("frequency")})
                    MotionVisibility(open=="frequency",follow=true){CatalogGroup(picker=true, radioGroup=true){BillFrequency.entries.sortedBy{it!=BillFrequency.Daily}.forEachIndexed{index,f->if(index>0)SheetRule();CatalogRow(s.frequency(f),mode=RowMode.Radio(frequency==f),modifier=Modifier.testTag("bill-frequency-"+f.name),open={frequency=f;open=null})}}}
                }}
                Label(s("Tanpa tanggal jatuh tempo, jadwal tidak muncul di agenda.","Schedules without a due date stay off the agenda."),13,color=s.muted)
                RevealItem(2){PlanningDate(start,null,"bill-start",s("Tanggal mulai","Start date"),ledger.asOf,picker,required=true){start=it?:ledger.asOf}}
                RevealItem(3){PlanningDate(due,start,"bill-due",s("Jatuh tempo berikutnya","Next due date"),ledger.asOf,picker){due=it}}
                RevealItem(4){PlanningDate(end,start,"bill-end",s("Tanggal akhir","End date"),ledger.asOf,picker){end=it}}
                if(type==BillType.Installment)RevealItem(5){Card{Label(s("Jumlah periode","Number of periods"),12,true,s.muted)
                    Field(occurrences,s("Opsional","Optional"),"bill-occurrences",keyboardType=androidx.compose.ui.text.input.KeyboardType.Number){occurrences=it.filter(Char::isDigit).take(4)}}}
                Label(s("3. Rincian tambahan","3. Optional details"),16,true)
                RevealItem(6){CatalogGroup{
                    CatalogRow(s("Rekening","Account"),ledger.accounts.firstOrNull{it.id==account}?.name?:s("Tidak ditentukan","Not set"),
                        modifier=Modifier.testTag("bill-account"),mode=RowMode.Disclosure(open=="account"),open={expand("account")})
                    MotionVisibility(open=="account",follow=true){CatalogGroup(picker=true, radioGroup=true){
                        CatalogRow(s("Tidak ditentukan","Not set"),mode=RowMode.Radio(account==null),open={account=null;open=null})
                        ledger.activeManual().forEach{a->SheetRule();CatalogRow(a.name,s.money(ledger.balances.getValue(a)),mode=RowMode.Radio(account==a.id),account=a,modifier=Modifier.testTag("bill-account-"+a.id),open={account=a.id;open=null})}
                    }}
                    SheetRule()
                    CatalogRow(s("Kategori","Category"),ledger.categories.firstOrNull{it.id==category}?.name?:s("Tidak ditentukan","Not set"),
                        modifier=Modifier.testTag("bill-category"),mode=RowMode.Disclosure(open=="category"),open={expand("category")})
                    MotionVisibility(open=="category",follow=true){CatalogGroup(picker=true, radioGroup=true){
                        CatalogRow(s("Tidak ditentukan","Not set"),mode=RowMode.Radio(category==null),open={category=null;open=null})
                        ledger.orderedCategories().filter{!it.protected}.forEach{c->SheetRule();CatalogRow(ledger.categoryPath(c.id),
                            mode=RowMode.Radio(category==c.id),modifier=Modifier.testTag("bill-category-"+c.id),open={category=c.id;open=null})}
                    }}
                }}
                RevealItem(7){Card{
                    Label(s("Warna penanda","Marker color"),13,true,s.muted)
                    Palette(color,!session.saving){color=it}
                    Label(s("Catatan","Notes"),12,true,s.muted);Field(notes,s("Opsional","Optional"),"bill-notes"){notes=it.take(1000)}}}
                Error()
            },footer={
                val parsed=parseLabAmount(amount)
                val count=occurrences.toIntOrNull()
                val safe = creating || b == null || b.canSchedule(due, count.takeIf { type == BillType.Installment })
                val datesValid = start?.let { first ->
                    (end==null || end!!>=first) && (due==null || due!!>=first && (end==null || due!!<=end!!))
                } == true
                if(!datesValid) Label(s("Periksa urutan tanggal mulai, jatuh tempo dan akhir.",
                    "Check the start, due and end dates."),13,color=s.red,modifier=Modifier.testTag("bill-date-order"))
                else if(type==BillType.Installment && due==null) Label(s("Pilih jatuh tempo cicilan.","Choose an installment due date."),13,color=s.red)
                else if (!safe) Label(s("Pilih tanggal setelah periode terakhir dan periksa jumlah cicilan.",
                    "Choose a date after the last period and check the installment count."), 13, color = s.red,
                    modifier = Modifier.testTag("bill-period-error"))
                if(datesValid && safe && due!=null) ValuePair(s.fullDate(due),Modifier.fillMaxWidth().padding(bottom=5.dp)){
                    Label(s.frequency(frequency),13,true)
                }
                Action(s("Simpan jadwal","Save schedule"),Modifier.fillMaxWidth().testTag("bill-save"),true,
                    datesValid&&safe&&!session.saving&&name.isNotBlank()&&(amount.isBlank()||parsed!=null)&&start!=null&&
                        (type!=BillType.Installment||due!=null&&(occurrences.isBlank()||count!=null&&count>0))){
                    model.applyBill(BillChange.Save(id,name,parsed,type,frequency,kind,requireNotNull(start),end,due,account,category,
                        notes,color,count.takeIf{type==BillType.Installment},creating),ledger)
                }
            })
        }
        Panel.BillPay->{
            if(b==null||b.due==null)return
            var record by remember{mutableStateOf(false)}
            val account = ledger.activeManual().firstOrNull { it.id == b.accountId }
            val possible=remember(ledger,b){ledger.billMatches(b)}
            var verified by remember(ledger,b){mutableStateOf(false)}
            val canRecord = account != null && b.expectedAmount != null
            val key=remember(b.id, b.due){UUID.randomUUID().toString()}
            FormWithPinnedAction(body = {
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Calendar,b.name,s("Jatuh tempo ", "Due ") + s.fullDate(b.due))
                    Hairline()
                    if(account!=null)ValuePair(account.name){Label(s("Rekening","Account"),13,color=s.muted)}
                    else Label(s("Pilih rekening aktif di Kelola untuk mencatat transaksi.","Choose an active account under Manage to record an entry."),13,color=s.muted)
                    if(b.expectedAmount==null) Label(s("Nominal belum ditentukan","Amount not set"),16,true) else FittedRollingMoney(b.amount,26)}}
                RevealItem(1){CatalogGroup{
                    BillPayChoice(s("Ubah status saja","Mark only"),s("Tidak membuat transaksi atau mengubah saldo.","No record or balance change."),
                        !record,true,"bill-pay-mark"){record=false;verified=false}
                    SheetRule()
                    BillPayChoice(s("Catat transaksi","Record transaction"),if(canRecord)
                        (if(b.direction==Kind.Income)s("Tambah saldo ","Increase balance of ")else s("Kurangi saldo ","Decrease balance of "))+account?.name.orEmpty()else s("Atur rekening dan nominal terlebih dahulu.","Set account and amount first."),
                        record,canRecord,"bill-pay-record"){record=true}
                }}
                if(possible.isNotEmpty())Card{
                    Label(s("Sudah ada transaksi serupa","Similar entries found"),14,true)
                    val row=possible.first()
                    Label(row.note.ifBlank{row.category.name}+" · "+s.fullDate(row.date)+" · "+s.money(row.signed),14)
                    Label(s("Kembali ke Jadwal dan pilih Cocokkan untuk menautkan catatan lama.",
                        "Return to Schedule and choose Match to link an existing entry."),13,color=s.muted)
                    if(record)ChoiceCheck(s("Ini transaksi berbeda","This is a separate transaction"),verified,
                        Modifier.fillMaxWidth().testTag("bill-not-duplicate")){verified=!verified}
                }
                RevealItem(2) {
                    if (record && account != null) Card {
                        val delta = if (b.direction == Kind.Income) b.amount else -b.amount
                        val after = ledger.balances.getValue(account).toBigInteger() + delta.toBigInteger()
                        Label(s("Tanggal transaksi", "Posting date"), 13, color=s.muted)
                        Label(s.fullDate(ledger.asOf), 15, true, modifier=Modifier.testTag("bill-posting-date"))
                        Hairline()
                        Label(s("Saldo setelah dicatat", "Balance after posting"), 13, color=s.muted)
                        Label(s.grossMoney(after), 19, true, modifier=Modifier.testTag("bill-next-balance"))
                    } else Label(s("Sudah mencatat pembayarannya? Pilih Ubah status saja agar saldo tidak berubah dua kali.",
                        "Already recorded this payment? Choose Mark only to avoid counting it twice."),13,color=s.muted,
                        modifier=Modifier.padding(horizontal=6.dp, vertical=4.dp))
                }
            }, footer = {
                Error()
                Action(if(record)s("Simpan transaksi","Save transaction")else if(b.direction==Kind.Income)s("Tandai diterima","Mark received")else s("Tandai lunas","Mark paid"),Modifier.fillMaxWidth().testTag("bill-pay-confirm"),true,
                    !session.saving && (!record || canRecord && (possible.isEmpty() || verified))){
                    model.applyBill(BillChange.Pay(b.id,b.due,record,key,verified),ledger)
                }
            })
        }
        Panel.BillSkip,Panel.BillDelete->{
            if(b==null)return
            val skip=session.panel==Panel.BillSkip
            Error()
            Confirmation(if(skip)s("Lewati periode?","Skip period?")else s("Hapus jadwal?","Delete schedule?"),
                if(skip)s("Satu periode terpakai tanpa transaksi. Saldo tetap.","Uses one period without posting. Balances stay unchanged.")else s("Jadwal dan riwayat periodenya dihapus permanen. Transaksi di jurnal tetap ada.","Permanently delete the schedule and its period history. Journal entries remain."),
                s("Batal","Cancel"),if(skip)s("Lewati","Skip")else s("Hapus jadwal","Delete schedule"),"bill-confirm",!session.saving,false,{model.update{back()}},intent=if(skip)ActionIntent.Primary else ActionIntent.Destructive,
                subject=if(skip) b.name+" · "+s.fullDate(b.due)+"\n"+
                    (b.upcomingDates(2).getOrNull(1)?.let{s("Berikutnya · ","Next · ")+s.fullDate(it)}
                        ?:s("Tidak ada periode berikutnya","No further periods"))
                    else b.name+" · "+s.frequency(b.frequency),symbol=if(skip)LajurGlyph.Calendar else null){
                if(skip)b.due?.let{model.applyBill(BillChange.Skip(b.id,it),ledger)}else model.applyBill(BillChange.Delete(b.id),ledger)
            }
        }
        else->Unit
    }
}

@Composable private fun BillPayChoice(title:String,subtitle:String,selected:Boolean,enabled:Boolean,tag:String,select:()->Unit){
    val s=style
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp).testTag(tag)
        .choiceFill(s.blue.copy(if(selected).14f else 0f))
        .motionSelect(selected,enabled,onClick=select).padding(horizontal=16.dp,vertical=16.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.content)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
            Label(title,14,true,if(enabled)s.text else s.muted)
            Label(subtitle,12,color=s.muted)
        }
        SelectionGlyph(selected,Modifier.size(30.dp))
    }
}

@Composable private fun PostponePeriod(book:Ledger,b:Bill,model:LabModel,busy:Boolean){
    val s=style
    val due=b.due?:return
    val first=maxOf(book.asOf,(b.originalDue ?: due).plusDays(1))
    val through=remember(b){b.postponeThrough()}?:return
    if(first>through && b.originalDue==null)return
    key(b){
        InsightFold("bill-postpone",s("Tunda satu kali","Postpone once")){
            var date by rememberReading("bill.postpone.date",b){mutableStateOf(maxOf(first,due))}
            val next=b.upcomingDates(2).getOrNull(1)
            Label(next?.let{s("Periode berikutnya tetap ","Next period stays on ")+s.fullDate(it)}
                ?:s("Ini periode terakhir.","This is the final period."),14,true)
            Label(s("Tanggal saja yang berubah. Saldo dan jumlah periode tetap.",
                "Only the date changes. Balances and period count stay the same."),13,color=s.muted)
            if(first<=through){
                PlanningDate(date,first,"postpone-date",s("Jatuh tempo baru","New due date"),first,
                    latest=through.takeUnless{it==LocalDate.MAX},required=true){if(it!=null)date=it}
                Action(s("Tunda ke ","Move to ")+s.fullDate(date),Modifier.fillMaxWidth().testTag("postpone-save"),true,
                    !busy && date!=due && date in first..through){
                    model.applyBill(BillChange.Postpone(b.id,due,date),book)
                }
            }
            b.originalDue?.let{original->
                BareAction(s("Kembalikan ke ","Restore ")+s.fullDate(original),Modifier.fillMaxWidth().testTag("postpone-restore")){
                    model.applyBill(BillChange.Postpone(b.id,due,original),book)
                }
            }
        }
    }
}

@Composable private fun StopSchedule(book:Ledger,b:Bill,model:LabModel,busy:Boolean,cancel:()->Unit){
    val s=style
    androidx.activity.compose.BackHandler{if(!busy)cancel()}
    Card{
        Label(b.name,16,true)
        Label(s("Semua periode mendatang dibatalkan. Riwayat dan transaksi tetap ada. Pilih Jeda jika ingin melanjutkan nanti.",
            "Cancels all future periods. History and entries remain. Use Pause to resume later."),14)
        Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("bill-stop-cancel"),enabled=!busy){cancel()}
        IntentAction(s("Hentikan permanen","Stop permanently"),Modifier.fillMaxWidth().testTag("bill-stop-confirm"),
            ActionIntent.Destructive,!busy){model.applyBill(BillChange.Stop(b.id),book)}
    }
}
