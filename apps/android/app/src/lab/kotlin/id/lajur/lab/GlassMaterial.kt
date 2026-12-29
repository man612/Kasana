package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.*
import androidx.compose.ui.layout.onSizeChanged
import android.graphics.RuntimeShader
import android.graphics.RenderEffect as PlatformEffect
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.geometry.isSpecified
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.highlight.Highlight
import com.kyant.backdrop.highlight.HighlightStyle
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.CompositingStrategy
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import android.graphics.Shader
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt

// Share a financial-content-free surface layer. Only small control surfaces are filtered.
// No bitmap readback, screenshot, network or refraction
// on financial content. Older/software rendering keeps the existing solid face.
internal class GlassSource(val backdrop: LayerBackdrop) {
    var incidence by mutableIntStateOf(0)
    val layer get() = backdrop.graphicsLayer
    var origin by mutableStateOf(Offset.Zero)
    val reflections = mutableStateListOf<Reflection>()
}

// A list child can contribute geometry, never a layer, bitmap, string or glyph.
// Observe movement from the sibling draw pass only, without recomposing the list.
internal class Reflection(val tone: Color, val radius: Dp) {
    var center by mutableStateOf(Offset.Unspecified)
}

private val LocalReflections = staticCompositionLocalOf<MutableList<Reflection>?> { null }

@Composable
internal fun Modifier.reflectTone(tone: Color, side: Dp): Modifier {
    val reflections = LocalReflections.current ?: return this
    val mark = remember(tone, side) { Reflection(tone.copy(.50f), side / 2) }
    DisposableEffect(reflections, mark) {
        reflections.add(mark)
        onDispose { reflections.remove(mark) }
    }
    return onGloballyPositioned {
        mark.center = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
    }
}

internal val LocalGlassSource = staticCompositionLocalOf<GlassSource?> { null }

// The source is session-local. Never sample the view on a software canvas.
// Keep a distinct layer when entering and leaving privacy.
internal fun workspaceOpticsEnabled(preview: Boolean, opaque: Boolean): Boolean = preview && !opaque

@Composable
internal fun rememberGlassSource(enabled: Boolean, sharedBackdrop: Boolean = false): GlassSource? {
    if (!enabled || !LocalMotionEffects.current || Build.VERSION.SDK_INT < 33 || !LocalView.current.isHardwareAccelerated) return null
    val layer = key(style.masked) { rememberGraphicsLayer() }
    // The dock, add button and active sheet consume the same workspace.
    // Share the GPU surface across controls. Never cache an image of the book.
    SideEffect {
        layer.compositingStrategy = if (sharedBackdrop) CompositingStrategy.Offscreen
            else CompositingStrategy.Auto
    }
    val canvas = style.canvas
    val backdrop = rememberLayerBackdrop(layer) {
        // Opaque safe backing prevents the real, unfiltered list showing
        // through the gaps between reflected shapes or outside page insets.
        drawRect(canvas)
        drawContent()
    }
    return remember(backdrop) { GlassSource(backdrop) }
}

internal fun Modifier.captureGlass(source: GlassSource?, visible: Boolean = false): Modifier {
    if (source == null) return this
    // Only the empty workspace Spacer and synthetic navigation swatch use this.
    return onGloballyPositioned { source.origin = it.positionInRoot() }
        .drawWithContent {
            if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
                // layerBackdrop draws once on the parent canvas before recording.
                // Suppress only that pass. The recording owns a different canvas.
                if (visible) drawContent() else clipRect(0f, 0f, 0f, 0f) { this@drawWithContent.drawContent() }
            }
        }
        .layerBackdrop(source.backdrop)
}

internal enum class LensTarget(val shoulder: Dp, val depth: Dp) {
    Rail(6.dp, 7.dp), Selection(10.dp, 16.dp), Add(12.dp, 17.dp),
    Toolbar(8.dp, 11.dp), Close(8.dp, 11.dp), Header(14.dp, 17.dp)
}

// Draw callbacks are serial on the UI thread. Keep failure local to this face.
// No snapshot writes while attaching a node or recording a frame.
private class LensStatus {
    var hardware = false
    var ready = false
    var reported = false
}

// A small range of incident angles. The press clock drives the reflection
// without changing any blur/lens uniform or allocating a style per frame.
private val glints = Array(25) { step ->
    Highlight(width = 1.dp, blurRadius = 0.dp, style = HighlightStyle.Default(
        intensity = .68f, angle = 24f + step * 1.75f, falloff = 1.6f))
}

