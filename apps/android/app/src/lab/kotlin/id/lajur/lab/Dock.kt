package id.lajur.lab

import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Velocity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import kotlinx.coroutines.launch
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

// null is a transient solid fallback, never a third stored preference.
internal fun NavigationStyle.effective(sourceReady:Boolean, flat:Boolean):NavigationStyle? =
    takeIf { sourceReady && !flat }

// This one coordinate owns visuals only. Destination and accessibility selection are immediate.
private const val DockDamping = Motion.TravelDamping
private const val DockStiffness = Motion.TravelStiffness
private const val SmallCell = 48f
private const val Tabs = 4
private fun dockCell(width: Float): Float {
    val active = minOf(112f, maxOf(width / Tabs, width - (Tabs - 1) * SmallCell))
    return (width - active) / (Tabs - 1)
}

// Continuous inverse of the capsule center path, measured in logical dp.
// The gesture can stop at any point; the domain tab only changes on release.
internal fun dockScrubProgress(width: Float, x: Float): Float {
    if (width <= 0f) return 0f
    val cell = dockCell(width)
    val extra = (width - cell * Tabs).coerceAtLeast(0f)
    return ((x - (cell + extra) * .5f) / cell).coerceIn(0f, Tabs - 1f)
}

internal class DockGeometry(width: Float, progress: Float) {
    private val position = progress.coerceIn(0f, Tabs - 1f)
    private val cell = dockCell(width)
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

// Only the small add-button drawing reads the current. Passive scroll
// observation never competes with the wallet, list or system gestures.
internal class AddCurrent(private val density:Float) : NestedScrollConnection {
    private val drift=Animatable(0f)
    private var offset by mutableFloatStateOf(0f)
    private var release by mutableIntStateOf(0)
    private var scrolled=false
    val turns get() = drift.value+offset

    override fun onPostScroll(consumed:Offset,available:Offset,source:NestedScrollSource):Offset {
        if(consumed.y!=0f) {
            offset=(offset-consumed.y/(density*1250f))%1f
            scrolled=true
        }
        return Offset.Zero
    }

    override suspend fun onPostFling(consumed:Velocity,available:Velocity):Velocity {
        if(scrolled) {
            scrolled=false
            release++
        }
        return Velocity.Zero
    }

