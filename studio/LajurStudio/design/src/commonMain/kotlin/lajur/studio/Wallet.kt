package lajur.studio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.unit.*
import kotlin.math.*
import lajur.kit.*

enum class ArrangementStyle(val title:String) { Fan("Kipas"), Stack("Susun") }
enum class Figures(val title:String) { Display("Ekspresif"), Regular("Klasik") }
data class BankCard(val title:String, val face:Painter)

/** Two tangent shoulders surrounding a circular cutout. All measurements in dp. */
internal class Recess(private val centered:Boolean, private val radius:Dp) : Shape {
    override fun createOutline(size:Size,layoutDirection:LayoutDirection,density:Density):Outline {
        val u=density.density
        val w=size.width/u
        val h=size.height/u
        val r=min(radius.value,h/2)
        val p=Path().apply {
            moveTo(0f,r)
            quadraticTo(0f,0f,r,0f)
            if(centered) {
                val m=w/2
                val shoulder=19f
                val cut=35f
                val run=sqrt((shoulder+cut).pow(2)-shoulder.pow(2))
                val angle=atan2(shoulder,run)*180f/PI.toFloat()
                lineTo(m-run,0f)
                arcTo(Rect(Offset(m-run,shoulder),shoulder),-90f,90f-angle,false)
                arcTo(Rect(Offset(m,0f),cut),180f-angle,2*angle-180f,false)
                arcTo(Rect(Offset(m+run,shoulder),shoulder),angle-180f,90f-angle,false)
                lineTo(w-r,0f)
                quadraticTo(w,0f,w,r)
            } else {
                lineTo(w-87f,0f)
                cubicTo(w-69f,0f,w-64f,10f,w-64f,27f)
                cubicTo(w-64f,48f,w-49f,64f,w-27f,64f)
                cubicTo(w-10f,64f,w,69f,w,87f)
            }
            lineTo(w,h-r)
            quadraticTo(w,h,w-r,h)
            lineTo(r,h)
            quadraticTo(0f,h,0f,h-r)
            close()
        }
        p.transform(Matrix().apply { scale(u,u) })
        return Outline.Generic(p)
    }
}

/** Keep the currency and full grouped amount in one accessibility node. */
@Composable fun DisplayBalance(value:String, ink:Color, accent:Color, modifier:Modifier=Modifier) {
    val money=value.contains("Rp")
    val number=if(money)value.substringAfter("Rp") else value
    val prefix=if(value.startsWith("−"))"−Rp" else "Rp"
    val family=t.family
    val measure=rememberTextMeasurer()
    BoxWithConstraints(modifier.fillMaxWidth().clearAndSetSemantics{contentDescription=value}) {
        val px=constraints.maxWidth
        val density=LocalDensity.current
        val basic=TextStyle(fontFamily=family,fontSize=46.sp,letterSpacing=(-2.5).sp,
            fontWeight=FontWeight.Bold,color=ink,fontFeatureSettings="tnum")
        val label=buildAnnotatedString {
            number.forEach { if(it=='.')withStyle(SpanStyle(color=accent)){append(it)} else append(it) }
        }
        val badge=basic.copy(fontSize=19.sp,letterSpacing=(-.8).sp,color=accent)
        val width=measure.measure(label,basic,softWrap=false).size.width
        val currency=if(money)measure.measure(prefix,badge,softWrap=false).size.width+with(density){6.dp.roundToPx()} else 0
        val k=((px-currency-2).toFloat()/width.coerceAtLeast(1)).coerceIn(.35f,1f)
        Row(Modifier.heightIn(min=56.dp),verticalAlignment=Alignment.CenterVertically) {
            if(money) BasicText(prefix,Modifier.padding(end=6.dp,bottom=(17*k).dp),style=badge)
            BasicText(label,style=basic.copy(fontSize=(46*k).sp,letterSpacing=(-2.5f*k).sp))
        }
    }
}

// Low-pass the artwork once per selected card. Five 2x reductions avoid a live
// full-size blur pass and keep numbers out of the reflection during a swipe.
@Composable private fun rememberFrost(face:Painter):Painter = remember(face) {
    val scope=CanvasDrawScope()
    var source=face
    for(i in 0..5) {
        val w=384 shr i
        val h=256 shr i
        val bitmap=ImageBitmap(w,h)
        scope.draw(Density(1f),LayoutDirection.Ltr,Canvas(bitmap),Size(w.toFloat(),h.toFloat())) {
            with(source) { draw(size) }
        }
        source=BitmapPainter(bitmap,filterQuality=FilterQuality.Low)
    }
    source
}

