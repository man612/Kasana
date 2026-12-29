package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

private fun Style.csvProblem(issue:CsvRowIssue)=when(issue){
    CsvRowIssue.Date->invoke("Tanggal tidak valid atau di luar periode lab","Invalid date or outside session period")
    CsvRowIssue.Amount->invoke("Nominal harus rupiah bulat bertanda","Amount must be signed whole rupiah")
    CsvRowIssue.BothSides->invoke("Debit dan kredit terisi. Kosongkan salah satunya.","Both sides filled. Clear debit or credit.")
    CsvRowIssue.NeitherSide->invoke("Isi nominal debit atau kredit.","Enter a debit or credit.")
    CsvRowIssue.Debit->invoke("Debit harus rupiah bulat tanpa tanda atau pemisah.","Debit must be unsigned whole rupiah without grouping.")
    CsvRowIssue.Credit->invoke("Kredit harus rupiah bulat tanpa tanda atau pemisah.","Credit must be unsigned whole rupiah without grouping.")
    CsvRowIssue.Note->invoke("Catatan terlalu panjang","Note too long")
    CsvRowIssue.Width->invoke("Jumlah kolom berbeda","Column count differs")
    CsvRowIssue.ConflictingRef->invoke("ID bank sama, tanggal atau nominal berbeda. Periksa mutasi asli.",
        "Same bank ID, different date or amount. Check the original statement.")
    CsvRowIssue.DuplicateRef->invoke("Identitas OFX sudah tercatat","OFX identity already recorded")
    CsvRowIssue.BeforeOpening->invoke("Sebelum rekening dibuka","Before account opening")
}
internal fun Style.csvStage(stage:CsvStage)=when(stage){
    CsvStage.Upload->invoke("Pilih file","Select file")
    CsvStage.Map->invoke("Petakan kolom","Map columns")
    CsvStage.Review->invoke("Periksa","Review")
    CsvStage.Done->invoke("Hasil","Results")
}
@Composable internal fun CsvImportPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val wizard=session.csv
    val stage=wizard.stage
    val reduced=LocalReducedMotion.current
    @Composable fun Error(){
        if(wizard.format==ImportFormat.Ofx && wizard.ofxProblem!=null){
            val warning=when(wizard.ofxProblem){
                OfxProblem.Correction->s("File memuat koreksi bank. Periksa mutasi terbaru agar transaksi lama tidak dihitung lagi.",
                    "Bank corrections detected. Review the latest statement to avoid counting an old entry twice.")
                OfxProblem.Currency->s("Pilih mutasi dalam rupiah tanpa konversi mata uang.",
                    "Choose an IDR statement without currency conversion.")
                OfxProblem.Structure->s("Gunakan file lengkap dari satu rekening. Periksa kembali hasil ekspor.",
                    "Choose a complete export from a single account.")
            }
            Label(warning,13,true,s.red,Modifier.testTag("ofx-problem").semantics{liveRegion=LiveRegionMode.Polite})
            return
        }
        wizard.issue?.let{issue->Label(when(issue){
            CsvIssue.File->s("File tidak terbaca utuh. Pilih ulang file asli.","Could not read the complete file. Choose the original again.")
            CsvIssue.Format->s("Format tidak valid / tidak didukung, atau melebihi batas lab (2 MB / 2.000 baris).","Invalid / unsupported format or exceeds lab limits (2 MB / 2,000 rows).")
            CsvIssue.Mapping->s("Pemetaan kolom tidak valid.","Invalid column mapping.")
            CsvIssue.Commit->s("Impor gagal; tidak ada saldo yang berubah.","Import failed; no balances changed.")
        },13,color=s.red)}
    }
    @Composable fun StepContent(current:CsvStage){
        val reveal=rememberReveal(current)
        CompositionLocalProvider(LocalReveal provides reveal){
            when(current){
                // AnimatedContent lays sibling nodes on top of each other. Keep
                // each stage in one scrolling layout, including upload errors.
                CsvStage.Upload->Column(Modifier.fillMaxWidth().fadedScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(LajurSpacing.control)) {
                    val ofx=wizard.format==ImportFormat.Ofx
                    RevealItem(0){
                        ImportDocument(if(ofx)s("Mutasi rekening","Account statement")else s("Daftar transaksi","Transaction list"),
                            wizard.format.title+" · UTF-8 · 2 MiB")
                    }
                    if(session.readingImport==null){
                        Label(if(ofx)s("Satu rekening dalam rupiah bulat. Periksa transaksi sebelum menyimpan.","One account in whole IDR. Review before saving.")
                            else s("Cocokkan kolom dan periksa duplikat sebelum menyimpan.","Match columns and check duplicates before saving."),14)
                        Label(s("Data contoh saja · Maks. 2.000 baris","Sample data only · Up to 2,000 rows"),12,color=s.muted)
                    }
                    Error()
                    DocumentAction(session,model,if(ofx)s("Pilih file OFX","Choose OFX file")else s("Pilih file CSV","Choose CSV file"),"csv-pick",true)
                }
                CsvStage.Map->{
                    val t=wizard.table?:return@CompositionLocalProvider
                    val map=wizard.mapping?:return@CompositionLocalProvider
                    var open by rememberFormPicker()
                    fun update(next:CsvMap)=model.update{if(csv.stage==CsvStage.Map&&!saving)copy(csv=csv.copy(mapping=next,issue=null))else this}
                    ImportChoiceForm(body={
                        RevealItem(0){Card{
                            PanelHeading(LajurGlyph.Tiles,t.rows.size.toString()+s(" baris terdeteksi"," rows detected"))
                            Label(s("Pemisah","Delimiter")+" · "+when(t.delimiter){','->s("Koma","Comma");';'->s("Titik koma","Semicolon");else->"Tab"},12,color=s.muted)
                            Label(when(map.direction){
                                StatementDirection.Debit->s("Debit saja. Angka positif dihitung sebagai pengeluaran.",
                                    "Debit only. Positive values count as expenses.")
                                StatementDirection.Credit->s("Kredit saja. Angka positif dihitung sebagai pemasukan.",
                                    "Credit only. Positive values count as income.")
                                StatementDirection.Split->s("Debit keluar, kredit masuk. Isi satu sisi dengan rupiah bulat positif. Sisi lainnya kosong atau nol.",
                                    "Debit is outgoing, credit incoming. Use positive whole rupiah on one side and zero or blank on the other.")
                                StatementDirection.Signed->s("Rupiah bulat tanpa pemisah ribuan. Minus berarti pengeluaran.",
                                    "Whole rupiah without grouping. Negative means expense.")
                            },12,color=s.muted,modifier=Modifier.testTag("csv-direction"))
                        }}
                        RevealItem(1){Card{
                            Label(s("Kolom file","File columns"),15,true)
                            @Composable fun choice(key:String,label:String,value:String?,optional:Boolean,select:(String?)->Unit){
                                CatalogGroup{
                                    CatalogRow(label,value?:s("Tidak dipetakan","Not mapped"),modifier=Modifier.testTag("csv-map-"+key),mode=RowMode.Disclosure(open==key),
                                        open={if(!session.saving)open=if(open==key)null else key})
                                    MotionVisibility(open==key,follow=true){CatalogGroup(picker=true, radioGroup=true){
                                        if(optional){SheetRule();CatalogRow(s("Tidak dipetakan","Not mapped"),mode=RowMode.Radio(value==null),open={select(null);open=null})}
                                        t.headers.take(200).forEach{h->SheetRule();CatalogRow(h,mode=RowMode.Radio(h==value),
                                            modifier=Modifier.testTag("csv-map-"+key+"-"+h),open={select(h);open=null})}
                                    }}
                                }
                            }
                            if(t.format==ImportFormat.Ofx)Label(s("Tanggal, nominal dan catatan telah dibaca langsung dari OFX. Periksa rekening tujuan.","Date, amount and note are read directly from OFX. Check the destination account."),13,color=s.muted)
                            else {
                            choice("date",s("Tanggal","Date"),map.date.ifBlank{null},false){
                                if(it!=null && it!=map.date)update(map.copy(date=it,dateOrder=null))
                            }
                            if(t.headers.size>=3) {
                                ChoiceSegments(listOf(s("Satu kolom","One amount"),s("Debit / kredit","Debit / credit")),
                                    if(map.credit==null)0 else 1,tag={if(it==0)"csv-single" else "csv-dual"},enabled={!session.saving}){i->
                                    open=null
                                    if((i==0)!=(map.credit==null))update(map.copy(amount="",credit=if(i==0)null else ""))
                                }
                            }
                            choice("amount",when(map.direction){
                                StatementDirection.Signed->s("Nominal bertanda","Signed amount")
                                StatementDirection.Credit->s("Kredit · masuk","Credit · in")
                                else->s("Debit · keluar","Debit · out")
                            },map.amount.takeIf{it.isNotEmpty()},false){if(it!=null)update(map.copy(amount=it))}
                            if(map.credit!=null) {
                                choice("credit",s("Kredit · masuk","Credit · in"),map.credit.takeIf{it.isNotEmpty()},false){if(it!=null)update(map.copy(credit=it))}
                            }
                            choice("note",s("Catatan","Note"),map.note,true){update(map.copy(note=it))}
                            val columns=listOfNotNull(map.date,map.amount,map.note,map.credit)
                            if(columns.any{it.isBlank()})Label(s("Pilih kolom yang belum dipetakan. Angka debit positif berarti uang keluar.",
                                "Map missing columns. A positive debit means money out."),13,color=s.muted,modifier=Modifier.testTag("csv-unmapped"))
                            else if(map.oppositePresent(t))Label(s("Gunakan debit untuk uang keluar dan kredit untuk uang masuk. Petakan kedua kolom.",
                                "Map both columns, debit for money out and credit for money in."),13,color=s.red,modifier=Modifier.testTag("csv-direction-error"))
                            else if(columns.distinct().size!=columns.size)Label(s("Pilih kolom yang berbeda untuk setiap nilai.",
                                "Choose a separate column for each value."),13,color=s.red,modifier=Modifier.testTag("csv-overlap"))
                            ImportDateExample(t,map.date,map.dateOrder,!session.saving,true){update(map.copy(dateOrder=it))}
                            }
                        }}
                        RevealItem(2){Card{
                            Label(s("Rekening & kategori","Account & category"),15,true)
                            CatalogGroup{
                                val target = ledger.accounts.firstOrNull { it.id == map.accountId }
                                CatalogRow(s("Rekening tujuan","Target account"),target?.name ?: s("Pilih","Choose"),account=target,
                                    modifier=Modifier.testTag("csv-account"),mode=RowMode.Disclosure(open=="account"),open={open=if(open=="account")null else "account"})
                                MotionVisibility(open=="account",follow=true){CatalogGroup(picker=true, radioGroup=true){ledger.manualAccounts().forEach{a->
                                    SheetRule();CatalogRow(a.name,mode=RowMode.Radio(a.id==map.accountId),account=a,modifier=Modifier.testTag("csv-account-"+a.id),open={update(map.copy(accountId=a.id));open=null})
                                }}}
                                SheetRule()
                                CatalogRow(s("Kategori","Category"),ledger.categoryPath(map.categoryId),modifier=Modifier.testTag("csv-category"),mode=RowMode.Disclosure(open=="category"),open={open=if(open=="category")null else "category"})
                                MotionVisibility(open=="category",follow=true){CatalogGroup(picker=true, radioGroup=true){ledger.orderedCategories().filterNot{it.protected}.forEach{c->
                                    SheetRule();CatalogRow(ledger.categoryPath(c.id),mode=RowMode.Radio(c.id==map.categoryId),modifier=Modifier.testTag("csv-category-"+c.id),open={update(map.copy(categoryId=c.id));open=null})
                                }}}
                            }
                        }}
                        RevealItem(3){Card{
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)){
                                    Label(s("Hitung ulang saldo","Recalculate balance"),15,true)
                                    Label(s("Jika nonaktif, saldo terkini tetap. Jika aktif, hanya transaksi baru sejak tanggal transaksi terakhir yang memindahkan saldo.","If off, current balance stays unchanged. If on, only new rows since the last transaction day move it."),12,color=s.muted)
                                }
                                SmallToggle(map.recalculate,!session.saving,"csv-recalculate",s("Hitung ulang saldo","Recalculate balance")){update(map.copy(recalculate=!map.recalculate))}
                            }
                        }}
                        RevealItem(4){Card{
                            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                                Column(Modifier.weight(1f)){
                                    Label(s("Izinkan kategori otomatis","Allow automatic category"),15,true)
                                    Label(s("Izinkan aturan otomatis mengganti kategori saat impor. Matikan untuk mempertahankan pilihanmu.","Rules may replace the mapped category. Off protects your category choice."),12,color=s.muted)
                                }
                                SmallToggle(map.allowAutoCategory,!session.saving,"csv-auto-category",s("Izinkan kategori otomatis","Allow automatic category")){update(map.copy(allowAutoCategory=!map.allowAutoCategory))}
                            }
                        }}
                        Error()
                    },footer={
                        Action(if(session.saving)s("Memeriksa…","Checking…")else s("Periksa transaksi","Review transactions"),
                            Modifier.fillMaxWidth().testTag("csv-review"),true,map.valid(t,ledger)&&!session.saving){model.reviewCsv()}
                    })
                }
                CsvStage.Review->{
                    val preview=wizard.preview?:return@CompositionLocalProvider
                    val selected=wizard.selected
                    val mapping=wizard.mapping?:return@CompositionLocalProvider
                    var flaggedOnly by remember(preview) { mutableStateOf(false) }
                    val flagged=remember(preview) { preview.rows.filter { it.issue!=null || it.duplicate } }
                    val rows=if(flaggedOnly) flagged else preview.rows
                    val picked=remember(preview,selected) { preview.rows.filter { it.issue==null && it.index in selected } }
                    val impact=remember(ledger,mapping,picked) { runCatching {
                        val account=ledger.accounts.single { it.id==mapping.accountId }
                        ledger.importImpact(account,mapping.recalculate,picked)
                    }.getOrNull() }
                    val consent=wizard.consent
                    val similar=remember(picked){picked.filter{it.duplicate}}
                    if(consent!=null){
                        val account=ledger.accounts.singleOrNull{it.id==mapping.accountId}
                        FormWithPinnedAction(body={
                            Card(Modifier.testTag("csv-warning").semantics{liveRegion=LiveRegionMode.Polite}){
                                PanelHeading(LajurGlyph.Clock,s("Transaksi serupa","Similar entries"),
                                    account?.name?:s("Rekening tidak tersedia","Account unavailable"))
                                Label(similar.size.toString()+s(" dari "," of ")+picked.size+
                                    s(" pilihan mirip catatan lain. Lanjutkan hanya jika transaksinya berbeda.",
                                    " selections match other entries. Continue only for distinct transactions."),14)
                                SheetRule()
                                Label(s("Total bersih semua pilihan","Net flow of all selections"),12,color=s.muted)
                                if(impact!=null){
                                    FittedRollingMoney(impact.total,25,signed=true)
                                    Label(if(impact.before==impact.after)s("Saldo tetap ","Balance unchanged ")+s.money(impact.after)
                                        else s("Saldo akhir ","Final balance ")+s.money(impact.after),13,color=s.muted)
                                }
                            }
                            CatalogGroup {
                                PanelList(Modifier.fillMaxWidth().heightIn(max=260.dp)){
                                    itemsIndexed(similar,key={_,r->r.index}){i,r->
                                        if(i>0)SheetRule()
                                        CatalogRow(r.note.ifBlank{s("Tanpa catatan","No note")},
                                            s("Baris ","Row ")+r.index+" · "+r.date,r.amount,open=null)
                                    }
                                }
                            }
                        },footer={
                            Action(s("Kembali ke pilihan","Review selection"),Modifier.fillMaxWidth().testTag("csv-revise"),
                                true,!session.saving){model.update{if(csv.consent===consent)back() else this}}
                            Action(s("Tetap impor ","Import all ")+picked.size,Modifier.fillMaxWidth().testTag("csv-confirm"),
                                false,!session.saving&&impact!=null&&consent.matches(ledger,wizard)){model.commitCsv(consent)}
                        })
                    } else key("selection") {
                    FormWithPinnedAction(body={
                        RevealItem(0){Card{
                            val account=ledger.accounts.singleOrNull{it.id==mapping.accountId}
                            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                                account?.let{AccountMark(it,38.dp)}
                                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(3))) {
                                    Label(s("Rekening tujuan","Destination account"),12,color=s.muted)
                                    Label(account?.name?:s("Tidak tersedia","Unavailable"),15,true)
                                }
                            }
                            if(impact!=null)Column(Modifier.fillMaxWidth().semantics(mergeDescendants=true){}.padding(vertical=LajurSpacing.space(5)),
                                verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                                Label(s("Total bersih pilihan","Selected net flow"),12,color=s.muted)
                                FittedRollingMoney(impact.total,26,signed=true,modifier=Modifier.testTag("csv-net"))
                            }
                            if (impact==null) Label(s("Saldo melampaui batas. Kurangi pilihan.","Balance out of range. Reduce selection."),13,color=s.red)
                            else {
                                Hairline()
                                Label(if (impact.before==impact.after) s("Saldo tetap ","Balance unchanged ")+s.money(impact.after)
                                    else s("Saldo ","Balance ")+s.money(impact.before)+" → "+s.money(impact.after),13,true,modifier=Modifier.testTag("csv-impact"))
                                if(impact.openingOffset!=0L) Label(s("Penyesuaian saldo awal ","Opening balance adjustment ")+s.money(impact.openingOffset,true),12,color=s.muted)
                            }
                            val duplicates=remember(preview){preview.rows.count{it.duplicate||it.issue==CsvRowIssue.DuplicateRef}}
                            val stats=listOf(Triple(s("Dipilih","Selected"),picked.size,s.green),
                                Triple(s("Duplikat","Duplicates"),duplicates,symbolColor(LajurGlyph.Clock)),
                                Triple(s("Tak valid","Invalid"),preview.invalid,if(preview.invalid>0)s.red else s.muted))
                            BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.caption)) {
                                if(fitsEntryRow(stats.map{it.first},12,(maxWidth.value-16f)/3f-20f))
                                    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                                        stats.forEach{(label,count,tone)->StatTile(label,count.toString(),tone,Modifier.weight(1f))}
                                    }
                                else Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                                    stats.forEach{(label,count,tone)->ValuePair(count.toString(),ink=tone){Label(label,13)}}
                                }
                            }
                            Label(if(wizard.format==ImportFormat.Ofx)s("Identitas OFX yang sudah tercatat diblokir. Kecocokan isi perlu diperiksa.","Known OFX identities are blocked. Similar content requires review.")else s("Baris serupa tidak dipilih otomatis.","Similar rows are skipped by default."),12,color=s.muted)
                        }}
                        if(flagged.isNotEmpty()) Action(if(flaggedOnly) s("Tampilkan semua baris","Show all rows")
                            else s("Perlu diperiksa · ","Review flagged · ")+flagged.size,
                            Modifier.fillMaxWidth().testTag("csv-flagged"),flaggedOnly,!session.saving){flaggedOnly=!flaggedOnly}
                        if(flaggedOnly) {
                            val hidden=picked.count{!it.duplicate}
                            Label(if(hidden>0)hidden.toString()+s(" baris terpilih di luar tampilan ini tetap diimpor.",
                                " selected rows outside this view will still be imported.")
                                else s("Semua pilihan terlihat.","All selected rows are visible."),12,color=s.muted,
                                modifier=Modifier.testTag("csv-hidden").semantics{liveRegion=LiveRegionMode.Polite})
                        }
                        RevealItem(1){CatalogGroup{
                            PanelList(Modifier.fillMaxWidth().heightIn(max=290.dp).testTag("csv-preview-list")){
                                itemsIndexed(rows,key={_,row->row.index}){i,row->
                                    if(i>0)SheetRule()
                                    val checked=row.index in selected
                                    val label=row.note.ifBlank{s("Baris ","Row ")+row.index}
                                    val subtitle=when{
                                        row.issue!=null->s("Baris ","Row ")+row.index+" · "+s.csvProblem(row.issue)
                                        row.duplicate->s("Kemungkinan duplikat","Potential duplicate")
                                        else->listOfNotNull(row.date?.let{s.day(it)+" "+it.year},ledger.catalog.payee(row.payeeId)?.name,
                                            row.categorySuggestion?.let{(if(row.enforceCategoryId!=null)s("Kategori: ","Category: ")else s("Saran: ","Hint: "))+ledger.categoryPath(it)}).joinToString(" · ")
                                    }
                                    CatalogRow(label,subtitle,row.amount,captionColor=when{row.issue!=null->s.red;row.duplicate->symbolColor(LajurGlyph.Clock);else->s.muted},mode=RowMode.Check(checked),modifier=Modifier.testTag("csv-row-"+row.index),
                                        open=if(row.issue==null&&!session.saving)({model.update{copy(csv=csv.copy(selected=if(checked)csv.selected-row.index else csv.selected+row.index))}})else null)
                                }
                            }
                        }}
                        Error()
                    },footer={
                        Action(if(session.saving)s("Mengimpor…","Importing…")else if(similar.isNotEmpty())s("Periksa transaksi serupa","Review similar entries") else s("Impor ","Import ")+picked.size+s(" transaksi"," transactions"),
                            Modifier.fillMaxWidth().testTag("csv-commit"),true,impact!=null&&picked.isNotEmpty()&&!session.saving){model.commitCsv()}
                    })
                    }
                }
                CsvStage.Done->{
                    val r=wizard.result?:return@CompositionLocalProvider
                    val target = ledger.accounts.firstOrNull { it.id == r.accountId }
                    FormWithPinnedAction(body = {
                        ImportStorageNotice(session,model)
                        RevealItem(0) {
                            Card(Modifier.testTag("csv-summary")) {
                                PanelHeading(LajurGlyph.Shield,s("Impor selesai","Import complete"))
                                Label(r.imported.toString()+s(" transaksi ditambahkan"," transactions added"),16,true)
                                Label(r.skipped.toString()+s(" dilewati · "," skipped · ")+r.invalid+s(" tidak valid"," invalid"),12,color=s.muted)
                            }
                        }
                        RevealItem(1) {
                            Card(Modifier.testTag("csv-balances")) {
                                if (target != null) {
                                    Row(verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(LajurSpacing.control)) {
                                        AccountMark(target,32.dp)
                                        Label(target.name,14,true,modifier=Modifier.weight(1f))
                                    }
                                    SheetRule()
                                }
                                ValuePair(s.money(r.before), size=15) { Label(s("Sebelum","Before"),13,color=s.muted) }
                                ValuePair(s.money(r.after), size=15) { Label(s("Sesudah","After"),13,color=s.muted) }
                                if (r.openingOffset != 0L) {
                                    Label(s("Penyesuaian saldo awal ","Opening balance adjustment ")+s.money(r.openingOffset,true),
                                        12,color=s.muted)
                                }
                            }
                        }
                    }, footer = {
                        RevealItem(2) {
                            Action(s("Buka jurnal","Open journal"),Modifier.fillMaxWidth().testTag("csv-journal"),true){
                                model.update{copy(panel=null,tab=Tab.Journal,csv=CsvWizard(),filter="",filters=JournalFilter(),offset=0)}
                            }
                        }
                    })
                }
            }
        }
    }
    StageIndicator(stage.ordinal,4,s.csvStage(stage))
    if(reduced)key(stage){StepContent(stage)}
    else AnimatedContent(stage,transitionSpec={ paneTransition() },label="CSV import step"){StepContent(it)}
}

