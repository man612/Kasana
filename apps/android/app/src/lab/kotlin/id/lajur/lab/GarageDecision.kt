package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.*

internal enum class Decision { Save, Delete, Discard }

@Composable internal fun GarageDecision(
    kind:Decision, subject:String, message:String, tag:String, close:()->Unit, apply:()->Unit,
    active:Boolean=true, enabled:Boolean=true, cancelTag:String="garage-cancel",
    art:(@Composable ()->Unit)?=null, summary:(@Composable ()->Unit)?=null
){
    val s=style
    val critical=kind!=Decision.Save
    val title=when(kind){
        Decision.Delete->s("Hapus kendaraan?","Delete vehicle?")
        Decision.Discard->s("Buang perubahan?","Discard changes?")
        Decision.Save->s("Simpan perubahan?","Save changes?")
    }
    val primary=when(kind){
        Decision.Delete->s("Hapus","Delete")
        Decision.Discard->s("Buang","Discard")
        Decision.Save->s("Simpan","Save")
    }
    val enter=garageTime(Motion.Scrim,kind)
    val dismiss by rememberUpdatedState(close)
    BackHandler(active){close()}
    Box(Modifier.fillMaxSize().semantics{paneTitle=title;isTraversalGroup=true},Alignment.Center){
        Box(Modifier.fillMaxSize().graphicsLayer{alpha=enter.value.garagePhase(Motion.Scrim)}.background(popupShade.copy(.54f))
            .pointerInput(active){detectTapGestures{if(active)dismiss()}})
        val shape=SoftCorner(54.dp)
        Column(Modifier.padding(horizontal=22.dp).widthIn(max=400.dp).fillMaxWidth().graphicsLayer{
            val p=enter.value.garagePhase(Motion.Scrim)
            alpha=p;scaleX=.96f+.04f*p;scaleY=scaleX;translationY=(1-p)*9.dp.toPx()
        }.clip(shape).background(garageModalBase).weave(265.dp,.026f)
            .border(1.dp,Brush.verticalGradient(0f to enamel.copy(.24f),.21f to enamel.copy(.07f),1f to enamel.copy(.095f)),shape)
            .pointerInput(Unit){detectTapGestures{}}
            .verticalScroll(rememberScrollState()).padding(20.dp)){
            if(art!=null){
                Box(Modifier.fillMaxWidth().height(124.dp).clip(SoftCorner(33.dp))
                    .background(Brush.verticalGradient(listOf(pigment("#0D0F13"),pigment("#25292F"))))
                    .drawBehind {
                        val origin=Offset(size.width*.49f,size.height*.82f)
                        drawRect(Brush.radialGradient(listOf(mist.copy(.43f),Color.Transparent),origin,size.width*.57f))
                        drawRect(Brush.verticalGradient(listOf(enamel.copy(.11f),Color.Transparent),startY=size.height*.74f),Offset(0f,size.height*.74f))
                    }.border(.7.dp,enamel.copy(.11f),SoftCorner(33.dp)),Alignment.Center){
                    art()
                    Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).size(32.dp)
                        .background(if(critical)garageDanger.copy(.22f) else garageSelected,CircleShape),Alignment.Center){
                        GarageIcon(when(kind){
                            Decision.Delete->R.drawable.garage_trash_2
                            Decision.Discard->R.drawable.garage_undo_2
                            Decision.Save->R.drawable.garage_pencil_line
                        },if(critical)garageDanger else snow,16)
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            GarageLabel(title,21f,Modifier.semantics{heading()},snow,730,spacing=-.037f,lines=3)
            GarageLabel(subject,13f,Modifier.padding(top=6.dp,bottom=17.dp),mist,lines=4)
            if(summary!=null)Box(Modifier.fillMaxWidth().heightIn(min=54.dp).background(pigment("#222429"),SoftCorner(21.dp))
                .padding(horizontal=12.dp,vertical=6.dp),Alignment.Center){summary()}
            GarageLabel(message,13f,Modifier.padding(top=11.dp,bottom=22.dp),mist,lines=6,leading=19f)
            @Composable fun cancelButton(){
                GarageAction(s("Batal","Cancel"),cancelTag,enabled=active,intent=GarageIntent.Secondary,compact=true,click=close)
            }
            @Composable fun confirmButton(){
                GarageAction(primary,tag,enabled=active&&enabled,
                    intent=if(critical)GarageIntent.Destructive else GarageIntent.Primary,compact=true,click=apply)
            }
            if(LocalDensity.current.fontScale>1.3f){
                Column(verticalArrangement=Arrangement.spacedBy(10.dp)){cancelButton();confirmButton()}
            }else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                Box(Modifier.weight(1f)){cancelButton()}
                Box(Modifier.weight(1f)){confirmButton()}
            }
        }
    }
}
