package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.material3.SliderDefaults
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

// Synthetic, session-only. A single target lets us compare actual production springs,
// including reversals, without a second animator, replay scheduler or ledger subscription.
@Composable
internal fun MotionStudio() {
    val clock = LocalMotionClock.current ?: return
    val s = style
    val lab = LocalDesignLab.current ?: return
    val quiet = LocalReducedMotion.current
    var target by remember { mutableFloatStateOf(0f) }
    var revision by remember { mutableIntStateOf(0) }
    var shared by remember { mutableStateOf(false) }
    val mounts = remember { arrayOfNulls<Rect>(2) }
    var source by remember { mutableStateOf<Rect?>(null) }
    fun transfer() {
        source = mounts[if (shared) 1 else 0]
        shared = !shared
    }
    Card(Modifier.testTag("studio-clock")) {
        MotionProfilePicker()
        val speeds = listOf(.25f, .5f, 1f, 2f)
        Label(s("Kecepatan putar", "Playback speed"), 14, true)
        ChoiceSegments(listOf("¼×", "½×", "1×", "2×"), speeds.indexOf(clock.studioSpeed),
            tag = { "studio-speed-$it" }) { clock.studioSpeed = speeds[it] }
        Label(if (quiet) s("Gerakan mati", "Motion off") else
            s("Masuk halaman", "Page entrance") + " · " + (Motion.DestinationEnter * clock.scaleFactor).roundToInt() + " ms",
            13, color = s.muted)
    }
    Card {
        Label(s("Respons terhadap sentuhan", "Touch response"), 16, true)
        Rail(s("Presisi","Precise"), target, Motion.trendSpring())
        Rail(s("Sentuh","Tactile"), target, Motion.iconRebound())
        Rail(s("Aliran","Fluid"), target, Motion.flowSpring())
        Rail(s("Bobot","Heavy"), target, Motion.deckToggleSpring())
        MotionSlider(target, { target = it }, 0f..1f, 0, Modifier.testTag("studio-drag"),
            SliderDefaults.colors(thumbColor=s.text, activeTrackColor=s.blue, inactiveTrackColor=s.field))
        Action(s("Balik arah", "Reverse"), Modifier.fillMaxWidth().testTag("studio-reverse"), primary = true) {
            target = if (target < .5f) 1f else 0f
            revision++
        }
    }
    Card {
        Label(s("Perpindahan objek", "Shared artwork"), 16, true)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            repeat(2) { slot ->
                Box(Modifier.size(if(slot == 0) 48.dp else 80.dp).onGloballyPositioned { mounts[slot] = it.boundsInRoot() }) {
                    if (slot == if(shared) 1 else 0) {
                        SharedArtwork(source, Modifier.fillMaxSize()) {
                            LajurIcon(LajurGlyph.Wallet, s.blue)
                        }
                    }
                }
            }
        }
        Action(s("Pindahkan", "Transfer"), Modifier.fillMaxWidth().testTag("studio-transfer")) { transfer() }
        val arrival = rememberReveal(revision)
        CompositionLocalProvider(LocalReveal provides arrival, LocalBeat provides 0) {
            RevealItem(0) { Label(s("Data contoh", "Sample data"), 13, color = s.muted) }
            RevealItem(1) { FittedRollingMoney(if (revision % 2 == 0) 1250000L else 982500L, 24) }
            MotionVisibility(revision % 2 != 0) {
                ChoiceCheck(s("Tampilkan detail", "Show details"), shared) { transfer() }
            }
        }
    }
    // The existing catalog covers the real controls, keyboard, sheets, chart scrub and material fallbacks.
    CatalogGroup {
        listOf(LabPage.Actions, LabPage.Options, LabPage.Form, LabPage.Picker, LabPage.Motion,
            LabPage.Glass, LabPage.Garage).forEachIndexed { i, page ->
            if (i > 0) SheetRule()
            CatalogRow(s(page.idTitle, page.enTitle), glyph = page.glyph,
                modifier = Modifier.testTag("studio-" + page.name), open = { lab.page = page })
        }
    }
}

@Composable
private fun Rail(label: String, target: Float, spec: AnimationSpec<Float>) {
    val s = style
    val reduced = LocalReducedMotion.current
    val position = animateFloatAsState(target, if (reduced) snap() else spec, label = label)
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(label, 13, modifier = Modifier.weight(.38f))
        Canvas(Modifier.weight(.62f).height(28.dp)) {
            val t = if (reduced) target else position.value
            val half = minOf(9.dp.toPx(), size.width / 6)
            val travel = size.width - half * 4
            val centerX = (half * 2 + travel * t).coerceIn(half, size.width-half)
            val stress = if (reduced) 0f else abs(target - t).coerceAtMost(1f)
            val w = half * (1f + stress*.6f)
            val h = half * (1f - stress*.24f)
            drawLine(s.muted.copy(.26f), Offset(half*2,center.y), Offset(size.width-half*2,center.y), 2.dp.toPx())
            drawCircle(s.blue.copy(.22f), half, Offset(half*2 + travel*target, center.y))
            drawRoundRect(s.blue, Offset(centerX-w,center.y-h), Size(w*2,h*2), CornerRadius(h))
        }
    }
}
