package id.lajur.lab

import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.ui.layout.onSizeChanged
import android.graphics.RuntimeShader
import android.graphics.RenderEffect as PlatformEffect
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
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
// No bitmap readback, screenshot, network, third-party dependency or refraction
// on financial content. Older/software rendering keeps the existing solid face.
internal class GlassSource(val layer: GraphicsLayer) {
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
    if (!enabled || Build.VERSION.SDK_INT < 33 || !LocalView.current.isHardwareAccelerated) return null
    val layer = key(style.masked) { rememberGraphicsLayer() }
    // The dock, add button and active sheet consume the same workspace.
    // Share the GPU surface across controls. Never cache an image of the book.
    SideEffect {
        layer.compositingStrategy = if (sharedBackdrop) CompositingStrategy.Offscreen
            else CompositingStrategy.Auto
    }
    return remember(layer) { GlassSource(layer) }
}

internal fun Modifier.captureGlass(source: GlassSource?): Modifier {
    if (source == null) return this
    return onGloballyPositioned { source.origin = it.positionInRoot() }.drawWithContent {
        if (drawContext.canvas.nativeCanvas.isHardwareAccelerated) {
            source.layer.record { this@drawWithContent.drawContent() }
            drawLayer(source.layer)
        }
    }
}

// A capsule-shaped optical gradient bends samples inward only near its edge.
// The UI above it is not the input texture and remains sharp. One filtered sample,
// clamped sample coordinates, no temporal readback or per-pixel loops.
private const val LensShader = """
uniform shader content;
uniform float2 bounds;
uniform float dark;
uniform float clearControl;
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
    // Keep the detail of the real backdrop, but temper saturated transaction
    // colours and bright lettering where they compete with the dock glyphs.
    c.rgb = mix(c.rgb, half3(half(luma)), half(clearControl * dark * 0.26));
    c.rgb *= half(1.0 - dark * (0.68 + 0.06 * clearControl) * smoothstep(0.16, 0.91, luma));
    // A small ambient reflection keeps the outline readable over pure black.
    c.rgb += half3(half(dark * (0.078 - 0.062 * clearControl) * (1.0 - smoothstep(0.0, 0.26, luma)))) * c.a;
    float light = max(0.0, dot(normal, float2(-0.55, -0.835)));
    float glint = light * light * smoothstep(0.89, 1.0, u) * 0.16;
    return half4(mix(c.rgb, half3(c.a), half(glint)), c.a);
}
"""

@RequiresApi(33)
private fun lensEffect(shader: RuntimeShader, width: Float, height: Float, depth: Float, radius: Float, dark: Boolean, clearControl: Boolean, frost: PlatformEffect?): androidx.compose.ui.graphics.RenderEffect? =
    runCatching {
        shader.setFloatUniform("bounds", width, height)
        shader.setFloatUniform("dark", if (dark) 1f else 0f)
        shader.setFloatUniform("clearControl", if (clearControl) 1f else 0f)
        shader.setFloatUniform("depth", depth)
        shader.setFloatUniform("radius", radius)
        val optical = PlatformEffect.createRuntimeShaderEffect(shader, "content")
        val effect = if (frost != null) PlatformEffect.createChainEffect(optical,frost) else optical
        effect.asComposeRenderEffect()
    }.getOrNull()