    suspend fun settle(destination:State<Tab>) {
        // The first snapshot is just a baseline, including after resume or a sheet.
        // Only an actual tab change or a completed scroll can start a new tail.
        snapshotFlow { destination.value to release }.drop(1).collectLatest {
            // Retarget in place, including after a quick reversal. The cycle
            // has a finite tail and schedules no frames once the water settles.
            drift.animateTo(drift.value+1f,tween(Motion.RevealDuration*6,easing=LinearOutSlowInEasing))
        }
    }
}

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
internal fun Dock(active: Tab, model: LabModel, opaque: Boolean, modifier: Modifier,
    selectBookTab: ((Tab) -> Unit)? = null, addToBook: (() -> Unit)? = null, canAdd: Boolean = true,
    current:AddCurrent?=null, covered:Boolean=false, navigationStyle:NavigationStyle=NavigationStyle.Clear) {
    val choose by rememberUpdatedState<(Tab) -> Unit>({ destination ->
        if (selectBookTab != null) selectBookTab(destination)
        else model.update { copy(tab = destination, saved = false) }
    })
    val s = style
    val source = LocalGlassSource.current.takeUnless { opaque }
    val effect = navigationStyle.effective(source != null, opaque || LocalFlatControls.current)
    val glass = effect != null
    val liquid = effect == NavigationStyle.Water
    val selectedInk = if (glass) s.text else s.actionText
    val restingInk = if (glass) lerp(s.text, s.muted, if (s.dark) .42f else .28f) else s.text
    val large = LocalDensity.current.fontScale > 1.2f
    val reduce = LocalReducedMotion.current
    val density = LocalDensity.current.density
    val layoutDirection = LocalLayoutDirection.current
    var dragged by remember { mutableStateOf<Float?>(null) }
    val target = dragged ?: active.ordinal.toFloat()
    val position = if (reduce) rememberUpdatedState(target) else animateFloatAsState(target,
        if (dragged != null) androidx.compose.animation.core.snap()
        else spring(dampingRatio = DockDamping, stiffness = DockStiffness, visibilityThreshold = .01f),
        label = "Dock rail"
    )
    // A slower fluid mass follows the finger. The rail itself always owns hit testing.
    val water = if (liquid && !reduce) animateFloatAsState(target,
        spring(dampingRatio=.56f, stiffness=79f, visibilityThreshold=.006f), label="Dock water")
        else position
    val last = remember { arrayOf(active) }
    val previous = remember(active) { last[0] }
    SideEffect { last[0]=active }
    val departing by remember(active,reduce,position) { derivedStateOf {
        !reduce && previous != active && abs(position.value-previous.ordinal)<.65f
    } }
    val home = LocalScrollHome.current
    val timeout = androidx.compose.ui.platform.LocalViewConfiguration.current.doubleTapTimeoutMillis
    val lastTap = remember(active) { longArrayOf(-1L) }
    val presses = Tab.entries.map { remember { MutableInteractionSource() } }
    val heldStates = presses.map { it.collectIsPressedAsState() }
    val touched = heldStates.indexOfFirst { it.value }
    val held = touched >= 0 || dragged != null
    val pulse = animateFloatAsState(if (held && !reduce) 1f else 0f,
        if (reduce) androidx.compose.animation.core.snap() else
            spring(dampingRatio = Motion.TravelDamping, stiffness = Motion.LayoutStiffness), label = "Dock light")

    val flow = if (!liquid) null else remember(position, water, pulse, layoutDirection) {
        DockWater(position, water, pulse, if (layoutDirection == LayoutDirection.Rtl) -1f else 1f)
    }
    if (flow != null && !reduce) LaunchedEffect(active,flow) {
        if (previous!=active) flow.cross(previous.ordinal,active.ordinal)
    }
    val scope = rememberCoroutineScope()
    Row(modifier.widthIn(max = 490.dp).fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(Modifier.weight(1f).shadow(if (glass || opaque) 0.dp else 5.dp, CircleShape, clip = false)
            .floatingControl(ControlRole.Dock, source, opaque, navigationStyle, pulse, position)
            .then(if (flow != null) Modifier.waterSurface(s,flow) else Modifier)
            // Observe the real impact point, even on a short tap. Never claim
            // the gesture from the tab, scrub or double-tap handlers.
            .then(if (flow == null || reduce) Modifier else Modifier.pointerInput(flow) {
                awaitEachGesture {
                    val down=awaitFirstDown(requireUnconsumed=false,pass=PointerEventPass.Initial)
                    scope.launch { flow.impact(down.position) }
                }
            })
            .padding(5.dp)) {
            val compact = maxWidth < 273.dp || large
            val trackWidth = maxWidth.value
            val slotHeight = if (compact) 52.dp else 50.dp
            Layout(
                modifier = Modifier.fillMaxWidth().height(slotHeight).selectableGroup().testTag("dock-tabs")
                    .pointerInput(density, layoutDirection) {
                        fun update(x: Float) {
                            val logical = if (layoutDirection == LayoutDirection.Rtl) size.width - x else x
                            dragged = dockScrubProgress(size.width / density, logical / density)
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { update(it.x) },
                            onDragCancel = { dragged = null },
                            onDragEnd = {
                                val pick = dragged?.roundToInt()?.coerceIn(0, Tabs - 1)
                                if (pick != null) choose(Tab.entries[pick])
                                dragged = null
                            }
                        ) { change, _ ->
                            update(change.position.x)
                            change.consume()
                        }
                    },
                content = {
                    Box(Modifier.testTag("dock-indicator").graphicsLayer {
                        val delta = if (flow != null) flow.drift * .5f else position.value - position.value.roundToInt()
                        val moving = kotlin.math.sin(abs(delta) * Math.PI).toFloat()
                        val distance = (target-position.value).coerceIn(-1f,1f)
                        transformOrigin = TransformOrigin(.5f-.30f*distance,.5f)
                        scaleY = 1f - .085f * moving + .036f * pulse.value
                        scaleX = 1f + .115f * moving + .024f * pulse.value
                        rotationZ = delta * moving * (if (liquid) 4f else 1.6f)
                        if (flow != null) translationY=flow.slosh*1.7.dp.toPx()
                    }.dockSelection(if (glass) source else null, flow, position, pulse))
                    Tab.entries.forEach { tab ->
                        val selected = active == tab
                        val index = tab.ordinal
                        val name = s.tab(tab)
                        val press = presses[index]
                        val held by heldStates[index]
                        val scale = if (reduce) rememberUpdatedState(1f) else animateFloatAsState(
                            if (held) .86f else 1f, Motion.pressSpec(held, reduce),
                            label = "Dock press"
                        )
                        Layout(
                            modifier = Modifier.testTag(tab.name).clip(CircleShape)
                                .selectable(selected = selected, role = Role.Tab, interactionSource = press, indication = null) {
                                    val now = android.os.SystemClock.uptimeMillis()
                                    if (selected && lastTap[0] >= 0 && now - lastTap[0] <= timeout) {
                                        lastTap[0] = -1L
                                        home?.tryEmit(Unit)
                                    } else {
                                        lastTap[0] = if (selected) now else -1L
                                        choose(tab)
                                    }
                                }
                                .semantics {
                                    contentDescription = name
                                    // Only static dock IDs; never expose book/record identifiers.
                                    testTagsAsResourceId = BuildConfig.LAB_CAPTURE_ALLOWED
                                },
                            content = {
                                Glyph(tab, position, trackWidth, scale, foreground = restingInk, inverse = selectedInk)
                                // Only the two endpoints can carry a caption. The
                                // previous word tucks into its icon as the pill leaves.
                                if ((selected || (departing && tab==previous)) && !large) {
                                    Label(name, if (compact) 11 else 12, true, selectedInk,
                                        Modifier.clearAndSetSemantics { })
                                }
                            }
                        ) { items, constraints ->
                            val geometry = DockGeometry(trackWidth, position.value)
                            val width = constraints.maxWidth
                            val height = constraints.maxHeight
                            val icon = items[0].measure(Constraints.fixed(24.dp.roundToPx(), 24.dp.roundToPx()))
                            val caption = if (items.size == 2) items[1].measure(Constraints(
                                maxWidth = trackWidth.dp.roundToPx().coerceAtLeast(1),
                                maxHeight = height)) else null
                            val gap = 5.dp.roundToPx()
                            val needed = if (caption == null) Int.MAX_VALUE else
                                caption.width + if (compact) 12.dp.roundToPx() else icon.width + gap + 12.dp.roundToPx()
                            // Move the icon first. Only fade in complete words once
                            // the entire run fits inside the slot and the moving pill.
                            val progress = geometry.phase(index)
                            val fits = (geometry.highlightWidth*density).roundToInt() >= needed
                            val phase = if (fits) Motion.smooth((progress - .38f) / .42f) else 0f
                            val labelAlpha = if (width >= needed) Motion.smooth((progress - .65f) / .35f) else 0f
                            layout(width, height) {
                                val centeredX = (width - icon.width) / 2f
                                val centeredY = (height - icon.height) / 2f
                                if (caption == null || !fits) {
                                    icon.placeRelative(centeredX.roundToInt(), centeredY.roundToInt())
                                } else if (compact) {
                                    val top = centeredY - caption.height * phase / 2f
                                    icon.placeRelative(centeredX.roundToInt(), top.roundToInt())
                                    caption.placeRelativeWithLayer((width - caption.width) / 2,
                                        (top + icon.height).roundToInt()) {
                                            alpha = labelAlpha
                                            scaleX = .78f+.22f*labelAlpha
                                            scaleY = .84f+.16f*labelAlpha
                                            translationY = (1f-labelAlpha)*3.dp.toPx()
                                        }
                                } else {
                                    val left = centeredX - (gap + caption.width) * phase / 2f
                                    icon.placeRelative(left.roundToInt(), centeredY.roundToInt())
                                    caption.placeRelativeWithLayer((left + icon.width + gap).roundToInt(),
                                        (height - caption.height) / 2) {
                                            alpha = labelAlpha
                                            scaleX = .78f+.22f*labelAlpha
                                            scaleY = .84f+.16f*labelAlpha
                                            translationY = (1f-labelAlpha)*3.dp.toPx()
                                        }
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
        if(current!=null && !covered && liquid && !reduce && canAdd) {
            val lifecycle=androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
            val destination=rememberUpdatedState(active)
            LaunchedEffect(current,lifecycle) {
                lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) { current.settle(destination) }
            }
        }
        val addPressure = remember(canAdd,reduce) { androidx.compose.animation.core.Animatable(0f) }
        Box(Modifier.size(60.dp).testTag("add").motionIconClick(addPressure,enabled = canAdd, onClick = {
            val remote = model.directorySession.value
            if (addToBook != null) addToBook()
            else if (remote == null) model.openEditor()
            else if (!remote.expired && model.state.value.panel == null) remote.cash.start(false)
        })
            .shadow(if (opaque) 0.dp else 5.dp, CircleShape, clip = false)
            .floatingControl(ControlRole.Add, source, opaque, navigationStyle, addPressure.asState())
            .then(if (flow != null) Modifier.graphicsLayer().addBubble(s,flow,addPressure.asState(),current) else Modifier)
            .semantics {
                contentDescription = add
                testTagsAsResourceId = BuildConfig.LAB_CAPTURE_ALLOWED
            },
            contentAlignment = Alignment.Center) {
            Canvas(Modifier.size(24.dp)) {
                val ink = when {
                    !canAdd -> s.muted.copy(alpha = .5f)
                    else -> s.text
                }
                drawLine(ink, Offset(0f, center.y), Offset(size.width, center.y), 1.9.dp.toPx(), StrokeCap.Round)
                drawLine(ink, Offset(center.x, 0f), Offset(center.x, size.height), 1.9.dp.toPx(), StrokeCap.Round)
            }
        }
    }
}

// A non-interactive sample uses the same finishes as the dock, with a
// dedicated sibling graphic. It can never dispatch a tab change or a write.
@Composable
internal fun NavigationPreview(navigation: NavigationStyle) {
    val s=style
    val flat=LocalFlatControls.current || LocalGlassSource.current==null
    val source=rememberGlassSource(!flat)
    val zero=rememberUpdatedState(0f)
    val one=rememberUpdatedState(1f)
    val water=if(navigation.effective(source!=null,flat)==NavigationStyle.Water)
        remember { DockWater(zero,zero,zero,1f) } else null
    if(water!=null && !LocalReducedMotion.current) LaunchedEffect(water) { water.cross(1,0) }
    Box(Modifier.fillMaxWidth().clip(androidx.compose.foundation.shape.RoundedCornerShape(18.dp))
        .background(s.sheetCard).testTag("navigation-preview")) {
        if(source!=null) NavigationSwatch(Modifier.matchParentSize(), source)
        Row(Modifier.fillMaxWidth().padding(10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp),
            verticalAlignment=Alignment.CenterVertically) {
            Row(Modifier.weight(1f).height(48.dp).floatingControl(ControlRole.Dock,source,flat,navigation)
                .then(if(water!=null) Modifier.waterSurface(s,water) else Modifier).padding(4.dp),
                verticalAlignment=Alignment.CenterVertically) {
                Tab.entries.forEach { tab ->
                    val selected=tab==Tab.Dashboard
                    val face = if (selected) Modifier.dockSelection(source, water, zero, zero) else Modifier
                    Box(Modifier.weight(1f).fillMaxHeight().then(face),contentAlignment=Alignment.Center) {
                        Glyph(tab,zero,240f,one,s.text,if(source==null)s.actionText else s.text)
                    }
                }
            }
            Box(Modifier.size(48.dp).floatingControl(ControlRole.Add,source,flat,navigation)
                .then(if(water!=null) Modifier.addBubble(s,water,zero,null) else Modifier),
                contentAlignment=Alignment.Center) { LajurIcon(LajurGlyph.Plus,s.text,Modifier.size(22.dp)) }
        }
    }
}

@Composable
private fun Glyph(tab: Tab, position: State<Float>, trackWidth: Float, press: State<Float>, foreground: Color, inverse: Color) {
    Canvas(Modifier.size(24.dp).graphicsLayer { val amount = 1f - press.value
        val delta = (position.value-tab.ordinal).coerceIn(-1f,1f)
        val flex = Motion.indicatorStretch(abs(delta))
        scaleX = press.value+.085f*flex
        scaleY = 1f-amount*.34f-.115f*flex
        translationY = -amount*13.dp.toPx()-flex*2.5.dp.toPx()
        rotationZ = amount * (if (tab.ordinal % 2 == 0) -44f else 44f) + delta*flex*14f }) {
        val geometry = DockGeometry(trackWidth, position.value)
        val phase = Motion.smooth(geometry.phase(tab.ordinal))
        val tone = if (geometry.highlightedCenter(tab.ordinal)) inverse else foreground
        val edge = Stroke(1.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        scale(size.width / 24, pivot = Offset.Zero) {
            fun frame(x: Float, y: Float, w: Float, h: Float) =
                drawRoundRect(tone, Offset(x, y), Size(w, h), CornerRadius(2f), style = edge)
            when (tab) {
                Tab.Dashboard -> for (i in 0..3) {
                    val x = 3f + i % 2 * 10
                    val y = 3f + i / 2 * 10
                    val nudge = (1f - phase) * if (i % 2 == 0) -.65f else .65f
                    val lift=Motion.indicatorStretch(phase)*if(i==0||i==3) 1.5f else -1.5f
                    frame(x, y + nudge + lift, 7.5f, 7.5f)
                }
                Tab.Accounts -> { frame(2f, 5f, 19f, 15f); frame(14f - phase, 10f, 8f, 5f); drawCircle(tone, 1f, Offset(17f, 12.5f)) }
                Tab.Journal -> {
                    frame(4f, 2f, 16f, 20f)
                    for (i in 0..2) drawLine(tone, Offset(8f, 8f + i * 4), Offset(13f + phase * (3 - i), 8f + i * 4), 1.15f, StrokeCap.Round)
                }
                Tab.Analysis -> for (i in 0..2) {
                    val h = 6f + (4 + 2 * phase) * i + Motion.indicatorStretch(phase)*(i+1)
                    frame(3f + 7 * i, 21f - h, 4f, h)
                }
            }
        }
    }
}
