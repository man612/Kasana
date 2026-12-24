package id.lajur.lab

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.*
import kotlinx.coroutines.launch

private enum class Finish(val key: String, val id: String, val en: String,
    val ground: Color, val glow: Color, val thread: Color) {
    Tide("tide","Samudra","Ocean",Color(0xff091935),Color(0xff1a559e),Color(0xff96e1ff)),
    Sky("sky","Langit","Sky",Color(0xff05284b),Color(0xff006baf),Color(0xff87e8ff)),
    Pine("pine","Pinus","Pine",Color(0xff0c2420),Color(0xff196042),Color(0xffb3e3a2)),
    Halo("halo","Orbit","Orbit",Color(0xff13222e),Color(0xff086367),Color(0xff6ee6cf)),
    Silk("silk","Sutra","Silk",Color(0xff101935),Color(0xff26447d),Color(0xffffc34c)),
    Sun("sun","Senja","Sunset",Color(0xff341321),Color(0xff973411),Color(0xffffc356)),
    Frost("frost","Embun","Frost",Color(0xff172033),Color(0xff514878),Color(0xffd5ccff)),
    Ink("ink","Grafit","Graphite",Color(0xff101015),Color(0xff40414a),Color(0xffe0e3ed));

    // Draw-only geometry, shared by stacked cards and their previews.
    val paths by lazy { makeEngraving(this) }
}

private const val PlateWidth = 366f

private fun makeEngraving(f: Finish): List<Path> {
    val w = PlateWidth
    val h = w / 1.586f
    val radial = f == Finish.Sun || f == Finish.Halo || f == Finish.Ink || f == Finish.Sky
    return List(if (radial) 27 else 22) { i ->
        val t = i / 26f
        Path().apply {
            if (radial) {
                val n = when (f) { Finish.Ink -> 16; Finish.Sun -> 9; Finish.Sky -> 2; else -> 5 }
                for (p in 0..180) {
                    val a = p * 2 * PI / 180
                    val r = (.06f + t*.36f) * (1 + .09f * cos(a*n + 6*t).toFloat())
                    val x = w * ((if (f==Finish.Sky) .69f else .78f) + r*cos(a).toFloat())
                    val y = h * (if (f==Finish.Sky) .76f else .71f) + w * r*sin(a).toFloat()
                    if (p == 0) moveTo(x,y) else lineTo(x,y)
                }
                close()
            } else {
                moveTo(0f, h*(.62f + .65f*t))
                cubicTo(w*.39f, h*(1.1f - .42f*t), w*.66f, h*(.20f + t), w*1.05f, h*(.27f+.52f*t))
            }
        }
    }
}

internal fun validCardStyle(value: String?) = value == null || Finish.entries.any { it.key == value } || WalletArt.entries.any { it.key==value }

private fun Account.finish() = Finish.entries.find { it.key == cardStyle } ?: when (markKey()) {
    "mandiri", "btn", "bjb" -> Finish.Silk
    "gopay", "bni" -> Finish.Halo
    "jago", "shopeepay", "seabank", "cimb", "ocbc", "linkaja" -> Finish.Sun
    "ovo", CASH_MARK -> Finish.Frost
    "dana", "jenius", "bca-digital" -> Finish.Sky
    "bsi", "permata" -> Finish.Pine
    "bca", "bri", "bca-syariah" -> Finish.Tide
    else -> Finish.Ink
}

// Scale original line engravings to the actual width. Cache paths
// outside the draw pass. Reveal the pattern below a quiet band for the figures.
private fun Modifier.engrave(f: Finish, lift: State<Float>) = drawWithCache {
    val w = size.width
    val h = w / 1.586f
    val ground = Brush.linearGradient(listOf(f.ground, f.glow, f.ground),
        Offset(w * -.2f,0f), Offset(w*1.25f,h*1.24f))
    val shade = Brush.verticalGradient(listOf(Color.Black.copy(.24f), Color.Transparent), endY=h*.6f)
    val silk = f == Finish.Silk
    val lines = f.paths
    val line = Stroke(maxOf(PlateWidth*.0019f, .65f * PlateWidth / w.coerceAtLeast(1f)))
    val foil = Brush.linearGradient(listOf(Color.Transparent,Color.White.copy(.09f),Color.Transparent),
        Offset(w*.28f,0f),Offset(w*.66f,h*.18f))
    onDrawBehind {
        drawRect(ground)
        drawRect(shade)
        val k = lift.value.coerceIn(0f,1f)
        scale(w / PlateWidth, pivot=Offset.Zero) {
            lines.forEachIndexed { index, path ->
                val strength = if (silk && index in 8..11) .94f else .23f + index*.009f
                drawPath(path, f.thread.copy(strength*(.37f+.63f*k)), style=line)
            }
        }
        drawRect(foil, alpha=.24f+.76f*k)
    }
}

