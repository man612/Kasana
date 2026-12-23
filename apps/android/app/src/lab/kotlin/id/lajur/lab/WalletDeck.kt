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
internal fun WalletDeck(book: Ledger, order: AccountSort, model: LabModel,hidden:Boolean) {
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
    val requester = remember { androidx.compose.foundation.relocation.BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val s=style
    val density=LocalDensity.current
    val scale=density.fontScale
    var dragOwner by remember(order,accounts,reduced) { mutableStateOf<String?>(null) }
    var dragOffset by remember(order,accounts,reduced) { mutableFloatStateOf(0f) }
    var dragging by remember(order,accounts,reduced) { mutableStateOf(false) }
    BoxWithConstraints(Modifier.fillMaxWidth().testTag("wallet-deck")) {
        val large=scale>1.23f || maxWidth<317.dp || accounts.any { s.money(book.balances.getValue(it)).length > 16 }
        // Quantize once. Rounding (index * peek) independently of each
        // header can make two adjacent click targets overlap by one pixel.
        val desiredPeek=if (large) (56+30*scale).dp else (maxWidth*.163f).coerceIn(54.dp,68.dp)
        val peekPx=with(density) { desiredPeek.roundToPx() }
        val peek=with(density) { peekPx.toDp() }
        val height=maxOf(maxWidth/1.586f,peek+(if(large) (96+37*scale).dp else 144.dp))
        val visible=with(density) { Rect(0f,0f,maxWidth.toPx(),(height+96.dp).toPx()) }
        Box(Modifier.fillMaxWidth().height(height + peek*accounts.lastIndex)) {
            stack.forEachIndexed { i,account ->
                key(account.id) {
                    val open=account==front
                    val slot=animateFloatAsState(i.toFloat(), if(reduced) snap() else Motion.deckTravel(),label="Deck position")
                    val lift=animateFloatAsState(if(open)1f else 0f,if(reduced) snap() else Motion.deckLift(),label="Card lift")
                    val horizontal=animateFloatAsState(if(dragOwner==account.id && !reduced)dragOffset else 0f,
                        if(reduced || dragging && dragOwner==account.id) snap() else Motion.deckTravel(),
                        label="Deck swipe settle")
                    val dragGesture=if(open && accounts.size>1) Modifier.pointerInput(account.id,order,accounts,reduced) {
                        val tracker=VelocityTracker()
                        fun clear() { dragging=false; dragOffset=0f }
                        detectHorizontalDragGestures(
                            onDragStart={ tracker.resetTracking(); dragOwner=account.id; dragOffset=0f; dragging=true },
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
                            change.consume()
                        }
                    } else Modifier
                    // All cards stay full size. Offset follows the finger in the
                    // draw phase; release retargets selection once, never a write.
                    val surface=Modifier.fillMaxWidth().height(height)
                        .offset { androidx.compose.ui.unit.IntOffset(0,(peekPx*slot.value).roundToInt()) }.then(dragGesture)
                        .testTag("face-"+account.id).revealAt(reveal,i,8f,.86f)
                        .graphicsLayer {
                            val amount = (lift.value*(1f-lift.value)).coerceIn(0f,.25f)
                            translationX=horizontal.value
                            val pull=(horizontal.value/112.dp.toPx()).coerceIn(-1f,1f)
                            // A card clears its neighbour as it travels. Uniform scale
                            // keeps the payment artwork and account marks undistorted.
                            val dragDepth=kotlin.math.abs(pull)
                            rotationZ=if(open) -1.8f*amount + 2.1f*pull else 0f
                            translationY=-28.dp.toPx()*amount-6.dp.toPx()*dragDepth
                            scaleX=1f-.065f*amount-.014f*dragDepth
                            scaleY=scaleX
                        }
                    WalletCard(account,book,open,peek,large,hidden,surface,lift,{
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
    modifier:Modifier,lift:State<Float>,select:()->Unit,record:()->Unit) {
    val s=style
    val kind=book.catalog.accounts[account.id]?.kind
    val shape=RoundedCornerShape(22.dp)
    val art=account.artwork()
    val brand=account.institution()
    val amount=s.money(book.balances.getValue(account))
    val state=if(front) s("Di depan","At front") else s("Di belakang","Behind")
    val action=if(front) s("Lihat detail","View details") else s("Bawa ke depan","Bring forward")
    val ink=if (art==WalletArt.Pocket) Color(0xff39172a) else Color.White
    val paint=if(art!=null) Modifier.faceArt(art) else Modifier.engrave(account.finish(),lift)
    val recognized=art!=null || brand in listOf(Institution.Bca,Institution.Mandiri,Institution.Gopay,Institution.Dana,Institution.Jago)
    Box(modifier.shadow(if(front) 3.dp else 1.dp,shape,clip=false).clip(shape)) {
    Box(Modifier.matchParentSize().then(paint))
    Column(Modifier.fillMaxSize()
        .background(if(ink==Color.White) Color.Black.copy(.24f) else Color.Transparent)
        .border(.7.dp,Color.White.copy(.13f),shape)) {
        @Composable fun HeaderLogo() {
            when {
                recognized && brand!=null && !(brand==Institution.Jago && art==null) ->
                    CardBrand(brand,Modifier.size(94.dp,31.dp).componentEntrance(2,true),true)
                account.markKey()==CASH_MARK -> Row(verticalAlignment=Alignment.CenterVertically) {
                    CashGlyph(ink,35.dp)
                    Spacer(Modifier.width(6.dp))
                    Label(s("Tunai","Cash"),16,true,ink)
                }
                else -> AccountMark(account,36.dp)
            }
        }
        @Composable fun Balance() {
            if (hidden) return
            Box(Modifier.componentEntrance(4).walletLabelFace()
                .padding(horizontal=10.dp,vertical=5.dp)) {
                Label(amount,14,true,Color.White,lines=1)
            }
        }
        val top=Modifier.fillMaxWidth().height(peek).testTag("wallet-"+account.id)
            .semantics { stateDescription=state; if(!front || !hidden) onClick(action,null); contentDescription=if(hidden) s("Kartu","Card") else account.name }
            .motionClick(enabled=!front || !hidden,onClick=select).padding(horizontal=15.dp)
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
        if (front && !hidden) {
            Column(Modifier.weight(1f).fillMaxWidth().padding(horizontal=15.dp,vertical=11.dp)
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
                Column(Modifier.fillMaxWidth(if(issued && !large) .82f else 1f).walletLabelFace()) {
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

// Solid text face over artwork; no capture or refraction on monetary content.
private fun Modifier.walletLabelFace(): Modifier = clip(CircleShape)
    .background(Color(0xff18222d).copy(alpha = .92f))

@Composable
internal fun WalletVisibility(hidden:Boolean,onArtwork:Boolean=false,toggle:()->Unit) {
    val s=style
    val label=if(hidden) s("Tampilkan saldo dan tindakan","Show balances and actions")
        else s("Sembunyikan saldo dan tindakan","Hide balances and actions")
    val blink=animateFloatAsState(if(hidden)1f else 0f,
        if(LocalReducedMotion.current) snap() else spring(Motion.TravelDamping,Motion.TravelStiffness),label="Wallet eye")
    LajurIconButton(label, toggle, Modifier.testTag("wallet-visibility"),
        base = if (onArtwork) Color.White.copy(.13f) else if (hidden) s.blue.copy(.17f) else s.card) {
        Canvas(Modifier.size(LajurSpacing.iconFace).padding(10.dp)) {
            val t=blink.value.coerceIn(0f,1f)
            val ink=if(onArtwork) Color.White else androidx.compose.ui.graphics.lerp(s.text,s.blue,t)
            val w=size.width
            val stroke=w*.077f
            val eye=Path().apply {
                moveTo(w*.055f,w*.50f)
                quadraticBezierTo(w*.50f,w*(-.11f+.10f*t),w*.945f,w*.50f)
                quadraticBezierTo(w*.50f,w*(1.11f-.10f*t),w*.055f,w*.50f)
                close()
            }
            drawPath(eye,ink,style=Stroke(stroke,join=StrokeJoin.Round))
            drawCircle(ink,w*.15f*(1f-t))
            if(t>0f) {
                val start=Offset(w*.11f,w*.11f)
                val end=Offset(w*(.11f+.78f*t),w*(.11f+.78f*t))
                drawLine(s.card,start,end,stroke*2.5f,StrokeCap.Round)
                drawLine(ink,start,end,stroke,StrokeCap.Round)
            }
        }
    }
}

@Composable
internal fun ArtSample(art:WalletArt,modifier:Modifier=Modifier) {
    val brand=Institution.entries.find { it.key==art.owner }
    val shape=RoundedCornerShape(12.dp)
    BoxWithConstraints(modifier.fillMaxWidth().aspectRatio(1.586f).clip(shape).faceArt(art)
        .border(1.dp,Color.White.copy(.20f),shape)) {
        if(art.resource!=null) return@BoxWithConstraints
        val w=maxWidth
        Box(Modifier.padding(w*.05f)) {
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
    CatalogRow(heading,subtitle,
        modifier=Modifier.testTag("card-style").semantics { stateDescription=state },glyph=LajurGlyph.Cards,
        open=if (enabled) ({ focus.clearFocus(); expand(!expanded) }) else null)
    if (expanded) {
        val light = rememberUpdatedState(1f)
        val reveal = rememberReveal(Unit,Motion.SeriesDuration)
        val original=preview.copy(cardStyle=null)
        val default = original.finish()
        CatalogRow("$auto · "+(original.artwork()?.title ?: s(default.id,default.en)),selected=preview.cardStyle==null,modifier=Modifier.testTag("finish-auto"),
            open=if(enabled) ({ choose(null); expand(false) }) else null)
        val columns = if (LocalDensity.current.fontScale > 1.35f) 1 else 2
        val variants=WalletArt.entries.filter { it.owner==preview.markKey() }
        if (variants.isNotEmpty()) {
            variants.chunked(columns).forEach { group ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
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
