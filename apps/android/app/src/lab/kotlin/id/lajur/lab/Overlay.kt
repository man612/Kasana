package id.lajur.lab

import id.lajur.mobile.BalanceTrial
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

private fun Style.title(panel: Panel): String = when (panel) {
    Panel.Directory -> "Lajur."
    Panel.Security -> invoke("Keamanan","Security")
    Panel.SecurityMethods -> invoke("Metode masuk","Login methods")
    Panel.SecuritySessions -> invoke("Sesi aktif","Active sessions")
    Panel.SecurityPassword -> invoke("Kata sandi","Password")
    Panel.SecurityDanger -> invoke("Zona berbahaya","Danger zone")
    Panel.AiSettings -> invoke("Pengaturan AI","AI settings")
    Panel.AiModels -> invoke("Model AI","AI models")
    Panel.AiFeatures -> invoke("Fitur AI","AI features")
    Panel.AiCategorization -> invoke("Kategorisasi AI","AI categorization")
    Panel.AiConnectedApps -> invoke("Aplikasi terhubung","Connected apps")
    Panel.OAuthConsent -> invoke("Persetujuan akses","Access consent")
    Panel.OAuthCallbackLab -> invoke("Callback OAuth","OAuth callback")
    Panel.SharedWithMe -> invoke("Berbagi dengan saya","Shared with me")
    Panel.Household -> invoke("Rumah tangga","Household")
    Panel.Trend -> invoke("Detail tren", "Explore trend")
    Panel.Bills -> invoke("Jadwal pembayaran", "Payment schedule")
    Panel.BillDetail -> invoke("Detail biaya berulang","Recurring payment details")
    Panel.BillCreate -> invoke("Tambah biaya berulang","Add recurring payment")
    Panel.BillEdit -> invoke("Ubah biaya berulang","Edit recurring payment")
    Panel.BillPay -> invoke("Tandai lunas","Mark paid")
    Panel.BillSkip -> invoke("Lewati periode?","Skip period?")
    Panel.BillDelete -> invoke("Hapus jadwal?","Delete schedule?")
    Panel.Receipt -> invoke("Detail transaksi", "Transaction details")
    Panel.Editor -> invoke("Tambah transaksi", "Add transaction")
    Panel.Templates -> invoke("Template transaksi","Transaction templates")
    Panel.TemplateEditor -> invoke("Atur template","Manage template")
    Panel.TemplateField -> invoke("Pilih detail template","Choose template detail")
    Panel.TemplateDiscard -> invoke("Buang perubahan template?","Discard template changes?")
    Panel.TemplateDelete -> invoke("Hapus template?","Delete template?")
    Panel.TemplateApply -> invoke("Ganti isi draf?","Replace draft fields?")
    Panel.Duplicate -> invoke("Duplikat transaksi?","Duplicate transaction?")
    Panel.OptionalDraftRemove -> invoke("Hapus rincian draf?","Remove draft detail?")
    Panel.Source -> invoke("Pilih rekening", "Account")
    Panel.Destination -> invoke("Tujuan", "Destination")
    Panel.Category -> invoke("Kategori", "Category")
    Panel.Payment -> invoke("Pembayaran", "Payment")
    Panel.Discard -> invoke("Buang draf?", "Discard draft?")
    Panel.Lab -> invoke("Laboratorium desain", "Design Lab")
    Panel.Trial -> invoke("Simulasi saldo", "Balance trial")
    Panel.DatePicker -> invoke("Tanggal transaksi", "Transaction date")
    Panel.Payee -> invoke("Penerima / pengirim", "Payee / payer")
    Panel.Tags -> invoke("Pilih tag", "Select tags")
    Panel.Split -> invoke("Pecah kategori", "Split categories")
    Panel.Delete -> invoke("Hapus transaksi?", "Delete transaction?")
    Panel.Batch -> invoke("Edit beberapa transaksi","Edit transactions")
    Panel.Filters -> invoke("Filter jurnal", "Journal filters")
    Panel.Planned -> invoke("Transaksi terencana", "Planned records")
    Panel.CsvHistory -> invoke("Riwayat impor","Import history")
    Panel.CsvBatchDetail -> invoke("Detail batch","Batch detail")
    Panel.CsvBatchDelete -> invoke("Hapus batch impor?","Delete import batch?")
    Panel.DataImport -> invoke("Impor data","Import data")
    Panel.StatementImport -> invoke("Impor mutasi","Import statement")
    Panel.MoneyImport -> invoke("Microsoft Money","Microsoft Money")
    Panel.BankConnections -> invoke("Koneksi rekening","Bank connections")
    Panel.BankConnectionDetail -> invoke("Detail koneksi","Connection details")
    Panel.Billing -> invoke("Paket & tagihan","Plan & billing")
    Panel.Administration -> invoke("Administrasi","Administration")
    Panel.RouteCheck -> invoke("Uji navigasi","Route check")
    Panel.NotFound -> invoke("Rute tidak tersedia","Route unavailable")
    Panel.Investments -> invoke("Investasi","Investments")
    Panel.Venture -> invoke("Venture","Venture")
    Panel.VenturePlatforms -> invoke("Platform venture","Venture platforms")
    Panel.VenturePlatformEditor -> invoke("Atur platform","Manage platform")
    Panel.VenturePlatformDelete -> invoke("Hapus platform?","Delete platform?")
    Panel.VentureDealDetail -> invoke("Detail venture","Venture details")
    Panel.VentureDealEditor -> invoke("Atur venture","Manage venture deal")
    Panel.VentureDealDelete -> invoke("Hapus venture?","Delete venture deal?")
    Panel.VentureEventEditor -> invoke("Catat aktivitas","Record activity")
    Panel.VentureEventDelete -> invoke("Hapus aktivitas?","Delete activity?")
    Panel.PayeeSettings -> invoke("Pengaturan penerima","Payee settings")
    Panel.PayeeBulkConfirm -> invoke("Terapkan ke semua penerima?","Apply to all payees?")
    Panel.RegisterImport -> invoke("Impor register","Import register")
    Panel.PortfolioImport -> invoke("Impor investasi","Import investments")
    Panel.PortfolioDetail -> invoke("Detail portofolio","Portfolio details")
    Panel.PortfolioEditor -> invoke("Atur portofolio","Manage portfolio")
    Panel.PortfolioDelete -> invoke("Hapus portofolio?","Delete portfolio?")
    Panel.PortfolioEventEditor -> invoke("Catat investasi","Record investment")
    Panel.PortfolioEventDelete -> invoke("Hapus catatan?","Delete record?")
    Panel.Optimizations -> invoke("Optimasi","Optimizations")
    Panel.Reconciliation -> invoke("Rekonsiliasi","Reconciliation")
    Panel.ReconcileConfirm -> invoke("Periksa pilihan","Review selection")
    Panel.ReconcileRestore -> invoke("Pulihkan transaksi?","Restore records?")
    Panel.TransferScan -> invoke("Deteksi transfer","Transfer detection")
    Panel.TransferConfirm -> invoke("Tautkan transfer?","Link transfer?")
    Panel.Automations -> invoke("Otomasi","Automations")
    Panel.AutomationEditor -> invoke("Aturan otomasi","Automation rule")
    Panel.AutomationDiscard -> invoke("Buang perubahan?","Discard changes?")
    Panel.AutomationDelete -> invoke("Hapus aturan?","Delete rule?")
    Panel.AutomationHistory -> invoke("Terapkan ke riwayat","Apply to history")
    Panel.CsvImport -> invoke("Impor CSV","Import CSV")
    Panel.DataManagement -> invoke("Pengelolaan data","Data management")
    Panel.DataExport -> invoke("Ekspor data","Export data")
    Panel.DataExportConfigure -> invoke("Atur ekspor","Configure export")
    Panel.General -> invoke("Pengaturan umum","General settings")
    Panel.Inventory -> invoke("Inventaris kendaraan","Vehicle inventory")
    Panel.VehicleDetail -> invoke("Detail kendaraan","Vehicle detail")
    Panel.VehicleCreate -> invoke("Tambah kendaraan","Add vehicle")
    Panel.VehicleEdit -> invoke("Ubah kendaraan","Edit vehicle")
    Panel.VehicleOverride -> invoke("Sesuaikan nilai","Adjust value")
    Panel.VehicleDelete -> invoke("Hapus kendaraan?","Delete vehicle?")
    Panel.Loans -> invoke("Pinjaman","Loans")
    Panel.LoanDetail -> invoke("Detail pinjaman","Loan detail")
    Panel.LoanCreate -> invoke("Tambah pinjaman","Add loan")
    Panel.LoanEdit -> invoke("Ubah pinjaman","Edit loan")
    Panel.LoanPay -> invoke("Catat pembayaran","Record payment")
    Panel.LoanPaymentDetail -> invoke("Detail pembayaran","Payment detail")
    Panel.LoanPaymentDelete -> invoke("Hapus pembayaran?","Delete payment?")
    Panel.LoanCorrect -> invoke("Koreksi saldo pinjaman","Correct loan balance")
    Panel.LoanDelete -> invoke("Hapus pinjaman?","Delete loan?")
    Panel.LoanNote -> invoke("Tambah catatan","Add note")
    Panel.LoanLink -> invoke("Tautkan pembayaran","Link payments")
    Panel.LoanUnlink -> invoke("Lepas tautan pembayaran?","Unlink payment?")
    Panel.Budget -> invoke("Anggaran", "Budget")
    Panel.BudgetLineDetail -> invoke("Detail alokasi","Allocation detail")
    Panel.BudgetLineCreate -> invoke("Tambah alokasi","Add allocation")
    Panel.BudgetLineEdit -> invoke("Ubah alokasi","Edit allocation")
    Panel.BudgetAssign -> invoke("Atur nominal","Set allocation")
    Panel.BudgetLineDelete -> invoke("Hapus alokasi?","Delete allocation?")
    Panel.BudgetRename -> invoke("Ubah nama anggaran","Rename budget")
    Panel.Goals -> invoke("Tujuan", "Goals")
    Panel.GoalCreate -> invoke("Tambah tujuan", "Create goal")
    Panel.GoalEdit -> invoke("Ubah tujuan", "Edit goal")
    Panel.GoalDelete -> invoke("Hapus tujuan?", "Delete goal?")
    Panel.GoalDetail -> invoke("Detail tujuan", "Goal details")
    Panel.TrackerCreate -> invoke("Tambah pelacak", "Create tracker")
    Panel.TrackerEdit -> invoke("Ubah pelacak", "Edit tracker")
    Panel.TrackerDelete -> invoke("Hapus pelacak?", "Delete tracker?")
    Panel.TrackerLink -> invoke("Tambah transaksi", "Attach transactions")
    Panel.TrackerUnlink -> invoke("Lepas transaksi?", "Unlink transaction?")
    Panel.TrackerDetail -> invoke("Detail pelacak", "Tracker details")
    Panel.PayeeDetail -> invoke("Detail penerima / pengirim", "Payee details")
    Panel.TagDetail -> invoke("Detail tag", "Tag details")
    Panel.MetadataEditor -> invoke("Kelola data", "Manage data")
    Panel.MetadataDelete -> invoke("Hapus data?", "Delete data?")
    Panel.MetadataMerge -> invoke("Gabungkan penerima", "Merge payees")
    Panel.MetadataAlias -> invoke("Kelola alias", "Manage aliases")
    Panel.Trackers -> invoke("Pelacak", "Trackers")
    Panel.Groups -> invoke("Grup transaksi", "Transaction groups")
    Panel.GroupCreate -> invoke("Buat grup", "Create group")
    Panel.GroupDetail -> invoke("Detail grup", "Group details")
    Panel.GroupEdit -> invoke("Ubah grup", "Edit group")
    Panel.GroupAdd -> invoke("Tambah anggota", "Add members")
    Panel.GroupRemove -> invoke("Keluarkan transaksi?", "Remove transaction?")
    Panel.GroupDelete -> invoke("Hapus grup?", "Delete group?")
    Panel.PayeeDirectory -> invoke("Penerima / pengirim", "Payees")
    Panel.TagDirectory -> invoke("Tag transaksi", "Transaction tags")
    Panel.WidgetLayout -> invoke("Atur dasbor", "Customize dashboard")
    Panel.WidgetDetail -> invoke("Detail widget", "Widget details")
    Panel.Period -> invoke("Pilih periode", "Select period")
    Panel.Report -> invoke("Laporan", "Report")
    Panel.AccountGroups -> invoke("Grup akun","Account groups")
    Panel.AccountGroupDetail -> invoke("Detail grup akun","Account group details")
    Panel.AccountGroupCreate -> invoke("Tambah grup akun","Add account group")
    Panel.AccountGroupEdit -> invoke("Ubah grup akun","Edit account group")
    Panel.AccountGroupMove -> invoke("Pindahkan grup","Move group")
    Panel.AccountGroupLink -> invoke("Tambahkan akun","Add accounts")
    Panel.AccountGroupUnlink -> invoke("Lepas akun?","Remove account?")
    Panel.AccountGroupDelete -> invoke("Hapus grup akun?","Delete account group?")
    Panel.AccountDetail -> invoke("Detail akun", "Account details")
    Panel.AccountCreate -> invoke("Tambah akun", "Add account")
    Panel.AccountEdit -> invoke("Ubah akun", "Edit account")
    Panel.AccountAdjust -> invoke("Penyesuaian saldo", "Balance adjustment")
    Panel.AccountSort -> invoke("Urutkan akun", "Sort accounts")
    Panel.Categories -> invoke("Kategori", "Categories")
    Panel.CategoryCreate -> invoke("Tambah kategori", "Add category")
    Panel.CategoryEdit -> invoke("Ubah kategori", "Edit category")
    Panel.CategoryDetail -> invoke("Detail kategori", "Category details")
    Panel.CategoryDelete -> invoke("Hapus kategori?", "Delete category?")
    Panel.Currencies -> invoke("Mata uang", "Currencies")
    Panel.Appearance -> invoke("Tampilan", "Appearance")
    Panel.Language -> invoke("Bahasa", "Language")
    Panel.Trash -> invoke("Sampah", "Trash")
    Panel.TrashDetail -> invoke("Detail di sampah", "Trash details")
    Panel.TrashPurge -> invoke("Hapus permanen?", "Delete permanently?")
    Panel.TrashRestoreAll -> invoke("Pulihkan semua?", "Restore all?")
    Panel.TrashPurgeAll -> invoke("Kosongkan sampah?", "Empty trash?")
    Panel.Feature -> invoke("Menu", "Menu")
}