@Composable
internal fun DeckToggle(cards: Boolean, change: () -> Unit) {
    val s = style
    val turn = animateFloatAsState(if (cards) 1f else 0f,
        if (LocalReducedMotion.current) snap() else Motion.deckToggleSpring(), label="Wallet switch")
    val label = if (cards) s("Tampilkan daftar","Show list") else s("Tampilkan dompet kartu","Show card wallet")
    LajurIconButton(label, change, Modifier.testTag("wallet-toggle"), s.field, LajurSpacing.touchTarget) {
        LajurIcon(if (cards) LajurGlyph.List else LajurGlyph.Cards, s.text, Modifier.size(21.dp).graphicsLayer {
            rotationZ = (turn.value - if (cards) 1f else 0f)*36f
        })
    }
}

// A drag only changes card presentation; committing a selected source or
// creating a transaction still requires its own explicit action.
internal fun deckSwipeIndex(current:Int,count:Int,distanceDp:Float,velocityDp:Float):Int? {
    if(count<2 || current !in 0 until count || !distanceDp.isFinite() || !velocityDp.isFinite()) return null
    val direction=when {
        abs(distanceDp)>=64f -> distanceDp
        abs(distanceDp)>=20f && abs(velocityDp)>=950f -> velocityDp
        else -> return null
    }
    return Math.floorMod(current + (if(direction<0f) 1 else -1),count)
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun WalletDeck(book: Ledger, order: AccountSort, model: LabModel,hidden:Boolean, scroll: androidx.compose.foundation.lazy.LazyListState? = null) {
    val accounts = remember(book,order) { book.sortedAccounts(order) }
    if (accounts.isEmpty()) {
        Label(style("Belum ada rekening","No accounts yet"))
        return
    }
    // An untouched deck has the requested order. Tapping brings precisely one
    // card to the front, without reordering siblings or the account ledger.
    var focus by rememberSaveable(order) { mutableStateOf<String?>(null) }
    val front = accounts.find { it.id==focus } ?: accounts.last()
    val stack = remember(accounts,front) { accounts.filterNot { it==front } + front }
    val reduced = LocalReducedMotion.current
    val reveal = rememberReveal(order, Motion.WalletDuration)
    val foldDistance = with(LocalDensity.current) { 94.dp.toPx() }
    val compression = remember(scroll,reduced,foldDistance) { derivedStateOf {
        when {
            scroll == null || reduced || !scroll.canScrollBackward -> 0f
            scroll.firstVisibleItemIndex > 0 -> 1f
            else -> {
                val info = scroll.layoutInfo
                val tail = info.visibleItemsInfo.lastOrNull()
                val offset = scroll.firstVisibleItemScrollOffset.toFloat()
                val range = if (tail == null || tail.index != info.totalItemsCount-1) foldDistance
                    else minOf(foldDistance,offset + tail.offset + tail.size + info.afterContentPadding - info.viewportEndOffset)
                (offset/range.coerceAtLeast(1f)).coerceIn(0f,1f)
            }
        }
    } }
    val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val touch=remember(order,accounts,reduced,hidden) { DeckTouch(scope) }
    val tension=remember(order,accounts,reduced) { DragOffset(scope) }
    val s=style
    val density=LocalDensity.current
    val scale=density.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("wallet-deck")) {
        val large=scale>1.23f || maxWidth<317.dp || accounts.any { s.money(book.balances.getValue(it)).length > 16 }
        // Quantize once. Rounding (index * peek) independently of each
        // header can make two adjacent click targets overlap by one pixel.
        val desiredPeek=if (large) (56+30*scale).dp else (maxWidth*.188f).coerceIn(61.dp,82.dp)
        val peekPx=with(density) { desiredPeek.roundToPx() }
        val peek=with(density) { peekPx.toDp() }
        val minimum = with(density) { if (large) maxOf(76.dp.toPx(),peekPx*.87f) else 49.dp.toPx() }
        val offsets = remember(compression,peekPx,minimum) { derivedStateOf {
            FloatArray(7) { magneticTravel(it,compression.value,peekPx.toFloat(),minimum) }
        } }
        val height=maxOf(maxWidth/1.586f,peek+(if(large) (96+37*scale).dp else 144.dp))
        // Once the front card approaches the centre, tuck the other cards
        // behind it. Measure against the actual front edge, including long decks.
        val compact = remember(scroll,reduced,peekPx,accounts.size,density) { derivedStateOf {
            if (scroll == null || reduced || !scroll.canScrollBackward) 0f else {
                val info = scroll.layoutInfo
                val deck = info.visibleItemsInfo.firstOrNull { it.key == "wallet" }
                if (deck == null) 0f else {
                    val frontTop = deck.offset + info.beforeContentPadding + accounts.lastIndex*peekPx
                    val start = minOf(info.viewportSize.height*.60f, 470f*density.density)
                    val edge = (start-frontTop)/(170f*density.density)
                    val passed = if (scroll.firstVisibleItemIndex > 0) 1f else
                        ((scroll.firstVisibleItemScrollOffset/foldDistance-.80f)/.20f).coerceAtLeast(0f)
                    Motion.smooth(minOf(edge,passed))
                }
            }
        } }
        val rim = with(density) { 7.dp.toPx() }
        val visible=with(density) { Rect(0f,0f,maxWidth.toPx(),(height+96.dp).toPx()) }
        Box(Modifier.fillMaxWidth().height(height + peek*accounts.lastIndex).handleDeck(touch,!reduced && !hidden)) {
            stack.forEachIndexed { i,account ->
                key(account.id) {
                    val open=account==front
                    val depth = stack.lastIndex-i
                    fun travel(rank: Int) = offsets.value[rank.coerceIn(0,6)]
                    fun depthScale() = 1f - minOf(depth,6)*.026f*compression.value
                    val tucked by remember(compact,open) { derivedStateOf { !open && compact.value > 0f } }
                    val slot=animateFloatAsState(i.toFloat(), if(reduced) snap() else spring(Motion.TravelDamping,240f),label="Deck position")
                    val lift=animateFloatAsState(if(open)1f else 0f,if(reduced) snap() else spring(Motion.TravelDamping,260f),label="Card lift")
                    val horizontal=remember(order,accounts,reduced) { DragOffset(scope) }
                    val dragGesture=if(open && accounts.size>1) Modifier.pointerInput(account.id,order,accounts,reduced) {
                        val tracker=VelocityTracker()
                        var dragOffset=0f
                        fun clear() { horizontal.track(null); tension.track(null); dragOffset=0f }
                        detectHorizontalDragGestures(
                            onDragStart={ tracker.resetTracking(); horizontal.track(0f); dragOffset=0f },
                            onDragCancel={ clear() },
                            onDragEnd={
                                val velocity=tracker.calculateVelocity().x/this.density
                                val current=accounts.indexOf(account)
                                val next=deckSwipeIndex(current,accounts.size,dragOffset/this.density,velocity)
                                clear()
                                if(next!=null) {
                                    focus=accounts[next].id
                                    scope.launch { requester.bringIntoView(visible) }
                                }
                            }
                        ) { change,dx ->
                            tracker.addPosition(change.uptimeMillis,change.position)
                            dragOffset=(dragOffset+dx).coerceIn(-112.dp.toPx(),112.dp.toPx())
                            if(!reduced) {
                                horizontal.track(dragOffset)
                                tension.track(dragOffset/112.dp.toPx())
                            }
                            change.consume()
                        }
                    } else Modifier
                    // All cards stay full size. Offset follows the finger in the
                    // draw phase; release retargets selection once, never a write.
                    val surface=Modifier.fillMaxWidth().height(height)
                        .offset { androidx.compose.ui.unit.IntOffset(0,(peekPx*slot.value).roundToInt()) }.then(dragGesture)
                        .graphicsLayer {
                            val amount = (lift.value*(1f-lift.value)).coerceIn(0f,.25f)
                            val distance=(stack.lastIndex-slot.value).coerceIn(0f,6f)
                            val pullBack=tension.value*distance/6f
                            transformOrigin=TransformOrigin(.5f,.92f)
                            translationX=horizontal.value-18.dp.toPx()*pullBack
                            val pull=(horizontal.value/112.dp.toPx()).coerceIn(-1f,1f)
                            rotationZ=if(open) -5f*amount + 7f*pull else -10f*pullBack
                            rotationY= -15f*pull+6f*pullBack
                            rotationX=4f*abs(pullBack)
                            cameraDistance=1000.dp.toPx()
                            translationY=if(open) -11.dp.toPx()*abs(pull) else -19.dp.toPx()*abs(pullBack)
                            scaleX=1f-.10f*amount-.012f*kotlin.math.abs(pull)
                            scaleY=1f-.018f*kotlin.math.abs(pull)
                            val normalized=slot.value/accounts.lastIndex.coerceAtLeast(1)-.5f
                            val spread=touch.fan
                            // Arrange headers around the common centre, preserving the hit order.
                            rotationZ+=touch.twist+normalized*48f*spread
                            translationY-=normalized*peekPx*accounts.lastIndex*.50f*spread
                            translationX-=normalized*size.width*.15f*spread
                            val shrink=.18f*spread+.14f*abs(touch.twist)/44f
                            scaleX-=shrink
                            scaleY-=shrink
                            if (!reduced) {
                                val t = componentPhase(reveal.value, minOf(i,8))
                                val fall = 1f-landing(t)
                                val press = (1f-abs(t-.62f)/.10f).coerceAtLeast(0f)
                                val scale = depthScale()
                                // Scale around the top edge so that the revealed strip is
                                // always aligned with its hit target, including on reversal.
                                val fold = compact.value
                                val compactTravel = depth*peekPx - minOf(depth,4)*rim
                                val shift = travel(stack.lastIndex)*.46f*(1f-fold) + minOf(2,stack.lastIndex)*rim*fold
                                val displacement = travel(depth)*(1f-fold) + compactTravel*fold
                                translationY += displacement - shift - size.height*.92f*(1f-scale) -
                                    fall * minOf(size.height*.93f, (96+minOf(i,6)*18).dp.toPx())
                                rotationZ += (if (i%2==0) -1f else 1f)*fall*7f
                                rotationX -= 24f*fall
                                scaleX *= scale*(1f-.09f*fall+.016f*press)
                                scaleY *= scale*(1f-.085f*fall-.04f*press)
                                alpha = (.18f+.82f*Motion.smooth(t/.42f)) *
                                    if (depth > 4) 1f-fold else 1f
                            }
                        }
                    WalletCard(account,book,open,peek,large,hidden,tucked,compact,surface.testTag("face-"+account.id),lift,{
                        // Round in pixels before measuring the exposed header, not its artwork.
                        val gap = peekPx - travel(depth) + travel(depth-1)
                        (gap/depthScale()).toInt().coerceAtMost(peekPx)
                    },{
                        if(hidden || reduced)0f else (tension.value+touch.twist/45f+touch.fan*.52f).coerceIn(-1f,1f)
                    },{
                        if (open && !hidden) model.update { copy(panel=Panel.AccountDetail,selectedAccountId=account.id,groupReturnId=null) }
                        else if(!open) {
                            focus=account.id
                            // The list scrolls under the floating dock. Reserve its full clearance
                            // in the requested rectangle, without adding a gap between list items.
                            scope.launch { requester.bringIntoView(visible) }
                        }
                    }) {
                        model.update {
                            if (panel != null || ledger !== book || draft != null || saving || identityLab != null) this
                            else copy(panel=Panel.AccountDetail,selectedAccountId=account.id,groupReturnId=null)
                                .contextEntry(book,Panel.AccountDetail)
                        }
                    }
                }
            }
            Spacer(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(height)
                .bringIntoViewRequester(requester))
        }
    }
}

