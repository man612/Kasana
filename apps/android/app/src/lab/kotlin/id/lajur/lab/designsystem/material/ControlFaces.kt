package id.lajur.lab

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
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
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.scale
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

// The captured lens stays shared. All moving reflections are drawn underneath
// the controls without another backdrop, bitmap, blur or perpetual frame clock.
internal class DockWater(
    val position: State<Float>, private val mass: State<Float>,
    private val pressure: State<Float>, val direction: Float
) {
    private val ripple=Animatable(1f)
    var origin by mutableStateOf(Offset.Zero)
        private set
    val progress get() = ripple.value
    val drift get() = ((position.value-mass.value)*2.25f).coerceIn(-1f,1f)*direction
    // Two diminishing oscillations after contact. No idle animation.
    val slosh get():Float {
        val t=progress
        return if(t>=1f) 0f else kotlin.math.sin(15f*t)*(1f-t)
    }
    suspend fun impact(at:Offset) {
        origin=at
        ripple.snapTo(0f)
        ripple.animateTo(1f,tween(Motion.RevealDuration,easing=androidx.compose.animation.core.LinearEasing))
    }
    val press get() = pressure.value.coerceIn(0f,1f)
}

internal fun Modifier.waterSurface(s:Style, water:DockWater, button:Boolean=false) =
    drawWithCache {
        val h=size.height
        val w=size.width
        val light=if(s.dark) s.text else s.card
        val tint=lerp(s.blue,s.green,.25f)
        // Graphite glass on a dark canvas. Keep the milky lens confined to Add.
        val wash=if(button) Brush.radialGradient(
            0f to light.copy(.99f), .58f to light.copy(.91f),
            .82f to lerp(light,tint,.18f).copy(.89f), 1f to light.copy(.96f),
            center=Offset(.40f*w,.32f*h), radius=h*.68f
        ) else if(s.dark) Brush.verticalGradient(
            0f to tint.copy(.14f), .23f to s.canvas.copy(.30f),
            .64f to s.canvas.copy(.42f), 1f to tint.copy(.10f)
        ) else Brush.verticalGradient(
            0f to light.copy(.80f), .55f to tint.copy(.025f), 1f to tint.copy(.16f))
        val wave=Path()
        val waterline=lerp(tint,light,if(s.dark) .28f else .09f)
        val reflection=Brush.verticalGradient(
            0f to tint.copy(0f), .67f to tint.copy(.16f), 1f to waterline.copy(.32f))
        val radius=if(button) h*.52f else h*.97f
        val shine=Brush.radialGradient(listOf(light.copy(.82f),tint.copy(.26f),tint.copy(0f)),
            center=Offset.Zero,radius=radius)
        val edge=Stroke(1.1.dp.toPx())
        val inset=5.dp.toPx()
        val unit=density
        onDrawBehind {
            drawRect(wash)
            val lag=water.drift
            if(button) {
                drawCircle(light.copy(.86f),h*.47f,center,style=edge)
                translate(w*(.36f+.12f*lag),h*.13f) {
                    scale(.48f,.16f,Offset.Zero) { drawCircle(shine,radius,Offset.Zero) }
                }
                return@onDrawBehind
            }
            val pressure=water.press
            val geo=DockGeometry((w-2*inset)/unit,water.position.value)
            val centre=inset+(geo.highlightLeft+geo.highlightWidth*.5f)*unit
            val x=
                (if(water.direction>0) centre else w-centre)-lag*h*.31f
            // Grazing highlights on opposite edges of the convex shell.
            translate(x,0f) {
                scale(1f,.135f,Offset.Zero) { drawCircle(shine,radius,Offset.Zero,(if(s.dark) .23f else .48f)+.28f*pressure) }
            }
            translate(x+h*.31f,h) {
                scale(.78f,.12f,Offset.Zero) { drawCircle(shine,radius,Offset.Zero,.22f+.36f*kotlin.math.abs(lag)) }
            }
            val t=water.progress
            val slosh=water.slosh
            val strength=(kotlin.math.abs(lag)+pressure*.33f+1f-t).coerceIn(0f,1f)
            if(strength>.001f) {
                // A low wake follows the moving lens, crossing the bottom edge
                // of adjacent slots. Paint behind the glyphs in the same pass.
                val y=h*(.91f-.08f*strength)
                val crest=h*(.24f*lag+.18f*slosh)
                val peak=x-lag*h*.34f
                wave.rewind()
                wave.moveTo(peak-2*h,h)
                wave.cubicTo(peak-1.3f*h,y+crest,peak-.68f*h,y-crest,peak,y)
                wave.cubicTo(peak+.64f*h,y+crest,peak+1.35f*h,y-crest,peak+2*h,h)
                drawPath(wave,reflection,alpha=strength)
                drawPath(wave,waterline,alpha=.52f*strength,style=edge)
            }
            if(t<1f) {
                val point=water.origin
                val front=h*(.06f+1.86f*t)
                val fade=(1f-t)*(1f-t)
                drawCircle(waterline.copy(.46f*fade),front,point,style=edge)
                drawCircle(tint.copy(.12f*fade),front,point)
                if(t>.12f) drawCircle(waterline.copy(.26f*fade),front-h*.22f,point,style=edge)
            }
        }
    }