// Local rails and backdrop controls share the light stops. Local rails never
// read the recorded layer, even when they sit next to a live toolbar icon.
@Composable
internal fun controlReflection(add:Boolean=false):Brush {
    val dark=style.dark
    val accent=style.blue
    val white=if(dark)style.text else style.canvas
    return remember(add,dark,accent,white){
        Brush.verticalGradient(
            0f to white.copy(if(dark) .18f else .44f),
            .27f to white.copy(.025f),
            .55f to white.copy(0f),
            .84f to accent.copy(if(add) .11f else .045f),
            1f to white.copy(if(dark) .10f else .32f)
        )
    }
}

@Composable
internal fun Modifier.lensedGlass(
    source: GlassSource, target: LensTarget, shape: CornerBasedShape,
    base: Color, tint: Float, frost: Dp, pressure: State<Float>? = null,
    location: State<Float>? = null
): Modifier {
    if (!LocalLajurUi.current.allowBackdrop) return clip(shape).background(base)
    val status = remember(source, target) { LensStatus() }
    val reduced = LocalReducedMotion.current
    val backing = style.canvas
    // A passive rail needs one hairline. Its safe backdrop supplies all interior light.
    val rail = target == LensTarget.Rail
    val reflection = if(target==LensTarget.Header || target==LensTarget.Rail)null else controlReflection(target==LensTarget.Add)
    val floor = if(target==LensTarget.Toolbar)
        androidx.compose.ui.graphics.lerp(backing,base,if(style.dark).52f else .84f)
    else base
    // Keep the modifier node and its shader cache through drag recompositions.
    val filter = remember(source, target, shape, base, tint, frost, pressure, location, reduced, backing, reflection, floor) {
        // A hardware View can still be replayed into a software canvas. Check
        // *outside* Kyant's highlight layer, before it creates a RuntimeShader.
        Modifier.drawWithContent {
            status.hardware = drawContext.canvas.nativeCanvas.isHardwareAccelerated
            drawContent()
        }.drawBackdrop(
            backdrop = source.backdrop,
            shape = { shape },
            shadow = null,
            // The layer can have a size before both coordinate callbacks run.
            // Keep an opaque safe floor even if Kyant has no sample this frame.
            onDrawBehind = { drawRect(backing) },
            effects = {
                // Backdrop also invokes effects on attach, before first measure.
                status.ready = false
                if (size.isSpecified && size.minDimension > 0f) {
                    try {
                        blur(frost.toPx())
                        lens(minOf(target.shoulder.toPx(), size.minDimension * .44f),
                            target.depth.toPx(), depthEffect = !rail)
                        status.ready = renderEffect != null
                    } catch (failure: RuntimeException) {
                        if (BuildConfig.DEBUG) android.util.Log.w("LajurOptics", "Fallback $target: ${failure.javaClass.simpleName}")
                        renderEffect = null
                    }
                }
            },
            highlight = {
                // Kyant resolves this BEFORE the inner node computes its first
                // non-zero size. Read touch state immediately, even on frame one.
                if (!status.hardware) null else if (rail) null else {
                    val press = if (reduced) 0f else pressure?.value ?: 0f
                    val x = if (reduced) 1.5f else location?.value ?: 1.5f
                    val incident = if (reduced) 0 else source.incidence
                    glints[(5f + 4f * x + 7f * press + incident).roundToInt().coerceIn(glints.indices)]
                }
            },
            onDrawBackdrop = { sample ->
                if (status.hardware && status.ready) sample()
            },
            onDrawSurface = {
                val live = status.hardware && status.ready && drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                    source.layer.size.width > 0 && source.layer.size.height > 0
                // A software canvas cannot sample the layer. Match the local rail
                // with the same opaque floor and light stops, without a shader.
                drawRect(if (live) base.copy(alpha = tint) else floor)
                if (reflection != null && (live || target==LensTarget.Toolbar)) drawRect(reflection)
                if (BuildConfig.DEBUG && live && !status.reported) {
                    status.reported = true
                    android.util.Log.i("LajurOptics", "Backdrop draw $target")
                }
            }
        )
    }
    return if (rail) then(filter).glassRim(style.dark, false, railInk = style.text) else then(filter)
}