@Composable
private fun WalletCard(account:Account,book:Ledger,front:Boolean,peek:Dp,large:Boolean,hidden:Boolean,
    tucked:Boolean,compact:State<Float>,modifier:Modifier,lift:State<Float>,headerHeight:()->Int,light:()->Float,select:()->Unit,record:()->Unit) {
    val s=style
    val inspect=LocalInspectCard.current
    val kind=book.catalog.accounts[account.id]?.kind
    val shape=RoundedCornerShape(22.dp)
    val art=account.artwork()
    val brand=account.institution()
    val phase = LocalPrivacyPhase.current
    val flat = LocalFlatControls.current
    val state=if(front) s("Di depan","At front") else s("Di belakang","Behind")
    val action=if(front) s("Lihat detail","View details") else s("Bawa ke depan","Bring forward")
    val ink=if (art==WalletArt.Pocket) Color(0xff39172a) else walletInk
    val paint=if(art!=null) Modifier.faceArt(art,light) else Modifier.engrave(account.finish(),lift)
    val recognized=art!=null || brand in listOf(Institution.Bca,Institution.Mandiri,Institution.Gopay,Institution.Dana,Institution.Jago)
    Box(modifier.shadow(if(front) 9.dp else 4.dp,shape,clip=false).clip(shape)) {
    // Paspor has a printed heading above its amount. Use its top margin
    // as the exposed strip contracts, keeping the two lines separate.
    val artwork = if (!front && art?.owner == "bca" && art.resource != null)
        Modifier.graphicsLayer {
            translationY = -(64.dp.toPx()-headerHeight()).coerceIn(0f,11.dp.toPx())
        } else Modifier
    Box(Modifier.matchParentSize().then(artwork).then(paint))
    Column(Modifier.fillMaxSize()
        .border(1.dp,Brush.linearGradient(listOf(Color.White.copy(.40f),Color.White.copy(.09f),Color.Black.copy(.25f))),shape)) {
        @Composable fun HeaderLogo() {
            when {
                recognized && brand!=null && !(brand==Institution.Jago && art==null) ->
                    CardBrand(brand,Modifier.size(94.dp,31.dp).componentEntrance(2,true).graphicsLayer {
                        if(brand==Institution.Gopay)translationX=light()*10.dp.toPx()
                    },true)
                account.markKey()==CASH_MARK -> Row(verticalAlignment=Alignment.CenterVertically) {
                    CashGlyph(ink,35.dp)
                    Spacer(Modifier.width(6.dp))
                    Label(s("Tunai","Cash"),16,true,ink)
                }
                else -> AccountMark(account,36.dp)
            }
        }
        @Composable fun Balance() {
            Box(Modifier.componentEntrance(4).resizeForContent()) {
                Spacer(Modifier.matchParentSize().walletLabelFace(phase,flat))
                Box(Modifier.padding(horizontal=10.dp,vertical=5.dp)) {
                    if (hidden) Spacer(Modifier.size(78.dp,18.dp))
                    else RollingMoney(book.balances.getValue(account),14,walletInk,singleLine=true)
                }
            }
        }
        val top=Modifier.fillMaxWidth().height(peek).layout { measurable, constraints ->
            val h = headerHeight().coerceIn(1,constraints.maxHeight)
            val header = measurable.measure(constraints.copy(minHeight=h,maxHeight=h))
            layout(header.width,constraints.maxHeight) { header.placeRelative(0,0) }
        }.graphicsLayer { alpha = if (front) 1f else 1f-Motion.smooth(compact.value*2.5f) }
            .then(if (tucked) Modifier.clearAndSetSemantics {} else Modifier.testTag("wallet-"+account.id)
            .semantics { stateDescription=state; if(!front || !hidden) onClick(action,null); contentDescription=if(hidden) s("Kartu","Card") else account.name }
            .then(if (hidden) Modifier.motionClick(enabled=!front,onClick=select)
                else Modifier.cardPress(s("Perbesar kartu","Enlarge card"),{ inspect(account) }) {
                    if (front) inspect(account) else select()
                })).padding(horizontal=15.dp)
        val issued=art?.resource!=null
        if (issued) {
            Box(top,contentAlignment=if(brand==Institution.Bca) Alignment.BottomStart else Alignment.CenterStart) {
                Box(Modifier.padding(bottom=2.dp)) { Balance() }
            }
        } else if (large) Column(top,verticalArrangement=Arrangement.SpaceEvenly) {
            HeaderLogo()
            Box(Modifier.align(Alignment.End)) { Balance() }
        } else Row(top,verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
            HeaderLogo()
            Balance()
        }
        val actionWidth = if (issued && !large) .82f else 1f
        if (front && hidden) {
            // Keep only an empty shell during dismissal. No outgoing action or label survives.
            Box(Modifier.weight(1f).fillMaxWidth().padding(horizontal=15.dp,vertical=11.dp),
                contentAlignment=Alignment.BottomStart) {
                Spacer(Modifier.fillMaxWidth(actionWidth).height(48.dp).walletLabelFace(phase,flat))
            }
        } else if (front) {
            Column(Modifier.weight(1f).fillMaxWidth().testTag("wallet-inspect-"+account.id)
                .semantics { onClick(s("Perbesar kartu","Enlarge card"),null) }
                .motionClick { inspect(account) }.padding(horizontal=15.dp,vertical=11.dp)
                .graphicsLayer { alpha=lift.value.coerceIn(0f,1f) },verticalArrangement=Arrangement.SpaceBetween) {
                if(issued) Spacer(Modifier.weight(1f))
                else Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    when (kind) {
                        "credit-card","current-account","saving","overdraft" -> CardChip()
                        "cash" -> Label("Rp",25,true,ink)
                        else -> LajurIcon(LajurGlyph.Wallet,ink,Modifier.size(29.dp))
                    }
                    val product=when(art) {
                        WalletArt.Blue,WalletArt.Gold,WalletArt.Platinum,WalletArt.Archipelago,WalletArt.Cross -> art.title
                        else -> s.accountKind(kind)
                    }
                    Label(product,12,true,ink,lines=1)
                }
                Column(Modifier.fillMaxWidth(actionWidth).walletLabelFace(phase,flat)) {
                    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).heightIn(min=48.dp).testTag("wallet-detail-"+account.id)
                            .motionClick(onClick=select).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            Label(account.name,13,true,Color.White,Modifier.weight(1f),lines=if(large)2 else 1)
                            Label("›",16,true,Color.White)
                        }
                        Spacer(Modifier.width(1.dp).height(23.dp).background(Color.White.copy(.35f)))
                        Row(Modifier.heightIn(min=48.dp).testTag("wallet-record-"+account.id)
                            .motionClick(onClick=record).padding(horizontal=12.dp),verticalAlignment=Alignment.CenterVertically) {
                            LajurIcon(LajurGlyph.Plus,Color.White,Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Label(s("Catat","Record"),13,true,Color.White)
                        }
                    }
                }
            }
        }
    }
    }
}