// A free surface with two rounded ends. During travel the trailing end
// necks in, then the wave returns as the mass overtakes the selected item.
internal fun Modifier.liquidSelection(s: Style, water: DockWater) = drawWithCache {
    val w=size.width
    val h=size.height
    val r=minOf(h,w)*.5f
    val pad=1.dp.toPx()
    val shape=Path()
    val light=if(s.dark) s.text else s.card
    val sky=lerp(lerp(s.blue,s.green,.30f),light,if(s.dark) .12f else .15f)
    val ice=lerp(sky,s.text,if(s.dark) .36f else .24f)
    val body=if(s.dark) Brush.verticalGradient(
        0f to ice.copy(.36f), .19f to sky.copy(.20f), .56f to sky.copy(.09f),
        .80f to s.symbolPurple.copy(.13f), 1f to sky.copy(.41f))
    else Brush.verticalGradient(
        0f to light.copy(.52f), .13f to sky.copy(.32f),
        .47f to sky.copy(.14f), .75f to s.symbolPurple.copy(.20f),
        .94f to sky.copy(.33f), 1f to light.copy(.46f))
    val lip=Brush.linearGradient(
        0f to light.copy(.94f), .24f to ice.copy(.66f), .47f to sky.copy(.15f),
        .74f to s.symbolPurple.copy(.46f), 1f to light.copy(.91f),
        start=Offset.Zero,end=Offset(w,h))
    val rim=Stroke(1.15.dp.toPx())
    val glint=Brush.radialGradient(listOf(light,ice.copy(.54f),sky.copy(0f)),Offset.Zero,r*.78f)
    onDrawBehind {
        val d=water.drift
        val power=kotlin.math.abs(d)
        val squeeze=r*(.40f*power+.12f*water.press)
        val a=pad+squeeze*maxOf(d,0f)
        val b=pad+squeeze*maxOf(-d,0f)
        val mid=h*.5f
        val wave=r*(.37f*d+.28f*water.slosh)
        shape.rewind()
        shape.moveTo(pad,mid)
        shape.cubicTo(pad,mid-(mid-a)*.58f,r*.43f,a,r,a)
        shape.cubicTo(w*.45f,a+wave,w*.55f,b-wave,w-r,b)
        shape.cubicTo(w-r*.43f,b,w-pad,mid-(mid-b)*.58f,w-pad,mid)
        shape.cubicTo(w-pad,mid+(mid-b)*.58f,w-r*.43f,h-b,w-r,h-b)
        shape.cubicTo(w*.55f,h-b-wave,w*.45f,h-a+wave,r,h-a)
        shape.cubicTo(r*.43f,h-a,pad,mid+(mid-a)*.58f,pad,mid)
        shape.close()
        drawPath(shape,body)
        drawPath(shape,lip,alpha=if(s.dark) .60f+.28f*power else .95f,style=rim)
        val shift=(water.position.value/3f-.5f)*water.direction
        val pool=(w-2*r).coerceAtLeast(0f)
        val x=r+pool*(.22f+.22f*shift+.20f*d).coerceIn(.04f,.96f)
        translate(x,a+pad*2.1f) {
            scale(.95f,.15f,Offset.Zero) { drawCircle(glint,r*.78f,Offset.Zero,.55f+.34f*power) }
        }
        translate(w-x,h-b-pad*2.2f) {
            scale(1.18f,.21f,Offset.Zero) { drawCircle(glint,r*.78f,Offset.Zero,.38f+.44f*power) }
        }
        if(power>.025f) {
            val side=if(d>0f) 1f else -1f
            val tail=if(d>0f) pad else w-pad
            // Pinch off a small satellite, then rejoin it on spring reversal.
            val bead=r*(.075f+.215f*power)
            val centre=Offset(tail-side*bead*(.64f+1.36f*power),mid+wave)
            drawCircle(sky.copy(.30f*power),bead,centre)
            drawCircle(ice.copy(.65f*power),bead,centre,style=rim)
            drawCircle(light.copy(.86f*power),bead*.24f,centre-Offset(bead*.31f,bead*.35f))
            if(power>.45f) {
                val small=centre-Offset(side*bead*1.58f,bead*1.17f)
                drawCircle(ice.copy(.68f*(power-.45f)),bead*.41f,small)
                drawCircle(light.copy(.71f*(power-.45f)),bead*.16f,small-Offset(0f,bead*.15f))
            }
        }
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
