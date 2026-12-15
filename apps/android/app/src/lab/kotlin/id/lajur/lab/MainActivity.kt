package id.lajur.lab

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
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
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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
    val session by model.state.collectAsStateWithLifecycle()
    val dark = session.dark ?: isSystemInDarkTheme()
    val english = LocalConfiguration.current.locales[0].language == "en"
    val theme = remember(dark, english) { Style(dark, english) }
    val ledger = session.ledger
    BackHandler(session.panel == null && session.tab != Tab.Dashboard) { model.update { back() } }
    CompositionLocalProvider(LocalStyle provides theme) {
        Box(Modifier.fillMaxSize().background(theme.canvas), contentAlignment = Alignment.Center) {
            if (ledger == null) {
                if (session.failed) Action(theme("Gagal memuat. Coba lagi", "Could not load. Retry"), onClick = model::load)
                else CircularProgressIndicator(color = theme.text)
            } else {
                val scrolls = Tab.entries.map { rememberLazyListState() }
                val blur = if (session.panel != null && !session.tuning.solid) session.tuning.blur else 0
                val canvas by animateColorAsState(theme.canvas, label = "Theme")
                Box(Modifier.fillMaxSize().background(canvas).blur(blur.dp).safeDrawingPadding()
                    .testTag("main"), contentAlignment = Alignment.TopCenter) {
                    Column(Modifier.widthIn(max = 720.dp).fillMaxSize().padding(horizontal = 16.dp)) {
                        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                            Label("Lajur.", 24, true)
                            Spacer(Modifier.width(8.dp))
                            Label("LAB", 11, true, theme.muted, Modifier.weight(1f))
                            Box(Modifier.size(48.dp).clip(CircleShape).testTag("directory")
                                .clickable(role = Role.Button) { model.update { copy(panel = Panel.Directory) } }
                                .semantics { contentDescription = theme("Menu", "Menu") }, contentAlignment = Alignment.Center) {
                                Canvas(Modifier.size(22.dp)) {
                                    for (i in 0..2) drawLine(theme.text, Offset(0f, size.height * (.2f + .3f * i)),
                                        Offset(if (i == 2) size.width * .7f else size.width, size.height * (.2f + .3f * i)),
                                        1.4.dp.toPx(), StrokeCap.Round)
                                }
                            }
                        }
                        Workspace(session, ledger, scrolls[session.tab.ordinal], model)
                    }
                    Dock(session.tab, model, session.tuning.solid || session.panel != null, Modifier.align(Alignment.BottomCenter))
                }
                if (session.panel != null) Overlay(session, ledger, model)
            }
        }
    }
}

@Composable
private fun Dock(active: Tab, model: LabModel, opaque: Boolean, modifier: Modifier) {
    val s = style
    val face = s.card.copy(alpha = if (opaque) 1f else .97f)
    val large = LocalDensity.current.fontScale > 1.2f
    Row(modifier.widthIn(max = 490.dp).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(Modifier.weight(1f).clip(CircleShape).background(face).padding(4.dp)) {
            val compact = maxWidth < 273.dp || large
            val cell = minOf(48.dp, maxWidth / 4)
            val activeWidth = maxWidth - cell * 3
            val slotHeight = if (compact) 64.dp else 52.dp
            val left by animateDpAsState(cell * active.ordinal, spring(.84f, 310f), label = "Active travel")
            Box(Modifier.offset(x = left).width(activeWidth).height(slotHeight).background(s.text, CircleShape))
            Tab.entries.forEach { tab ->
                val selected = active == tab
                val x by animateDpAsState(cell * tab.ordinal + if (tab.ordinal > active.ordinal) activeWidth - cell else 0.dp,
                    spring(.84f, 310f), label = "Tab position")
                val width = if (selected) activeWidth else cell
                val ink = if (selected) s.canvas else s.text
                val name = s.tab(tab)
                Box(Modifier.offset(x = x).size(width, slotHeight).testTag(tab.name)
                    .clip(CircleShape).clickable(role = Role.Tab) { model.update { copy(tab = tab, saved = false) } }
                    .semantics { this.selected = selected; contentDescription = name }, contentAlignment = Alignment.Center) {
                    if (compact) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Glyph(tab, ink, selected)
                            if (selected && !large) Label(name, 11, true, ink)
                        }
                    } else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                        Glyph(tab, ink, selected)
                        if (selected) Label(name, 12, true, ink)
                    }
                }
            }
        }
        val add = s("Tambah transaksi", "Add transaction")
        Box(Modifier.size(60.dp).clip(CircleShape).background(s.text).testTag("add")
            .clickable(role = Role.Button, onClick = model::openEditor).semantics { contentDescription = add },
            contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(24.dp)) {
                drawLine(s.canvas, Offset(0f, center.y), Offset(size.width, center.y), 1.6.dp.toPx(), StrokeCap.Round)
                drawLine(s.canvas, Offset(center.x, 0f), Offset(center.x, size.height), 1.6.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun Glyph(tab: Tab, tone: Color, active: Boolean) {
    val phase by animateFloatAsState(if (active) 1f else 0f, spring(.75f, 250f), label = "Glyph")
    Canvas(Modifier.size(24.dp)) {
        val edge = Stroke(1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 24, pivot = Offset.Zero) {
            fun frame(x: Float, y: Float, w: Float, h: Float) =
                drawRoundRect(tone, Offset(x, y), Size(w, h), CornerRadius(2f), style = edge)
            when (tab) {
                Tab.Dashboard -> for (i in 0..3) frame(3f + i % 2 * 10, 3f + i / 2 * 10 + (1 - phase) * (i % 2), 7.5f, 7.5f)
                Tab.Accounts -> { frame(2f, 5f, 19f, 15f); frame(14f - phase, 10f, 8f, 5f); drawCircle(tone, 1f, Offset(17f, 12.5f)) }
                Tab.Journal -> {
                    frame(4f, 2f, 16f, 20f)
                    for (i in 0..2) drawLine(tone, Offset(8f, 8f + i * 4), Offset(13f + phase * (3 - i), 8f + i * 4), 1.15f, StrokeCap.Round)
                }
                Tab.Analysis -> for (i in 0..2) {
                    val h = 6f + (4 + 2 * phase) * i
                    frame(3f + 7 * i, 21f - h, 4f, h)
                }
            }
        }
    }
}
