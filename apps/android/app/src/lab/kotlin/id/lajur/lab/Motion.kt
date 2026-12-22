package id.lajur.lab

import androidx.compose.animation.AnimatedContent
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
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
    const val PressDamping = .83f
    const val PressStiffness = 420f
    const val TravelDamping = .88f
    const val TravelStiffness = 290f
    const val LayoutStiffness = 410f
    const val PressDuration = 115
    const val DestinationEnter = 420
    const val DestinationExit = 260
    const val SheetEnter = 480
    const val SheetExit = 260
    const val PickerDuration = 320
    const val ExpansionDuration = 280
    const val ChartDuration = 560
    const val RevealDuration = 440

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
        content = content)
}

@Composable
internal fun rememberReveal(identity: Any?, duration: Int = Motion.RevealDuration): State<Float> {
    val reduced = LocalReducedMotion.current
    val progress = remember(identity) { Animatable(if (reduced) 1f else 0f) }
    LaunchedEffect(identity, reduced, duration) {
        if (reduced) progress.snapTo(1f)
        else progress.animateTo(1f, tween(duration, easing = LinearEasing))
    }
    return progress.asState()
}

internal fun Modifier.revealAt(progress: State<Float>, index: Int, travel: Float = 14f, initialAlpha:Float = 0f): Modifier =
    graphicsLayer {
        val p = Motion.reveal(progress.value, index)
        val geometry=Motion.revealGeometry(progress.value,index)
        alpha = initialAlpha + (1f-initialAlpha)*p
        translationY = (travel.dp.toPx()) * (1f - geometry)
        scaleX = .987f + .013f * geometry
        scaleY = scaleX
    }

@Composable
internal fun RevealItem(index: Int, content: @Composable () -> Unit) {
    val progress = LocalReveal.current
    // Reveal clusters are vertical layout, not overlapping children. Intentional
    // overlays must opt in with their own Box. This preserves single-child geometry.
    Column(if (progress == null) Modifier.fillMaxWidth() else Modifier.fillMaxWidth().revealAt(progress, index),
        verticalArrangement=Arrangement.spacedBy(6.dp)) { content() }
}

// Actual click happens on release; outer hit region and accessibility are not
// scaled. The inner layer responds to press/cancel and retargets on rapid taps.
internal fun Modifier.motionClick(
    enabled: Boolean = true, role: Role = Role.Button, onClick: () -> Unit
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed && enabled && !reduced) .965f else 1f,
        Motion.pressSpec(pressed, reduced),
        label = "Press feedback"
    )
    clickable(source, indication = null, enabled = enabled, role = role, onClick = onClick)
        .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

// Preserve RadioButton selection semantics while adding the same spring response.
internal fun Modifier.motionSelect(
    selected: Boolean, enabled: Boolean = true, role: Role = Role.RadioButton,
    onClick: () -> Unit
): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(
        if (pressed && enabled && !reduced) .965f else 1f,
        Motion.pressSpec(pressed, reduced),
        label = "Selection press"
    )
    selectable(selected, interactionSource = source, indication = null, enabled = enabled,
        role = role, onClick = onClick).graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

internal fun Modifier.motionToggle(value: Boolean, enabled: Boolean, onClick: () -> Unit): Modifier = composed {
    val reduced = LocalReducedMotion.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val scale = animateFloatAsState(if (pressed && enabled && !reduced) .965f else 1f,
        Motion.pressSpec(pressed, reduced), label = "Toggle press")
    toggleable(value, source, indication = null, enabled = enabled, role = Role.Switch,
        onValueChange = { onClick() }).graphicsLayer { scaleX = scale.value; scaleY = scale.value }
}

internal fun Modifier.motionCheckbox(checked:Boolean,enabled:Boolean=true,onClick:()->Unit):Modifier=composed{
    val reduced=LocalReducedMotion.current
    val interaction=remember{MutableInteractionSource()}
    val pressed by interaction.collectIsPressedAsState()
    val scale=animateFloatAsState(if(pressed&&enabled&&!reduced).965f else 1f,
        Motion.pressSpec(pressed,reduced),label="Checkbox press")
    toggleable(checked,interaction,indication=null,enabled=enabled,role=Role.Checkbox,onValueChange={onClick()})
        .graphicsLayer{scaleX=scale.value;scaleY=scale.value}
}

