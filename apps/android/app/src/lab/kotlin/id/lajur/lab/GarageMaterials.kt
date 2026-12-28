package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
internal fun Modifier.weave(height:Dp, strength:Float=.025f, step:Float=3.54f) = drawWithCache {
    val extent=min(size.height,height.toPx())
    val period=step.dp.toPx()*sqrt(2f)
    val ink=Brush.verticalGradient(listOf(snow.copy(strength),Color.Transparent),endY=extent)
    val diagonals=Path()
    var x=-extent
    while(x<=size.width+extent){
        diagonals.moveTo(x,0f);diagonals.lineTo(x+extent,extent)
        diagonals.moveTo(x,0f);diagonals.lineTo(x-extent,extent)
        x+=period
    }
    val pen=Stroke(.7.dp.toPx())
    onDrawBehind { clipRect(bottom=extent){drawPath(diagonals,ink,style=pen)} }
}

internal fun Modifier.garageSheet(mat:Color,editor:Boolean):Modifier {
    val radius=if(editor)32.dp else 26.dp
    val shape=RoundedCornerShape(topStart=radius,topEnd=radius)
    return shadow(13.dp,shape,clip=false).clip(shape).drawWithCache {
        val base=Brush.verticalGradient(if(editor)listOf(pigment("#191A1D"),pigment("#141517"),pigment("#0F1012"))
            else listOf(pigment("#141517"),pigment("#141517")))
        val origin=Offset(size.width*if(editor).5f else .45f,0f)
        val r=size.width*if(editor).98f else .88f
        val falloff=(if(editor)size.height*.42f else 160.dp.toPx())/r
        val tint=if(editor)lerp(pigment("#17191D"),mat,.39f) else lerp(pigment("#1B1C20"),mat,.42f)
        val light=Brush.radialGradient(listOf(tint,tint.copy(0f)),origin,r)
        val edge=radius.toPx()
        onDrawBehind {
            drawRect(base)
            withTransform({ scale(1f,falloff,origin) }) {drawCircle(light,r,origin)}
            drawRoundRect(snow.copy(.24f),size=Size(size.width,size.height+edge),cornerRadius=CornerRadius(edge),style=Stroke(1.6.dp.toPx()))
        }
    }.weave(270.dp,step=3.5f)
}

internal fun Modifier.garageKey(mat:Color,minor:Boolean,pressed:Boolean,depth:Float) =
    graphicsLayer{ translationY=1.dp.toPx()*depth }
        .drawWithCache {
            val normal=if(minor)listOf(pigment("#1D1F23"),pigment("#1D1F23"))
                else listOf(pigment("#303237"),pigment("#26272B"))
            val face=Brush.verticalGradient(normal.map{lerp(it,mat,depth)})
            val edge=Brush.verticalGradient(listOf(snow.copy(.14f),Color.Transparent,night.copy(.28f)))
            val corner=CornerRadius(15.dp.toPx())
            onDrawBehind {
                if(!pressed)drawRoundRect(night.copy(.62f),Offset(0f,2.dp.toPx()),size,corner)
                drawRoundRect(face,cornerRadius=corner)
                drawRoundRect(edge,cornerRadius=corner,style=Stroke(1.dp.toPx()))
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

internal fun Float.garagePhase(ms:Int,delay:Float=0f)=garageEase.transform(((this-delay)/ms).coerceIn(0f,1f))

/** Decorative font masks, generated from the study with all vehicles and interface elements removed. */
internal fun GarageModel.mask(wire:Boolean) = when(this){
    GarageModel.Vario -> if(wire)R.drawable.garage_wire_vario else R.drawable.garage_type_vario
    GarageModel.Stargazer -> if(wire)R.drawable.garage_wire_stargazer else R.drawable.garage_type_stargazer
    GarageModel.Fazzio -> if(wire)R.drawable.garage_wire_fazzio else R.drawable.garage_type_fazzio
    GarageModel.Urbano -> if(wire)R.drawable.garage_wire_urbano else R.drawable.garage_type_urbano
}
internal val skies=listOf(R.drawable.garage_sky0,R.drawable.garage_sky1,R.drawable.garage_sky2,R.drawable.garage_sky3,R.drawable.garage_sky4)
internal val blues=listOf("#95CDFF","#ECFF92","#FFD291","#CDBEFF","#EDEAE2").map{pigment(it)}

@Composable internal fun GarageSky(index:Int,tall:Float,x:()->Float,lift:()->Float,time:State<Float>,halo:Boolean){
    val reduced=LocalReducedMotion.current
    // Place the new opaque layer below the old one and fade out the old light.
    var previous by remember{mutableIntStateOf(index)}
    val fade=remember(index){Animatable(if(reduced || index==previous)0f else 1f)}
    LaunchedEffect(fade,reduced){
        if(reduced)fade.snapTo(0f) else fade.animateTo(0f,tween(Motion.PeriodFocusDuration,easing=garageEase))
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
            withTransform({scale(.48f+.52f*time.value.garagePhase(500),.037f*size.height/r,origin)}){
                drawCircle(Brush.radialGradient(listOf(pigment("#030509").copy(.93f),pigment("#03060A").copy(.45f),Color.Transparent),origin,r),r,origin)
            }
        }
    }
}

@Composable internal fun GarageReflection(bitmap:ImageBitmap,small:Boolean=false,bright:Boolean=false) {
    val tint=if(bright)ColorFilter.colorMatrix(ColorMatrix().apply{setToScale(1.32f,1.32f,1.32f,1f)}) else null
    if(android.os.Build.VERSION.SDK_INT>=31){
        Image(bitmap,null,Modifier.fillMaxSize().offset(y=if(small)4.dp else 8.dp)
            .blur(if(small)3.dp else 5.dp,BlurredEdgeTreatment.Unbounded),
            colorFilter=ColorFilter.tint(night.copy(.4f)),filterQuality=FilterQuality.Medium)
    }
    Image(bitmap,null,Modifier.fillMaxSize(),colorFilter=tint,filterQuality=FilterQuality.Medium)
}
