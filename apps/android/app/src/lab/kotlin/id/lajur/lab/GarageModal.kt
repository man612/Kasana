package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal enum class GarageModal { History, Profile, Method, Photo }

@Composable internal fun GarageModalSheet(
    kind:GarageModal,p:VehicleProfile,book:Ledger,media:GarageMedia,mat:Color,failed:Boolean,
    show:(GarageModal?)->Unit,photo:()->Unit,edit:()->Unit
) {
    val s=style
    val manual=p.method.preset==VehiclePreset.Manual
    val title=when(kind){
        GarageModal.History -> s("Riwayat nilai","Value history")
        GarageModal.Profile -> s("Detail kendaraan","Vehicle details")
        GarageModal.Method -> if(manual)s("Nilai manual","Manual valuation") else if(p.method.preset==VehiclePreset.Default)
            s("Penyusutan standar","Standard depreciation") else s.vehiclePreset(p.method.preset)
        GarageModal.Photo -> s("Foto kendaraan","Vehicle photo")
    }
    val entry=garageTime(335,kind)
    val price=book.vehicleBalance(p.id)
    val name=book.vehicleAccount(p.id).name
    val hasPhoto=p.id in media.photos
    val scroll=rememberScrollState()
    LaunchedEffect(kind){scroll.scrollTo(0)}
    Box(Modifier.fillMaxSize(),Alignment.BottomCenter){
        Box(Modifier.fillMaxSize().graphicsLayer{alpha=entry.value.garagePhase(220)}
            .background(pigment("#030406").copy(.53f)).pointerInput(kind){ detectTapGestures {show(null)} })
        Column(Modifier.fillMaxWidth().fillMaxHeight(.93f).wrapContentHeight(Alignment.Bottom)
            .testTag("garage-modal").semantics{paneTitle=title;isTraversalGroup=true}
            .graphicsLayer {
                val t=entry.value.garagePhase(335)
                translationY=32.dp.toPx()*(1-t)
                alpha=.4f+.6f*t
            }.garageSheet(mat,false).pointerInput(Unit){detectTapGestures{}}
            .verticalScroll(scroll).padding(horizontal=23.dp).padding(top=9.dp,bottom=24.dp)) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp,4.dp).background(snow.copy(.21f),CircleShape))
            Row(Modifier.fillMaxWidth().pointerInput(kind) {
                var down=0f
                detectVerticalDragGestures(onDragStart={down=0f},onDragEnd={if(down>52.dp.toPx())show(null)}){_,dy->down+=dy}
            },verticalAlignment=Alignment.CenterVertically) {
                GarageLabel(title,19f,Modifier.weight(1f).semantics{heading()},weight=730,lines=2)
                GarageRound(R.drawable.garage_x,s("Tutup","Close"),Modifier.testTag("garage-dismiss"),diameter=35){show(null)}
            }
            Row(Modifier.fillMaxWidth().padding(top=5.dp,bottom=18.dp),verticalAlignment=Alignment.CenterVertically) {
                GarageThumb(media,p,Modifier.fillMaxWidth(.3f).height(74.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    GarageLabel((p.make+" "+p.model+" "+p.trim).trim()+" · "+p.year,12f,color=mist,lines=2)
                    Spacer(Modifier.height(4.dp))
                    GarageLabel(name,17f,weight=730,lines=2)
                }
            }
            @Composable fun inset(content:@Composable ColumnScope.()->Unit) {
                val shape=RoundedCornerShape(19.dp)
                Column(Modifier.fillMaxWidth().clip(shape).background(Brush.linearGradient(listOf(pigment("#252529"),pigment("#17171A"))))
                    .weave(540.dp,.028f).border(1.dp,snow.copy(.1f),shape).padding(horizontal=19.dp,vertical=8.dp),content=content)
                Spacer(Modifier.height(12.dp))
            }
            @Composable fun pair(key:String,value:String,date:String?=null){
                Row(Modifier.fillMaxWidth().heightIn(min=if(date==null)46.dp else 67.dp).padding(vertical=7.dp),verticalAlignment=Alignment.CenterVertically) {
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                        GarageLabel(key,12.5f,color=mist,lines=2)
                        if(date!=null)GarageLabel(date,12f,color=mist.copy(.84f),lines=2)
                    }
                    GarageLabel(value,12.5f,Modifier.widthIn(max=154.dp),weight=600,numeric=true,lines=2)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(snow.copy(.08f)))
            }
            @Composable fun link(icon:Int,text:String,tag:String,act:()->Unit) {
                Row(Modifier.fillMaxWidth().heightIn(min=65.dp).testTag(tag).motionClick{act()},
                    verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(39.dp).background(pigment("#95CDFF").copy(.10f),RoundedCornerShape(14.dp)),Alignment.Center){
                        GarageIcon(icon,pigment("#95CDFF"),19)
                    }
                    GarageLabel(text,14f,Modifier.padding(horizontal=12.dp).weight(1f),weight=650,lines=2)
                    GarageIcon(R.drawable.garage_chevron_right,mist,16)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(snow.copy(.08f)))
            }
            @Composable fun primary(text:String,act:()->Unit) {
                Spacer(Modifier.height(14.dp))
                Box(Modifier.fillMaxWidth().heightIn(min=54.dp).background(snow,CircleShape).testTag("garage-modal-action")
                    .motionClick{act()},Alignment.Center){ GarageLabel(text,15f,color=graphite,weight=730,lines=2) }
            }
            when(kind) {
                GarageModal.History -> {
                    inset{
                        Spacer(Modifier.height(14.dp))
                        GarageAmount(price,42f,snow,Modifier.heightIn(min=58.dp))
                        Spacer(Modifier.height(6.dp))
                        GarageDelta(price,p.purchasePrice,s("dari harga beli","from purchase"))
                        Spacer(Modifier.height(10.dp))
                    }
                    Spacer(Modifier.height(8.dp))
                    for((i,anchor) in p.anchors.withIndex().toList().asReversed()){
                        pair(when{
                            i==0->s("Pembelian","Purchase")
                            anchor.override && i==1->s("Penilaian awal","First valuation")
                            anchor.override->s("Koreksi nilai","Adjustment")
                            else->s.vehiclePreset(anchor.method.preset)
                        },s.money(anchor.value),s.vehicleDate(anchor.date))
                    }
                }
                GarageModal.Method -> {
                    GarageLabel(if(manual)s("Nilai tetap sampai kamu mengubahnya.","This value remains until you change it.")
                        else s("Setiap kali kamu memperbarui nilai, perhitungan dimulai lagi dari tanggal dan angka yang baru. Ini perkiraan Lajur, bukan penawaran harga jual.",
                            "Each correction starts a new estimate at that date and value. Actual sale prices may differ."),
                        13.5f,Modifier.padding(vertical=8.dp).padding(bottom=12.dp),mist,lines=8)
                    inset {
                    pair(s("Hari ini","Today"),s.money(price),s.vehicleDate(book.asOf))
                    if(!manual)for(year in 1..2){
                        val at=book.asOf.plusYears(year.toLong())
                        val previous=if(year==1)price else p.estimate(at.minusYears(1))
                        val n=p.estimate(at)
                        pair(s.vehicleDate(at),s.money(n),if(s.masked || previous<=0)null else
                            s("Turun ","Down ")+s.percentGarage((previous-n)*100.0/previous)+s(" dalam setahun"," per year"))
                    }
                    }
                }
                GarageModal.Profile -> {
                    inset {
                    pair(s("Jenis","Type"),s.vehicleType(p.method.type))
                    pair(s("Tahun","Year"),p.year.toString())
                    p.mileage?.let{pair(s("Odometer","Mileage"),String.format(if(s.english)java.util.Locale.US else java.util.Locale.forLanguageTag("id-ID"),"%,d km",it))}
                    pair(s("Tanggal beli","Purchase date"),s.vehicleDate(p.purchaseDate))
                    pair(s("Harga beli","Purchase price"),s.money(p.purchasePrice))
                    }
                }
                GarageModal.Photo -> {
                    val text=when {
                        failed->s("Foto gagal dibaca.","Could not load this photo.")
                        hasPhoto->s("Foto pilihanmu hanya digunakan dalam sesi ini.","Your photo is only used during this session.")
                        media.art(p)!=null->s("Foto acuan dari ","Reference photo from ")+p.make+
                            s(". Tahun dan warna dapat berbeda.",". Year and color may vary.")
                        else->s("Pilih foto dari perangkatmu untuk sesi ini.","Choose a photo from your device for this session.")
                    }
                    GarageLabel(text,14f,color=mist,lines=5)
                    primary(if(hasPhoto)s("Ganti foto","Replace photo") else s("Pilih foto sendiri","Choose photo"),photo)
                    Box(Modifier.fillMaxWidth().padding(top=15.dp),Alignment.Center){
                        GarageLabel(s("Foto tetap di perangkat selama demo.","Photos stay on this device during the demo."),12f,color=mist,lines=2)
                    }
                    if(hasPhoto)link(R.drawable.garage_x,s("Hapus foto","Remove photo"),"garage-remove-photo"){
                        media.photos.remove(p.id);show(null)
                    }
                }
            }
            if(kind==GarageModal.History || kind==GarageModal.Method)
                link(R.drawable.garage_info,s("Detail kendaraan","Vehicle details"),"garage-profile"){show(GarageModal.Profile)}
            if(kind==GarageModal.History || kind==GarageModal.Profile)
                link(R.drawable.garage_camera,s("Foto kendaraan","Vehicle photo"),"garage-modal-photo"){show(GarageModal.Photo)}
            if(kind==GarageModal.Profile)link(R.drawable.garage_pencil_line,s("Ubah kendaraan","Edit vehicle"),"garage-edit",edit)
            if(kind==GarageModal.Method)primary(s("Mengerti","Got it")){show(null)}
        }
    }
}