// Downsampled CP24 reference for the dark Design Lab comparison only.
private const val LensShader = """
uniform shader content;
uniform float2 bounds;
uniform float dark;
uniform float depth;
uniform float radius;
half4 main(float2 p) {
    float r = min(radius, min(bounds.x, bounds.y) * 0.5);
    float2 center = bounds * 0.5;
    float2 halfBox = max(float2(0.0), center - float2(r));
    float2 nearest = clamp(p, center - halfBox, center + halfBox);
    float2 delta = p - nearest;
    float d = length(delta);
    float2 normal = delta / max(d, 0.001);
    float inside = max(r - d, 0.0);
    // Convex section through the rounded edge. The inward offset peaks
    // just at the edge and tapers smoothly into a nearly undistorted core.
    float band = min(r, depth * 1.42);
    float u = clamp(1.0 - inside / max(1.0, band), 0.0, 1.0);
    float bend = u * u / (1.55 - 0.55 * u);
    float2 sampleP = clamp(p - normal * min(r * 0.66, depth) * bend,
        float2(0.5), max(float2(0.5), bounds - float2(0.5)));
    half4 c = content.eval(sampleP);
    // Limit highlights directly under white glyphs without fogging dark pixels.
    float luma = dot(float3(c.rgb), float3(0.2126, 0.7152, 0.0722));
    // Only synthetic colour marks and surface shapes reach this sampler.
    // Control excessive luminance under the foreground glyphs.
    c.rgb *= half(1.0 - dark * 0.68 * smoothstep(0.16, 0.91, luma));
    // A small ambient reflection keeps the outline readable over pure black.
    c.rgb += half3(half(dark * 0.078 * (1.0 - smoothstep(0.0, 0.26, luma)))) * c.a;
    // Two opposing catchlights live on the curved edge. Keep the centre
    // optically quiet. Reuse the same premultiplied sample and edge normal.
    float incident = dot(normal, float2(-0.55, -0.835));
    float front = max(0.0, incident);
    float back = max(0.0, -incident);
    float rim = smoothstep(0.74, 1.0, u);
    float specular = (front*front*0.31 + back*back*0.18) * rim;
    float shoulder = 4.0*u*(1.0-u);
    c.rgb *= half(1.0 - 0.085*shoulder*shoulder);
    return half4(mix(c.rgb, half3(c.a), half(specular)), c.a);
}
"""

@RequiresApi(33)
private fun lensEffect(shader: RuntimeShader, width: Float, height: Float, depth: Float, radius: Float, dark: Boolean, frost: PlatformEffect?): androidx.compose.ui.graphics.RenderEffect? =
    runCatching {
        shader.setFloatUniform("bounds", width, height)
        shader.setFloatUniform("dark", if (dark) 1f else 0f)
        shader.setFloatUniform("depth", depth)
        shader.setFloatUniform("radius", radius)
        val optical = PlatformEffect.createRuntimeShaderEffect(shader, "content")
        val effect = if (frost != null) PlatformEffect.createChainEffect(optical,frost) else optical
        effect.asComposeRenderEffect()
    }.getOrNull()

@Composable
internal fun Modifier.alertPerimeter(source: GlassSource, radius: Dp, blur: Dp, fallback: Color): Modifier {
    if (Build.VERSION.SDK_INT < 33) return background(fallback)
    val dark = style.dark
    val lens = rememberGraphicsLayer()
    // Construct the AGSL program once per material instance, not once per animated size.
    val shader = remember { runCatching { RuntimeShader(LensShader) }.getOrNull() }
    val sample = .5f
    val blurPixels=with(LocalDensity.current){blur.toPx() * sample}
    // The blur kernel is independent of animated sheet bounds. Do not recreate
    // that GPU resource merely because the sheet height springs to a new value.
    val frost=remember(blurPixels){if(blurPixels>0f)runCatching{
        PlatformEffect.createBlurEffect(blurPixels,blurPixels,Shader.TileMode.CLAMP)
    }.getOrNull()else null}
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithCache {
        val height = size.height
        val pixels = IntSize((size.width*sample).roundToInt().coerceAtLeast(1),
            (height*sample).roundToInt().coerceAtLeast(1))
        val effect = if (Build.VERSION.SDK_INT >= 33 && shader != null && (blurPixels == 0f || frost != null) && size.width > 0f && height > 0f)
            lensEffect(shader, pixels.width.toFloat(), pixels.height.toFloat(), 15f * density * sample,
                radius.toPx() * sample, dark, frost) else null
        lens.renderEffect = effect
        onDrawWithContent {
            if (effect != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated &&
                source.layer.size.width > 0 && source.layer.size.height > 0) {
                val delta = source.origin - origin
                lens.record(this, layoutDirection, pixels) {
                    scale(sample, sample, Offset.Zero) {
                        translate(delta.x, delta.y) { drawLayer(source.layer) }
                    }
                }
                scale(1f / sample, 1f / sample, Offset.Zero) { drawLayer(lens) }
            } else drawRect(fallback)
            drawContent()
        }
    }
}


@Composable
internal fun NavigationSwatch(modifier:Modifier, source:GlassSource): Unit = LajurSlot(UiPart.Artwork) {
    val s=style
    androidx.compose.foundation.Canvas(modifier.captureGlass(source, visible = true)) {
        drawRect(s.sheetCard)
        drawCircle(s.blue.copy(.42f),size.height*.54f,Offset(size.width*.27f,0f))
        drawCircle(s.symbolPurple.copy(.36f),size.height*.66f,Offset(size.width*.87f,size.height))
    }
}

