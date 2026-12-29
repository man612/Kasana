package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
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

internal val popupShade = Color.Black

@Composable
internal fun Overlay(session: Session, ledger: Ledger, model: LabModel, closing: Boolean = false, onClosed: () -> Unit = {}): Unit = LajurSlot(UiPart.Overlay) {
    val original=style
    val panel=requireNotNull(session.panel)
    if(panel==Panel.Lab){
        DesignLabEnvironment { OverlayBody(session,ledger,model,closing,onClosed,false){} }
        return@LajurSlot
    }
    val switchable=panel==Panel.OAuthCallbackLab || (panel==Panel.OAuthConsent && !session.freeBeta)
    var language by remember(panel){mutableStateOf<Boolean?>(null)}
    val local=remember(original,language,switchable){
        if(switchable && language!=null)Style(original.dark,requireNotNull(language),original.accent,original.masked,original.tone) else original
    }
    CompositionLocalProvider(LocalStyle provides local){
        val policy = session.presentationPolicy()
        val body: @Composable () -> Unit = {
            OverlayBody(session,ledger,model,closing,onClosed,switchable){language=!local.english}
        }
        // Keep the same composition slot when switching between a page and a
        // guarded form. The directory query and parent list states live in it.
        FormExitHost(policy,session,local,leave = {
            if (!closing) model.update { navigateUp(panel,ledger,filteredMenu=false) }
        },content=body)
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable private fun OverlayBody(session:Session,ledger:Ledger,model:LabModel,closing:Boolean,
    onClosed:()->Unit,switchable:Boolean,changeLanguage:()->Unit): Unit = LajurSlot(UiPart.Page) {
    val s = style
    val panel = requireNotNull(session.panel)
    // Keep the lab slider and its portable JSON range independent of the book preference.
    val settings = SheetStyle(session.tuning, if (session.panel == Panel.Lab) session.tuning.radius.dp
        else session.general.sheetCorners.radius.dp, floating = panel == Panel.Directory)
    var exercise by remember(panel){mutableStateOf<TransferExercise?>(null)}
    val activeExercise=exercise
    val lab=LocalDesignLab.current
    val labPage=lab?.page
    val edits = LocalFormEdits.current
    val exit: () -> Unit = {
        if (!closing && !session.saving && edits?.requestExit() != true) {
            if(exercise!=null) exercise=null
            else if(lab!=null && lab.page!=null)lab.back()
            else model.update { if (this.panel == panel) back() else this }
        }
    }
    // A denial must cover the underlying balance as well as receipt text.
    // Suppress backdrop sampling and make the cover immediate, even mid-motion.
    val concealed=activeExercise?.privateState==true
    val policy = session.presentationPolicy()
    val scrollOwner = policy.scroll
    val page = policy.page
    val opaque = page || concealed || settings.tuning.solid || session.general.lightweight
    val source = LocalGlassSource.current.takeUnless { opaque }
    val confirmation = panel.confirmationSurface()
    val alert = concealed || confirmation != null
    val edgeSource = if (!LocalFlatControls.current && confirmation == SurfaceEffect.Backdrop) source else null
    val directory = panel == Panel.Directory
    val wide = wideSections()
    val split = wide && (panel==Panel.Report || session.settingsPage()!=null)
    LaunchedEffect(wide,session.settingsIndex) {
        if(!closing && wide && directory && session.settingsIndex) model.update {
            visitSetting(Panel.Directory,session.ledger,settingsLinks().first())
        }
    }
    val review = session.similar.takeIf { panel == Panel.Editor }
    val limit = policy.limit
    val title = policy.title(session, s, activeExercise != null)
    val reduced = LocalReducedMotion.current
    val picker = policy.action == PrimaryAction.Choose
    val sectionChoice = remember(sectionLinks(panel)) { ChoiceMotion() }
    val draftKey = session.draft?.key
    var directoryQuery by remember { mutableStateOf("") }
    // The pane subtree is keyed by panel. Keep the parent position above that key.
    val directoryList = remember { androidx.compose.foundation.lazy.LazyListState() }
    val directoryScope = remember { mutableStateOf(MenuScope.All) }
    val settingsScroll = remember(session.settingsIndex,session.settingsPreview) { ScrollState(0) }
    val scheduleState=remember { ScheduleState() }
    val editorScroll = remember(draftKey,review != null) { ScrollState(0) }
    // Retain positions for this visit only, never a ledger, row or rendered view.
    val positions = remember { mutableMapOf<Any, ScrollState>() }
    // A detail drill-down starts at the top. Keep the parent list and selection
    // only for the duration of this visit, including a round trip to an editor.
    val investmentQuery = if (panel==Panel.Investments || panel in investmentPages || session.reportFromInvestments)
        rememberReading("investment.query"){mutableStateOf("")} else null
    val investment = if (session.portfolioId != null && panel in investmentPages)
        rememberInvestmentVisit(session) else null
    val templateFocus = remember(draftKey) { FocusRequester() }
    var optionsOpen by remember(draftKey) { mutableStateOf(session.draft?.url?.let { !validLink(it) } == true) }
    var transferPending by remember(panel, draftKey, session.draft?.kind, session.draft?.payeeId) { mutableStateOf(false) }
    var opener by remember(draftKey) { mutableStateOf<Panel?>(null) }
    val returning = remember(panel, draftKey) { if (panel == Panel.Editor) opener else null }
    val paneKey: Any = when (panel) {
        Panel.Report -> session.report
        Panel.Directory -> panel to session.settingsIndex
        Panel.Editor -> panel to (review != null)
        else -> panel
    }
    val contentReveal = if (concealed || reduced) null else rememberReveal(paneKey,
        Motion.surfaceTime(picker || alert), closing)
    val chrome = if (reduced || page) null else rememberReveal(Unit, Motion.SheetEnter, closing)
    val family = sectionLinks(panel).firstOrNull()?.target ?: paneKey
    val paneMotion = changePhase(family, Motion.PickerDuration, Motion.EnterEase)
    var visibleHeight by remember(panel) { mutableIntStateOf(0) }
    var contentHeight by remember(panel) { mutableIntStateOf(0) }
    val navigate: () -> Unit = {
        val from = panel
        val expected = ledger
        if (activeExercise != null || labPage != null) exit()
        else model.update { navigateUp(from, expected,
            filteredMenu = directoryQuery.isNotBlank() || directoryScope.value != MenuScope.All) }
    }
    BackHandler(!closing) { if (!session.saving && edits?.requestExit() != true) navigate() }
    val focus = LocalFocusManager.current
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(panel, closing, review) {
        if (closing || policy.focus == EntryFocus.Reset || review != null) { focus.clearFocus(force = true); keyboard?.hide() }
    }
    if (limit == null && panel in setOf(Panel.Inventory,Panel.VehicleDetail,Panel.VehicleOverride,
            Panel.VehicleCreate,Panel.VehicleEdit,Panel.VehicleDelete)) {
        if (closing) {
            LaunchedEffect(Unit) { onClosed() }
            return@LajurSlot
        }
        CompositionLocalProvider(LocalPage provides true, LocalGlassSource provides null, LocalSheetContent provides false) {
            GaragePage(session, ledger, model) {
                if (!session.saving && edits?.requestExit() != true) navigate()
            }
        }
        return@LajurSlot
    }
    val destination: @Composable ColumnScope.() -> Unit = {
        val content: @Composable ColumnScope.() -> Unit = {
        key(panel, review,activeExercise,session.pickingHistory,if(panel==Panel.Report)session.report else null) {
            val scroll = when {
                limit == null && (activeExercise != null || scrollOwner == ScrollOwner.Content) -> Modifier
                // The footer gutter belongs outside the scroll viewport so the
                // caret cannot scroll flush against the save target.
                panel == Panel.Editor -> Modifier.padding(bottom=12.dp).drawWithContent {
                    val edge = (size.height + visibleHeight - contentHeight).coerceIn(0f, size.height)
                    clipRect(bottom = edge) { this@drawWithContent.drawContent() }
                }.fadedScroll(if (review == null) editorScroll else rememberScrollState())
                page && panel==Panel.PortfolioDetail && investment!=null -> Modifier.fadedScroll(investment.scroll())
                page -> Modifier.fadedScroll(if (panel == Panel.Planned) scheduleState.scroll
                    else positions.getOrPut(paneKey) { ScrollState(0) })
                panel==Panel.Lab -> Modifier.fadedScroll(key(labPage,lab?.nested?.value){rememberScrollState()})
                else -> Modifier.fadedScroll(rememberScrollState())
            }
            val travel = if (page || concealed || alert || paneMotion == null) Modifier else Modifier.graphicsLayer {
                val remaining = 1f - paneMotion.value
                translationX = (if(panel == Panel.Editor) -18.dp.toPx() else 18.dp.toPx()) * remaining
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f,0f)
                scaleY = 1f-.04f*remaining
                rotationY = (if (panel==Panel.Editor) -6f else 6f)*remaining
                cameraDistance = 800.dp.toPx()
            }
            Column(Modifier.weight(1f, fill = page).then(scroll).then(travel)
                .padding(bottom = if (panel == Panel.Editor) 0.dp else 8.dp),
                verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                if(switchable)Action(s("English","Bahasa Indonesia"),
                    Modifier.fillMaxWidth().testTag("identity-panel-language"),enabled=!closing){changeLanguage()}
                if (limit == null) CompositionLocalProvider(LocalReveal provides if(page) contentReveal else chrome) {
                    SectionTabs(session, model,sectionChoice)
                }
                if (limit != null) BetaNotice(limit, exit) else when (panel) {
                    Panel.Directory -> if(session.settingsIndex) SectionMenu(session,model,false,settingsScroll)
                        else DirectoryPanel(model, ledger, directoryQuery, directoryList, directoryScope) { directoryQuery = it }
                    Panel.Duplicate -> Confirmation(title,
                        s("Salinan dibuka sebagai draf dengan tanggal sesi ini. Transaksi asli tetap sama.",
                            "Create a new draft from the current details. The original stays unchanged. The date is reset to this session."),
                        s("Batal","Cancel"),s("Buat draf","Create draft"),"duplicate-confirm",
                        !session.saving&&!closing,false,exit,intent=ActionIntent.Primary,
                        subject=if(session.duplicateOrigin==Panel.Receipt)session.receipt?.let{s.entrySubject(it)}
                            else session.draft?.let { s.draftSubject(it) },symbol=LajurGlyph.Layers){model.update{confirmDuplicate()}}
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
                            session.pendingOptionalField!=null&&!session.saving&&!closing,false,exit,
                            subject=session.draft?.let { s.draftSubject(it) },symbol=LajurGlyph.Clear){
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
                                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                                    Badge(LajurGlyph.Wallet,s.green)
                                    Column(Modifier.weight(1f)) {
                                        Label(s("Saldo latihan","Practice balance"),12,color=s.muted)
                                        Label(balance,26,true,modifier=Modifier.testTag("trial-balance"))
                                    }
                                }
                                Spacer(Modifier.height(LajurSpacing.space(5)))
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
                    Panel.Discard -> Discard(title, exit, session.draft?.let { s.draftSubject(it) }) {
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
                        DesignLab(settings.tuning, session.opticalPreview, model)
                        if(labPage==null){
                            SheetRule()
                            ExerciseMenu { choice ->
                                if(exercise==null) exercise=TransferExercise(choice)
                            }
                        }
                    }
                    Panel.DatePicker -> CalendarPanel(requireNotNull(session.draft), ledger, model)
                    Panel.Payee -> PayeePicker(requireNotNull(session.draft), ledger, model)
                    Panel.Tags -> TagPicker(requireNotNull(session.draft), ledger, model)
                    Panel.Split -> SplitPanel(requireNotNull(session.draft), ledger, model)
                    Panel.Delete -> {
                        Confirmation(title, if(session.receipt?.transfer!=null)
                            s("Catatan keluar dan masuk dipindahkan bersama. Keduanya bisa dipulihkan dari Sampah.",
                                "The outgoing and incoming entries move together. Restore both from Trash.")
                        else s("Transaksi ini bisa dipulihkan dari Sampah.","You can restore this entry from Trash."),
                            s("Batal", "Cancel"), s("Pindah ke sampah", "Move to trash"), "confirm-delete",
                            !session.saving && !closing, session.saveFailed, exit, subject = session.receipt?.let { s.entrySubject(it) },
                            proceed = model::deleteReceipt)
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
                    Panel.Investments,Panel.PortfolioDetail,Panel.PortfolioEditor,Panel.PortfolioDelete,Panel.PortfolioEventEditor,Panel.PortfolioEventDelete -> PortfolioPanel(session,ledger,model,investment,investmentQuery)
                    Panel.Optimizations,Panel.Reconciliation,Panel.ReconcileConfirm,Panel.ReconcileRestore,Panel.TransferScan,Panel.TransferConfirm -> OptimizationPanel(session,ledger,model)
                    Panel.Automations,Panel.AutomationEditor,Panel.AutomationDiscard,Panel.AutomationDelete,Panel.AutomationHistory -> AutomationPanel(session,ledger,model)
                    Panel.General -> GeneralPanel(session,ledger,model)
                    Panel.Inventory,Panel.VehicleDetail,Panel.VehicleOverride -> Unit // full-width GaragePage above
                    Panel.VehicleCreate,Panel.VehicleEdit,Panel.VehicleDelete -> Unit
                    Panel.Loans,Panel.LoanDetail,Panel.LoanCreate,Panel.LoanEdit,Panel.LoanPay,Panel.LoanPaymentDetail,
                    Panel.LoanPaymentDelete,Panel.LoanCorrect,Panel.LoanDelete,Panel.LoanNote,Panel.LoanLink,Panel.LoanUnlink -> LoanPanel(session,ledger,model)
                    Panel.Budget,Panel.BudgetLineDetail,Panel.BudgetLineCreate,Panel.BudgetLineEdit,Panel.BudgetAssign,Panel.BudgetLineDelete,Panel.BudgetRename -> BudgetPanel(session,ledger,model)
                    Panel.Planned, Panel.Goals, Panel.Trackers,
                    Panel.PayeeDirectory, Panel.TagDirectory -> PlanningPanel(panel, ledger, model, scheduleState)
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
                            "group-confirm",group!=null && !session.saving && !closing,session.groupIssue!=null,exit,
                            subject=listOfNotNull(group?.let{it.name+" · "+it.transactionIds.size+s(" anggota"," members")}, if(removing) (ledger.entries.asSequence()+ledger.planned.asSequence())
                                .firstOrNull{it.id==member}?.let{s.entrySubject(it)} else null).joinToString("\n"),
                            symbol=if(removing)LajurGlyph.Group else null) {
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
            Row(Modifier.fillMaxWidth().weight(1f),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.content)){
                SectionMenu(session,model,true,if(panel==Panel.Report) rememberScrollState() else settingsScroll)
                Box(Modifier.fillMaxHeight().width(1.dp).background(s.field))
                Column(Modifier.weight(1f).fillMaxHeight().testTag("section-content"),content=content)
            }
        } else content()
    }
    if (page) {
        PageHost(panel, title, split, session.saving || session.documentBusy, navigate) {
            SheetSaveWarning(model, session)
            CompositionLocalProvider(LocalReveal provides contentReveal) { destination() }
        }
        return@LajurSlot
    }
    // Keep gesture, presentation and model lifecycles separate. Keyboard insets
    // are platform-owned; visual clocks are read inside layer/draw callbacks.
    val reveal = remember { Animatable(if (reduced) 1f else 0f) }
    val recoil = remember(panel) { Animatable(0f) }
    var drag by remember(panel,activeExercise) { mutableFloatStateOf(0f) }
    // Mount fields immediately. Reverse their visual sequence on dismissal.
    val dialogScale = if (alert) contentReveal else null
    val dim = remember { Animatable(if (reduced) 1f else 0f) }
    val shade = animateFloatAsState(popupDim(alert), if (reduced) snap() else
        tween(Motion.PickerDuration), label = "Popup depth")
    LaunchedEffect(closing, reduced) {
        val target = if (closing) 0f else 1f
        if (reduced) dim.snapTo(target) else dim.animateTo(target, tween(if(closing) Motion.exitTime(reveal.value) else Motion.SheetEnter,easing=FastOutSlowInEasing))
    }
    val closed by rememberUpdatedState(onClosed)
    LaunchedEffect(reduced, closing) {
        val target = if (closing) 0f else 1f
        if (reduced) reveal.snapTo(target)
        else reveal.animateTo(target, tween(if(closing) Motion.exitTime(reveal.value) else Motion.surfaceTime(alert || picker),
            easing=if(closing) Motion.ExitEase else Motion.EnterEase))
        if (closing) closed()
    }
    // Restrict dismissal to the header. A list scroll, slider scrub or text selection
    // must never move the window. Cancellation springs home, not through a dirty guard.
    val handle = Modifier.testTag("sheet-handle").pointerInput(panel, activeExercise, session.saving, reduced, closing) {
        if (session.saving || closing) return@pointerInput
        val pixelsPerDp=density
        coroutineScope {
            val velocity=MotionVelocity()
            fun restore() {
                val distance = drag
                drag = 0f
                if (!reduced) launch {
                    recoil.snapTo(distance)
                    recoil.animateTo(0f, spring(Motion.TravelDamping, Motion.TravelStiffness))
                }
            }
            detectVerticalDragGestures(
                onDragStart = { velocity.reset(); drag = recoil.value; launch { recoil.snapTo(0f) } },
                onDragCancel = { restore() },
                onDragEnd = {
                    if (sheetShouldDismiss(drag/pixelsPerDp,velocity.vertical(pixelsPerDp))) exit()
                    else restore()
                },
                onVerticalDrag = { change, dy ->
                    change.consume()
                    drag = (drag + dy).coerceIn(0f, 124.dp.toPx())
                    velocity.track(change, Offset(0f, drag))
                }
            )
        }
    }
    run {
        val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
        // Retarget measured sheet height only when the keyboard is not moving.
        // IME and safety insets remain controlled by the platform.
        // Read both heights only during placement/draw. Keep Save on the live
        // bottom edge even while the target content is much taller or shorter.
        val heightMotion = if (reduced || imeVisible || alert) Modifier else
            // The parent pins the bottom. Keep the handle and heading flush
            // with the moving top edge instead of leaving an empty upper panel.
            Modifier.animateContentSize(Motion.layoutSpring(), alignment = Alignment.TopCenter)
        Box(Modifier.fillMaxSize().testTag("backdrop"),
            contentAlignment = when { alert -> Alignment.Center; directory -> Alignment.TopEnd; else -> Alignment.BottomCenter }) {
            // Only the uniform scrim changes opacity. Keep the full sheet out
            // of this draw pass and make privacy fully opaque immediately.
            val scrim = if (concealed) Modifier.background(s.canvas) else
                Modifier.graphicsLayer {
                    compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.ModulateAlpha
                    alpha = shade.value * dim.value.coerceIn(0f, 1f)
                }.background(popupShade)
            Box(Modifier.matchParentSize().then(scrim)
                .clickable(remember { MutableInteractionSource() }, indication = null, onClick = exit)
                .clearAndSetSemantics { })
            // The surface reaches the navigation edge. Only interactive content
            // avoids the bottom inset. A floating menu or alert has four free sides.
            val anchored = !alert && !directory
            val safe = if (anchored) WindowInsets.safeDrawing.only(
                WindowInsetsSides.Top + WindowInsetsSides.Horizontal) else WindowInsets.safeDrawing
            val margin = if (alert) 22.dp else 10.dp
            Box(Modifier.windowInsetsPadding(safe).imePadding()
                .padding(start=margin, top=margin, end=margin, bottom=if (anchored) 0.dp else margin)
                .widthIn(max = if (alert) 340.dp else if (split) 1040.dp else if (directory) 370.dp else 560.dp).fillMaxWidth()
                .then(if (directory || split) Modifier.fillMaxHeight() else Modifier)
                .graphicsLayer {
                    val remaining = (1f - reveal.value).coerceIn(0f, 1f)
                    // Follow the same eased position in both directions. Reversing
                    // during entry must not change the distance or reset the pane.
                    val pane = 1f - (paneMotion?.value ?: 1f)
                    transformOrigin=androidx.compose.ui.graphics.TransformOrigin(
                        if(directory) .94f else .5f, when { directory->.04f; alert->.5f; picker->.28f; else->1f })
                    if(!concealed) alpha=Motion.sheetOpacity(reveal.value)
                    // The menu already scales about its top-end button. A second
                    // horizontal slide would push its actions off the screen.
                    translationY = when {
                        directory -> 0f
                        alert -> 12.dp.toPx() * maxOf(remaining,pane)
                        else -> drag + recoil.value + size.height * .42f * remaining
                    }
                    val compression = (drag / 124.dp.toPx()).coerceIn(0f, 1f)
                    val enterScale = dialogScale?.let { .72f + .28f * Motion.revealGeometry(it.value,0) } ?: 1f
                    scaleX = enterScale * (1f - (if(directory) .35f else .14f) * remaining - .018f * compression - (if(picker) .16f else 0f)*pane)
                    scaleY = enterScale * (1f - (if(directory) .52f else .17f) * remaining - (if(picker) .25f else 0f)*pane)
                }
                // The optical surface, rim and semantics must use the *animated*
                // outer bounds. Putting these after animateContentSize paints the
                // target child height immediately while only its container moves.
                .then(if (closing) Modifier.clearAndSetSemantics { } else Modifier.testTag("sheet").semantics { paneTitle = title })
                .then(if (alert) Modifier.alertFace(settings) else Modifier.sheetFace(settings, source, opaque))
                .pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
                .onSizeChanged { visibleHeight = it.height }, propagateMinConstraints = true
            ) {
                if (alert && edgeSource != null) {
                    // A sibling owns the optical edge, never the text or either action.
                    Box(Modifier.matchParentSize()) { ConfirmationEdge(settings, edgeSource) }
                } else if (!alert && source != null && !LocalFlatControls.current) {
                    Box(Modifier.matchParentSize()) { SheetGlassBand(settings, source) }
                }
                Column(Modifier.fillMaxWidth().then(heightMotion)
                .then(if (anchored) Modifier.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)) else Modifier)
                .onSizeChanged { contentHeight = it.height }
                .padding(horizontal = if (panel==Panel.DatePicker) 12.dp else LajurSpacing.inset).padding(bottom = LajurSpacing.inset)
            ) {
                if(concealed) {
                    Label(title,13,true,s.muted,Modifier.padding(horizontal=4.dp,vertical=16.dp).semantics{heading()})
                }
                if (!alert) {
                    Column(handle.fillMaxWidth().then(if(chrome == null) Modifier else Modifier.revealAt(chrome,0,6f,.48f)), horizontalAlignment = Alignment.CenterHorizontally) {
                        Spacer(Modifier.height(LajurSpacing.related))
                        Box(Modifier.size(36.dp, 4.dp).background(s.muted.copy(.42f), CircleShape))
                        Spacer(Modifier.height(LajurSpacing.caption))
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Label(title, 22, true, modifier = Modifier.weight(1f).padding(end=LajurSpacing.related).testTag("sheet-title").reform(changePhase(title),0).semantics { heading() })
                            if (panel == Panel.Editor && review == null) {
                                val showTemplate = session.draft?.templateVisible() == true
                                androidx.compose.animation.AnimatedVisibility(
                                    visible = showTemplate,
                                    modifier = if (showTemplate) Modifier else Modifier.clearAndSetSemantics {},
                                    enter = if (reduced) androidx.compose.animation.EnterTransition.None else
                                        androidx.compose.animation.expandHorizontally(Motion.layoutSpring(), expandFrom=Alignment.End) +
                                        androidx.compose.animation.scaleIn(initialScale=.54f,animationSpec=spring(Motion.ChoiceDamping,Motion.ChoiceStiffness)) +
                                        androidx.compose.animation.fadeIn(tween(Motion.PressDuration)),
                                    exit = if (reduced) androidx.compose.animation.ExitTransition.None else
                                        androidx.compose.animation.shrinkHorizontally(Motion.layoutSpring(), shrinkTowards=Alignment.End) +
                                        androidx.compose.animation.scaleOut(tween(Motion.ReleaseDuration), targetScale=.54f) +
                                        androidx.compose.animation.fadeOut(tween(Motion.PressDuration))
                                ) {
                                    val face = Modifier.size(LajurSpacing.iconFace).floatingControl(ControlRole.Close,source,opaque)
                                    TemplateShortcut(templateFocus,showTemplate && !session.saving && !closing,face) {
                                        opener = Panel.Templates
                                        model.update { if (draft?.key == draftKey && draft?.templateVisible()==true) openTemplates() else this }
                                    }
                                }
                            }
                            val close = s("Tutup", "Close")
                            val closePressure = remember(panel, reduced) { Animatable(0f) }
                            Box(Modifier.testTag("close").size(LajurSpacing.touchTarget).clip(CircleShape)
                                .motionIconClick(closePressure, enabled = !session.saving && !closing, onClick = exit)
                                .semantics {
                                    contentDescription = close
                                    // Scope this to the static close button only. Form tags can carry IDs.
                                    testTagsAsResourceId = BuildConfig.LAB_CAPTURE_ALLOWED
                                }, contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(LajurSpacing.iconFace).graphicsLayer {
                                    val p = chrome?.let { Motion.revealGeometry(it.value, 2) } ?: 1f
                                    rotationZ = -32f * (1f - p)
                                    scaleX = .76f + .24f * p
                                    scaleY = scaleX
                                }.floatingControl(ControlRole.Close, source, opaque, pressure = closePressure.asState())) {
                                    val arm = size.width * .16f
                                    for (side in listOf(-1f, 1f)) {
                                        val line = Offset(arm, arm * side)
                                        drawLine(s.text, center - line, center + line, 1.8.dp.toPx(), StrokeCap.Round)
                                    }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(LajurSpacing.control))
                }
                if(!alert && !closing)SheetSaveWarning(model,session)
                CompositionLocalProvider(LocalReveal provides contentReveal, LocalSheetContent provides true,
                    LocalSheetCardRadius provides (settings.radius - LajurSpacing.inset).coerceIn(12.dp,28.dp),
                    LocalSheetDelta provides { visibleHeight - contentHeight }) {
                destination()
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
            }
            if (closing) Box(Modifier.matchParentSize().pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }.clearAndSetSemantics { })
        }
    }
}

// Explicit allowlist. Discard, detach, bulk changes and deletion always have a
// solid face. A private exercise also removes the source before this decision.
internal fun Panel.confirmationSurface(): SurfaceEffect? = when (this) {
    Panel.Duplicate, Panel.TemplateApply, Panel.TrashRestoreAll,
    Panel.BillSkip, Panel.ReconcileRestore, Panel.TransferConfirm -> SurfaceEffect.Backdrop
    Panel.OptionalDraftRemove, Panel.TemplateDiscard, Panel.TemplateDelete,
    Panel.Discard, Panel.Delete, Panel.MetadataDelete,
    Panel.GroupRemove, Panel.GroupDelete, Panel.GoalDelete,
    Panel.TrackerDelete, Panel.TrackerUnlink, Panel.TrashPurge,
    Panel.TrashPurgeAll, Panel.BillDelete, Panel.BudgetLineDelete,
    Panel.LoanPaymentDelete, Panel.LoanDelete, Panel.LoanUnlink,
    Panel.AccountGroupUnlink, Panel.AccountGroupDelete, Panel.VehicleDelete,
    Panel.CsvBatchDelete, Panel.AutomationDiscard, Panel.AutomationDelete,
    Panel.PortfolioDelete, Panel.PortfolioEventDelete, Panel.VenturePlatformDelete,
    Panel.VentureDealDelete, Panel.VentureEventDelete, Panel.PayeeBulkConfirm -> SurfaceEffect.Solid
    else -> null
}


private fun Style.draftSubject(draft: Draft): String {
    val route = if (draft.kind == Kind.Transfer) draft.to?.name else draft.category.name
    return listOfNotNull(draft.from.name, route, draft.date?.let { day(it)+" "+it.year }, draft.amount?.let { money(it) })
        .joinToString(" · ")
}

internal fun Style.entrySubject(entry: Entry) =
    entry.account.name + " · " + day(entry.date) + " " + entry.date.year + " · " + money(entry.signed, true)
