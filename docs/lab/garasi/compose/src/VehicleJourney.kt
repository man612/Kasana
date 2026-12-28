package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.*

private val iris = pigment("#AFACFF")
private val violet = pigment("#7961DF")
private val lagoon = pigment("#399FD8")
private val studyDay = LocalDate.of(2026,12,15)

/** Contours pass behind the subject. The cash value never enters this layer. */
private fun Modifier.stageLight(lite:Boolean, chart:Boolean) = if(lite) this else drawWithCache {
    val w=size.width
    val h=size.height
    val origin=Offset(w*.47f,h*.65f)
    val halo=Brush.radialGradient(listOf(violet.copy(.49f),violet.copy(0f)),origin,w*.68f)
    val rim=Offset(w*.92f,h*.53f)
    val blue=Brush.radialGradient(listOf(lagoon.copy(.41f),lagoon.copy(0f)),rim,w*.47f)
    val light=Brush.horizontalGradient(listOf(iris.copy(.51f),violet.copy(.16f),sky.copy(.10f),sky.copy(.59f)))
    val contours=Path()
    // Closely spaced grooves fan apart towards the outer edges.
    for(i in 0..20){
        val t=i/20f
        contours.moveTo(-w*.03f,h*(.15f+.44f*t*t))
        contours.cubicTo(w*.22f,h*(.27f+.63f*t),w*.55f,h*(1.23f-.60f*t),w*1.04f,h*(.15f+.43f*t*t))
    }
    val pen=Stroke(.54.dp.toPx())
    val pool=Offset(w*.5f,h*.831f)
    val wash=Brush.radialGradient(listOf(iris.copy(.68f),iris.copy(.0f)),pool,w*.61f)
    val shade=Brush.radialGradient(listOf(night.copy(.95f),night.copy(.77f),night.copy(0f)),pool,w*.36f)
    val fade=Brush.verticalGradient(0f to garageFormBase, .29f to garageFormBase.copy(0f),
        .69f to garageFormBase.copy(0f),1f to ink)
    onDrawBehind {
        drawRect(halo)
        drawRect(blue)
        drawPath(contours,light,alpha=if(chart).25f else .82f,style=pen)
        drawRect(fade)
        if(!chart){
            withTransform({scale(1f,.117f,pool)}){drawCircle(wash,w*.61f,pool)}
            withTransform({scale(1f,.098f,pool)}){drawCircle(shade,w*.36f,pool)}
        }
    }
}

@Composable private fun VehiclePortrait(photo:ImageBitmap?,lite:Boolean,turn:()->Unit) {
    Box(Modifier.fillMaxWidth().height(206.dp).stageLight(lite,false),Alignment.TopCenter){
        if(photo!=null){
            Image(painterResource(GarageModel.Fazzio.mask(false)),null,
                Modifier.fillMaxWidth().padding(horizontal=12.dp).height(108.dp),
                contentScale=ContentScale.FillBounds,colorFilter=ColorFilter.tint(iris.copy(.43f)))
            Image(photo,"Yamaha Fazzio",Modifier.padding(top=18.dp).size(224.dp,168.dp))
            GarageRound(R.drawable.garage_rotate_3d,"Putar foto",Modifier.align(Alignment.BottomEnd)
                .padding(end=16.dp,bottom=12.dp).testTag("turn"),diameter=38,face=night.copy(.50f),click=turn)
        }else Column(Modifier.align(Alignment.Center),horizontalAlignment=Alignment.CenterHorizontally){
            GarageIcon(R.drawable.garage_images,snow,36)
            GarageLabel("Belum ada foto katalog",14f,Modifier.padding(top=10.dp))
        }
    }
}

@Composable private fun Heading(text:String, action:String, tag:String, click:()->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=49.dp),verticalAlignment=Alignment.CenterVertically){
        GarageLabel(text,22f,Modifier.weight(1f),weight=730,spacing=-.04f,lines=2)
        Row(Modifier.heightIn(min=48.dp).widthIn(min=48.dp).testTag(tag).motionClick(role=Role.Button){click()},
            verticalAlignment=Alignment.CenterVertically){
            GarageLabel(action,14f,color=iris,weight=650)
            GarageIcon(if(action=="Ubah")R.drawable.garage_pencil_line else R.drawable.garage_chevron_down,
                iris,16,Modifier.padding(start=7.dp))
        }
    }
}

@Composable private fun PairFields(first:@Composable ()->Unit,second:@Composable ()->Unit) {
    if(LocalDensity.current.fontScale>1.2f){
        first();Spacer(Modifier.height(14.dp));second()
    }else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(12.dp)){
        Box(Modifier.weight(1f)){first()}
        Box(Modifier.weight(1f)){second()}
    }
}