private val walletInk = Color.White
private val walletTint = Color(0xff18222d)

private fun Modifier.walletLabelFace(phase: State<Float>?, flat: Boolean): Modifier =
    graphicsLayer {
        val reveal = 1f-(phase?.value ?: 0f).coerceIn(0f,1f)
        alpha = Motion.smooth(reveal/.78f)
        transformOrigin = TransformOrigin(0f,.5f)
        scaleX = .38f+.62f*reveal
        scaleY = .64f+.36f*reveal
        translationY = 5.dp.toPx()*(1f-reveal)
    }.artworkLabelFace(walletTint,walletInk,flat)

@Composable
internal fun WalletVisibility(hidden:Boolean,toggle:()->Unit) {
    val s=style
    val label=if(hidden) s("Tampilkan saldo dan tindakan","Show balances and actions")
        else s("Sembunyikan saldo dan tindakan","Hide balances and actions")
    val blink=LocalPrivacyPhase.current ?: animateFloatAsState(if(hidden)1f else 0f,
        if(LocalReducedMotion.current) snap() else spring(Motion.TravelDamping,Motion.TravelStiffness),label="Wallet eye")
    LajurIconButton(label, toggle, Modifier.testTag("wallet-visibility"),
        keepRound = true, base = if (hidden) s.blue.copy(.17f) else s.card) {
        Canvas(Modifier.size(LajurSpacing.iconFace).padding(10.dp)) {
            val t=blink.value.coerceIn(0f,1f)
            val ink=androidx.compose.ui.graphics.lerp(s.text,s.blue,t)
            val w=size.width
            val stroke=w*.077f
            val lid = 4f*t*(1f-t)
            val eye=Path().apply {
                moveTo(w*.055f,w*.50f)
                quadraticTo(w*.50f,w*(-.11f+.10f*t+.47f*lid),w*.945f,w*.50f)
                quadraticTo(w*.50f,w*(1.11f-.10f*t-.47f*lid),w*.055f,w*.50f)
                close()
            }
            drawPath(eye,ink,style=Stroke(stroke,join=StrokeJoin.Round))
            drawCircle(ink,w*.15f*(1f-t)*(1f-lid))
            if(t>0f) {
                val start=Offset(w*.11f,w*.11f)
                val end=Offset(w*(.11f+.78f*t),w*(.11f+.78f*t))
                drawLine(s.card,start,end,stroke*2.5f,StrokeCap.Round)
                drawLine(ink,start,end,stroke,StrokeCap.Round)
            }
        }
    }
}

