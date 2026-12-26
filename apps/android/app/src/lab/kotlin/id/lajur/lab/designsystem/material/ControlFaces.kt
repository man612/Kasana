package id.lajur.lab

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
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
import kotlin.math.sin
import kotlin.math.cos
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.StrokeCap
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


internal val LocalToolbarSource = staticCompositionLocalOf<GlassSource?> { null }
internal val LocalFlatControls = staticCompositionLocalOf { false }

// Content always owns solid ink. Only siblings of the recorded layer may read it.
internal enum class ControlRole { Text, Choice, InlineIcon, Dock, Add, Close, SheetHeader }
internal enum class SurfaceEffect { Solid, Rim, Backdrop }

internal fun surfaceEffect(role: ControlRole, flat: Boolean, sourceReady: Boolean): SurfaceEffect {
    if (flat) return SurfaceEffect.Solid
    return when (role) {
        ControlRole.Text, ControlRole.Choice -> SurfaceEffect.Solid
        ControlRole.InlineIcon -> if (sourceReady) SurfaceEffect.Backdrop else SurfaceEffect.Rim
        ControlRole.Dock, ControlRole.Add, ControlRole.Close, ControlRole.SheetHeader ->
            if (sourceReady) SurfaceEffect.Backdrop else SurfaceEffect.Solid
    }
}

internal fun Modifier.controlFace(base: Color, radius: Dp = LajurSpacing.buttonRadius): Modifier =
    clip(RoundedCornerShape(radius)).background(base)

@Composable
internal fun Modifier.iconControlFace(base: Color, radius: Dp = 21.dp, pressure: State<Float>? = null): Modifier {
    // A tinted state (e.g. hidden balances) owns its alpha. A lens would
    // replace it with the surface tint, hiding a glyph of the same hue.
    val source = LocalToolbarSource.current?.takeIf { base.alpha == 1f }
    val effect = surfaceEffect(ControlRole.InlineIcon, LocalFlatControls.current, source != null)
    if (source!=null && effect == SurfaceEffect.Backdrop) {
        return clip(RoundedCornerShape(radius)).lensedGlass(source,radius,0.dp,base)
            .glassFace(source,base,false,.29f,fallbackTint=1f,radius=radius)
            .glassRim(style.dark,false,radius).iconDew(style,pressure)
    }
    val fill = if (style.dark && base.alpha == 1f && effect == SurfaceEffect.Rim) androidx.compose.ui.graphics.lerp(base,style.text,.024f) else base
    val face = controlFace(fill, radius)
    return if (effect == SurfaceEffect.Rim)
        face.drawWithCache(GlassRimDrawCache(style.dark, radius, true)).iconDew(style,pressure) else face
}

@Composable
internal fun Modifier.toolbarGlass(): Modifier {
    val face = iconControlFace(style.card, LajurSpacing.iconFace / 2)
    return if (LocalFlatControls.current) face else face.clearSheen(style)
}

@Composable
internal fun Modifier.floatingControl(role: ControlRole, source: GlassSource?, opaque: Boolean,
    navigationStyle: NavigationStyle = NavigationStyle.Clear): Modifier {
    require(role == ControlRole.Dock || role == ControlRole.Add || role == ControlRole.Close)
    val s = style
    val base = if (role == ControlRole.Close) s.field else s.card
    val flat = opaque || LocalFlatControls.current
    val face = clip(CircleShape)
    if (surfaceEffect(role, flat, source != null) != SurfaceEffect.Backdrop) {
        return face.background(base)
    }
    if (source == null) return face.background(base)
    if (role == ControlRole.Close) {
        return face.lensedGlass(source, 21.dp, 0.dp, base)
            .glassFace(source, base, false, if (s.dark) .25f else .58f, fallbackTint=1f, radius=21.dp)
            .glassRim(s.dark, false, 21.dp).iconDew(s, null)
    }
    if (navigationStyle == NavigationStyle.Clear)
        return face.clearGlass(source, s.field, if (s.dark) .36f else .49f)
            .glassRim(s.dark, false).clearSheen(s)
    val tint = if (role == ControlRole.Add) { if (s.dark) .20f else .55f }
        else if (s.dark) .24f else .56f
    return face.lensedGlass(source, null, 0.dp, base, clearControl = true)
        .glassFace(source, base, false, tint, fallbackTint = 1f)
        .glassRim(s.dark, false)
}

