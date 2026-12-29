package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.SizeTransform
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
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import kotlinx.coroutines.flow.first
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.semantics.clearAndSetSemantics

// Nested tab and wizard content stays inside its existing sheet.
internal fun paneTransition(): ContentTransform =
    ContentTransform(
        fadeIn(tween(Motion.PickerDuration, easing = Motion.EnterEase)),
        fadeOut(tween(Motion.DestinationExit)),
        sizeTransform = SizeTransform { _, _ -> Motion.layoutSpring() }
    )

// Expansion is shared across the settings, budget, account and directory
// callers. Reduced motion removes transition travel, not the requested state.
@Composable
internal fun MotionVisibility(visible: Boolean, follow: Boolean = false, content: @Composable AnimatedVisibilityScope.() -> Unit): Unit = LajurSlot(UiPart.Visibility) {
    val reduced = LocalReducedMotion.current
    // Avoid mounting relocation and animation machinery on the first
    // composition of an unopened disclosure. Keep exits once opened.
    val before = remember { booleanArrayOf(visible) }
    val visibility = remember { MutableTransitionState(visible) }
    visibility.targetState = visible
    if (!visible && !visibility.currentState && visibility.isIdle) {
        SideEffect { before[0] = false }
        return@LajurSlot
    }
    val anchor = remember { BringIntoViewRequester() }
    val density = LocalDensity.current
    val opening = remember(visible) { visible && !before[0] }
    SideEffect { before[0] = visible }
    var height by remember(visible) { mutableIntStateOf(0) }
    val adjust = follow && opening && !reduced
    AnimatedVisibility(visibility,
        modifier=when {
            !visible -> Modifier.clearAndSetSemantics { }.pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) awaitPointerEvent(PointerEventPass.Initial).changes.forEach { it.consume() }
                }
            }
            adjust -> Modifier.bringIntoViewRequester(anchor).onSizeChanged { height=it.height }
            else -> Modifier
        },
        enter = if(reduced) EnterTransition.None else expandVertically(tween(Motion.ExpansionDuration, easing=Motion.EnterEase), expandFrom=Alignment.Top) + fadeIn(tween(Motion.ExpansionDuration)),
        exit = if(reduced) ExitTransition.None else shrinkVertically(tween(Motion.SheetExit, easing=Motion.ExitEase), shrinkTowards=Alignment.Top) + fadeOut(tween(Motion.DestinationExit)),
        content = {
            if (adjust) LaunchedEffect(visible) {
                val firstRows = with(density) { 112.dp.toPx() }
                snapshotFlow { height >= firstRows || transition.currentState == androidx.compose.animation.EnterExitState.Visible }.first { it }
                // Relocate just the heading and first rows, never a whole long menu.
                if (height > 0) anchor.bringIntoView(Rect(0f,-with(density) { 52.dp.toPx() },1f,minOf(firstRows,height.toFloat())))
            }
            // One clock for the opening, closing and reversal of the same content.
            // A disclosure already open at composition must not replay its entrance.
            val phase = if(reduced) rememberUpdatedState(1f) else transition.animateFloat(
                transitionSpec = {
                    tween(if(targetState==androidx.compose.animation.EnterExitState.Visible)
                        Motion.ExpansionDuration else Motion.SheetExit, easing=LinearEasing)
                },label="Disclosure contents"
            ) { if(it==androidx.compose.animation.EnterExitState.Visible) 1f else 0f }
            CompositionLocalProvider(LocalReveal provides phase, LocalBeat provides 0) { content() }
        })
}

@Composable
internal fun rememberReveal(identity: Any?, duration: Int = Motion.RevealDuration, closing: Boolean = false): State<Float> {
    val reduced = LocalReducedMotion.current
    val progress = remember(identity) { Animatable(if (reduced || closing) 1f else 0f) }
    LaunchedEffect(identity, reduced, duration, closing) {
        val destination=if(closing && !reduced)0f else 1f
        if(progress.value==destination)return@LaunchedEffect
        if (reduced) progress.snapTo(1f)
        else if (closing) progress.animateTo(0f, tween(Motion.exitTime(progress.value), easing = Motion.ExitEase))
        else progress.animateTo(1f, tween(duration, easing = LinearEasing))
    }
    return progress.asState()
}

internal fun Modifier.revealAt(progress: State<Float>, index: Int, travel: Float = 14f, initialAlpha:Float = 0f, lateral:Float = 0f): Modifier =
    graphicsLayer {
        val p = Motion.reveal(progress.value, index)
        val geometry=Motion.revealGeometry(progress.value,index)
        // A parent surface moves once. Descendant marks use their own small
        // local draw response; never create another animated opacity layer.
        clip = false
        alpha = initialAlpha + (1f-initialAlpha)*p
        translationY = (travel.dp.toPx()) * (1f - geometry)
        translationX = lateral.dp.toPx() * (1f-geometry)
        scaleX = .965f + .035f * geometry
        scaleY = .948f + .052f * geometry
    }

// Phase is inherited by descendants and capped even for long, lazy lists.
// A single clock per surface, no delays in input or per-label coroutines.
internal val LocalBeat = staticCompositionLocalOf { 0 }

internal fun componentPhase(progress: Float, beat: Int): Float {
    val offset = beat.coerceIn(0, 12) * .036f
    return ((progress - offset) / (1f - offset)).coerceIn(0f, 1f)
}

@Composable
internal fun Modifier.componentEntrance(beat: Int, emblem: Boolean = false, byRow: Boolean = false): Modifier {
    if (LocalReducedMotion.current) return this
    val clock = LocalReveal.current ?: LocalIconProgress.current ?: return this
    val slot = beat + LocalBeat.current
    // Reuse the recorded content while the entrance clock moves it. Row
    // actions keep their layout coordinates and hit areas during travel.
    if (!byRow) return graphicsLayer {
        val settled = Motion.revealGeometry(componentPhase(clock.value, slot), 0)
        translationY = (1f - settled) * minOf(
            (if (emblem) 13.dp else 8.dp).toPx(), size.height * .36f)
        if (emblem) {
            val flex = 4f*settled*(1f-settled)
            scaleX = .68f+.32f*settled
            scaleY = .57f+.43f*settled-.07f*flex
        }
    }
    val row = remember { intArrayOf(0) }
    return onPlaced {
        row[0] = (it.positionInParent().y / it.size.height.coerceAtLeast(1)).toInt().coerceIn(0, 6)
    }.drawWithContent {
        val t = componentPhase(clock.value, slot + row[0])
        if (t >= 1f) drawContent() else {
            val settled = Motion.revealGeometry(t, 0)
            val distance = (1f - settled) * minOf(8.dp.toPx(), size.height * .36f)
            translate(top = distance) { this@drawWithContent.drawContent() }
        }
    }
}

@Composable
internal fun RevealItem(index: Int, content: @Composable () -> Unit): Unit = LajurSlot(UiPart.Reveal) {
    val progress = LocalReveal.current
    // Reveal clusters are vertical layout, not overlapping children. Intentional
    // overlays must opt in with their own Box. This preserves single-child geometry.
    Column(if (progress == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().revealAt(progress, index),
        verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
        CompositionLocalProvider(LocalBeat provides (index.coerceIn(0,5) * 2)) { content() }
    }
}
