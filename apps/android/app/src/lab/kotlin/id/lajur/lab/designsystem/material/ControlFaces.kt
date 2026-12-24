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
        val rimWidth = if (subtle) .65.dp.toPx() else .85.dp.toPx()
        val inset = rimWidth / 2f
        val shapeRadius = (radius?.toPx() ?: (size.height / 2)).coerceAtMost(size.height / 2)
        val top = Color.White.copy(alpha = if (!dark) .95f else if (subtle) .26f else .39f)
        val low = if (dark) Color.White.copy(.08f) else Color.Black.copy(.09f)
        val brush = Brush.linearGradient(
            0f to top, .28f to Color.White.copy(if (dark) .13f else .36f),
            .72f to low, 1f to Color.White.copy(if (dark) .31f else .70f),
            start = Offset.Zero, end = Offset(size.width, size.height)
        )
        onDrawWithContent {
            drawContent()
            drawRoundRect(brush, topLeft = Offset(inset, inset),
                size = androidx.compose.ui.geometry.Size((size.width-rimWidth).coerceAtLeast(0f), (size.height-rimWidth).coerceAtLeast(0f)),
                cornerRadius = CornerRadius((shapeRadius-inset).coerceAtLeast(0f)), style = Stroke(rimWidth))
        }
    }
}


// Draw a local face inside the captured workspace. Sampling its own backdrop
// here would make the GPU layer depend on itself.
internal val LocalToolbarSource = staticCompositionLocalOf<GlassSource?> { null }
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
    val source=LocalToolbarSource.current
    if (source!=null && !LocalFlatControls.current) {
        return clip(RoundedCornerShape(radius)).lensedGlass(source,radius,0.dp,base)
            .glassFace(source,base,false,.29f,fallbackTint=1f,radius=radius)
            .glassRim(style.dark,false,radius)
    }
    val effect = surfaceEffect(ControlRole.InlineIcon, LocalFlatControls.current, false)
    val fill = if (style.dark && effect == SurfaceEffect.Rim) androidx.compose.ui.graphics.lerp(base,style.text,.024f) else base
    val face = controlFace(fill, radius)
    return if (effect == SurfaceEffect.Rim)
        face.drawWithCache(GlassRimDrawCache(style.dark, radius, true)) else face
}

@Composable
internal fun Modifier.toolbarGlass(): Modifier = iconControlFace(style.card, LajurSpacing.iconFace / 2)

@Composable
internal fun Modifier.floatingControl(role: ControlRole, source: GlassSource?, opaque: Boolean): Modifier {
    require(role == ControlRole.Dock || role == ControlRole.Add || role == ControlRole.Close)
    val s = style
    val base = if (role == ControlRole.Close) s.field else s.card
    val flat = opaque || LocalFlatControls.current
    val face = clip(CircleShape)
    if (surfaceEffect(role, flat, source != null) != SurfaceEffect.Backdrop) {
        val solid = face.background(base)
        if (!flat && s.dark) return solid.glassRim(true, false)
        return if (!flat && role == ControlRole.Dock)
            solid.border(.8.dp, s.text.copy(alpha = .18f), CircleShape) else solid
    }
    val tint = when (role) {
        ControlRole.Close -> if (s.dark) .25f else .58f
        ControlRole.Add -> if (s.dark) .13f else .66f
        else -> if (s.dark) .19f else .64f
    }
    val radius = if (role == ControlRole.Close) 21.dp else null
    return face.lensedGlass(source, radius, if (role == ControlRole.Dock) 1.dp else 0.dp, base)
        .glassFace(source, base, false, tint, fallbackTint = 1f, radius = radius)
        .glassRim(s.dark, false, radius)
}

@Composable
internal fun Modifier.sheetFace(settings: Tuning, source: GlassSource?, opaque: Boolean): Modifier {
    val s = style
    val radius = settings.radius.dp
    val shape = RoundedCornerShape(radius)
    val flat = opaque || LocalFlatControls.current
    val effect = surfaceEffect(ControlRole.SheetHeader, flat, source != null)
    if (effect != SurfaceEffect.Backdrop)
        return clip(shape).background(s.popup).border(1.dp, s.text.copy(alpha = .12f), shape)
    return clip(shape)
        .lensedGlass(source, radius, (settings.blur * .65f).dp, s.popup, band = 84.dp)
        .sheetMaterial(source, s.popup, false, settings.opacity)
        .glassRim(s.dark, false, radius)
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChoice(
    theme: Style, flat: Boolean, origin: Offset, bounds: androidx.compose.ui.geometry.Size, corner: CornerRadius
) {
    val selected = if (theme.dark) androidx.compose.ui.graphics.lerp(theme.field, theme.text, .13f) else theme.card
    val x = if (bounds.width > 0f) Motion.indicatorStretch(origin.x/bounds.width) else 0f
    val y = if (bounds.height > 0f) Motion.indicatorStretch(origin.y/bounds.height) else 0f
    val dx = minOf(bounds.width*.094f,10.dp.toPx())*x
    val dy = minOf(bounds.height*.085f,6.dp.toPx())*y
    val squeeze = 1.4.dp.toPx()*x
    drawRoundRect(selected, origin-Offset(dx,dy-squeeze),
        androidx.compose.ui.geometry.Size(bounds.width+2f*dx,(bounds.height+2f*(dy-squeeze)).coerceAtLeast(0f)),corner)
}

// The rail is the lens. Selection is a neutral highlight within it.
internal fun Modifier.liquidSelection(s: Style, pressure: State<Float>) =
    drawWithCache {
        onDrawBehind {
            drawRect(s.text.copy(.115f + .065f * pressure.value.coerceIn(0f,1f)))
        }
    }

@Composable
internal fun Modifier.alertFace(settings: Tuning, source: GlassSource?, opaque: Boolean): Modifier {
    val s=style
    val radius=30.dp
    val face=clip(RoundedCornerShape(radius))
    if (opaque || LocalFlatControls.current || !s.dark) return face.background(s.popup)
    // The confirmation only transmits the backdrop at its perimeter.
    // Keep a single, opaque reading surface behind all copy and actions.
    val edge=if(source==null) face.background(s.field)
        else face.lensedGlass(source,radius,settings.blur.dp,s.popup)
            .glassFace(source,s.popup,false,.34f,fallbackTint=1f,radius=radius)
    return edge.glassRim(true,false,radius).drawWithCache {
        val inset=7.dp.toPx()
        val bounds=androidx.compose.ui.geometry.Size((size.width-2*inset).coerceAtLeast(0f),
            (size.height-2*inset).coerceAtLeast(0f))
        val inner=CornerRadius((radius.toPx()-inset).coerceAtLeast(0f))
        onDrawBehind { drawRoundRect(s.sheetCard,Offset(inset,inset),bounds,inner) }
    }
}

// A tinted, rimmed label over card art. Financial glyphs never become a lens source.
internal fun Modifier.artworkLabelFace(tint: Color, ink: Color, flat: Boolean): Modifier =
    clip(CircleShape).drawWithCache {
        val wash = Brush.verticalGradient(listOf(
            ink.copy(.19f),ink.copy(.04f),Color.Transparent,ink.copy(.065f)))
        onDrawBehind {
            drawRect(tint.copy(alpha=if(flat) 1f else .76f))
            if (!flat) drawRect(wash)
        }
    }.glassRim(dark=true,opaque=flat)
