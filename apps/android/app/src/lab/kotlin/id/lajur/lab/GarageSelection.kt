package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal fun Ledger.garageMatches(p:VehicleProfile,query:String,s:Style):Boolean =
    query.isBlank() || listOf(vehicleAccount(p.id).name,p.make+" "+p.model,p.trim,p.year.toString(),
        p.plate,s.vehicleType(p.method.type),p.method.type.key).any{it.contains(query.trim(),true)}

@Composable internal fun GarageSetting(text:String,value:Boolean,tag:String,enabled:Boolean=true,toggle:()->Unit){
    Row(Modifier.fillMaxWidth().padding(start=14.dp,end=6.dp).heightIn(min=54.dp),verticalAlignment=Alignment.CenterVertically){
        GarageLabel(text,14f,Modifier.weight(1f),if(enabled)snow else mist,lines=3)
        SmallToggle(value,enabled,tag,text,toggle)
    }
}

// Selection only scopes the studio and its subtotal. It never mutates the ledger.
@Composable internal fun GarageSelection(
    book:Ledger,media:GarageMedia,visit:GarageVisit,active:Boolean,eye:()->Unit,close:()->Unit
){
    val s=style
    val vehicles=book.catalog.vehicles
    var query by remember{mutableStateOf("")}
    var filter by remember{mutableIntStateOf(0)}
    var chosen by remember{mutableStateOf(visit.subset)}
    val rows=remember(vehicles,query,filter,s.english){
        vehicles.filter{p->
            val family=p.method.type.family
            val matches=when(filter){
                1->family=="motorcycles"
                2->family=="cars"
                3->family=="mobility"
                else->true
            }
            matches && book.garageMatches(p,query,s)
        }
    }
    val total=remember(book,chosen){vehicles.filter{it.id in chosen}.sumOf{book.vehicleBalance(it.id)}}
    val pull=rememberGaragePull()
    val entry=garageTime(Motion.ReleaseDuration)
    val title=s("Pilih kendaraan","Select vehicles")
    BackHandler(active){close()}
    Box(Modifier.fillMaxSize(),Alignment.BottomCenter){
        Box(Modifier.fillMaxSize().graphicsLayer{
            alpha=entry.value.garagePhase(Motion.Scrim)*(1f-pull.pixels/size.height.coerceAtLeast(1f)).coerceIn(.15f,1f)
        }.background(popupShade.copy(.54f)).pointerInput(active){detectTapGestures{if(active)close()}})
        Column(Modifier.fillMaxWidth().fillMaxHeight(.94f).graphicsLayer{
            translationY=(1f-entry.value.garagePhase(Motion.ReleaseDuration))*28.dp.toPx()+pull.pixels
        }.garageSheet(pigment("#284261"),false).pointerInput(Unit){detectTapGestures{}}
            .semantics{paneTitle=title;isTraversalGroup=true}.padding(horizontal=16.dp,vertical=10.dp)){
            Row(Modifier.fillMaxWidth().garageHandle(pull,active,close=close),verticalAlignment=Alignment.CenterVertically){
                GarageLabel(title,19f,Modifier.weight(1f).semantics{heading()},weight=730,lines=2)
                GarageRound(R.drawable.garage_x,s("Tutup","Close"),Modifier.testTag("garage-close-filter"),diameter=35,click=close)
            }
            LazyColumn(Modifier.weight(1f).testTag("garage-options")){
                item {
                    GarageSearch(query,s("Cari nama atau model","Find name or model"),"garage-query"){query=it}
                    BoxWithConstraints(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.related)){
                        GaragePillTabs(listOf(s("Semua","All"),s("Motor","Moto"),s("Mobil","Cars"),s("Mobilitas","Mobility")),
                            filter,"garage-family-",(maxWidth-6.dp)/4,small=true){filter=it}
                    }
                    if(rows.isEmpty()){
                        GarageLabel(s("Kendaraan tidak ditemukan","No matches"),15f,Modifier.padding(vertical=LajurSpacing.item),mist,lines=2)
                        GarageAction(s("Hapus pencarian","Clear search"),"garage-clear",intent=ActionIntent.Secondary){query="";filter=0}
                    }
                }
                itemsIndexed(rows,key={_,p->p.id}){i,p->
                    val checked=p.id in chosen
                    val fill by garageColor(if(checked)enamel.copy(.052f) else Color.Transparent)
                    Column(Modifier.fillMaxWidth().background(fill).testTag("garage-check-"+p.id)
                        .motionCheckbox(checked){chosen=if(checked)chosen-p.id else chosen+p.id}){
                        if(i>0)Box(Modifier.padding(start=68.dp).fillMaxWidth().height(1.dp).background(snow.copy(.08f)))
                        Row(Modifier.heightIn(min=77.dp).padding(vertical=LajurSpacing.related),verticalAlignment=Alignment.CenterVertically){
                            GarageThumb(media,p,Modifier.size(56.dp,48.dp))
                            Column(Modifier.weight(1f).padding(horizontal=LajurSpacing.item)){
                                GarageLabel(book.vehicleAccount(p.id).name,14.5f,weight=650,lines=2)
                                GarageLabel(p.make+" "+p.model,11f,Modifier.padding(top=4.dp),mist,lines=2)
                            }
                            GarageCheck(checked,true)
                        }
                    }
                }
                item{
                    Column(Modifier.padding(vertical=LajurSpacing.item).clip(garageGroup).background(graphite)){
                        GarageSetting(s("Tampilkan grafik","Show chart"),visit.chart,"garage-show-chart"){visit.chart=!visit.chart}
                        GarageSetting(s("Samarkan nilai","Hide amounts"),s.masked,"garage-hide",toggle=eye)
                    }
                }
            }
            if(chosen.isNotEmpty())Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget),verticalAlignment=Alignment.CenterVertically){
                GarageLabel(s("Terpilih","Selected")+" · "+chosen.size,13f,Modifier.weight(.4f),mist,lines=2)
                Box(Modifier.weight(.6f)){GarageAmount(total,19f,snow)}
            }
            GarageAction(if(chosen.isEmpty())s("Tampilkan semua","Show all")else s("Tampilkan pilihan","Show selection"),
                "garage-apply",R.drawable.garage_check){
                visit.subset=chosen
                visit.search=""
                visit.selected=null
                close()
            }
        }
    }
}