@Composable
internal fun Overlay(session: Session, ledger: Ledger, model: LabModel, closing: Boolean = false, onClosed: () -> Unit = {}) {
    val original=style
    val panel=requireNotNull(session.panel)
    val switchable=panel==Panel.OAuthCallbackLab || (panel==Panel.OAuthConsent && !session.freeBeta)
    var language by remember(panel){mutableStateOf<Boolean?>(null)}
    val local=remember(original,language,switchable){
        if(switchable && language!=null)Style(original.dark,requireNotNull(language),original.accent) else original
    }
    CompositionLocalProvider(LocalStyle provides local){
        OverlayBody(session,ledger,model,closing,onClosed,switchable){language=!local.english}
    }
}

@Composable private fun OverlayBody(session:Session,ledger:Ledger,model:LabModel,closing:Boolean,
    onClosed:()->Unit,switchable:Boolean,changeLanguage:()->Unit){
    val s = style
    val panel = requireNotNull(session.panel)
    val settings = session.tuning
    var exercise by remember(panel){mutableStateOf<TransferExercise?>(null)}
    val activeExercise=exercise
    val exit: () -> Unit = {
        if (!closing) {
            if(exercise!=null) exercise=null
            else model.update { if (this.panel == panel) back() else this }
        }
    }
    // A denial must cover the underlying balance as well as receipt text.
    // Suppress backdrop sampling and make the cover immediate, even mid-motion.
    val concealed=activeExercise?.privateState==true
    val opaque = concealed || settings.solid || session.general.lightweight
    val source = LocalGlassSource.current.takeUnless { opaque }
    val alert = concealed || panel in setOf(Panel.Duplicate,Panel.OptionalDraftRemove,Panel.TemplateDiscard,Panel.TemplateDelete,Panel.TemplateApply,Panel.Discard, Panel.Delete, Panel.MetadataDelete, Panel.GroupRemove, Panel.GroupDelete,Panel.GoalDelete,Panel.TrackerDelete,Panel.TrackerUnlink,Panel.TrashPurge,Panel.TrashPurgeAll,Panel.TrashRestoreAll,Panel.BillSkip,Panel.BillDelete,Panel.BudgetLineDelete,Panel.LoanPaymentDelete,Panel.LoanDelete,Panel.LoanUnlink,Panel.AccountGroupUnlink,Panel.AccountGroupDelete,Panel.VehicleDelete,Panel.CsvBatchDelete,Panel.AutomationDiscard,Panel.AutomationDelete,Panel.ReconcileRestore,Panel.TransferConfirm,Panel.PortfolioDelete,Panel.PortfolioEventDelete,Panel.VenturePlatformDelete,Panel.VentureDealDelete,Panel.VentureEventDelete,Panel.PayeeBulkConfirm)
    val directory = panel == Panel.Directory
    val wide = wideSections()
    val split = wide && (panel==Panel.Report || session.settingsPage()!=null)
    LaunchedEffect(wide,session.settingsIndex) {
        if(!closing && wide && directory && session.settingsIndex) model.update {
            visitSetting(Panel.Directory,session.ledger,settingsLinks().first())
        }
    }
    val review = session.similar.takeIf { panel == Panel.Editor }
    val limit = session.betaLimit()
    val title = when {
        limit != null -> s("Beta gratis", "Free beta")
        directory && session.settingsIndex -> s("Pengaturan","Settings")
        activeExercise!=null -> s("Simulasi transfer","Transfer exercise")
        review?.draft?.kind==Kind.Transfer -> s("Transfer serupa","Similar transfer")
        review != null -> s("Transaksi serupa", "Similar entry")
        panel == Panel.MetadataEditor && session.metadata != null -> {
            val entity = if (session.metadata.kind == MetadataKind.Payee) s("penerima / pengirim", "payee") else s("tag", "tag")
            (if (session.metadata.id == null) s("Tambah ", "Add ") else s("Ubah ", "Edit ")) + entity
        }
        panel==Panel.RegisterImport -> when {
            session.register.result!=null -> if(session.startedEmpty)s("Hasil impor","Import result") else s("Impor selesai","Import complete")
            session.register.inspecting -> s("Rincian transaksi","Entry details")
            session.register.preview!=null -> s("Tinjau impor","Review import")
            session.register.format==RegisterFormat.Ynab -> s("Impor dari YNAB","Import from YNAB")
            else -> s("Impor dari Wallet","Import from Wallet")
        }
        panel==Panel.CsvImport&&session.csv.format==ImportFormat.Ofx -> s("Impor OFX","Import OFX")
        panel == Panel.Report -> s.reportName(session.report)
        panel == Panel.Editor && session.draft?.editingId != null -> s("Ubah transaksi", "Edit transaction")
        panel == Panel.WidgetDetail && session.widgetDetail != null -> s.widgetName(session.widgetDetail)
        else -> s.title(panel)
    }
    val reduced = LocalReducedMotion.current
    val internalPicker = panel in listOf(Panel.Source, Panel.Destination, Panel.Category, Panel.Payment)
    val picker = internalPicker || panel in listOf(Panel.DatePicker, Panel.Payee, Panel.Tags)
    val draftKey = session.draft?.key
    var directoryQuery by remember { mutableStateOf("") }
    val directoryList = androidx.compose.foundation.lazy.rememberLazyListState()
    val editorScroll = key(draftKey) { rememberScrollState() }
    val templateFocus = remember(draftKey) { FocusRequester() }
    var optionsOpen by remember(draftKey) { mutableStateOf(session.draft?.url?.let { !validLink(it) } == true) }
    var transferPending by remember(panel, draftKey, session.draft?.kind, session.draft?.payeeId) { mutableStateOf(false) }
    var opener by remember(draftKey) { mutableStateOf<Panel?>(null) }
    val returning = remember(panel, draftKey) { if (panel == Panel.Editor) opener else null }
    // Keep gesture, presentation and model lifecycles separate. Keyboard insets
    // are platform-owned; visual clocks are read inside layer/draw callbacks.
    val reveal = remember { Animatable(if (reduced) 1f else 0f) }
    val recoil = remember(panel) { Animatable(0f) }
    var drag by remember(panel,activeExercise) { mutableFloatStateOf(0f) }
    // Mount fields immediately. Reverse their visual sequence on dismissal.
    val contentReveal = if (concealed || reduced) null else rememberReveal(panel,
        if (internalPicker || alert) Motion.PickerDuration else Motion.SheetEnter, closing)
    val dialogScale = if (alert && !reduced) rememberReveal(panel, Motion.PickerDuration) else null
    // Nested content changes keep the sheet, focus and draft in place.
    // Animate only the new pane (not another glass surface or stale snapshot).
    var previousPane by remember { mutableStateOf(panel) }
    val paneMotion = remember(panel) { Animatable(if (reduced || previousPane == panel) 1f else 0f) }
    LaunchedEffect(panel, reduced) {
        previousPane = panel
        if (reduced) paneMotion.snapTo(1f)
        else if (paneMotion.value < 1f) paneMotion.animateTo(1f, tween(Motion.PickerDuration, easing = Motion.EnterEase))
    }
    val dim = remember { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(closing, reduced) {
        val target = if (closing) 0f else 1f
        if (reduced) dim.snapTo(target) else dim.animateTo(target, tween(if(closing) Motion.SheetExit else Motion.SheetEnter,easing=FastOutSlowInEasing))
    }
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(reduced, closing) {
        val target = if (closing) 0f else 1f
        if (reduced) reveal.snapTo(target)
        else reveal.animateTo(target, tween(if(closing) Motion.SheetExit else if(alert || picker) Motion.PickerDuration else Motion.SheetEnter,
            easing=if(closing) Motion.ExitEase else Motion.EnterEase))
        if (closing) closed()
    }
    // Restrict dismissal to the header. A list scroll, slider scrub or text selection
    // must never move the window. Cancellation springs home, not through a dirty guard.
    val handle = Modifier.testTag("sheet-handle").pointerInput(panel, activeExercise, session.saving, reduced, closing) {
        if (session.saving || closing) return@pointerInput
        val pixelsPerDp=density
        coroutineScope {
            val velocity=VelocityTracker()
            fun restore() {
                val distance = drag
                drag = 0f
                if (!reduced) launch {
                    recoil.snapTo(distance)
                    recoil.animateTo(0f, spring(Motion.TravelDamping, Motion.TravelStiffness))
                }
            }
            detectVerticalDragGestures(
                onDragStart = { velocity.resetTracking(); drag = recoil.value; launch { recoil.snapTo(0f) } },
                onDragCancel = { restore() },
                onDragEnd = {
                    if (sheetShouldDismiss(drag/pixelsPerDp,velocity.calculateVelocity().y/pixelsPerDp)) exit()
                    else restore()
                },
                onVerticalDrag = { change, dy ->
                    change.consume()
                    drag = (drag + dy).coerceIn(0f, 124.dp.toPx())
                    velocity.addPosition(change.uptimeMillis,Offset(0f,drag))
                }
            )
        }
    }
    // Same-window presentation permits a real sampled backdrop and inherits the
    // activity capture policy. The scrim consumes input; Back always uses the draft guard.
    BackHandler(!closing) {
        if (activeExercise == null && sectionLinks(panel).isNotEmpty()) {
            model.update { if (this.panel == panel) sectionSystemBack(session.ledger) else this }
        } else exit()
    }
    run {
        val focus = LocalFocusManager.current
        val keyboard = LocalSoftwareKeyboardController.current
        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        // Retarget measured sheet height only when the keyboard is not moving.
        // IME and safety insets remain controlled by the platform.
        // Read both heights only during placement/draw. Keep Save on the live
        // bottom edge even while the target content is much taller or shorter.
        var visibleHeight by remember { mutableIntStateOf(0) }
        var contentHeight by remember { mutableIntStateOf(0) }
        val heightMotion = if (reduced || imeVisible || alert) Modifier else
            // The parent pins the bottom. Keep the handle and heading flush
            // with the moving top edge instead of leaving an empty upper panel.
            Modifier.animateContentSize(spring(Motion.TravelDamping, Motion.LayoutStiffness), alignment = Alignment.TopCenter)
        LaunchedEffect(panel, closing, review) {
            if (closing || panel != Panel.Editor || review != null) { focus.clearFocus(force = true); keyboard?.hide() }
        }
        Box(Modifier.fillMaxSize().drawWithContent {
            drawRect(if(concealed)s.canvas else Color.Black.copy(alpha = .25f * dim.value.coerceIn(0f, 1f)))
            drawContent()
        }.testTag("backdrop"),
            contentAlignment = when { alert -> Alignment.Center; directory -> Alignment.TopEnd; else -> Alignment.BottomCenter }) {
            Box(Modifier.matchParentSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = exit)
                .clearAndSetSemantics { })
            Column(Modifier.safeDrawingPadding().imePadding().padding(if (alert) 22.dp else 10.dp)
                .widthIn(max = if (alert) 340.dp else if (split) 1040.dp else if (directory) 370.dp else 560.dp).fillMaxWidth()
                .then(if (directory || split) Modifier.fillMaxHeight() else Modifier)
                .graphicsLayer {
                    val remaining = (1f - reveal.value).coerceIn(0f, 1f)
                    // Translate the entire material surface. Fading its layer would
                    // blend the form text with whichever chart sits behind it.
                    // The same path must also work when a close reverses mid-flight.
                    val travel = remaining
                    translationX = if (directory) (size.width + 20.dp.toPx()) * travel else 0f
                    translationY = when {
                        directory -> 0f
                        alert -> 10.dp.toPx() * remaining
                        else -> drag + recoil.value + (size.height + 20.dp.toPx()) * travel
                    }
                    val compression = (drag / 124.dp.toPx()).coerceIn(0f, 1f)
                    val enterScale = dialogScale?.let { .96f + .04f * Motion.revealGeometry(it.value,0) } ?: 1f
                    scaleX = enterScale * (1f - .022f * remaining - .018f * compression)
                    scaleY = enterScale * (1f - .018f * remaining)
                }
                // The optical surface, rim and semantics must use the *animated*
                // outer bounds. Putting these after animateContentSize paints the
                // target child height immediately while only its container moves.
                .then(if (closing) Modifier.clearAndSetSemantics { } else Modifier.testTag("sheet").semantics { paneTitle = title })
                .clip(RoundedCornerShape(settings.radius.dp))
                .lensedGlass(source, settings.radius.dp, (settings.blur * 3).dp, band = 84.dp)
                .sheetMaterial(source, s.popup, opaque, settings.opacity)
                .then(if (source != null && !opaque) Modifier.glassRim(s.dark, false, settings.radius.dp)
                    else Modifier.border(1.dp, s.text.copy(alpha = .12f), RoundedCornerShape(settings.radius.dp)))
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .onSizeChanged { visibleHeight = it.height }
                .then(heightMotion)
                .onSizeChanged { contentHeight = it.height }
                .padding(horizontal = if (panel==Panel.DatePicker) 12.dp else LajurSpacing.inset).padding(bottom = LajurSpacing.inset)
            ) {
                if(concealed) {
                    Label(title,13,true,s.muted,Modifier.padding(horizontal=4.dp,vertical=16.dp).semantics{heading()})
                }
                if (!alert) {
                    Column(handle.fillMaxWidth().then(if(contentReveal == null) Modifier else Modifier.revealAt(contentReveal,0,6f,.48f)), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.size(36.dp, 4.dp).background(s.muted.copy(.48f), CircleShape))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Label(title, 22, true, modifier = Modifier.weight(1f).semantics { heading() })
                            if (panel == Panel.Editor && review == null && session.draft?.templateVisible() == true) {
                                TemplateShortcut(templateFocus, !session.saving && !closing) {
                                    opener = Panel.Templates
                                    model.update { if (draft?.key == draftKey) openTemplates() else this }
                                }
                            }
                            val close = s("Tutup", "Close")
                            Box(Modifier.testTag("close").size(48.dp).clip(CircleShape)
                                .motionIconClick(enabled = !session.saving && !closing, onClick = exit)
                                .semantics { contentDescription = close }, contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(LajurSpacing.iconFace).graphicsLayer {
                                    val p = contentReveal?.let { Motion.revealGeometry(it.value, 2) } ?: 1f
                                    rotationZ = -32f * (1f - p)
                                    scaleX = .76f + .24f * p
                                    scaleY = scaleX
                                }.then(if (source != null) Modifier.clip(CircleShape)
                                    .lensedGlass(source, 21.dp, 9.dp).glassFace(source,s.field,false,.58f)
                                    .glassRim(s.dark,false,21.dp) else Modifier.iconControlFace(s.field, 21.dp))) {
                                    val arm = size.width * .16f
                                    for (side in listOf(-1f, 1f)) {
                                        val line = Offset(arm, arm * side)
                                        drawLine(s.text, center - line, center + line, 1.8.dp.toPx(), StrokeCap.Round)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                if(!alert && !closing)SheetSaveWarning(model,session)
                CompositionLocalProvider(LocalReveal provides contentReveal, LocalSheetContent provides true,
                    LocalSheetDelta provides { visibleHeight - contentHeight }) {
                val content: @Composable ColumnScope.() -> Unit = {
                key(panel, review,activeExercise,session.pickingHistory,if(panel==Panel.Report)session.report else null) {
                    val scroll = when {
                        limit == null && (activeExercise!=null || directory || internalPicker || panel in setOf(Panel.WidgetLayout,Panel.DatePicker,Panel.Filters,Panel.Split,Panel.Templates,Panel.TemplateEditor,Panel.TemplateField,Panel.Trial,Panel.AccountCreate,Panel.AccountEdit,Panel.AccountAdjust,Panel.GroupCreate,Panel.GroupEdit,Panel.GroupAdd,Panel.CategoryCreate,Panel.CategoryEdit,Panel.CategoryDelete,Panel.GoalCreate,Panel.GoalEdit,Panel.TrackerCreate,Panel.TrackerEdit,Panel.TrackerLink,Panel.MetadataEditor,Panel.BillCreate,Panel.BillEdit,Panel.BillPay,Panel.BudgetLineCreate,Panel.BudgetLineEdit,Panel.LoanCreate,Panel.LoanEdit,Panel.LoanPay,Panel.LoanLink,Panel.AccountGroupCreate,Panel.AccountGroupEdit,Panel.AccountGroupMove,Panel.AccountGroupLink,Panel.VehicleCreate,Panel.VehicleEdit,Panel.DataExportConfigure,Panel.CsvImport,Panel.AutomationEditor,Panel.AutomationHistory,Panel.Reconciliation,Panel.ReconcileConfirm,Panel.TransferScan,Panel.AiCategorization,Panel.PortfolioEditor,Panel.PortfolioEventEditor,Panel.PortfolioImport,Panel.RegisterImport,Panel.VenturePlatformEditor,Panel.VentureDealEditor,Panel.VentureEventEditor)) -> Modifier
                        // The footer gutter belongs outside the scroll viewport so the
                        // caret cannot scroll flush against the save target.
                        panel == Panel.Editor -> Modifier.padding(bottom=12.dp).drawWithContent {
                            val edge = (size.height + visibleHeight - contentHeight).coerceIn(0f, size.height)
                            clipRect(bottom = edge) { this@drawWithContent.drawContent() }
                        }.fadedScroll(if (review == null) editorScroll else rememberScrollState())
                        else -> Modifier.fadedScroll(rememberScrollState())
                    }
                    Column(Modifier.weight(1f, fill = false).then(scroll).graphicsLayer {
                        // Privacy denial is immediate and never moves or fades.
                        val remaining = if(concealed || alert) 0f else 1f - paneMotion.value
                        translationX = (if(panel == Panel.Editor) -18.dp.toPx() else 18.dp.toPx()) * remaining
                    }.padding(bottom = if (panel == Panel.Editor) 0.dp else 8.dp),
                        verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                        if(switchable)Action(s("English","Bahasa Indonesia"),
                            Modifier.fillMaxWidth().testTag("identity-panel-language"),enabled=!closing){changeLanguage()}
                        if (limit == null) SectionTabs(session, model)
                        if (limit != null) BetaNotice(limit, exit) else when (panel) {
                            Panel.Directory -> if(session.settingsIndex) SectionMenu(session,model,false)
                                else DirectoryPanel(model, ledger, directoryQuery, directoryList) { directoryQuery = it }
                            Panel.Duplicate -> Confirmation(title,
                                s("Buat draf baru dari rincian saat ini. Transaksi asli tidak berubah. Tanggal disesuaikan ke sesi ini.",
                                    "Create a new draft from the current details. The original stays unchanged. The date is reset to this session."),
                                s("Batal","Cancel"),s("Buat draf","Create draft"),"duplicate-confirm",
                                !session.saving&&!closing,false,exit,intent=ActionIntent.Primary){model.update{confirmDuplicate()}}
                            Panel.OptionalDraftRemove -> {
                                val field=when(session.pendingOptionalField){
                                    OptionalDraftField.Tags->s("tag","tags")
                                    OptionalDraftField.Reference->s("referensi","reference")
                                    OptionalDraftField.Url->s("tautan","link")
                                    null->s("rincian","detail")
                                }
                                Confirmation(title,s("Hapus isi ","Clear ")+field+
                                    s(" dari draf ini? Perubahan disimpan hanya jika transaksi disimpan."," from this draft? Changes apply only when the transaction is saved."),
                                    s("Batal","Cancel"),s("Hapus rincian","Clear detail"),"optional-remove-confirm",
                                    session.pendingOptionalField!=null&&!session.saving&&!closing,false,exit){
                                    model.update{confirmOptionalRemoval()}
                                }
                            }
                            Panel.Templates,Panel.TemplateEditor,Panel.TemplateField,Panel.TemplateDiscard,
                            Panel.TemplateDelete,Panel.TemplateApply -> TransactionTemplatePanel(session,ledger,model,title,exit)
                            Panel.Security -> SecurityPanel(session,model)
                            Panel.SecurityMethods -> SecurityMethodsPanel(session,model)
                            Panel.SecuritySessions -> SecuritySessionsPanel(session,model)
                            Panel.SecurityPassword -> SecurityPasswordPanel(session,model)
                            Panel.SecurityDanger -> SecurityDangerPanel()
                            Panel.AiSettings -> AiSettingsPanel(session,model)
                            Panel.AiModels -> AiModelsPanel(session,model)
                            Panel.AiFeatures -> AiFeaturesPanel(session,model)
                            Panel.AiCategorization -> AiCategorizationPanel(session,ledger,model)
                            Panel.StatementImport,Panel.MoneyImport -> SourceImportPanel(session,model)
                            Panel.BankConnections -> BankConnectionsPanel(session,ledger,model)
                            Panel.BankConnectionDetail -> BankConnectionDetailPanel(session,ledger,model)
                            Panel.Billing -> BillingPanel(ledger)
                            Panel.Administration -> AdministrationPanel()
                            Panel.RouteCheck -> RouteCheckPanel(model)
                            Panel.NotFound -> NotFoundPanel(session,model)
                            Panel.AiConnectedApps -> ConnectedAppsPanel(session,model)
                            Panel.OAuthConsent -> ConsentPanel(model)
                            Panel.OAuthCallbackLab -> OAuthCallbackPanel()
                            Panel.SharedWithMe -> SharedWithMePanel(session,model)
                            Panel.Household -> HouseholdPanel(session,model)
                            Panel.Trial -> BalanceTrial(s.dark,s.english) { balance,input,valid,applied,edit,submit ->
                                FormWithPinnedAction(body={
                                    Card {
                                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                                            Badge(LajurGlyph.Wallet,s.green)
                                            Column(Modifier.weight(1f)) {
                                                Label(s("Saldo latihan","Practice balance"),12,color=s.muted)
                                                Label(balance,26,true,modifier=Modifier.testTag("trial-balance"))
                                            }
                                        }
                                        Spacer(Modifier.height(5.dp))
                                        Label(s("Simulasi ini tidak mengubah saldo rekeningmu.","This exercise leaves your accounts unchanged."),13,color=s.muted)
                                    }
                                    Label(s("Nominal pengeluaran","Expense amount"),14,true)
                                    Field(input,s("Jumlah","Amount"),"trial-amount",numeric=true,change=edit)
                                    if (input.isNotBlank() && !valid) Label(s("Masukkan 1–12 digit di atas nol.","Use 1–12 digits above zero."),13,color=s.red)
                                    if (applied) Label(s("Pengeluaran tercatat di simulasi","Recorded in simulation"),
                                        13,true,s.green,Modifier.testTag("trial-applied"))
                                },footer={
                                    Action(s("Catat pengeluaran","Record expense"),Modifier.fillMaxWidth().testTag("trial-apply"),true,valid,submit)
                                })
                            }
                            Panel.Editor -> if (review!=null && review.draft.kind==Kind.Transfer) TransferMatch(review,ledger)
                            else if (review != null) SimilarEntryBody(review, ledger)
                            else Editor(requireNotNull(session.draft), ledger, model, session.startedEmpty,
                                session.saving, reduced, returning,session.templates.firstOrNull{it.id==session.appliedTemplateId},
                                session.receipt?.let(ledger::canDuplicateReceipt)==true, optionsOpen, { optionsOpen = it },
                                transferPending, { transferPending = it }, templateFocus) { target ->
                                opener = target
                                model.update { if (this.panel == Panel.Editor && draft?.key == draftKey) copy(panel = target,
                                    pickerBaseline = draft.takeIf { target == Panel.Split || target == Panel.Tags }) else this }
                            }
                            Panel.Discard -> Discard(title, exit) {
                                model.update {
                                    if (this.panel == Panel.Discard)
                                        cancelDraft() else this
                                }
                            }
                            Panel.Trend -> Explorer(ledger, session.offset, model)
                            Panel.Bills,Panel.BillDetail,Panel.BillCreate,Panel.BillEdit,Panel.BillPay,Panel.BillSkip,Panel.BillDelete -> BillPanel(session,ledger,model)
                            Panel.Receipt -> Receipt(requireNotNull(session.receipt), ledger, model, session)
                            Panel.Lab -> if(activeExercise!=null)TransferExerciseContent(activeExercise,exit)
                            else {
                                Lab(settings,session.opticalPreview,model)
                                SheetRule()
                                ExerciseMenu { choice ->
                                    if(exercise==null) exercise=TransferExercise(choice)
                                }
                            }
                            Panel.DatePicker -> CalendarPanel(requireNotNull(session.draft), ledger, model)
                            Panel.Payee -> PayeePicker(requireNotNull(session.draft), ledger, model)
                            Panel.Tags -> TagPicker(requireNotNull(session.draft), ledger, model)
                            Panel.Split -> SplitPanel(requireNotNull(session.draft), ledger, model)
                            Panel.Delete -> {
                                Confirmation(title, s("Transaksi bisa dipulihkan dari Sampah. Kedua sisi transfer akan dipindahkan bersama.",
                                    "You can restore this entry from Trash. Both sides of a transfer move together."),
                                    s("Batal", "Cancel"), s("Pindah ke sampah", "Move to trash"), "confirm-delete",
                                    !session.saving && !closing, session.saveFailed, exit, proceed = model::deleteReceipt)
                            }
                            Panel.Batch -> BatchPanel(session,ledger,model)
                            Panel.Filters -> FilterPanel(session, ledger, model)
                            Panel.AccountGroups,Panel.AccountGroupDetail,Panel.AccountGroupCreate,Panel.AccountGroupEdit,Panel.AccountGroupMove,
                            Panel.AccountGroupLink,Panel.AccountGroupUnlink,Panel.AccountGroupDelete -> AccountGroupPanel(session,ledger,model)
                            Panel.DataManagement,Panel.DataImport,Panel.DataExport,Panel.DataExportConfigure -> DataExportPanel(session,ledger,model)
                            Panel.CsvHistory,Panel.CsvBatchDetail,Panel.CsvBatchDelete -> CsvHistoryPanel(session,ledger,model)
                            Panel.CsvImport -> CsvImportPanel(session,ledger,model)
                            Panel.Venture,Panel.VenturePlatforms,Panel.VenturePlatformEditor,Panel.VenturePlatformDelete,Panel.VentureDealDetail,Panel.VentureDealEditor,Panel.VentureDealDelete,Panel.VentureEventEditor,Panel.VentureEventDelete -> VenturePanel(session,ledger,model)
                            Panel.PayeeSettings,Panel.PayeeBulkConfirm -> PayeeSettingsPanel(session,ledger,model)
                            Panel.RegisterImport -> RegisterImportPanel(session,ledger,model)
                            Panel.PortfolioImport -> PortfolioImportPanel(session,ledger,model)
                            Panel.Investments,Panel.PortfolioDetail,Panel.PortfolioEditor,Panel.PortfolioDelete,Panel.PortfolioEventEditor,Panel.PortfolioEventDelete -> PortfolioPanel(session,ledger,model)
                            Panel.Optimizations,Panel.Reconciliation,Panel.ReconcileConfirm,Panel.ReconcileRestore,Panel.TransferScan,Panel.TransferConfirm -> OptimizationPanel(session,ledger,model)
                            Panel.Automations,Panel.AutomationEditor,Panel.AutomationDiscard,Panel.AutomationDelete,Panel.AutomationHistory -> AutomationPanel(session,ledger,model)
                            Panel.General -> GeneralPanel(session,ledger,model)
                            Panel.Inventory,Panel.VehicleDetail,Panel.VehicleCreate,Panel.VehicleEdit,Panel.VehicleOverride,Panel.VehicleDelete -> VehiclePanel(session,ledger,model)
                            Panel.Loans,Panel.LoanDetail,Panel.LoanCreate,Panel.LoanEdit,Panel.LoanPay,Panel.LoanPaymentDetail,
                            Panel.LoanPaymentDelete,Panel.LoanCorrect,Panel.LoanDelete,Panel.LoanNote,Panel.LoanLink,Panel.LoanUnlink -> LoanPanel(session,ledger,model)
                            Panel.Budget,Panel.BudgetLineDetail,Panel.BudgetLineCreate,Panel.BudgetLineEdit,Panel.BudgetAssign,Panel.BudgetLineDelete,Panel.BudgetRename -> BudgetPanel(session,ledger,model)
                            Panel.Planned, Panel.Goals, Panel.Trackers,
                            Panel.PayeeDirectory, Panel.TagDirectory -> PlanningPanel(panel, ledger, model)
                            Panel.Groups, Panel.GroupCreate, Panel.GroupDetail, Panel.GroupEdit, Panel.GroupAdd ->
                                TransactionGroupPanel(session, ledger, model)
                            Panel.GroupRemove, Panel.GroupDelete -> {
                                val group=ledger.catalog.groups.firstOrNull{it.id==session.selectedGroupId}
                                val removing=panel==Panel.GroupRemove
                                val member=session.selectedGroupMemberId
                                val dissolve=remember(ledger,group,member,removing) {
                                    if(removing && group!=null && member!=null) {
                                        val rest=group.transactionIds-ledger.expandGroupMembers(setOf(member))
                                        (ledger.entries+ledger.planned).count{it.id in rest}<2
                                    } else false
                                }
                                val body=if(removing && dissolve) s("Anggota tersisa kurang dari dua. Grup akan dibubarkan; transaksi tetap ada.",
                                    "Fewer than two members remain. The group is dissolved; transactions stay.")
                                    else if(removing) s("Transaksi dikeluarkan dari grup. Pasangan transfer ikut dikeluarkan, tanpa menghapus transaksi.",
                                        "Remove this member and its transfer pair without deleting transactions.")
                                    else s("Grup dihapus, tetapi semua transaksi tetap ada.", "Delete the group without deleting transactions.")
                                Confirmation(title,body,s("Batal","Cancel"),if(dissolve) s("Bubarkan","Dissolve") else if(removing) s("Keluarkan","Remove") else s("Hapus grup","Delete group"),
                                    "group-confirm",group!=null && !session.saving && !closing,session.groupIssue!=null,exit) {
                                    if(group!=null) {
                                        if(removing && member!=null) model.applyGroup(GroupChange.Remove(group.id,setOf(member),force=dissolve))
                                        else if(!removing) model.applyGroup(GroupChange.Delete(group.id))
                                    }
                                }
                            }
                            Panel.Categories,Panel.CategoryCreate,Panel.CategoryEdit,Panel.CategoryDetail,Panel.CategoryDelete -> CategoryPanel(session,ledger,model)
                            Panel.Trash,Panel.TrashDetail,Panel.TrashPurge,Panel.TrashRestoreAll,Panel.TrashPurgeAll -> TrashPanel(session,ledger,model)
                            Panel.GoalCreate,Panel.GoalEdit,Panel.GoalDelete -> GoalEditorPanel(session,ledger,model)
                            Panel.TrackerDetail,Panel.TrackerCreate,Panel.TrackerEdit,Panel.TrackerDelete,Panel.TrackerLink,Panel.TrackerUnlink -> TrackerPanel(session,ledger,model)
                            Panel.GoalDetail, Panel.PayeeDetail, Panel.TagDetail -> EntityDetails(session, ledger, model)
                            Panel.MetadataEditor, Panel.MetadataDelete, Panel.MetadataMerge, Panel.MetadataAlias -> MetadataPanel(session, ledger, model)
                            Panel.WidgetLayout -> WidgetLayoutEditor(session, ledger, model)
                            Panel.WidgetDetail -> WidgetDetail(session, ledger, model)
                            Panel.Period, Panel.Report, Panel.AccountDetail, Panel.AccountCreate, Panel.AccountEdit, Panel.AccountAdjust, Panel.AccountSort,
                            Panel.Currencies, Panel.Appearance, Panel.Feature, Panel.Language ->
                                ExtendedPanel(session, ledger, model)
                            Panel.Source, Panel.Destination, Panel.Category, Panel.Payment ->
                                Picker(panel, requireNotNull(session.draft), ledger, model)
                        }
                    }
                }
                }
                if(split) {
                    Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(14.dp)){
                        SectionMenu(session,model,true)
                        Box(Modifier.fillMaxHeight().width(1.dp).background(s.field))
                        Column(Modifier.weight(1f).fillMaxHeight().testTag("section-content"),content=content)
                    }
                } else content()
                if (panel == Panel.Editor) {
                    Column(Modifier.fillMaxWidth().offset { IntOffset(0, visibleHeight - contentHeight) }
                        .then(if (contentReveal == null) Modifier else Modifier.revealAt(contentReveal,5,9f,.3f))) {
                        if (review!=null && review.draft.kind==Kind.Transfer)
                            TransferMatchActions(review,model,!session.saving&&!closing,exit)
                        else if (review != null) SimilarEntryActions(review, model, !session.saving && !closing, exit)
                        else EntryFooter(session, ledger, model, closing, transferPending)
                    }
                }
                }
            }
            if (closing) Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }.clearAndSetSemantics { })
        }
    }
}

