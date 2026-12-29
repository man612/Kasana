package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.ui.input.nestedscroll.nestedScroll
import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal fun interface SyntheticSessionFactory {
    fun open(): SessionChannel
}

class MainActivity : ComponentActivity() {
    internal val model: LabModel by viewModels()
    private val motionPreferences: MotionPreferences by viewModels()
    internal lateinit var motionClock: MotionClock
        private set
    private val readings=ReviewMemory()
    private var frames: FrameProbe? = null

    override fun onSaveInstanceState(outState:Bundle){
        // Compose may have disposed its tree by onDestroy. Capture while mounted.
        model.reviewSnapshot=readings.snapshot(model.state.value)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy(){
        if(!isChangingConfigurations)model.reviewSnapshot=null
        super.onDestroy()
    }

    private val clockEvents = object : android.content.BroadcastReceiver() {
        override fun onReceive(context: android.content.Context, intent: android.content.Intent) {
            model.refreshClock()
        }
    }

    override fun onStart() {
        super.onStart()
        val events = android.content.IntentFilter().apply {
            addAction(android.content.Intent.ACTION_DATE_CHANGED)
            addAction(android.content.Intent.ACTION_TIME_CHANGED)
            addAction(android.content.Intent.ACTION_TIMEZONE_CHANGED)
        }
        androidx.core.content.ContextCompat.registerReceiver(this, clockEvents, events,
            androidx.core.content.ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onResume() {
        super.onResume()
        model.refreshClock()
    }

    override fun onStop() {
        frames?.stop()
        unregisterReceiver(clockEvents)
        super.onStop()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val synthetic = application as? SyntheticSessionFactory
        if (synthetic != null && model.isolatedAccess.value == null) {
            model.installIsolatedAccess(synthetic::open)
        }
        model.reportMemory=java.lang.ref.WeakReference(readings)
        readings.restore(model.reviewSnapshot,model.state.value)
        model.reviewSnapshot=null
        enableEdgeToEdge()
        if (!BuildConfig.LAB_CAPTURE_ALLOWED) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 31) frames = FrameProbe(window)
        val host = application as? MotionClockHost
        motionClock = host?.motionClock ?: MotionClock(motionPreferences)
        motionClock.read(contentResolver)
        val parent = if (host == null) window.decorView.createLifecycleAwareWindowRecomposer(motionClock, lifecycle) else null
        setContent(parent = parent) {
            // The isolated preview opens a temporary sample, never an existing book.
            if (host == null && savedInstanceState == null) LaunchedEffect(model) {
                val initial = model.state.first { it.firstRun || it.ledger != null }
                if (initial.firstRun && initial.ledger == null && model.storage.state.value == DiskStatus.Off) {
                    model.exploreSample()
                    val sample = model.state.first { it.ledger != null || it.firstRun }
                    if (sample.ledger != null && !sample.startedEmpty && model.storage.state.value == DiskStatus.Off) {
                        model.update { copy(english = false, panel = Panel.Inventory) }
                    }
                }
            }
            val storage by model.storage.state.collectAsStateWithLifecycle()
            // A capture-enabled demo build must not keep that allowance after
            // a saved book is opened. Keep it secure for this activity lifetime.
            val current = model.state.collectAsStateWithLifecycle()
            val blankOrigin by remember(current) { derivedStateOf { current.value.startedEmpty || current.value.identityLab != null } }
            val access by model.isolatedAccess.collectAsStateWithLifecycle()
            if (access != null || storage != DiskStatus.Off || blankOrigin) SideEffect {
                window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
            }
            CompositionLocalProvider(LocalReviewMemory provides readings, LocalFrameProbe provides frames){
                LabApp(model)
                // Some controls return only after the report has been recomputed.
                // Never carry their values into a different session or selection.
                val owner=current.value
                SideEffect { readings.checkOwner(owner) }
            }
        }
    }
}

@Composable
internal fun LabApp(model: LabModel) {
    val session = model.state.collectAsStateWithLifecycle()
    val lightweight by remember(session) { derivedStateOf { session.value.general.lightweight } }
    MotionEnvironment(lightweight) { MotionContent(model, session) }
}

@Composable
private fun MotionContent(model: LabModel, session: State<Session>) {
    // Privacy is a presentation boundary, not a change to the book or its values.
    val privateMoney by remember(session) { derivedStateOf { session.value.walletHidden } }
    val isolated by model.isolatedAccess.collectAsStateWithLifecycle()
    isolated?.let { access ->
        val theme = Style(isSystemInDarkTheme(), false, session.value.general.accent, privateMoney, session.value.general.surfaceTone)
        CompositionLocalProvider(LocalStyle provides theme) {
            PreferFastFrames(!LocalReducedMotion.current)
            Box(Modifier.fillMaxSize().background(theme.canvas).safeDrawingPadding().imePadding()) {
                AccessBookScreen(access, model)
            }
        }
        return
    }
    // Keep the registry and saved launch state independent of modal transitions.
    val picker by remember(session){derivedStateOf { session.value.importRequest }}
    ImportPicker(picker,model)
    val shell by remember(session) {
        derivedStateOf(structuralEqualityPolicy()) { session.value.shell() }
    }
    val dark = shell.dark ?: isSystemInDarkTheme()
    val identityLanguage by remember(session) {
        derivedStateOf { session.value.identityEnglish.takeIf { session.value.identityLab != null } }
    }
    val english = identityLanguage ?: shell.english ?: (LocalConfiguration.current.locales[0].language == "en")
    val theme = remember(dark, english, shell.accent, privateMoney, shell.surfaceTone) {
        Style(dark, english, shell.accent, privateMoney, shell.surfaceTone)
    }
    val ledger = shell.ledger
    val identity by remember(session){derivedStateOf(structuralEqualityPolicy()){session.value.identityLab}}
    BackHandler(identity==null && !shell.hasPanel && shell.tab != Tab.Dashboard) { model.update { back() } }
    val reduced = LocalReducedMotion.current
    val privacyPhase = androidx.compose.animation.core.animateFloatAsState(if(privateMoney) 1f else 0f,
        if(reduced) androidx.compose.animation.core.snap() else Motion.flowSpring(), label="Balance veil")
    val textures = rememberWalletTextures(ledger, !shell.lightweight && shell.tab == Tab.Dashboard)
    val powerSaving = PreferFastFrames(!reduced)
    val effects = allowMotionEffects(powerSaving)
    CompositionLocalProvider(LocalStyle provides theme, LocalMotionEffects provides effects,
        LocalWalletTextures provides textures, LocalPrivacyPhase provides privacyPhase,
        LocalFlatControls provides shell.opaqueDock) {
        Box(Modifier.fillMaxSize().background(theme.canvas), contentAlignment = Alignment.Center) {
            val activeIdentity=identity
            if(activeIdentity!=null) IdentityScreen(activeIdentity,model)
            else if (ledger == null) {
                if (session.value.creationFailed) CreationInterrupted(model::load)
                else if (session.value.firstRun) StartBook(model)
                else if (shell.failed) BookUnavailable(model.storage.state.collectAsStateWithLifecycle().value == DiskStatus.ReadFailed, model::load, model::temporarySample)
                else Column(Modifier.testTag("book-loading").padding(LajurSpacing.section),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(LajurSpacing.content)){
                    if(!reduced)CircularProgressIndicator(color=theme.blue)
                    Label(theme("Membuka buku…","Opening your book…"),16,true)
                }
            } else if (shell.clockConflict) {
                ClockReview(ledger, model)
            } else {
                val wide=wideSections()
                LaunchedEffect(wide,shell.tab) {
                    if(wide && shell.tab==Tab.Analysis) model.update {
                        if(tab!=Tab.Analysis || panel!=null || !sectionReady() || this.ledger!==ledger)this
                        else copy(panel=Panel.Report,report=ReportKind.Trends)
                    }
                }
                // Keep only viewport coordinates while reading a filtered journal.
                val accountList = androidx.compose.foundation.lazy.rememberLazyListState()
                val analysisList = androidx.compose.foundation.lazy.rememberLazyListState()
                val remote by model.directorySession.collectAsStateWithLifecycle()
                remote?.let { BindServerBook(it, model, shell.hasPanel) }
                BookWorkspace(model, shell.tab, shell.opaqueDock, shell.hasPanel, shell.swipeTabs,
                    pageOpen = shell.pageOpen,
                    opticalPreview = shell.allowLocalOptics(remote != null) && effects, navigationStyle = shell.navigationStyle,
                    edgeToEdgeList = remote == null,
                    header = { if (remote == null) StorageNotice(model) },
                    overlay = { ActivePanel(session, ledger, model) }) { shownTab, backdrop ->
                    val owner = remote
                    if (owner == null) Workspace(session, ledger, model, shownTab, backdrop, when (shownTab) {
                        Tab.Accounts -> accountList
                        Tab.Analysis -> analysisList
                        else -> null
                    })
                    else key(owner) { ServerCashPanel(owner, shownTab, model, shell.hasPanel) }
                }
            }
        }
    }
}


// Actions for a signed-in book are supplied together. A connected workspace
// must never let the dock, a swipe or the add button fall back to local state.
internal class BookNavigation(
    val owner: DirectorySession,
    val choose: (Tab) -> Unit,
    val add: () -> Unit
)

// Each visible workspace consumes only taps made while it owns the dock.
internal val LocalScrollHome = staticCompositionLocalOf<MutableSharedFlow<Unit>?> { null }

@Composable
internal fun OnScrollHome(owner: Any, move: suspend (Boolean) -> Unit) {
    val events = LocalScrollHome.current ?: return
    val reduced = LocalReducedMotion.current
    LaunchedEffect(owner, events, reduced) { events.collectLatest { move(reduced) } }
}

@Composable
internal fun BookWorkspace(model: LabModel, active: Tab, opaque: Boolean, panelOpen: Boolean, swipe: Boolean,
    navigation: BookNavigation? = null, showDock: Boolean = true, canAdd: Boolean = true,
    header: @Composable () -> Unit = {}, overlay: @Composable () -> Unit = {},
    opticalPreview: Boolean = false, edgeToEdgeList: Boolean = false,
    navigationStyle: NavigationStyle = NavigationStyle.Clear, pageOpen: Boolean = false, content: @Composable (Tab, GlassSource?) -> Unit): Unit = LajurSlot(UiPart.Workspace) {
    val theme = style
    val reduced = LocalReducedMotion.current
    val canvas = animateColorAsState(theme.canvas,
        animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(Motion.ThemeDuration),
        label = "Theme")
    // Only sibling controls may read the display list. Descendant icons
    // must never insert the source back into its own recording.
    val glass = rememberGlassSource(workspaceOpticsEnabled(opticalPreview, opaque), sharedBackdrop = true)
    val density=androidx.compose.ui.platform.LocalDensity.current.density
    val navigationEffect = navigationStyle.effective(glass != null, opaque || LocalFlatControls.current)
    val current=if(showDock && canAdd && !reduced && navigationEffect == NavigationStyle.Water)
        remember(density) { AddCurrent(density) } else null
    val dragScope = rememberCoroutineScope()
    // Keep incoming amounts inside the same inset while the new page settles.
    val pageInset = LajurSpacing.inset
    val pageTravel = with(androidx.compose.ui.platform.LocalDensity.current) { pageInset.roundToPx() }
    val displacement = remember(active, reduced) { DragOffset(dragScope) }
    val previewDrag by rememberUpdatedState(if (reduced) null else displacement)
    val currentNavigation by rememberUpdatedState(navigation)
    val home = remember(active) { MutableSharedFlow<Unit>(extraBufferCapacity=1) }
    CompositionLocalProvider(LocalScrollHome provides home, LocalGlassSource provides glass, LocalFlatControls provides (LocalFlatControls.current || opaque || !opticalPreview)) {
        val safe = if (edgeToEdgeList) WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom)
            else WindowInsets.safeDrawing
        // Keep root composition (list position, search and selection) but do not
        // place, draw or hit-test it while a full destination owns the window.
        val placement = if (!pageOpen) Modifier else Modifier.layout { measurable, constraints ->
            val root = measurable.measure(constraints)
            layout(root.width, root.height) {}
        }
        Box(Modifier.fillMaxSize().then(placement).drawBehind { drawRect(canvas.value) }.windowInsetsPadding(safe)
            .then(if (panelOpen) Modifier.clearAndSetSemantics {} else Modifier)
            .testTag("main"), contentAlignment = Alignment.TopCenter) {
            Column(Modifier.widthIn(max = 720.dp).fillMaxSize()
                .then(if(current!=null && !panelOpen) Modifier.nestedScroll(current) else Modifier)
                .background(theme.canvas).padding(horizontal = pageInset)) {
                CompositionLocalProvider(LocalGlassSource provides null) {
                header()
                AnimatedContent(active, modifier = Modifier.weight(1f).testTag("workspace-swipe").workspaceSwipe(
                    active, !panelOpen && swipe, model, navigation?.owner,
                    preview = { previewDrag?.track(it) }) { destination ->
                        currentNavigation?.choose?.invoke(destination)
                    }.graphicsLayer { translationX = displacement.value }, transitionSpec = {
                    val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                    if (reduced) EnterTransition.None togetherWith ExitTransition.None
                    // Never retain stale financial views for the exit.
                    // A meaningful shared-axis entrance replaces the empty fade.
                    else (slideInHorizontally(tween(Motion.DestinationEnter,easing=Motion.EnterEase)) { direction * pageTravel } +
                        fadeIn(tween(Motion.DestinationExit), initialAlpha = .78f)) togetherWith
                        ExitTransition.None
                }, label = "Workspace transition") { shown ->
                    if (shown == active) content(shown, glass)
                }
                }
            }
            if (showDock && !pageOpen) {
                Spacer(Modifier.align(Alignment.BottomCenter).widthIn(max = 720.dp).fillMaxWidth()
                    .height(84.dp).background(Brush.verticalGradient(
                        0f to theme.canvas.copy(alpha = 0f), .52f to theme.canvas.copy(alpha = .24f),
                        1f to theme.canvas.copy(alpha = .58f))))
                // While a sheet moves, both dock lenses sample the same static
                // workspace. Reuse only the small control strip. Its RenderNode
                // stays live and drops the layer for private / flat surfaces.
                val dockLayer = if (panelOpen && glass != null && !reduced)
                    Modifier.graphicsLayer {
                        compositingStrategy = androidx.compose.ui.graphics.CompositingStrategy.Offscreen
                    } else Modifier
                Dock(active, model, opaque, Modifier.align(Alignment.BottomCenter).then(dockLayer),
                    selectBookTab = navigation?.choose, addToBook = navigation?.add, canAdd = canAdd,current=current,covered=panelOpen, navigationStyle=navigationStyle)
            }
        }
        overlay()
    }
}

// Separate, non-interactive sibling. Only surface geometry is recorded.
// No amount, label, logo, editor, or financial display list enters the source.
@Composable
internal fun WorkspaceBackdrop(glass: GlassSource?, viewport: androidx.compose.foundation.lazy.LazyListState): Unit = LajurSlot(UiPart.Workspace) {
    if (glass == null) return@LajurSlot
    val s = style
    val density = androidx.compose.ui.platform.LocalDensity.current
    val edge = remember(density) { androidx.compose.ui.graphics.drawscope.Stroke(with(density) { 2.dp.toPx() }) }
    // Extend only the recorded sibling into the gutters. The dock and menu
    // project outside the list. Never expand the hit region of financial rows.
    LaunchedEffect(glass, viewport) {
        snapshotFlow { viewport.firstVisibleItemScrollOffset / 12 }
            .collect { glass.incidence = ((it % 16) - 8).let { step -> kotlin.math.abs(step) - 4 } }
    }
    Spacer(Modifier.fillMaxSize().layout { child, constraints ->
        val pad = LajurSpacing.inset.roundToPx()
        val box = child.measure(constraints.copy(minWidth = constraints.maxWidth + 2*pad,
            maxWidth = constraints.maxWidth + 2*pad))
        layout(constraints.maxWidth,box.height) { box.place(-pad,0) }
    }.captureGlass(glass).drawBehind {
        val gutter = LajurSpacing.inset.toPx()
        // Soft, non-financial studio reflections give an empty header a real
        // light/dark boundary for the lens to bend. No idle animation.
        val light = s.text.copy(if (s.dark) .125f else .085f)
        drawCircle(light, size.width*.48f, Offset(size.width*.76f, -size.width*.39f))
        drawCircle(s.blue.copy(.14f), size.width*.34f,
            Offset(size.width*.91f, size.height + size.width*.23f))
        val info = viewport.layoutInfo
        val radius = CornerRadius(LajurSpacing.cardRadius.toPx())
        val gap = LajurSpacing.caption.toPx()
        for (item in info.visibleItemsInfo) {
            val top = (item.offset - info.viewportStartOffset).toFloat()
            if (item.size > gap) {
                // Coarse planes follow the list. No label, bar length, row ID or value.
                val bounds = Size(size.width - 2*gutter, item.size - gap)
                drawRoundRect(s.field.copy(.64f), Offset(gutter, top), bounds, radius)
                drawRoundRect(s.text.copy(.14f), Offset(gutter, top), bounds, radius,
                    style = edge)
            }
        }
        for (mark in glass.reflections) {
            val point = mark.center
            if (point != Offset.Unspecified) drawCircle(mark.tone, mark.radius.toPx(), point - glass.origin)
        }
    })
}

internal data class ShellState(
    val ledger: Ledger?, val tab: Tab, val dark: Boolean?, val failed: Boolean,
    val hasPanel: Boolean, val backdropBlur: Int, val opaqueDock: Boolean, val english: Boolean?, val lightweight: Boolean=false, val clockConflict: Boolean=false,
    val swipeTabs: Boolean=true, val accent: InterfaceAccent=InterfaceAccent.Blue,
    val opticalPreview: Boolean=false, val surfaceTone:SurfaceTone=SurfaceTone.Ink,
    val navigationStyle:NavigationStyle=NavigationStyle.Clear, val pageOpen:Boolean=false
)

internal fun ShellState.allowLocalOptics(connected: Boolean): Boolean =
    opticalPreview && !opaqueDock && !lightweight && !connected

internal fun Session.shell(): ShellState = ShellState(ledger, tab, dark, failed, panel != null,
    if (panel != null && !showPage() && !tuning.solid && !general.lightweight) tuning.blur else 0, tuning.solid || general.lightweight, english, general.lightweight, clockConflict, general.swipeTabs, general.accent, opticalPreview, general.surfaceTone, general.navigationStyle, showPage())

@Composable
private fun ActivePanel(source: State<Session>, ledger: Ledger, model: LabModel) {
    val session = source.value
    val reduced = LocalReducedMotion.current
    // Retain only the last visual snapshot for the closing transition. All real
    // sheet state, draft decisions and writes still belong to LabModel.
    var exitingSnapshot by remember { mutableStateOf<Session?>(null) }
    if (session.panel != null) {
        SideEffect { exitingSnapshot = session.takeUnless { it.showPage() } }
    }
    val shown = session.takeIf { it.panel != null } ?: exitingSnapshot.takeUnless { reduced }
    if (shown != null) {
        Overlay(shown, ledger, model, closing = session.panel == null) {
            if (source.value.panel == null) exitingSnapshot = null
        }
    }
    LaunchedEffect(reduced, session.panel) {
        if (reduced && session.panel == null) exitingSnapshot = null
    }
}

@Composable
private fun StorageNotice(model: LabModel) {
    val status by model.storage.state.collectAsStateWithLifecycle()
    val s = style
    val message = when (status) {
        DiskStatus.Changed -> s("Salinan belum terverifikasi. Simpan otomatis berhenti.", "Device copy unverified. Autosave stopped.")
        DiskStatus.ReadFailed -> s("Salinan lokal tidak bisa dibuka. Sesi ini sementara.","Local copy unavailable. This session is temporary.")
        DiskStatus.WriteFailed -> s("Perubahan belum tersimpan di perangkat.","Changes are not saved to this device.")
        DiskStatus.DeleteFailed -> s("Salinan lokal mungkin masih ada.","Local copy may still exist.")
        else -> return
    }
    Row(Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top)).heightIn(min=LajurSpacing.touchTarget).testTag("storage-notice")
        .motionClick { model.update { copy(panel=Panel.General) } }
        .semantics { liveRegion=LiveRegionMode.Polite },verticalAlignment=Alignment.CenterVertically) {
        Label(message,13,true,s.red,Modifier.weight(1f))
        Label(s("Periksa","Review"),13,true,s.text,Modifier.padding(start=8.dp))
    }
}

