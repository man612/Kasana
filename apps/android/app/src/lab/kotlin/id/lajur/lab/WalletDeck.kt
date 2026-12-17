package id.lajur.lab

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.*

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

internal fun validCardStyle(value: String?) = value == null || Finish.entries.any { it.key == value }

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
        if (LocalReducedMotion.current) snap() else spring(.76f,430f), label="Wallet switch")
    val label = if (cards) s("Tampilkan daftar","Show list") else s("Tampilkan dompet kartu","Show card wallet")
    Box(Modifier.size(48.dp).testTag("wallet-toggle").clip(CircleShape).background(s.field)
        .semantics { contentDescription=label }.motionClick(onClick=change), contentAlignment=Alignment.Center) {
        LajurIcon(if (cards) LajurGlyph.List else LajurGlyph.Cards, s.text, Modifier.size(21.dp).graphicsLayer {
            rotationZ = (turn.value - if (cards) 1f else 0f)*36f
        })
    }
}

@Composable
internal fun WalletDeck(book: Ledger, order: AccountSort, model: LabModel) {
    val accounts = remember(book,order) { book.sortedAccounts(order) }
    var focus by rememberSaveable { mutableStateOf(accounts.lastOrNull()?.id) }
    val current = accounts.find { it.id == focus } ?: accounts.lastOrNull()
    val reveal = rememberReveal(order, 440)
    if (accounts.isEmpty()) Label(style("Belum ada rekening","No accounts yet"))
    Column(Modifier.fillMaxWidth().testTag("wallet-deck"), verticalArrangement=Arrangement.spacedBy((-18).dp)) {
        accounts.forEachIndexed { i, account ->
            key(account.id) {
                val open = account == current
                val final = i == accounts.lastIndex
                WalletCard(account, book, open, final, Modifier.revealAt(reveal, i, 11f, .78f), {
                    if (open) model.update { copy(panel=Panel.AccountDetail,selectedAccountId=account.id,groupReturnId=null) }
                    else focus = account.id
                }) {
                    model.update {
                        if (panel != null || ledger !== book || draft != null || saving || identityLab != null) this
                        else copy(panel=Panel.AccountDetail,selectedAccountId=account.id,groupReturnId=null)
                            .contextEntry(book,Panel.AccountDetail)
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletCard(account: Account, book: Ledger, open: Boolean, final: Boolean, modifier: Modifier,
    select: () -> Unit, record: () -> Unit) {
    val s = style
    val kind = book.catalog.accounts[account.id]?.kind
    val reduced = LocalReducedMotion.current
    val lift = animateFloatAsState(if (open) 1f else 0f,
        if (reduced) snap() else spring(.81f,365f),label="Card light")
    val shape = RoundedCornerShape(21.dp)
    val state = if (open) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
    val action = if (open) s("Lihat detail","View details") else s("Buka kartu","Expand card")
    val finish = account.finish()
    val amount = s.money(book.balances.getValue(account))
    BoxWithConstraints(modifier.fillMaxWidth().clip(shape).engrave(finish,lift)
        .border(1.dp,Color.White.copy(.19f),shape)) {
        val bodyHeight = (maxWidth / 1.586f - 62.dp).coerceIn(122.dp, 208.dp)
        Column {
            Row(Modifier.fillMaxWidth().heightIn(min=62.dp).testTag("wallet-"+account.id)
                .semantics { stateDescription=state; onClick(action, null) }.motionClick(onClick=select)
                .padding(horizontal=15.dp,vertical=9.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Box(Modifier.graphicsLayer {
                    rotationZ = -12f*lift.value*(1f-lift.value)
                    scaleX = 1f + lift.value*.06f
                    scaleY = scaleX
                }) { AccountMark(account,36.dp) }
                ValuePair(amount, Modifier.weight(1f), Color.White, 14) {
                    Label(account.name,14,true,Color.White,lines=2)
                }
            }
            androidx.compose.animation.AnimatedVisibility(open,
                enter=if (reduced) EnterTransition.None else expandVertically(spring(.88f,355f),Alignment.Top) + fadeIn(tween(180)),
                exit=if (reduced) ExitTransition.None else shrinkVertically(spring(.88f,355f),Alignment.Top) + fadeOut(tween(115))) {
                Column(Modifier.fillMaxWidth().heightIn(min=bodyHeight).padding(horizontal=15.dp,vertical=9.dp),
                    verticalArrangement=Arrangement.SpaceBetween) {
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        when (kind) {
                            "credit-card", "current-account", "saving", "overdraft" -> CardChip()
                            "cash" -> CashGlyph(Color.White,44.dp)
                            else -> LajurIcon(LajurGlyph.Wallet, Color.White, Modifier.size(32.dp))
                        }
                        Label(account.withProvider(s.accountKind(kind)),12,true,Color.White)
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                        listOf(s("Detail","Details") to select,s("Catat","Record") to record).forEachIndexed { i, (label, onTap) ->
                            Box(Modifier.weight(1f).heightIn(min=48.dp).testTag((if (i==0) "wallet-detail-" else "wallet-record-")+account.id)
                                .clip(CircleShape).background(Color.Black.copy(.48f)).border(1.dp,Color.White.copy(.18f),CircleShape)
                                .motionClick(enabled=open,onClick=onTap).padding(6.dp),contentAlignment=Alignment.Center) {
                                Label(label,13,true,Color.White)
                            }
                        }
                    }
                }
            }
            if (!final) Spacer(Modifier.height(18.dp))
        }
    }
}

@Composable
private fun CardChip() {
    Canvas(Modifier.size(39.dp,30.dp).clip(RoundedCornerShape(6.dp))) {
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
    val auto = s("Otomatis","Automatic")
    val state = if (expanded) s("Terbuka","Expanded") else s("Tertutup","Collapsed")
    val heading = if (expanded) s("Pilih desain kartu","Choose card design") else s("Desain kartu","Card design")
    val subtitle = if (expanded) preview.name.ifBlank { s("Akun baru","New account") }
        else (if (preview.cardStyle == null) "$auto · " else "") + s(finish.id,finish.en)
    CatalogRow(heading,subtitle,
        modifier=Modifier.testTag("card-style").semantics { stateDescription=state },glyph=LajurGlyph.Cards,
        open=if (enabled) ({ focus.clearFocus(); expand(!expanded) }) else null)
    if (expanded) {
        val light = rememberUpdatedState(1f)
        val reveal = rememberReveal(Unit,370)
        val default = preview.copy(cardStyle=null).finish()
        CatalogRow("$auto · "+s(default.id,default.en),selected=preview.cardStyle==null,modifier=Modifier.testTag("finish-auto"),
            open=if(enabled) ({ choose(null); expand(false) }) else null)
        val columns = if (LocalDensity.current.fontScale > 1.35f) 1 else 2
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
