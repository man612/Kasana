package id.lajur.lab

import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.*
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

class MainActivity : ComponentActivity() {
    internal val model: LabModel by viewModels()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (!BuildConfig.LAB_CAPTURE_ALLOWED) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent { LabApp(model) }
    }
}

@Composable
private fun LabApp(model: LabModel) {
    val session = model.state.collectAsStateWithLifecycle()
    val shell by remember(session) {
        derivedStateOf(structuralEqualityPolicy()) { session.value.shell() }
    }
    val dark = shell.dark ?: isSystemInDarkTheme()
    val english = shell.english ?: (LocalConfiguration.current.locales[0].language == "en")
    val theme = remember(dark, english) { Style(dark, english) }
    val ledger = shell.ledger
    val identity by remember(session){derivedStateOf(structuralEqualityPolicy()){session.value.identityLab}}
    BackHandler(identity==null && !shell.hasPanel && shell.tab != Tab.Dashboard) { model.update { back() } }
    val reduced = animationsDisabled() || shell.lightweight
    CompositionLocalProvider(LocalStyle provides theme, LocalReducedMotion provides reduced) {
        Box(Modifier.fillMaxSize().background(theme.canvas), contentAlignment = Alignment.Center) {
            val activeIdentity=identity
            if(activeIdentity!=null) IdentityScreen(activeIdentity,model)
            else if (ledger == null) {
                if (shell.failed) Action(theme("Gagal memuat. Coba lagi", "Could not load. Retry"), onClick = model::load)
                else CircularProgressIndicator(color = theme.text)
            } else {
                val scrolls = Tab.entries.map { rememberLazyListState() }

                val canvas = animateColorAsState(theme.canvas, animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(220), label = "Theme")
                val glass = rememberGlassSource(!shell.opaqueDock)
                CompositionLocalProvider(LocalGlassSource provides glass) {
                Box(Modifier.fillMaxSize().drawBehind { drawRect(canvas.value) }.safeDrawingPadding()
                    .then(if (shell.hasPanel) Modifier.clearAndSetSemantics {} else Modifier).testTag("main"), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 720.dp).fillMaxSize().captureGlass(glass)
                        .background(theme.canvas).padding(horizontal = 12.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                            Label("Lajur.", 22, true)
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.size(48.dp).clip(CircleShape)
                                .background(theme.card).testTag("directory")
                                .motionClick { model.update { copy(panel = Panel.Directory) } }
                                .semantics { contentDescription = theme("Menu", "Menu") }, contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(18.dp)) {
                                    val side = size.width * .37f
                                    val gap = size.width * .18f
                                    for (i in 0..3) drawRoundRect(theme.text,
                                        topLeft = Offset(size.width * .04f + (i % 2) * (side + gap), size.height * .04f + (i / 2) * (side + gap)),
                                        size = Size(side, side), cornerRadius = CornerRadius(1.8.dp.toPx()),
                                        style = androidx.compose.ui.graphics.drawscope.Stroke(1.15.dp.toPx()))
                                }
                            }
                        }
                        StorageNotice(model)
                        AnimatedContent(shell.tab, modifier = Modifier.weight(1f).pointerInput(shell.tab, shell.hasPanel) {
                            if (!shell.hasPanel) {
                                var distance = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { distance = 0f },
                                    onDragCancel = { distance = 0f },
                                    onDragEnd = {
                                        val step = when {
                                            distance < -64.dp.toPx() -> 1
                                            distance > 64.dp.toPx() -> -1
                                            else -> 0
                                        }
                                        if (step != 0) model.update {
                                            if (panel == null) copy(tab = Tab.entries[(tab.ordinal + step).coerceIn(0, Tab.entries.lastIndex)], saved = false) else this
                                        }
                                    }
                                ) { change, dx ->
                                    distance += dx
                                    change.consume()
                                }
                            }
                        }, transitionSpec = {
                            val direction = if (targetState.ordinal >= initialState.ordinal) 1 else -1
                            if (reduced) (EnterTransition.None togetherWith ExitTransition.None)
                            else (fadeIn(tween(230)) + slideInHorizontally(spring(.88f, 420f)) { direction * it / 18 }) togetherWith
                                (fadeOut(tween(145)) + slideOutHorizontally(tween(180)) { -direction * it / 28 })
                        }, label = "Workspace transition") { shownTab ->
                            Box(Modifier.fillMaxSize().then(if (shownTab != shell.tab) Modifier.clearAndSetSemantics {} else Modifier)) {
                                Workspace(session, ledger, scrolls[shownTab.ordinal], model, shownTab)
                            }
                        }
                    }
                    Dock(shell.tab, model, shell.opaqueDock, Modifier.align(Alignment.BottomCenter))
                }
                ActivePanel(session, ledger, model)
                }
            }
        }
    }
}


internal data class ShellState(
    val ledger: Ledger?, val tab: Tab, val dark: Boolean?, val failed: Boolean,
    val hasPanel: Boolean, val backdropBlur: Int, val opaqueDock: Boolean, val english: Boolean?, val lightweight: Boolean=false
)

internal fun Session.shell(): ShellState = ShellState(ledger, tab, dark, failed, panel != null,
    if (panel != null && !tuning.solid && !general.lightweight) tuning.blur else 0, tuning.solid || general.lightweight, english, general.lightweight)

@Composable
private fun ActivePanel(source: State<Session>, ledger: Ledger, model: LabModel) {
    val session = source.value
    val reduced = LocalReducedMotion.current
    // Retain only the last visual snapshot for the closing transition. All real
    // sheet state, draft decisions and writes still belong to LabModel.
    var exitingSnapshot by remember { mutableStateOf<Session?>(null) }
    if (session.panel != null) {
        SideEffect { exitingSnapshot = session }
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
        DiskStatus.ReadFailed -> s("Salinan lokal tidak bisa dibuka. Sesi ini sementara.","Local copy unavailable. This session is temporary.")
        DiskStatus.WriteFailed -> s("Perubahan belum tersimpan di perangkat.","Changes are not saved to this device.")
        DiskStatus.DeleteFailed -> s("Salinan lokal mungkin masih ada.","Local copy may still exist.")
        else -> return
    }
    Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("storage-notice")
        .motionClick { model.update { copy(panel=Panel.General) } }
        .semantics { liveRegion=LiveRegionMode.Polite },verticalAlignment=Alignment.CenterVertically) {
        Label(message,13,true,s.red,Modifier.weight(1f))
        Label(s("Periksa","Review"),13,true,s.text,Modifier.padding(start=8.dp))
    }
}
