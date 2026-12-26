package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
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
            val section=rememberFormPicker()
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
                ChoiceSegments(listOf(s("Daftar jadwal","Schedules"),s("Agenda 30 hari","30-day agenda")),
                    if(agenda)1 else 0,tag={if(it==0)"bill-list" else "bill-calendar"}){
                    section.value=null
                    agenda=it==1
                }
                if(agenda){
                    androidx.activity.compose.BackHandler{agenda=false}
                    UpcomingBills(ledger,model)
                    return
                }
            }
            val expenses=remember(active){active.filter{it.direction==Kind.Expense}}
            val soonest=remember(expenses){expenses.filter{it.due!=null}.minByOrNull{requireNotNull(it.due)}}
            RevealItem(0){Card{
                if(soonest?.due!=null) {
                    val late=soonest.due.isBefore(ledger.asOf)
                    Label((if(late)s("Terlambat","Overdue") else s("Jatuh tempo terdekat","Next due"))+
                        " · "+s.fullDate(soonest.due),13,true,if(late)s.red else s.muted)
                    ValuePair(soonest.expectedAmount?.let{s.money(it)}?:s("Belum diisi","Not set"),
                        Modifier.fillMaxWidth().testTag("bill-earliest"),size=17) {
                        Label(soonest.name,16,true)
                    }
                }
                Create()
            }}
            RevealItem(1){SearchEntry(query,s("Cari jadwal","Search schedules"),"bill-search"){query=it.take(100)}}
            RevealItem(2){
                @Composable fun Active(m:Modifier) {
                    ChoiceCheck(s("Hanya aktif","Active only"),activeOnly,m.testTag("bill-active-filter")){activeOnly=!activeOnly}
                }
                @Composable fun Type(m:Modifier) {
                    CatalogRow(type?.let{s.billType(it)}?:s("Semua jenis","All types"),
                        modifier=m.testTag("bill-type-filter").controlFace(s.field,LajurSpacing.fieldRadius),
                        expanded=typesOpen,open={section.value=if(typesOpen)null else "type"})
                }
                BoxWithConstraints(Modifier.fillMaxWidth()) {
                    if(maxWidth<320.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f) {
                        Column(verticalArrangement=Arrangement.spacedBy(6.dp)) {
                            Active(Modifier.fillMaxWidth())
                            Type(Modifier.fillMaxWidth())
                        }
                    } else Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Active(Modifier.weight(1f).fillMaxHeight())
                        Type(Modifier.weight(1f).fillMaxHeight())
                    }
                }
            }
            MotionVisibility(typesOpen,follow=true){CatalogGroup(picker=true){
                CatalogRow(s("Semua jenis","All types"),selected=type==null,open={type=null;section.value=null})
                BillType.entries.forEach{t->SheetRule();CatalogRow(s.billType(t),selected=type==t,open={type=t;section.value=null})}
            }}
            var from by rememberReading("BillPanel.from"){mutableStateOf("")}
            var through by rememberReading("BillPanel.through"){mutableStateOf("")}
            var sort by rememberReading("BillPanel.sort"){mutableStateOf(ScheduleSort.Due)}
            val start=bookDay(reportDate(from))
            val last=bookDay(reportDate(through))
            val valid=(from.isEmpty() || start!=null) && (through.isEmpty() || last!=null) &&
                (start==null || last==null || start<=last)
            val restricted=from.isNotBlank() || through.isNotBlank()
            InsightFold("bill-window",s("Urutan dan tanggal · ","Sort and dates · ")+s(sort.idText,sort.enText),group=section){
                CatalogGroup(picker=true){for(item in ScheduleSort.entries)CatalogRow(s(item.idText,item.enText),selected=item==sort,
                    modifier=Modifier.testTag("bill-sort-"+item.name),open={sort=item})}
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
            }
            if(!valid)Label(s("Periksa tanggal jatuh tempo.","Check the due date range."),14,color=s.red)
            else if(restricted)Label(from.ifEmpty{"…"}+" – "+through.ifEmpty{"…"},14,true)
            val rows=if(!valid)emptyList()else ledger.bills.filter{(!activeOnly||it.active)&&(type==null||it.type==type)&&it.name.contains(query.trim(),true)}
                .visibleSchedules(start,last,sort)
            if(restricted && valid){
                val known=rows.filter{it.active && !it.completed && it.expectedAmount!=null}
                val net=known.sumOf{if(it.direction==Kind.Income)it.amount.toBigInteger() else -it.amount.toBigInteger()}
                Label(s("Bersih jatuh tempo aktif ","Active next payments ")+s.grossMoney(net),14,true,modifier=Modifier.testTag("bill-visible-total"))
                if(rows.any{it.active && !it.completed && it.expectedAmount==null})
                    Label(s("Nominal kosong tidak dihitung.","Unspecified amounts excluded."),13,color=s.muted)
            }
            if(rows.isNotEmpty()) Label(s("Daftar jadwal · ","Schedules · ")+rows.size,13,true,s.muted)
            rows.forEachIndexed{i,row->RevealItem(i+3){CatalogGroup{
                CatalogRow(row.name,s.billType(row.type)+" · "+s.frequency(row.frequency)+" · "+s.fullDate(row.due),
                    row.expectedAmount?.let{if(row.direction==Kind.Expense)-it else it},pigment(row.color),
                    glyph=if(row.direction==Kind.Expense)LajurGlyph.Repeat else LajurGlyph.Calendar,
                    captionColor=if(row.active && !row.completed && row.due?.isBefore(ledger.asOf)==true)s.red else s.muted,
                    modifier=Modifier.testTag("bill-row-"+row.id),open={model.update{copy(panel=Panel.BillDetail,selectedBillId=row.id,billIssue=null)}})
            }}}
            if(rows.isEmpty())RevealItem(3){Card{Label(s("Tidak ada jadwal","No schedules"),14,color=s.muted)}}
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
            RevealItem(0){Card{
                PanelHeading(LajurGlyph.Repeat,b.name,s.billType(b.type)+" · "+s.frequency(b.frequency))
                if(b.expectedAmount==null)Label(s("Nominal belum ditentukan","Amount not set"),18,true)
                else FittedRollingMoney(b.amount,30,if(b.direction==Kind.Income)s.green else s.text)
                ValuePair(s.fullDate(b.due)){
                    Label(if(b.completed)s("Selesai","Completed")else if(b.active)s("Jatuh tempo","Due")else s("Dijeda","Paused"),13,color=s.muted)
                }
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("bill-edit"),true){navigate(Panel.BillEdit)}
                    Action(if(b.active)s("Jeda","Pause")else s("Aktifkan","Activate"),Modifier.weight(1f).testTag("bill-toggle"),enabled=!b.completed&&!session.saving){
                        model.applyBill(BillChange.Toggle(b.id))
                    }
                }
            }}
            RevealItem(1){Card{
                PanelHeading(LajurGlyph.Calendar,s.fullDate(b.due),s("Periode pembayaran","Payment period"))
                if(b.active&&b.due!=null&&!b.completed)Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Action(s("Tandai lunas","Mark paid"),Modifier.weight(1f).testTag("bill-pay"),true){navigate(Panel.BillPay)}
                    Action(s("Lewati","Skip"),Modifier.weight(1f).testTag("bill-skip")){navigate(Panel.BillSkip)}
                }
            }}
            if(b.active && !b.completed && b.due!=null)InsightFold("bill-future",s("Lihat 6 jadwal berikutnya","Preview next 6 dates")){
                Card{
                    Label(s("Termasuk periode yang sedang berjalan. Tidak ada pembayaran otomatis.",
                        "Includes the current period. Nothing is paid automatically."),12,color=s.muted)
                    b.upcomingDates(6).forEachIndexed{i,date->
                        ValuePair(s.fullDate(date),Modifier.testTag("bill-date-"+i)){Label(s("Periode ","Period ")+(i+1),13)}
                    }
                }
            }
            RevealItem(2){CatalogGroup{
                val payer=ledger.accounts.firstOrNull{it.id==b.accountId}
                CatalogRow(s("Rekening","Account"),payer?.name?:s("Tidak ditentukan","Not set"),account=payer,glyph=LajurGlyph.Wallet)
                SheetRule();CatalogRow(s("Kategori","Category"),ledger.categories.firstOrNull{it.id==b.categoryId}?.name?:s("Tidak ditentukan","Not set"),glyph=LajurGlyph.Tag)
                SheetRule();CatalogRow(s("Mulai","Start"),s.fullDate(b.start),glyph=LajurGlyph.Calendar)
                SheetRule();CatalogRow(s("Berakhir","End"),s.fullDate(b.end),glyph=LajurGlyph.Clock)
                if(b.notes.isNotBlank()){SheetRule();CatalogRow(s("Catatan","Notes"),b.notes)}
                b.maxOccurrences?.let{SheetRule();CatalogRow(s("Jumlah periode","Periods"),it.toString())}
            }}
            if(b.periods.isNotEmpty())InsightFold("bill-timing",s("Ketepatan pembayaran","Payment timing")){
                val records=remember(ledger,b){ledger.paymentTimeline(b)}
                var late by rememberReading("BillPanel.late"){mutableStateOf(false)}
                val overdue=records.count{(it.offset?:0)>0}
                CatalogRow(s("Terlambat","Late")+" · "+overdue,selected=late,multiple=true,open={late=!late})
                for(item in records){
                    val days=item.offset
                    if(late && (days==null || days<=0L))continue
                    val note=when{
                        item.period.status==BillPeriodStatus.Skipped->s("Dilewati","Skipped")
                        days==null->s("Tanpa catatan tertaut","No linked record")
                        days==0L->s("Tepat waktu","On time")
                        days<0L->(-days).toString()+s(" hari lebih awal"," days early")
                        else->days.toString()+s(" hari terlambat"," days late")
                    }
                    CatalogRow(s.fullDate(item.period.due),note,item.entry?.signed)
                }
            }
            if(b.periods.isNotEmpty())InsightFold("bill-posted",s("Bandingkan pembayaran","Compare payments")){
                val paid=remember(ledger,b){ledger.paymentTimeline(b).filter{it.period.status==BillPeriodStatus.Paid}}
                val amounts=paid.mapNotNull{it.entry?.signed?.toBigInteger()?.abs()}
                Label(s("Terhubung ","Linked ")+amounts.size+" / "+(paid.size+b.historicalPaid),14,true)
                Label(s("Total tercatat ","Recorded total ")+s.grossMoney(amounts.sumOf{it}),15,true)
                for(row in paid){
                    val e=row.entry?:continue
                    val delta=b.expectedAmount?.let{e.signed.toBigInteger().abs()-it.toBigInteger()}
                    CatalogRow(row.period.due.toString(),delta?.let{s("Selisih dari nominal saat ini ","Difference from current amount ")+s.grossMoney(it)},e.signed,
                        modifier=Modifier.testTag("bill-paid-"+e.id),open={
                            model.update{if(panel!=Panel.BillDetail || selectedBillId!=b.id || this.ledger!==session.ledger)this else
                                copy(panel=Panel.Receipt,receipt=e,receiptOrigin=Panel.BillDetail)}
                        })
                }
            }
            RevealItem(3){Card{
                Label(s("Riwayat pembayaran","Payment history"),16,true)
                Label((b.historicalPaid+b.periods.count{it.status==BillPeriodStatus.Paid}).toString()+" "+s("periode lunas","paid periods"),13,color=s.muted)
                if(b.historicalPaid>0)Label(s("Rincian periode lama belum dimuat di sesi offline.","Older period details are not loaded offline."),12,color=s.muted)
                b.periods.asReversed().forEach{period->
                    val row=ledger.entries.firstOrNull{it.id==period.transactionId}
                    CatalogRow(s.fullDate(period.due),if(period.status==BillPeriodStatus.Paid)s("Lunas","Paid")else s("Dilewati","Skipped"),
                        row?.signed,open=row?.let{e->{model.update{copy(panel=Panel.Receipt,receipt=e,receiptOrigin=Panel.BillDetail)}}})
                }
            }}
            PaymentHistoryActions(ledger,b,model,session.saving)
            BillSettlement(ledger,b,model,session.saving)
            RevealItem(4){IntentAction(s("Hapus jadwal","Delete schedule"),Modifier.fillMaxWidth().testTag("bill-delete"),ActionIntent.Destructive,!session.saving){
                navigate(Panel.BillDelete)
            }}
            Error()
        }
        Panel.BillCreate,Panel.BillEdit->{
            val creating=session.panel==Panel.BillCreate
            if(!creating&&b==null)return
            val id=remember{b?.id?:UUID.randomUUID().toString()}
            var name by remember{mutableStateOf(b?.name.orEmpty())}
            var amount by remember{mutableStateOf(b?.expectedAmount?.toString().orEmpty())}
            var type by remember{mutableStateOf(b?.type?:BillType.Bill)}
            var kind by remember{mutableStateOf(b?.direction?:Kind.Expense)}
            var frequency by remember{mutableStateOf(b?.frequency?:BillFrequency.Monthly)}
            var start by remember{mutableStateOf<LocalDate?>(b?.start?:ledger.asOf)}
            var end by remember{mutableStateOf(b?.end)}
            var due by remember{mutableStateOf(b?.due)}
            var account by remember{mutableStateOf(b?.accountId)}
            var category by remember{mutableStateOf(b?.categoryId)}
            var notes by remember{mutableStateOf(b?.notes.orEmpty())}
            var color by remember{mutableStateOf(b?.color?:"#467fe0")}
            var occurrences by remember{mutableStateOf(b?.maxOccurrences?.toString().orEmpty())}
            val picker=rememberFormPicker()
            var open by picker
            fun expand(value:String){open=if(open==value)null else value}
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Repeat,s("Nama jadwal","Schedule name"),s.billType(type)+" · "+s.frequency(frequency),pigment(color))
                    Field(name,s("Nama","Name"),"bill-name"){name=it.take(100)}
                    Palette(color,!session.saving){color=it}
                    ChoiceSegments(listOf(s("Pengeluaran","Expense"),s("Pemasukan","Income")),
                        if(kind==Kind.Expense)0 else 1,tag={"bill-direction-$it"}){
                        kind=if(it==0)Kind.Expense else Kind.Income
                    }
                    Label(s("Nominal yang diperkirakan","Expected amount"),12,true,s.muted)
                    Field(amount,s("Opsional","Optional"),"bill-amount",true,24){amount=it}
                }}
                RevealItem(1){CatalogGroup{
                    CatalogRow(s("Jenis","Type"),s.billType(type),modifier=Modifier.testTag("bill-type"),expanded=open=="type",open={expand("type")})
                    MotionVisibility(open=="type",follow=true){CatalogGroup(picker=true){BillType.entries.forEachIndexed{index,t->if(index>0)SheetRule();CatalogRow(s.billType(t),selected=type==t,modifier=Modifier.testTag("bill-type-"+t.name),open={type=t;open=null})}}}
                    SheetRule()
                    CatalogRow(s("Frekuensi","Frequency"),s.frequency(frequency),modifier=Modifier.testTag("bill-frequency"),expanded=open=="frequency",open={expand("frequency")})
                    MotionVisibility(open=="frequency",follow=true){CatalogGroup(picker=true){BillFrequency.entries.forEachIndexed{index,f->if(index>0)SheetRule();CatalogRow(s.frequency(f),selected=frequency==f,modifier=Modifier.testTag("bill-frequency-"+f.name),open={frequency=f;open=null})}}}
                }}
                Label(s("Periode jadwal","Schedule dates"),13,true,s.muted)
                RevealItem(2){PlanningDate(start,null,"bill-start",s("Tanggal mulai","Start date"),ledger.asOf,picker,required=true){start=it?:ledger.asOf}}
                RevealItem(3){PlanningDate(due,start,"bill-due",s("Jatuh tempo berikutnya","Next due date"),ledger.asOf,picker){due=it}}
                RevealItem(4){PlanningDate(end,start,"bill-end",s("Tanggal akhir","End date"),ledger.asOf,picker){end=it}}
                if(type==BillType.Installment)RevealItem(5){Card{Label(s("Jumlah periode","Number of periods"),12,true,s.muted)
                    Field(occurrences,s("Opsional","Optional"),"bill-occurrences"){occurrences=it.filter(Char::isDigit).take(4)}}}
                RevealItem(6){CatalogGroup{
                    CatalogRow(s("Rekening","Account"),ledger.accounts.firstOrNull{it.id==account}?.name?:s("Tidak ditentukan","Not set"),
                        modifier=Modifier.testTag("bill-account"),expanded=open=="account",open={expand("account")})
                    MotionVisibility(open=="account",follow=true){CatalogGroup(picker=true){
                        CatalogRow(s("Tidak ditentukan","Not set"),selected=account==null,open={account=null;open=null})
                        ledger.manualAccounts().forEach{a->SheetRule();CatalogRow(a.name,s.money(ledger.balances.getValue(a)),selected=account==a.id,account=a,modifier=Modifier.testTag("bill-account-"+a.id),open={account=a.id;open=null})}
                    }}
                    SheetRule()
                    CatalogRow(s("Kategori","Category"),ledger.categories.firstOrNull{it.id==category}?.name?:s("Tidak ditentukan","Not set"),
                        modifier=Modifier.testTag("bill-category"),expanded=open=="category",open={expand("category")})
                    MotionVisibility(open=="category",follow=true){CatalogGroup(picker=true){
                        CatalogRow(s("Tidak ditentukan","Not set"),selected=category==null,open={category=null;open=null})
                        ledger.orderedCategories().filter{!it.protected}.forEach{c->SheetRule();CatalogRow(ledger.categoryPath(c.id),
                            selected=category==c.id,modifier=Modifier.testTag("bill-category-"+c.id),open={category=c.id;open=null})}
                    }}
                }}
                RevealItem(7){Card{Label(s("Catatan","Notes"),12,true,s.muted);Field(notes,s("Opsional","Optional"),"bill-notes"){notes=it.take(1000)}}}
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
                        notes,color,count.takeIf{type==BillType.Installment},creating))
                }
            })
        }
        Panel.BillPay->{
            if(b==null||b.due==null)return
            var record by remember{mutableStateOf(false)}
            val account = ledger.manualAccounts().firstOrNull { it.id == b.accountId }
            val canRecord = account != null && b.expectedAmount != null
            val key=remember(b.id, b.due){UUID.randomUUID().toString()}
            FormWithPinnedAction(body = {
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Calendar,b.name,s("Jatuh tempo ", "Due ") + s.fullDate(b.due))
                    Hairline()
                    if(account!=null)ValuePair(account.name){Label(s("Rekening","Account"),13,color=s.muted)}
                    if(b.expectedAmount==null) Label(s("Nominal belum ditentukan","Amount not set"),16,true) else FittedRollingMoney(b.amount,26)}}
                RevealItem(1){CatalogGroup{
                    BillPayChoice(s("Tandai saja","Mark only"),s("Tidak membuat transaksi atau mengubah saldo.","No record or balance change."),
                        !record,true,"bill-pay-mark"){record=false}
                    SheetRule()
                    BillPayChoice(s("Catat transaksi","Record transaction"),if(canRecord)s("Catat di ","Post to ") + account?.name.orEmpty()else s("Atur rekening dan nominal terlebih dahulu.","Set account and amount first."),
                        record,canRecord,"bill-pay-record"){record=true}
                }}
                RevealItem(2) {
                    if (record && account != null) Card {
                        val delta = if (b.direction == Kind.Income) b.amount else -b.amount
                        val after = ledger.balances.getValue(account).toBigInteger() + delta.toBigInteger()
                        Label(s("Tanggal transaksi", "Posting date"), 13, color=s.muted)
                        Label(s.fullDate(ledger.asOf), 15, true, modifier=Modifier.testTag("bill-posting-date"))
                        Hairline()
                        Label(s("Saldo setelah dicatat", "Balance after posting"), 13, color=s.muted)
                        Label(s.grossMoney(after), 19, true, modifier=Modifier.testTag("bill-next-balance"))
                    } else Label(s("Sudah mencatat pembayarannya? Pilih Tandai saja agar saldo tidak berubah dua kali.",
                        "Already recorded this payment? Choose Mark only to avoid counting it twice."),13,color=s.muted,
                        modifier=Modifier.padding(horizontal=6.dp, vertical=4.dp))
                }
            }, footer = {
                Error()
                Action(if(record)s("Catat dan tandai lunas","Record and mark paid")else s("Tandai lunas","Mark paid"),Modifier.fillMaxWidth().testTag("bill-pay-confirm"),true,!session.saving){
                    model.applyBill(BillChange.Pay(b.id,b.due,record,key))
                }
            })
        }
        Panel.BillSkip,Panel.BillDelete->{
            if(b==null)return
            val skip=session.panel==Panel.BillSkip
            Error()
            Confirmation(if(skip)s("Lewati periode?","Skip period?")else s("Hapus jadwal?","Delete schedule?"),
                if(skip)s("Periode ini dilewati tanpa membuat transaksi.","This period is skipped without creating a transaction.")else s("Jadwal dihapus. Transaksi yang telah dicatat tetap ada.","Delete the schedule. Recorded transactions remain."),
                s("Batal","Cancel"),if(skip)s("Lewati","Skip")else s("Hapus jadwal","Delete schedule"),"bill-confirm",!session.saving,false,{model.update{back()}},intent=if(skip)ActionIntent.Primary else ActionIntent.Destructive,
                subject=if(skip) b.name+" · "+s.fullDate(b.due)+"\n"+
                    (b.upcomingDates(2).getOrNull(1)?.let{s("Berikutnya · ","Next · ")+s.fullDate(it)}
                        ?:s("Tidak ada periode berikutnya","No further periods"))
                    else b.name+" · "+s.frequency(b.frequency),symbol=if(skip)LajurGlyph.Calendar else null){
                if(skip)b.due?.let{model.applyBill(BillChange.Skip(b.id,it))}else model.applyBill(BillChange.Delete(b.id))
            }
        }
        else->Unit
    }
}

@Composable private fun BillPayChoice(title:String,subtitle:String,selected:Boolean,enabled:Boolean,tag:String,select:()->Unit){
    val s=style
    Row(Modifier.fillMaxWidth().heightIn(min=64.dp).testTag(tag)
        .motionSelect(selected,enabled,onClick=select).padding(horizontal=16.dp,vertical=16.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(14.dp)){
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Label(title,14,true,if(enabled)s.text else s.muted)
            Label(subtitle,12,color=s.muted)
        }
        Box(Modifier.size(26.dp).choiceFill(if(selected)s.text else s.field,CircleShape),contentAlignment=Alignment.Center){
            if(selected)Label("✓",15,true,s.actionText)
        }
    }
}
