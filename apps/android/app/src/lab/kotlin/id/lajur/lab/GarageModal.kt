package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.drawBehind
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import androidx.compose.ui.geometry.Offset

internal enum class GarageModal { History, Profile, Method, Photo }

@Composable internal fun GarageModalSheet(
    kind:GarageModal,p:VehicleProfile,book:Ledger,media:GarageMedia,mat:Color,failed:Boolean,
    show:(GarageModal?)->Unit,photo:()->Unit,edit:()->Unit
): Unit = LajurSlot(UiPart.Sheet) {
    val s=style
    val manual=p.method.preset==VehiclePreset.Manual
    val title=when(kind){
        GarageModal.History -> s("Riwayat nilai","Value history")
        GarageModal.Profile -> s("Detail kendaraan","Vehicle details")
        GarageModal.Method -> if(manual)s("Nilai manual","Manual valuation") else if(p.method.preset==VehiclePreset.Default)
            s("Penyusutan standar","Standard depreciation") else s.vehiclePreset(p.method.preset)
        GarageModal.Photo -> s("Foto kendaraan","Vehicle photo")
    }
    val entry=garageTime(Motion.FilterChipDuration,kind)
    val pull=rememberGaragePull(kind)
    val price=book.vehicleBalance(p.id)
    val name=book.vehicleAccount(p.id).name
    val hasPhoto=p.id in media.photos
    val scroll=rememberScrollState()
    LaunchedEffect(kind){scroll.scrollTo(0)}
    Box(Modifier.fillMaxSize(),Alignment.BottomCenter){
        Box(Modifier.fillMaxSize().graphicsLayer{alpha=entry.value.garagePhase(Motion.Scrim)*(1f-pull.pixels/size.height.coerceAtLeast(1f)).coerceIn(.15f,1f)}
            .background(pigment("#030406").copy(.53f)).pointerInput(kind){ detectTapGestures {show(null)} })
        Column(Modifier.fillMaxWidth().fillMaxHeight(.93f).wrapContentHeight(Alignment.Bottom)
            .testTag("garage-modal").semantics{paneTitle=title;isTraversalGroup=true}
            .graphicsLayer {
                val t=entry.value.garagePhase(Motion.FilterChipDuration)
                translationY=24.dp.toPx()*(1-t)+pull.pixels
                alpha=.35f+.65f*t
            }.garageSheet(mat,false).pointerInput(Unit){detectTapGestures{}}
            .verticalScroll(scroll).padding(horizontal=23.4.dp).padding(top=9.dp,bottom=24.dp)) {
            Column(Modifier.fillMaxWidth().testTag("garage-modal-handle").garageHandle(pull){show(null)}) {
                Box(Modifier.align(Alignment.CenterHorizontally).size(36.dp,4.dp).background(snow.copy(.21f),GarageCapsule))
                Row(Modifier.fillMaxWidth(),
                    verticalAlignment=Alignment.CenterVertically) {
                    GarageLabel(title,19f,Modifier.weight(1f).semantics{heading()},weight=730,lines=2,spacing=-.034f)
                    GarageRound(R.drawable.garage_x,s("Tutup","Close"),Modifier.testTag("garage-dismiss"),diameter=35,shift=6.5f){show(null)}
                }
            }
            Row(Modifier.fillMaxWidth().padding(top=9.dp,bottom=15.dp),verticalAlignment=Alignment.CenterVertically) {
                GarageThumb(media,p,Modifier.fillMaxWidth(.3f).height(74.dp))
                Spacer(Modifier.width(LajurSpacing.content))
                Column(Modifier.weight(1f)) {
                    GarageLabel((p.make+" "+p.model+" "+p.trim).trim()+" · "+p.year,12f,color=pigment("#A7ACB5"),lines=2)
                    Spacer(Modifier.height(LajurSpacing.compact))
                    GarageLabel(name,18f,weight=650,lines=2,spacing=-.036f)
                }
            }
            @Composable fun inset(content:@Composable ColumnScope.()->Unit) {
                Column(Modifier.fillMaxWidth().garageInset().padding(LajurSpacing.space(19)),content=content)
                Spacer(Modifier.height(LajurSpacing.space(18)))
            }
            @Composable fun pair(key:String,value:String,date:String?=null,first:Boolean=false,last:Boolean=false){
                val history=kind==GarageModal.History
                Column(Modifier.fillMaxWidth()){
                    if(!first)Box(Modifier.fillMaxWidth().height(1.dp).background(enamel.copy(.078f)))
                    Row(Modifier.fillMaxWidth().padding(top=if(!first)14.dp else if(history)3.dp else 0.dp,
                        bottom=if(last && !history)0.dp else 14.dp),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).heightIn(min=if(date==null)18.5.dp else 38.5.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(3),Alignment.CenterVertically)) {
                            GarageLabel(key,13f,color=pigment("#BABDC3"),lines=2,leading=18.5f,spacing=-.015f)
                            if(date!=null)GarageLabel(date,12f,color=pigment("#A7ACB5"),lines=2,leading=17f)
                        }
                        GarageLabel(value,13f,Modifier.widthIn(max=154.dp),color=enamel,weight=600,numeric=true,lines=2,spacing=-.015f)
                    }
                }
            }
            @Composable fun link(icon:Int,text:String,tag:String,divider:Boolean=false,act:()->Unit) {
                Row(Modifier.fillMaxWidth().heightIn(min=65.dp).drawBehind {
                    if(divider)drawLine(enamel.copy(.078f),Offset.Zero,Offset(size.width,0f),1.dp.toPx())
                }.testTag(tag).motionClick{act()},verticalAlignment=Alignment.CenterVertically){
                    Box(Modifier.size(39.dp).background(pigment("#4F97EF").copy(.098f),SoftCorner(20.dp)),Alignment.Center){
                        GarageIcon(icon,blues[media.tones[p.id] ?: p.studioModel()?.tone ?: 0],19)
                    }
                    GarageLabel(text,14f,Modifier.padding(horizontal=LajurSpacing.item).weight(1f),weight=650,lines=2,spacing=-.014f)
                    GarageIcon(R.drawable.garage_chevron_right,pigment("#A9ACB2"),17)
                }
            }
            @Composable fun primary(text:String,act:()->Unit) {
                Spacer(Modifier.height(if(kind==GarageModal.Photo)18.dp else 8.dp))
                Row(Modifier.fillMaxWidth().heightIn(min=54.dp).background(enamel,GarageCapsule).testTag("garage-modal-action")
                    .motionClick{act()}.padding(horizontal=LajurSpacing.content),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.Center) {
                    if(kind==GarageModal.Photo){
                        GarageIcon(R.drawable.garage_image_plus,carbon,19)
                        Spacer(Modifier.width(LajurSpacing.related))
                    }
                    GarageLabel(text,15f,color=carbon,weight=730,lines=2,spacing=-.013f)
                }
            }
            when(kind) {
                GarageModal.History -> {
                    inset{
                        GarageAmount(price,42.51f,snow,Modifier.fillMaxWidth().heightIn(min=52.dp),compact=true)
                        Spacer(Modifier.height(LajurSpacing.related))
                        GarageDelta(price,p.purchasePrice,s("dari harga beli","from purchase"),start=true)
                    }
                    Spacer(Modifier.height(LajurSpacing.compact))
                    for((i,anchor) in p.anchors.withIndex().toList().asReversed()){
                        pair(when{
                            i==0->s("Pembelian","Purchase")
                            anchor.override && i==1->s("Penilaian awal","First valuation")
                            anchor.override->s("Koreksi nilai","Adjustment")
                            else->s.vehiclePreset(anchor.method.preset)
                        },s.money(anchor.value),s.vehicleDate(anchor.date),first=i==p.anchors.lastIndex)
                    }
                    Spacer(Modifier.height(LajurSpacing.inset))
                }
                GarageModal.Method -> {
                    GarageLabel(if(manual)s("Nilai tetap sampai kamu mengubahnya.","This value remains until you change it.")
                        else s("Setiap kali kamu memperbarui nilai, perhitungan dimulai lagi dari tanggal dan angka yang baru. Ini perkiraan Lajur, bukan penawaran harga jual.",
                            "Each correction starts a new estimate at that date and value. Actual sale prices may differ."),
                        13f,Modifier.padding(bottom=18.dp).heightIn(min=if(manual)0.dp else 62.4.dp),mist,lines=8,leading=20.8f,spacing=-.015f)
                    inset {
                    pair(s("Hari ini","Today"),s.money(price),s.vehicleDate(book.asOf),first=true,last=manual)
                    if(!manual)for(year in 1..2){
                        val at=book.asOf.plusYears(year.toLong())
                        val previous=if(year==1)price else p.estimate(at.minusYears(1))
                        val n=p.estimate(at)
                        pair(s.vehicleDate(at),s.money(n),if(s.masked || previous<=0)null else
                            s("Turun ","Down ")+s.percentGarage((previous-n)*100.0/previous).replace(",0%","%").replace(".0%","%")+s(" dalam setahun"," per year"),last=year==2)
                    }
                    }
                }
                GarageModal.Profile -> {
                    inset {
                    pair(s("Jenis","Type"),s.vehicleType(p.method.type),first=true)
                    pair(s("Tahun","Year"),p.year.toString())
                    p.mileage?.let{pair(s("Odometer","Mileage"),String.format(if(s.english)java.util.Locale.US else java.util.Locale.forLanguageTag("id-ID"),"%,d km",it))}
                    pair(s("Tanggal beli","Purchase date"),s.vehicleDate(p.purchaseDate))
                    pair(s("Harga beli","Purchase price"),s.money(p.purchasePrice),last=true)
                    }
                }
                GarageModal.Photo -> {
                    val text=when {
                        failed->s("Foto gagal dibaca.","Could not load this photo.")
                        hasPhoto->s("Foto pilihanmu hanya digunakan dalam sesi ini.","Your photo is only used during this session.")
                        media.art(p)!=null->s("Gambar referensi ","Reference image of ")+
                            listOf(p.make,p.model,p.trim).joinToString(" ").trim()+s(" dari "," from ")+
                            (if(media.art(p)==GarageModel.Vario)"Astra Honda Motor" else p.make)+
                            s(". Tahun dan warna dapat berbeda.",". Year and color may vary.")
                        else->s("Pilih foto dari perangkatmu untuk sesi ini.","Choose a photo from your device for this session.")
                    }
                    GarageLabel(text,13f,Modifier.garageChange(text).heightIn(min=41.6.dp),color=mist,lines=5,leading=20.8f,spacing=-.015f)
                    primary(if(hasPhoto)s("Ganti foto","Replace photo") else s("Pilih foto sendiri","Choose photo"),photo)
                    Box(Modifier.fillMaxWidth().padding(top=14.dp).heightIn(min=17.dp),Alignment.Center){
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
                link(R.drawable.garage_camera,s("Foto kendaraan","Vehicle photo"),"garage-modal-photo",divider=kind==GarageModal.History){show(GarageModal.Photo)}
            if(kind==GarageModal.Profile)link(R.drawable.garage_pencil_line,s("Ubah kendaraan","Edit vehicle"),"garage-edit",divider=true,act=edit)
            if(kind==GarageModal.Method)primary(s("Mengerti","Got it")){show(null)}
        }
    }
}
