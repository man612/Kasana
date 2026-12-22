package id.lajur.lab

import id.lajur.mobile.rememberDigitRoll
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.draw.drawWithContent
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Dp

// One motion vocabulary. Domain state and touch targets never wait for motion.
internal object Motion {
    const val PressDamping = .76f
    const val PressStiffness = 420f
    const val TravelDamping = .88f
    const val TravelStiffness = 290f
    const val LayoutStiffness = 410f
    const val PressDuration = 115
    const val ReleaseDuration = 275
    const val ChoiceDuration = 315
    val EnterEase = CubicBezierEasing(.18f, .74f, .26f, 1f)
    val ExitEase = CubicBezierEasing(.40f, 0f, .80f, .48f)
    fun releaseFrom(energy: Float, cancelled: Boolean): Float =
        energy.coerceIn(if (cancelled) 0f else .52f, 1f)
    fun choiceSpec(): AnimationSpec<Float> = tween(ChoiceDuration, easing = FastOutSlowInEasing)
    const val DestinationEnter = 445
    const val DestinationExit = 280
    const val SheetEnter = 520
    const val SheetExit = 310
    const val PickerDuration = 320
    const val ExpansionDuration = 375
    const val ChartDuration = 560
    const val RevealDuration = 560

    fun pressSpec(pressed: Boolean, reduced: Boolean): AnimationSpec<Float> = when {
        reduced -> snap()
        pressed -> tween(PressDuration, easing = FastOutSlowInEasing)
        else -> spring(PressDamping, PressStiffness)
    }
    const val MaximumStagger = 5

