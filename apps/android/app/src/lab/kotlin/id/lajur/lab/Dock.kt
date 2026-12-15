package id.lajur.lab

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.abs

// This one coordinate owns visuals only. Destination and accessibility selection are immediate.
private const val DockDamping = .90f
private const val DockStiffness = 360f
private const val SmallCell = 48f
private const val Tabs = 4

internal class DockGeometry(width: Float, progress: Float) {
    private val position = progress.coerceIn(0f, Tabs - 1f)
    private val cell = minOf(width / Tabs, SmallCell)
    private val extra = (width - cell * Tabs).coerceAtLeast(0f)
    val highlightLeft = cell * position
    val highlightWidth = cell + extra
    fun phase(index: Int) = (1f - abs(index - position)).coerceIn(0f, 1f)
    fun width(index: Int) = cell + extra * phase(index)
    fun left(index: Int) = cell * index + extra * (index - position).coerceIn(0f, 1f)
    fun highlightedCenter(index: Int): Boolean =
        left(index) + width(index) / 2f in highlightLeft..(highlightLeft + highlightWidth)
}

// Android does not expose a separate per-app Reduce Motion switch. The global animation
// duration scale is observable and requires no runtime permission. Dispose with the dock.
@Composable
internal fun animationsDisabled(): Boolean {
    val resolver = LocalContext.current.contentResolver
    val key = Settings.Global.ANIMATOR_DURATION_SCALE
    fun disabled() = Settings.Global.getFloat(resolver, key, 1f) <= 0f
    var reduced by remember(resolver) { mutableStateOf(disabled()) }
    DisposableEffect(resolver) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) { reduced = disabled() }
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(key), false, observer)
        reduced = disabled()
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

