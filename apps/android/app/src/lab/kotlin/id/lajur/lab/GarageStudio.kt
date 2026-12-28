package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import kotlin.math.*

// Semi-implicit integration in dp, using the study's 240 Hz maximum substep.
internal class StudioSpring(var x:Float, var v:Float) {
    fun advance(seconds:Float):Boolean {
        var left=seconds.coerceIn(0f,.048f)
        while(left>0) {
            val step=min(left,1f/240)
            v+=(-420f*x-39f*v)*step
            x+=v*step
            left-=step
        }
        return abs(x)<.35f && abs(v)<8
    }
}
internal fun studioDirection(x:Float,velocity:Float,width:Float):Int {
    val pass=if(abs(velocity)>540)velocity*x>0 else abs(x)>width*.23f
    return if(abs(x)>12 && pass)if(x<0)1 else -1 else 0
}
internal fun garageScenes(list:List<VehicleProfile>, media:GarageMedia):List<List<VehicleProfile>> {
    val result=mutableListOf<MutableList<VehicleProfile>>()
    val waiting=mutableMapOf<String,MutableList<VehicleProfile>>()
    for(p in list) {
        val group=p.method.type.family
        val pair=media.art(p)!=null && group in listOf("motorcycles","mobility")
        val partner=if(pair) waiting.remove(group) else null
        if(partner!=null)partner.add(p) else {
            val scene=mutableListOf(p)
            if(pair)waiting[group]=scene
            result.add(scene)
        }
    }
    return result
}

@Composable internal fun GarageThumb(media:GarageMedia,p:VehicleProfile,mod:Modifier) {
    val image=garageImage(media,p)
    Box(mod,Alignment.Center) {
        if(image!=null && media.art(p)!=null)GarageReflection(image,small=true,bright=media.art(p)==GarageModel.Urbano)
        else if(image!=null) Image(image,null,if(p.id in media.photos)Modifier.fillMaxSize().clip(SoftCorner(16.dp)) else Modifier.fillMaxSize(),
            filterQuality=FilterQuality.Medium,contentScale=if(p.id in media.photos)ContentScale.Crop else ContentScale.Fit)
        else GarageIcon(when(p.method.type.family) {
            "motorcycles"->R.drawable.garage_motorbike
            "mobility"->R.drawable.garage_bike
            "aircraft"->R.drawable.garage_plane
            "watercraft"->R.drawable.garage_sailboat
            else->R.drawable.garage_car_front
        },mist,30)
    }
}

@Composable internal fun GarageTransfer(source:Rect?,modifier:Modifier,content:@Composable ()->Unit) {
    val reduced=LocalReducedMotion.current
    val origin=remember{source}
    var destination by remember { mutableStateOf<Rect?>(null) }
    val phase=remember{Animatable(if(origin==null || reduced)1f else 0f)}
    LaunchedEffect(destination!=null,reduced) {
        if(reduced)phase.snapTo(1f)
        else if(destination!=null && origin!=null)phase.animateTo(1f,tween(Motion.ExpansionDuration,easing=garageEase))
    }
    Box(modifier.onGloballyPositioned { if(destination==null)destination=it.boundsInRoot() }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val end=destination
            if(origin!=null && end!=null && end.width>0 && origin.width>0) {
                val t=1-phase.value
                transformOrigin=TransformOrigin(.5f,1f)
                translationX=(origin.center.x-end.center.x)*t
                translationY=(origin.bottom-end.bottom)*t
                scaleX=1+((origin.width/end.width).coerceIn(.22f,3f)-1)*t
                scaleY=scaleX
            }
        },Alignment.Center){content()}
    }
}