// A static shoulder and reflected lower edge also read over a plain canvas.
private fun Modifier.clearSheen(s: Style) = drawWithCache {
    val light = if (s.dark) s.text else Color.White
    val wash = Brush.verticalGradient(
        0f to light.copy(.19f), .20f to light.copy(.045f),
        .66f to light.copy(0f), 1f to s.reflectedInk().copy(.12f))
    val highlight = Brush.linearGradient(
        0f to light.copy(.16f), .27f to light.copy(0f),
        .73f to light.copy(0f), 1f to light.copy(.11f),
        start=Offset.Zero, end=Offset(size.width,size.height))
    onDrawBehind { drawRect(wash); drawRect(highlight) }
}

// The indicator follows the existing scrub spring. Move a single cached
// reflection with the finger. Do not start an extra animation or blur the label.
internal fun Modifier.clearSelection(s: Style, position: State<Float>? = null,
    pressure: State<Float>? = null) = clip(CircleShape)
    .background(lerp(s.field, s.blue, if (s.dark) .21f else .14f).copy(.83f))
    .drawWithCache(GlassRimDrawCache(s.dark, null, true))
    .drawWithCache {
        val glow = if (s.dark) s.text else Color.White
        val radius = size.maxDimension.coerceAtLeast(1f)
        val shine = Brush.radialGradient(listOf(glow.copy(.23f),glow.copy(0f)),
            center=Offset.Zero,radius=radius)
        val sign = if (layoutDirection == androidx.compose.ui.unit.LayoutDirection.Ltr) 1f else -1f
        onDrawBehind {
            val index = position?.value ?: 0f
            val phase = (index - kotlin.math.round(index)) * sign
            val pressed = (pressure?.value ?: 0f).coerceIn(0f,1f)
            translate(size.width*(.32f + phase*.55f),size.height*(-.18f + pressed*.28f)) {
                drawCircle(shine,radius,Offset.Zero,alpha=.55f + .45f*pressed)
            }
        }
    }

internal data class SheetStyle(val tuning: Tuning, val radius: Dp)

@Composable
internal fun Modifier.sheetFace(settings: SheetStyle, source: GlassSource?, opaque: Boolean): Modifier {
    val s = style
    val radius = settings.radius
    val shape = RoundedCornerShape(radius)
    val flat = opaque || LocalFlatControls.current
    val effect = surfaceEffect(ControlRole.SheetHeader, flat, source != null)
    if (effect != SurfaceEffect.Backdrop)
        return clip(shape).background(s.popup)
    return clip(shape)
        .lensedGlass(source, radius, (settings.tuning.blur * .65f).dp, s.popup, band = 84.dp)
        .sheetMaterial(source, s.popup, false, settings.tuning.opacity, if (s.dark) s.text else s.card)
        .glassRim(s.dark, false, radius)
}

internal fun androidx.compose.ui.graphics.drawscope.DrawScope.drawChoice(
    theme: Style, flat: Boolean, origin: Offset, bounds: androidx.compose.ui.geometry.Size, corner: CornerRadius, tone:Color?=null
) {
    val selected = if (theme.dark) androidx.compose.ui.graphics.lerp(theme.field, theme.text, .13f) else theme.card
    val x = if (bounds.width > 0f) Motion.indicatorStretch(origin.x/bounds.width) else 0f
    val y = if (bounds.height > 0f) Motion.indicatorStretch(origin.y/bounds.height) else 0f
    val dx = minOf(bounds.width*.094f,10.dp.toPx())*x
    val dy = minOf(bounds.height*.085f,6.dp.toPx())*y
    val squeeze = 1.4.dp.toPx()*x
    val start=origin-Offset(dx,dy-squeeze)
    val face=androidx.compose.ui.geometry.Size(bounds.width+2f*dx,(bounds.height+2f*(dy-squeeze)).coerceAtLeast(0f))
    val tint=if(tone==null || flat)selected else lerp(if(theme.dark)theme.field else theme.card,tone,if(theme.dark).17f else .10f)
    drawRoundRect(tint,start,face,corner)

}

