package lajur.studio

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import kotlinx.coroutines.launch
import lajur.kit.*

enum class Art(val title:String) { Flat("Datar"), Sketch("Doodle"), Toy("2,5D"), Gem("Kristal"), Paint("Lukis"), Mix("Kombinasi"), Graphic("Grafik"), Off("Polos") }
@Immutable data class Balance(val name:String,val amount:String,val credit:String,val debit:String,val paint:Color)

/** Offset is measured in page widths. Decorative elements never take focus or compete for a tap. */
@Composable fun BalanceDeck(items:List<Balance>, pager:PagerState, privateMode:Boolean, depth:Boolean, modifier:Modifier=Modifier) {
    require(items.isNotEmpty() && pager.pageCount==items.size)
    val at=pager.currentPage.coerceIn(items.indices)
    val scope=rememberCoroutineScope()
    val spec=LocalLajur.current
    val parallax=depth && !spec.reduced
    fun go(n:Int) { scope.launch { if(spec.reduced) pager.scrollToPage(n) else pager.animateScrollToPage(n,animationSpec=spec.settle()) } }
    Column(modifier,horizontalAlignment=Alignment.CenterHorizontally) {
        Box(Modifier.fillMaxWidth()) {
            for(i in 2 downTo 1) {
                val shade by animateColorAsStateCompat(items[(at+i)%items.size].paint)
                Box(Modifier.align(Alignment.TopCenter).padding(top=(18-i*9).dp)
                    .fillMaxWidth(1-i*.115f).height(78.dp).background(shade,RoundedCornerShape(t.radius)))
            }
            HorizontalPager(pager,Modifier.fillMaxWidth().padding(top=18.dp).clip(RoundedCornerShape(t.radius)),
                pageSpacing=8.dp,verticalAlignment=Alignment.Top) { page ->
                val card=items[page]
                val delta=if(parallax)pager.getOffsetDistanceInPages(page).coerceIn(-1f,1f) else 0f
                val ink=t.palette==Palette.Ink
                val soft=t.palette==Palette.Soft
                val black=if(ink)Color.White else Color(0xff0c1003)
                val field=if(ink)Color.Black else card.paint
                val border=if(ink) Modifier.border(1.dp,card.paint.copy(.35f),RoundedCornerShape(t.radius)) else Modifier
                Box(Modifier.fillMaxWidth().clip(RoundedCornerShape(t.radius)).background(field).then(border)) {
                    Canvas(Modifier.matchParentSize()) {
                        val w=size.width; val h=size.height
                        if(!soft) {
                            drawRect(Brush.radialGradient(
                                listOf(if(ink)card.paint.copy(.46f) else Color.White.copy(.28f),Color.Transparent),
                                Offset(.96f*w,.04f*h),if(ink)w*.68f else w*.92f))
                        }
                        // The folds follow the swipe. Keep the area behind the digits clear.
                        val paint=if(ink)card.paint else black
                        val ribbon=Brush.horizontalGradient(listOf(paint.copy(0f),paint.copy(if(ink).9f else .27f)),w*.56f,w*.94f)
                        val path=Path()
                        for(j in 0..45) {
                            val k=j/45f
                            path.reset()
                            path.moveTo(w*(.39f+.48f*k),-h*.14f)
                            path.cubicTo(w*(1.29f+.14f*delta),h*(.19f+.47f*k),w*(.47f+.12f*delta),h*(.53f+.2f*k),w*1.12f,h*(.61f+.57f*k))
                            drawPath(path,ribbon,style=Stroke(.88.dp.toPx()))
                        }
                    }
                    Column(Modifier.fillMaxWidth().padding(horizontal=21.dp,vertical=19.dp)) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).graphicsLayer { translationX=-19.dp.toPx()*delta },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)) {
                                StudioIcon(if(page==0)Symbol.Wallet else Symbol.Brand,black,20)
                                StudioText(card.name,TypeRole.Body,color=black)
                            }
                            Box(Modifier.size(48.dp).clip(CircleShape).background(black)
                                .semantics {contentDescription="Kartu berikutnya"}.lajurClick{go((page+1)%items.size)},
                                contentAlignment=Alignment.Center) { StudioIcon(Symbol.Next,if(ink)Color.Black else card.paint,18) }
                        }
                        StudioText(if(privateMode)"••••••" else card.amount,TypeRole.Amount,color=black)
                        Spacer(Modifier.height(21.dp))
                        val small=LocalDensity.current.fontScale>1.26f
                        @Composable fun Flow(incoming:Boolean,value:String) {
                            Column(verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.graphicsLayer { translationX=-8.dp.toPx()*delta },verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                    StudioIcon(if(incoming)Symbol.Down else Symbol.Up,black,14)
                                    StudioText(if(incoming)"Masuk" else "Keluar",TypeRole.Note,color=black)
                                }
                                StudioText(if(privateMode)"••••••" else value,TypeRole.Value,color=black)
                            }
                        }
                        if(small) Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
                            Flow(true,card.credit); Flow(false,card.debit)
                        } else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                            Box(Modifier.weight(1f)) { Flow(true,card.credit) }
                            Box(Modifier.weight(1f)) { Flow(false,card.debit) }
                        }
                    }
                }
            }
        }
        Row(Modifier.height(33.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            items.indices.forEach { i ->
                val f=(1f-abs(pager.getOffsetDistanceInPages(i))).coerceIn(0f,1f)
                Box(Modifier.size((6+14*f).dp,6.dp).background(lerp(t.raised,t.ink,f),CircleShape))
            }
        }
    }
}
@Composable private fun animateColorAsStateCompat(to:Color)=
    androidx.compose.animation.animateColorAsState(to,LocalLajur.current.timed(Tempo.Select),label="Stack")

