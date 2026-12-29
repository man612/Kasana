package id.lajur.lab

import id.lajur.mobile.FormVariant
import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import lajur.motion.Cue
import lajur.motion.pose
import java.time.LocalDate
import java.util.UUID
import kotlinx.coroutines.launch

// Keep exact make/model boundaries on edits. Compound makes can also be entered
// directly in the compact field as "Land Rover / Defender".
internal fun garageMakeModel(input:String):Pair<String,String> {
    val text=input.trim().replace(Regex("\\s+")," ")
    val split=if('/' in text)"/" else " "
    return text.substringBefore(split).trim() to text.substringAfter(split,"").trim()
}

private fun garageModelText(make:String,series:String)=when{
    series.isEmpty()->make
    ' ' in make->"$make / $series"
    else->"$make $series"
}

@Composable internal fun GarageVehicleForm(
    session:Session,book:Ledger,model:LabModel,vehicle:VehicleProfile?,up:()->Unit,eye:()->Unit,identityOnly:Boolean=false
) {
    val s=style
    val creating=vehicle==null
    val account=vehicle?.let{book.vehicleAccount(it.id)}
    val compact=creating && book.catalog.vehicles.isNotEmpty()
    val id=rememberReading("vehicle.id",vehicle?.id){mutableStateOf(vehicle?.id?:UUID.randomUUID().toString())}.value
    var expanded by rememberReading("vehicle.details",id){mutableStateOf(!compact)}
    var name by rememberReading("vehicle.name",id){mutableStateOf(account?.name.orEmpty())}
    var make by rememberReading("vehicle.make",id){mutableStateOf(vehicle?.make.orEmpty())}
    var series by rememberReading("vehicle.model",id){mutableStateOf(vehicle?.model.orEmpty())}
    var combined by rememberReading("vehicle.combined",id){mutableStateOf(if(creating)"" else garageModelText(make,series))}
    var trim by rememberReading("vehicle.trim",id){mutableStateOf(vehicle?.trim.orEmpty())}
    var year by rememberReading("vehicle.year",id){mutableStateOf(if(compact)"" else (vehicle?.year?:book.asOf.year).toString())}
    var plate by rememberReading("vehicle.plate",id){mutableStateOf(vehicle?.plate.orEmpty())}
    var mileage by rememberReading("vehicle.mileage",id){mutableStateOf(vehicle?.mileage?.toString().orEmpty())}
    var price by rememberReading("vehicle.price",id){mutableStateOf(vehicle?.purchasePrice?.toString().orEmpty())}
    var now by rememberReading("vehicle.now",id){mutableStateOf("")}
    var date by rememberReading("vehicle.date",id){mutableStateOf(vehicle?.purchaseDate?:book.asOf)}
    var type by rememberReading("vehicle.type",id){mutableStateOf(vehicle?.method?.type?:VehicleType.Motorcycle)}
    var preset by rememberReading("vehicle.preset",id){mutableStateOf(vehicle?.method?.preset?:VehiclePreset.Manual)}
    var rate by rememberReading("vehicle.rate",id){mutableStateOf(vehicle?.method?.rate?.toString().orEmpty())}
    var floor by rememberReading("vehicle.floor",id){mutableStateOf((vehicle?.method?.floor?:10.0).toString())}
    val originalPhoto=model.garageMedia.photos[id]
    var photo by remember(id){mutableStateOf<Bitmap?>(originalPhoto)}
    var busy by remember(id){mutableStateOf(false)}
    var failed by remember(id){mutableStateOf(false)}
    val context=LocalContext.current
    val scope=rememberCoroutineScope()
    val camera=rememberLauncherForActivityResult(ActivityResultContracts.GetContent()){uri->
        if(uri!=null)scope.launch{
            busy=true
            val image=readGaragePhoto(context,uri)
            if(image!=null)photo=image
            failed=image==null
            busy=false
        }
    }
    TrackPageChoices(name,make,series,year,trim,plate,mileage,price,date,now,type,preset,rate,floor,photo!==originalPhoto)
    val picker=rememberFormPicker()
    val section=picker.value
    val focus=LocalFocusManager.current
    val pull=rememberGaragePull(section)
    val entry=garageTime(Motion.ReleaseDuration)
    val scroll=rememberScrollState()
    val editing=!session.saving
    fun display(next:String?){
        focus.clearFocus()
        picker.value=next
    }
    fun close(){ if(editing){if(section!=null)display(null) else up()} }
    fun choose(next:VehicleType){
        if(next!=type){
            type=next
            preset=if(compact && !expanded)VehiclePreset.Manual else next.defaultPreset()
            rate=""
        }
        display(null)
    }
    val y=year.toIntOrNull()?.takeIf{it in 1900..(book.asOf.year+1)}
    val km=mileage.toIntOrNull()?.takeIf{it in 0..10_000_000}
    val cost=price.toLongOrNull()?.takeIf{it in 1..ACCOUNT_INPUT_LIMIT}
    val current=now.toLongOrNull()?.takeIf{it in 0..ACCOUNT_INPUT_LIMIT}
    val f=if(preset==VehiclePreset.Manual)vehicle?.method?.floor?:10.0 else floor.replace(',','.').toDoubleOrNull()
    val r=if(preset.hasRate)rate.replace(',','.').toDoubleOrNull() else null
    val method=f?.let{VehicleMethod(type,preset,r,it)}?.takeIf{it.valid}
    val estimate=remember(vehicle,book,date,cost,method){
        if(vehicle!=null)book.vehicleBalance(vehicle.id)
        else if(cost!=null && method!=null)vehicleValue(VehicleAnchor(date,cost,method),book.asOf) else null
    }
    var invalid by rememberReading("vehicle.invalid",id){mutableStateOf(setOf<String>())}
    val identity=name.isNotBlank() && make.trim().length in 1..100 && series.trim().length in 1..100
    val changed=creating || name!=account?.name || make!=vehicle?.make || series!=vehicle?.model ||
        trim!=vehicle?.trim || plate!=vehicle?.plate || y!=vehicle?.year || km!=vehicle?.mileage ||
        method!=vehicle?.method || photo!==originalPhoto
    val valid=editing && !busy && changed && identity && y!=null && (mileage.isBlank()||km!=null) &&
        cost!=null && method!=null && (now.isBlank()||current!=null) && invalid.isEmpty()
    val moneyError=s("Gunakan rupiah bulat hingga 12 digit.","Enter up to 12 whole digits.")
    val percentError=s("Masukkan 0 hingga 100%.","Enter 0 to 100%.")
    fun tag(short:String,long:String=short)=if(expanded)"vehicle-$long" else "quick-$short"
    fun checkAmount(field:String,bad:Boolean){invalid=if(bad)invalid+field else invalid-field}
    var reviewing by remember(id){mutableStateOf(false)}
    fun save(){
        if(!valid)return
        reviewing=false
        focus.clearFocus()
        model.applyVehicle(VehicleChange.Save(id,name,make,series,trim,requireNotNull(y),plate,km,
            requireNotNull(cost),date,requireNotNull(method),creating),current,photo,replacePhoto=photo!==originalPhoto)
    }
    val title=if(creating)s("Tambah kendaraan","Add vehicle") else s("Edit kendaraan","Edit vehicle")
    val image=photo?.asImageBitmap()?:vehicle?.takeIf{originalPhoto==null}?.let{garageImage(model.garageMedia,it)}
    val modelIssue=if((combined.isNotEmpty()||identityOnly)&&(make.isBlank()||series.isBlank()||make.length>100||series.length>100))
        s("Isi merek dan model.","Enter make and model.")else null
    val yearIssue=if(y==null && (expanded||year.isNotEmpty()))s("Isi ","Enter ")+"1900–"+(book.asOf.year+1)+"." else null
    val mileageIssue=if(mileage.isNotEmpty()&&km==null)s("Maks. 10.000.000 km.","Maximum 10,000,000 km.")else null
    fun updateModel(input:String){
        combined=input.take(203)
        val parts=garageMakeModel(combined)
        make=parts.first
        series=parts.second
    }
    @Composable fun action(){
        session.vehicleIssue?.let{GarageLabel(s.vehicleError(it),13f,Modifier.semantics{liveRegion=LiveRegionMode.Polite},garageError,lines=3)}
        GarageAction(when {
            busy->s("Memuat foto…","Loading photo…")
            session.saving->s("Menyimpan…","Saving…")
            creating->s("Simpan kendaraan","Save vehicle")
            else->s("Simpan perubahan","Save changes")
        },tag("save"),R.drawable.garage_check,valid && section==null,click=::save)
    }
    val header=Modifier.testTag("quick-handle").garageHandle(pull,editing,guarded=true,close=::close)
    val movement=Modifier.graphicsLayer{
        val pose=Cue.Panel.pose(entry.value/Motion.ReleaseDuration)
        alpha=pose.opacity
        translationY=pose.yDp*density+pull.pixels
    }
    BoxWithConstraints(Modifier.fillMaxSize(),Alignment.BottomCenter) {
        val short=maxHeight<470.dp
        val narrow=maxWidth<360.dp
        val side=if(narrow)16.dp else 20.dp
        val calendar=section=="date"
        val dropdown=section=="preset"
        val types=section=="type"
        Box(Modifier.fillMaxSize().graphicsLayer{
            alpha=entry.value.garagePhase(Motion.Scrim)*(1f-pull.pixels/size.height.coerceAtLeast(1f)).coerceIn(.15f,1f)
        }.background(popupShade.copy(.28f)).pointerInput(section,editing){detectTapGestures{close()}})
        if(identityOnly){
            Box(movement.pointerInput(Unit){detectTapGestures{}}){
                GarageIdentity(header,image,name,combined,year,mileage,modelIssue,yearIssue,mileageIssue,
                    ::close,{name=it.take(200)},::updateModel,{year=it},{mileage=it}){action()}
            }
            return@BoxWithConstraints
        }
        val typeTitle=s("Jenis kendaraan","Vehicle type")
        val dateTitle=s("Tanggal beli","Purchase date")
        val methodTitle=s("Metode nilai","Valuation method")
        LocalLajurUi.current.Form(FormVariant.Vehicle, movement.fillMaxSize().background(garageFormBase)
            .then(if(reviewing)Modifier.garageBackdrop().clearAndSetSemantics{} else Modifier)
            .pointerInput(Unit){detectTapGestures{focus.clearFocus()}}
            .padding(horizontal=side).padding(bottom=if(short)6.dp else 16.dp), 0.dp, header = {
            GarageFormHeader(when{
                calendar->dateTitle
                types->typeTitle
                dropdown->methodTitle
                else->title
            },header,short || narrow,::close)
        }, body = {
            // A picker owns its viewport. Returning to the draft restores its original scroll position.
            val bodyScroll=if(section!=null)key(section){rememberScrollState()} else scroll
            Column(Modifier.weight(1f).verticalScroll(bodyScroll).garageCue(if(dropdown || types)Cue.Menu else Cue.Page,section)){
                if(types){
                    GarageTypePicker(type,::choose)
                }else if(calendar){
                    val reveal=garageTime(Motion.VehicleReturnDuration,date)
                    Column(Modifier.graphicsLayer{
                        val t=reveal.value.garagePhase(Motion.VehicleReturnDuration)
                        alpha=t
                        translationY=10.dp.toPx()*(1f-t)
                    }.padding(vertical=LajurSpacing.related)){
                        GarageCalendar(date,book.asOf,"vehicle-date"){date=it;display(null)}
                    }
                }else if(dropdown){
                    GaragePresets(type,preset){preset=it;display(null)}
                }else{
                    Row(verticalAlignment=Alignment.CenterVertically){
                        Box(Modifier.size(60.dp).garageCue(Cue.Icon,image!=null).garageFace(enamel.copy(.06f),.15f)
                            .testTag("vehicle-new-photo").semantics{
                                contentDescription=if(photo==null)s("Pilih foto sesi","Select session photo")else s("Hapus foto sesi","Remove session photo")
                            }.motionClick(!busy && editing){if(photo!=null)photo=null else camera.launch("image/*")},Alignment.Center){
                            if(busy)GaragePhotoLoading() else if(image==null)GarageIcon(R.drawable.garage_camera,snow,22)
                            else Image(image,null,Modifier.size(58.dp).clip(CircleShape))
                            Box(Modifier.align(Alignment.BottomEnd).size(19.dp).garageCue(Cue.Badge,photo!=null).background(enamel,CircleShape),Alignment.Center){
                                GarageIcon(when{photo!=null->R.drawable.garage_x;image!=null->R.drawable.garage_camera;else->R.drawable.garage_plus},carbon,12)
                            }
                        }
                        Spacer(Modifier.width(LajurSpacing.inset))
                        Column(Modifier.weight(1f)){
                            GarageLabel(s("Nama kendaraan","Vehicle name"),13f,color=mist,weight=550,lines=2)
                            GarageLine(s("Nama","Name"),name,s("Mis. Motor pagi","E.g. City ride"),tag("name"),big=true,limit=200,
                                issue=if(name.isBlank() && (name.isNotEmpty()||!creating))s("Isi nama kendaraan.","Enter a name.")else null){name=it}
                        }
                    }
                    if(failed)GarageLabel(s("Foto gagal dibaca.","Could not open photo."),13f,color=garageError)
                    if(!expanded)GarageKinds(type,::choose)
                    Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget),verticalAlignment=Alignment.CenterVertically){
                        GarageLabel(s("Identitas","Details"),16f,Modifier.weight(1f).semantics{heading()},weight=650,lines=2)
                        if(compact)Box(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("quick-full").disclosureState(expanded,s).motionClick{
                            if(expanded)combined=garageModelText(make,series)
                            expanded=!expanded
                        },Alignment.Center){
                            GarageLabel(if(expanded)s("Ringkas","Collapse")else s("Rincian tambahan","More details"),13f,
                                Modifier.garageCue(Cue.Status,expanded),pigment("#A3D4FF"),650,lines=2)
                        }
                    }
                    GarageFormCard(Modifier.garageCue(Cue.Reveal,expanded)) {
                        if(expanded){
                            GarageMenuRow(typeTitle,s.vehicleType(type),"vehicle-type",false){display("type")}
                            GarageHairline()
                            GarageLine(s("Merek","Make"),make,s("Merek kendaraan","Vehicle make"),"vehicle-make"){make=it}
                            GarageHairline()
                            GarageLine(s("Model","Model"),series,s("Model kendaraan","Vehicle model"),"vehicle-model"){series=it}
                        }else GarageLine(s("Merek dan model","Make and model"),combined,s("Mis. Honda Vario","E.g. Honda Vario"),"quick-model",limit=203,
                            issue=modelIssue,change=::updateModel)
                        GarageHairline()
                        GarageLine(s("Tahun","Year"),year,book.asOf.year.toString(),tag("year"),
                            keyboard=KeyboardType.Number,limit=4,issue=yearIssue){year=it.filter(Char::isDigit)}
                        if(expanded || mileageIssue!=null){
                            GarageHairline()
                            GarageLine(s("Varian","Trim"),trim,s("Opsional","Optional"),"vehicle-trim"){trim=it}
                            GarageHairline()
                            GarageLine(s("Pelat nomor","Plate"),plate,s("Opsional","Optional"),"vehicle-plate",limit=32){plate=it}
                            GarageHairline()
                            GarageLine(s("Odometer (km)","Mileage (km)"),mileage,s("Opsional","Optional"),"vehicle-mileage",
                                keyboard=KeyboardType.Number,limit=8,issue=mileageIssue){mileage=it.filter(Char::isDigit)}
                        }
                    }
                    GarageLabel(s("Pembelian dan nilai","Purchase and value"),16f,
                        Modifier.padding(top=16.dp,bottom=12.dp).semantics{heading()},weight=650,lines=2)
                    GarageFormCard {
                        GarageMenuRow(methodTitle,s.vehiclePreset(preset),"vehicle-preset",false){display("preset")}
                        if(creating){
                            GarageHairline()
                            GarageMenuRow(dateTitle,s.vehicleDate(date),"vehicle-date",false,true){display("date")}
                        }
                        if(preset.hasRate){
                            GarageHairline()
                            GarageLine(s("Penyusutan per tahun (%)","Annual depreciation (%)"),rate,"0","vehicle-rate",
                                keyboard=KeyboardType.Decimal,limit=7,issue=if(r==null||r !in 0.0..100.0)percentError else null){rate=it}
                        }
                        if(preset!=VehiclePreset.Manual){
                            GarageHairline()
                            GarageLine(s("Nilai sisa (%)","Salvage floor (%)"),floor,"10","vehicle-floor",
                                keyboard=KeyboardType.Decimal,limit=7,last=!creating,issue=if(f==null||f !in 0.0..100.0)percentError else null){floor=it}
                        }
                        GarageHairline()
                        if(creating){
                            GarageLine(s("Harga beli","Purchase price"),price,"Rp0",tag("price"),money=true,
                                onInvalid={checkAmount("price",it)},issue=when{
                                    "price" in invalid -> moneyError
                                    price.isNotBlank()&&cost==null -> s("Harga harus lebih dari Rp0.","Price must be positive.")
                                    else->null
                                }){price=it}
                            GarageHairline()
                            GarageLine(s("Nilai saat ini","Current value"),now,s("Opsional","Optional"),tag("value","current"),
                                money=true,last=true,onInvalid={checkAmount("now",it)},issue=if("now" in invalid)moneyError else null){now=it}
                        }else{
                            GarageLabel(s("Pembelian","Purchase")+" · "+s.vehicleDate(date),13f,Modifier.padding(top=14.dp),mist,lines=2)
                            GarageAmount(requireNotNull(vehicle).purchasePrice,20f,snow,Modifier.padding(vertical=LajurSpacing.compact),true)
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(top=4.dp,start=4.dp).heightIn(min=49.dp),verticalAlignment=Alignment.CenterVertically){
                        GarageIcon(R.drawable.garage_info,mist,18)
                        Spacer(Modifier.width(LajurSpacing.space(9)))
                        GarageLabel(when{
                            s.masked && creating->s("Tampilkan nilai untuk mengisi nominal.","Reveal values to enter amounts.")
                            creating->s("Kas tidak berubah.","Cash stays unchanged.")
                            else->s("Metode baru dimulai dari nilai hari ini. Riwayat tetap.","A new method starts at today's value. Earlier history remains.")
                        },13f,Modifier.weight(1f),mist,lines=4,spacing=-.018f)
                    }
                }
                Spacer(Modifier.height(LajurSpacing.item))
            }
        }) {
            if(section==null){
                GarageHairline()
                if(!short)Row(Modifier.fillMaxWidth().heightIn(min=68.dp),verticalAlignment=Alignment.CenterVertically){
                    if(creating){
                        GarageEye(false,eye)
                        Spacer(Modifier.width(LajurSpacing.related))
                    }
                    val amount=current?:estimate
                    val bad=invalid.isNotEmpty() || price.isNotEmpty() && cost==null
                    val reviewable=valid && !bad && amount!=null
                    val caption=if(reviewable)s("Tinjau nilai","Review value") else s("Nilai kendaraan","Vehicle value")
                    val stacked=narrow || LocalDensity.current.fontScale>1.2f
                    Row(Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget)
                        .then(if(amount!=null && !bad)Modifier.testTag("garage-review")
                            .semantics{contentDescription=s("Tinjau perubahan","Review changes")}
                            .motionClick(reviewable){focus.clearFocus();reviewing=true} else Modifier),
                        verticalAlignment=Alignment.CenterVertically){
                        if(!stacked)GarageLabel(caption,14f,Modifier.weight(1f),mist,550,lines=2)
                        Column(Modifier.weight(1.65f),horizontalAlignment=Alignment.End){
                            if(stacked)GarageLabel(caption,13f,color=mist,lines=2)
                            if(bad || amount==null)GarageLabel(if(bad)s("Belum valid","Invalid")else s("Belum diisi","Not set"),
                                14f,color=if(bad)garageError else mist,weight=650)
                            else GarageAmount(amount,20f,snow,end=true)
                        }
                        if(reviewable)GarageIcon(R.drawable.garage_chevron_right,mist,16,Modifier.padding(start=4.dp))
                    }
                }
                if(short && creating){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        GarageEye(false,eye)
                        Spacer(Modifier.width(LajurSpacing.related))
                        Column(Modifier.weight(1f)){action()}
                    }
                }else action()
            }
        }
        val art:(@Composable ()->Unit)?=if(image==null)null else ({ Image(image,null,Modifier.size(178.dp,124.dp)) })
        if(reviewing)GarageDecision(Decision.Save,"$name · $make $series",
            s.vehicleDate(date)+" · "+s.vehiclePreset(preset),"garage-confirm-save",
            {reviewing=false},::save,enabled=valid,art=art){
            GarageAmount(current?:estimate?:0L,20f,snow)
        }
    }
}