@Composable internal fun CsvPasteProblem(value:CsvPaste){
    if(!value.refused)return
    val s=style
    Label(s("Teks terlalu panjang. Tempelan ditolak utuh. Pilih file CSV atau tempel teks lebih pendek.",
        "Paste too long. Nothing was pasted. Choose a CSV file or paste less text."),13,color=s.red,
        modifier=Modifier.testTag("paste-too-long").semantics{liveRegion=LiveRegionMode.Polite})
}

// At large type a choice brought into view can land flush against the
// viewport edge. Do not wash out the text or selected state there.
@Composable internal fun ImportChoiceForm(body:@Composable ColumnScope.()->Unit,footer:@Composable ()->Unit){
    val scale=androidx.compose.ui.platform.LocalDensity.current.fontScale
    ScrollableFormWithPinnedAction(rememberScrollState(),body,footer,fadeEdges=scale<=1.3f)
}

@Composable internal fun ImportDateExample(table:CsvTable,column:String?,choice:CsvDateOrder?,
    enabled:Boolean,csv:Boolean,change:(CsvDateOrder)->Unit){
    val s=style
    val sample=remember(table,column){table.localDateExample(column)}?:return
    Label(s("Urutan tanggal","Date order"),13,true)
    ImportDateOrder(choice,enabled,csv,change)
    val date=parseCsvDate(sample,choice)
    val text=when{
        choice==null -> s("Pilih cara membaca ","Choose how to read ")+sample
        date!=null -> sample+" → "+s.day(date)+" "+date.year
        else -> sample+s(" tidak valid. Periksa urutan tanggal."," is invalid. Check the date order.")
    }
    Label(text,13,true,when{choice==null->s.muted;date==null->s.red;else->s.green},
        Modifier.testTag("mapped-date").semantics{liveRegion=LiveRegionMode.Polite})
}