@Composable fun CharacterArt(art:Art, toy:Painter, sketch:Painter, travelArt:Painter, shift:Float, modifier:Modifier=Modifier, progress:Float?=null) {
    MovingArt(art,toy,sketch,travelArt,{shift},modifier,progress)
}

@Composable internal fun MovingArt(art:Art, toy:Painter, sketch:Painter, travelArt:Painter, shift:()->Float, modifier:Modifier, progress:Float?) {
    if(art==Art.Off)return
    val reduced=LocalLajur.current.reduced
    fun travel()=if(reduced)0f else shift().coerceIn(-1f,1f)
    if(art==Art.Gem) { Crystal(travel(),modifier);return }
    if(art==Art.Graphic) {
        Orbit(progress,travel(),modifier)
        return
    }
    Box(modifier) {
        if(art==Art.Mix || art==Art.Flat) Canvas(Modifier.matchParentSize().graphicsLayer { translationX=-size.width*.09f*travel() }) {
            val u=size.width/150f
            scale(u,u,Offset.Zero){
                fun star(x:Float,y:Float,r:Float,tone:Color){
                    val path=Path().apply {
                        moveTo(x,y-r);quadraticTo(x,y,x+r,y);quadraticTo(x,y,x,y+r)
                        quadraticTo(x,y,x-r,y);quadraticTo(x,y,x,y-r)
                    }
                    drawPath(path,tone)
                }
                val lime=Color(0xffdbff82)
                val violet=Color(0xffbdb0ff)
                if(art==Art.Mix){
                    drawCircle(Color(0xff473c76),59f,Offset(76f,81f))
                    for(i in 0..5)drawCircle(violet.copy(alpha=.42f),45f+i*3f,Offset(76f,81f),style=Stroke(.65f))
                }
                star(12f,35f,10f,violet);star(116f,25f,10f,lime);star(135f,103f,7f,violet)
                drawArc(lime,175f,31f,false,Offset(2f,40f),Size(49f,52f),style=Stroke(3f,cap=StrokeCap.Round))
                if(art==Art.Flat){
                    drawCircle(violet,42f,Offset(85f,78f))
                    drawCircle(lime,42f,Offset(74f,73f))
                    drawCircle(Color(0xff181820),36f,Offset(74f,73f),style=Stroke(1.7f))
                    rotate(24f,Offset(74f,73f)) {
                        for(i in 0..2) drawRoundRect(Color(0xff181820),Offset(60f+i*11,if(i==2)68f else 55f),Size(7f,if(i==2)20f else 33f),CornerRadius(4f))
                    }
                }
            }
        }
        if(art!=Art.Flat)Image(when(art){Art.Sketch->sketch;Art.Toy->toy;else->travelArt},null,
            Modifier.align(Alignment.Center).fillMaxSize(when(art){
                Art.Mix -> .93f
                Art.Toy,Art.Sketch -> .90f
                else -> 1f
            }).graphicsLayer{
                val offset=travel()
                translationX=size.width*.13f*offset
                translationY=size.height*.035f*abs(offset)
            })
    }
}

/** The panel clips its decoration only. Its foreground sibling can extend above the top edge. */
@Composable fun GoalCard(title:String,detail:String,progress:Float?,onOpen:()->Unit,
    modifier:Modifier=Modifier,artwork:(@Composable (Modifier)->Unit)?=null) {
    val cardRadius=t.radius
    val radius=RoundedCornerShape(cardRadius)
    val p=progress?.coerceIn(0f,1f)
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val wide=LocalDensity.current.fontScale<1.4f
        val artSize=if(artwork==null)0.dp else minOf(150.dp,maxWidth*(if(wide).42f else .29f))
        val violet=t.lavender
        Column(Modifier.fillMaxWidth().pane(t,radius,strong=true).lajurClick(onClick=onOpen)
            .padding(start=20.dp,end=if(artwork!=null)artSize+6.dp else 20.dp,top=19.dp,bottom=20.dp),
            verticalArrangement=Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                StudioText(title,TypeRole.Heading,Modifier.weight(1f,fill=false))
                StudioIcon(Symbol.Up,t.dim,16)
            }
            StudioText(detail,TypeRole.Note,color=t.dim)
            if(p!=null) Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                Box(Modifier.weight(1f).height(7.dp).background(t.raised,CircleShape)) {
                    Box(Modifier.fillMaxWidth(p).fillMaxHeight().background(violet,CircleShape))
                }
                StudioText("${(p*100).roundToInt()}%",TypeRole.Note,color=violet)
            }
        }
        if(artwork!=null) Box(Modifier.matchParentSize().drawWithContent { val path=Path().apply { addRoundRect(RoundRect(Rect(0f,-size.width,size.width,size.height),bottomRight=CornerRadius(cardRadius.toPx()))) }; clipPath(path) { this@drawWithContent.drawContent() } }) {
            artwork(Modifier.align(Alignment.BottomEnd).offset(x=(-3).dp,y=4.dp)
                .wrapContentSize(Alignment.BottomEnd,unbounded=true).size(artSize))
        }
    }
}
