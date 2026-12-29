package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.res.painterResource
import kotlin.math.*

/** Repeating 45° lines, measured normal to the line. Draw the ramp once per size. */
internal fun Modifier.weave(height:Dp, strength:Float=.025f, step:Float=3.54f, fade:Boolean=true) = drawWithCache {
    val extent=min(size.height,height.toPx())
    val period=step.dp.toPx()*sqrt(2f)
    val ink=if(fade) Brush.verticalGradient(listOf(enamel.copy(strength),Color.Transparent),endY=extent) else SolidColor(enamel.copy(strength))
    val diagonals=Path()
    var x=-extent
    while(x<=size.width+extent){
        diagonals.moveTo(x,0f);diagonals.lineTo(x+extent,extent)
        diagonals.moveTo(x,0f);diagonals.lineTo(x-extent,extent)
        x+=period
    }
    val pen=Stroke(.625.dp.toPx())
    onDrawBehind { clipRect(bottom=extent){drawPath(diagonals,ink,style=pen)} }
}

internal val enamel=pigment("#FFFFFF")
internal val carbon=pigment("#1C1C1E")

// One restrained inset highlight on the upper edge. The lower edge stays transparent.
internal fun Modifier.garageFace(face:Color, shine:Float, shape:Shape=CircleShape):Modifier {
    val base=background(face,shape)
    if(shine==0f)return base
    return base.border(1.dp,Brush.verticalGradient(listOf(enamel.copy(shine),Color.Transparent,Color.Transparent)),shape)
}

private val backdropSaturation=ColorFilter.colorMatrix(ColorMatrix().apply{setToSaturation(.78f)})
@Composable internal fun Modifier.garageBackdrop():Modifier =
    if (!LocalMotionEffects.current) this else graphicsLayer { colorFilter=backdropSaturation }.blur(7.dp)

// CSS --wash on the inset card has a constant weave, unlike the fading weave of the sheet.
internal fun Modifier.garageInset():Modifier {
    val shape=SoftCorner(28.dp)
    return clip(shape).background(pigment("#161618")).drawWithCache {
        val a=23f*PI.toFloat()/180f
        val axis=Offset(cos(a),sin(a))
        val length=size.width*axis.x+size.height*axis.y
        val wash=Brush.linearGradient(listOf(enamel.copy(.043f),Color.Transparent),Offset.Zero,axis*(length*.48f))
        onDrawBehind { drawRect(wash) }
    }.weave(540.dp,.024f,3.5f,false).border(1.dp,enamel.copy(.09f),shape)
        .border(1.8.dp,Brush.verticalGradient(0f to enamel.copy(.065f),.08f to Color.Transparent,1f to Color.Transparent),shape)
}

internal fun Modifier.garageSheet(mat:Color,editor:Boolean,palette:Boolean=false):Modifier {
    val radius=if(palette)26.dp else 30.dp
    val shape=SoftCorner(radius*1.48f,topOnly=true)
    return shadow(13.dp,shape,clip=false).clip(shape).drawWithCache {
        val base=if(editor)Brush.verticalGradient(0f to pigment("#191A1D"),.47f to garageModalBase,1f to pigment("#0F1012"))
            else SolidColor(garageModalBase)
        val origin=Offset(size.width*if(editor).5f else .45f,0f)
        val r=(size.width*if(editor).98f else .88f).coerceAtLeast(1f)
        val falloff=(if(editor)size.height*.42f else 160.dp.toPx())/r
        // CSS color-mix(in srgb) interpolates the encoded RGB components.
        val low=if(editor)pigment("#17191D") else pigment("#1B1C20")
        val t=if(editor).39f else .42f
        val tint=Color(low.red+(mat.red-low.red)*t,low.green+(mat.green-low.green)*t,low.blue+(mat.blue-low.blue)*t)
        val light=Brush.radialGradient(listOf(tint,tint.copy(0f)),origin,r)
        val outline=shape.createOutline(Size(size.width,size.height+1.dp.toPx()),layoutDirection,this)
        val rim=Stroke(2.dp.toPx())
        onDrawBehind {
            drawRect(base)
            withTransform({scale(1f,falloff,origin)}) {drawCircle(light,r,origin)}
            drawOutline(outline,enamel.copy(if(editor).267f else .196f),style=rim)
        }
    }.weave(270.dp,step=3.5f)
}