@Composable
private fun Discard(title: String, exit: () -> Unit, confirm: () -> Unit) {
    val s = style
    Confirmation(title, s("Perubahan ini belum disimpan.", "Your changes have not been saved."),
        s("Lanjut mengisi", "Keep editing"), s("Buang draf", "Discard draft"), "discard", true, false, exit, proceed = confirm)
}

@Composable
internal fun Confirmation(title: String, description: String, cancel: String, confirm: String,
    tag: String, enabled: Boolean, failed: Boolean, exit: () -> Unit, intent:ActionIntent=ActionIntent.Destructive, proceed: () -> Unit) {
    val s = style
    val large = LocalDensity.current.fontScale > 1.15f
    Column(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RevealItem(0) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Label(title, 18, true, modifier = Modifier.semantics { heading() }, align = TextAlign.Center)
                Spacer(Modifier.height(LajurSpacing.related))
                Label(description, 13, color = s.muted, align = TextAlign.Center)
                if (failed) Label(s("Gagal menghapus", "Delete failed"), color = s.red)
            }
        }
        RevealItem(1) {
            @Composable fun Cancel(m: Modifier) = Action(cancel, m.testTag("close"), enabled = enabled, onClick = exit)
            @Composable fun Confirm(m: Modifier) = IntentAction(confirm, m.testTag(tag), intent, enabled, proceed)
            if (large) Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Cancel(Modifier.fillMaxWidth()); Confirm(Modifier.fillMaxWidth())
            } else Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Cancel(Modifier.weight(1f)); Confirm(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun Receipt(entry: Entry, ledger: Ledger, model: LabModel, session: Session) {
    val s = style
    BookReceipt(JournalItem(entry.note.ifBlank { entry.category.name }, entry.signed, entry.isCashFlow),
        s.day(entry.date) + " " + entry.date.year + " · " + entry.time.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")),
        mark = { Entity(entry.category) }) {
        @Composable fun AccountDetail(label: String, account: Account) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccountMark(account, 32.dp)
                Column(Modifier.weight(1f)) {
                    Label(label,12,color=s.muted)
                    Label(account.name,14,true)
                }
            }
        }
        AccountDetail(s("Rekening", "Account"), entry.account)
        Hairline()
        ReceiptField(s("Kategori", "Category"), if(entry.balanceAdjustment) s("Penyesuaian saldo","Balance adjustment") else entry.category.name)
        Hairline()
        if(entry.balanceAdjustment) ReceiptField(s("Jenis", "Type"), s("Koreksi saldo · bukan arus kas","Balance correction · not cash flow"))
        else if(entry.outsideWallet)ReceiptField(s("Jenis","Type"),s("Transfer luar buku","Outside-wallet transfer"))
        else if (entry.transfer == null) ReceiptField(s("Pembayaran", "Payment"), s.payment(entry.payment))
        else {
            val other = (ledger.entries + ledger.planned).firstOrNull { it.transfer == entry.transfer && it.id != entry.id }
            if (other != null) AccountDetail(s("Akun lawan", "Other account"), other.account)
        }
        ledger.catalog.payee(entry.payeeId)?.let { Hairline(); ReceiptField(s("Mitra", "Payee / payer"), it.name) }
        val tags = ledger.catalog.tags(entry.tagIds)
        if (tags.isNotEmpty()) { Hairline(); ReceiptField(s("Tag", "Tags"), tags.joinToString(", ") { it.name }) }
        entry.reference?.let { Hairline(); ReceiptField(s("Referensi", "Reference"), it) }
        entry.url?.let { Hairline(); ReceiptField("URL", it) }
        if (entry.isPlanned) { Hairline(); ReceiptField(s("Status", "Status"), s("Terencana", "Planned")) }
        if (entry.splits.isNotEmpty()) {
            Hairline()
            Label(s("Pembagian kategori", "Category allocations"), 13, true, s.muted)
            entry.categoryAllocations().forEach { (category, value) -> ReceiptField(category.name, s.money(value, true)) }
        }
    }
    ReceiptLinks(entry, ledger, model)
    if (entry.refundable() && (entry.signed < 0 || entry.splits.isEmpty())) {
        key(entry.id, ledger.refunds) { RefundPreview(entry, ledger, session, model) }
    }
    if(ledger.canDuplicateReceipt(entry)) RevealItem(3) {
        Action(s("Duplikat transaksi", "Duplicate transaction"), Modifier.fillMaxWidth().testTag("receipt-duplicate"), onClick = model::duplicateReceipt)
    }
    if(ledger.isLinkedLoanPayment(entry)) RevealItem(3) {
        Action(s("Kelola pembayaran","Manage payment"),Modifier.fillMaxWidth().testTag("receipt-loan")) {
            val profile=ledger.paymentLoan(entry)
            val payment=profile?.let{p->ledger.loanPayments(p.id).firstOrNull{it.transfer==entry.transfer}}
            if(profile!=null&&payment!=null)model.update{copy(panel=Panel.LoanPaymentDetail,selectedLoanId=profile.id,selectedLoanPaymentId=payment.id,loanIssue=null,receipt=null,receiptOrigin=null)}
        }
    }
    if(!(entry.balanceAdjustment&&(ledger.loan(entry.account.id)!=null||ledger.vehicle(entry.account.id)!=null))&&ledger.paymentLoan(entry)?.archived!=true&&!ledger.isLinkedLoanPayment(entry)) RevealItem(4) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
            if(!entry.balanceAdjustment && !entry.outsideWallet && !ledger.refundIndex.linked(entry.id)) Action(s("Ubah", "Edit"), Modifier.fillMaxWidth().testTag("receipt-edit"), primary = true, onClick = model::editReceipt)
            Hairline()
            IntentAction(s("Hapus", "Delete"), Modifier.fillMaxWidth().testTag("receipt-delete"),
                ActionIntent.Destructive, !session.saving) {
                model.update { if (panel == Panel.Receipt) copy(panel = Panel.Delete) else this }
            }
        }
    }
    OutsideWallet(entry,ledger,model)
}

