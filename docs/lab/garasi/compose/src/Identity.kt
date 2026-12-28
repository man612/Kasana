package id.lajur.lab

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.*
import androidx.compose.ui.unit.*

internal data class Identity(val name:String,val model:String,val year:String,val km:String)

@Composable internal fun GarageInput(
    label:String, value:String, hint:String, tag:String, modifier:Modifier=Modifier,
    issue:String?=null, unit:String?=null, number:Boolean=false, last:Boolean=false, change:(String)->Unit
) {
    val interaction=remember {MutableInteractionSource()}
    val focus by interaction.collectIsFocusedAsState()
    val errorInk=Color(0xffff8589)
    val edge by animateColorAsState(when {
        issue!=null->errorInk
        focus->Color(0xffeff4fa)
        else->white.copy(.105f)
    },tween(if(LocalReducedMotion.current)0 else 150),label="Garis input")
    val shape=SoftCorner(24.dp,3.15f)
    Column(modifier) {
        Txt(label,13,if(focus)snow else mist,600)
        Spacer(Modifier.height(8.dp))
        BasicTextField(value,change,Modifier.fillMaxWidth().testTag(tag).semantics{
            contentDescription=label
            if(issue!=null)error(issue)
        },singleLine=true,interactionSource=interaction,cursorBrush=SolidColor(sky),
            textStyle=TextStyle(color=snow,fontFamily=garageSans,fontSize=16.sp,fontWeight=FontWeight(550)),
            keyboardOptions=KeyboardOptions(keyboardType=if(number)KeyboardType.Number else KeyboardType.Text,
                imeAction=if(last)ImeAction.Done else ImeAction.Next),
            decorationBox={inner->
                Row(Modifier.fillMaxWidth().heightIn(min=56.dp)
                    .background(if(focus)Color(0xff292c31) else Color(0xff212225),shape)
                    .border(if(focus||issue!=null)1.35.dp else .8.dp,edge,shape)
                    .padding(start=16.dp,end=if(focus&&!number)4.dp else 16.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f),Alignment.CenterStart){
                        if(value.isEmpty())Txt(hint,15,Color(0xffa0a6b0),500)
                        inner()
                    }
                    if(unit!=null) Txt(unit,14,mist,550)
                    if(focus&&!number&&value.isNotEmpty()){
                        Box(Modifier.size(48.dp).semantics{contentDescription="Kosongkan $label"}
                            .motionIconClick{change("")},Alignment.Center){
                            Box(Modifier.size(19.dp).background(white.copy(.16f),CircleShape),Alignment.Center){
                                GarageIcon(R.drawable.garage_x,snow,12)
                            }
                        }
                    }
                }
            })
        if(issue!=null){
            Spacer(Modifier.height(6.dp))
            GarageLabel(issue,12f,color=errorInk,lines=2)
        }
    }
}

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
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.28f)).clickable(onClick=close))
        Column(Modifier.fillMaxWidth().reviewSurface(55,tint=Color(0xff34414e))
            .navigationBarsPadding().padding(start=21.dp,end=21.dp,bottom=20.dp)) {
            Spacer(Modifier.height(10.dp))
            Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp,4.dp).background(white.copy(.21f),GarageCapsule))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Box(Modifier.weight(1f)){Txt("Edit kendaraan",24,snow,730)}
                GarageActionIcon(R.drawable.garage_x,"Tutup",act=close)
            }
            Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.size(81.dp).reviewSurface(30,tint=Color(0xff637787)),Alignment.Center){
                        Image(photo,original.model,Modifier.size(79.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    GarageInput("Nama kendaraan",name,"Contoh, Motor kampus","nama",Modifier.weight(1f),
                        issue=if(name.isBlank())"Isi nama kendaraan." else null){name=it.take(200)}
                }
                Spacer(Modifier.height(18.dp))
                GarageInput("Merek dan model",model,"Contoh, Yamaha Fazzio","merek",
                    issue=modelError){model=it.take(201)}
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    GarageInput("Tahun kendaraan",year,"2025","tahun",Modifier.weight(1f),
                        issue=yearError,number=true){year=it.filter(Char::isDigit).take(4)}
                    GarageInput("Odometer",km,"Opsional","jarak",Modifier.weight(1f),unit="km",issue=kmError,
                        number=true,last=true){km=it.filter(Char::isDigit).take(8)}
                }
                Spacer(Modifier.height(24.dp))
            }
            Primary("Simpan perubahan",R.drawable.garage_check,enabled=valid&&draft!=original){save(draft)}
        }
    }
}
