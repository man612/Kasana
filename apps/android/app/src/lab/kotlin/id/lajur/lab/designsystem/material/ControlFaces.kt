package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.CacheDrawScope
import androidx.compose.ui.draw.DrawResult
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.text
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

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
        val rimWidth = (if (subtle) .65.dp else .8.dp).toPx()
        val inset = rimWidth / 2f
        val shapeRadius = (radius?.toPx() ?: (size.height / 2)).coerceAtMost(size.height / 2)
        val rim = if (dark) Color.White.copy(if(subtle) .12f else .16f) else Color.Black.copy(.10f)
        onDrawWithContent {
            drawContent()
            drawRoundRect(rim, topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size((size.width-rimWidth).coerceAtLeast(0f), (size.height-rimWidth).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((shapeRadius-inset).coerceAtLeast(0f)), style = Stroke(rimWidth))
        }
    }
}


// Draw a local face inside the captured workspace. Sampling its own backdrop
// here would make the GPU layer depend on itself.
internal val LocalFlatControls = staticCompositionLocalOf { false }

// Content always owns solid ink. Only siblings of the recorded layer may read it.
internal enum class ControlRole { Text, Choice, InlineIcon, Dock, Add, Close, SheetHeader }
internal enum class SurfaceEffect { Solid, Rim, Backdrop }

internal fun surfaceEffect(role: ControlRole, flat: Boolean, sourceReady: Boolean): SurfaceEffect {
    if (flat) return SurfaceEffect.Solid
    return when (role) {
        ControlRole.Text, ControlRole.Choice -> SurfaceEffect.Solid
        ControlRole.InlineIcon -> SurfaceEffect.Rim
        ControlRole.Dock, ControlRole.Add, ControlRole.Close, ControlRole.SheetHeader ->
            if (sourceReady) SurfaceEffect.Backdrop else SurfaceEffect.Solid
    }
}

internal fun Modifier.controlFace(base: Color, radius: Dp = LajurSpacing.buttonRadius): Modifier =
    clip(RoundedCornerShape(radius)).background(base)

@Composable
internal fun Modifier.iconControlFace(base: Color, radius: Dp = 21.dp): Modifier {
    val effect = surfaceEffect(ControlRole.InlineIcon, LocalFlatControls.current, false)
    val face = controlFace(base, radius)
    return if (effect == SurfaceEffect.Rim)
        face.drawWithCache(GlassRimDrawCache(style.dark, radius, true)) else face
}

@Composable
internal fun Modifier.floatingControl(role: ControlRole, source: GlassSource?, opaque: Boolean): Modifier {
    require(role == ControlRole.Dock || role == ControlRole.Add || role == ControlRole.Close)
    val s = style
    val base = if (role == ControlRole.Close) s.field else s.card
    val flat = opaque || LocalFlatControls.current
    val face = clip(CircleShape)
    if (surfaceEffect(role, flat, source != null) != SurfaceEffect.Backdrop) {
        val solid = face.background(base)
        return if (!flat && role == ControlRole.Dock)
            solid.border(.8.dp, s.text.copy(alpha = .18f), CircleShape) else solid
    }
    val tint = when (role) {
        ControlRole.Close -> .58f
        ControlRole.Add -> if (s.dark) .68f else .74f
        else -> if (s.dark) .66f else .74f
    }
    val radius = if (role == ControlRole.Close) 21.dp else null
    return face.background(base).lensedGlass(source, radius, if (role == ControlRole.Close) 9.dp else 13.dp, base)
        .glassFace(source, base, false, tint, fallbackTint = 1f, radius = radius, edge = 3.dp)
        .glassRim(s.dark, false, radius)
}

@Composable
internal fun Modifier.sheetFace(settings: Tuning, source: GlassSource?, opaque: Boolean): Modifier {
    val s = style
    val radius = settings.radius.dp
    val shape = RoundedCornerShape(topStart=radius,topEnd=radius)
    val flat = opaque || LocalFlatControls.current
    val effect = surfaceEffect(ControlRole.SheetHeader, flat, source != null)
    if (effect != SurfaceEffect.Backdrop)
        return clip(shape).background(s.popup)
    return clip(shape).background(s.popup)
        .lensedGlass(source, radius, (settings.blur * 3).dp, s.popup, band = 72.dp)
        .sheetMaterial(source, s.popup, false, settings.opacity)
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChoice(
    theme: Style, flat: Boolean, origin: Offset, bounds: androidx.compose.ui.geometry.Size, corner: CornerRadius
) {
    val selected = if (theme.dark) androidx.compose.ui.graphics.lerp(theme.field, theme.text, .13f) else theme.card
    drawRoundRect(selected, origin, bounds, corner)
}