// The captured lens stays shared. All moving reflections are drawn underneath
// the controls without another backdrop, bitmap, blur or perpetual frame clock.
internal class DockWater(
    val position: State<Float>, private val mass: State<Float>,
    private val pressure: State<Float>, val direction: Float
) {
    // Contact rings and the water displaced by a change of destination
    // settle independently. A release after a long drag still makes a wake.
    private val crossing=Animatable(1f)
    var travel by mutableFloatStateOf(0f)
        private set
    val phase get() = crossing.value
    suspend fun cross(from:Int,to:Int) {
        travel=(to-from).coerceIn(-1,1)*direction
        crossing.snapTo(0f)
        crossing.animateTo(1f,tween(Motion.RevealDuration*2,easing=androidx.compose.animation.core.LinearEasing))
    }
    private val ripple=Animatable(1f)
    var origin by mutableStateOf(Offset.Zero)
        private set
    val progress get() = ripple.value
    val drift get() = ((position.value-mass.value)*2.25f).coerceIn(-1f,1f)*direction
    // The rail rocks past equilibrium, then settles without an idle clock.
    val slosh get():Float {
        val t=progress
        val contact=if(t>=1f) 0f else kotlin.math.sin(15f*t)*(1f-t)
        val p=phase
        if (p>=1f) return contact
        val surge=kotlin.math.sin(19f*p)*(1f-p*p)*travel
        return (.34f*contact+surge).coerceIn(-1f,1f)
    }
    suspend fun impact(at:Offset) {
        origin=at
        ripple.snapTo(0f)
        ripple.animateTo(1f,tween(Motion.RevealDuration,easing=androidx.compose.animation.core.LinearEasing))
    }
    val press get() = pressure.value.coerceIn(0f,1f)
}

// Use the selected neutral surface for absorption. Only the reflected
// light carries a hint of the interface accent, never financial red/green.
private fun Style.reflectedInk():Color =
    if(dark) lerp(lerp(field,text,.51f),blue,.19f) else lerp(muted,blue,.46f)

// Tiny edge reflections on existing round glass controls only. Reuse the
// press spring and skip wide pills, selected solid buttons and text actions.
private fun Modifier.iconDew(s:Style, pressure:State<Float>?) = drawWithCache {
    val light=if(s.dark) s.text else s.blue
    val tint=s.reflectedInk()
    val radius=size.minDimension*.42f
    val pool=Brush.radialGradient(listOf(light.copy(.11f),tint.copy(.075f),tint.copy(0f)),
        center=Offset.Zero,radius=radius)
    val hair=Stroke(.85.dp.toPx(),cap=StrokeCap.Round)
    val inset=size.minDimension*.095f
    val bounds=androidx.compose.ui.geometry.Size(size.width-2*inset,size.height-2*inset)
    onDrawBehind {
        if (size.width>size.height*1.12f || bounds.minDimension<=0f) return@onDrawBehind
        val p=(pressure?.value ?: 0f).coerceIn(0f,1f)
        translate(size.width*(.58f-.14f*p),size.height*(.86f-.04f*p)) {
            scale(.85f+.12f*p,.33f,Offset.Zero) { drawCircle(pool,radius,Offset.Zero) }
        }
        drawArc(tint.copy(.21f+.21f*p),52f+24f*p,39f,false,Offset(inset,inset),bounds,style=hair)
        drawArc(light.copy(.15f+.17f*p),213f+22f*p,27f,false,Offset(inset,inset),bounds,style=hair)
        drawCircle(light.copy(.21f+.20f*p),size.height*.021f,Offset(size.width*(.76f-.08f*p),size.height*.80f))
    }
}

private fun DrawScope.bubble(point:Offset, r:Float, hue:Color, light:Color, edge:Stroke, opacity:Float) {
    drawCircle(hue.copy(.21f*opacity),r,point)
    drawCircle(hue.copy(.80f*opacity),r,point,style=edge)
    drawCircle(light.copy(.91f*opacity),r*.29f,point-Offset(r*.32f,r*.38f))
}