@Composable
internal fun Dock(active: Tab, model: LabModel, opaque: Boolean, modifier: Modifier) {
    val s = style
    val face = s.card.copy(alpha = if (opaque) 1f else .92f)
    val large = LocalDensity.current.fontScale > 1.2f
    val target = active.ordinal.toFloat()
    val reduce = animationsDisabled()
    val position = if (reduce) rememberUpdatedState(target) else animateFloatAsState(
        target, spring(dampingRatio = DockDamping, stiffness = DockStiffness, visibilityThreshold = .01f),
        label = "Dock rail"
    )
    Row(modifier.widthIn(max = 490.dp).fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(Modifier.weight(1f).clip(CircleShape).background(face).drawWithCache {
            val edge = if (s.dark) Color.White.copy(.24f) else Color.White.copy(.9f)
            val rim = Stroke(.8.dp.toPx())
            val r = size.height / 2
            val brush = Brush.linearGradient(listOf(edge, Color.Transparent), end = Offset(size.width * .78f, size.height))
            onDrawWithContent {
                drawContent()
                if (!opaque) drawRoundRect(brush, cornerRadius = CornerRadius(r), style = rim)
            }
        }.padding(4.dp)) {
            val compact = maxWidth < 273.dp || large
            val trackWidth = maxWidth.value
            val slotHeight = if (compact) 57.dp else 48.dp
            Layout(
                modifier = Modifier.fillMaxWidth().height(slotHeight).selectableGroup().testTag("dock-tabs"),
                content = {
                    Box(Modifier.background(s.text, CircleShape).testTag("dock-indicator"))
                    Tab.entries.forEach { tab ->
                        val selected = active == tab
                        val index = tab.ordinal
                        val name = s.tab(tab)
                        val press = remember { MutableInteractionSource() }
                        val held by press.collectIsPressedAsState()
                        val scale = if (reduce) rememberUpdatedState(1f) else animateFloatAsState(
                            if (held) .88f else 1f, spring(dampingRatio = .86f, stiffness = 720f),
                            label = "Dock press"
                        )
                        Layout(
                            modifier = Modifier.testTag(tab.name).clip(CircleShape)
                                .selectable(selected = selected, role = Role.Tab, interactionSource = press, indication = null) {
                                    model.update { copy(tab = tab, saved = false) }
                                }
                                .semantics { contentDescription = name },
                            content = {
                                Glyph(tab, position, trackWidth, scale, foreground = s.text, inverse = s.canvas)
                                if (selected && !large) {
                                    // The selectable supplies its full label; this is visual only.
                                    Label(name, if (compact) 11 else 12, true, s.canvas,
                                        Modifier.clearAndSetSemantics { })
                                }
                            }
                        ) { items, constraints ->
                            val geometry = DockGeometry(trackWidth, position.value)
                            val width = constraints.maxWidth
                            val height = constraints.maxHeight
                            val icon = items[0].measure(Constraints.fixed(24.dp.roundToPx(), 24.dp.roundToPx()))
                            val showLabel = items.size == 2 && geometry.phase(index) >= .92f && width >= 76.dp.roundToPx()
                            val labelConstraints = Constraints(maxWidth = (width - if (compact) 0 else icon.width + 5.dp.roundToPx()).coerceAtLeast(0),
                                maxHeight = (height - if (compact) icon.height else 0).coerceAtLeast(0))
                            val caption = if (showLabel) items[1].measure(labelConstraints) else null
                            layout(width, height) {
                                if (caption == null) {
                                    icon.placeRelative((width - icon.width) / 2, (height - icon.height) / 2)
                                } else if (compact) {
                                    val top = (height - icon.height - caption.height) / 2
                                    icon.placeRelative((width - icon.width) / 2, top)
                                    caption.placeRelative((width - caption.width) / 2, top + icon.height)
                                } else {
                                    val gap = 5.dp.roundToPx()
                                    val left = (width - icon.width - gap - caption.width) / 2
                                    icon.placeRelative(left, (height - icon.height) / 2)
                                    caption.placeRelative(left + icon.width + gap, (height - caption.height) / 2)
                                }
                            }
                        }
                    }
                }
            ) { items, c ->
                val width = c.maxWidth
                val height = c.maxHeight
                val geometry = DockGeometry(width / density, position.value)
                fun px(dp: Float) = (dp * density).roundToInt().coerceIn(0, width)
                val left = px(geometry.highlightLeft)
                val highlight = items[0].measure(Constraints.fixed(px(geometry.highlightLeft + geometry.highlightWidth) - left, height))
                val ends = IntArray(Tabs + 1) { index -> if (index == Tabs) width else px(geometry.left(index)) }
                val slots = (0 until Tabs).map { index ->
                    items[index + 1].measure(Constraints.fixed(ends[index + 1] - ends[index], height))
                }
                layout(width, height) {
                    highlight.placeRelative(left, 0)
                    slots.forEachIndexed { index, slot -> slot.placeRelative(ends[index], 0) }
                }
            }
        }
        val add = s("Tambah transaksi", "Add transaction")
        Box(Modifier.size(55.dp).clip(CircleShape).background(s.text).testTag("add")
            .clickable(role = Role.Button, onClick = model::openEditor).semantics { contentDescription = add },
            contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(24.dp)) {
                drawLine(s.canvas, Offset(0f, center.y), Offset(size.width, center.y), 1.6.dp.toPx(), StrokeCap.Round)
                drawLine(s.canvas, Offset(center.x, 0f), Offset(center.x, size.height), 1.6.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun Glyph(tab: Tab, position: State<Float>, trackWidth: Float, press: State<Float>, foreground: Color, inverse: Color) {
    Canvas(Modifier.size(24.dp).graphicsLayer { scaleX = press.value; scaleY = press.value }) {
        val geometry = DockGeometry(trackWidth, position.value)
        val phase = geometry.phase(tab.ordinal)
        val tone = if (geometry.highlightedCenter(tab.ordinal)) inverse else foreground
        val edge = Stroke(1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 24, pivot = Offset.Zero) {
            fun frame(x: Float, y: Float, w: Float, h: Float) =
                drawRoundRect(tone, Offset(x, y), Size(w, h), CornerRadius(2f), style = edge)
            when (tab) {
                Tab.Dashboard -> for (i in 0..3) frame(3f + i % 2 * 10, 3f + i / 2 * 10 + (1 - phase) * (i % 2), 7.5f, 7.5f)
                Tab.Accounts -> { frame(2f, 5f, 19f, 15f); frame(14f - phase, 10f, 8f, 5f); drawCircle(tone, 1f, Offset(17f, 12.5f)) }
                Tab.Journal -> {
                    frame(4f, 2f, 16f, 20f)
                    for (i in 0..2) drawLine(tone, Offset(8f, 8f + i * 4), Offset(13f + phase * (3 - i), 8f + i * 4), 1.15f, StrokeCap.Round)
                }
                Tab.Analysis -> for (i in 0..2) {
                    val h = 6f + (4 + 2 * phase) * i
                    frame(3f + 7 * i, 21f - h, 4f, h)
                }
            }
        }
    }
}
