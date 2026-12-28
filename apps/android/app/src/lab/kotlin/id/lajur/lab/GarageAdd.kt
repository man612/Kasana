package id.lajur.lab

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.*
import id.lajur.mobile.RupiahGrouping
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.launch

internal data class GarageDraft(
    val name:String,val make:String,val model:String,val year:String,val type:VehicleType,
    val cost:String,val date:LocalDate,val current:String,val photo:Bitmap?
)

@Composable internal fun GarageAdd(session:Session,book:Ledger,model:LabModel,full:(GarageDraft)->Unit,up:()->Unit){
    val s=style
    val entry=garageTime(335)
    val pull=rememberGaragePull()
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val id=remember{UUID.randomUUID().toString()}
    var name by rememberReading("quick.name"){mutableStateOf("")}
    var makeModel by rememberReading("quick.model"){mutableStateOf("")}
    var year by rememberReading("quick.year"){mutableStateOf("")}
    var price by rememberReading("quick.price"){mutableStateOf("")}
    var now by rememberReading("quick.now"){mutableStateOf("")}
    var type by rememberReading("quick.type"){mutableStateOf(VehicleType.Motorcycle)}
    var date by rememberReading("quick.date"){mutableStateOf(book.asOf)}
    var photo by remember{mutableStateOf<Bitmap?>(null)}
    var busy by remember{mutableStateOf(false)}
    var invalidMoney by remember{mutableStateOf(setOf<String>())}
    var error by remember{mutableStateOf("")}
    TrackPageChoices(name,makeModel,year,price,now,type,date,photo!=null)
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null)scope.launch{
            busy=true
            val image=readGaragePhoto(context,uri)
            if(image!=null){photo=image;error=""}else error=s("Foto gagal dibaca.","Could not open photo.")
            busy=false
        }
    }
    val raw=makeModel.trim().replace(Regex("\\s+")," ")
    val make=raw.substringBefore(" ")
    val series=raw.substringAfter(" ","")
    val draft=GarageDraft(name,make,series,year,type,price,date,now,photo)
    val groups=listOf(
        Triple(VehicleType.Motorcycle,R.drawable.garage_type_motorbike,s("Motor","Motorcycle")),
        Triple(VehicleType.Sedan,R.drawable.garage_type_car_front,s("Mobil","Car")),
        Triple(VehicleType.Bicycle,R.drawable.garage_type_bike,s("Sepeda","Bicycle")),
        Triple(VehicleType.Truck,R.drawable.garage_type_truck,s("Truk","Truck")),
        Triple(VehicleType.Boat,R.drawable.garage_type_sailboat,s("Perahu","Boat")),
        Triple(VehicleType.Plane,R.drawable.garage_type_plane,s("Pesawat","Aircraft"))
    )
    val grouping=remember(s.english){RupiahGrouping(if(s.english)',' else '.')}
    @Composable fun input(label:String,value:String,hint:String,tag:String,amount:Boolean=false,number:Boolean=false,
                          big:Boolean=false,change:(String)->Unit){
        val ink=TextStyle(color=snow,fontFamily=garageSans,fontSize=if(big)20.sp else 13.sp,
            textAlign=if(big)TextAlign.Start else TextAlign.End,fontWeight=if(big)FontWeight(650)else FontWeight.Medium)
        Row(Modifier.fillMaxWidth().heightIn(min=52.dp),verticalAlignment=Alignment.CenterVertically){
            if(!big)GarageLabel(label,14f,Modifier.weight(.43f),mist,lines=2)
            BasicTextField(value,{next->
                if(amount){
                    val clean=garageDigits(next,s.english)
                    if(clean==null){invalidMoney=invalidMoney+tag}
                    else {invalidMoney=invalidMoney-tag;error="";change(clean)}
                }else {error="";change(next)}
            },Modifier.weight(if(big)1f else .57f).garageFocus(tag in invalidMoney).testTag(tag).semantics{contentDescription=label},textStyle=ink,
                enabled=!session.saving,singleLine=true,cursorBrush=SolidColor(snow),
                keyboardOptions=KeyboardOptions(keyboardType=if(amount||number)KeyboardType.Number else KeyboardType.Text),
                visualTransformation=if(amount)grouping else VisualTransformation.None,
                decorationBox={inner->
                    Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=if(big)Arrangement.Start else Arrangement.End){
                        if(amount&&value.isNotEmpty())GarageLabel("Rp",13f)
                        Box(Modifier.weight(1f,!amount || value.isEmpty()),if(big)Alignment.CenterStart else Alignment.CenterEnd){
                            if(value.isEmpty())GarageLabel(hint,if(big)20f else 12.5f,color=mist.copy(.82f),weight=if(big)650 else 500,lines=2)
                            inner()
                        }
                    }
                })
        }
    }
    Box(Modifier.fillMaxSize(),Alignment.BottomCenter){
        Box(Modifier.fillMaxSize().graphicsLayer{alpha=entry.value.garagePhase(220)*(1f-pull.pixels/size.height.coerceAtLeast(1f)).coerceIn(.15f,1f)}.background(pigment("#030406").copy(.53f)).pointerInput(session.saving){detectTapGestures{if(!session.saving)up()}})
        Column(Modifier.fillMaxWidth().graphicsLayer{
            val t=entry.value.garagePhase(335);alpha=.4f+.6f*t;translationY=32.dp.toPx()*(1-t)+pull.pixels
        }.garageSheet(pigment("#284261"),false).pointerInput(Unit){detectTapGestures{}}
            .verticalScroll(rememberScrollState()).padding(horizontal=22.dp).padding(top=8.5.dp,bottom=20.dp)){
            Row(Modifier.testTag("quick-handle").garageHandle(pull,!session.saving,guarded=true,close=up),verticalAlignment=Alignment.CenterVertically){
                GarageLabel(s("Tambah kendaraan","Add vehicle"),19f,Modifier.weight(1f),weight=730,lines=2,spacing=-.034f)
                GarageRound(R.drawable.garage_x,s("Tutup","Close"),Modifier.testTag("close"),diameter=35,shift=6.5f,enabled=!session.saving,click=up)
            }
            Spacer(Modifier.height(13.5.dp))
            Row(verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.size(54.dp).garageChange(photo!=null).background(enamel.copy(.051f),CircleShape).border(1.dp,enamel.copy(.145f),CircleShape)
                    .semantics{contentDescription=s("Foto kendaraan","Vehicle photo")}.motionClick(!busy && !session.saving){
                        if(photo!=null)photo=null else camera.launch("image/*")
                    },Alignment.Center){
                    val image=photo
                    if(image==null)GarageIcon(R.drawable.garage_camera,snow,23)
                    else Image(image.asImageBitmap(),null,Modifier.fillMaxSize().clip(CircleShape),contentScale=ContentScale.Crop)
                    Box(Modifier.align(Alignment.BottomEnd).offset(x=2.dp).size(18.dp).background(enamel,CircleShape),Alignment.Center){
                        GarageIcon(if(image==null)R.drawable.garage_plus else R.drawable.garage_x,graphite,14)
                    }
                }
                Spacer(Modifier.width(16.dp))
                input(s("Nama","Name"),name,s("Nama kendaraan","Vehicle name"),"quick-name",big=true){name=it.take(200)}
            }
            Row(Modifier.fillMaxWidth().padding(top=20.dp,bottom=16.dp).horizontalScroll(rememberScrollState()),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                groups.forEach{(kind,icon,label)->
                    val on=kind==type
                    val pop=garageTime(160,on)
                    val fill by garageColor(if(on)enamel else pigment("#212124"))
                    val glyph by garageColor(if(on)carbon else pigment("#B7B8BC"))
                    Column(Modifier.widthIn(min=57.4.dp).testTag("quick-"+kind.key).semantics{selected=on}
                        .motionClick(role=Role.RadioButton){type=kind},horizontalAlignment=Alignment.CenterHorizontally){
                        Box(Modifier.size(43.dp).graphicsLayer{scaleX=if(on).88f+.12f*pop.value.garagePhase(160)else 1f;scaleY=scaleX}
                            .garageFace(fill,.07f),Alignment.Center){
                            GarageIcon(icon,glyph,22)
                        }
                        GarageLabel(label,11f,Modifier.padding(top=6.dp),if(on)snow else mist)
                    }
                }
            }
            input(s("Merek dan model","Make and model"),makeModel,s("Contoh, Honda Vario","E.g. Honda Vario"),"quick-model"){makeModel=it.take(160)}
            input(s("Tahun kendaraan","Year"),year,(book.asOf.year-2).toString(),"quick-year",number=true){year=it.filter(Char::isDigit).take(4)}
            Box(Modifier.padding(vertical=4.dp).height(1.dp).fillMaxWidth().background(snow.copy(.08f)))
            input(s("Harga beli","Purchase price"),price,"Rp0","quick-price",amount=true){price=it}
            Row(Modifier.heightIn(min=52.dp).fillMaxWidth().testTag("quick-date").motionClick{
                val zone=java.time.ZoneId.systemDefault()
                android.app.DatePickerDialog(context,{_,y,m,d->date=LocalDate.of(y,m+1,d)},date.year,date.monthValue-1,date.dayOfMonth).apply{
                    datePicker.maxDate=book.asOf.atStartOfDay(zone).toInstant().toEpochMilli()
                    datePicker.minDate=LocalDate.of(1900,1,1).atStartOfDay(zone).toInstant().toEpochMilli()
                }.show()
            },verticalAlignment=Alignment.CenterVertically){
                GarageLabel(s("Tanggal beli","Purchase date"),14f,Modifier.weight(1f),mist)
                GarageLabel(s.vehicleDate(date),13f,Modifier.garageChange(date),weight=650)
                GarageIcon(R.drawable.garage_calendar_days,snow,16,Modifier.padding(start=7.dp))
            }
            input(s("Nilai saat ini","Current value"),now,s("Sama dengan harga beli","Same as purchase"),"quick-value",amount=true){now=it}
            val issue=if(invalidMoney.isNotEmpty())s("Gunakan rupiah bulat hingga 12 digit.","Enter up to 12 whole digits.") else session.vehicleIssue?.let{s.vehicleError(it)}?:error
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp),verticalAlignment=Alignment.CenterVertically){
                GarageLabel(issue.ifEmpty{s("Nilai manual. Kas tetap.","Manual value. Cash unchanged.")},12f,Modifier.weight(1f).garageChange(issue),
                    if(issue.isEmpty())mist else s.red,lines=3)
                GarageLabel(s("Form lengkap","Full form"),12f,Modifier.testTag("quick-full").motionClick(!busy&&!session.saving){full(draft)}
                    .padding(vertical=16.dp),blues[0],650)
            }
            val canSave=!busy&&!session.saving&&invalidMoney.isEmpty()
            val face by garageColor(if(canSave)enamel else pigment("#41434A"))
            val text by garageColor(if(canSave)carbon else snow)
            Box(Modifier.fillMaxWidth().heightIn(min=54.dp).background(face,GarageCapsule)
                .testTag("quick-save").motionClick(canSave) {
                    val cost=price.toLongOrNull()
                    val y=year.toIntOrNull()
                    when{
                        name.isBlank() || series.isBlank() || series.length>100 || make.length>100 ->
                            error=s("Isi nama, merek dan model kendaraan.","Enter a name, make and model.")
                        y==null||y !in 1900..book.asOf.year+1->error=s("Periksa tahun kendaraan.","Check the vehicle year.")
                        cost==null||cost<=0->error=s("Masukkan harga beli.","Enter purchase price.")
                        else->model.applyVehicle(VehicleChange.Save(id,name,make,series,"",y,"",null,cost,date,
                            VehicleMethod(type,VehiclePreset.Manual),true),now.toLongOrNull(),photo)
                    }
                },Alignment.Center){GarageLabel(s("Simpan kendaraan","Save vehicle"),15f,color=text,weight=730,spacing=-.013f)}
        }
    }
}