// A miniature of the same issuer artwork or user-selected engraving as WalletCard.
@Composable
internal fun FolioCard(account: Account, modifier: Modifier, light:()->Float={0f}) {
    val art = account.artwork()
    if (art != null) {
        ArtSample(art, modifier,light)
        return
    }
    val shape = RoundedCornerShape(12.dp)
    val steady = rememberUpdatedState(1f)
    Box(modifier.aspectRatio(1.586f).clip(shape).engrave(account.finish(), steady)
        .border(1.dp, style.switchThumb.copy(.28f), shape).padding(12.dp)) {
        AccountMark(account, 28.dp, captioned = true)
    }
}

@Composable
internal fun ArtSample(art:WalletArt,modifier:Modifier=Modifier,light:()->Float={0f}) {
    val brand=Institution.entries.find { it.key==art.owner }
    val shape=RoundedCornerShape(12.dp)
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1.586f).clip(shape).faceArt(art,light)
        .border(1.dp,Color.White.copy(.20f),shape)) {
        if(art.resource!=null) return@BoxWithConstraints
        val w=maxWidth
        Box(Modifier.padding(w*.05f).graphicsLayer {
            if(art==WalletArt.Pulse) {
                translationX=light()*w.toPx()*.048f
                translationY=-abs(light())*w.toPx()*.018f
                scaleX=1f+.07f*abs(light())
                scaleY=scaleX
            }
        }) {
            if (brand==null) CashGlyph(Color.White,w*.16f)
            else CardBrand(brand,Modifier.size(w*.34f,w*.102f),true)
        }
        if(art.owner in listOf("bca","bri","bni","bpd-diy","bsi","mandiri","jago")) {
            Box(Modifier.padding(start=w*.07f,top=w*.25f)) { CardChip(w*.115f) }
        }
    }
}