@Composable
internal fun Modifier.lensedGlass(source: GlassSource?, radius: Dp?, blur: Dp, fallback: Color, band: Dp? = null, clearControl: Boolean = false): Modifier {
    if (source == null || Build.VERSION.SDK_INT < 33) return this
    val dark = style.dark
    val lens = rememberGraphicsLayer()
    // Construct the AGSL program once per material instance, not once per animated size.
    val shader = remember { runCatching { RuntimeShader(LensShader) }.getOrNull() }
    // Only the two small navigation lenses bypass resampling and frost.
    // Sheets retain the half-resolution pass.
    val sample = if (clearControl) 1f else .5f
    val blurPixels=with(LocalDensity.current){blur.toPx() * sample}
    // The blur kernel is independent of animated sheet bounds. Do not recreate
    // that GPU resource merely because the sheet height springs to a new value.
    val frost=remember(blurPixels){if(blurPixels>0f)runCatching{
        PlatformEffect.createBlurEffect(blurPixels,blurPixels,Shader.TileMode.CLAMP)
    }.getOrNull()else null}
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithCache {
        val height = minOf(size.height, band?.toPx() ?: size.height)
        val pixels = IntSize((size.width*sample).roundToInt().coerceAtLeast(1),
            (height*sample).roundToInt().coerceAtLeast(1))
        val effect = if (Build.VERSION.SDK_INT >= 33 && shader != null && (blurPixels == 0f || frost != null) && size.width > 0f && height > 0f)
            lensEffect(shader, pixels.width.toFloat(), pixels.height.toFloat(), (if (clearControl) 10f else 15f) * density * sample,
                (radius?.toPx() ?: height / 2f) * sample, dark, clearControl, frost) else null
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
internal fun NavigationSwatch(modifier:Modifier, source:GlassSource) {
    val s=style
    androidx.compose.foundation.Canvas(modifier.captureGlass(source)) {
        drawRect(s.sheetCard)
        drawCircle(s.blue.copy(.42f),size.height*.54f,Offset(size.width*.27f,0f))
        drawCircle(s.symbolPurple.copy(.36f),size.height*.66f,Offset(size.width*.87f,size.height))
    }
}

// Blur only the clipped control rectangle. No water shader or animated uniforms.
@Composable
internal fun Modifier.clearGlass(source: GlassSource, base: Color, tint: Float): Modifier {
    if (Build.VERSION.SDK_INT < 33) return background(base)
    val blur = with(LocalDensity.current) { 3.dp.toPx() }
    val effect = remember(blur) {
        runCatching { PlatformEffect.createBlurEffect(blur, blur, Shader.TileMode.CLAMP).asComposeRenderEffect() }.getOrNull()
    } ?: return background(base)
    val patch = rememberGraphicsLayer()
    SideEffect { patch.renderEffect = effect }
    var origin by remember { mutableStateOf(Offset.Zero) }
    return onGloballyPositioned { origin = it.positionInRoot() }.drawWithContent {
        if (drawContext.canvas.nativeCanvas.isHardwareAccelerated && source.layer.size.width > 0 && source.layer.size.height > 0) {
            val delta = source.origin - origin
            patch.record { translate(delta.x, delta.y) { drawLayer(source.layer) } }
            drawLayer(patch)
            drawRect(base.copy(alpha=tint))
        } else drawRect(base)
        drawContent()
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

// The frosted area ends above the editable body. Its opaque lower stop
// also covers the sampled strip's bottom clamp and optical edge.
internal fun Modifier.sheetMaterial(source: GlassSource?, base: Color, opaque: Boolean, opacity: Int, light: Color) =
    drawWithCache {
        val tint = (opacity / 100f - .44f).coerceIn(.44f,.68f)
        val band = Size(size.width, minOf(size.height, 72.dp.toPx()))
        val reflection = androidx.compose.ui.graphics.Brush.verticalGradient(
            0f to light.copy(.145f), .22f to light.copy(.055f),
            1f to light.copy(0f), endY = band.height.coerceAtLeast(1f))
        val wash = androidx.compose.ui.graphics.Brush.verticalGradient(
            0f to base.copy(alpha = tint), .62f to base.copy(alpha = tint + .14f),
            1f to base, endY = 72.dp.toPx())
        onDrawWithContent {
            if (!opaque && source != null && drawContext.canvas.nativeCanvas.isHardwareAccelerated)
                drawRect(wash)
            else drawRect(base)
            if (!opaque && source != null) drawRect(reflection, size=band)
            drawContent()
        }
    }

// Only toolbar icons can read the sibling source. Preserve the list slot and its scroll anchor.
@Composable
internal fun WorkspaceGlassLayout(header:@Composable ()->Unit,viewport: androidx.compose.foundation.lazy.LazyListState,backdrop:GlassSource?,body:@Composable (Dp)->Unit) {
    val s=style
    Box(Modifier.fillMaxSize()) {
        val density=LocalDensity.current
        var bar by remember(density) { mutableStateOf(56.dp) }
        WorkspaceBackdrop(backdrop,viewport)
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
