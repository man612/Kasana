package id.lajur.lab

import androidx.compose.animation.animateColorAsState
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

    private fun locate() {
        val container = parent?.takeIf { it.isAttached } ?: return
        val child = selected?.takeIf { it.isAttached } ?: return
        val box = container.localBoundingBoxOf(child, clipBounds=false)
        if (box.width > 0 && box.height > 0) target = box
    }

    @Composable
    fun track(color: Color, radius: Dp = 16.dp, field: Color? = null): Modifier {
        val dest = target
        val reduced = LocalReducedMotion.current
        LaunchedEffect(dest,reduced) {
            if (dest == null) return@LaunchedEffect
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
            if (w>0f && h>0f) drawRoundRect(color,androidx.compose.ui.geometry.Offset(left,top),
                Size(w,h), CornerRadius(minOf(radius.toPx()+ex*.25f,h/2f)))
        }
    }

    @Composable
    fun field(id: Any, active: Boolean): Modifier {
        DisposableEffect(id) { onDispose { fields.remove(id) } }
        return slot(active).onGloballyPositioned { child ->
            val container = parent?.takeIf { it.isAttached }
            if (container != null && child.isAttached) {
                fields[id] = container.localBoundingBoxOf(child,clipBounds=false)
            }
        }
    }

    // High-contrast ink switches when the travelling surface reaches the word.
    @Composable
    fun covered(id: Any, active: Boolean): Boolean {
        if (LocalReducedMotion.current) return active
        return remember(id,active) { derivedStateOf {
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
