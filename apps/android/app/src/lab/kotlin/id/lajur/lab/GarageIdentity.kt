package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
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

@Composable internal fun GarageInput(
    label:String, value:String, hint:String, tag:String, modifier:Modifier=Modifier,
    issue:String?=null, unit:String?=null, number:Boolean=false, last:Boolean=false, change:(String)->Unit
): Unit = LajurSlot(UiPart.TextField) {
    val interaction=remember {MutableInteractionSource()}
    val focus by interaction.collectIsFocusedAsState()
    val s=style
    val errorInk=identityError
    val fill by garageColor(if(focus)identityActive else identityIdle)
    val edge by garageColor(when {
        issue!=null->errorInk
        focus->identityOutline
        else->enamel.copy(.105f)
    })
    val shape=SoftCorner(24.dp,3.15f)
    Column(modifier) {
        GarageLabel(label,13f,color=if(focus)snow else mist,weight=600,spacing=-.018f,lines=2)
        Spacer(Modifier.height(LajurSpacing.related))
        LedgerTextInput(value,change,Modifier.fillMaxWidth().testTag(tag).semantics{
            contentDescription=label
            if(issue!=null)error(issue)
        },singleLine=true,interactionSource=interaction,cursorBrush=SolidColor(identityCursor),
            textStyle=TextStyle(color=snow,fontFamily=garageSans,fontSize=16.sp,fontWeight=FontWeight(550)),
            keyboardOptions=KeyboardOptions(keyboardType=if(number)KeyboardType.Number else KeyboardType.Text,
                imeAction=if(last)ImeAction.Done else ImeAction.Next),
            decorationBox={inner->
                Row(Modifier.fillMaxWidth().heightIn(min=LocalLajurUi.current.metrics.prominentHeight)
                    .background(fill,shape)
                    .border(if(focus||issue!=null)1.35.dp else .8.dp,edge,shape)
                    .padding(start=16.dp,end=if(focus&&!number)4.dp else 16.dp),
                    verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f),Alignment.CenterStart){
                        if(value.isEmpty())GarageLabel(hint,15f,color=identityHint,spacing=-.018f)
                        inner()
                    }
                    if(unit!=null) GarageLabel(unit,14f,color=mist,weight=550,spacing=-.018f)
                    if(focus&&!number&&value.isNotEmpty()){
                        Box(Modifier.size(48.dp).semantics{contentDescription=s("Kosongkan $label","Clear $label")}
                            .motionIconClick{change("")},Alignment.Center){
                            Box(Modifier.size(19.dp).background(enamel.copy(.16f),CircleShape),Alignment.Center){
                                GarageIcon(R.drawable.garage_x,snow,12)
                            }
                        }
                    }
                }
            })
        MotionVisibility(issue!=null){
            GarageLabel(issue.orEmpty(),12f,Modifier.padding(top=6.dp).garageChange(issue),color=errorInk,lines=2)
        }
    }
}

internal data class IdentityTags(
    val name:String="vehicle-name",val model:String="vehicle-model",
    val year:String="vehicle-year",val mileage:String="vehicle-mileage"
)

/** The vehicle profile uses the compact identity sheet from board 21. */
@Composable internal fun GarageIdentity(
    header:Modifier, photo:ImageBitmap?, name:String, makeModel:String, year:String, mileage:String,
    modelIssue:String?, yearIssue:String?, mileageIssue:String?, close:()->Unit,
    rename:(String)->Unit, updateModel:(String)->Unit, updateYear:(String)->Unit, updateKm:(String)->Unit,
    tags:IdentityTags=IdentityTags(), action:@Composable ()->Unit
) {
    val s=style
    Column(Modifier.fillMaxWidth().garagePanel(55,tint=identityTint)
        .padding(start=20.dp,end=20.dp,bottom=20.dp)) {
        Column(header.fillMaxWidth()){
            Spacer(Modifier.height(LajurSpacing.control))
            Box(Modifier.align(Alignment.CenterHorizontally).size(38.dp,4.dp).background(enamel.copy(.21f),GarageCapsule))
            Spacer(Modifier.height(LajurSpacing.item))
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                GarageLabel(s("Edit kendaraan","Edit vehicle"),24f,Modifier.weight(1f).semantics{heading()},weight=730,spacing=-.048f,lines=2)
                GarageRound(R.drawable.garage_x,s("Tutup","Close"),Modifier.testTag("close"),diameter=35,click=close)
            }
        }
        Column(Modifier.weight(1f,fill=false).verticalScroll(rememberScrollState())){
            Spacer(Modifier.height(LajurSpacing.item))
            Row(verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.size(80.dp).garagePanel(24,grain=false,tint=identityPhotoTint),Alignment.Center){
                    if(photo!=null)Image(photo,null,Modifier.size(79.dp))
                    else GarageIcon(R.drawable.garage_camera,mist,24)
                }
                Spacer(Modifier.width(LajurSpacing.inset))
                GarageInput(s("Nama kendaraan","Vehicle name"),name,s("Mis. Motor pagi","E.g. City ride"),tags.name,Modifier.weight(1f),
                    issue=if(name.isBlank())s("Isi nama kendaraan.","Enter a name.")else null,change=rename)
            }
            Spacer(Modifier.height(LajurSpacing.inset))
            GarageInput(s("Merek dan model","Make and model"),makeModel,"Yamaha Fazzio",tags.model,issue=modelIssue,change=updateModel)
            Spacer(Modifier.height(LajurSpacing.inset))
            @Composable fun productionYear(mod:Modifier){
                GarageInput(s("Tahun","Year"),year,"2025",tags.year,mod,
                    issue=yearIssue,number=true){updateYear(it.filter(Char::isDigit).take(4))}
            }
            @Composable fun distance(mod:Modifier){
                GarageInput(s("Odometer","Mileage"),mileage,s("Opsional","Optional"),tags.mileage,mod,unit="km",
                    issue=mileageIssue,number=true,last=true){updateKm(it.filter(Char::isDigit).take(8))}
            }
            if(LocalDensity.current.fontScale>1.2f || LocalConfiguration.current.screenWidthDp<360){
                productionYear(Modifier)
                Spacer(Modifier.height(LajurSpacing.inset))
                distance(Modifier)
            }else Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                productionYear(Modifier.weight(1f))
                distance(Modifier.weight(1f))
            }
            Spacer(Modifier.height(LajurSpacing.section))
        }
        action()
    }
}

private val identityError = pigment("#FF8589")
private val identityActive = pigment("#292C31")
private val identityIdle = pigment("#212225")
private val identityOutline = pigment("#EFF4FA")
private val identityCursor = pigment("#98CDFF")
private val identityHint = pigment("#A0A6B0")
private val identityTint = pigment("#34414E")
private val identityPhotoTint = pigment("#637787")
