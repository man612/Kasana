package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.shadow
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import id.lajur.mobile.BalanceTrial
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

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
    val forceSolid = concealed || settings.solid || session.general.lightweight
    val alert = concealed || panel in setOf(Panel.Duplicate,Panel.OptionalDraftRemove,Panel.TemplateDiscard,Panel.TemplateDelete,Panel.TemplateApply,Panel.Discard, Panel.Delete, Panel.MetadataDelete, Panel.GroupRemove, Panel.GroupDelete,Panel.GoalDelete,Panel.TrackerDelete,Panel.TrackerUnlink,Panel.TrashPurge,Panel.TrashPurgeAll,Panel.TrashRestoreAll,Panel.BillSkip,Panel.BillDelete,Panel.BudgetLineDelete,Panel.LoanPaymentDelete,Panel.LoanDelete,Panel.LoanUnlink,Panel.AccountGroupUnlink,Panel.AccountGroupDelete,Panel.VehicleDelete,Panel.CsvBatchDelete,Panel.AutomationDiscard,Panel.AutomationDelete,Panel.ReconcileRestore,Panel.TransferConfirm,Panel.PortfolioDelete,Panel.PortfolioEventDelete,Panel.VenturePlatformDelete,Panel.VentureDealDelete,Panel.VentureEventDelete,Panel.PayeeBulkConfirm)
    // Alert text, full-height panels and private views never sample the book.
    val directory = panel == Panel.Directory
    val wide = wideSections()
    val split = wide && (panel==Panel.Report || session.settingsPage()!=null)
    val opaque = forceSolid || alert || directory || split || LocalFlatControls.current
    val source = LocalGlassSource.current.takeUnless { opaque }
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
    val staged = !alert && !internalPicker && !picker && !concealed && !directory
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
        else reveal.animateTo(target, tween(if(closing) Motion.SheetExit else if(alert || picker) Motion.PickerDuration else Motion.SheetTravel,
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
            Modifier.animateContentSize(Motion.sheetResize(), alignment = Alignment.TopCenter)
        LaunchedEffect(panel, closing, review) {
            if (closing || panel != Panel.Editor || review != null) { focus.clearFocus(force = true); keyboard?.hide() }
        }
        Box(Modifier.fillMaxSize().drawWithContent {
            drawRect(if(concealed)s.canvas else Color.Black.copy(alpha = (if (alert) .54f else if (s.dark) .46f else .35f) * dim.value.coerceIn(0f, 1f)))
            drawContent()
        }.testTag("backdrop"),
            contentAlignment = when { alert -> Alignment.Center; directory -> Alignment.TopEnd; else -> Alignment.BottomCenter }) {
            Box(Modifier.matchParentSize()
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = exit)
                .clearAndSetSemantics { })
            val outline = RoundedCornerShape(settings.radius.dp)
            Box(Modifier.safeDrawingPadding().imePadding().padding(if (alert) 22.dp else 9.dp)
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
                // The measured parent always paints the whole sheet. No shader,
                // alpha transition or optional child owns this opaque surface.
                .shadow(if (reduced) 0.dp else 12.dp, outline, clip = false)
                .clip(outline).background(s.popup)
                .border(1.dp, s.text.copy(alpha = if (s.dark) .18f else .11f), outline)
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
            ) {
                // This non-measuring sibling cannot obscure a field, consume input
                // or affect the sheet's intrinsic height, even during IME resize.
                if (!opaque && source != null) Box(Modifier.matchParentSize()) {
                    Spacer(Modifier.fillMaxWidth().height(72.dp).sheetFace(settings, source, opaque))
                }
                Column(Modifier.fillMaxWidth()
                .then(if (directory || split) Modifier.fillMaxHeight() else Modifier)
                .onSizeChanged { visibleHeight = it.height }
                .then(heightMotion)
                .onSizeChanged { contentHeight = it.height }
                .padding(horizontal = if (panel==Panel.DatePicker) 12.dp else LajurSpacing.inset).padding(bottom = LajurSpacing.inset)
            ) {
                if(concealed) {
                    Label(title,13,true,s.muted,Modifier.padding(horizontal=4.dp,vertical=16.dp).semantics{heading()})
                }
                if (!alert) {
                    Column(handle.fillMaxWidth().then(if(contentReveal == null) Modifier else Modifier.revealAt(contentReveal,-1,6f,.48f,staged)), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(8.dp))
                        Box(Modifier.size(40.dp, 4.dp).graphicsLayer {
                            scaleX = 1f + .18f * (drag / 124.dp.toPx()).coerceIn(0f,1f)
                        }.background(s.muted.copy(.56f), CircleShape))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(48.dp), contentAlignment=Alignment.Center) {
                            if (panel == Panel.Editor && review == null && session.draft?.templateVisible() == true) {
                                TemplateShortcut(templateFocus, !session.saving && !closing) {
                                    opener = Panel.Templates
                                    model.update { if (draft?.key == draftKey) openTemplates() else this }
                                }
                            }
                            }
                            Label(title, 17, true, modifier = Modifier.weight(1f).semantics { heading() },
                                align = androidx.compose.ui.text.style.TextAlign.Center)
                            val close = s("Tutup", "Close")
                            Box(Modifier.testTag("close").size(48.dp).clip(CircleShape)
                                .motionIconClick(enabled = !session.saving && !closing, onClick = exit)
                                .semantics { contentDescription = close }, contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(LajurSpacing.iconFace).graphicsLayer {
                                    val p = contentReveal?.let { Motion.revealGeometry(it.value, 2) } ?: 1f
                                    rotationZ = -32f * (1f - p)
                                    scaleX = .76f + .24f * p
                                    scaleY = scaleX
                                }.floatingControl(ControlRole.Close, null, true)) {
                                    val arm = size.width * .16f
                                    for (side in listOf(-1f, 1f)) {
                                        val line = Offset(arm, arm * side)
                                        drawLine(s.text, center - line, center + line, 1.8.dp.toPx(), StrokeCap.Round)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                }
                if(!alert && !closing)SheetSaveWarning(model,session)
                CompositionLocalProvider(LocalReveal provides contentReveal, LocalSheetContent provides true,
                    LocalSheetClock provides (if (staged) contentReveal else null),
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
                        val remaining = if(concealed || alert || reduced) 0f else 1f - paneMotion.value
                        translationX = (if(panel == Panel.Editor) -24.dp.toPx() else 24.dp.toPx()) * remaining
                        scaleX = 1f - .015f * remaining
                        scaleY = scaleX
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
                                DesignLab(settings, session.opticalPreview, model)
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
                        .background(s.popup).padding(top=LajurSpacing.related)
                        .then(if (contentReveal == null) Modifier else Modifier.revealAt(contentReveal,5,9f,.3f,staged))) {
                        if (review!=null && review.draft.kind==Kind.Transfer)
                            TransferMatchActions(review,model,!session.saving&&!closing,exit)
                        else if (review != null) SimilarEntryActions(review, model, !session.saving && !closing, exit)
                        else EntryFooter(session, ledger, model, closing, transferPending)
                    }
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
