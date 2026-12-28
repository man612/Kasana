package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.*

internal data class Identity(val name:String,val model:String,val year:String,val km:String)

@Composable internal fun IdentitySheet(original:Identity,photo:ImageBitmap,bookYear:Int,close:()->Unit,save:(Identity)->Unit) {
    var name by rememberSaveable(original){mutableStateOf(original.name)}
    var model by rememberSaveable(original){mutableStateOf(original.model)}
    var year by rememberSaveable(original){mutableStateOf(original.year)}
    var km by rememberSaveable(original){mutableStateOf(original.km)}
    val maxYear=bookYear+1
    val kmError=if(km.isEmpty()||km.toIntOrNull()?.let{it in 0..10_000_000}==true)null else "Maks. 10.000.000 km."
    val parts=model.trim().split(Regex("\\s+"),limit=2)
    val modelError=if(parts.size==2&&parts.all{it.length in 1..100})null else "Isi merek dan model, misalnya Yamaha Fazzio."
    val yearError=if(year.toIntOrNull()?.let{it in 1900..maxYear}==true)null else "Isi 1900–$maxYear."
    val draft=Identity(name.trim(),model.trim(),year,km)
    val valid=name.isNotBlank()&&modelError==null&&yearError==null&&kmError==null
    Box(Modifier.fillMaxSize().imePadding(),Alignment.BottomCenter){
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.28f)).motionClick{close()})
        GarageIdentity(Modifier,photo,name,model,year,km,modelError,yearError,kmError,
            close,{name=it.take(200)},{model=it.take(201)},{year=it},{km=it},
            IdentityTags("nama","merek","tahun","jarak")){
            Primary("Simpan perubahan",R.drawable.garage_check,enabled=valid&&draft!=original){save(draft)}
        }
    }
}
