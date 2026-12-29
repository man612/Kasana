package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.draw.drawBehind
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

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.drawscope.Stroke
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private data class GarageTone(val id:String,val en:String,val swatch:Color,val ink:Color,val mat:Color,val cap:Color)
private val paints=listOf(
    GarageTone("Baja biru","Steel blue",pigment("#78BAFF"),pigment("#C1D8EF"),pigment("#284261"),pigment("#090D12")),
    GarageTone("Limau","Lime",pigment("#D5F85E"),pigment("#DEF489"),pigment("#495427"),pigment("#10120E")),
    GarageTone("Tembaga","Copper",pigment("#FFB569"),pigment("#FFD6A3"),pigment("#604029"),pigment("#140F0D")),
    GarageTone("Iris","Iris",pigment("#AFA2FE"),pigment("#D4D1FA"),pigment("#484061"),pigment("#100F17")),
    GarageTone("Grafit","Graphite",pigment("#DFDCD7"),pigment("#E2E0DA"),pigment("#41403F"),pigment("#101010"))
)

@Composable internal fun GarageDetail(session:Session,book:Ledger,model:LabModel,p:VehicleProfile,
    visit:GarageVisit,w:Float,h:Float,up:()->Unit,eye:()->Unit,pick:(VehicleProfile)->Unit): Unit = LajurSlot(UiPart.VehicleDetail) {
    val media=model.garageMedia
    val s=style
    val reduced=LocalReducedMotion.current
    val scope=rememberCoroutineScope()
    val name=book.vehicleAccount(p.id).name
    val arrival=garageTime(Motion.VehicleArrival,p.id)
    val selected=media.tones[p.id] ?: p.studioModel()?.tone ?: 0
    var palette by remember{mutableStateOf<Int?>(null)}
    var modal by remember{mutableStateOf<GarageModal?>(null)}
    // Retain only the kind during dismissal. Read all labels and amounts from the live session.
    var lastModal by remember{mutableStateOf(GarageModal.History)}
    modal?.let { current -> SideEffect { lastModal=current } }
    val palettePhase=animateFloatAsState(if(palette!=null)1f else 0f,
        if(reduced)snap() else tween(Motion.VehicleReturnDuration,easing=Motion.VehicleEase),label="Palette space")
    var failed by remember{mutableStateOf(false)}
    val context=LocalContext.current
    val picker=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri->
        if(uri!=null)scope.launch {
            val image=readGaragePhoto(context,uri)
            val live=model.state.value
            if(isActive && live.panel==Panel.VehicleDetail && live.ledger===book && live.selectedVehicleId==p.id) {
                if(image!=null){media.photos[p.id]=image;modal=null}else failed=true
            }
        }
    }
    val editing=session.panel==Panel.VehicleOverride
    val scroll=rememberScrollState()
    val tab=rememberReading("VehiclePanel.tab",p.id){mutableIntStateOf(0)}
    val index=palette?:selected
    val tone=paints[index]
    val blue=blues[index]
    val material by animateColorAsState(tone.mat,if(reduced)snap()else tween(Motion.PeriodFocusDuration,easing=Motion.VehicleEase),label="Material")
    val today=book.asOf
    val first=ChronoUnit.MONTHS.between(YearMonth.from(today),YearMonth.from(p.purchaseDate)).toInt()
    val manual=p.method.preset==VehiclePreset.Manual
    val price=book.vehicleBalance(p.id)
    var month by rememberReading("garage-month-"+p.id,p){mutableIntStateOf(0)}
    var pin by remember{mutableStateOf<Int?>(null)}
    fun at(offset:Int)=if(offset==0)today else if(offset==first)p.purchaseDate else today.plusMonths(offset.toLong())
    fun value(offset:Int)=if(offset==0)price else p.estimate(at(offset))
    fun date(i:Int)=s.month(YearMonth.from(at(i)))
    val n=remember(p,today,month,price){value(month)}
    val all=book.catalog.vehicles
    val position=all.indexOf(p)
    val large=LocalDensity.current.fontScale>1.18f
    val short=h<=790
    val tall=(w*if(short).82f else .88f).coerceIn(if(short)257f else 306f,390f)
    val hero=tall-23
    var rect by remember{mutableStateOf<Rect?>(null)}
    val source=remember{visit.transfer}
    val undo=visit.undo
    val saved=undo!=null && undo.id==p.id && book===undo.corrected && !editing
    LaunchedEffect(saved,undo) {
        if(saved){delay(5500);visit.undo=null}
    }
    LaunchedEffect(editing){if(editing)scroll.scrollTo(0)}
    fun goBack() {
        visit.transfer=rect
        visit.selected=p.id
        up()
    }
    BackHandler(!editing) { if(modal!=null)modal=null else if(palette!=null)palette=null else goBack() }
    val railScroll=rememberScrollState()
    val androidDensity=LocalDensity.current
    LaunchedEffect(position){if(position>=4)railScroll.scrollTo(railScroll.maxValue.coerceAtMost(with(androidDensity){((position-2)*(w*.92f-48)/4).dp.roundToPx()}))}
    Box(Modifier.fillMaxSize().background(night)) {
        Column(Modifier.fillMaxSize().then(if(modal!=null)Modifier.garageBackdrop()else Modifier).verticalScroll(scroll,enabled=!editing && palette==null && modal==null)
            .then(if(palette!=null || editing || modal!=null)Modifier.clearAndSetSemantics{} else Modifier),
            horizontalAlignment=Alignment.CenterHorizontally) {
            GarageHero(p,media,name,price,w,tall,tone,index,source,editing,arrival,visit.direction,h,{rect=it},
                {palette=selected},{modal=GarageModal.Photo;failed=false},eye,::goBack) { dir->
                pick(all[Math.floorMod(position+dir,all.size)]);visit.direction=dir
            }
            val curved=!visit.chart || manual
            Column(Modifier.fillMaxWidth().drawWithCache {
                val top=Offset(size.width/2,0f)
                val radius=size.width*.86f
                val rim=Path().apply {
                    if(curved) {
                        addOval(Rect(Offset(top.x,radius),radius))
                    }else addPath((SoftCorner(41.dp,topOnly=true).createOutline(Size(size.width,size.height+80.dp.toPx()),layoutDirection,this@drawWithCache) as Outline.Generic).path)
                }
                val light=Brush.radialGradient(0f to lerp(pigment("#1C1D20"),material,.35f),
                    .7f to pigment("#0D0E10"),1f to pigment("#0B0B0C"),center=top,radius=size.width*.93f)
                val lower=pigment("#0B0B0C")
                val scaleY=size.height*.68f/(size.width*.93f)
                onDrawBehind {
                    drawRect(lower,Offset(0f,radius*.4f),Size(size.width,(size.height-radius*.4f).coerceAtLeast(0f)))
                    clipPath(rim){
                        withTransform({scale(1f,scaleY,top)}){drawRect(light,size=Size(size.width,size.height/scaleY))}
                        if(curved)withTransform({scale(1f,.52f,top)}){
                            drawCircle(Brush.radialGradient(listOf(tone.swatch.copy(.17f),Color.Transparent),top,size.width*.22f),size.width*.22f,top)
                        }
                    }
                    drawPath(rim,snow.copy(.17f),style=Stroke(1.dp.toPx()))
                }
            },horizontalAlignment=Alignment.CenterHorizontally) {
            val controlHeight=(if(short)134f else 156f)+if(visit.chart && !manual)31f else 0f
            if(manual)Row(Modifier.fillMaxWidth().height(controlHeight.dp),horizontalArrangement=Arrangement.SpaceEvenly,
                verticalAlignment=Alignment.CenterVertically) {
                Column { GarageLabel(s("Harga beli","Purchase"),12f,color=mist);GarageLabel(s.money(p.purchasePrice),14f,numeric=true) }
                Column { GarageLabel(s("Dicatat pada","Valuation"),12f,color=mist);GarageLabel(s.day(p.anchor.date)+" "+p.anchor.date.year,14f) }
            } else GarageTimeline(p,today,price,first,month,controlHeight,visit.chart,tone.swatch,pin,arrival,
                { month=it.coerceIn(first,24) }, {
                    if(pin!=null)pin=null else {
                        pin=month
                        month=if(month==24)12 else min(24,month+12)
                    }
                })
            val remaining=h-hero-controlHeight
            val divider=(remaining-40-57-32-57-87).coerceAtLeast(17f)
            Spacer(Modifier.height((divider*if(visit.chart && !manual).24f else .18f).dp))
            Column(Modifier.graphicsLayer{translationY=(-8).dp.toPx()*palettePhase.value},horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("garage-method").motionClick{modal=GarageModal.Method},verticalAlignment=Alignment.CenterVertically) {
                val whenText=when {
                    month==0->s("Nilai hari ini","Current value")
                    month>0->s("Proyeksi","Projection")
                    month==first->s("Harga beli","Purchase price")
                    else->s("Estimasi","Estimate")
                }
                GarageLabel(whenText+if(month!=0 && visit.chart)" · "+date(month) else "",13f,color=mist)
                Spacer(Modifier.width(LajurSpacing.space(5)));GarageIcon(R.drawable.garage_circle_help,mist,15)
            }
            GarageAmount(n,w*.115f,snow,Modifier.heightIn(min=57.dp).padding(horizontal=LajurSpacing.item).graphicsLayer{
                val t=arrival.value.garagePhase(Motion.PaletteRise)
                alpha=.3f+.7f*t
                translationY=7.dp.toPx()*(1-t)
            })
            val ref=pin
            Spacer(Modifier.height(LajurSpacing.space(9)))
            GarageDelta(n,when{ref!=null->value(ref);month>0->price;else->p.purchasePrice},
                when{ref!=null->s("dari ","since ")+date(ref);month>0->s("dari hari ini","from today");else->s("dari harga beli","from purchase")},accent=blue)
            }
            Spacer(Modifier.height((divider*if(visit.chart && !manual).44f else .45f).dp))
            Row(Modifier.fillMaxWidth().graphicsLayer{alpha=1f-palettePhase.value}.padding(horizontal=(w*.04f).dp),verticalAlignment=Alignment.CenterVertically) {
                @Composable fun RowScope.side(icon:Int,label:String,tag:String,click:()->Unit) {
                    Column(Modifier.weight(1f).heightIn(min=52.dp).testTag(tag).motionClick{click()},
                        horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.Center){
                        GarageIcon(icon,mist,21,Modifier.garageChange(icon));Spacer(Modifier.height(LajurSpacing.caption));GarageLabel(label,11f,color=mist)
                    }
                }
                side(if(manual)R.drawable.garage_info else if(visit.chart)R.drawable.garage_gauge else R.drawable.garage_chart_no_axes_combined,
                    if(manual)s("Detail","Details") else if(visit.chart)s("Putar","Dial") else s("Grafik","Graph"),"garage-chart"){
                    if(manual)modal=GarageModal.Profile else {visit.chart=!visit.chart;pin=null}
                }
                Row(Modifier.width((w*.5f).dp).garageChange((month==0) to s.masked).heightIn(min=57.dp).background(enamel,GarageCapsule)
                    .testTag(if(month==0)"vehicle-override" else "garage-today").motionClick{
                        when {
                            month!=0->{month=0;pin=null}
                            s.masked->eye()
                            else->{visit.undo=null;pin=null;model.update{copy(panel=Panel.VehicleOverride,vehicleIssue=null)}}
                        }
                    }.padding(horizontal=6.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center) {
                    if(!large)GarageIcon(if(month!=0)R.drawable.garage_undo_2 else if(s.masked)R.drawable.garage_eye else R.drawable.garage_pencil_line,carbon,17)
                    Spacer(Modifier.width(LajurSpacing.related))
                    GarageLabel(when{month!=0->s("Hari ini","Today");s.masked->s("Tampilkan nilai","Reveal value");else->s("Sesuaikan nilai","Adjust value")},
                        14f,color=carbon,weight=730,lines=3,spacing=-.014f)
                }
                side(R.drawable.garage_history,s("Riwayat","History"),"garage-history"){modal=GarageModal.History}
            }
            Spacer(Modifier.height((divider*if(visit.chart && !manual).32f else .37f).dp))
            Box(Modifier.fillMaxWidth(.92f).height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent,snow.copy(.14f),snow.copy(.14f),Color.Transparent))))
            Row(Modifier.fillMaxWidth(.92f).height(86.dp).padding(bottom=10.dp),verticalAlignment=Alignment.CenterVertically) {
                GarageRound(R.drawable.garage_layers_2,s("Garasi","Garage"),Modifier.testTag("garage-return"),click=::goBack)
                Row(Modifier.weight(1f).horizontalScroll(railScroll)) {
                    for(other in all) {
                        val active=other.id==p.id
                        val focus=if(active)arrival else null
                        Box(Modifier.size(((w*.92f-48)/4).dp,72.dp).semantics {
                            contentDescription=book.vehicleAccount(other.id).name
                            this.selected=active
                        }.testTag("garage-unit-"+other.id).motionClick{if(!active)pick(other)},Alignment.Center) {
                            if(active)Box(Modifier.fillMaxSize().background(Brush.radialGradient(listOf(material.copy(.68f),Color.Transparent))))
                            GarageThumb(media,other,Modifier.fillMaxWidth(.88f).height((w*.14f).dp).graphicsLayer{
                                val amount=focus?.value?.garagePhase(Motion.FilterChipDuration) ?: 0f
                                alpha=.78f+.22f*amount
                                scaleX=1f+.09f*amount;scaleY=scaleX
                                translationY=(-2).dp.toPx()*amount
                            })
                            if(active)Box(Modifier.align(Alignment.BottomCenter).size(29.dp,3.dp).graphicsLayer{scaleX=arrival.value.garagePhase(Motion.FilterChipDuration)}.background(blue,GarageCapsule))
                        }
                    }
                }
            }
            }
            if(!editing) Column(Modifier.fillMaxWidth().padding(LajurSpacing.inset),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                VehiclePanel(session,book,model,tab)
                GarageAction(s("Kembali ke atas","Back to top"),"garage-top",R.drawable.garage_chevron_up,intent=ActionIntent.Secondary){scope.launch{if(reduced)scroll.scrollTo(0)else scroll.animateScrollTo(0)}}
            }
        }
        GarageOverlay(palette!=null,Modifier.fillMaxSize()) {
            val pull=rememberGaragePull()
            Box(Modifier.fillMaxSize().motionClick{palette=null})
            val rise=garageTime(Motion.PaletteRise)
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().graphicsLayer{
                val t=rise.value.garagePhase(Motion.PaletteRise)
                translationY=20.dp.toPx()*(1-t)+pull.pixels;alpha=.4f+.6f*t
            }.garageSheet(material,false,palette=true)
                .padding(horizontal=(w*.05f).dp).padding(top=14.dp,bottom=21.dp).semantics{isTraversalGroup=true}) {
                Row(Modifier.fillMaxWidth().testTag("garage-palette-handle").garageHandle(pull){palette=null},horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically) {
                    GarageRound(R.drawable.garage_x,s("Batal","Cancel"),Modifier.testTag("garage-color-cancel"),diameter=42,shift=-3f){palette=null}
                    Column(horizontalAlignment=Alignment.CenterHorizontally,modifier=Modifier.weight(1f)){
                        GarageLabel(s("Warna ","Color · ")+name.lowercase(),11f,color=mist)
                        GarageLabel(s(tone.id,tone.en),18f,Modifier.garageChange(index),weight=730)
                    }
                    GarageRound(R.drawable.garage_check,s("Pakai warna","Apply color"),Modifier.testTag("garage-color-apply"),carbon,enamel,diameter=42,shift=3f){
                        media.tones[p.id]=palette?:selected;palette=null
                    }
                }
                Spacer(Modifier.height(LajurSpacing.item))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                    paints.forEachIndexed{i,t->
                        val chosen=palette==i
                        val bounce=garageTime(Motion.ReleaseDuration,chosen)
                        val scale=if(!chosen)1f else {
                            val f=bounce.value.garagePhase(Motion.ReleaseDuration)
                            if(f<.48f).86f+.24f*f/.48f else 1f+.1f*(1-f)/.52f
                        }
                        Box(Modifier.size((w*.144f).dp).testTag("paint-$i").onPreviewKeyEvent { event->
                                if(event.type!=KeyEventType.KeyDown)false else when(event.key) {
                                    Key.DirectionLeft,Key.DirectionUp -> {palette=Math.floorMod((palette?:selected)-1,paints.size);true}
                                    Key.DirectionRight,Key.DirectionDown -> {palette=((palette?:selected)+1)%paints.size;true}
                                    else->false
                                }
                            }.semantics{contentDescription=s(t.id,t.en);this.selected=chosen}
                            .motionClick(role=Role.RadioButton){palette=i},Alignment.Center){
                            val side=(w*.1f).coerceIn(32f,46f).dp
                            if(chosen)Box(Modifier.size(side+10.4.dp).graphicsLayer{alpha=bounce.value.garagePhase(Motion.SwatchRing);scaleX=scale;scaleY=scale}.border(1.dp,blue,CircleShape))
                            Box(Modifier.size(side).graphicsLayer{scaleX=scale;scaleY=scale}
                                .garageSwatch(if(i==4)pigment("#A7A7A8")else t.swatch,chosen),Alignment.Center){
                                if(chosen)GarageIcon(R.drawable.garage_check_swatch,pigment("#111114"),18)
                            }
                        }
                    }
                }
            }
        }
        if(editing) {
            Box(Modifier.fillMaxSize().background(night.copy(.13f)))
            GarageEditor(session,model,book,p,visit,w,h,material,blue,up)
        }
        GarageOverlay(modal!=null,Modifier.fillMaxSize()) {
            val kind=modal ?: lastModal
            GarageModalSheet(kind,p,book,media,material,failed,{modal=it},{picker.launch("image/*")}) {
                modal=null
                visit.editIdentity=true
                model.update {copy(panel=Panel.VehicleEdit,vehicleIssue=null)}
            }
        }
        GarageOverlay(saved,Modifier.align(Alignment.BottomCenter)) {
            Row(Modifier.padding(LajurSpacing.item)
            .background(graphite,GarageCapsule).padding(horizontal=LajurSpacing.content),verticalAlignment=Alignment.CenterVertically) {
            GarageLabel(s("Nilai diperbarui. Kas tetap.","Updated. Cash unchanged."),13f,Modifier.weight(1f),lines=2)
            GarageLabel(s("Urungkan","Undo"),14f,Modifier.testTag("garage-undo").motionClick{
                model.update{
                    if(saved && ledger===book && panel==Panel.VehicleDetail && selectedVehicleId==undo.id && book===undo.corrected)
                        copy(ledger=undo.original,vehicleIssue=null) else this
                }
                visit.undo=null
            }.padding(vertical=LajurSpacing.space(15)),tone.swatch,730)
            }
        }
    }

}