@Composable
private fun CardChip(width:Dp=39.dp) {
    Canvas(Modifier.size(width,width*(30f/39f)).clip(RoundedCornerShape(width*.16f))) {
        val ink = Color(0xff765527)
        val w=size.width
        val h=size.height
        drawRect(Brush.linearGradient(listOf(Color(0xffb58d50),Color(0xffffedb6),Color(0xffc59a59))))
        for (x in listOf(.29f,.71f)) drawLine(ink,Offset(x*w,0f),Offset(x*w,h),.8.dp.toPx())
        for (y in listOf(.32f,.68f)) {
            drawLine(ink,Offset(0f,y*h),Offset(.29f*w,y*h),.8.dp.toPx())
            drawLine(ink,Offset(.71f*w,y*h),Offset(w,y*h),.8.dp.toPx())
        }
        drawLine(ink,Offset(.29f*w,h*.5f),Offset(.71f*w,h*.5f),.8.dp.toPx())
    }
}

@Composable
internal fun CardStylePicker(preview: Account, enabled: Boolean, expanded: Boolean,
    expand: (Boolean) -> Unit, choose: (String?) -> Unit) {
    val s = style
    val focus = androidx.compose.ui.platform.LocalFocusManager.current
    val finish = preview.finish()
    val providerArt=preview.artwork()
    val auto = s("Otomatis","Automatic")
    val state = if (expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
    val heading = if (expanded) s("Pilih desain kartu","Choose card design") else s("Desain kartu","Card design")
    val subtitle = if (expanded) preview.name.ifBlank { s("Akun baru","New account") }
        else (if (preview.cardStyle == null) "$auto · " else "") + (providerArt?.title ?: s(finish.id,finish.en))
    CatalogRow(heading,subtitle,expanded=expanded,
        modifier=Modifier.testTag("card-style").semantics { stateDescription=state },glyph=LajurGlyph.Cards,
        open=if (enabled) ({ focus.clearFocus(); expand(!expanded) }) else null)
    MotionVisibility(expanded,follow=true) {
        Column(Modifier.fillMaxWidth()) {
            val light = rememberUpdatedState(1f)
            val reveal = rememberReveal(Unit,Motion.SeriesDuration)
            val original=preview.copy(cardStyle=null)
            val default = original.finish()
            CatalogRow("$auto · "+(original.artwork()?.title ?: s(default.id,default.en)),selected=preview.cardStyle==null,modifier=Modifier.testTag("finish-auto"),
                open=if(enabled) ({ choose(null); expand(false) }) else null)
            val columns = if (LocalDensity.current.fontScale > 1.35f) 1 else 2
            val variants=WalletArt.entries.filter { it.owner==preview.markKey() }
            if (variants.isNotEmpty()) {
                variants.chunked(columns).forEachIndexed { row,group ->
                    Row(Modifier.fillMaxWidth().revealAt(reveal,row),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        for (option in group) {
                            val active=option.key==preview.cardStyle
                            Column(Modifier.weight(1f).testTag("finish-"+option.key).motionSelect(active,enabled) {
                                choose(option.key)
                                expand(false)
                            }.padding(vertical=4.dp)) {
                                val shape=RoundedCornerShape(12.dp)
                                ArtSample(option,if(active) Modifier.border(2.dp,s.blue,shape) else Modifier)
                                Row(Modifier.padding(top=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                    Label(option.title,12,true,modifier=Modifier.weight(1f))
                                    SelectionGlyph(active,Modifier.size(19.dp))
                                }
                            }
                        }
                        if(group.size<columns) Spacer(Modifier.weight(1f))
                    }
                }
                Label(s("Motif Lajur","Lajur designs"),13,true,s.muted,Modifier.padding(top=8.dp))
            }
            Finish.entries.chunked(columns).forEachIndexed { index, pair ->
                Row(Modifier.fillMaxWidth().revealAt(reveal,index), horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                    for (option in pair) {
                        val active = option.key == preview.cardStyle
                        Column(Modifier.weight(1f).testTag("finish-"+option.key).motionSelect(active, enabled) {
                            choose(option.key)
                            expand(false)
                        }.padding(vertical=4.dp)) {
                            val shape = RoundedCornerShape(12.dp)
                            Box(Modifier.fillMaxWidth().aspectRatio(1.586f).clip(shape).engrave(option,light)
                                .border(if (active) 2.dp else 1.dp, if (active) s.blue else Color.White.copy(.16f),shape)
                                .padding(9.dp)) {
                                AccountMark(preview,24.dp,captioned=true)
                            }
                            Row(Modifier.padding(top=4.dp),verticalAlignment=Alignment.CenterVertically) {
                                Label(s(option.id,option.en),12,true,modifier=Modifier.weight(1f))
                                SelectionGlyph(active,Modifier.size(19.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}
