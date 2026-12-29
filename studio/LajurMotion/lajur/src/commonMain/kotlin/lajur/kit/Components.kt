package lajur.kit

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*

/** Attach to an existing control using the same interaction source as its clickable. */
fun Modifier.lajurPress(source: InteractionSource, enabled: Boolean = true): Modifier = composed {
    val spec = LocalLajur.current
    val down by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (down && enabled) spec.pressScale else 1f,
        if (down) spec.timed(Tempo.Contact) else spec.settle(), label = "Lajur press"
    )
    graphicsLayer {
        scaleX = if (spec.reduced || !enabled) 1f else scale.value
        scaleY = scaleX
    }
}

fun Modifier.lajurClick(
    enabled: Boolean = true, label: String? = null, role: Role = Role.Button, onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    val spec = LocalLajur.current
    val feedback = LocalHapticFeedback.current
    lajurPress(source, enabled).clickable(
        interactionSource = source, indication = LocalIndication.current,
        enabled = enabled, onClickLabel = label, role = role
    ) {
        if (spec.haptics) feedback.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        onClick()
    }
}

/** Size follows measured content. Put this before size modifiers. */
fun Modifier.lajurFlow(): Modifier = composed {
    val spec = LocalLajur.current
    if (spec.reduced) this else animateContentSize(spec.settle())
}

@Composable
fun LajurMorph(
    expanded: Boolean, modifier: Modifier = Modifier,
    content: @Composable (expanded: Boolean) -> Unit
) {
    val spec = LocalLajur.current
    if (spec.reduced) {
        Box(modifier) { content(expanded) }
        return
    }
    AnimatedContent(expanded, modifier, transitionSpec = {
        (fadeIn(spec.timed(Tempo.Select)) + scaleIn(spec.settle(), initialScale = .96f))
            .togetherWith(fadeOut(spec.timed(Tempo.Fast)))
            .using(SizeTransform { _, _ -> spec.timed(Tempo.Morph) })
    }, label = "Lajur morph") { state ->
        Box(if (state == expanded) Modifier else Modifier.clearAndSetSemantics {}) { content(state) }
    }
}

/** Caller owns data. Hidden immediately disposes every old digit, including outgoing animation. */
@Composable
fun LajurNumber(
    value: Long, style: TextStyle, modifier: Modifier = Modifier,
    prefix: String = "", hidden: Boolean = false, hiddenLabel: String = "Nilai disembunyikan",
    separator: Char = '.'
) {
    val spec = LocalLajur.current
    val digits = if (hidden) "••••••" else groupedNumber(value, separator)
    val label = if (hidden) hiddenLabel else prefix + digits
    BoxWithConstraints(modifier.clearAndSetSemantics { contentDescription = label }) {
        val measure = androidx.compose.ui.text.rememberTextMeasurer()
        val fits = measure.measure(if (hidden) digits else label, style, softWrap = false)
            .size.width + digits.length <= constraints.maxWidth
        if (hidden || spec.reduced || !fits) {
            BasicText(if (hidden) digits else label, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        } else {
            val previous = remember { mutableLongStateOf(value) }
            var increasing by remember { mutableStateOf(true) }
            SideEffect {
                if (previous.longValue != value) {
                    increasing = value > previous.longValue
                    previous.longValue = value
                }
            }
            val up = if (value == previous.longValue) increasing else value > previous.longValue
            // Never animate the clipping width of a monetary amount. A growing row can
            // briefly display an entirely different amount by hiding its last digits.
            Row(Modifier.clipToBounds(), verticalAlignment = Alignment.CenterVertically) {
                if (prefix.isNotEmpty()) BasicText(prefix, style = style, softWrap = false)
                digits.forEachIndexed { i, digit ->
                    key(digits.length, value < 0, digits.lastIndex - i) {
                        AnimatedContent(digit, transitionSpec = {
                            val sign = if (up) 1 else -1
                            (slideInVertically(spec.timed(Tempo.Select)) { sign * it } + fadeIn(spec.timed(Tempo.Fast)))
                                .togetherWith(slideOutVertically(spec.timed(Tempo.Select)) { -sign * it } +
                                    fadeOut(spec.timed(Tempo.Fast)))
                                .using(SizeTransform { _, _ -> spec.timed(Tempo.Select) })
                        }, label = "Digit") { char -> BasicText(char.toString(), style = style, softWrap = false) }
                    }
                }
            }
        }
    }
}

enum class Feedback { Idle, Working, Success, Error, Warning, Copied, Undo }

@Composable
fun LajurFeedback(
    state: Feedback, message: String, style: TextStyle, modifier: Modifier = Modifier
) {
    val spec = LocalLajur.current
    val x = remember { Animatable(0f) }
    LaunchedEffect(state, spec) {
        x.snapTo(0f)
        if (!spec.reduced && state == Feedback.Error) {
            x.animateTo(-4f, spec.timed(Tempo.Contact))
            x.animateTo(0f, spec.settle())
        }
    }
    Box(modifier.clearAndSetSemantics {
        liveRegion = LiveRegionMode.Polite
        contentDescription = message
    }.graphicsLayer { translationX = x.value * density }) {
        Crossfade(message, animationSpec = spec.timed(Tempo.Fast), label = "Lajur feedback") {
            BasicText(it, style = style)
        }
    }
}
