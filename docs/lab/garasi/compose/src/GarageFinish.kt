package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.unit.dp

/** Study only. One fixed light at screen level, never sampled from form contents. */
internal enum class GarageFinish { Original, Graphite, Studio }

internal fun Modifier.garageGround(finish: GarageFinish, lightweight: Boolean = false): Modifier {
    if (finish == GarageFinish.Original) return background(garageFormBase)
    if (lightweight) return background(ink)
    val studio = finish == GarageFinish.Studio
    return drawWithCache {
        val width = size.width.coerceAtLeast(1f)
        val reach = minOf(width, 480.dp.toPx())
        val depth = Brush.verticalGradient(
            0f to carbon, .42f to garageFormBase, .78f to garageFormBase, 1f to ink
        )
        // The pool is wider than the header. Its tail dies inside the side gutters.
        val source = Offset(width - reach * .27f, -reach * .14f)
        val pigment = if (studio) sky else fog
        val light = Brush.radialGradient(
            0f to pigment.copy(if (studio) .28f else .135f),
            .54f to pigment.copy(if (studio) .077f else .042f),
            1f to pigment.copy(0f), center = source, radius = reach * .94f
        )
        // Short sections of concentric machining lines, lit on the outer edge only.
        val hub = Offset(width + reach * .12f, reach * .50f)
        val radii = floatArrayOf(.57f, .588f, .648f)
        val edge = Brush.linearGradient(
            0f to fog.copy(0f), .68f to fog.copy(.13f), 1f to fog.copy(0f),
            start = Offset(width - reach * .46f, 0f), end = Offset(width, reach * .18f)
        )
        val cut = Stroke(.68.dp.toPx())
        val limit = minOf(size.height, reach * .8f)
        onDrawBehind {
            drawRect(depth)
            clipRect(bottom = limit) {
                drawRect(light)
                if (studio) for (radius in radii) drawCircle(edge, reach * radius, hub, style = cut)
            }
        }
    }
}

/** Same layout and surface primitives as GarageFormCard. Only the finish varies. */
@Composable internal fun GarageStudyCard(
    finish: GarageFinish,
    lightweight: Boolean,
    content: @Composable ColumnScope.() -> Unit
) {
    if (finish == GarageFinish.Original) {
        GarageFormCard(content)
        return
    }
    val shape = SoftCorner(44.dp)
    val face = if (lightweight) Modifier.background(garageModalBase, shape) else {
        val studio = finish == GarageFinish.Studio
        val rim = Brush.linearGradient(
            0f to enamel.copy(.07f), .36f to enamel.copy(.20f),
            .56f to enamel.copy(.046f), 1f to enamel.copy(.025f),
            start = Offset.Zero, end = Offset(Float.POSITIVE_INFINITY, 0f)
        )
        Modifier.garagePanel(44, grain = false, rim = false)
            .drawWithCache {
                val light = if (studio) sky else fog
                val radius = size.width.coerceIn(1f, 480.dp.toPx())
                val source = Offset(size.width - radius * .24f, -radius * .32f)
                val spill = Brush.radialGradient(
                    listOf(light.copy(if (studio) .185f else .095f), light.copy(0f)),
                    source, radius * .94f
                )
                onDrawBehind { drawCircle(spill, radius * .94f, source) }
            }
            .weave(148.dp, .019f)
            .border(.7.dp, rim, shape)
    }
    Column(Modifier.fillMaxWidth().then(face).padding(horizontal = 17.dp, vertical = 18.dp), content = content)
}