    fun smooth(value: Float): Float {
        val x = value.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    // One page clock, bounded stagger. Rows created while scrolling do not start
    // a new animation or hide content indefinitely.
    private fun localProgress(progress:Float,index:Int):Float {
        val delay=index.coerceIn(0,MaximumStagger)*.065f
        return ((progress-delay)/(1f-delay)).coerceIn(0f,1f)
    }
    fun reveal(progress: Float, index: Int): Float = smooth(localProgress(progress,index))

    // Analytic underdamped response; alpha stays monotonic while geometry
    // overshoots subtly. A single shared clock drives every visible item.
    fun revealGeometry(progress:Float,index:Int):Float {
        val x=localProgress(progress,index)
        if(x<=0f)return 0f
        if(x>=1f)return 1f
        val d=5.8
        val w=8.5
        val response=1.0-kotlin.math.exp(-d*x)*(kotlin.math.cos(w*x)+(d/w)*kotlin.math.sin(w*x))
        // Blend to the exact terminal position to avoid a discontinuity.
        val terminal=smooth(((x-.82f)/.18f).coerceIn(0f,1f))
        return (response+(1.0-response)*terminal).toFloat()
    }
}

// A short fast downward gesture may close the sheet; incidental or upward
// motion always returns it to its original position via the existing guard.
internal fun sheetShouldDismiss(distanceDp:Float,velocityDp:Float):Boolean =
    distanceDp.isFinite() && velocityDp.isFinite() && velocityDp > -900f &&
        (distanceDp>=64f || distanceDp>=24f && velocityDp>=900f)

internal val LocalReducedMotion = staticCompositionLocalOf { false }
internal val LocalReveal = staticCompositionLocalOf<State<Float>?> { null }

// Expansion is shared across the settings, budget, account and directory
// callers. Reduced motion removes transition travel, not the requested state.
@Composable
internal fun MotionVisibility(visible: Boolean, content: @Composable AnimatedVisibilityScope.() -> Unit) {
    val reduced = LocalReducedMotion.current
    AnimatedVisibility(visible,
        enter = if(reduced) EnterTransition.None else expandVertically(tween(Motion.ExpansionDuration), expandFrom=Alignment.Top) + fadeIn(tween(Motion.ExpansionDuration)),
        exit = if(reduced) ExitTransition.None else shrinkVertically(tween(Motion.ExpansionDuration), shrinkTowards=Alignment.Top) + fadeOut(tween(Motion.ExpansionDuration)),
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

internal fun Modifier.revealAt(progress: State<Float>, index: Int, travel: Float = 14f, initialAlpha:Float = 0f): Modifier =
    graphicsLayer {
        val p = Motion.reveal(progress.value, index)
        val geometry=Motion.revealGeometry(progress.value,index)
        // A parent surface moves once. Descendant marks use their own small
        // local draw response; never create another animated opacity layer.
        clip = false
        alpha = initialAlpha + (1f-initialAlpha)*p
        translationY = (travel.dp.toPx()) * (1f - geometry)
        scaleX = .992f + .008f * geometry
        scaleY = scaleX
    }

// Phase is inherited by descendants and capped even for long, lazy lists.
// A single clock per surface, no delays in input or per-label coroutines.
internal val LocalBeat = staticCompositionLocalOf { 0 }

internal fun componentPhase(progress: Float, beat: Int): Float {
    val offset = beat.coerceIn(0, 12) * .027f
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
                (if (emblem) 10.dp else 5.dp).toPx(), size.height * .18f)
            translate(top = distance) {
                if (emblem) {
                    val zoom = .86f + .14f * settled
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
    Column(if (progress == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().revealAt(progress, index),
        verticalArrangement=Arrangement.spacedBy(6.dp)) {
        CompositionLocalProvider(LocalBeat provides (index.coerceIn(0,5) * 2)) { content() }
    }
}

// Observe the existing click path. No new pointer handler or delay to a write.
// A tap can emit Press + Release in one frame; retain its glint, never a cancelled drag.
@Composable
private fun Modifier.pressLight(source: MutableInteractionSource, enabled: Boolean, icon: Boolean = false): Modifier {
    if (!enabled || LocalReducedMotion.current) return this
    val energy = remember(source) { Animatable(0f) }
    val optical = icon && !LocalFlatControls.current
    val touch = remember(source) { mutableStateOf(Offset.Zero) }
    val ink = style.text
    LaunchedEffect(source) {
        source.interactions.filter { it is PressInteraction }.collectLatest { event ->
            if (event is PressInteraction.Press) {
                if (optical && event.pressPosition.x.isFinite() && event.pressPosition.y.isFinite())
                    touch.value = event.pressPosition
                energy.animateTo(1f, Motion.pressSpec(true, false))
            } else {
                val cancelled = event is PressInteraction.Cancel
                energy.snapTo(Motion.releaseFrom(energy.value, cancelled))
                energy.animateTo(0f, spring(Motion.PressDamping, Motion.PressStiffness))
            }
        }
    }
    val response = graphicsLayer {
        val depth = if (size.width > 140.dp.toPx()) .022f else .046f
        scaleX = 1f - depth * energy.value
        scaleY = scaleX - if (optical) .026f * energy.value else 0f
        if (optical) {
            translationX = (touch.value.x - size.width / 2f).coerceIn(-size.width/2f, size.width/2f) * .085f * energy.value
            translationY = (touch.value.y - size.height / 2f).coerceIn(-size.height/2f, size.height/2f) * .085f * energy.value
        }
    }
    // Plain controls need tactile response, not an optical draw pass.
    return if (!optical) response else response.drawWithContent {
        drawContent()
        val p = energy.value
        if (p > 0f && size.minDimension > 0f) {
            drawRoundRect(ink.copy(alpha = .10f * p),
                cornerRadius = CornerRadius(size.minDimension / 2f))
        }
    }
}

internal fun Modifier.motionClick(
    enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
        .pressLight(source, enabled)
}

// Only explicit icon controls get the optical press treatment.
internal fun Modifier.motionIconClick(
    enabled: Boolean = true, onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    clickable(source, indication = null, enabled = enabled, role = Role.Button, onClick = onClick)
        .pressLight(source, enabled, icon = true)
}

internal fun Modifier.motionSelect(
    selected: Boolean, enabled: Boolean = true, role: Role = Role.RadioButton,
    onClick: () -> Unit
): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    selectable(selected, interactionSource = source, indication = null, enabled = enabled,
        role = role, onClick = onClick).pressLight(source, enabled)
}

internal fun Modifier.motionToggle(value: Boolean, enabled: Boolean, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    toggleable(value, source, indication = null, enabled = enabled, role = Role.Switch,
        onValueChange = { onClick() }).pressLight(source, enabled)
}

internal fun Modifier.motionCheckbox(checked: Boolean, enabled: Boolean = true, onClick: () -> Unit): Modifier = composed {
    val source = remember { MutableInteractionSource() }
    toggleable(checked, source, indication = null, enabled = enabled, role = Role.Checkbox,
        onValueChange = { onClick() }).pressLight(source, enabled)
}

@Composable
internal fun RollingMoney(
    value: Long, size: Int, color: Color = style.text, signed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val amount = style.money(value, signed)
    val roll = rememberDigitRoll(amount, !LocalReducedMotion.current)
    Box(modifier.componentEntrance(2).clearAndSetSemantics {
        text = AnnotatedString(amount)
    }) {
        BasicText(amount, roll.paint, style = lajurType(size, true, color), onTextLayout = { roll.layout = it })
    }
}

// Fit a whole financial number to its measured card, without wrapping a digit
// or claiming a rounded/abbreviated number is the exact balance.
// Both sources retain exact totals. Only the representation is shared.
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun BookBalanceAmount(total: java.math.BigInteger, size: Int, modifier: Modifier = Modifier) {
    if (total.bitLength() <= 63) {
        FittedRollingMoney(total.checkedBookLong(), size, modifier = modifier)
    } else {
        val s = style
        BasicText(s.grossMoney(total), modifier.fillMaxWidth(),
            style = lajurType(size, true, s.text), autoSize = TextAutoSize.StepBased(
                    minFontSize = 13.sp, maxFontSize = typeSize(size).sp, stepSize = .5.sp))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun FittedRollingMoney(value: Long, size: Int, color: Color = style.text,
    modifier: Modifier = Modifier, minSize: Int = 13, signed: Boolean = false,
    align: androidx.compose.ui.text.style.TextAlign = androidx.compose.ui.text.style.TextAlign.Start) {
    val s=style
    val maximum=typeSize(size).coerceAtLeast(minSize)
    val reduced=LocalReducedMotion.current
    val amount = s.money(value, signed)
    val roll = rememberDigitRoll(amount, !reduced)
    Box(modifier.fillMaxWidth().componentEntrance(2).clearAndSetSemantics {
        text = AnnotatedString(amount)
    }) {
        BasicText(amount, Modifier.fillMaxWidth().then(roll.paint),
            style=lajurType(size,true,color,align).copy(fontSize=maximum.sp),
            onTextLayout = { roll.layout = it }, maxLines=1,softWrap=false,
            autoSize=TextAutoSize.StepBased(minFontSize=minSize.sp,maxFontSize=maximum.sp,stepSize=.5.sp))
    }
}

internal fun Modifier.glassRim(dark: Boolean, opaque: Boolean, radius: Dp? = null): Modifier =
    if (opaque) this else this.then(Modifier.drawWithCache(GlassRimDrawCache(dark, radius, false)))

// Keep the draw-cache callback as a named class. The #249 minified Profile
// produced invalid DEX in an optimizer-merged callback used by Dock;
// the Profile keep rule isolates this implementation without removing its
// visual effect, caching, or optimizing the rest of the application.
private class GlassRimDrawCache(
    private val dark: Boolean,
    private val radius: Dp?,
    private val subtle: Boolean
) : (CacheDrawScope) -> DrawResult {
    override fun invoke(scope: CacheDrawScope): DrawResult = with(scope) {
        val rimWidth = if (subtle) .85.dp.toPx() else 1.15.dp.toPx()
        val inset = rimWidth / 2f
        val shapeRadius = (radius?.toPx() ?: (size.height / 2)).coerceAtMost(size.height / 2)
        val top = Color.White.copy(alpha = if (!dark) .95f else if (subtle) .30f else .56f)
        val low = if (dark) Color.White.copy(.08f) else Color.Black.copy(.09f)
        val brush = Brush.linearGradient(
            0f to top, .38f to Color.White.copy(if (dark) .10f else .36f),
            .72f to low, 1f to Color.White.copy(if (dark) .14f else .70f),
            start = Offset.Zero, end = Offset(size.width, size.height)
        )
        val innerInset=2.2.dp.toPx()
        val innerBrush=Brush.linearGradient(0f to Color.White.copy(if(dark).13f else .50f),
            .48f to Color.Transparent,.82f to Color.Black.copy(if(dark).15f else .06f),
            1f to Color.White.copy(if(dark).10f else .30f),start=Offset.Zero,end=Offset(size.width,size.height))
        val sheen = if (!subtle) null else Brush.verticalGradient(
            0f to Color.White.copy(if (dark) .045f else .20f),
            .62f to Color.Transparent, 1f to Color.Transparent)
        onDrawWithContent {
            if (sheen != null) drawRect(sheen)
            drawContent()
            if(!subtle && size.width>innerInset*2&&size.height>innerInset*2)drawRoundRect(innerBrush,
                topLeft=Offset(innerInset,innerInset),
                size=androidx.compose.ui.geometry.Size(size.width-innerInset*2,size.height-innerInset*2),
                cornerRadius=CornerRadius((shapeRadius-innerInset).coerceAtLeast(0f)),style=Stroke(.65.dp.toPx()))
            drawRoundRect(brush, topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size((size.width-rimWidth).coerceAtLeast(0f), (size.height-rimWidth).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((shapeRadius-inset).coerceAtLeast(0f)), style = Stroke(rimWidth))
        }
    }
}


// Draw a local face inside the captured workspace. Sampling its own backdrop
// here would make the GPU layer depend on itself.
internal val LocalFlatControls = staticCompositionLocalOf { false }

// This shared face is always solid. The unused frost argument is retained
// for source compatibility; only iconControlFace can opt in to local glass.
@Suppress("UNUSED_PARAMETER")
@Composable
internal fun Modifier.controlFace(base: Color, radius: Dp = LajurSpacing.buttonRadius, frost: Boolean = false): Modifier =
    clip(androidx.compose.foundation.shape.RoundedCornerShape(radius)).background(base)

// Deliberate functional-layer material for icon-only controls.
@Composable
internal fun Modifier.iconControlFace(base: Color, radius: Dp = 21.dp): Modifier {
    val flat = LocalFlatControls.current
    val source = LocalGlassSource.current.takeUnless { LocalSheetContent.current }
    val shape = clip(androidx.compose.foundation.shape.RoundedCornerShape(radius))
    // Only controls outside the recorded workspace may sample it. Controls
    // inside the source have a solid tactile rim, not fake transparency.
    if (flat || source == null || base.alpha < .99f) return shape.background(base)
        .then(if (flat) Modifier else Modifier.glassRim(style.dark, true, radius))
    return shape.lensedGlass(source, radius, 10.dp)
        .glassFace(source, base, false, if (style.dark) .48f else .64f, radius = radius)
        .glassRim(style.dark, false, radius)
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChoice(
    theme: Style, flat: Boolean, origin: Offset, bounds: androidx.compose.ui.geometry.Size, corner: CornerRadius
) {
    val selected = if (theme.dark) androidx.compose.ui.graphics.lerp(theme.field, theme.text, .13f) else theme.card
    drawRoundRect(selected, origin, bounds, corner)
}
