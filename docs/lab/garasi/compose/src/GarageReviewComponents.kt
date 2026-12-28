package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.*
import kotlin.math.*

internal val sky = Color(0xff98cdff)
internal val ink = Color(0xff13171e)
internal val fog = Color(0xffb4bcc8)
internal val ash = Color(0xffb0b6c0)
internal val day = Color(0xff090b0e)
internal val white = Color.White
internal val light = Color(0xff3686ff)
internal val reviewEdge = Brush.verticalGradient(0f to white.copy(.24f), .21f to white.copy(.07f), 1f to white.copy(.095f))
internal val keyFace = Color(0xff262b33)

internal fun Modifier.reviewSurface(r:Int=45,n:Float=3.5f,lights:Boolean=true,grain:Boolean=true,rim:Boolean=true,tint:Color=Color.Transparent,hero:Boolean=false):Modifier {
    val shape=SoftCorner(r.dp,n)
    return clip(shape).background(if(hero)Brush.linearGradient(listOf(Color(0xff32363d),Color(0xff1c2026),Color(0xff101217))) else Brush.verticalGradient(listOf(Color(0xff191a1d),Color(0xff141517)),endY=430f))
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
                drawRect(Brush.radialGradient(listOf(Color(0xff5184ce).copy(.14f),Color.Transparent),Offset(size.width*.34f,size.height*1.26f),size.width*.73f))
                drawRect(Brush.radialGradient(listOf(white.copy(.085f),Color.Transparent),Offset(size.width*.62f,-55.dp.toPx()),size.width*.7f))
            }
        }.then(if(grain)Modifier.weave(265.dp,.026f,3.5f,!hero)else Modifier)
        .then(if(rim)Modifier.border(1.dp,reviewEdge,shape)else Modifier)
}
@Composable internal fun Txt(t:String,sz:Int=14,c:Color=white,w:Int=650,num:Boolean=false)=
    GarageLabel(t,sz.toFloat(),color=c,weight=w,numeric=num,spacing=if(sz>=20)-.048f else -.018f)