@Composable private fun ValueHistory(anchor:VehicleAnchor?, lite:Boolean) {
    val values=remember(anchor){
        anchor?.let{
            val days=ChronoUnit.DAYS.between(it.date,studyDay)
            List(37){i->vehicleValue(it, it.date.plusDays(days*i/36))}
        }
    }
    val s=style
    Column(Modifier.fillMaxWidth().stageLight(lite,true).padding(horizontal=22.dp,vertical=16.dp),
        horizontalAlignment=Alignment.CenterHorizontally){
        GarageLabel("Estimasi nilai hari ini",14f,color=mist,weight=600)
        if(values==null||s.masked) {
            GarageLabel(if(s.masked)"••••••" else "Isi harga beli",24f,Modifier.padding(vertical=25.dp))
        } else {
            GarageAmount(values.last(),37f,snow,Modifier.padding(top=6.dp))
            if(values.first()!=values.last())GarageDelta(values.last(),values.first(),"sejak beli",accent=iris)
            val top=values.first().coerceAtLeast(1)
            val cap=remember(values){max(top-values.last(),top/3).coerceAtLeast(1)}
            Box(Modifier.fillMaxWidth().padding(top=9.dp).height(93.dp).drawWithCache {
                val h=size.height
                val w=size.width
                fun point(i:Int)=Offset(6.dp.toPx()+(w-12.dp.toPx())*i/36,
                    h*(.14f+.65f*((top-values[i]).toDouble()/cap).toFloat()))
                val line=Path().apply {
                    moveTo(point(0).x,point(0).y)
                    for(i in 1..36)lineTo(point(i).x,point(i).y)
                }
                val shade=Path().apply {
                    addPath(line);lineTo(point(36).x,h);lineTo(point(0).x,h);close()
                }
                val fill=Brush.verticalGradient(listOf(iris.copy(.35f),iris.copy(0f)))
                val stroke=Brush.horizontalGradient(listOf(iris,sky))
                val pen=Stroke(2.dp.toPx(),cap=StrokeCap.Round)
                onDrawBehind{
                    drawPath(shade,fill)
                    for(i in 0..36){
                        val pt=point(i)
                        drawLine(enamel.copy(.15f),Offset(pt.x,h),Offset(pt.x,h-(if(i%6==0)8 else 3).dp.toPx()),1.dp.toPx())
                    }
                    drawPath(line,stroke,style=pen)
                    drawCircle(iris,3.dp.toPx(),point(0))
                    drawCircle(sky,6.dp.toPx(),point(36))
                    drawCircle(snow,3.dp.toPx(),point(36))
                }
            })
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                GarageLabel(s.vehicleDate(requireNotNull(anchor).date),12f,color=mist)
                GarageLabel("Hari ini",12f,color=sky,weight=650)
            }
        }
    }
}