@Composable private fun GarageHero(p:VehicleProfile,media:GarageMedia,name:String,price:Long,w:Float,tall:Float,
    tone:GarageTone,toneIndex:Int,source:Rect?,editing:Boolean,arrival:State<Float>,direction:Int,h:Float,onRect:(Rect)->Unit,colors:()->Unit,photo:()->Unit,
    eye:()->Unit,up:()->Unit,change:(Int)->Unit) {
    val s=style
    val reduced=LocalReducedMotion.current
    val art=media.art(p)
    val scope=rememberCoroutineScope()
    var spin by remember { mutableStateOf<Job?>(null) }
    var frame by remember{mutableIntStateOf(30)}
    var pull by remember{mutableFloatStateOf(0f)}
    val x by animateFloatAsState(pull,if(reduced || pull!=0f)snap() else tween(Motion.VehicleReturnDuration,easing=Motion.VehicleEase),label="Pull")
    val textShift by animateFloatAsState(-pull*.32f,if(reduced || pull!=0f)snap() else tween(Motion.VehicleTitleReturnDuration,easing=Motion.VehicleEase),label="Type")
    val shift=if(h<=705 || w>=520 || (w>=390 && h<=790))-64f else (.42f*h-1.08f*w).coerceIn(-76f,-42f)
    val lift by animateFloatAsState(if(editing)shift else 0f,if(reduced)snap()else tween(Motion.ChoiceDuration,easing=Motion.VehicleEase),label="Lift")
    @Composable fun lighting(c:Color)=animateColorAsState(c,if(reduced)snap()else tween(Motion.PeriodFocusDuration,easing=Motion.VehicleEase),label="Light").value
    val cap=lighting(tone.cap)

    val ink=lighting(tone.ink)
    val image=garageImage(media,p,frame)
    val height=tall-23
    val span=w*when(art){GarageModel.Stargazer->.93f;GarageModel.Fazzio->.63f;GarageModel.Urbano->.64f;else->.71f}
    val bottom=tall*when(art){GarageModel.Vario->.908f;GarageModel.Fazzio->.895f;GarageModel.Urbano->.898f;else->.89f}
    val imageHeight=min(bottom-64,span*if(art==GarageModel.Stargazer).538f else .75f)
    val onChange by rememberUpdatedState(change)
    LaunchedEffect(art,reduced){spin?.cancel()}
    Box(Modifier.fillMaxWidth().height(height.dp).background(cap).testTag("garage-hero")
        .pointerInput(art,w,tall,editing,reduced){
            if(editing)return@pointerInput
            awaitEachGesture {
                val down=awaitFirstDown(false)
                val start=frame
                val pos=down.position/density
                val turn=art==GarageModel.Fazzio && abs(pos.x-w/2)<span/2 && pos.y in (bottom-imageHeight)..bottom
                var grabbed=false
                var ended=false
                spin?.cancel()
                try {
                    while(true) {
                        val event=awaitPointerEvent()
                        val point=event.changes.singleOrNull()?.takeIf{it.id==down.id && !it.isConsumed}?:break
                        val delta=point.position/density-pos
                        if(!grabbed && abs(delta.y)>7 && abs(delta.y)>abs(delta.x))break
                        if(abs(delta.x)>7)grabbed=true
                        if(!point.pressed) {
                            ended=true
                            if(grabbed && !turn && abs(delta.x)>45)onChange(if(delta.x<0)1 else -1)
                            break
                        }
                        if(grabbed) {
                            point.consume()
                            if(turn)frame=Math.floorMod(start+(delta.x/7f).roundToInt(),36)
                            else if(!reduced)pull=38*tanh(delta.x/100)
                        }
                    }
                } finally {
                    pull=0f
                    if(!ended && turn)frame=start
                }
            }
        }) {
        GarageSky(toneIndex,tall,{x},{lift},arrival,art!=null)
        if(art!=null){
            val toneFlash=garageTime(Motion.ToneFlash,toneIndex)
            val top=tall*if(art==GarageModel.Stargazer).22f else .25f
            Image(painterResource(art.mask(toneIndex==4)),null,
                Modifier.offset(y=top.dp).fillMaxWidth().height((tall*.4f).dp).graphicsLayer{
                    val t=arrival.value.garagePhase(Motion.ChoiceDuration)
                    translationX=(textShift-direction*23f*(1-t)).dp.toPx()
                    translationY=lift.dp.toPx()
                    alpha=.7f+.3f*toneFlash.value.garagePhase(Motion.ToneFlash)
                }.drawWithContent{clipRect(bottom=size.height*arrival.value.garagePhase(Motion.ChoiceDuration)){this@drawWithContent.drawContent()}},
                contentScale=ContentScale.FillBounds,colorFilter=ColorFilter.tint(ink))
        }
        if(image!=null) {
            SharedArtwork(source,Modifier.align(Alignment.TopCenter).offset(y=(bottom-imageHeight).dp)
                .size(span.dp,imageHeight.dp).onGloballyPositioned{onRect(it.boundsInRoot())}.graphicsLayer{
                    val t=if(source==null)arrival.value.garagePhase(Motion.VehicleLift) else 1f
                    translationX=(x+direction*52f*(1-t)).dp.toPx();translationY=lift.dp.toPx()
                    scaleX=.95f+.05f*t;scaleY=scaleX;alpha=.05f+.95f*t
                }) {
                if(art!=null)GarageReflection(image)
                else Image(image,name,filterQuality=FilterQuality.Medium,modifier=Modifier.fillMaxSize().clip(SoftCorner(29.dp)))
            }
        }else Box(Modifier.align(Alignment.Center).offset(y=25.dp).size((height*.62f).dp),Alignment.Center) {
            Canvas(Modifier.fillMaxSize()) {
                val stroke=Stroke(8.dp.toPx(),cap=StrokeCap.Round)
                drawArc(mist.copy(.2f),172f,196f,false,style=stroke)
                if(!s.masked)drawArc(tone.swatch,172f,196f*min(1f,price.toFloat()/p.purchasePrice),false,style=stroke)
            }
            Column(horizontalAlignment=Alignment.CenterHorizontally) {
                GarageLabel(if(s.masked)MASKED_AMOUNT else s.percentGarage(price*100.0/p.purchasePrice),23f,weight=600,numeric=true,lines=2)
                GarageLabel(s("dari harga beli","of purchase price"),11f,color=mist)
                GarageLabel(s("Foto belum tersedia","Photo unavailable"),11f,Modifier.padding(top=6.dp),mist,lines=2)
            }
        }
        if(!editing){
            Row(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.space(17)).padding(top=18.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                GarageRound(R.drawable.garage_palette,s("Warna kendaraan","Vehicle color"),Modifier.testTag("garage-palette"),blues[toneIndex],enamel.copy(.047f),shine=.063f,click=colors)
                Column(Modifier.weight(1f).offset(y=10.dp).heightIn(min=LajurSpacing.touchTarget).motionClick{up()}.testTag("close"),horizontalAlignment=Alignment.CenterHorizontally){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        GarageLabel(name,20f,Modifier.weight(1f,false).testTag("sheet-title"),weight=730)
                        GarageIcon(R.drawable.garage_chevron_down,snow,16)
                    }
                    GarageLabel((p.make+" "+p.model+" "+p.trim).trim()+" · "+p.year,12f,Modifier.padding(top=8.dp),mist)
                }
                GarageEye(false,eye)
            }
            GarageRound(R.drawable.garage_camera,s("Atur foto","Set photo"),
                Modifier.align(Alignment.BottomEnd).padding(end=11.dp).testTag("garage-photo"),face=enamel.copy(.047f),diameter=34,iconDp=16,shine=.063f,click=photo)
            if(art==GarageModel.Fazzio)Box(Modifier.align(Alignment.BottomStart).padding(start=18.dp,bottom=16.dp)
                .heightIn(min=LajurSpacing.touchTarget).testTag("garage-spin").motionClick{
                    spin?.cancel()
                    if(reduced)frame=(frame+3)%36 else spin=scope.launch {
                        val start = frame
                        animate(0f, 36f, animationSpec = tween(Motion.Turntable, easing = LinearEasing)) { turn, _ ->
                            frame = (start + turn.toInt()) % 36
                        }
                    }
                },Alignment.Center){
                Row(Modifier.background(night.copy(.56f),GarageCapsule).border(.6.dp,snow.copy(.12f),GarageCapsule).padding(horizontal=9.dp,vertical=7.dp),verticalAlignment=Alignment.CenterVertically){
                GarageIcon(R.drawable.garage_refresh_ccw,snow,14);GarageLabel(" 360°",12f,numeric=true)
                }
            }
        }
    }
}

