package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.*
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp

// Expansion is shared across the settings, budget, account and directory
// callers. Reduced motion removes transition travel, not the requested state.
@Composable
internal fun MotionVisibility(visible: Boolean, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val reduced = LocalReducedMotion.current
    AnimatedVisibility(visible,
        enter = if(reduced) EnterTransition.None else expandVertically(Motion.sheetResize(), expandFrom=Alignment.Top) + fadeIn(tween(Motion.EntryControlDuration, easing = Motion.EnterEase)),
        exit = if(reduced) ExitTransition.None else shrinkVertically(Motion.sheetResize(), shrinkTowards=Alignment.Top) + fadeOut(tween(Motion.PeriodFocusDuration, easing = Motion.ExitEase)),
        content = {
            val phase = rememberReveal(Unit, Motion.ExpansionDuration)
            CompositionLocalProvider(LocalReveal provides phase, LocalBeat provides 0) { content() }
        })
}

@Composable
internal fun rememberReveal(identity: Any?, duration: Int = Motion.RevealDuration, closing: Boolean = false): State<Float> {
    val reduced = LocalReducedMotion.current
    val progress = remember(identity) { Animatable(if (reduced || closing) 1f else 0f) }
    LaunchedEffect(identity, reduced, duration, closing) {
        if (reduced) progress.snapTo(1f)
        else if (closing) progress.animateTo(0f, tween(Motion.SheetExit, easing = Motion.ExitEase))
        else progress.animateTo(1f, tween(duration, easing = LinearEasing))
    }
    return progress.asState()
}

internal val LocalSheetClock = staticCompositionLocalOf<State<Float>?> { null }

internal fun Modifier.revealAt(progress: State<Float>, index: Int, travel: Float = 14f,
    initialAlpha:Float = 0f, staged: Boolean = false): Modifier =
    graphicsLayer {
        val t = if (staged) Motion.sheetPhase(progress.value,index) else progress.value
        val beat = if (staged) 0 else index
        val p = Motion.reveal(t, beat)
        val geometry=Motion.revealGeometry(t,beat)
        // A parent surface moves once. Descendant marks use their own small
        // local draw response; never create another animated opacity layer.
        clip = false
        alpha = initialAlpha + (1f-initialAlpha)*p
        translationY = (travel.dp.toPx()) * (1f - geometry)
        scaleX = if (staged) .983f + .017f * geometry else .994f + .006f * geometry
        scaleY = scaleX
    }

// Phase is inherited by descendants and capped even for long, lazy lists.
// A single clock per surface, no delays in input or per-label coroutines.
internal val LocalBeat = staticCompositionLocalOf { 0 }

internal fun componentPhase(progress: Float, beat: Int): Float {
    val offset = beat.coerceIn(0, 12) * .020f
    return ((progress - offset) / (1f - offset)).coerceIn(0f, 1f)
}

@Composable
internal fun Modifier.componentEntrance(beat: Int, emblem: Boolean = false, byRow: Boolean = false): Modifier {
    if (LocalReducedMotion.current) return this
    val clock = LocalReveal.current ?: LocalIconProgress.current ?: return this
    val slot = beat + LocalBeat.current
    val row = if (byRow) remember { intArrayOf(0) } else null
    val placed = if (row == null) this else onPlaced {
        row[0] = (it.positionInParent().y / it.size.height.coerceAtLeast(1)).toInt().coerceIn(0, 6)
    }
    return placed.drawWithContent {
        val t = componentPhase(clock.value, slot + (row?.get(0) ?: 0))
        if (t >= 1f) drawContent() else {
            val settled = Motion.revealGeometry(t, 0)
            val distance = (1f - settled) * minOf(
                (if (emblem) 9.dp else 3.dp).toPx(), size.height * .18f)
            translate(top = distance) {
                if (emblem) {
                    val zoom = .82f + .18f * settled
                    scale(zoom) { this@drawWithContent.drawContent() }
                } else this@drawWithContent.drawContent()
            }
        }
    }
}

@Composable
internal fun RevealItem(index: Int, content: @Composable () -> Unit) {
    val progress = LocalReveal.current
    // Reveal clusters are vertical layout, not overlapping children. Intentional
    // overlays must opt in with their own Box. This preserves single-child geometry.
    Column(if (progress == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().revealAt(progress, index,
        staged = progress === LocalSheetClock.current),
        verticalArrangement=Arrangement.spacedBy(6.dp)) {
        CompositionLocalProvider(LocalBeat provides (index.coerceIn(0,5) * 2)) { content() }
    }
}