@Composable
private fun Explorer(ledger: Ledger, offset: Int, model: LabModel) {
    val s=style
    val month=ledger.months[offset]
    var selected by remember(month) { mutableIntStateOf(month.points.lastIndex) }
    val projection=remember(ledger,month) { ledger.monthEndProjection(month) }
    RevealItem(0) { BalanceInspector(month,selected,model) { selected=it } }
    RevealItem(1) {
        CatalogGroup {
            CatalogRow(s("Saldo awal","Opening balance"),amount=month.opening,glyph=LajurGlyph.Wallet)
            SheetRule()
            CatalogRow(s("Perubahan","Change"),glyph=LajurGlyph.Chart,amount=Math.subtractExact(month.closing,month.opening))
            if (projection!=null) {
                SheetRule()
                CatalogRow(s("Proyeksi akhir bulan","Projected month end"),
                    if (projection.closing==null) s("Nilai di luar batas","Amount out of range")
                    else projection.count.toString()+s(" transaksi terencana"," scheduled entries"),
                    amount=projection.closing,glyph=LajurGlyph.Calendar)
            }
        }
    }
    RevealItem(2) {
        Label(s("Saldo harian","Daily balances"),14,true)
        CatalogGroup {
            month.points.forEachIndexed { index, point ->
                if(index>0) SheetRule()
                val previous=month.points.getOrNull(index-1)?.value ?: month.opening
                val change=Math.subtractExact(point.value,previous)
                CatalogRow(s.day(point.date),if(change==0L) s("Tetap","Unchanged") else s.money(change,true),amount=point.value,selected=selected==index,
                    modifier=Modifier.testTag("balance-day-$index"),open={selected=index})
            }
        }
    }
}

