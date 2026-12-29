package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.core.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// One spring per group. Coordinates are measured after font scaling and RTL
// placement. Retargeting uses current velocity, even across a row boundary.
internal class ChoiceMotion {
    private val springBox by lazy(LazyThreadSafetyMode.NONE) { Animatable(Rect.Zero, Rect.VectorConverter) }
    private val fields = mutableStateMapOf<Any,Rect>()
    private var parent: LayoutCoordinates? = null
    private var target by mutableStateOf<Rect?>(null)
    private var selected: LayoutCoordinates? = null

    // Coordinates can jitter by a fraction of a pixel during parent scrolling.
    private fun stable(old:Rect?,box:Rect):Boolean =
        old!=null && abs(box.left-old.left)<.5f && abs(box.top-old.top)<.5f &&
            abs(box.right-old.right)<.5f && abs(box.bottom-old.bottom)<.5f

    private fun locate() {
        val container = parent?.takeIf { it.isAttached } ?: return
        val child = selected?.takeIf { it.isAttached } ?: return
        val box = container.localBoundingBoxOf(child, clipBounds=false)
        // Scrolling the whole container can introduce subpixel differences
        // in root coordinates. They are not a change of selection or size.
        if(stable(target,box))return
        if (box.width > 0 && box.height > 0) target = box
    }

    @Composable
    fun track(color: Color, radius: Dp = 16.dp, field: Color? = null, underline: Boolean = false, marker: Color? = null): Modifier {
        val dest = target
        val reduced = LocalReducedMotion.current
        val optical = LocalMotionEffects.current
        val ink = animateColorAsState(color, if (reduced) snap() else
            tween(Motion.FilterChipDuration, easing = Motion.EnterEase), label = "Selection ink")
        LaunchedEffect(dest,reduced) {
            if (dest == null || springBox.value == dest) return@LaunchedEffect
            if (reduced || springBox.value == Rect.Zero) springBox.snapTo(dest)
            else springBox.animateTo(dest,spring(Motion.ChoiceDamping,Motion.ChoiceStiffness))
        }
        return Modifier.onGloballyPositioned { parent=it; locate() }.drawBehind {
            if (field != null) for (bounds in fields.values) {
                drawRoundRect(field,bounds.topLeft,bounds.size,CornerRadius(radius.toPx()))
            }
            if (dest == null) return@drawBehind
            val box = if (reduced || springBox.value==Rect.Zero) dest else springBox.value
            val dx = abs(box.center.x-dest.center.x)
            val dy = abs(box.center.y-dest.center.y)
            // Follow actual travel, including interrupted springs. Keep both
            // ends at rest when the selected value or geometry has settled.
            val ex = minOf(dx*.12f,box.width*.115f)
            val ey = minOf(dy*.11f,box.height*.11f)
            val pinchY = minOf(ex*.27f,box.height*.065f)
            val pinchX = minOf(ey*.23f,box.width*.045f)
            val left = (box.left-ex+pinchX).coerceAtLeast(0f)
            val top = (box.top-ey+pinchY).coerceAtLeast(0f)
            val w = minOf(size.width,box.right+ex-pinchX)-left
            val h = minOf(size.height,box.bottom+ey-pinchY)-top
            if (w <= 0f || h <= 0f) return@drawBehind
            if (underline) {
                drawRoundRect(ink.value, androidx.compose.ui.geometry.Offset(left+w*.25f, size.height-4.dp.toPx()),
                    Size(w*.5f, 2.dp.toPx()), CornerRadius(1.dp.toPx()))
            } else {
                val inset = if (marker == null) 0f else 2.dp.toPx()
                // Three short exposure samples of the moving material only. Never copy pixels
                // from labels or values. Velocity, including its sign on reversal, drives the tail.
                if (optical && !reduced && springBox.isRunning && w > 2 * inset) {
                    val v = springBox.velocity
                    val vx = ((v.left + v.right) * .5f / 120f).coerceIn(-w*.09f,w*.09f)
                    val vy = ((v.top + v.bottom) * .5f / 120f).coerceIn(-h*.12f,h*.12f)
                    val exposure = ((abs(vx)+abs(vy))/6.dp.toPx()).coerceIn(0f,1f)
                    if (exposure > .05f) for (sample in 1..3) {
                        val t = sample / 3f
                        drawRoundRect(ink.value, androidx.compose.ui.geometry.Offset(left+inset-vx*t,top-vy*t),
                            Size(w-2*inset,h),CornerRadius(minOf(radius.toPx()+ex*.25f,h/2f)),
                            alpha = (.14f-.035f*sample)*exposure)
                    }
                }
                drawRoundRect(ink.value, androidx.compose.ui.geometry.Offset(left+inset,top),
                    Size((w-2*inset).coerceAtLeast(0f),h), CornerRadius(minOf(radius.toPx()+ex*.25f,h/2f)))
                if (marker != null) drawRoundRect(marker,
                    androidx.compose.ui.geometry.Offset(left+w/2f-8.dp.toPx(),top+h-7.dp.toPx()),
                    Size(16.dp.toPx(),2.dp.toPx()),CornerRadius(1.dp.toPx()))
            }
        }
    }