@Composable private fun CardPair(cards:List<BankCard>,style:ArrangementStyle,pager:PagerState,
    privateMode:Boolean,depth:Boolean,onPick:(Int)->Unit,frosted:Boolean=false) {
    val fan=style==ArrangementStyle.Fan
    val visible=if(fan)102.dp else 107.dp
    val layer=if(frosted) Modifier.height(100.dp).clipToBounds() else Modifier.height(visible).clipToBounds()
        .scrollable(pager,Orientation.Horizontal,reverseDirection=true,flingBehavior=PagerDefaults.flingBehavior(pager))
        .drawWithCache {
            val cut=Path().apply { addOval(Rect(Offset(size.width-29.dp.toPx(),size.height+29.dp.toPx()),35.dp.toPx())) }
            onDrawWithContent { clipPath(cut,ClipOp.Difference) { this@onDrawWithContent.drawContent() } }
        }
    BoxWithConstraints(Modifier.fillMaxWidth().then(layer)) {
        val span=maxWidth
        for(i in cards.indices) {
            val first=i==0
            val cardWidth=span*(if(fan) .63f else if(first) .76f else .86f)
            val x=if(fan)span*(if(first).047f else .323f) else (span-cardWidth)/2
            val tilt=if(fan)(if(first)-8f else 8f) else 0f
            val top=if(fan)(if(first)22 else 29) else if(first)4 else 43
            val y=top.dp - (if(frosted) visible else 0.dp)
            val shape=RoundedCornerShape(cardWidth*.045f)
            Box(Modifier.offset(x,y).wrapContentSize(Alignment.TopStart,unbounded=true)
                .size(cardWidth,cardWidth/1.586f)
                .graphicsLayer {
                    val offset=if(depth)pager.currentPage+pager.currentPageOffsetFraction else pager.settledPage.toFloat()
                    val lift=(1-abs(offset-1f)).coerceIn(0f,1f)
                    val edge=(offset-1f).coerceIn(0f,1f)
                    val active=if(first)lift else edge
                    val passive=if(first)edge else lift
                    translationY=(visible+2.dp-top.dp).toPx()*passive + (7.dp-top.dp).toPx()*active
                    rotationZ=tilt*(1-active)
                    transformOrigin=TransformOrigin(.5f,0f)
                    scaleX=1+active*(if(fan).27f else 0f)
                    scaleY=scaleX
                    translationX=if(fan)active*size.width*(if(first).218f else -.218f) else 0f
                }
                .then(if(frosted)Modifier else Modifier.shadow(8.dp,shape).clip(shape).background(Color(0xff18191c))
                    .border(.8.dp,Color.White.copy(.30f),shape))
                .then(if(frosted) Modifier else Modifier.semantics { contentDescription=if(privateMode)"Kartu tersembunyi" else cards[i].title }
                .lajurClick { onPick(i) })) {
                if(!privateMode) {
                    if(frosted) Image(rememberFrost(cards[i].face),null,Modifier.fillMaxSize(),contentScale=androidx.compose.ui.layout.ContentScale.FillBounds,alpha=.78f)
                    else Image(cards[i].face,null,Modifier.fillMaxSize())
                    if(!frosted && t.glass) Box(Modifier.matchParentSize().background(
                        Brush.verticalGradient(0f to Color.White.copy(.06f),.28f to Color.Transparent,
                            .63f to Color.Black.copy(.35f),1f to Color.Black.copy(.7f))))
                }
                else Box(Modifier.fillMaxWidth().padding(top=22.dp).height(25.dp).background(Color.Black))
            }
        }
        if(!frosted && !t.glass) Box(Modifier.fillMaxWidth().height(21.dp).align(Alignment.BottomCenter)
            .background(Brush.verticalGradient(listOf(Color.Transparent,Color.Black.copy(.78f)))))
    }
}

