package id.lajur.lab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import java.time.LocalDate

private fun Style.exportGroup(group:ExportGroup)=when(group){
    ExportGroup.Transactions->invoke("Transaksi & akun","Transactions & accounts")
    ExportGroup.Investments->invoke("Portofolio & pendanaan usaha","Portfolios & venture")
    ExportGroup.Budgets->invoke("Anggaran","Budgets")
    ExportGroup.Subscriptions->invoke("Biaya berulang","Recurring bills")
}
@Composable internal fun DataExportPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    when(session.panel){
        Panel.DataManagement->{
            RevealItem(0){CatalogGroup{
                CatalogRow(s("Impor data","Import data"),if(session.freeBeta)"CSV" else s("CSV, OFX, mutasi dan migrasi","CSV, OFX, statements and migration"),glyph=LajurGlyph.List,
                    modifier=Modifier.testTag("manage-data-import"),open={model.update{copy(panel=Panel.DataImport,csv=CsvWizard())}})
                SheetRule()
                CatalogRow(s("Ekspor data","Export data"),ExportFormat.entries.joinToString(" · "){it.title.substringBefore(" ")},glyph=LajurGlyph.Export,
                    modifier=Modifier.testTag("manage-data-export"),open={model.update{copy(panel=Panel.DataExport,exportStatus=null)}})
            }}
        }
        Panel.DataImport->{
            @Composable fun Section(title:String) {
                Label(title,13,true,color=s.muted,modifier=Modifier.padding(start=6.dp,top=4.dp).semantics{heading()})
            }
            Section(s("Transaksi rekening","Account transactions"))
            RevealItem(0){CatalogGroup{
                CatalogRow("CSV",s("Untuk rekening yang sudah ada · periksa duplikat","Existing account · check duplicates"),glyph=LajurGlyph.List,
                    modifier=Modifier.testTag("import-csv"),open={model.update{copy(panel=Panel.CsvImport,csv=CsvWizard(),csvFromStatement=false)}})
                if (!session.freeBeta) {
                    SheetRule()
                    CatalogRow("OFX",s("Bank atau kartu kredit · IDR","Bank / credit card statement (IDR)"),glyph=LajurGlyph.Cards,
                        modifier=Modifier.testTag("import-ofx"),open={model.update{copy(panel=Panel.CsvImport,csv=CsvWizard(format=ImportFormat.Ofx),csvFromStatement=false)}})
                    SheetRule()
                    CatalogRow(s("Berkas mutasi","Statement / text"),s("PDF, gambar, CSV dan TXT","PDF, image, CSV and TXT"),glyph=LajurGlyph.Scan,
                        modifier=Modifier.testTag("import-statement"),open={model.update{copy(panel=Panel.StatementImport,sourceFiles=emptyList(),sourceIssue=null)}})
                }
            }}
            if (!session.freeBeta) {
                Section(s("Dari aplikasi lain","From other apps"))
                RevealItem(1){CatalogGroup{
                    CatalogRow("YNAB",s("CSV / TSV · rekening baru","CSV / TSV, new accounts"),glyph=LajurGlyph.Layers,modifier=Modifier.testTag("import-ynab"),open={model.update{copy(panel=Panel.RegisterImport,register=RegisterWizard(RegisterFormat.Ynab),registerConsent=null)}})
                    SheetRule()
                    CatalogRow("Wallet",s("CSV BudgetBakers · rekening baru","BudgetBakers CSV, new accounts"),glyph=LajurGlyph.Wallet,modifier=Modifier.testTag("import-wallet"),open={model.update{copy(panel=Panel.RegisterImport,register=RegisterWizard(RegisterFormat.Wallet),registerConsent=null)}})
                    SheetRule()
                    CatalogRow("Microsoft Money",s("Periksa berkas MNY","MNY file preflight"),glyph=LajurGlyph.Box,
                        modifier=Modifier.testTag("import-money"),open={model.update{copy(panel=Panel.MoneyImport,sourceFiles=emptyList(),sourceIssue=null)}})
                }}
            }
            if (session.freeBeta) Label(s("Beta menerima CSV rekening. Format lain belum tersedia.",
                "Beta accepts account CSV files. Other formats are unavailable."),13,color=s.muted)
            RevealItem(2){CatalogGroup{
                CatalogRow(s("Riwayat impor","Import history"),if(ledger.catalog.csvBatches.isEmpty())s("Belum ada impor","No imports yet") else ledger.catalog.csvBatches.size.toString()+s(" impor"," imports"),glyph=LajurGlyph.Clock,
                    modifier=Modifier.testTag("import-history"),open={model.update{copy(panel=Panel.CsvHistory,selectedCsvBatchId=null,csvHistoryError=false)}})
            }}
        }
        Panel.DataExport->{
            RevealItem(0){Card{
                PanelHeading(LajurGlyph.Transfer,s("Ekspor data simulasi","Export simulation data"),ExportFormat.entries.joinToString(" · "){it.title.substringBefore(" ")})
                Label(s("Pilih format, periode, rekening dan kelompok data. Simpan melalui pemilih file Android.","Choose format, period, accounts and data groups. Save through Android's file picker."),13,color=s.muted)
                Action(s("Atur ekspor","Configure export"),Modifier.fillMaxWidth().testTag("configure-export"),true){model.update{copy(panel=Panel.DataExportConfigure,exportStatus=null)}}
            }}
        }
        Panel.DataExportConfigure->{
            var format by rememberSaveable { mutableStateOf(ExportFormat.Json) }
            var choices by rememberSaveable { mutableStateOf(ArrayList(ExportGroup.entries)) }
            var from by rememberSaveable{mutableStateOf("")}
            var to by rememberSaveable{mutableStateOf("")}
            // An explicit empty selection is different from the "all" default.
            var restricted by rememberSaveable { mutableStateOf(false) }
            var selected by rememberSaveable { mutableStateOf(arrayListOf<String>()) }
            val accounts = selected.toSet()
            val available = if (restricted) accountExportGroups else ExportGroup.entries.toSet()
            val groups = choices.intersect(available)
            var accountQuery by remember { mutableStateOf("") }
            var accountOpen by remember{mutableStateOf(false)}
            androidx.activity.compose.BackHandler(accountOpen){accountOpen=false}
            val dateShape=remember { Regex("[0-9]{4}-[0-9]{2}-[0-9]{2}") }
            fun parseBound(raw:String):LocalDate? {
                if(!dateShape.matches(raw))return null
                return runCatching{LocalDate.parse(raw)}.getOrNull()?.takeIf{it.year>0}
            }
            val start=remember(from){parseBound(from)}
            val end=remember(to){parseBound(to)}
            val scope=if(session.journalExport) session.journalQuery(ledger) else null
            val result=remember(ledger,scope) { scope?.let(ledger::journalResult) }
            val spec=if (scope==null) ExportSpec(format,groups,start,end,accounts)
                else ExportSpec(format,setOf(ExportGroup.Transactions),journal=scope)
            val emptyScope = scope == null && restricted && accounts.isEmpty() &&
                (ExportGroup.Transactions in groups || ExportGroup.Subscriptions in groups)
            val dateError=when {
                scope!=null -> null
                from.isNotEmpty() && !dateShape.matches(from) -> s("Tanggal mulai harus TTTT-BB-HH.","Enter start as YYYY-MM-DD.")
                from.isNotEmpty() && start==null -> s("Tanggal mulai tidak valid.","Invalid start date.")
                to.isNotEmpty() && !dateShape.matches(to) -> s("Tanggal akhir harus TTTT-BB-HH.","Enter end as YYYY-MM-DD.")
                to.isNotEmpty() && end==null -> s("Tanggal akhir tidak valid.","Invalid end date.")
                start!=null && end!=null && start>end -> s("Tanggal akhir mendahului tanggal mulai.","End date is before start date.")
                else -> null
            }
            val valid = !emptyScope && (result==null || result.count>0) && spec.valid(ledger) && dateError==null
            // One registry key per attempt. A late callback can never write
            // the next selection, even when both formats are the same.
            session.exportRequest?.let{request->key(request.key){
                var launched by rememberSaveable { mutableStateOf(false) }
                val launcher=rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument(request.spec.format.mime)){
                    model.completeExport(request,it)
                }
                LaunchedEffect(request.key){
                    if(!launched){
                        launched=true
                        try{launcher.launch(request.spec.filename(request.book.asOf))}
                        catch(e:Exception){
                            if(e is java.util.concurrent.CancellationException)throw e
                            model.failExport(request)
                        }
                    }
                }
            }}
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Export,s("Format file","File format"),format.title)
                    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                        val options=ExportFormat.entries
                        val compact=fitsEntryRow(listOf("JSON","CSV","Excel"),13,(maxWidth.value-16f)/3f-12f)
                        val choice=remember { ChoiceMotion() }
                        if(compact) Row(choice.track(s.text,16.dp,s.field),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                            options.forEach { item ->
                                val chosen=item==format
                                Box(Modifier.weight(1f).heightIn(min=50.dp).clip(RoundedCornerShape(16.dp))
                                    .then(choice.field(item,chosen))
                                    .testTag("export-format-"+item.name)
                                    .semantics{contentDescription=item.title}
                                    .motionSelect(chosen,!session.saving){format=item}
                                    .padding(LajurSpacing.compact),contentAlignment=Alignment.Center) {
                                    Label(item.title.substringBefore(" "),13,true,if(choice.covered(item,chosen))s.actionText else s.text,align=TextAlign.Center)
                                }
                            }
                        } else CatalogGroup(radioGroup=true){
                            options.forEach { item ->
                                CatalogRow(item.title,mode=RowMode.Radio(format==item),modifier=Modifier.testTag("export-format-"+item.name),
                                    open=if(session.saving)null else ({format=item}))
                            }
                        }
                    }
                    Label(when(format) {
                        ExportFormat.Json -> s("JSON · Data terstruktur","JSON · Structured data")
                        ExportFormat.Csv -> s("ZIP · Berkas CSV per kelompok","ZIP · CSV files by group")
                        ExportFormat.Xlsx -> s("XLSX · Buku kerja Excel","XLSX · Excel workbook")
                    },12,true,modifier=Modifier.reform(changePhase(format),1).padding(top=4.dp))
                    Label(s("Tanpa enkripsi. Gunakan data contoh.","Unencrypted. Use sample data."),12,color=s.muted)
                }}
                if(result!=null) {
                    Card {
                        Label(s("Hanya hasil jurnal","Journal results only"),15,true)
                        val filter=requireNotNull(scope).filters
                        val dates=when{
                            filter.monthOnly->s.month(scope.month)
                            filter.from!=null && filter.until!=null->s.reportDates(ReportSpan(filter.from,filter.until))
                            else->null
                        }
                        dates?.let{Label(it,13,true,modifier=Modifier.testTag("export-journal-dates"))}
                        filter.accountId?.let{id->ledger.accounts.find{it.id==id}?.let{Label(it.name,14,true)}}
                        filter.categoryId?.let{id->ledger.categories.find{it.id==id}?.let{Label(it.name,14,true)}}
                        filter.payment?.let{Label(s.payment(it),14,true)}
                        filter.payeeId?.let{id->ledger.catalog.payee(id)?.let{Label(it.name,14,true)}}
                        if(filter.noPayee)Label(s("Tanpa mitra","No payee"),14,true)
                        val measure=when(filter.kind){
                            Kind.Expense->s("pengeluaran","expenses")
                            Kind.Income->s("pemasukan","income")
                            Kind.Transfer->s("transfer","transfers")
                            else->s("arus bersih","net flow")
                        }
                        Label(result.count.toString()+s(" catatan · "," entries · ")+measure,13,color=s.muted)
                        if(filter.kind!=Kind.Transfer)FittedRollingMoney(if(filter.kind==Kind.Expense)result.expense else result.net,23)
                        Label(s("Nominal asli dan kontribusi ke ringkasan disimpan terpisah. Saldo rekening dan transaksi lain tidak disertakan.",
                            "Original amounts and summary contributions are separate. Account balances and other entries are omitted."),13,color=s.muted)
                    }
                } else {
                RevealItem(1){Card{
                    val month=ledger.months.getOrNull(session.offset)?.month?:java.time.YearMonth.from(ledger.asOf)
                    Label(s("Periode","Period"),15,true)
                    val all=s("Semua tanggal","All dates")
                    val preset=s.month(month)
                    val pattern=s("TTTT-BB-HH","YYYY-MM-DD")
                    val dates=remember { ChoiceMotion() }
                    val presetActive=(from.isEmpty() && to.isEmpty()) ||
                        (start==month.atDay(1) && end==month.atEndOfMonth())
                    @Composable fun Period(label:String,tag:String,active:Boolean,mod:Modifier,select:()->Unit) {
                        Box(mod.heightIn(min=LajurSpacing.touchTarget).testTag(tag).clip(RoundedCornerShape(18.dp))
                            .then(if (presetActive) dates.field(tag,active) else Modifier.background(s.field)).motionSelect(active,!session.saving){select()}
                            .padding(horizontal=12.dp,vertical=10.dp),contentAlignment=Alignment.Center){
                            Label(label,14,true,if(presetActive && dates.covered(tag,active))s.actionText else s.text,align=TextAlign.Center)
                        }
                    }
                    @Composable fun Presets(mod:Modifier){
                        Period(all,"export-all-dates",from.isEmpty()&&to.isEmpty(),mod){from="";to=""}
                        Period(preset,"export-month",start==month.atDay(1)&&end==month.atEndOfMonth(),mod){
                            from=month.atDay(1).toString()
                            to=month.atEndOfMonth().toString()
                        }
                    }
                    BoxWithConstraints(Modifier.fillMaxWidth().selectableGroup()) {
                        val track=if(presetActive) dates.track(s.text,18.dp,s.field) else Modifier
                        if(fitsEntryRow(listOf(all,preset),15,(maxWidth.value-8f)/2f-24f))
                            Row(track,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){Presets(Modifier.weight(1f))}
                        else Column(track,verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){Presets(Modifier.fillMaxWidth())}
                    }
                    @Composable fun DateBox(label:String,value:String,tag:String,mod:Modifier,change:(String)->Unit) {
                        Column(mod,verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
                            Label(label,12,color=s.muted)
                            TextEntry(value,pattern,tag,fieldDescription=label+", "+pattern){if(!session.saving)change(it)}
                        }
                    }
                    val first=s("Mulai","From")
                    val last=s("Sampai","To")
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(top=4.dp)) {
                        if(fitsEntryRow(listOf("2026-12-31",pattern),16,(maxWidth.value-12f)/2f-30f))
                            Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                                DateBox(first,from,"export-from",Modifier.weight(1f)){from=it}
                                DateBox(last,to,"export-to",Modifier.weight(1f)){to=it}
                            }
                        else Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                            DateBox(first,from,"export-from",Modifier.fillMaxWidth()){from=it}
                            DateBox(last,to,"export-to",Modifier.fillMaxWidth()){to=it}
                        }
                    }
                }}
                RevealItem(2){Card{
                    Label(s("Rekening","Accounts"),15,true)
                    CatalogGroup{
                        CatalogRow(s("Filter rekening","Account filter"),if(!restricted)s("Semua rekening","All accounts")else accounts.size.toString()+s(" dipilih"," selected"),
                            modifier=Modifier.testTag("export-accounts"),mode=RowMode.Disclosure(accountOpen),open={if(!session.saving)accountOpen=!accountOpen})
                        Column(Modifier.resizeForContent()) { if (accountOpen) CatalogGroup(picker=true){
                            ChoiceSegments(listOf(s("Semua rekening","All accounts"),s("Pilih sendiri","Custom selection")),
                                if(restricted)1 else 0,{if(it==0)"export-account-all" else "export-account-custom"},
                                enabled={ !session.saving }) { index ->
                                restricted=index==1
                                if(!restricted){selected=arrayListOf();accountQuery=""}
                            }
                            if(!restricted)Label(s("Centang rekening untuk membatasi isi berkas.","Check accounts to limit the file contents."),13,
                                color=s.muted,modifier=Modifier.padding(LajurSpacing.control))
                            SearchEntry(accountQuery, s("Cari rekening", "Find account"), "export-search") { accountQuery = it }
                            val matches = ledger.accounts.filter { it.matchesAccount(accountQuery) }
                            if (matches.isEmpty()) Label(s("Tidak ada rekening yang cocok", "No matching account"), 13,
                                color = s.muted, modifier = Modifier.padding(LajurSpacing.item))
                            val stackedName = LocalDensity.current.fontScale > 1.15f ||
                                LocalConfiguration.current.screenWidthDp <= 340
                            matches.forEach{a->
                                SheetRule()
                                val chosen=a.id in accounts
                                // Keep the bank visible and allow the purpose to wrap
                                // separately at large font or narrow viewport widths.
                                val split = stackedName && a.name.substringBefore(" - ").isNotBlank() &&
                                    a.name.substringAfter(" - ", "").isNotBlank()
                                CatalogRow(if (split) a.name.substringBefore(" - ") else a.name,
                                    if (split) a.name.substringAfter(" - ") else null,
                                    mode=RowMode.Check(chosen),account=if(stackedName)null else a,modifier=Modifier.testTag("export-account-"+a.id),
                                    open=if(session.saving)null else ({
                                        restricted=true
                                        selected=ArrayList(if(chosen)accounts-a.id else accounts+a.id)
                                    }))
                            }
                        }}
                    }
                    if (restricted) Label(s("Tanpa anggaran dan investasi.",
                        "Budgets and investments excluded."), 13, color=s.muted,
                        modifier=Modifier.padding(horizontal=4.dp,vertical=6.dp).testTag("export-limited"))
                }}
                RevealItem(3){Card{
                    val groupTitle = s("Kelompok data","Data groups")
                    val groupTag = Modifier.testTag("export-groups-heading")
                    @Composable fun ToggleGroups(modifier: Modifier) {
                        Action(if (groups.size == available.size) s("Kosongkan","Clear") else s("Semua","All"),
                            modifier.testTag("export-groups-all"), enabled = !session.saving) {
                            choices = if (groups.size == available.size) arrayListOf() else ArrayList(available)
                        }
                    }
                    if (LocalDensity.current.fontScale > 1.15f || LocalConfiguration.current.screenWidthDp <= 340) {
                        Label(groupTitle,15,true,modifier=groupTag.fillMaxWidth())
                        ToggleGroups(Modifier.fillMaxWidth())
                    } else Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                        Label(groupTitle,15,true,modifier=groupTag.weight(1f))
                        ToggleGroups(Modifier)
                    }
                    CatalogGroup{available.forEachIndexed{i,g->
                        if(i>0)SheetRule()
                        val chosen=g in groups
                        CatalogRow(s.exportGroup(g),mode=RowMode.Check(chosen),modifier=Modifier.testTag("export-group-"+g.name),
                            open={if(!session.saving)choices=ArrayList(if(chosen)groups-g else groups+g)})
                    }}
                    if (ExportGroup.Subscriptions in groups) Label(
                        s("Rentang tanggal mengikuti jatuh tempo yang tercatat. Tagihan tanpa rekening hanya ikut saat semua rekening dipilih.",
                            "Dates apply to recorded due dates. Bills without an account require All accounts."), 12, color = s.muted)
                    if (spec.scoped && ExportGroup.Transactions in groups)
                        Label(s("Saldo rekening, nilai kendaraan dan kontak lain tidak disertakan.",
                            "Account balances, vehicle values and unrelated contacts are excluded."),13,color=s.muted)
                }}
                }
                if (format == ExportFormat.Xlsx) Label(
                    s("Nominal di atas 15 digit disimpan sebagai teks agar tetap utuh.",
                        "Amounts longer than 15 digits are stored as text to keep them exact."), 12, color = s.muted)
            },footer={
                Column(verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                    if (scope == null) {
                        val summary = when {
                            dateError!=null -> dateError
                            groups.isEmpty() -> s("Pilih kelompok data.", "Select a data group.")
                            emptyScope -> s("Pilih rekening atau pilih Semua rekening.", "Select accounts or choose All accounts.")
                            !valid -> s("Periksa periode.", "Check the date range.")
                            ExportGroup.Transactions !in groups -> s("Tanpa transaksi rekening", "No account transactions")
                            else -> {
                                val counts = remember(ledger, start, end, accounts) {
                                    val active = ledger.entries.count(spec::includesEntry)
                                    val future = ledger.planned.count(spec::includesEntry)
                                    active to future
                                }
                                val n = if (restricted) accounts.size else ledger.accounts.size
                                s("$n rekening · ${counts.first} catatan · ${counts.second} terencana",
                                    "$n accounts · ${counts.first} entries · ${counts.second} planned")
                            }
                        }
                        Label(summary, 12, color = if (valid) s.muted else s.red, modifier = Modifier.testTag(if(dateError!=null)"export-date-error" else "export-scope")
                            .semantics { liveRegion = LiveRegionMode.Polite })
                    }
                    session.exportStatus?.takeIf{valid && session.lastExportSpec==spec}?.let{status->
                        val text=when(status){
                            ExportStatus.Cancelled->s("Ekspor dibatalkan.","Export cancelled.")
                            ExportStatus.Failed->s("Ekspor gagal. File bisa tidak lengkap.","Export failed. The file may be incomplete.")
                            ExportStatus.Unverified->s("File ditulis. Isi belum bisa diperiksa.","File written. Contents could not be verified.")
                            ExportStatus.Mismatch->s("Isi file berbeda. Simpan ke file baru.","File contents differ. Save to a new file.")
                            ExportStatus.Saved->s("Isi file terakhir sudah diverifikasi.","Last file verified.")
                        }
                        val color=when(status){
                            ExportStatus.Saved->s.green
                            ExportStatus.Cancelled->s.muted
                            ExportStatus.Unverified->symbolColor(LajurGlyph.Clock)
                            else->s.red
                        }
                        Label(text,13,true,color,Modifier.testTag("export-outcome").semantics{liveRegion=LiveRegionMode.Polite})
                    }
                    Action(if(session.saving)s("Menyimpan…","Saving…")else s("Simpan ${format.title}","Save ${format.title}"),
                        Modifier.fillMaxWidth().testTag("export-save"),true,valid&&!session.saving){
                        if(valid)model.prepareExport(spec)
                    }
                }
            })
        }
        else->Unit
    }
}