// The centre transmits the same backdrop as the dock. Colour gathers
// around the curved edge, leaving the plus sign sharply legible.
internal fun Modifier.addBubble(s:Style,water:DockWater,pressure:State<Float>,current:AddCurrent?) = drawWithCache {
    val r=size.minDimension*.5f
    val light=if(s.dark) s.text else s.card
    val tint=s.reflectedInk()
    val rim=lerp(tint,light,if(s.dark) .36f else .12f)
    val shell=Brush.radialGradient(
        0f to s.card.copy(.075f), .54f to s.field.copy(.055f),
        .77f to tint.copy(.045f), .94f to rim.copy(.19f), 1f to tint.copy(.09f),
        center=Offset(r,r),radius=r)
    val inset=r*.105f
    val bounds=androidx.compose.ui.geometry.Size(2*(r-inset),2*(r-inset))
    val edge=Stroke(.84.dp.toPx())
    val arc=Stroke(1.65.dp.toPx(),cap=StrokeCap.Round)
    val glint=Brush.radialGradient(listOf(light.copy(.72f),rim.copy(.32f),rim.copy(0f)),Offset.Zero,r*.62f)
    val lens=Brush.verticalGradient(0f to tint.copy(0f),.65f to tint.copy(.025f),
        .88f to rim.copy(.12f),1f to light.copy(.03f))
    val line=Path()
    onDrawBehind {
        val p=pressure.value.coerceIn(0f,1f)
        val turns=current?.turns ?: 0f
        val angle=turns*6.2831855f
        val sway=sin(angle)
        val tilt=(water.slosh*.56f+water.drift*.38f+p*.68f+.51f*sway).coerceIn(-1.2f,1.2f)
        val lift=cos(2f*angle)
        drawCircle(shell,r,center)
        // A curved free surface crosses the lower bowl. Its crest and the
        // reflection below lag each other, with the plus always on top.
        val level=r*(1.32f+.095f*lift-.18f*p)
        val slope=r*.35f*tilt
        val bend=r*(.16f*sin(2f*angle+.7f)+.15f*water.slosh)
        line.rewind()
        line.moveTo(0f,level+slope)
        line.cubicTo(.72f*r,level+slope+bend,1.15f*r,level-slope-bend,2f*r,level-slope)
        drawPath(line,rim.copy(.22f+.12f*p),style=edge)
        line.lineTo(2f*r,2f*r)
        line.lineTo(0f,2f*r)
        line.close()
        drawPath(line,lens)
        drawCircle(rim.copy(.34f),r*.98f,center,style=edge)
        drawArc(light.copy(.67f),204f+tilt*23f,32f+6f*lift,false,Offset(inset,inset),bounds,style=arc)
        drawArc(rim.copy(.70f),31f-tilt*23f,48f-7f*lift,false,Offset(inset,inset),bounds,style=arc)
        translate(r*(1.02f-.38f*tilt),r*(1.81f-.055f*lift)) {
            scale(.81f+.12f*lift,.27f,Offset.Zero) { drawCircle(glint,r*.62f,Offset.Zero) }
        }
        // Keep the air pockets at the sides of the glyph. Fade each before
        // wrapping the phase so quick reversals never teleport a visible bead.
        for(i in 0..3) {
            val raw=turns*2f+i*.251f+.18f
            val age=raw-kotlin.math.floor(raw)
            val opacity=Motion.smooth(age*5f)*Motion.smooth((1f-age)*5f)
            val side=if(i%2==0)1f else -1f
            val x=r*(1f+side*(.59f+.075f*sin(age*6.2831855f+i)+.05f*tilt))
            val y=r*(1.66f-1.32f*age+.06f*tilt*side)
            val bead=r*(if(i%3==0).094f else .059f)*(.70f+.36f*age)
            bubble(Offset(x,y),bead,rim,light,edge,.82f*opacity)
        }
    }
}

