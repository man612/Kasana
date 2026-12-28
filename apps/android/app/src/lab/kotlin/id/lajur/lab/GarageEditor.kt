package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.input.key.*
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

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import id.lajur.mobile.RupiahGrouping
import id.lajur.mobile.rememberDigitRoll
import java.util.UUID

internal fun garageDigits(text:String,english:Boolean):String? {
    val value=text.trim().removePrefix("Rp").removePrefix("rp").trim()
        .removeSuffix(if(english)".00" else ",00")
    if(value.all{it in '0'..'9'})return value.takeIf{it.length<=12}
    val separator=if(english)"," else "[.]"
    if(!Regex("[0-9]{1,3}($separator[0-9]{3}){1,3}").matches(value))return null
    return value.filter{it in '0'..'9'}
}

@Composable internal fun GarageEditor(session:Session,model:LabModel,book:Ledger,p:VehicleProfile,
    visit:GarageVisit,w:Float,h:Float,mat:Color,blue:Color,up:()->Unit) {
    val s=style
    val reduced=LocalReducedMotion.current
    val original=book.vehicleBalance(p.id)
    val initial=original.toString()
    val key=remember{UUID.randomUUID().toString()}
    var field by rememberReading("garage-price-"+p.id){mutableStateOf(TextFieldValue(initial,TextRange(initial.length)))}
    var replace by rememberReading("garage-replace-"+p.id){mutableStateOf(true)}
    var invalid by remember{mutableStateOf(false)}
    val value=field.text.toLongOrNull()
    val valid=value!=null && value in 0..ACCOUNT_INPUT_LIMIT && value!=original && !session.saving && !invalid && !s.masked
    TrackPageChoices(field.text)
    val n=value?:0L
    fun set(raw:String,caret:Int=raw.length,reset:Boolean=false) {
        if(session.saving)return
        val clean=raw.trimStart('0').ifEmpty{if(raw.isEmpty())"" else "0"}
        invalid=clean.length>12
        if(invalid)return
        replace=reset
        field=TextFieldValue(clean,TextRange((caret-raw.length+clean.length).coerceIn(0,clean.length)))
    }
    fun type(k:String) {
        val delete=k=="del"
        val all=replace && !delete && field.selection.collapsed
        val a=if(all)0 else (field.selection.min-if(delete && field.selection.collapsed)1 else 0).coerceAtLeast(0)
        val b=if(all)field.text.length else field.selection.max
        val insert=if(delete)"" else k
        set(field.text.replaceRange(a,b,insert),a+insert.length)
    }
    val pad=(w*.05f).dp
    val compact=h<=790
    val rowH=(h*.061f).coerceIn(42f,56f)
    val projection=remember(n,p.method,book.asOf){vehicleValue(VehicleAnchor(book.asOf,n,p.method,true),book.asOf.plusYears(1))}
    val reveal=remember{Animatable(if(reduced)1f else 0f)}
    LaunchedEffect(reduced){if(reduced)reveal.snapTo(1f)else reveal.animateTo(1f,tween(Motion.ChoiceDuration,easing=garageEase))}
    Box(Modifier.fillMaxSize(),Alignment.BottomCenter) {
        Box(Modifier.fillMaxSize().testTag("backdrop").pointerInput(session.saving){detectTapGestures{if(!session.saving)up()}})
        Column(Modifier.fillMaxWidth().graphicsLayer{translationY=60.dp.toPx()*(1-reveal.value);alpha=reveal.value}
            .garageSheet(mat,true)
            .padding(horizontal=pad).verticalScroll(rememberScrollState()).padding(top=if(compact)9.dp else 14.dp,bottom=20.dp),
            horizontalAlignment=Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("sheet-handle")
                .pointerInput(session.saving){
                    var distance=0f
                    detectVerticalDragGestures(onDragStart={distance=0f},
                        onDragEnd={if(!session.saving && distance>64.dp.toPx())up()}){_,dy->distance+=dy}
                },
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween) {
                GarageRound(R.drawable.garage_undo_2,s("Gunakan nilai awal","Restore value"),
                    Modifier.testTag("garage-reset"),diameter=38,ink=pigment("#E0E2E7"),face=enamel.copy(.055f),iconDp=18,shine=.11f,shift=-5f,enabled=!session.saving){set(initial,reset=true)}
                Column(Modifier.weight(1f),horizontalAlignment=Alignment.CenterHorizontally){
                    GarageLabel(s("Sesuaikan nilai","Adjust value"),16f,weight=650,lines=2,spacing=-.025f)
                    GarageLabel(book.vehicleAccount(p.id).name+"  ·  "+s.day(book.asOf)+" "+book.asOf.year,11f,Modifier.padding(top=5.dp),mist)
                }
                GarageRound(R.drawable.garage_x,s("Tutup","Close"),Modifier.testTag("close"),diameter=38,ink=pigment("#E0E2E7"),face=enamel.copy(.055f),iconDp=18,shine=.11f,shift=5f,enabled=!session.saving,click=up)
            }
            if(s.masked) {
                Action(s("Tampilkan nilai","Reveal value"),Modifier.fillMaxWidth()){model.update{copy(walletHidden=false)}}
                return@Column
            }
            val grouping=remember(s.english){RupiahGrouping(if(s.english)',' else '.')}
            val formatted=grouping.filter(AnnotatedString(field.text)).text
            val roll=rememberDigitRoll(formatted.text,!reduced,editing=true,wheel=true)
            val scale=LocalDensity.current.fontScale
            val textSize=min(w*.1165f,w*.89f/(scale*(max(1,field.text.length)*.65f+formatted.text.count{!it.isDigit()}*.32f+1.4f)))
            val type=TextStyle(color=snow,fontFamily=garageNumbers,fontWeight=FontWeight(575),fontSize=textSize.sp,
                letterSpacing=(-.055).em,fontFeatureSettings="tnum")
            val width=rememberTextMeasurer().measure(formatted,style=type,maxLines=1).size.width
            val desc=s("Nilai baru dalam rupiah","New value in rupiah")
            Row(Modifier.fillMaxWidth().heightIn(min=if(compact)59.dp else 76.dp).offset(y=if(compact)0.dp else 4.dp),verticalAlignment=Alignment.CenterVertically,
                horizontalArrangement=Arrangement.Center) {
                GarageLabel("Rp ",textSize*.6f,weight=575,numeric=true)
                BasicTextField(field,{next->
                    val clean=garageDigits(next.text,s.english)
                    invalid=clean==null
                    if(clean!=null) {
                        replace=false
                        field=if(next.text==clean)next else TextFieldValue(clean,TextRange(clean.length))
                    }
                },Modifier.width(with(LocalDensity.current){width.toDp()+5.dp}.coerceAtLeast(28.dp))
                    .testTag("vehicle-override-amount").semantics{contentDescription=desc}
                    .pointerInput(Unit){awaitEachGesture{awaitFirstDown(false,PointerEventPass.Initial);replace=false}}
                    .then(roll.paint),enabled=!session.saving,singleLine=true,textStyle=type,cursorBrush=SolidColor(snow),
                    visualTransformation=grouping,onTextLayout={roll.layout=it},
                    keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number,showKeyboardOnFocus=false))
            }
            val d=n-original
            val hint=when{
                invalid->s("Rupiah bulat, maksimal 12 digit","Whole rupiah, up to 12 digits")
                value==null->s("Masukkan nilai baru","Enter a value")
                d==0L->s("Nilai saat ini","Current value")
                else->(if(d>0)s("Naik ","Up ")else s("Turun ","Down "))+s.money(abs(d))+s(" dari "," from ")+s.money(original)
            }
            GarageLabel(hint,12f,Modifier.testTag("vehicle-delta").semantics{liveRegion=LiveRegionMode.Polite},
                if(invalid || d<0)s.red else if(d>0)s.green else mist,lines=3)
            Spacer(Modifier.height(if(compact)9.dp else 16.dp))
            Row(Modifier.height(49.dp),verticalAlignment=Alignment.CenterVertically) {
                GarageRound(R.drawable.garage_minus,s("Kurangi seratus ribu","Subtract 100,000"),diameter=38,shift=-4f,enabled=n>=100000){
                    set((n-100000).toString())
                }
                var dragging by remember{mutableStateOf(false)}
                val latest by rememberUpdatedState(n)
                val scaleLabel=s("Ubah nilai per seratus ribu","Change by 100,000")
                Canvas(Modifier.weight(1f).height(49.dp).testTag("garage-ruler").semantics{
                    contentDescription=scaleLabel
                    stateDescription=s.money(n)
                    customActions=listOf(CustomAccessibilityAction("+100.000"){set((n+100000).coerceAtMost(ACCOUNT_INPUT_LIMIT).toString());true},
                        CustomAccessibilityAction("−100.000"){set((n-100000).coerceAtLeast(0).toString());true})
                }.onKeyEvent { event->
                    if(event.type!=KeyEventType.KeyDown||session.saving)false else when(event.key) {
                        Key.DirectionLeft,Key.DirectionDown -> {set((n-100000).coerceAtLeast(0).toString());true}
                        Key.DirectionRight,Key.DirectionUp -> {set((n+100000).coerceAtMost(ACCOUNT_INPUT_LIMIT).toString());true}
                        else -> false
                    }
                }.focusable().pointerInput(session.saving){
                    if(session.saving)return@pointerInput
                    awaitEachGesture {
                        val down=awaitFirstDown(false)
                        val start=latest
                        try { while(true) {
                            val c=awaitPointerEvent().changes.firstOrNull{it.id==down.id}?:break
                            if(!c.pressed || c.isConsumed)break
                            val steps=((down.position.x-c.position.x)/9.dp.toPx()).roundToInt()
                            if(abs(down.position.x-c.position.x)>4.dp.toPx()){dragging=true;c.consume()}
                            val adjusted=(start+steps*100000L).coerceIn(0,ACCOUNT_INPUT_LIMIT)
                            if(latest!=adjusted)set(adjusted.toString())
                        }} finally { dragging=false }
                    }
                }) {
                    val step=9.dp.toPx()
                    val offset=((n%500000L)/100000f)
                    for(i in -30..30) {
                        val x=center.x+(i-offset)*step
                        if(x !in 0f..size.width)continue
                        val r=(if(i%5==0)13f else 6.5f).dp.toPx()
                        drawLine((if(i%5==0)pigment("#B6BAC1")else pigment("#676D77")).copy(((1-abs(x-center.x)/center.x)/.3f).coerceIn(0f,1f)),Offset(x,center.y-r),Offset(x,center.y+r),2.dp.toPx(),StrokeCap.Round)
                    }
                    val radius=13.dp.toPx()
                    val glow=Brush.radialGradient(0f to blue.copy(.245f),.5f to blue.copy(.115f),
                        1f to blue.copy(0f),center=center,radius=radius)
                    withTransform({scale(1f,1.95f,center)}) { drawCircle(glow,radius,center) }
                    drawLine(if(dragging)enamel else blue,Offset(center.x,5.5.dp.toPx()),Offset(center.x,size.height-5.5.dp.toPx()),3.dp.toPx(),StrokeCap.Round)
                }
                GarageRound(R.drawable.garage_plus,s("Tambah seratus ribu","Add 100,000"),diameter=38,shift=4f,enabled=n<=ACCOUNT_INPUT_LIMIT-100000){
                    set((n+100000).toString())
                }
            }
            val forecast=when {
                value==null->""
                p.method.preset==VehiclePreset.Manual->s("Penilaian manual","Manual valuation")
                else->s("Proyeksi 1 tahun ","1-year projection ")+s.money(projection)
            }
            Box(Modifier.heightIn(min=if(compact)32.dp else 48.dp).offset(y=(-2).dp),Alignment.Center){
                GarageLabel(s("Kas tetap","Cash unchanged")+"    ·    "+forecast,11.5f,color=mist,lines=2)
            }
            Column(Modifier.fillMaxWidth().background(pigment("#0D0E10"),RoundedCornerShape(24.dp)).padding(7.dp),
                verticalArrangement=Arrangement.spacedBy(6.dp)) {
                listOf("1","2","3","4","5","6","7","8","9","000","0","del").chunked(3).forEach{keys->
                    Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        keys.forEach{k->
                            val resetLabel=s("Hapus digit","Delete digit")
                            val pressure=remember{MutableInteractionSource()}
                            val pressed by pressure.collectIsPressedAsState()
                            val depth by animateFloatAsState(if(pressed)1f else 0f,if(reduced)snap()else tween(Motion.PressDuration),label="Key")
                            Box(Modifier.weight(1f).heightIn(min=rowH.dp).garageKey(mat,k=="000"||k=="del",pressed,depth)
                                .testTag("garage-key-$k").semantics{if(k=="del")contentDescription=resetLabel}
                                .motionClick(pressure,!session.saving){type(k)},Alignment.Center){
                                if(k=="del")GarageIcon(R.drawable.garage_delete,blue,23)
                                else GarageLabel(k,if(k=="000")17f else 23f,color=if(k=="000")blue else snow,numeric=true)
                            }
                        }
                    }
                }
            }
            session.vehicleIssue?.let{GarageLabel(s.vehicleError(it),13f,color=s.red,lines=3)}
            Spacer(Modifier.height(if(compact)10.dp else 17.dp))
            Box(Modifier.fillMaxWidth().heightIn(min=54.dp).background(enamel.copy(if(valid)1f else .42f),CircleShape)
                .testTag("vehicle-override-save").motionClick(valid){
                    model.applyVehicle(VehicleChange.Override(p.id,n,key)){visit.undo=it}
                },Alignment.Center){
                GarageLabel(s("Simpan nilai","Save value"),15f,color=carbon,weight=730,spacing=-.013f)
            }
        }
    }
}
