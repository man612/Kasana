package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*

@kotlinx.serialization.Serializable
internal enum class NavigationStyle { Clear, Water }

@kotlinx.serialization.Serializable
internal enum class SheetCorners(val radius: Int) { Classic(28), Soft(36), Round(44) }

// Settings remain scoped to the disposable lab; only preferences with an actual
// consumer in native are selectable. Per-account default payment takes precedence.
@kotlinx.serialization.Serializable
internal data class GeneralPrefs(val defaultAccountId:String?=null,val defaultPayment:String?=null,val showUpcoming:Boolean=true,val lightweight:Boolean=false,
    val swipeTabs:Boolean=true, val accent:InterfaceAccent=InterfaceAccent.Blue,val payday:Int=1,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val availableCreditIds:Set<String> = emptySet(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val surfaceTone:SurfaceTone=SurfaceTone.Ink,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val navigationStyle:NavigationStyle=NavigationStyle.Clear,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val sheetCorners:SheetCorners=SheetCorners.Soft,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val insightTint:Boolean=true,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val leather:SurfaceTone=SurfaceTone.Classic,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val analysisView:FlowView=FlowView.Summary){
    init{require(payday in 1..28);require(defaultPayment==null||defaultPayment in payments)}
    fun source(ledger:Ledger):Account =
        ledger.activeManual().firstOrNull{it.id==defaultAccountId}?:ledger.activeManual().first()
    fun draft(ledger:Ledger,explicit:Account?=null):Draft{
        val account=explicit?.let{a->ledger.manualAccounts().single{it.id==a.id}}?:source(ledger)
        val selected=ledger.catalog.accounts[account.id]?.defaultPayment?:defaultPayment?:"bankTransfer"
        return ledger.begin(account).copy(payment=selected)
    }
}
internal fun upcomingRows(ledger:Ledger,visible:Boolean,filter:String,filters:JournalFilter):List<Entry> =
    if(!visible||filter.isNotBlank()||filters.active)emptyList() else ledger.planned
        .filter{it.date>ledger.asOf}.sortedWith(compareBy<Entry>{it.date}.thenBy{it.time})

@Composable internal fun GeneralPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val prefs=session.general
    var accountsOpen by remember{mutableStateOf(false)}
    var paymentsOpen by remember{mutableStateOf(false)}
    androidx.activity.compose.BackHandler(accountsOpen || paymentsOpen){accountsOpen=false;paymentsOpen=false}
    val source=ledger.activeManual().firstOrNull{it.id==prefs.defaultAccountId}
    // The new wallet links straight here. Keep storage above the fold,
    // including at 150% text, without changing the sample settings order.
    val storageFirst = session.startedEmpty && ledger.entries.isEmpty()
    val commit = rememberCommitStatus(model)
    if (storageFirst) RevealItem(0) { Card { LocalStoragePanel(model.storage, commit) } }
    RevealItem(if (storageFirst) 1 else 0){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
        Label(s("Pilihan transaksi","Transaction defaults"),13,true,s.muted)
        CatalogGroup{
            CatalogRow(s("Rekening bawaan","Default account"),source?.name?:s("Otomatis","Automatic"),account=source,glyph=LajurGlyph.Wallet,
                modifier=Modifier.testTag("general-account"),mode=RowMode.Disclosure(accountsOpen),open={accountsOpen=!accountsOpen;paymentsOpen=false})
            MotionVisibility(accountsOpen,follow=true) {
                CatalogGroup(picker=true, radioGroup=true){
                    SheetRule()
                    CatalogRow(s("Otomatis","Automatic"),mode=RowMode.Radio(source==null),modifier=Modifier.testTag("general-account-auto"),open={
                        model.update{copy(general=general.copy(defaultAccountId=null))};accountsOpen=false
                    })
                    ledger.activeManual().forEach{a->
                        SheetRule();CatalogRow(a.name,s.accountKind(ledger.catalog.accounts[a.id]?.kind),mode=RowMode.Radio(source?.id==a.id),
                            account=a,modifier=Modifier.testTag("general-account-"+a.id),open={model.update{copy(general=general.copy(defaultAccountId=a.id))};accountsOpen=false})
                    }
                }
            }
            SheetRule()
            CatalogRow(s("Metode pembayaran","Default payment"),prefs.defaultPayment?.let{s.payment(it)}?:s("Otomatis","Automatic"),
                glyph=LajurGlyph.Transfer,modifier=Modifier.testTag("general-payment"),mode=RowMode.Disclosure(paymentsOpen),open={paymentsOpen=!paymentsOpen;accountsOpen=false})
            MotionVisibility(paymentsOpen,follow=true) {
                CatalogGroup(picker=true, radioGroup=true){
                    SheetRule();CatalogRow(s("Otomatis","Automatic"),mode=RowMode.Radio(prefs.defaultPayment==null),modifier=Modifier.testTag("general-payment-auto"),open={
                        model.update{copy(general=general.copy(defaultPayment=null))};paymentsOpen=false
                    })
                    payments.forEach{payment->
                        SheetRule();CatalogRow(s.payment(payment),mode=RowMode.Radio(payment==prefs.defaultPayment),
                            modifier=Modifier.testTag("general-payment-"+payment),open={model.update{copy(general=general.copy(defaultPayment=payment))};paymentsOpen=false})
                    }
                }
            }
        }
        Label(s("Metode rekening diutamakan.","Account settings take priority."),12,color=s.muted,
            modifier=Modifier.padding(start=4.dp,end=4.dp,bottom=8.dp))
    }}
    RevealItem(1){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.content)){
        Label(s("Tampilan","Display"),13,true,s.muted)
        CatalogGroup{
            Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                Badge(LajurGlyph.Calendar,symbolColor(LajurGlyph.Calendar))
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))){
                    Label(s("Transaksi mendatang","Upcoming transactions"),14,true)
                    Label(s("Tampilkan rencana di Jurnal.","Show the planned summary in the journal."),12,color=s.muted)
                }
                SmallToggle(prefs.showUpcoming,true,"general-upcoming",s("Transaksi mendatang","Upcoming transactions")){model.update{copy(general=general.copy(showUpcoming=!general.showUpcoming))}}
            }
        }
    }}
    RevealItem(2) { CatalogGroup {
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=14.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
            Badge(LajurGlyph.Spark,symbolColor(LajurGlyph.Spark))
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))) {
                Label(s("Mode ringan","Lightweight mode"),14,true)
                Label(s("Kurangi gerakan dan efek kaca.",
                    "Reduce motion and use solid panels without glass effects."),12,color=s.muted)
            }
            SmallToggle(prefs.lightweight,true,"general-lightweight",s("Mode ringan","Lightweight mode")) {
                model.update { copy(general=general.copy(lightweight=!general.lightweight)) }
            }
        }
    } }
    if (!storageFirst) RevealItem(3) { Card { LocalStoragePanel(model.storage, commit) } }
    if (!session.startedEmpty && commit == DiskStatus.Off) {
        var leaving by remember(ledger) { mutableStateOf(false) }
        Card {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.content)) {
                Label(s("Buku contoh", "Sample book"), 17, true, modifier = Modifier.semantics { heading() })
                Label(if (leaving) s("Perubahan pada contoh akan hilang. Lanjutkan ke halaman awal?",
                    "Your sample edits will be lost. Return to the start screen?")
                    else s("Saldo dan riwayat contoh terpisah dari buku baru.",
                        "Sample balances and history stay separate from a new book."), 14, color = s.muted)
                if (leaving) {
                    Action(s("Tetap di contoh", "Keep exploring"), Modifier.fillMaxWidth().testTag("demo-stay")) {
                        leaving = false
                    }
                    IntentAction(s("Akhiri sesi contoh", "End sample session"),
                        Modifier.fillMaxWidth().testTag("demo-end"), ActionIntent.Destructive, true) {
                        model.leaveTemporarySample(ledger)
                    }
                } else Action(s("Kembali ke awal", "Return to start"),
                    Modifier.fillMaxWidth().testTag("demo-leave")) { leaving = true }
            }
        }
    }
    PayCycleSettings(session,ledger,model)
    RevealItem(4) {
        Column {
            BalanceCheckPanel(ledger)
            Spacer(Modifier.fillMaxWidth().height(10.dp).testTag("general-end"))
        }
    }
}

