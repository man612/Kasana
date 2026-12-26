package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@Composable internal fun OptimizationPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    fun resetTo(panel:Panel)=model.update{copy(panel=panel,optimizeSelection=emptySet(),optimizeKeep=null,optimizeMerge=false,optimizeEvent=null,
        optimizeQuery="",optimizeTab=0,optimizeScan=null,optimizeError=false)}
    fun pick(id:String)=model.update{
        copy(optimizeSelection=if(id in optimizeSelection)optimizeSelection-id else if(optimizeSelection.size<100)optimizeSelection+id else optimizeSelection)
    }
    when(session.panel){
        Panel.Optimizations->{
            if (session.pickingHistory) {
                val focus=androidx.compose.ui.platform.LocalFocusManager.current
                val rules=ledger.catalog.automations
                var query by remember { mutableStateOf("") }
                val matches=rules.filter { it.name.contains(query.trim(),ignoreCase=true) }
                Card {
                    Label(s("Pilih satu aturan","Pick one rule"),18,true)
                    Label(s("Periksa perubahan satu per satu sebelum menerapkannya ke riwayat.",
                        "Review each change before updating past records."),13,color=s.muted)
                    if (rules.isEmpty()) Label(s("Belum ada aturan.","No rules yet."),14,true)
                    else Field(query,s("Cari aturan","Search rules"),"opt-rule-search") { query=it.take(80) }
                }
                if (matches.isNotEmpty()) CatalogGroup {
                    matches.forEachIndexed { i,r ->
                        if (i>0) SheetRule()
                        val valid=ledger.validRule(r)
                        key(r.id) {
                            Column(Modifier.fillMaxWidth().padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                                Label(r.name,15,true)
                                Label(if (valid) r.conditions.size.toString()+s(" kondisi · "," conditions · ")+
                                    r.actions.size+s(" tindakan"," actions") else s("Periksa isi aturan.","Review the rule first."),
                                    13,color=s.muted)
                                Action(s("Periksa perubahan","Review changes"),Modifier.fillMaxWidth().testTag("opt-rule-"+r.id),
                                    enabled=valid && !session.saving) {
                                    focus.clearFocus()
                                    model.reviewHistory(ledger,Panel.Optimizations,r.id)
                                }
                            }
                        }
                    }
                } else if (rules.isNotEmpty()) Label(s("Aturan tidak ditemukan.","No matching rules."),14,color=s.muted)
                Action(s("Kelola aturan","Manage rules"),Modifier.fillMaxWidth().testTag("opt-manage")) {
                    model.update {
                        if (panel!=Panel.Optimizations || !pickingHistory) this
                        else copy(panel=Panel.Automations,feature=FeatureRoute.Optimizations,pickingHistory=false,autoResult=null,autoAppliedBook=null)
                    }
                }
                Action(s("Kembali ke optimasi","Back to tools"),Modifier.fillMaxWidth().testTag("opt-return")){
                    model.update{if (panel==Panel.Optimizations && pickingHistory) back() else this}
                }
            } else {
                val state=session.aiConfiguration.resolve(id.lajur.mobile.AiFeature.Categorization)
                val status=when(state) {
                    id.lajur.mobile.AiResolution.Unserved -> s("Profil uji belum diatur","No test profile")
                    is id.lajur.mobile.AiResolution.AllConnectionsDown -> s("Semua profil uji gagal","All test profiles are down")
                    else -> s("Simulasi lokal · tanpa jaringan","Local simulation · offline")
                }
                RevealItem(0){CatalogGroup{
                    PanelHeading(LajurGlyph.Scan,s("Periksa jurnal","Review journal"),modifier=Modifier.padding(horizontal=14.dp,vertical=8.dp))
                    CatalogRow(s("Deteksi transfer","Transfer detection"),s("Pasangkan arus keluar dan masuk","Pair outgoing and incoming records"),
                        glyph=LajurGlyph.Transfer,modifier=Modifier.testTag("opt-transfers"),open={resetTo(Panel.TransferScan)})
                    SheetRule()
                    CatalogRow(s("Rekonsiliasi","Reconciliation"),s("Telaah duplikat, hapus atau pulihkan","Review duplicates, remove or restore"),
                        glyph=LajurGlyph.List,modifier=Modifier.testTag("opt-reconcile"),open={resetTo(Panel.Reconciliation)})
                }}
                RevealItem(1){CatalogGroup{
                    PanelHeading(LajurGlyph.Sliders,s("Atur kategori dan aturan","Categories and rules"),modifier=Modifier.padding(horizontal=14.dp,vertical=8.dp))
                    if (!session.freeBeta) {
                        CatalogRow(s("Kategorisasi AI","AI categorization"),status,glyph=LajurGlyph.Spark,
                            modifier=Modifier.testTag("opt-ai-cat"),open={resetTo(Panel.AiCategorization)})
                        SheetRule()
                    }
                    CatalogRow(s("Terapkan aturan","Apply rules"),s("Periksa perubahan pada transaksi lama","Review changes to earlier records"),
                        glyph=LajurGlyph.Gear,modifier=Modifier.testTag("opt-auto"),open={model.update{
                            if(panel!=Panel.Optimizations)this else copy(pickingHistory=true,feature=FeatureRoute.Optimizations)
                        }})
                }}
                var help by remember { mutableStateOf(false) }
                Action(s("Cara kerja optimasi","How the tools work"),Modifier.fillMaxWidth().testTag("opt-help")){help=!help}
                if (help) Card {
                    Label(s("Periksa tanggal, rekening, dan nominal sebelum memasangkan transfer atau menghapus duplikat.",
                        "Check dates, accounts and amounts before pairing transfers or removing duplicates."),14)
                    Label(s("Aturan hanya menyentuh transaksi impor yang memenuhi syarat. Transaksi manual dan transfer tetap utuh. Simulasi AI tidak mengirim data.",
                        "Rules only affect eligible imported records. Manual entries and transfers are preserved. The AI exercise sends no data."),14)
                }
            }
        }
        Panel.Reconciliation->{
            val eligible=remember(ledger){ledger.entries.filter{ledger.optimizationEligible(it)}}
            val duplicates=if(session.optimizeTab==0) remember(eligible){duplicateGroups(eligible)} else emptyList()
            val shown=remember(eligible,session.optimizeQuery){eligible.filter{e->e.note.contains(session.optimizeQuery,true)||e.account.name.contains(session.optimizeQuery,true)||e.category.name.contains(session.optimizeQuery,true)}}
            FormWithPinnedAction({
                Row(horizontalArrangement=Arrangement.spacedBy(4.dp)){
                    listOf(s("Duplikat","Duplicates"),s("Transaksi","Records"),s("Riwayat","History")).forEachIndexed{i,title->
                        Action(title,Modifier.weight(1f).testTag("reconcile-tab-"+i),session.optimizeTab==i){
                            model.update{copy(optimizeTab=i,optimizeSelection=emptySet(),optimizeKeep=null,optimizeQuery="",optimizeError=false)}
                        }
                    }
                }
                when(session.optimizeTab){
                    0->{
                        if(duplicates.isNotEmpty()) PanelHeading(LajurGlyph.Layers,
                            duplicates.size.toString()+s(" kelompok perlu diperiksa"," groups to review"))
                        Label(s("Kecocokan persis: akun, tanggal, nominal dan catatan. Selalu periksa sebelum menghapus.","Exact account, date, amount and note matches. Always review before removing."),12,color=s.muted)
                        if(duplicates.isEmpty())Card{Label(s("Tidak ada duplikat yang cocok","No exact duplicates"),16,true)}
                        duplicates.forEachIndexed{i,group->key(group.rows.first().id){Card{
                            CatalogRow(group.rows.first().note.ifBlank{group.rows.first().category.name},
                                group.rows.size.toString()+s(" transaksi · "," records · ")+group.rows.first().account.name+" · "+s.day(group.rows.first().date),group.rows.first().signed)
                            Action(s("Bandingkan dan pilih","Compare and choose"),Modifier.fillMaxWidth().testTag("reconcile-group-"+i)){
                                model.update{copy(panel=Panel.ReconcileConfirm,optimizeSelection=group.rows.map{it.id}.toSet(),optimizeKeep=null,optimizeMerge=true,optimizeError=false)}
                            }
                        }}}
                    }
                    1->{
                        Field(session.optimizeQuery,s("Cari transaksi","Search transactions"),"reconcile-search"){v->model.update{copy(optimizeQuery=v.take(100),optimizeSelection=emptySet())}}
                        Label(s("Transaksi tertaut, transfer, split dan koreksi saldo tidak dapat direkonsiliasi di lab.","Linked, transfer, split and balance adjustment records are excluded in the lab."),12,color=s.muted)
                        CatalogGroup{PanelList(Modifier.fillMaxWidth().heightIn(max=440.dp)){
                            itemsIndexed(shown,key={_,e->e.id}){i,e->
                                if(i>0)SheetRule()
                                CatalogRow(e.note.ifBlank{e.category.name},s.day(e.date)+" · "+e.account.name,e.signed,
                                    selected=e.id in session.optimizeSelection,multiple=true,modifier=Modifier.testTag("reconcile-row-"+e.id),open={pick(e.id)})
                            }
                        }}
                        if(shown.isEmpty())Label(s("Tidak ada transaksi","No records"),13,color=s.muted)
                    }
                    2->{
                        val events=ledger.catalog.reconciliation.asReversed()
                        if(events.isEmpty())Card{Label(s("Belum ada riwayat","No history yet"),16,true)}
                        events.forEach{event->key(event.id){Card{
                            Label((if(event.kept==null)s("Hapus","Remove")else s("Gabung","Merge"))+" · "+s.day(event.date),15,true)
                            ledger.entries.firstOrNull{it.id==event.kept}?.let{CatalogRow(it.note.ifBlank{it.category.name},s("Dipertahankan","Kept"),it.signed)}
                            ledger.deleted.flatMap{it.entries}.filter{it.id in event.removed}.forEach{CatalogRow(it.note.ifBlank{it.category.name},s("Di sampah","In trash"),it.signed)}
                            if(ledger.canRestoreReconcile(event))Action(s("Pulihkan ","Restore ")+event.removed.size,Modifier.fillMaxWidth().testTag("reconcile-restore-"+event.id)){
                                model.update{copy(panel=Panel.ReconcileRestore,optimizeEvent=event.id,optimizeError=false)}
                            }else Label(s("Sebagian transaksi sudah dipulihkan atau dihapus permanen melalui Sampah.","Some records were restored or permanently deleted via Trash."),12,color=s.muted)
                        }}}
                    }
                }
                Label(s("Status pending dan pemeriksaan bank memerlukan koneksi asli.","Pending records and bank checks require a real connection."),12,color=s.muted)
            },{
                if(session.optimizeTab==1)Action(s("Periksa ","Review ")+session.optimizeSelection.size,Modifier.fillMaxWidth().testTag("reconcile-review"),true,session.optimizeSelection.isNotEmpty()){
                    model.update{copy(panel=Panel.ReconcileConfirm,optimizeKeep=null,optimizeMerge=false,optimizeError=false)}
                }
            })
        }
        Panel.ReconcileConfirm->{
            val rows=ledger.entries.filter{it.id in session.optimizeSelection}
            val removals=if(session.optimizeMerge&&session.optimizeKeep==null)emptyList()else rows.filterNot{it.id==session.optimizeKeep}
            FormWithPinnedAction({
                PanelHeading(LajurGlyph.Checklist,if(!session.optimizeMerge)s("Pindahkan ke sampah","Move to trash")else s("Pilih transaksi yang dipertahankan","Choose the transaction to keep"))
                CatalogGroup{PanelList(Modifier.fillMaxWidth().heightIn(max=360.dp)){
                    itemsIndexed(rows,key={_,e->e.id}){i,e->
                        if(i>0)SheetRule()
                        CatalogRow(e.note.ifBlank{e.category.name},s.day(e.date)+" · "+e.account.name+" · "+e.category.name,e.signed,
                            selected=if(session.optimizeMerge)e.id==session.optimizeKeep else null,
                            modifier=Modifier.testTag("reconcile-keep-"+e.id),
                            open=if(session.optimizeMerge)({model.update{copy(optimizeKeep=e.id)}})else null)
                    }
                }}
                Card{
                    Label(s("Dampak saldo","Balance impact"),15,true)
                    if(session.optimizeMerge&&session.optimizeKeep==null)Label(s("Pilih satu transaksi untuk dipertahankan.","Select one record to keep."),13,color=s.muted)
                    for((account,impact) in ledger.reconciliationImpact(removals)){
                        CatalogRow(account.name,s("Saldo setelah ","New balance ")+s.grossMoney(impact.second),account=account)
                        Label(s("Perubahan ","Change ")+s.grossMoney(impact.first),13,true)
                    }
                    if(removals.isNotEmpty()){
                        val affected=removals.groupBy{java.time.YearMonth.from(it.date)}
                        for((month,items) in affected.toSortedMap())CatalogRow(s.month(month),
                            s("Perubahan arus kas ","Cash flow impact ")+s.grossMoney(-items.sumOf{it.signed.toBigInteger()}))
                    }
                    Label(s("Baris akan masuk Sampah. Jika ternyata bukan duplikat, pulihkan melalui riwayat.","Records move to Trash. If they were not duplicates, restore from history."),12,color=s.muted)
                }
                if(session.optimizeError)Label(s("Pilihan berubah atau tidak lagi aman.","Selection changed or is no longer safe."),13,color=s.red)
            },{
                IntentAction(s("Hapus ","Remove ")+removals.size,Modifier.fillMaxWidth().testTag("reconcile-confirm"),ActionIntent.Destructive,!session.saving&&removals.isNotEmpty()){model.commitOptimization()}
            })
        }
        Panel.ReconcileRestore->{
            val event=ledger.catalog.reconciliation.firstOrNull{it.id==session.optimizeEvent}?:return
            Confirmation(s("Pulihkan transaksi?","Restore records?"),event.removed.size.toString()+s(" transaksi akan kembali ke jurnal dan saldo kembali diperhitungkan."," records will return to the journal and balances will be recalculated."),
                s("Batal","Cancel"),s("Pulihkan","Restore"),"reconcile-restore-confirm",!session.saving&&ledger.canRestoreReconcile(event),session.optimizeError,{model.update{back()}},ActionIntent.Primary,
                subject=ledger.deleted.asSequence().flatMap{it.entries.asSequence()}.filter{it.id in event.removed}
                    .map{it.account.name}.distinct().joinToString(" · "),symbol=LajurGlyph.Clock){model.commitOptimization()}
        }
        Panel.TransferScan->FormWithPinnedAction({
            val result = session.optimizeScan
            var source by rememberReading("OptimizationPanel.source"){mutableStateOf(result?.source)}
            var destination by rememberReading("OptimizationPanel.destination"){mutableStateOf(result?.destination)}
            var since by rememberReading("OptimizationPanel.since"){mutableStateOf(result?.from?.toString().orEmpty())}
            var until by rememberReading("OptimizationPanel.until"){mutableStateOf(result?.through?.toString().orEmpty())}
            val from=runCatching{java.time.LocalDate.parse(since)}.getOrNull()
            val through=runCatching{java.time.LocalDate.parse(until)}.getOrNull()
            val valid=(since.isEmpty() || from!=null) && (until.isEmpty() || through!=null) &&
                (from==null || through==null || from<=through)
            val range=listOf(since.ifEmpty{"…"},until.ifEmpty{"…"}).joinToString(" – ")
            val route = if(source==null && destination==null) "" else listOf(source,destination).joinToString(" → "){id->
                ledger.accounts.firstOrNull{it.id==id}?.name ?: s("Semua","All")
            }
            val scope=route.ifEmpty{s("Rekening dan tanggal","Accounts and dates")}+
                (if(since.isEmpty() && until.isEmpty())"" else " · "+range)
            InsightFold("transfer-scope",scope){
                for(outgoing in listOf(true,false)){
                    val chosen=if(outgoing)source else destination
                    Label(if(outgoing)s("Keluar dari","From")else s("Masuk ke","To"),14,true)
                    fun select(id:String?){
                        if(outgoing)source=id else destination=id
                        model.update{copy(optimizeScan=null,optimizeError=false)}
                    }
                    CatalogRow(s("Semua rekening","All accounts"),selected=chosen==null,open=if(!session.saving)({select(null)})else null)
                    for(a in ledger.manualAccounts())if(a.id!=(if(outgoing)destination else source))
                        CatalogRow(a.name,selected=chosen==a.id,modifier=Modifier.testTag("scan-"+outgoing+"-"+a.id),
                            open=if(!session.saving)({select(a.id)})else null)
                }
                Label(s("Tanggal transaksi · TTTT-BB-HH","Transaction dates · YYYY-MM-DD"),14)
                Field(since,s("Dari","From"),"scan-since"){if(!session.saving){since=it.trim().take(10);model.update{copy(optimizeScan=null)}}}
                Field(until,s("Sampai","Through"),"scan-until"){if(!session.saving){until=it.trim().take(10);model.update{copy(optimizeScan=null)}}}
                Label(s("Maksimal 5.000 catatan sesuai pilihan dan 200 pasangan.","Up to 5,000 matching records and 200 pairs."),13,color=s.muted)
            }
            Card{
                Label(s("Cari transfer antar akun","Find transfers between accounts"),16,true)
                Label(s("Pasangan dengan tanggal dan nominal IDR yang sama, arah berlawanan, akun berbeda. Tidak ada tautan otomatis.","Exact same date and IDR amount, opposite directions, different accounts. Never auto-linked."),12,color=s.muted)
                Action(if(session.saving)s("Memeriksa…","Scanning…")else s("Pindai transaksi","Scan records"),Modifier.fillMaxWidth().testTag("transfer-scan"),true,!session.saving && valid){model.scanTransfers(source,destination,from,through)}
                if(!valid)Label(s("Periksa rentang tanggal.","Check the date range."),13,color=s.red)
            }
            result?.let { scan ->
                val candidates = scan.candidates
                val skipped = scan.skipped
                fun skip(ids: Set<String>) = model.update {
                    if (panel == Panel.TransferScan && optimizeScan === scan)
                        copy(optimizeScan = scan.copy(skipped = ids)) else this
                }
                val matches = remember(scan) { candidates.filter { it.outgoing.id !in skipped } }
                Label(matches.size.toString()+s(" kemungkinan pasangan"," possible pairs"),14,true)
                if(skipped.isNotEmpty())Action(s("Tampilkan yang dilewati","Show skipped"),Modifier.fillMaxWidth().testTag("scan-reset-skipped")){skip(emptySet())}
                if(candidates.isEmpty())Label(s("Tidak ditemukan pasangan yang memenuhi kriteria.","No qualifying pairs found."),13,color=s.muted)
                @Composable fun matchRow(i:Int,c:TransferCandidate){
                    if(i>0)SheetRule()
                    CatalogRow(c.outgoing.account.name+" → "+c.incoming.account.name,s.day(c.outgoing.date)+" · "+c.outgoing.note,c.incoming.signed,
                        modifier=Modifier.testTag("transfer-pair-"+i), open = {
                            model.update {
                                if (panel == Panel.TransferScan && optimizeScan === scan)
                                    copy(panel = Panel.TransferConfirm,
                                        optimizeSelection = setOf(c.outgoing.id, c.incoming.id), optimizeError = false)
                                else this
                            }
                        })
                    Action(s("Lewati transaksi keluar ini","Skip this outgoing record"),Modifier.fillMaxWidth().testTag("scan-skip-"+i)){
                        skip(skipped + c.outgoing.id)
                    }
                }
                if(matches.isNotEmpty())CatalogGroup{
                    if(matches.size<=3)Column{
                        for((i,c) in matches.withIndex())matchRow(i,c)
                    }else PanelList(Modifier.fillMaxWidth().heightIn(max=480.dp)){
                        itemsIndexed(matches,key={_,c->c.outgoing.id.length.toString()+":"+c.outgoing.id+c.incoming.id}){i,c->
                            matchRow(i,c)
                        }
                    }
                }
            }
            if(session.optimizeError)Label(s("Pemindaian gagal.","Scan failed."),13,color=s.red)
        },{})
        Panel.TransferConfirm->{
            val c = session.optimizeScan?.selected(session.optimizeSelection) ?: return
            CatalogGroup {
                Label(s.day(c.outgoing.date) + " " + c.outgoing.date.year, 14, true, color = s.muted,
                    modifier = Modifier.padding(start = LajurSpacing.inset, top = LajurSpacing.inset,
                        end = LajurSpacing.inset))
                // When the value moves below the details it gets the full line, including
                // the space used by the account mark on the previous line.
                @Composable fun leg(entry: Entry) {
                    ValuePair(s.money(entry.signed), Modifier.fillMaxWidth()
                        .padding(LajurSpacing.item), size = 14) {
                        Row(verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
                            AccountMark(entry.account, 30.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                                Label(entry.account.name, 15, true)
                                if (entry.note.isNotBlank()) Label(entry.note, 13, color = s.muted)
                            }
                        }
                    }
                }
                leg(c.outgoing)
                SheetRule()
                leg(c.incoming)
            }
            Confirmation(s("Tautkan sebagai transfer?","Link as transfer?"),
                s("Saldo kedua rekening tetap. Kedua transaksi ini tidak lagi dihitung sebagai pemasukan dan pengeluaran.","Both balances stay the same. These records will no longer count as income or expenses."),
                s("Batal","Cancel"),s("Tautkan","Link"),"transfer-confirm", !session.saving, session.optimizeError,
                { model.update { back() } }, ActionIntent.Primary,
                symbol = LajurGlyph.Transfer, failureMessage = s("Transfer gagal ditautkan.", "Could not link the transfer.")) { model.commitOptimization() }
        }
        else->Unit
    }
}