@Composable internal fun ImportDateOrder(choice:CsvDateOrder?,enabled:Boolean,csv:Boolean=false,change:(CsvDateOrder)->Unit): Unit = LajurSlot(UiPart.Selector) {
    val year=if(csv && !style.english)"TTTT" else "YYYY"
    val labels=listOf("DD/MM/"+year,"MM/DD/"+year)
    val orders=listOf(CsvDateOrder.DayFirst,CsvDateOrder.MonthFirst)
    val tags=if(csv)listOf("csv-date-day","csv-date-month") else orders.map{"date-order-"+it.name}
    ImportSelection(labels,tags,orders.indexOfFirst{it==choice},enabled){change(orders[it])}
}

@Composable internal fun DocumentAction(session:Session,model:LabModel,title:String,tag:String,
                                        primary:Boolean,available:Boolean=true){
    val s=style
    val pending=session.readingImport
    if(session.documentTimedOut)Label(s("File terlalu lama dibuka. Belum ada data yang masuk. Pilih ulang atau gunakan salinan di HP.",
        "Reading timed out. Nothing was imported. Choose again or use a local copy."),13,true,s.red,
        Modifier.testTag("document-timeout").semantics{liveRegion=LiveRegionMode.Polite})
    if(session.documentBusy)Label(s("Dua file masih tertahan. Tunggu sebentar lalu pilih ulang.",
        "Two reads are still blocked. Wait, then choose again."),13,true,s.red,
        Modifier.testTag("document-busy").semantics{liveRegion=LiveRegionMode.Polite})
    if(pending!=null && pending.panel==session.panel){
        PanelHeading(LajurGlyph.Clock,s("Membaca file…","Reading file…"),s("Belum ada data yang disimpan.","No data saved yet."),
            modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
        Action(s("Batalkan pembacaan","Cancel reading"),Modifier.fillMaxWidth().testTag("cancel-read"),true){
            model.cancelDocumentRead(pending)
        }
    }else Action(title,Modifier.fillMaxWidth().testTag(tag),primary,!session.saving && available){
        model.prepareImport(session.panel)
    }
}

@Composable internal fun ImportPicker(request:ImportRequest?,model:LabModel): Unit = LajurSlot(UiPart.Picker) {
    if(request==null)return@LajurSlot
    key(request.key){
        val picker=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){
            model.completeImport(request,it)
        }
        LaunchedEffect(request.key){
            if(model.state.value.importRequest===request && request.claimLaunch()){
                try{picker.launch(request.types())}catch(e:Exception){
                    if(e is java.util.concurrent.CancellationException)throw e
                    model.completeImport(request,null,launchFailed=true)
                }
            }
        }
    }
}