@Composable internal fun Halo(on:Boolean=true){
    if(on) Canvas(Modifier.fillMaxSize()){
        val spot=Offset(size.width*.48f,size.height*.96f)
        withTransform({scale(1.24f,.56f,spot)}) {
            drawCircle(Brush.radialGradient(listOf(Color(0xff1655ab).copy(.32f),Color(0xff497cf5).copy(.15f),Color.Transparent),spot,size.width*.51f),size.width*.51f,spot)
        }
    }
}
@Composable internal fun Meter(hide:Boolean,percent:Int){
    Box(Modifier.size(74.dp).background(Brush.verticalGradient(listOf(Color(0xff23262b),Color(0xff070809))),CircleShape).border(.7.dp,white.copy(.23f),CircleShape),Alignment.Center){
        Canvas(Modifier.fillMaxSize()){
            for(i in 0..48)rotate(-135f+i*270f/48){
                drawLine(if(i<=48*percent/100)sky else Color(0xff737b85),Offset(center.x,4.dp.toPx()),Offset(center.x,(if(i%4==0)12 else 9).dp.toPx()),1.2.dp.toPx(),StrokeCap.Round)
            }
        }
        Column(Modifier.offset(y=5.dp),horizontalAlignment=Alignment.CenterHorizontally){Txt(if(hide)"••" else "$percent%",19,white,600,true);Txt("tersisa",9,fog)}
    }
}
@Composable internal fun GarageAssetCard(
    photo:ImageBitmap, label:String, modelName:String, year:Int, amount:String, percent:Int,
    n:Float=3.5f, layer:Int=4, hide:Boolean=false,
    onEdit:()->Unit, onExpand:()->Unit, onSpin:()->Unit, onEye:()->Unit
){
    Box(Modifier.fillMaxWidth().height(351.dp)){
        Halo(layer>=4)
        Column(Modifier.fillMaxSize().reviewSurface(66,n,layer>=2,layer>=1,layer>=3,hero=true).padding(15.dp)){
            Row(Modifier.fillMaxWidth().height(77.dp),verticalAlignment=Alignment.CenterVertically){
                Meter(hide,percent.coerceIn(0,100)); Spacer(Modifier.width(13.dp))
                Column{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Canvas(Modifier.size(10.dp)){
                            drawCircle(Brush.radialGradient(listOf(light,Color.Transparent),center,11.dp.toPx()),11.dp.toPx())
                            drawCircle(sky,3.5.dp.toPx())
                        }
                        Spacer(Modifier.width(6.dp));Txt("Nilai saat ini",12,fog)
                    }
                    Txt(if(hide)"••••••" else amount,26,white,600,true)
                    Txt("$modelName  ·  $year",12,fog,500)
                }
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(169.dp).clip(SoftCorner(39.dp,n))
                .background(Brush.verticalGradient(listOf(Color(0xff0b1018),Color(0xff263851),Color(0xff4c6486),Color(0xff152035))))
                .drawBehind{
                    val spot=Offset(size.width*.5f,size.height*.82f)
                    drawRect(Brush.radialGradient(listOf(Color(0xff90bcf5),Color.Transparent),spot,size.width*.55f))
                    for(i in 0..4) drawOval(white.copy(.16f-i*.025f),Offset(size.width*.5f-(90+22*i).dp.toPx(),size.height*.80f-(9+4*i).dp.toPx()),Size((180+44*i).dp.toPx(),(18+8*i).dp.toPx()),style=Stroke(.75.dp.toPx()))
                    withTransform({scale(1f,.14f,spot)}) { drawCircle(Brush.radialGradient(listOf(ink.copy(.93f),Color.Transparent),spot,109.dp.toPx()),109.dp.toPx(),spot) }
                }.border(.8.dp,white.copy(.18f),SoftCorner(39.dp,n)),Alignment.Center){
                Image(photo,modelName,Modifier.fillMaxHeight().width(260.dp),contentScale=ContentScale.Fit)
                Row(Modifier.align(Alignment.TopStart).motionIconClick{onSpin()}.padding(13.dp).background(ink.copy(.52f),GarageCapsule).padding(horizontal=9.dp,vertical=5.dp),verticalAlignment=Alignment.CenterVertically){
                    GarageIcon(R.drawable.garage_rotate_3d,white,14);Spacer(Modifier.width(4.dp));Txt("360°",11)
                }
                Box(Modifier.align(Alignment.TopEnd).motionIconClick{onExpand()}.padding(12.dp).size(30.dp).garageFace(white.copy(.08f),.22f),Alignment.Center){
                    GarageIcon(R.drawable.garage_expand,white,15)
                }
            }
            Spacer(Modifier.weight(1f))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(42.dp).garageFace(pigment("#393D44"),.20f),Alignment.Center){GarageIcon(R.drawable.garage_motorbike,white,22)}
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)){Txt(label,15,white,730);Txt(modelName,12,fog,500)}
                GarageActionIcon(if(hide)R.drawable.garage_eye_off else R.drawable.garage_eye,"Privasi",act=onEye)
                GarageActionIcon(R.drawable.garage_pencil_line,"Koreksi",true,act=onEdit)
            }
        }
    }
}
/** Synthetic Indonesian text slots for a host preview. Caller owns state and backdrop. */
@Composable internal fun GarageHistoryPreview(
    photo:ImageBitmap, label:String, modelName:String, year:Int,
    amount:Long, depreciation:String, valuationDate:String, purchaseDate:String,
    initialValue:String, purchaseValue:String, progress:Float, power:Float=3.5f, layer:Int=4,
    tint:Color=Color.Transparent, onDetail:()->Unit, onDismiss:()->Unit, onEdit:()->Unit
) {
        Box(Modifier.fillMaxSize().padding(horizontal=12.dp,vertical=16.dp),Alignment.BottomCenter){
            Column(Modifier.fillMaxWidth().heightIn(max=800.dp).graphicsLayer{alpha=progress;translationY=(1-progress)*(size.height+18.dp.toPx())}
                .reviewSurface(59,power,layer>=2,layer>=1,layer>=3,tint).verticalScroll(rememberScrollState()).padding(horizontal=17.dp,vertical=14.dp)){
                Box(Modifier.align(Alignment.CenterHorizontally).size(37.dp,4.dp).background(white.copy(.23f),GarageCapsule))
                Spacer(Modifier.height(5.dp))
                Row(Modifier.fillMaxWidth().padding(start=6.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.weight(1f)){Txt("Riwayat nilai",22,white,730)}
                    GarageActionIcon(R.drawable.garage_x,"Tutup"){onDismiss()}
                }
                Row(Modifier.fillMaxWidth().height(90.dp),verticalAlignment=Alignment.CenterVertically){
                    Image(photo,modelName,Modifier.size(113.dp,83.dp))
                    Spacer(Modifier.width(11.dp))
                    Column{Txt(label,17,white,730);Spacer(Modifier.height(4.dp));Txt("$modelName  ·  $year",12,fog,500)}
                }
                Spacer(Modifier.height(9.dp))
                Column(Modifier.fillMaxWidth().clip(SoftCorner(36.dp,power)).background(Color(0xff101217)).weave(290.dp,.023f,3.5f,false)
                    .border(.8.dp,white.copy(.14f),SoftCorner(36.dp,power)).padding(18.dp)){
                    Txt("Nilai saat ini",12,fog)
                    GarageAmount(amount,34f,snow,compact=true)
                    Spacer(Modifier.height(5.dp))
                    Row(verticalAlignment=Alignment.CenterVertically){
                        GarageIcon(R.drawable.garage_arrow_down_right,sky,16);Txt(depreciation,13,sky,600,true);Txt("   sejak pembelian",12,fog,500)
                    }
                    Spacer(Modifier.height(14.dp))
                    for(i in 0..1){
                        Box(Modifier.fillMaxWidth().height(.6.dp).background(white.copy(.12f)))
                        Row(Modifier.fillMaxWidth().height(56.dp),verticalAlignment=Alignment.CenterVertically){
                            Column(Modifier.weight(1f)){Txt(if(i==0)"Penilaian awal" else "Pembelian",13);Txt(if(i==0)valuationDate else purchaseDate,11,fog,500)}
                            Txt(if(i==0)initialValue else purchaseValue,14,white,600,true)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().height(69.dp).motionClick{onDetail()}.padding(horizontal=6.dp),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(39.dp).background(pigment("#4F97EF").copy(.098f),SoftCorner(20.dp)),Alignment.Center){GarageIcon(R.drawable.garage_info,sky,18)}
                    Spacer(Modifier.width(12.dp));Box(Modifier.weight(1f)){Txt("Detail kendaraan")};GarageIcon(R.drawable.garage_chevron_right,fog,17)
                }
                Primary("Sesuaikan nilai",R.drawable.garage_pencil_line,act=onEdit)
                Spacer(Modifier.height(4.dp))
            }
        }
    }