@Composable internal fun GarageKinds(type:VehicleType,choose:(VehicleType)->Unit): Unit = LajurSlot(UiPart.VehicleKind) {
    val s=style
    val groups=listOf(
        Triple(VehicleType.Motorcycle,R.drawable.garage_type_motorbike,s("Motor","Motorcycle")),
        Triple(VehicleType.Sedan,R.drawable.garage_type_car_front,s("Mobil","Car")),
        Triple(VehicleType.Bicycle,R.drawable.garage_type_bike,s("Sepeda","Bicycle")),
        Triple(VehicleType.Truck,R.drawable.garage_type_truck,s("Truk","Truck")),
        Triple(VehicleType.Boat,R.drawable.garage_type_sailboat,s("Perahu","Boat"))
    )
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val width=maxWidth
        Row(Modifier.horizontalScroll(rememberScrollState()).widthIn(min=width).padding(top=12.dp,bottom=4.dp).selectableGroup(),
            horizontalArrangement=Arrangement.SpaceBetween){
            groups.forEach{(kind,icon,label)->
                val on=kind==type
                val fill by garageColor(if(on)enamel else pigment("#212124"))
                val glyph by garageColor(if(on)carbon else pigment("#B7B8BC"))
                Column(Modifier.widthIn(min=(width/5).coerceIn(48.dp,57.4.dp)).testTag("quick-"+kind.key).semantics{selected=on}
                    .motionClick(role=Role.RadioButton){choose(kind)},horizontalAlignment=Alignment.CenterHorizontally){
                    Box(Modifier.size(48.dp).garageCue(Cue.Chip,on)
                        .garageFace(fill,.07f),Alignment.Center){GarageIcon(icon,glyph,22)}
                    GarageLabel(label,12f,Modifier.padding(top=8.dp),if(on)snow else mist)
                }
            }
        }
    }
}