// The caption, semantics and visible amount must agree even during rapid
// filter changes. Keep a single formatted run; animate emphasis, never IDs,
// rows or interpolated currency. Do not animate the initial composition.
@Composable
private fun CurrentAmount(value: Long, modifier: Modifier, content: @Composable () -> Unit) {
    var previous by remember { mutableStateOf(value) }
    val emphasis = remember(value) { Animatable(if (previous == value) 1f else 0f) }
    LaunchedEffect(value) {
        previous = value
        if (emphasis.value < 1f) emphasis.animateTo(1f, tween(260, easing = FastOutSlowInEasing))
    }
    Box(modifier.graphicsLayer {
        val remaining = 1f - emphasis.value
        alpha = 1f - .24f * remaining
        translationY = 2.dp.toPx() * remaining
    }) { content() }
}
@Composable
internal fun RollingMoney(
    value: Long, size: Int, color: Color = style.text, signed: Boolean = false,
    modifier: Modifier = Modifier
) {
    val s = style
    if (LocalReducedMotion.current) {
        Label(s.money(value, signed), size, true, color, modifier)
        return
    }
    val amount = s.money(value, signed)
    // An animated mix of old and new digits is not a valid posted amount.
    // Commit the complete formatted run immediately; animate only its emphasis.
    val semanticModifier = modifier.clearAndSetSemantics { text = AnnotatedString(amount) }
    CurrentAmount(value, semanticModifier) { Label(amount, size, true, color) }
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
            style = TextStyle(color = s.text, fontSize = size.sp, fontWeight = FontWeight.SemiBold,
                fontFeatureSettings = "tnum"), autoSize = TextAutoSize.StepBased(
                    minFontSize = 13.sp, maxFontSize = size.sp, stepSize = .5.sp))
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
    @Composable fun Run(number: Long) {
        BasicText(s.money(number,signed),Modifier.fillMaxWidth(), style=TextStyle(color=color,
            fontSize=maximum.sp,fontWeight=FontWeight.SemiBold,fontFeatureSettings="tnum",textAlign=align),
            maxLines=1,softWrap=false,autoSize=TextAutoSize.StepBased(minFontSize=minSize.sp,maxFontSize=maximum.sp,stepSize=.5.sp))
    }
    val semantics=modifier.fillMaxWidth().clearAndSetSemantics { text=AnnotatedString(s.money(value,signed)) }
    if(reduced) Box(semantics) { Run(value) }
    else CurrentAmount(value, semantics) { Run(value) }
}

internal fun Modifier.glassRim(dark: Boolean, opaque: Boolean, radius: Dp? = null): Modifier =
    if (opaque) this else this.then(Modifier.drawWithCache(GlassRimDrawCache(dark, radius)))

// Keep the draw-cache callback as a named class. The #249 minified Profile
// produced invalid DEX in an optimizer-merged callback used by Dock;
// the Profile keep rule isolates this implementation without removing its
// visual effect, caching, or optimizing the rest of the application.
private class GlassRimDrawCache(
    private val dark: Boolean,
    private val radius: Dp?
) : (CacheDrawScope) -> DrawResult {
    override fun invoke(scope: CacheDrawScope): DrawResult = with(scope) {
        val rimWidth = 1.15.dp.toPx()
        val inset = rimWidth / 2f
        val shapeRadius = (radius?.toPx() ?: (size.height / 2)).coerceAtMost(size.height / 2)
        val top = Color.White.copy(alpha = if (dark) .56f else .95f)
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
        onDrawWithContent {
            drawContent()
            if(size.width>innerInset*2&&size.height>innerInset*2)drawRoundRect(innerBrush,
                topLeft=Offset(innerInset,innerInset),
                size=androidx.compose.ui.geometry.Size(size.width-innerInset*2,size.height-innerInset*2),
                cornerRadius=CornerRadius((shapeRadius-innerInset).coerceAtLeast(0f)),style=Stroke(.65.dp.toPx()))
            drawRoundRect(brush, topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size((size.width-rimWidth).coerceAtLeast(0f), (size.height-rimWidth).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((shapeRadius-inset).coerceAtLeast(0f)), style = Stroke(rimWidth))
        }
    }
}