@Composable
private fun Lab(tuning: Tuning, opticalPreview: Boolean, model: LabModel) {
    val s = style
    var paste by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    fun apply(next: Tuning) { model.update { copy(tuning = next) }; invalid = false }
    @Composable fun Adjust(name: String, value: Int, range: IntRange, change: (Int) -> Unit) {
        Label("$name  $value", 14, true)
        Slider(value.toFloat(), { change(it.roundToInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1, modifier = Modifier.semantics { contentDescription = name })
    }
    Label(s("Pengaturan sesi · skema 1", "Session settings · schema 1"), color = s.muted)
    Adjust(s("Opasitas (%)", "Opacity (%)"), tuning.opacity, 86..100) { apply(tuning.copy(opacity = it)) }
    Adjust(s("Sudut (dp)", "Radius (dp)"), tuning.radius, 20..32) { apply(tuning.copy(radius = it)) }
    Adjust(s("Fokus latar (dp)", "Background blur (dp)"), tuning.blur, 0..6) { apply(tuning.copy(blur = it)) }
    Action(s("A · Bawaan", "A · Default"), Modifier.fillMaxWidth()) {
        model.update { copy(tuning = Tuning(), opticalPreview = true) }; invalid = false
    }
    Action(s("B · Solid", "B · Opaque"), Modifier.fillMaxWidth()) {
        model.update { copy(tuning = Tuning(solid = true), opticalPreview = false) }; invalid = false
    }
    // Session-only comparison, separate from the strict tuning JSON schema.
    Action(if(opticalPreview) s("Matikan kaca", "Turn glass off")
        else s("Aktifkan kaca", "Turn glass on"), Modifier.fillMaxWidth().testTag("optical-preview")) {
        model.update { copy(opticalPreview = !opticalPreview, tuning = tuning.copy(solid = false)) }
    }
    LocalFrameProbe.current?.let { meter ->
        var report by remember(meter, s.english) { mutableStateOf(meter.summary(s.english)) }
        var active by remember(meter) { mutableStateOf(meter.active) }
        Label(s("Waktu render", "Frame timing"), 16, true)
        Label(report, 13, color = s.muted)
        Action(if (active) s("Berhenti dan lihat hasil", "Stop and show results")
            else s("Mulai pengukuran", "Start measurement"), Modifier.fillMaxWidth()) {
            if (meter.active) meter.stop() else meter.start()
            active = meter.active
            report = meter.summary(s.english)
        }
    }
    androidx.compose.foundation.text.selection.SelectionContainer { Label(tuning.encode(), 13) }
    Field(paste, s("Tempel JSON", "Paste JSON"), "preset") { paste = it.take(257) }
    Action(s("Terapkan", "Apply"), Modifier.fillMaxWidth()) {
        runCatching { Tuning.decode(paste) }.onSuccess { apply(it) }.onFailure { invalid = true }
    }
    if (invalid) Label(s("Format atau nilai tidak valid", "Invalid schema or value"), color = s.red)
}