internal data class GlassBlend(val edge:Float,val inner:Float) {
    val center get()=edge+(1f-edge)*inner
}
internal fun glassBlend(faceTint:Float):GlassBlend {
    val edge=(faceTint-.20f).coerceIn(.50f,.74f)
    val center=(faceTint+.12f).coerceIn(.92f,.985f)
    val inner=((center-edge)/(1f-edge)).coerceIn(0f,1f)
    return GlassBlend(edge,inner)
}

// Paint the readable face after backdrop sampling. Host/software and old Android
// have no real blur; they must never render an unblurred transparent duplicate.
// Only the optional narrow edge retains more optical transmission.
internal fun Modifier.glassFace(
    source: GlassSource?, base: Color, opaque: Boolean, hardwareTint: Float,
    fallbackTint: Float = .98f, radius: Dp? = null, edge: Dp = 0.dp
): Modifier = drawWithCache {
    val inset = edge.toPx().coerceAtMost(minOf(size.width,size.height)/2f)
    val corner = (radius?.toPx() ?: size.height/2f).coerceAtMost(minOf(size.width,size.height)/2f)
    val blend=glassBlend(hardwareTint)
    onDrawWithContent {
        val optical = !opaque && source != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated
        val layered=optical && inset>0f && size.width>inset*2 && size.height>inset*2
        val tint=if(opaque)1f else if(layered)blend.edge else if(optical)hardwareTint else fallbackTint
        drawRect(base.copy(alpha=tint))
        if(layered) {
            // Transmit more of the lensed content around the material's edge,
            // while preserving a high-opacity, readable control field.
            drawRoundRect(base.copy(alpha=blend.inner),topLeft=Offset(inset,inset),
                size=Size(size.width-inset*2,size.height-inset*2),
                cornerRadius=CornerRadius((corner-inset).coerceAtLeast(0f)))
        }
        drawContent()
    }
}

// Fade to the fully opaque body before the lower edge of the 84 dp strip.
internal fun Modifier.sheetMaterial(base: Color, settings: SheetStyle): Modifier = drawWithCache {
    val tint = (settings.tuning.opacity / 100f - .57f).coerceIn(.29f,.50f)
    val wash = androidx.compose.ui.graphics.Brush.verticalGradient(
        0f to base.copy(alpha = tint), .62f to base.copy(alpha = tint + .14f),
        1f to base, endY = 72.dp.toPx())
    val edge = if (settings.floating) 5.dp.toPx().coerceAtMost(size.minDimension/2f) else 0f
    val corner = CornerRadius((settings.radius.toPx()-edge).coerceAtLeast(0f))
    onDrawWithContent {
        drawContent()
        if (edge == 0f) drawRect(wash)
        else drawRoundRect(wash, Offset(edge,edge), Size(size.width-2*edge,size.height-2*edge),corner)
    }
}

// Only workspace toolbars can read the sibling source. Preserve the list slot and its scroll anchor.
@Composable
internal fun WorkspaceGlassLayout(header:@Composable ()->Unit,viewport: androidx.compose.foundation.lazy.LazyListState,backdrop:GlassSource?,body:@Composable (Dp)->Unit): Unit = LajurSlot(UiPart.Workspace) {
    val s=style
    Box(Modifier.fillMaxSize()) {
        val density=LocalDensity.current
        var bar by remember(density) { mutableStateOf(56.dp) }
        key(backdrop) { WorkspaceBackdrop(backdrop,viewport) }
        Box(Modifier.fillMaxSize().background(s.canvas)) {
            CompositionLocalProvider(LocalReflections provides backdrop?.reflections) { body(bar) }
        }
        // Fade the scrolling surface into the theme behind the fixed heading.
        // Keep this scrim outside the lens source and the list hit-test path.
        Spacer(Modifier.fillMaxWidth().height(bar + 24.dp).drawWithCache {
            val wash = androidx.compose.ui.graphics.Brush.verticalGradient(
                0f to s.canvas, .48f to s.canvas.copy(alpha=.97f),
                .70f to s.canvas.copy(alpha=.86f), 1f to s.canvas.copy(alpha=0f))
            onDrawBehind {
                val progress = if (viewport.firstVisibleItemIndex > 0) 1f
                    else Motion.smooth(viewport.firstVisibleItemScrollOffset / 20.dp.toPx())
                if (progress > 0f) drawRect(wash,alpha=progress)
            }
        })
        Box(Modifier.fillMaxWidth().onSizeChanged { bar=with(density){it.height.toDp()} }
            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top))) {
            CompositionLocalProvider(LocalToolbarSource provides backdrop) { header() }
        }
    }
}
