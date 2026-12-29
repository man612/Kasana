package id.lajur.lab

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.SecureFlagPolicy
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.*

internal val LocalInspectCard = staticCompositionLocalOf<(Account)->Unit> { {} }

// The enlarged face has its own gesture space. Rotation, flipping and
// browsing are temporary and never change the deck or a posting source.
@Composable
internal fun CardInspector(book: Ledger, accounts: List<Account>, initial: Account,
    dismiss: () -> Unit, details: (Account) -> Unit) {
    val s=style
    var index by remember(initial,accounts) { mutableIntStateOf(accounts.indexOf(initial).coerceAtLeast(0)) }
    val account=accounts[index]
    Dialog(onDismissRequest=dismiss, properties=DialogProperties(usePlatformDefaultWidth=false,
        securePolicy=SecureFlagPolicy.SecureOn)) {
        val show=rememberReveal(Unit,Motion.WalletDuration)
        CompositionLocalProvider(LocalReveal provides show) {
            Box(Modifier.fillMaxSize().background(popupShade.copy(popupDim(alert = true, inspector = true))),contentAlignment=Alignment.Center) {
                Column(Modifier.widthIn(max=454.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                    .padding(LajurSpacing.space(22)),horizontalAlignment=Alignment.CenterHorizontally,
                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.inset)) {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Label(s("Kartu rekening","Account card"),20,true,modifier=Modifier.weight(1f))
                        // Secure dialog lives in a different window. Match the sheet close
                        // geometry locally without a cross-window backdrop.
                        LajurIconButton(s("Tutup","Close"), dismiss, Modifier.testTag("inspect-close"),
                            toolbar = true, base = s.field, faceSize = LajurSpacing.iconFace) {
                            LajurIcon(LajurGlyph.Clear,s.text,Modifier.size(20.dp))
                        }
                    }
                    key(account.id) {
                        val appear=rememberReveal(account.id,Motion.ChoiceDuration)
                        val balance=book.balances.getValue(account)
                        val kind=s.accountKind(book.catalog.accounts[account.id]?.kind)
                        TurnableCard(account,kind,balance,Modifier.fillMaxWidth().revealAt(appear,0,20f))
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            if(accounts.size>1) PeriodStep(false,s("Kartu sebelumnya","Previous card"),Modifier.testTag("inspect-prev")) {
                                index=(index+accounts.lastIndex)%accounts.size
                            }
                            Column(Modifier.weight(1f).padding(horizontal=LajurSpacing.control),horizontalAlignment=Alignment.CenterHorizontally) {
                                Label(account.name,17,true)
                                FittedRollingMoney(balance,26,align=androidx.compose.ui.text.style.TextAlign.Center)
                                Label("${index+1} / ${accounts.size}",13,color=s.muted)
                            }
                            if(accounts.size>1) PeriodStep(true,s("Kartu berikutnya","Next card"),Modifier.testTag("inspect-next")) {
                                index=(index+1)%accounts.size
                            }
                        }
                        Action(s("Detail rekening","Account details"),Modifier.fillMaxWidth().testTag("inspect-details"),
                            primary=true) { details(account) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TurnableCard(account:Account, kind:String, balance:Long, modifier:Modifier) {
    val s=style
    val reduced=LocalReducedMotion.current
    val scope=rememberCoroutineScope()
    val cash=account.markKey()==CASH_MARK
    var opened by remember { mutableStateOf(false) }
    val spread=androidx.compose.animation.core.animateFloatAsState(if(opened)1f else 0f,
        if(reduced)androidx.compose.animation.core.snap() else Motion.deckToggleSpring(),label="Cash fan")
    var yaw by remember { mutableFloatStateOf(0f) }
    var pitch by remember { mutableFloatStateOf(0f) }
    var job by remember { mutableStateOf<Job?>(null) }
    val back by remember { derivedStateOf { cos(yaw * PI / 180.0)<0 } }
    fun settle(degrees:Float) {
        job?.cancel()
        if(reduced) { yaw=degrees; pitch=0f; return }
        val start=yaw
        val tilt=pitch
        job=scope.launch {
            animate(0f,1f,animationSpec=spring(Motion.TravelDamping,Motion.TravelStiffness)) { t,_ ->
                yaw=start+(degrees-start)*t
                pitch=tilt*(1f-t)
            }
            yaw=degrees%360f
            pitch=0f
        }
    }
    fun flip() = settle((round(yaw/180f)+1f)*180f)
    val gesture=if(reduced) Modifier else Modifier.pointerInput(account) {
        var start=0f
        detectDragGestures(onDragStart={ job?.cancel(); start=round(yaw/180f)*180f },
            onDragCancel={ settle(start) },
            onDragEnd={
                val turn=yaw-start
                settle(if (abs(turn)<48f) start else start+sign(turn)*180f)
            }) { change,delta ->
                change.consume()
                yaw=(yaw+delta.x/size.width*195f).coerceIn(start-185f,start+185f)
                pitch=(pitch-delta.y/size.height*52f).coerceIn(-32f,32f)
            }
    }
    val shape=RoundedCornerShape(16.dp)
    val hint=s("Balik kartu","Flip card")
    Box(modifier.aspectRatio(1.586f)) {
    if(cash && !back) {
        for(side in listOf(-1,1)) {
            FolioCard(account,Modifier.matchParentSize().graphicsLayer {
                val force=spread.value+if(reduced)0f else abs(pitch)/52f
                val edge=abs(cos(yaw*PI/180.0)).toFloat()
                alpha=edge
                transformOrigin=TransformOrigin(.5f,.8f)
                scaleX=(.94f-.18f*force)*edge
                scaleY=.94f-.18f*force
                rotationZ=side*(2f+12f*force)
                translationX=side*size.width*.083f*force
                translationY=-size.height*(.05f+.12f*force)
            })
        }
    }
    Box(Modifier.matchParentSize().testTag("inspect-card").then(gesture)
        .semantics {
            stateDescription=if(back)s("Sisi belakang","Back") else s("Sisi depan","Front")
            onClick(hint,null)
        }.motionClick { flip() }.graphicsLayer {
            if(cash) {
                scaleX=1f-.24f*spread.value
                scaleY=scaleX
                translationY=size.height*.12f*spread.value
            }
        }.cardVolume({ yaw },{ pitch },s.muted,s.text,s.canvas)
        .clip(shape)) {
        if (!back) FolioCard(account,Modifier.fillMaxSize()) {
            (sin(yaw*PI/180.0).toFloat()+pitch/46f).coerceIn(-1f,1f)
        }
        else Column(Modifier.fillMaxSize().graphicsLayer { rotationY=180f }
            .background(s.card).background(Brush.linearGradient(listOf(pigment(account.color).copy(.26f),s.card)))
            .padding(vertical=LajurSpacing.content),verticalArrangement=Arrangement.SpaceEvenly) {
            Spacer(Modifier.fillMaxWidth().height(28.dp).background(s.canvas))
            Row(Modifier.padding(horizontal=LajurSpacing.space(20)),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                AccountMark(account,32.dp,captioned=true)
                Column(Modifier.weight(1f)) {
                    Label(kind,13,true,lines=1)
                    FittedRollingMoney(balance,23)
                }
            }
        }
        if(!LocalFlatControls.current) Spacer(Modifier.matchParentSize().drawWithCache {
            val shine=Brush.linearGradient(listOf(Color.Transparent,s.switchThumb.copy(.30f),Color.Transparent),
                Offset.Zero,Offset(size.width*.36f,-size.height*.13f))
            onDrawBehind {
                val turn=sin(yaw*PI/180).toFloat()
                translate(size.width*(.26f+turn*.72f+pitch*.004f)) {
                    drawRect(shine,topLeft=Offset(-size.width,-size.height),
                        size=androidx.compose.ui.geometry.Size(size.width*3,size.height*3),
                        alpha=.23f+.77f*abs(turn))
                }
            }
        })
    }
    }
    if(cash) BareAction(if(opened)s("Rapatkan uang","Close notes") else s("Kembangkan uang","Fan out notes"),
        Modifier.testTag("cash-fan").semantics { selected=opened }) { opened=!opened }
    Label(if(reduced)s("Ketuk untuk membalik","Tap to flip") else
        s("Geser untuk memutar · Ketuk untuk membalik","Drag to tilt · Tap to flip"),13,color=s.muted)
}

// Project a rounded slab with two independent planes and a continuous side
// wall. Use the live Compose content as the visible face, never a screenshot.
// All the scratch storage belongs to this draw cache, including the homography.
private fun Modifier.cardVolume(yaw:()->Float,pitch:()->Float,edge:Color,highlight:Color,shadow:Color)=drawWithCache {
    val w=size.width
    val h=size.height
    val cx=w/2f
    val cy=h/2f
    val f=1150.dp.toPx()
    val half=1.65.dp.toPx()
    val radius=minOf(16.dp.toPx(),cx,cy)
    val src=floatArrayOf(0f,0f,w,0f,w,h,0f,h)
    val quad=FloatArray(8)
    val matrix=android.graphics.Matrix()
    val contour=List(36) { index ->
        val corner=index/9
        val a=Math.toRadians((corner*90+index%9*11.25))
        val x=if(corner==0 || corner==3)w-radius else radius
        val y=if(corner<2) h-radius else radius
        Offset(x+radius*cos(a).toFloat(),y+radius*sin(a).toFloat())
    }
    val wall=Path()
    val stroke=androidx.compose.ui.graphics.drawscope.Stroke(.6.dp.toPx())
    val shade=Brush.verticalGradient(listOf(highlight.copy(.85f),edge,edge.copy(.92f)))
    onDrawWithContent {
        val a=Math.toRadians(yaw().toDouble())
        val b=Math.toRadians(pitch().toDouble())
        val ca=cos(a).toFloat()
        val sa=sin(a).toFloat()
        val cb=cos(b).toFloat()
        val sb=sin(b).toFloat()
        // Dolly back just enough to keep the nearest corner clear of
        // the title, instructions and balance, including diagonal drags.
        val maxDepth=abs(sa)*cx*cb+abs(sb)*cy+half
        val maxHeight=cy*cb+abs(sa*sb)*cx+abs(sb)*half
        val fit=minOf(1f,(cy+4.dp.toPx())/maxHeight.coerceAtLeast(1f))
        val lens=fit*(f-maxDepth)
        fun project(point:Offset,z:Float):Offset {
            val x=point.x-cx
            val y=point.y-cy
            val depth=z*ca-x*sa
            val k=lens/(f-depth*cb-y*sb)
            return Offset(cx+(ca*x+sa*z)*k,cy+(cb*y-sb*depth)*k)
        }
        val visible=if(ca>=0f)half else -half
        fun outline(z:Float) {
            wall.rewind()
            contour.forEachIndexed { i,p ->
                val q=project(p,z)
                if(i==0)wall.moveTo(q.x,q.y) else wall.lineTo(q.x,q.y)
            }
            wall.close()
        }
        outline(-visible)
        translate(0f,8.dp.toPx()) { drawPath(wall,shadow.copy(.32f)) }
        drawPath(wall,edge)
        wall.rewind()
        for(i in contour.indices) {
            val p=contour[i]
            val q=contour[(i+1)%contour.size]
            val a1=project(p,-half)
            val a2=project(q,-half)
            val b1=project(p,half)
            val b2=project(q,half)
            // Keep outward-facing side quads, including the edge-on pose.
            if ((a2.x-a1.x)*(b1.y-a1.y)-(a2.y-a1.y)*(b1.x-a1.x) <= 0f) continue
            wall.moveTo(a1.x,a1.y)
            wall.lineTo(a2.x,a2.y)
            wall.lineTo(b2.x,b2.y)
            wall.lineTo(b1.x,b1.y)
            wall.close()
        }
        drawPath(wall,shade)
        if(abs(ca)*cb>half/f) {
            for(i in 0 until 8 step 2) {
                val q=project(Offset(src[i],src[i+1]),visible)
                quad[i]=q.x
                quad[i+1]=q.y
            }
            if(matrix.setPolyToPoly(src,0,quad,0,4)) {
                val native=drawContext.canvas.nativeCanvas
                val checkpoint=native.save()
                try {
                    native.concat(matrix)
                    drawContent()
                } finally { native.restoreToCount(checkpoint) }
            }
            outline(visible)
            drawPath(wall,highlight.copy(.35f),style=stroke)
        }
    }
}
