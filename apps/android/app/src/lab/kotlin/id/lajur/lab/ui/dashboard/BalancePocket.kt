package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.abs
import kotlin.math.roundToInt

// Extra cards only mount while fanned out. Selection is independent of the
// month, account order and the source used when recording a transaction.
@Composable
internal fun BalancePocket(accounts: List<Account>, open: (Account) -> Unit, balance: @Composable () -> Unit) {
    val s = style
    val inspect = LocalInspectCard.current
    val arrival = LocalIconProgress.current
    val motion = LocalListMotion.current
    val reduced = LocalReducedMotion.current
    var selected by rememberSaveable { mutableStateOf<String?>(null) }
    val liningFilter = leatherFilter(LocalLeather.current)
    var raised by rememberSaveable { mutableStateOf(false) }
    val index = remember(accounts, selected) {
        accounts.indexOfFirst { it.id == selected }.takeIf { it >= 0 } ?: accounts.lastIndex
    }
    val front = accounts.getOrNull(index)
    val expanded = raised && front != null
    val lift = animateFloatAsState(if (expanded) 1f else 0f,
        if (reduced) snap() else Motion.flowSpring(), label = "Pocket opening")
    val scope = rememberCoroutineScope()
    val drag = remember(accounts, reduced) { DragOffset(scope) }
    val touch=remember(accounts,reduced) { DeckTouch(scope) }
    val fanned by remember(touch) { derivedStateOf { touch.fan>.015f } }
    val swipe = if (accounts.size < 2) Modifier else Modifier.pointerInput(accounts, index, reduced) {
        val tracker = VelocityTracker()
        var distance = 0f
        fun settle() {
            drag.track(null)
            distance = 0f
        }
        detectHorizontalDragGestures(
            onDragStart = { tracker.resetTracking(); drag.track(0f) },
            onDragCancel = { settle() },
            onDragEnd = {
                val next = deckSwipeIndex(index, accounts.size, distance, tracker.calculateVelocity().x / density)
                settle()
                if (next != null) selected = accounts[next].id
            }
        ) { change, dx ->
            tracker.addPosition(change.uptimeMillis, change.position)
            distance = (distance + dx / density).coerceIn(-112f, 112f)
            if (!reduced) drag.track(distance)
            change.consume()
        }
    }

    BoxWithConstraints(Modifier.widthIn(max = 460.dp).fillMaxWidth().graphicsLayer {
        if (!reduced) {
            val enter = Motion.revealGeometry(arrival?.value ?: 1f,0)
            val pull = motion?.stretch ?: 0f
            val spill = motion?.scatter ?: 0f
            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f,.83f)
            cameraDistance = 950.dp.toPx()
            translationY = (27f*(1f-enter)+19f*pull).dp.toPx()
            translationX = (-16f*(1f-enter)+6f*spill).dp.toPx()
            scaleY = .88f+.12f*enter+.076f*pull
            scaleX = 1f-.023f*pull
            rotationZ = -4f*(1f-enter)+3f*spill
            rotationX = (1f-enter)*18f
        }
    }, contentAlignment = Alignment.TopCenter) {
        val width = maxWidth
        // Keep the card stack and the leather measured at a stable size.
        // Only the gap and the hit area follow the opening spring in layout.
        val slot = if (front == null) 0.dp else width * .19f
        val travel = if (front == null) 0.dp else width * .17f
        val opening = Modifier.layout { measurable, constraints ->
            val extension=(touch.pull*1.42f+touch.fan*.52f).coerceIn(0f,1.55f)
            val gap = (travel.toPx() * (lift.value+extension)).roundToInt().coerceAtLeast(0)
            val child = measurable.measure(constraints.offset(vertical = -gap))
            layout(child.width, child.height + gap) { child.placeRelative(0, gap) }
        }
        if (front != null) {
            val previous = accounts[Math.floorMod(index - 1, accounts.size)]
            val next = accounts[(index + 1) % accounts.size]
            Box(Modifier.fillMaxWidth().height(slot + travel + 110.dp), contentAlignment = Alignment.TopCenter) {
                Image(walletTexture(R.drawable.folio_lining), null, Modifier.fillMaxWidth()
                    .then(opening).padding(top = (slot - 26.dp).coerceAtLeast(0.dp)).height(80.dp), contentScale = ContentScale.FillBounds, colorFilter = liningFilter)
                val positions = remember(accounts.size) {
                    when (accounts.size) {
                        1 -> listOf(0)
                        2 -> listOf(1, 0)
                        else -> listOf(-1, 1, 0)
                    }
                }
                if(fanned && accounts.size>3) {
                    val extra=(accounts.size-3).coerceAtMost(9)
                    for(j in 0 until extra) {
                        val other=accounts[(index+2+j)%accounts.size]
                        val arc=2f*(j+1)/(extra+1)-1f
                        key("fan",other.id) {
                            FolioCard(other,Modifier.width(width*.61f).testTag("pocket-fan").clearAndSetSemantics {}.graphicsLayer {
                                val open=touch.fan
                                alpha=(open*3f).coerceIn(0f,1f)
                                transformOrigin=androidx.compose.ui.graphics.TransformOrigin(.5f,1f)
                                rotationZ=touch.twist+arc*39f*open
                                translationY=size.height*(.28f-.34f*open)
                                scaleX=.95f
                                scaleY=scaleX
                            })
                        }
                    }
                }
                // Keep the centre last in paint order, even on a rapid reversal.
                for (position in positions) {
                    val account = when (position) {
                        -1 -> previous
                        1 -> next
                        else -> front
                    }
                    key(account.id) {
                        PocketCard(account, position, width, lift, drag,touch)
                    }
                }
            }
            // The cards extend under the stitched edge. Hit regions end above
            // the balance so a drag cannot also open the trend or select a tab.
            Row(Modifier.fillMaxWidth().layout { measurable, constraints ->
                val height = (slot + 34.dp + travel * lift.value).roundToPx()
                val child = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                layout(child.width, child.height) { child.placeRelative(0, 0) }
            }.testTag("folio-cards").handleDeck(touch,!reduced,pocket=true).then(swipe)) {
                @Composable fun Edge(account: Account, tag: String) {
                    Spacer(Modifier.width((width * .19f).coerceAtLeast(48.dp)).fillMaxHeight()
                        .testTag(tag).semantics {
                            contentDescription = s("Tampilkan kartu","Show card") + " " + account.name
                        }.motionClick { selected = account.id })
                }
                if (accounts.size > 2) Edge(previous, "folio-previous")
                Spacer(Modifier.weight(1f).fillMaxHeight().testTag("folio-front")
                    .semantics {
                        contentDescription = front.name
                        stateDescription = s("Kartu","Card") + " ${index + 1} / ${accounts.size}"
                        onClick(if (expanded) s("Simpan kartu","Put card away") else s("Angkat kartu","Lift card"), null)
                    }.cardPress(s("Perbesar kartu","Enlarge card"), { inspect(front) }) { raised = !raised })
                if (accounts.size > 1) Edge(next, "folio-next")
            }
        }
        Box(Modifier.fillMaxWidth().then(opening).padding(top = slot)) {
            PocketLeather(Modifier.matchParentSize().graphicsLayer {
                val progress = arrival?.value ?: 1f
                val open = if(reduced) 1f else Motion.revealGeometry(progress,1)
                transformOrigin = androidx.compose.ui.graphics.TransformOrigin(.5f,1f)
                cameraDistance = 850.dp.toPx()
                rotationX = -38f*(1f-open)-9f*(motion?.stretch ?: 0f)
                scaleY = .76f+.24f*open
            })
            Column(Modifier.fillMaxWidth().padding(start = 23.dp, end = 23.dp, top = 53.dp, bottom = 20.dp)) {
                if (front != null) MotionVisibility(expanded) {
                    Column {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min = LajurSpacing.touchTarget)
                            .testTag("folio-details").motionClick(enabled = expanded) { open(front) },
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
                            AccountMark(front, 28.dp, captioned = true)
                            Label(front.name, 15, true, modifier = Modifier.weight(1f))
                            ChoiceChevron()
                        }
                        BareAction(s("Perbesar","Enlarge"),Modifier.testTag("folio-enlarge"),expanded) { inspect(front) }
                        }
                        Hairline()
                        Spacer(Modifier.height(LajurSpacing.related))
                    }
                }
                balance()
            }
        }
    }
}