internal fun Modifier.garageSwatch(fill:Color,chosen:Boolean):Modifier =
    drawWithCache {
        val r=(size.minDimension/2).coerceAtLeast(1f)
        val at=Offset(size.width*.4f,size.height*.1f)
        val light=Brush.radialGradient(listOf(enamel.copy(.467f),Color.Transparent),at,size.width*.54f)
        val offset=Offset(size.width*.5f,size.height*.5f+3.dp.toPx())
        val spread=if(chosen)10.dp.toPx() else 5.dp.toPx()
        val shade=if(chosen)fill.copy(.105f) else night.copy(.58f)
        val shadow=Brush.radialGradient(0f to shade,(r/(r+spread)*.89f) to shade,1f to shade.copy(0f),center=offset,radius=r+spread)
        val edge=Brush.verticalGradient(listOf(enamel.copy(.6f),Color.Transparent,Color.Transparent))
        val bottom=Brush.radialGradient(0f to Color.Transparent,.70f to Color.Transparent,
            1f to night.copy(if(chosen).19f else .24f),center=Offset(size.width*.5f,size.height*.39f),radius=r*1.19f)
        val circle=Path().apply{addOval(Rect(Offset.Zero,size))}
        onDrawBehind {
            drawCircle(shadow,r+spread,offset)
            drawCircle(fill,r)
            clipPath(circle) {
                withTransform({scale(1f,.35f/.54f,at)}){drawCircle(light,size.width*.54f,at)}
                drawRect(bottom)
                drawCircle(edge,r,style=Stroke(2.dp.toPx()))
            }
        }
    }

internal fun Modifier.garageKey(mat:Color,minor:Boolean,pressed:Boolean,depth:Float) =
    graphicsLayer{ translationY=1.dp.toPx()*depth }
        .drawWithCache {
            val normal=if(minor)listOf(pigment("#1D1F23"),pigment("#1D1F23"))
                else listOf(pigment("#303237"),pigment("#26272B"))
            val face=Brush.verticalGradient(normal.map{lerp(it,mat,depth)})
            val edge=Brush.verticalGradient(0f to enamel.copy(.125f*(1-depth)),.4f to Color.Transparent,.65f to Color.Transparent,1f to night.copy(.27f))
            val inner=Brush.verticalGradient(listOf(night.copy(.44f*depth),Color.Transparent),endY=5.dp.toPx())
            val outline=SoftCorner(22.dp).createOutline(size,layoutDirection,this)
            val shade=pigment("#000000")
            onDrawBehind {
                if(!pressed){
                    translate(top=2.5.dp.toPx()){drawOutline(outline,shade.copy(.26f))}
                    translate(top=1.8.dp.toPx()){drawOutline(outline,shade.copy(.53f))}
                }
                drawOutline(outline,face)
                drawOutline(outline,inner)
                drawOutline(outline,edge,style=Stroke(1.dp.toPx()))
            }
        }

// Elapsed time rather than one coroutine for every graph bar.
@Composable internal fun garageTime(duration:Int,vararg keys:Any?): State<Float> {
    val reduced=LocalReducedMotion.current
    val elapsed=remember(*keys){Animatable(if(reduced)duration.toFloat() else 0f)}
    LaunchedEffect(elapsed,reduced) {
        if(reduced)elapsed.snapTo(duration.toFloat())
        else elapsed.animateTo(duration.toFloat(),tween(duration,easing=LinearEasing))
    }
    return elapsed.asState()
}

internal fun Float.garagePhase(ms:Int,delay:Float=0f)=Motion.VehicleEase.transform(((this-delay)/ms).coerceIn(0f,1f))

/** Decorative font masks, generated from the study with all vehicles and interface elements removed. */
internal fun GarageModel.mask(wire:Boolean) = when(this){
    GarageModel.Vario -> if(wire)R.drawable.garage_wire_vario else R.drawable.garage_type_vario
    GarageModel.Stargazer -> if(wire)R.drawable.garage_wire_stargazer else R.drawable.garage_type_stargazer
    GarageModel.Fazzio -> if(wire)R.drawable.garage_wire_fazzio else R.drawable.garage_type_fazzio
    GarageModel.Urbano -> if(wire)R.drawable.garage_wire_urbano else R.drawable.garage_type_urbano
}
internal val skies=listOf(R.drawable.garage_sky0,R.drawable.garage_sky1,R.drawable.garage_sky2,R.drawable.garage_sky3,R.drawable.garage_sky4)
internal val blues=listOf("#95CDFF","#ECFF92","#FFD291","#CDBEFF","#EDEAE2").map{pigment(it)}

