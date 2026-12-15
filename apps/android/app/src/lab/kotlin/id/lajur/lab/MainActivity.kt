package id.lajur.lab

import android.os.Bundle
import android.os.Build
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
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
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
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
    BackHandler(!shell.hasPanel && shell.tab != Tab.Dashboard) { model.update { back() } }
    val reduced = animationsDisabled()
    CompositionLocalProvider(LocalStyle provides theme, LocalReducedMotion provides reduced) {
        Box(Modifier.fillMaxSize().background(theme.canvas), contentAlignment = Alignment.Center) {
            if (ledger == null) {
                if (shell.failed) Action(theme("Gagal memuat. Coba lagi", "Could not load. Retry"), onClick = model::load)
                else CircularProgressIndicator(color = theme.text)
            } else {
                val scrolls = Tab.entries.map { rememberLazyListState() }
                val blur = if (Build.VERSION.SDK_INT >= 31) shell.backdropBlur else 0
                val canvas = animateColorAsState(theme.canvas, animationSpec = if (reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(220), label = "Theme")
                val glass = rememberGlassSource(!shell.opaqueDock && !reduced)
                CompositionLocalProvider(LocalGlassSource provides glass) {
                Box(Modifier.fillMaxSize().drawBehind { drawRect(canvas.value) }.blur(blur.dp).safeDrawingPadding()
                    .testTag("main"), contentAlignment = Alignment.TopCenter) {
                    val scroll = scrolls[shell.tab.ordinal]
                    Column(Modifier.widthIn(max = 720.dp).fillMaxSize().captureGlass(glass)
                        .background(theme.canvas).padding(horizontal = 16.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 54.dp), verticalAlignment = Alignment.CenterVertically) {
                            Label("Lajur.", 25, true)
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
                        Workspace(session, ledger, scroll, model)
                    }
                    Dock(shell.tab, model, shell.opaqueDock, Modifier.align(Alignment.BottomCenter))
                }
                }
                ActivePanel(session, ledger, model)
            }
        }
    }
}


internal data class ShellState(
    val ledger: Ledger?, val tab: Tab, val dark: Boolean?, val failed: Boolean,
    val hasPanel: Boolean, val backdropBlur: Int, val opaqueDock: Boolean, val english: Boolean?
)

internal fun Session.shell(): ShellState = ShellState(ledger, tab, dark, failed, panel != null,
    if (panel != null && !tuning.solid) tuning.blur else 0, tuning.solid || panel != null, english)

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