@Composable private fun GarageTimeline(p:VehicleProfile,today:java.time.LocalDate,price:Long,first:Int,month:Int,
    height:Float,chart:Boolean,accent:Color,pin:Int?,arrival:State<Float>,choose:(Int)->Unit,compare:()->Unit) {
    val s=style
    val reduced=LocalReducedMotion.current
    fun date(i:Int)=if(i==first && i<0)p.purchaseDate else today.plusMonths(i.toLong())
    val monthName=s.month(YearMonth.from(date(month)))
    val now by rememberUpdatedState(month)
    val change by rememberUpdatedState(choose)
    var drag by remember{mutableStateOf<Float?>(null)}
    val phase by animateFloatAsState(drag?:month.toFloat(),if(reduced || drag!=null)snap()else tween(Motion.PeriodFocusDuration,easing=Motion.VehicleEase),label="Month")
    val label=s("Bulan penilaian","Valuation month")
    val controls=Modifier.fillMaxWidth().testTag("garage-timeline").semantics {
        contentDescription=label
        stateDescription=monthName
        progressBarRangeInfo=ProgressBarRangeInfo(month.toFloat(),first.toFloat()..24f)
        setProgress{choose(it.roundToInt());true}
    }.onKeyEvent { event->
        if(event.type!=KeyEventType.KeyDown)false else {
            val next=when(event.key) {
                Key.DirectionLeft -> now-1
                Key.DirectionRight -> now+1
                Key.MoveHome -> first
                Key.MoveEnd -> 24
                Key.Escape -> 0
                else -> null
            }
            if(next!=null)change(next)
            next!=null
        }
    }.focusable().pointerInput(chart,p,reduced) {
        awaitEachGesture {
            val down=awaitFirstDown(false)
            val start=now
            var ended=false
            var moving=false
            try {
                while(true){
                    val point=awaitPointerEvent().changes.singleOrNull()?.takeIf{it.id==down.id && !it.isConsumed}?:break
                    val delta=point.position-down.position
                    if(!moving && abs(delta.y)>7.dp.toPx() && abs(delta.y)>abs(delta.x))break
                    if(abs(delta.x)>=4.dp.toPx())moving=true
                    if(moving || !point.pressed) {
                        val target=when {
                            chart->first+point.position.x/size.width*(24-first)
                            moving->start-delta.x/(size.width*.048f)
                            else->start+atan2(point.position.x/size.width-.5f,.86f-point.position.y/size.width)*36/PI.toFloat()
                        }
                        if(!reduced && moving)drag=target.coerceIn(first.toFloat(),24f)
                        change(target.roundToInt())
                        point.consume()
                    }
                    if(!point.pressed){ended=true;break}
                }
            } finally {
                drag=null
                if(!ended && moving)change(start)
            }
        }
    }
    val firstChart=remember{chart}
    var switched by remember{mutableStateOf(false)}
    LaunchedEffect(chart){if(chart!=firstChart)switched=true}
    val swap=garageTime(Motion.PeriodFocusDuration,chart)
    Box(Modifier.fillMaxWidth().height(height.dp).graphicsLayer{
        val changeMode=switched || chart!=firstChart
        val t=if(changeMode)swap.value.garagePhase(Motion.ChartSwitch)else arrival.value.garagePhase(Motion.ReleaseDuration)
        alpha=if(changeMode).1f+.9f*t else .55f+.45f*t
        translationY=(if(changeMode)10.dp else 7.dp).toPx()*(1-t)
    }) {
        if(chart) {
            val bars=remember(p,today,price,s.masked) {
                if(s.masked)List(25-first){.55f} else {
                    val amounts=(first..24).map { i-> if(i==0)price else p.estimate(date(i)) }
                    val peak=amounts.max().coerceAtLeast(1).toFloat()
                    amounts.map{it/peak}
                }
            }
            Canvas(Modifier.fillMaxWidth().padding(horizontal=30.dp).offset(y=30.dp).height((height-108).dp).then(controls)) {
                val step=size.width/(bars.size-1)
                val highlight=(month-first)*step
                val bottom=size.height
                drawRoundRect(Brush.verticalGradient(listOf(pigment("#91C6FF").copy(.16f),Color.Transparent)),
                    Offset(highlight-16.dp.toPx(),-4.dp.toPx()),Size(32.dp.toPx(),bottom+6.dp.toPx()),CornerRadius(13.dp.toPx()))
                bars.forEachIndexed{i,fraction->
                    val m=i+first
                    val t=if(switched || chart!=firstChart).25f+.75f*swap.value.garagePhase(Motion.ChartBar,min(100f,i*2f))
                        else .6f+.4f*arrival.value.garagePhase(Motion.ChartArrival,min(190f,i*2.4f))
                    val top=bottom*(1f-.87f*fraction*t)
                    val x=i*step
                    val colors=when {
                        m==month->listOf(pigment("#ECF6FF"),pigment("#ECF6FF"))
                        m==0->listOf(pigment("#ACCFFF"),pigment("#ACCFFF"))
                        m<0->listOf(pigment("#A9D5FF"),pigment("#6CAAFA"),pigment("#3166A7"))
                        else->listOf(pigment("#696E78"),pigment("#2B2E34"))
                    }
                    val width=step*.62f
                    drawRoundRect(Brush.verticalGradient(colors,startY=top,endY=bottom+1f),
                        Offset(x-width/2,top),Size(width,bottom-top),CornerRadius(width/2))
                }
                if(pin!=null){
                    val anchor=(pin-first)*step
                    drawRect(accent.copy(.09f),Offset(min(anchor,highlight),0f),Size(abs(anchor-highlight),bottom))
                    drawLine(snow,Offset(anchor,0f),Offset(anchor,bottom),1.dp.toPx(),
                        pathEffect=PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(),3.dp.toPx())))
                }
                val axis=Offset(highlight,0f)
                drawLine(pigment("#E0EFFF"),axis,Offset(highlight,bottom),1.4.dp.toPx())
                drawCircle(pigment("#5EAEFF").copy(.27f),8.dp.toPx(),axis)
                drawCircle(pigment("#E3F3FF"),5.4.dp.toPx(),axis)
                drawCircle(pigment("#5B9DEE"),3.4.dp.toPx(),axis)
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(horizontal=27.dp).padding(bottom=48.dp).fillMaxWidth(),
                horizontalArrangement=Arrangement.SpaceBetween) {
                GarageLabel(s.month(YearMonth.from(date(first))),11f,color=mist)
                GarageLabel(s("Hari ini","Today"),11f,color=accent,weight=650)
                GarageLabel(s.month(YearMonth.from(date(24))),11f,color=mist)
            }
            Row(Modifier.align(Alignment.BottomCenter).padding(horizontal=27.dp).fillMaxWidth().height(43.dp),
                verticalAlignment=Alignment.CenterVertically) {
                if(pin==null)Row(Modifier.weight(1f),verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(7.dp).background(accent,CircleShape))
                    GarageLabel(s("  Hingga kini   ","  To date   "),11f,color=mist)
                    Box(Modifier.size(7.dp).background(mist.copy(.45f),CircleShape))
                    GarageLabel(s("  Proyeksi","  Forecast"),11f,color=mist)
                }else GarageLabel(s.month(YearMonth.from(date(pin)))+" · "+s.money(if(pin==0)price else p.estimate(date(pin))),
                    11f,Modifier.weight(1f),mist,lines=2)
                Row(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("garage-compare").motionClick{compare()}.padding(vertical=LajurSpacing.control),verticalAlignment=Alignment.CenterVertically) {
                    GarageIcon(if(pin!=null)R.drawable.garage_x else R.drawable.garage_pin,accent,14)
                    GarageLabel(if(pin!=null)s("Selesai","Done") else s("Bandingkan","Compare"),12f,color=accent,weight=650)
                }
            }
        }else {
            val tags=remember(first,today,s.english,month) {
                (max(first,month-11)..min(24,month+11)).associateWith { i->
                    when { i==0->s("Kini","Now");i==first->s("Beli","Bought");i%3==0 && i-first>1->s.month(YearMonth.from(date(i))).substringBefore(' ');else->"" }
                }
            }
            val textPaint=remember{android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply{textAlign=android.graphics.Paint.Align.CENTER}}
            Canvas(controls.fillMaxHeight().clipToBounds().drawWithContent{
                val radius=size.width*.86f
                clipPath(Path().apply{addOval(Rect(Offset(size.width/2,radius),radius))}){this@drawWithContent.drawContent()}
            }.weave(height.dp,.021f)) {
                val unit=size.width/400
                val center=Offset(size.width/2,344*unit)
                val canvas=drawContext.canvas.nativeCanvas
                textPaint.textSize=11.5f*unit
                for(r in listOf(330f,266f))drawCircle(snow.copy(.09f),r*unit,center,style=Stroke(unit))
                for((m,text) in tags) {
                    val degrees=(m-phase)*5
                    val alpha=(1f-((abs(degrees)-24)/17).coerceIn(0f,1f))
                    for(j in 0..2) {
                        val tint=if(m<0 || m==0 && j==0)accent else mist
                        if(m==24 && j>0)continue
                        val rad=(degrees+j*5f/3)*PI.toFloat()/180
                        val dir=Offset(sin(rad),-cos(rad))
                        drawLine(tint.copy(alpha*if(j==0)1f else .55f),
                            center+dir*(330*unit),center+dir*((if(j==0)308 else 316)*unit),
                            (if(j==0)2.85f else 1.85f)*unit,StrokeCap.Round)
                    }
                    if(text.isNotEmpty()){
                        canvas.save();canvas.rotate(degrees,center.x,center.y)
                        textPaint.color=(if(m==0)accent else mist).copy(alpha).toArgb()
                        canvas.drawText(text,center.x,63*unit,textPaint)
                        canvas.restore()
                    }
                }
                drawCircle(accent.copy(.25f),6*unit,Offset(center.x,14*unit));drawCircle(snow,3*unit,Offset(center.x,14*unit))
            }
            Row(Modifier.align(Alignment.BottomCenter).height(52.dp),verticalAlignment=Alignment.CenterVertically) {
                GarageRound(R.drawable.garage_chevron_right,s("Sebulan sebelumnya","Previous month"),
                    Modifier.testTag("garage-prev").graphicsLayer{rotationZ=180f},mist,Color.Transparent,32,month>first,iconDp=16){choose(month-1)}
                GarageLabel(monthName,16f,Modifier.padding(horizontal=LajurSpacing.item),weight=600,numeric=true)
                GarageRound(R.drawable.garage_chevron_right,s("Sebulan berikutnya","Next month"),
                    Modifier.testTag("garage-next"),mist,Color.Transparent,32,month<24,iconDp=16){choose(month+1)}
            }
        }
    }
}
