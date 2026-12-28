package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*

/** Shared with GarageModal and GarageDetail. Keep 48 dp touch targets even for compact faces. */
@Composable internal fun GarageActionIcon(
    icon:Int, label:String, primary:Boolean=false, enabled:Boolean=true, act:()->Unit={}
){
    val close=icon==R.drawable.garage_x
    val step=icon==R.drawable.garage_minus || icon==R.drawable.garage_plus
    val solid=primary && !step
    GarageRound(
        icon,label,
        ink=if(solid)carbon else snow,
        face=when { solid->enamel; close->enamel.copy(.05f); else->enamel.copy(.047f) },
        diameter=when { close->35; step && !primary->38; else->42 },
        iconDp=19,shine=if(close).08f else .063f,
        enabled=enabled,click=act
    )
}
@Composable internal fun Primary(t:String,icon:Int,bright:Boolean=true,enabled:Boolean=true,act:()->Unit={}){
    GarageAction(t,"action-$t",icon,enabled,if(bright)GarageIntent.Primary else GarageIntent.Secondary,click=act)
}

@Composable internal fun GarageDecision(kind:Decision,photo:ImageBitmap,close:()->Unit,apply:()->Unit,active:Boolean=true,masked:Boolean=false){
    GarageDecision(kind,"Motor kampus   ·   Yamaha Fazzio",when(kind){
        Decision.Save->if(masked)"Kas tetap." else "Nilai aset naik Rp750.000. Kas tetap."
        Decision.Delete->"Kendaraan akan keluar dari daftar Garasi."
        Decision.Discard->"Nilai akan kembali seperti semula."
    },"answer1",close,apply,active,cancelTag="answer0",art={Image(photo,"Yamaha Fazzio",Modifier.size(178.dp,124.dp))}){
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
            if(kind==Decision.Delete){
                GarageLabel("Nilai aset",13f,Modifier.weight(1f),mist)
                Txt(if(masked)"••••••" else "Rp18.750.000",15,snow,600,true)
            }else{
                Txt(if(masked)"••••••" else if(kind==Decision.Discard)"Rp18.750.000" else "Rp18.000.000",13,mist,500,true)
                GarageIcon(R.drawable.garage_arrow_right,mist,17)
                Txt(if(masked)"••••••" else if(kind==Decision.Discard)"Rp18.000.000" else "Rp18.750.000",14,white,600,true)
            }
        }
    }
}