@Composable
private fun PocketCard(account: Account, position: Int, width: Dp, lift: State<Float>,
    drag: DragOffset,touch:DeckTouch) {
    val s = style
    val reduced = LocalReducedMotion.current
    val arrival = LocalIconProgress.current
    val motion = LocalListMotion.current
    val side = animateFloatAsState(position.toFloat(),
        if (reduced) snap() else spring(Motion.TravelDamping, Motion.TravelStiffness),
        label = "Card slot")
    fun pull() = if (position == 0) drag.value else 0f
    val shape = RoundedCornerShape(12.dp)
    FolioCard(account, Modifier.width(width * .61f)
        .graphicsLayer {
            val depth = abs(side.value)
            val travel = pull() / 112f
            val force=drag.value/112f
            val fan=depth*abs(force)
            val toward=(-side.value*force).coerceIn(0f,1f)
            val raised = lift.value * (1f - depth)
            val arc = if (reduced) 0f else raised * (1f - raised)
            translationX = size.width * (.279f + .035f*fan - .16f*toward) * side.value + pull().dp.toPx() * .82f
            translationY = size.height * (.065f + (.125f + .44f * lift.value) * depth -
                .09f * abs(travel) - .125f*toward + .025f*fan)
            val stretch=touch.fan
            val out=touch.pull
            translationX-=size.width*.21f*stretch*side.value
            translationY+=size.height*(out*(.16f*depth-.055f)+.13f*stretch*(1f-depth))
            rotationZ = side.value * (9f + 7f*fan - 12f*toward + 35f*stretch) + travel * 12f + touch.twist
            transformOrigin=androidx.compose.ui.graphics.TransformOrigin(.5f,.5f+.47f*stretch)
            rotationY = -travel * 18f + side.value*fan*8f
            rotationX = 4f * abs(travel) - 35f * arc - 13f*out
            cameraDistance = 900.dp.toPx()
            scaleX = 1f - .075f * depth + .085f * raised + .07f*toward + .10f*out*(1f-depth)
            scaleY = scaleX
            if (!reduced) {
                val beat = when(position) { -1 -> 2; 1 -> 3; else -> 4 }
                val ready = Motion.revealGeometry(arrival?.value ?: 1f,beat)
                val pressure = motion?.stretch ?: 0f
                val scatter = Motion.smooth(((motion?.scatter ?: 0f) - .085f*beat)/(1f-.085f*beat))
                val exposed = pressure*(1f-.36f*depth)
                val dir = side.value
                translationY += size.height*(.57f*(1f-ready)-.18f*exposed+scatter*(.19f*depth-.11f))
                translationX += size.width*dir*(.07f*pressure+.19f*scatter-.13f*(1f-ready))
                rotationX -= (1f-ready)*21f + 12f*exposed
                rotationZ += dir*(12f*pressure+29f*scatter) - (1f-depth)*17f*scatter
                rotationY += 13f*scatter*dir
                alpha = Motion.smooth(ready/.48f)
            }
        }.drawWithCache {
            val radius = 12.dp.toPx()
            val contact = s.canvas.copy(.17f)
            onDrawBehind {
                for (step in 1..2) {
                    val spread = step * 3.dp.toPx()
                    drawRoundRect(contact, Offset(-spread, 3.dp.toPx() - spread),
                        Size(size.width + 2 * spread, size.height + 2 * spread),
                        CornerRadius(radius + spread))
                }
            }
        }.clip(shape).clearAndSetSemantics {}
        .drawWithCache {
            val gloss = Brush.linearGradient(
                listOf(Color.Transparent, s.text.copy(.22f), Color.Transparent),
                Offset.Zero, Offset(size.width * .6f, size.height * .2f)
            )
            onDrawWithContent {
                drawContent()
                val travel = pull() / 112f
                val reflection = if (reduced) 0f else lift.value * .36f * (1f - abs(side.value))
                translate((.05f + reflection + travel * .62f) * size.width) {
                    drawRect(gloss, alpha = .38f + abs(travel) * .6f)
                }
            }
        },light={ (pull()/112f+touch.twist/50f+touch.pull*.62f+lift.value*.18f).coerceIn(-1f,1f) })
}

// Stretch only the middle field. Keep the cut edge and bottom stitching
// outside the text area when labels wrap or the wallet is open.
@Composable
internal fun PocketLeather(modifier: Modifier, tone:SurfaceTone=LocalLeather.current) {
    val filter=leatherFilter(tone)
    val leather = walletTexture(R.drawable.folio_pocket)
    Spacer(modifier.drawBehind {
        val width = size.width.roundToInt()
        val height = size.height.roundToInt()
        val top = 52.dp.roundToPx()
        val bottom = 20.dp.roundToPx()
        fun strip(start: Int, end: Int, y: Int, targetHeight: Int) {
            drawImage(leather, colorFilter=filter, srcOffset = IntOffset(0, start), srcSize = IntSize(leather.width, end - start),
                dstOffset = IntOffset(0, y), dstSize = IntSize(width, targetHeight))
        }
        // The source is a 3x nodpi texture.
        strip(0, 156, 0, top)
        strip(156, leather.height - 60, top, height - top - bottom)
        strip(leather.height - 60, leather.height, height - bottom, bottom)
    })
}