    @Composable
    fun field(id: Any, active: Boolean): Modifier {
        DisposableEffect(this, id) { onDispose { fields.remove(id) } }
        return slot(active).onGloballyPositioned { child ->
            val container = parent?.takeIf { it.isAttached }
            if (container != null && child.isAttached) {
                val next=container.localBoundingBoxOf(child,clipBounds=false)
                if(!stable(fields[id],next)) fields[id]=next
            }
        }
    }

    // High-contrast ink switches when the travelling surface reaches the word.
    @Composable
    fun covered(id: Any, active: Boolean): Boolean {
        if (LocalReducedMotion.current) return active
        return remember(this, id, active) { derivedStateOf {
            val cell = fields[id]
            val box = springBox.value
            if (cell == null || box == Rect.Zero) active else box.contains(cell.center)
        } }.value
    }

    @Composable
    fun slot(active: Boolean): Modifier {
        val anchor = remember { arrayOfNulls<LayoutCoordinates>(1) }
        if (active) SideEffect { selected=anchor[0]; locate() }
        return Modifier.onGloballyPositioned {
            anchor[0]=it
            if(active) { selected=it; locate() }
        }
    }
}

// Separate checks, calendars and multi-select chips have no single owner.
@Composable
internal fun Modifier.choiceFill(color:Color, shape:Shape=RectangleShape): Modifier {
    val tint = if (LocalReducedMotion.current) rememberUpdatedState(color) else
        animateColorAsState(color, tween(Motion.FilterChipDuration, easing=Motion.EnterEase), label="Choice fill")
    return drawWithCache {
        val outline = shape.createOutline(size,layoutDirection,this)
        onDrawBehind { drawOutline(outline,tint.value) }
    }
}

// Equal-width single selection. Measured slots support vertical reflow, RTL,
// interrupted moves and unselected presets without an index-based second spring.
@Composable
internal fun ChoiceSegments(
    labels: List<String>, active: Int, tag: (Int) -> String,
    enabled: (Int) -> Boolean = { true }, spoken: List<String> = labels,
    inverse: Boolean = false, surface: Color? = null, font: Int = 13,
    role: Role = Role.RadioButton, separated: Boolean = false, vertical: Boolean = false,
    select: (Int) -> Unit
) {
    if (labels.isEmpty()) return
    LocalLajurUi.current.Segments(labels, active, tag, enabled, select) {
        ChoiceTrack(labels, active, tag, enabled, spoken, inverse, surface, font, role, separated, vertical, select)
    }
}

