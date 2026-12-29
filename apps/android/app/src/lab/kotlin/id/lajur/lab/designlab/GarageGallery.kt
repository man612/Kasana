package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate

/** Local examples use the same fields, roles and callbacks as the vehicle editor. */
@Composable internal fun GarageGallery(){
    val base=style
    var quiet by remember{mutableStateOf(false)}
    var hidden by remember{mutableStateOf(base.masked)}
    var enabled by remember{mutableStateOf(true)}
    var type by remember{mutableStateOf(VehicleType.Motorcycle)}
    var preset by remember{mutableStateOf(type.defaultPreset())}
    var section by remember{mutableStateOf("")}
    var tab by remember{mutableIntStateOf(0)}
    var text by remember{mutableStateOf("18500000")}
    var name by remember{mutableStateOf("Motor kampus")}
    var invalid by remember{mutableStateOf(false)}
    var saved by remember{mutableStateOf(text)}
    val through=LocalDate.of(2026,12,15)
    var date by remember{mutableStateOf(through)}
    val palette=remember(base,hidden){Style(true,base.english,base.accent,hidden,base.tone)}
    CompositionLocalProvider(LocalStyle provides palette,LocalReducedMotion provides (quiet||LocalReducedMotion.current)){
        val s=style
        Column(Modifier.fillMaxWidth().background(garageModalBase,garageGroup).padding(LajurSpacing.inset),
            verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
            GarageLabel(s("Garasi · contoh lokal","Garage · local example"),18f,weight=730,lines=2)
            GaragePillTabs(listOf(s("Nilai kini","Current"),s("Sejak beli","Change")),tab,"sample-pill-"){tab=it}
            GarageAmount(if(tab==0)saved.toLong() else saved.toLong()-20000000L,28f,snow)
            GarageSetting(s("Samarkan nilai","Hide values"),hidden,"sample-mask"){hidden=!hidden}
            GarageSetting(s("Kurangi gerak","Reduce motion"),quiet,"sample-quiet"){quiet=!quiet}
            Row(Modifier.heightIn(min=LajurSpacing.touchTarget).fillMaxWidth().testTag("sample-enable").motionCheckbox(enabled){enabled=!enabled},
                verticalAlignment=Alignment.CenterVertically){
                GarageCheck(enabled,true)
                GarageLabel(s("Aktifkan tindakan","Enable actions"),14f,Modifier.padding(start=10.dp),lines=2)
            }
            GarageInput(s("Nama kendaraan","Vehicle name"),name,s("Nama","Name"),"sample-name",
                issue=if(name.isBlank())s("Isi nama kendaraan.","Enter a name.")else null){name=it.take(200)}
            GarageKinds(type){type=it;preset=it.defaultPreset()}
            GarageHairline()
            GarageMenuRow(s("Metode nilai","Valuation"),s.vehiclePreset(preset),"sample-method",section=="method"){
                section=if(section=="method")"" else "method"
            }
            MotionVisibility(section=="method",follow=true){GaragePresets(type,preset){preset=it;section=""}}
            GarageMenuRow(s("Tanggal","Date"),s.vehicleDate(date),"sample-date",section=="date",true){
                section=if(section=="date")"" else "date"
            }
            MotionVisibility(section=="date",follow=true){GarageCalendar(date,through,"sample-cal"){date=it;section=""}}
            GarageLine(s("Nilai kini","Current"),text,"Rp0","sample-amount",money=true,onInvalid={invalid=it},
                issue=if(invalid||text.isEmpty())s("Periksa nilai.","Check amount.")else null){text=it}
            GarageAction(s("Simpan contoh","Save example"),"sample-save",R.drawable.garage_check,
                enabled&&name.isNotBlank()&&!invalid&&text.isNotEmpty()&&!hidden&&saved!=text){saved=text}
            GarageAction(s("Atur ulang","Reset"),"sample-reset",enabled=enabled,intent=ActionIntent.Destructive){
                name="Motor kampus";saved="18500000";text=saved;invalid=false;date=through;tab=0;section=""
                type=VehicleType.Motorcycle;preset=type.defaultPreset()
            }
        }
    }
}