// Opt-in, bounded in-memory diagnostics. Only durations and counters leave
// the frame callback. No transaction, route, text or screenshot is collected.
internal class FrameProbe(private val window: android.view.Window) {
    private val values = LongArray(1200)
    private val late = BooleanArray(values.size)
    private var cursor = 0
    private var count = 0
    private var droppedReports = 0
    private var worker: android.os.HandlerThread? = null
    private val listener = android.view.Window.OnFrameMetricsAvailableListener { _, metric, lost ->
        if (Build.VERSION.SDK_INT >= 31) {
            val duration = metric.getMetric(android.view.FrameMetrics.TOTAL_DURATION)
            val budget = metric.getMetric(android.view.FrameMetrics.DEADLINE)
            if (duration > 0L && budget > 0L) synchronized(this) {
                values[cursor] = duration
                late[cursor] = duration > budget
                cursor = (cursor + 1) % values.size
                count = minOf(count + 1, values.size)
                droppedReports += lost
            }
        }
    }
    val active get() = worker != null
    fun start() {
        if (active || Build.VERSION.SDK_INT < 31) return
        synchronized(this) { count = 0; cursor = 0; droppedReports = 0 }
        val thread = android.os.HandlerThread("LajurFrames")
        thread.start()
        worker = thread
        window.addOnFrameMetricsAvailableListener(listener, android.os.Handler(thread.looper))
    }
    fun stop() {
        val thread = worker ?: return
        window.removeOnFrameMetricsAvailableListener(listener)
        worker = null
        thread.quitSafely()
    }
    @Synchronized fun summary(english: Boolean): String {
        val hz = window.decorView.display?.refreshRate?.toInt() ?: 0
        if (count == 0) return "$hz Hz · " + if (english) "No samples" else "Belum ada sampel"
        val sample = values.copyOf(count).apply { sort() }
        fun percentile(n: Int) = String.format(java.util.Locale.ROOT, "%.2f",
            sample[(count * n - 1) / 100] / 1_000_000.0)
        val missed = (0 until count).count { late[it] }
        val label = if (english) "missed deadlines" else "melewati tenggat"
        val lost = if (english) "missed reports" else "laporan terlewat"
        return "$hz Hz · P95 ${percentile(95)} ms · P99 ${percentile(99)} ms\n" +
            "$missed/$count $label · $droppedReports $lost"
    }
}

internal val LocalFrameProbe = staticCompositionLocalOf<FrameProbe?> { null }