@Composable fun WalletDeck(items:List<Balance>,cards:List<BankCard>,pager:PagerState,
    privateMode:Boolean,depth:Boolean,style:ArrangementStyle,figures:Figures,onPick:(Int)->Unit,
    modifier:Modifier=Modifier,showCards:Boolean=true) {
    require(cards.size==2 && items.size==3 && pager.pageCount==items.size)
    val theme=t
    val dark=theme.palette==Palette.Ink || theme.glass
    val ink=if(dark)Color.White else Color(0xff101209)
    val accent=if(dark)theme.accent else Color(0xff283702)
    val motion=depth && !LocalLajur.current.reduced
    val shape=remember(theme.radius){ Recess(false,theme.radius) }
    fun position()=pager.currentPage+pager.currentPageOffsetFraction
    fun tone(pos:Float)=lerp(lerp(items[0].paint,items[1].paint,pos.coerceIn(0f,1f)),items[2].paint,(pos-1).coerceIn(0f,1f))
    Column(modifier) {
        if(showCards) CardPair(cards,style,pager,privateMode,motion,onPick)
        Box(Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().sleeve(theme,shape,dark,if(dark)theme.accent else tone(position()))) {
                if(theme.glass && showCards && !privateMode && theme.blurAvailable) {
                    CardPair(cards,style,pager,false,motion,onPick,frosted=true)
                }
                Canvas(Modifier.matchParentSize().graphicsLayer()) {
                    val pos=position()
                    val shift=if(motion)sin(pos*PI.toFloat()) else 0f
                    val tint=tone(pos)
                    val w=size.width
                    val h=size.height
                    val hue=if(dark)tint else Color.Black
                    if(theme.glass)reflection(theme,shift) else if(dark) {
                        drawRect(Brush.linearGradient(listOf(Color(0xff1c1c1e),Color(0xff09090a),Color.Black)))
                        drawRect(Brush.radialGradient(listOf(tint.copy(.25f),Color.Transparent),Offset(w*.97f,h*.82f),w*.47f))
                    }
                    val line=Brush.horizontalGradient(listOf(hue.copy(0f),hue.copy(if(theme.glass).20f else if(dark).75f else .32f)),w*.60f,w)
                    val path=Path()
                    for(i in 0..27){
                        val k=i/27f
                        path.reset()
                        path.moveTo(w*(.60f+.5f*k),-h*.2f)
                        path.cubicTo(w*(1.36f+.09f*shift),h*(.35f+.5f*k),w*(.47f+.13f*shift),h*(.45f+.28f*k),w*1.10f,h*(.77f+.60f*k))
                        drawPath(path,line,style=Stroke(.75.dp.toPx()))
                    }
                }
                HorizontalPager(pager,Modifier.fillMaxWidth(),verticalAlignment=Alignment.Top) { page->
                    val b=items[page]
                    fun delta()=if(motion)pager.getOffsetDistanceInPages(page) else 0f
                    Column(Modifier.fillMaxWidth().padding(start=20.dp,end=17.dp,top=16.dp,bottom=18.dp)){
                        Row(Modifier.padding(end=64.dp).graphicsLayer{translationX=-16.dp.toPx()*delta()},
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
                            StudioIcon(Symbol.Wallet,ink,17)
                            StudioText(b.name,TypeRole.Note,color=ink)
                        }
                        Spacer(Modifier.height(4.dp))
                        val value=if(privateMode)"••••••" else b.amount
                        Box(Modifier.fillMaxWidth().heightIn(min=56.dp).padding(end=53.dp),contentAlignment=Alignment.CenterStart){
                            if(figures==Figures.Display)DisplayBalance(value,ink,accent)
                            else StudioText(value,TypeRole.Amount,color=ink)
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            for(credit in listOf(true,false))Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
                                Row(Modifier.graphicsLayer{translationX=-8.dp.toPx()*delta()},verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                                    StudioIcon(if(credit)Symbol.Down else Symbol.Up,if(dark && credit)theme.accent else ink,14)
                                    StudioText(if(credit)"Masuk" else "Keluar",TypeRole.Small,color=if(dark)theme.dim else ink)
                                }
                                StudioText(if(privateMode)"••••••" else if(credit)b.credit else b.debit,TypeRole.Value,color=ink)
                            }
                        }
                    }
                }
            }
            Box(Modifier.align(Alignment.TopEnd).padding(2.dp).size(54.dp).clip(CircleShape)
                .background(if(dark)theme.accent else theme.ink).glint(theme)
                .semantics { contentDescription="Buka koleksi kartu" }
                .lajurClick { onPick((pager.settledPage-1).coerceAtLeast(0)) },
                contentAlignment=Alignment.Center) { StudioIcon(Symbol.Up,Color.Black,26) }
        }
        Canvas(Modifier.align(Alignment.CenterHorizontally).size(40.dp,31.dp)) {
            val pos=position()
            val h=5.dp.toPx()
            var x=0f
            items.indices.forEach { i->
                val k=(1-abs(pos-i)).coerceIn(0f,1f)
                val w=h*(1+3*k)
                drawRoundRect(lerp(theme.raised,theme.ink,k),Offset(x,center.y-h/2),Size(w,h),CornerRadius(h/2))
                x+=w+h
            }
        }
    }
}

fun sampleCards(painters:List<Painter>):List<List<BankCard>> {
    val titles=listOf("Paspor Blue","Paspor Gold","Paspor Platinum","GPN Gold","GPN Platinum","GPN Silver",
        "Visa Gold","Visa Platinum","Visa Bisnis")
    require(painters.size==titles.size)
    val cards=titles.zip(painters,::BankCard)
    return listOf(cards.take(3),cards.drop(3))
}