@Composable internal fun GarageStudio(book:Ledger,vehicles:List<VehicleProfile>,media:GarageMedia,
    selectedId:String?,visit:GarageVisit,height:Float,pick:(VehicleProfile,Rect?)->Unit) {
    val reduced=LocalReducedMotion.current
    val scenes=garageScenes(vehicles,media)
    val count=scenes.size
    val scope=rememberCoroutineScope()
    val initial=scenes.indexOfFirst{group->group.any{it.id==selectedId}}.coerceAtLeast(0)
    var current by remember(scenes){mutableIntStateOf(initial)}
    var departing by remember(scenes){mutableIntStateOf(initial)}
    var arriveDir by remember(scenes){mutableIntStateOf(0)}
    var displacement by remember(scenes){mutableFloatStateOf(0f)}
    var motion by remember{mutableStateOf<Job?>(null)}
    var returning by remember{mutableStateOf(visit.transfer)}
    DisposableEffect(scenes,reduced) {
        displacement=0f
        onDispose{motion?.cancel()}
    }
    BoxWithConstraints(Modifier.fillMaxWidth().height((height+32).dp)) {
        val width=maxWidth.value
        fun settle(velocity:Float) {
            motion?.cancel()
            if(reduced){displacement=0f;return}
            motion=scope.launch {
                val spring=StudioSpring(displacement,velocity.coerceIn(-2100f,2100f))
                var previous=withFrameNanos{it}
                while(isActive) {
                    val now=withFrameNanos{it}
                    if(spring.advance((now-previous)/1e9f)) break
                    previous=now
                    displacement=spring.x.coerceIn(-width,width)
                }
                displacement=0f
            }
        }
        fun move(target:Int,direction:Int,velocity:Float=0f) {
            departing=current
            arriveDir=direction
            current=Math.floorMod(target,count)
            returning=null
            displacement=(displacement+direction*width).coerceIn(-width,width)
            settle(velocity)
        }
        LaunchedEffect(initial,selectedId) { if(initial!=current)move(initial,initial.compareTo(current)) }
        Box(Modifier.fillMaxWidth().height(height.dp).testTag("garage-stage")
            .pointerInput(scenes,width,reduced) {
                if(count<2)return@pointerInput
                awaitEachGesture {
                    val down=awaitFirstDown(requireUnconsumed=false)
                    motion?.cancel()
                    arriveDir=0
                    val start=displacement
                    var dragging=false
                    var last=down
                    var velocity=0f
                    while(true) {
                        val e=awaitPointerEvent()
                        val c=e.changes.firstOrNull{it.id==down.id}
                        if(c==null || e.changes.size>1 || (c.isConsumed && c.pressed)) { settle(0f);break }
                        val delta=(c.position-down.position)/density
                        if(!dragging && abs(delta.y)>7 && abs(delta.y)>abs(delta.x)){settle(0f);break}
                        if(abs(delta.x)>7)dragging=true
                        val x=(start+delta.x).coerceIn(-width,width)
                        if(!c.pressed) {
                            if(c.uptimeMillis-last.uptimeMillis>55)velocity=0f
                            val dir=if(dragging && !c.isConsumed)studioDirection(x,velocity,width) else 0
                            if(dir!=0)move(current+dir,dir,velocity) else settle(if(dragging)velocity else 0f)
                            break
                        }
                        if(dragging) {
                            c.consume()
                            if(!reduced) displacement=x
                            val ms=c.uptimeMillis-last.uptimeMillis
                            if(ms>0)velocity=(c.position.x-last.position.x)*1000f/(density*ms)
                        }
                        last=c
                    }
                }
            }) {
            val side by remember(scenes) {derivedStateOf{ -displacement.sign.toInt() }}
            for(slot in if(side==0)listOf(0) else listOf(0,side)) {
                val scene=if(slot!=0 && slot == -arriveDir)departing else Math.floorMod(current+slot,count)
                key(scene) {
                    val group=scenes[scene]
                    val duo=group.size==2
                    Box(Modifier.fillMaxSize().graphicsLayer{translationX=(displacement+slot*width)*density}) {
                        for(i in group.indices.reversed())key(group[i].id) {
                            val p=group[i]
                            val art=media.art(p)
                            val image=garageImage(media,p,if(duo && i==1)32 else 30)
                            val span=width*when{p.id in media.photos->.86f;art==null->.72f;duo->if(i==0).61f else .535f;art==GarageModel.Stargazer->.92f;else->.67f}
                            val x=when{!duo->(width-span)/2;i==0->width*.02f;else->width*.445f}
                            val bottom=height*when{duo->if(i==0).10f else .21f;image==null->.23f;art==GarageModel.Stargazer->.14f;else->.12f}
                            val tall=when{duo->span*.75f;image==null->height*.60f;else->height*.81f}
                            var bounds by remember{mutableStateOf<Rect?>(null)}
                            val action=if(slot==0)Modifier.testTag("studio-"+p.id)
                                .semantics{contentDescription=book.vehicleAccount(p.id).name}
                                .motionClick{pick(p,bounds)} else Modifier.clearAndSetSemantics{}
                            GarageTransfer(if(p.id==visit.selected)returning else null,
                                Modifier.offset(x.dp,(height-bottom-tall).dp).size(span.dp,tall.dp)
                                    .onGloballyPositioned{bounds=it.boundsInRoot()}.then(action)) {
                                if(image!=null) {
                                    if(art!=null)Canvas(Modifier.fillMaxSize()) {
                                        val center=Offset(size.width*if(i==1).5f else .46f,size.height*when{ i==1->.835f;art==GarageModel.Stargazer->.855f;else->.89f})
                                        withTransform({
                                            rotate(if(i==1)12f else 0f,center);scale(if(i==1).71f else if(duo)1f else .84f,.082f,center)
                                        }) {drawCircle(Brush.radialGradient(listOf(studioInk.copy(.42f),studioInk.copy(.37f),studioInk.copy(.28f),Color.Transparent),center,size.width*.55f),size.width*.55f,center)}
                                    }
                                    Image(image,null,Modifier.fillMaxSize().then(if(art==null)Modifier.clip(SoftCorner(33.dp))else Modifier),alignment=if(art==null)Alignment.Center else Alignment.BottomCenter,filterQuality=FilterQuality.Medium)
                                } else Column(Modifier.fillMaxSize().graphicsLayer{rotationX=-7f;cameraDistance=420*density}
                                    .shadow(12.dp,SoftCorner(22.dp)).background(pigment("#343C48")).padding(4.dp)
                                    .clip(SoftCorner(16.dp)).background(Brush.linearGradient(listOf(pigment("#353C47"),pigment("#1D2129"))))
                                    .weave(300.dp).border(1.5.dp,mist,SoftCorner(16.dp)).padding(8.dp),
                                    verticalArrangement=Arrangement.Center,horizontalAlignment=Alignment.CenterHorizontally) {
                                    GarageThumb(media,p,Modifier.size(40.dp,32.dp))
                                    GarageLabel((p.make+" "+p.model+" "+p.trim).trim(),width*.057f,weight=650,lines=2)
                                    GarageLabel(p.year.toString(),12f,color=mist,numeric=true)
                                }
                            }
                        }
                    }
                }
            }
        }
        if(count>1)Row(Modifier.align(Alignment.BottomCenter).offset(y=(-30).dp)) {
            val first=(current-2).coerceIn(0,(count-5).coerceAtLeast(0))
            for(i in first until min(first+5,count)) {
                val active=current==i
                val label=scenes[i].joinToString(", "){book.vehicleAccount(it.id).name}
                Box(Modifier.size(30.dp,33.dp).testTag("garage-scene-$i").semantics{contentDescription=label;selected=active}
                    .motionClick{if(!active)move(i,i.compareTo(current))},Alignment.Center) {
                    val phase=animateFloatAsState(if(active)1f else 0f,
                        if(reduced)snap() else Motion.choiceSpec(),label="Garage scene")
                    Box(Modifier.fillMaxWidth().height(5.dp).drawBehind {
                        val t=phase.value.coerceIn(0f,1f)
                        val width=(5+16*t).dp.toPx()
                        drawRoundRect(studioInk.copy(.38f+.57f*t),Offset((size.width-width)/2,0f),
                            Size(width,size.height),CornerRadius(size.height/2))
                    })
                }
            }
        }
    }
}