@Composable private fun ManualComparison(cost:Long?, current:Long?,lite:Boolean) {
    val s=style
    Column(Modifier.fillMaxWidth().stageLight(lite,true).padding(horizontal=22.dp,vertical=18.dp),
        horizontalAlignment=Alignment.CenterHorizontally){
        GarageLabel("Selisih sejak beli",14f,color=mist,weight=600)
        if(cost==null || current==null || s.masked){
            GarageLabel(if(s.masked)"••••••" else "Lengkapi kedua nilai",20f,Modifier.padding(vertical=22.dp))
        }else{
            GarageAmount(current-cost,34f,snow,Modifier.padding(top=6.dp))
            val peak=max(cost,current).coerceAtLeast(1L)
            for((label,n,tint) in listOf(Triple("Harga beli",cost,iris),Triple("Nilai saat ini",current,sky))){
                Spacer(Modifier.height(12.dp))
                Summary(label,s.money(n))
                Box(Modifier.fillMaxWidth().height(7.dp).background(enamel.copy(.10f),GarageCapsule)){
                    Box(Modifier.fillMaxHeight().fillMaxWidth(n.toFloat()/peak).background(tint,GarageCapsule))
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

internal data class JourneyDraft(
    val name:String,val make:String,val model:String,val year:Int,val mileage:Int?,val plate:String,val trim:String,
    val purchase:VehicleAnchor,val current:Long
)

/** Interactive study with synthetic data. The caller owns any commit and discard. */
@Composable internal fun VehicleJourney(photo:(String)->ImageBitmap, lite:Boolean=false,
    exit:()->Unit,save:(JourneyDraft)->Unit){
    var page by remember{mutableIntStateOf(0)}
    var name by remember{mutableStateOf("Motor kampus")}
    var make by remember{mutableStateOf("Yamaha")}
    var model by remember{mutableStateOf("Fazzio")}
    var year by remember{mutableStateOf("2025")}
    var mileage by remember{mutableStateOf("12580")}
    var trim by remember{mutableStateOf("Neo")}
    var plate by remember{mutableStateOf("")}
    var type by remember{mutableStateOf(VehicleType.Motorcycle)}
    var date by remember{mutableStateOf(LocalDate.of(2025,3,15))}
    var price by remember{mutableStateOf("23500000")}
    var invalid by remember{mutableStateOf(false)}
    var manual by remember{mutableStateOf("")}
    var invalidNow by remember{mutableStateOf(false)}
    var preset by remember{mutableStateOf(VehiclePreset.Default)}
    var open by remember{mutableStateOf("")}
    var frame by remember{mutableIntStateOf(7)}
    var saved by remember{mutableStateOf(false)}
    val s=style
    val message=if(year.toIntOrNull() !in 1900..studyDay.year+1)"Periksa tahun." else null
    val kmError=if(mileage.isNotBlank() && mileage.toIntOrNull() !in 0..10000000)"Periksa jarak." else null
    val identity=name.isNotBlank() && make.isNotBlank() && model.isNotBlank() && message==null && kmError==null
    val image=if(type==VehicleType.Motorcycle && make.trim().equals("Yamaha",true) && model.trim().equals("Fazzio",true))photo("y$frame") else null
    val cost=price.toLongOrNull()?.takeIf{!invalid && it>0}
    val anchor=cost?.let{VehicleAnchor(date,it,VehicleMethod(type,preset))}
    val custom=preset==VehiclePreset.Manual
    val value=if(custom)manual.toLongOrNull()?.takeUnless{invalidNow} else anchor?.let{vehicleValue(it,studyDay)}
    val valid=identity && (page==0 || (cost!=null && value!=null && !s.masked))
    fun go(to:Int){open="";page=to}
    fun toggle(key:String){open=if(open==key)"" else key}
    fun back(){when{saved->exit();open!=""->open="";page>0->go(page-1);else->exit()}}
    BackHandler{back()}
    Column(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to garageFormBase,.12f to garageFormBase,.30f to ink,.68f to garageModalBase,1f to ink))
        .systemBarsPadding().imePadding()){
        Row(Modifier.fillMaxWidth().padding(horizontal=16.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically){
            GarageRound(if(page==0||saved)R.drawable.garage_x else R.drawable.garage_arrow_left,
                if(page==0||saved)"Tutup" else "Kembali",Modifier.testTag("back"),diameter=36,click=::back)
            Box(Modifier.weight(1f),Alignment.Center){
                GarageLabel(if(saved)"Tersimpan" else "Tambah kendaraan",17f,weight=730,spacing=-.03f,lines=2)
            }
            Row(Modifier.width(48.dp),horizontalArrangement=Arrangement.Center){
                GarageLabel("0${page+1}",13f,Modifier.garageChange(page),iris,730,true)
                GarageLabel(" / 3",13f,color=mist,numeric=true)
            }
        }
        // Keep the motion owner mounted. Only the scroll state belongs to the step.
        val entry=Modifier.garageChange(page to (open=="date"),8.dp)
        key(page){
            Column(Modifier.fillMaxWidth().weight(1f).then(entry).verticalScroll(rememberScrollState())){
                if(page==0||page==2)VehiclePortrait(image,lite){frame=(frame+5)%36+1}
                else if(open!="date"){
                    if(custom)ManualComparison(cost,value,lite) else ValueHistory(anchor,lite)
                }
                Column(Modifier.fillMaxWidth().padding(horizontal=20.dp)){
                    if(page==0){
                        Heading("Identitas kendaraan",s.vehicleType(type),"kind"){toggle("type")}
                        MotionVisibility(open=="type",follow=true){
                            GarageKinds(type){
                                type=it;preset=it.defaultPreset();open=""
                            }
                        }
                        Spacer(Modifier.height(7.dp))
                        GarageInput("Nama kendaraan",name,"Contoh, Motor kampus","nickname"){name=it.take(60)}
                        Spacer(Modifier.height(15.dp))
                        PairFields({
                            GarageInput("Merek",make,"Merek","make"){make=it.take(60)}
                        },{
                            GarageInput("Model",model,"Model","model"){model=it.take(60)}
                        })
                        Spacer(Modifier.height(15.dp))
                        PairFields({
                            GarageInput("Tahun",year,"2025","year",issue=message,number=true){year=it.filter(Char::isDigit).take(4)}
                        },{
                            GarageInput("Odometer",mileage,"Opsional","distance",issue=kmError,number=true,unit="km"){mileage=it.filter(Char::isDigit).take(8)}
                        })
                        Spacer(Modifier.height(15.dp))
                        PairFields({
                            GarageInput("Varian",trim,"Opsional","trim"){trim=it.take(40)}
                        },{
                            GarageInput("Pelat nomor",plate,"Opsional","registration",last=true){plate=it.take(20)}
                        })
                    }else if(page==1){
                        Heading("Pembelian",s.vehicleDate(date),"date"){toggle("date")}
                        MotionVisibility(open=="date",follow=true){
                            Column(Modifier.fillMaxWidth().padding(vertical=10.dp)){
                                GarageCalendar(date,studyDay,"calendar"){date=it;open=""}
                            }
                        }
                        if(open!="date"){
                            Spacer(Modifier.height(8.dp))
                            MoneyEntry("Harga beli",price,"cost",cost==null,{invalid=it}){price=it}
                            Spacer(Modifier.height(14.dp))
                            GarageMenuRow("Penyusutan",s.vehiclePreset(preset),"preset",open=="method"){toggle("method")}
                            MotionVisibility(open=="method",follow=true){
                                Column(Modifier.garagePanel(32).padding(6.dp).selectableGroup()){
                                    type.presets().filterNot{it.hasRate}.forEach{p->
                                        GarageOption(s.vehiclePreset(p),"choose-"+p.key,preset==p){
                                            preset=p;open=""
                                        }
                                    }
                                }
                            }
                            GarageHairline()
                            if(custom){
                                Spacer(Modifier.height(14.dp))
                                MoneyEntry("Nilai saat ini",manual,"current",value==null,{invalidNow=it}){manual=it}
                            }else{
                                Row(Modifier.padding(top=20.dp)){
                                    GarageIcon(R.drawable.garage_chart_no_axes_combined,iris,20)
                                    GarageLabel("Estimasi mengikuti harga beli, lama pemakaian, dan kurva penyusutan. Pilih Nilai manual untuk mengisi sendiri.",
                                        13f,Modifier.padding(start=10.dp),mist,lines=6,leading=19f)
                                }
                            }
                        }
                    }else if(value!=null && anchor!=null){
                        if(saved)GarageLabel(name,22f,weight=730) else Heading(name,"Ubah","edit"){go(0)}
                        GarageLabel(listOf(make,model,trim).filter{it.isNotBlank()}.joinToString(" ")+"  ·  $year"+if(mileage.isEmpty())"" else "  ·  $mileage km",
                            14f,color=mist,lines=3)
                        if(plate.isNotBlank())GarageLabel(plate,14f,color=mist,lines=2)
                        Spacer(Modifier.height(24.dp))
                        GarageHairline()
                        Spacer(Modifier.height(18.dp))
                        if(saved)GarageLabel("Nilai saat ini",16f) else Heading("Nilai saat ini","Ubah","edit-money"){go(1)}
                        GarageAmount(value,34f,snow,compact=true)
                        GarageDelta(value,anchor.value,"sejak beli",accent=iris,start=true)
                        Spacer(Modifier.height(18.dp))
                        GarageHairline()
                        Summary("Harga beli",s.money(anchor.value))
                        Summary("Tanggal beli",s.vehicleDate(date))
                        Summary("Penyusutan",s.vehiclePreset(preset))
                        GarageLabel(if(saved)"Contoh disimpan selama sesi ini." else "Pencatatan aset ini tidak mengurangi kas.",
                            13f,Modifier.padding(top=12.dp),mist,lines=3)
                    }
                    Spacer(Modifier.height(14.dp))
                }
            }
        }
        if(open!="date")Box(Modifier.fillMaxWidth().padding(horizontal=20.dp,vertical=14.dp)){
            GarageAction(when{saved->"Selesai";page==0->"Lanjut ke nilai";page==1->"Tinjau kendaraan";else->"Simpan kendaraan"},
                "next",if(page==2)R.drawable.garage_check else null,(valid && open.isEmpty()) || saved){
                when {
                    saved->exit()
                    page<2->go(page+1)
                    value!=null && anchor!=null->{
                        save(JourneyDraft(name,make,model,year.toInt(),mileage.toIntOrNull(),plate,trim,anchor,value))
                        saved=true
                    }
                }
            }
        }
    }
}

@Composable private fun Summary(label:String,text:String){
    Row(Modifier.fillMaxWidth().heightIn(min=40.dp),verticalAlignment=Alignment.CenterVertically){
        GarageLabel(label,14f,Modifier.weight(1f),mist,lines=2)
        GarageLabel(text,14f,weight=650,lines=2)
    }
}

@Composable private fun MoneyEntry(label:String,text:String,tag:String,bad:Boolean,reject:(Boolean)->Unit,set:(String)->Unit){
    GarageLabel(label,13f,color=mist,weight=600)
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().garageFace(pigment("#212124"),.12f,SoftCorner(24.dp)).padding(horizontal=16.dp)){
        GarageLine(label,text,"Rp0",tag,big=true,money=true,issue=if(bad)"Periksa nominal." else null,onInvalid=reject,change=set)
    }
}