@Composable
private fun ChoiceTrack(
    labels: List<String>, active: Int, tag: (Int) -> String,
    enabled: (Int) -> Boolean, spoken: List<String>, inverse: Boolean, surface: Color?,
    font: Int, role: Role, separated: Boolean, vertical: Boolean, select: (Int) -> Unit
) {
    val s = style
    val choice = remember(active in labels.indices) { ChoiceMotion() }
    val selected = surface ?: if (inverse) s.text else s.choiceSurface(s.blue)
    val base = if (separated) Modifier else
        Modifier.clip(RoundedCornerShape(22.dp)).background(s.field).padding(LajurSpacing.caption)
    BoxWithConstraints(Modifier.fillMaxWidth().then(base)) {
        val count = labels.size
        val gap = if (separated) LajurSpacing.caption else 0.dp
        fun fits(n: Int): Float = (maxWidth.value - gap.value*(n-1)) / n - 12f
        val columns = when {
            vertical -> 1
            fitsEntryRow(labels, font, fits(count)) -> count
            count > 2 && count % 2 == 0 && fitsEntryRow(labels, font, fits(2)) -> 2
            else -> 1
        }
        // A one-column set is a list of alternatives, not a stack of submit buttons.
        if (columns == 1 && count > 1 && role == Role.RadioButton && !inverse && surface == null) {
            Column(Modifier.fillMaxWidth().selectableGroup()) {
                labels.forEachIndexed { i,label ->
                    val chosen = i == active
                    val available = enabled(i)
                    if(i>0) SheetRule()
                    Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget).testTag(tag(i))
                        .choiceFill(s.blue.copy(if(chosen) .14f else 0f),RoundedCornerShape(14.dp))
                        .motionSelect(chosen,available,role){select(i)}
                        .semantics{if(spoken[i]!=label)contentDescription=spoken[i]}
                        .padding(horizontal=10.dp,vertical=7.dp),
                        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),
                        verticalAlignment=Alignment.CenterVertically){
                        Label(label,font,chosen,if(!available)s.muted else s.text,modifier=Modifier.weight(1f))
                        SelectionGlyph(chosen)
                    }
                }
            }
            return@BoxWithConstraints
        }
        val radius = if (separated) 14.dp else 18.dp
        Column(Modifier.fillMaxWidth().selectableGroup()
            .then(choice.track(selected, radius, if (separated) s.field else null)),
            verticalArrangement = Arrangement.spacedBy(gap)) {
            for (line in labels.indices.chunked(columns)) {
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    for (i in line) {
                        val chosen = i == active
                        val lit = if (inverse) choice.covered(i, chosen) else chosen
                        val available = enabled(i)
                        val ink = when {
                            lit && inverse -> s.actionText
                            !available -> s.muted.copy(.55f)
                            lit || inverse -> s.text
                            else -> s.muted
                        }
                        Box(Modifier.weight(1f).fillMaxHeight().heightIn(min=LajurSpacing.touchTarget)
                            .testTag(tag(i)).then(choice.field(i, chosen))
                            .motionSelect(chosen, available, role) { select(i) }
                            .semantics { if (spoken[i] != labels[i]) contentDescription = spoken[i] }
                            .padding(horizontal=6.dp,vertical=6.dp), contentAlignment=Alignment.Center) {
                            Label(labels[i],font,lit || inverse,ink,align=TextAlign.Center)
                        }
                    }
                }
            }
        }
    }
}

internal fun Style.choiceSurface(tone: Color? = null): Color = when {
    tone != null -> lerp(if (dark) field else card, tone, if (dark) .17f else .10f)
    dark -> lerp(field, text, .13f)
    else -> card
}

@Composable
internal fun ChoiceCheck(title: String, checked: Boolean, modifier: Modifier = Modifier, toggle: () -> Unit): Unit = LajurSlot(UiPart.Check) {
    val s = style
    Row(modifier.heightIn(min=LajurSpacing.touchTarget).clip(RoundedCornerShape(LajurSpacing.fieldRadius))
        .choiceFill(if (checked) s.blue.copy(.14f) else s.field).motionCheckbox(checked, onClick=toggle)
        .padding(horizontal=6.dp, vertical=6.dp), verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
        SelectionGlyph(checked,multiple=true)
        Label(title,14,true,s.text,modifier=Modifier.padding(end=6.dp))
    }
}