@Composable internal fun GarageSky(index:Int,tall:Float,x:()->Float,lift:()->Float,time:State<Float>,halo:Boolean): Unit = LajurSlot(UiPart.Artwork) {
    val reduced=LocalReducedMotion.current
    // Place the new opaque layer below the old one and fade out the old light.
    var previous by remember{mutableIntStateOf(index)}
    val fade=remember(index){Animatable(if(reduced || index==previous)0f else 1f)}
    LaunchedEffect(fade,reduced){
        if(reduced)fade.snapTo(0f) else fade.animateTo(0f,tween(Motion.PeriodFocusDuration,easing=Motion.VehicleEase))
        previous=index
    }
    Box(Modifier.fillMaxWidth().requiredHeight(tall.dp).offset(y=11.5.dp).graphicsLayer{translationY=lift().dp.toPx()}){
        @Composable fun light(key:Int,old:Boolean){
            Image(painterResource(skies[key]),null,Modifier.matchParentSize().graphicsLayer{
                val motion=x().dp.toPx()*.2f
                translationX=motion
                scaleX=1f+abs(motion)*2/size.width
                alpha=if(old)fade.value else 1f
            },contentScale=androidx.compose.ui.layout.ContentScale.FillBounds)
        }
        light(index,false)
        if(previous!=index)light(previous,true)
        if(halo)Canvas(Modifier.matchParentSize()){
            val origin=Offset(size.width*.5f,size.height*.835f)
            val r=size.width*.49f
            withTransform({scale(.48f+.52f*time.value.garagePhase(Motion.VehicleArrival),.037f*size.height/r,origin)}){
                drawCircle(Brush.radialGradient(listOf(pigment("#030509").copy(.93f),pigment("#03060A").copy(.45f),Color.Transparent),origin,r),r,origin)
            }
        }
    }
}

@Composable internal fun GarageReflection(bitmap:ImageBitmap,small:Boolean=false,bright:Boolean=false): Unit = LajurSlot(UiPart.Artwork) {
    val tint=if(bright)ColorFilter.colorMatrix(ColorMatrix().apply{setToScale(1.32f,1.32f,1.32f,1f)}) else null
    if(LocalMotionEffects.current && android.os.Build.VERSION.SDK_INT>=31){
        Image(bitmap,null,Modifier.fillMaxSize().offset(y=if(small)4.dp else 8.dp)
            .blur(if(small)3.dp else 5.dp,BlurredEdgeTreatment.Unbounded),
            colorFilter=ColorFilter.tint(night.copy(.4f)),filterQuality=FilterQuality.Medium)
    }
    Image(bitmap,null,Modifier.fillMaxSize(),colorFilter=tint,filterQuality=FilterQuality.Medium)
}

// Shared by the asset form, identity editor and review boards.
internal val garagePanelEdge = Brush.verticalGradient(0f to enamel.copy(.24f), .21f to enamel.copy(.07f), 1f to enamel.copy(.095f))
internal fun Modifier.garagePanel(r:Int=45,n:Float=3.5f,lights:Boolean=true,grain:Boolean=true,rim:Boolean=true,tint:Color=Color.Transparent,hero:Boolean=false):Modifier {
    val shape=SoftCorner(r.dp,n)
    return clip(shape).background(if(hero)Brush.linearGradient(listOf(panelHeroLight,panelHeroMid,panelHeroBase)) else Brush.verticalGradient(listOf(panelLight,garageModalBase),endY=430f))
        .drawBehind{
            if(lights && tint.alpha>0f){
                val start=Offset(size.width*.46f,0f)
                val radius=size.width*.92f
                val yScale=min(152.dp.toPx(),size.height*.68f)/radius
                withTransform({scale(1f,yScale,start)}){
                    drawCircle(Brush.radialGradient(listOf(tint.copy(.42f),tint.copy(0f)),start,radius),radius,start)
                }
            }
            if(lights && hero){
                drawRect(Brush.radialGradient(listOf(panelSky.copy(.14f),Color.Transparent),Offset(size.width*.34f,size.height*1.26f),size.width*.73f))
                drawRect(Brush.radialGradient(listOf(enamel.copy(.085f),Color.Transparent),Offset(size.width*.62f,-55.dp.toPx()),size.width*.7f))
            }
        }.then(if(grain)Modifier.weave(265.dp,.026f,3.5f,!hero)else Modifier)
        .then(if(rim)Modifier.border(1.dp,garagePanelEdge,shape)else Modifier)
}

private val panelHeroLight = pigment("#32363D")
private val panelHeroMid = pigment("#1C2026")
private val panelHeroBase = pigment("#101217")
private val panelLight = pigment("#191A1D")
private val panelSky = pigment("#5184CE")
