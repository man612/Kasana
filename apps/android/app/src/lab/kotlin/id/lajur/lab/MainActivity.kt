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
    val english = LocalConfiguration.current.locales[0].language == "en"
    val theme = remember(dark, english) { Style(dark, english) }
    val ledger = shell.ledger
    BackHandler(!shell.hasPanel && shell.tab != Tab.Dashboard) { model.update { back() } }
    CompositionLocalProvider(LocalStyle provides theme) {
        Box(Modifier.fillMaxSize().background(theme.canvas), contentAlignment = Alignment.Center) {
            if (ledger == null) {
                if (shell.failed) Action(theme("Gagal memuat. Coba lagi", "Could not load. Retry"), onClick = model::load)
                else CircularProgressIndicator(color = theme.text)
            } else {
                val scrolls = Tab.entries.map { rememberLazyListState() }
                val blur = if (Build.VERSION.SDK_INT >= 31) shell.backdropBlur else 0
                val canvas by animateColorAsState(theme.canvas, label = "Theme")
                Box(Modifier.fillMaxSize().background(canvas).blur(blur.dp).safeDrawingPadding()
                    .testTag("main"), contentAlignment = Alignment.TopCenter) {
                    val scroll = scrolls[shell.tab.ordinal]
                    Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                            Label("Lajur.", 22, true)
                            Spacer(Modifier.width(7.dp))
                            Label("LAB", 9, true, theme.muted, Modifier.clip(CircleShape)
                                .background(theme.field).padding(horizontal = 6.dp, vertical = 3.dp))
                            Spacer(Modifier.weight(1f))
                            Box(Modifier.size(48.dp).clip(CircleShape)
                                .background(theme.card).testTag("directory")
                                .clickable(role = Role.Button) { model.update { copy(panel = Panel.Directory) } }
                                .semantics { contentDescription = theme("Menu", "Menu") }, contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(18.dp)) {
                                    for (i in 0..2) drawLine(theme.text, Offset(0f, size.height * (.22f + .28f * i)),
                                        Offset(if (i == 2) size.width * .64f else size.width, size.height * (.22f + .28f * i)),
                                        1.15.dp.toPx(), StrokeCap.Round)
                                }
                            }
                        }
                        Workspace(session, ledger, scroll, model)
                    }
                    Dock(shell.tab, model, shell.opaqueDock, Modifier.align(Alignment.BottomCenter))
                }
                if (shell.hasPanel) ActivePanel(session, ledger, model)
            }
        }
    }
}


internal data class ShellState(
    val ledger: Ledger?, val tab: Tab, val dark: Boolean?, val failed: Boolean,
    val hasPanel: Boolean, val backdropBlur: Int, val opaqueDock: Boolean
)

internal fun Session.shell(): ShellState = ShellState(ledger, tab, dark, failed, panel != null,
    if (panel != null && !tuning.solid) tuning.blur else 0, tuning.solid || panel != null)

@Composable
private fun ActivePanel(source: State<Session>, ledger: Ledger, model: LabModel) {
    val session = source.value
    if (session.panel != null) Overlay(session, ledger, model)
}
