package id.lajur.lab

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt

internal val garagePaints = listOf("#78BAFF","#D5F85E","#FFB569","#AFA2FE","#A7A7A8").map{pigment(it)}
internal val garageTints = listOf("#284261","#495427","#604029","#484061","#41403F").map{pigment(it)}
internal val garagePaintNames = listOf("Baja biru","Limau","Tembaga","Iris","Grafit")
@Composable internal fun PaintOptions(active:Int,onSelect:(Int)->Unit){
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        garagePaints.forEachIndexed{i,fill->
            val chosen=active==i
            val bounce=garageTime(335,chosen)
            val f=bounce.value.garagePhase(335)
            val scale=if(!chosen)1f else if(f<.48f).86f+.24f*f/.48f else 1f+.1f*(1-f)/.52f
            Box(Modifier.size(56.dp).testTag("tone$i").semantics{selected=chosen;contentDescription=garagePaintNames[i]}
                .motionClick(role=Role.RadioButton){onSelect(i)},Alignment.Center){
                if(chosen)Box(Modifier.size(49.4.dp).border(1.dp,blues[i],CircleShape))
                Box(Modifier.size(39.dp).graphicsLayer{scaleX=scale;scaleY=scale}.garageSwatch(fill,chosen),Alignment.Center){
                    if(chosen)GarageIcon(R.drawable.garage_check_swatch,pigment("#111114"),18)
                }
            }
        }
    }
}
@Composable internal fun GarageCheck(checked:Boolean,multiple:Boolean){
    val shape=if(multiple)SoftCorner(10.dp) else CircleShape
    val fill by garageColor(if(checked)enamel else pigment("#25262A"))
    val progress=animateFloatAsState(if(checked)1f else 0f,
        if(LocalReducedMotion.current)snap() else Motion.choiceSpec(),label="Check")
    Box(Modifier.size(26.dp).garageFace(fill,.12f,shape).border(.9.dp,snow.copy(.26f),shape),Alignment.Center){
        GarageIcon(R.drawable.garage_check_swatch,carbon,16,Modifier.graphicsLayer{
            val p=progress.value.coerceAtLeast(0f)
            alpha=p.coerceAtMost(1f);scaleX=p;scaleY=p
        })
    }
}