@Composable private fun GarageTypePicker(type:VehicleType,choose:(VehicleType)->Unit): Unit = LajurSlot(UiPart.Picker) {
    val s=style
    var query by remember{mutableStateOf("")}
    GarageSearch(query,s("Cari jenis kendaraan","Search vehicle type"),"vehicle-type-search"){query=it}
    Spacer(Modifier.height(LajurSpacing.related))
    val matches=VehicleType.entries.filter{query.isBlank()||s.vehicleType(it).contains(query.trim(),true)||it.key.contains(query.trim(),true)}
    if(matches.isEmpty())GarageLabel(s("Jenis tidak ditemukan","No matching vehicle type"),14f,color=mist)
    Column(Modifier.selectableGroup().testTag("vehicle-type-list")){
        matches.forEach{item->key(item){
            GarageOption(s.vehicleType(item),"vehicle-type-"+item.key,item==type){choose(item)}
        }}
    }
}

@Composable internal fun GaragePresets(type:VehicleType,preset:VehiclePreset,choose:(VehiclePreset)->Unit){
    val s=style
    Column(Modifier.selectableGroup()){
        // Keep the active method visible even when the remaining list needs scrolling.
        val options=remember(type,preset){type.presets().sortedByDescending{it==preset}}
        options.forEach{option->key(option){
            GarageOption(s.vehiclePreset(option),"vehicle-preset-"+option.key,preset==option,when{
                option.hasRate->R.drawable.garage_sliders_horizontal
                option==VehiclePreset.Manual->R.drawable.garage_pencil_line
                else->R.drawable.garage_chart_no_axes_combined
            }){choose(option)}
        }}
    }
}