@Composable
internal fun LocalStoragePanel(storage: BookPersistence, current: DiskStatus? = null) {
    val s = style
    val actual by storage.state.collectAsState()
    val status = current ?: actual
    var confirming by remember(status) { mutableStateOf(false) }
    val off = status == DiskStatus.Off
    val busy = status == DiskStatus.Saving || status == DiskStatus.Removing
    // Measure the full disclosure before the sheet scrolls its actions into view.
    val panel = Modifier.fillMaxWidth()
    Column(if (confirming) panel else panel.resizeForContent(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.content)) {
        PanelHeading(LajurGlyph.Box,s("Penyimpanan perangkat", "Device storage"),
            when(status) {
                DiskStatus.Off -> s("Sesi sementara", "Temporary session")
                DiskStatus.Saved -> s("Salinan lokal aktif", "On-device saving enabled")
                else -> null
            })
        Label(when(status) {
            DiskStatus.Off -> s("Catatan hilang saat sesi berakhir. Simpan di HP ini agar bisa dibuka lagi.",
                "Test data is lost when the app process ends. Enable saving to keep it on this device.")
            DiskStatus.Changed -> s("Salinan lokal belum bisa dipastikan. Simpan otomatis dan penghapusan dihentikan.",
                "The device copy is unverified. Autosave and deletion have stopped.")
            DiskStatus.Saving -> s("Menyimpan di perangkat…", "Saving on device…")
            DiskStatus.Saved -> s("Tersimpan di perangkat ini. Tidak disinkronkan ke server.",
                "Saved on this device. No server sync.")
            DiskStatus.ReadFailed -> s("Data lokal tidak bisa dibuka. Sesi sementara tidak akan menimpanya.",
                "Local data cannot be opened. This temporary session will not overwrite it.")
            DiskStatus.WriteFailed -> s("Perubahan terbaru belum tersimpan. Coba lagi.", "Latest changes are unsaved. Retry.")
            DiskStatus.Removing -> s("Menghapus salinan lokal…", "Removing device copy…")
            DiskStatus.DeleteFailed -> s("Salinan lama masih ada. Simpan otomatis berhenti.", "The previous copy remains. Autosave has stopped.")
        }, 13, color=if(status.name.endsWith("Failed") || status==DiskStatus.Changed) s.red else s.muted,
            modifier=Modifier.testTag("storage-status").semantics { liveRegion = LiveRegionMode.Polite })
        if (status == DiskStatus.Changed || status == DiskStatus.ReadFailed) {
            Hairline()
            Label(s("Jaga catatan sesi ini","Protect this session"),14,true)
            Label(s("Salin perubahan penting sebelum menutup aplikasi. Jangan hapus data aplikasi atau instal ulang.",
                "Keep a separate record of important changes before closing. Do not clear app data or reinstall."),
                13,color=s.muted,modifier=Modifier.testTag("storage-protect"))
            return@Column
        }
        if (status == DiskStatus.WriteFailed) Action(s("Coba simpan lagi","Retry save"),
            Modifier.fillMaxWidth(),onClick=storage::enable)
        if (!busy && !confirming && status != DiskStatus.WriteFailed) {
            Action(if (off) s("Simpan di HP ini","Save on this device")
                else s("Hapus salinan lokal","Remove device copy"),
                Modifier.fillMaxWidth().testTag("storage-choice")) { confirming=true }
        } else if (confirming) {
            Hairline()
            Label(if(off) s("Simpan transaksi, impor, template, sampah, dan pengaturan secara terenkripsi. Draf tidak disimpan. Gunakan data contoh saja.",
                "Encrypt transactions, imports, templates, trash and settings on this device. Drafts are excluded. Use sample data only.")
                else s("Hapus data tersimpan dan matikan simpan otomatis? Sesi saat ini tetap terbuka.",
                    "Delete stored data and turn off autosave? The current session stays open."),14)
            val request = remember { BringIntoViewRequester() }
            var actions by remember { mutableStateOf(IntSize.Zero) }
            val gutter = with(LocalDensity.current) { 32.dp.toPx() }
            LaunchedEffect(actions, gutter) {
                if (actions.height > 0) {
                    // Include the sheet's bottom fade without changing the hit boxes.
                    request.bringIntoView(Rect(0f, 0f, actions.width.toFloat(), actions.height + gutter))
                }
            }
            Column(Modifier.fillMaxWidth().bringIntoViewRequester(request).onSizeChanged { actions = it },
                verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("storage-cancel")) { confirming=false }
                IntentAction(if (off) s("Aktifkan","Enable") else s("Hapus salinan lokal","Delete local copy"),
                    Modifier.fillMaxWidth().testTag("storage-confirm"),
                    if(off) ActionIntent.Primary else ActionIntent.Destructive,true) {
                    confirming=false
                    if(off) storage.enable() else storage.remove()
                }
            }
        }
    }
}