internal fun Modifier.waterSurface(s:Style, water:DockWater) =
    drawWithCache {
        val h=size.height
        val w=size.width
        val light=if(s.dark) s.text else s.card
        val tint=s.reflectedInk()
        val wash=if(s.dark) Brush.verticalGradient(
            0f to tint.copy(.065f), .18f to s.field.copy(.06f),
            .60f to s.popup.copy(.11f), .88f to s.card.copy(.06f), 1f to tint.copy(.065f)
        ) else Brush.verticalGradient(
            0f to light.copy(.80f), .55f to tint.copy(.025f), 1f to tint.copy(.16f))
        val wave=Path()
        val waterline=lerp(tint,light,if(s.dark) .28f else .09f)
        val reflection=Brush.verticalGradient(
            0f to tint.copy(0f), .67f to tint.copy(.16f), 1f to waterline.copy(.32f))
        val radius=h*.97f
        val shine=Brush.radialGradient(listOf(light.copy(.82f),tint.copy(.26f),tint.copy(0f)),
            center=Offset.Zero,radius=radius)
        val edge=Stroke(1.1.dp.toPx())
        val inset=5.dp.toPx()
        val unit=density
        onDrawBehind {
            drawRect(wash)
            val lag=water.drift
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
            val phase=water.phase
            val strength=(kotlin.math.abs(lag)+pressure*.33f+maxOf(1f-t,1f-phase*phase)).coerceIn(0f,1f)
            if(strength>.001f) {
                // A low wake follows the moving lens, crossing the bottom edge
                // of adjacent slots. Paint behind the glyphs in the same pass.
                val y=h*(.94f-.16f*strength)
                val crest=h*(.19f*lag+.30f*slosh)
                val peak=(x-lag*h*.34f+slosh*h*.55f).coerceIn(0f,w)
                wave.rewind()
                wave.moveTo(0f,y+crest*.54f)
                wave.cubicTo(peak*.35f,y+crest,peak*.72f,y-crest,peak,y)
                wave.cubicTo(peak+(w-peak)*.32f,y+crest,peak+(w-peak)*.71f,y-crest,w,y-crest*.54f)
                drawPath(wave,waterline,alpha=.61f*strength,style=edge)
                wave.lineTo(w,h)
                wave.lineTo(0f,h)
                wave.close()
                drawPath(wave,reflection,alpha=strength)
            }
            // Stagger seven bubbles in the wake. Each rises and pops at its
            // own height. The icon layer above always wins over the highlights.
            if(phase<1f) {
                val side=water.travel
                for(i in 0..6) {
                    val age=(phase-i*.057f)/(.45f+(i%3)*.085f)
                    if(age<=0f || age>=1f) continue
                    val opacity=Motion.smooth(age*6f)*Motion.smooth((1f-age)*4f)
                    val radiusPx=h*(.040f+((i*3)%5)*.013f)*(.70f+.42f*age)
                    val trail=h*(.28f+i*.205f+age*.30f)
                    val px=x-side*trail+h*.17f*kotlin.math.sin(age*7f+i)
                    val py=h*(.91f-age*(.63f+(i%3)*.12f)+slosh*.07f)
                    bubble(Offset(px,py),radiusPx,waterline,light,edge,opacity)
                }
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
    val sky=s.reflectedInk()
    val ice=lerp(sky,s.text,if(s.dark) .36f else .24f)
    val body=if(s.dark) Brush.verticalGradient(
        0f to ice.copy(.22f), .19f to sky.copy(.10f), .56f to sky.copy(.065f),
        .80f to sky.copy(.085f), 1f to ice.copy(.22f))
    else Brush.verticalGradient(
        0f to light.copy(.52f), .13f to sky.copy(.32f),
        .47f to sky.copy(.14f), .75f to sky.copy(.14f),
        .94f to sky.copy(.33f), 1f to light.copy(.46f))
    val lip=Brush.linearGradient(
        0f to light.copy(.83f), .24f to ice.copy(.53f), .47f to sky.copy(.16f),
        .74f to sky.copy(.40f), 1f to light.copy(.82f),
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
internal fun Modifier.alertFace(settings: SheetStyle, source: GlassSource?, opaque: Boolean): Modifier {
    val s=style
    val radius=settings.radius
    val face=clip(RoundedCornerShape(radius))
    if (opaque || LocalFlatControls.current || !s.dark) return face.background(s.popup)
    // The confirmation only transmits the backdrop at its perimeter.
    // Keep a single, opaque reading surface behind all copy and actions.
    val edge=if(source==null) face.background(s.field)
        else face.lensedGlass(source,radius,settings.tuning.blur.dp,s.popup)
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
