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
    val bg by garageColor(when{!enabled->pigment("#292B30");bright->enamel;else->pigment("#33353A")})
    val fg by garageColor(when{!enabled->pigment("#A1A5AD");bright->pigment("#141517");else->snow})
    Row(Modifier.fillMaxWidth().heightIn(min=56.dp).testTag("action-$t").motionClick(enabled){act()}
        .background(bg,GarageCapsule).padding(horizontal=18.dp,vertical=12.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.Center){
        GarageIcon(icon,fg,18);Spacer(Modifier.width(9.dp))
        GarageLabel(t,15.5f,Modifier.garageChange(t),color=fg,weight=730,spacing=-.02f,lines=2)
    }
}
internal enum class Decision { Save, Delete, Discard }
@Composable internal fun GarageDecision(kind:Decision,photo:ImageBitmap,close:()->Unit,apply:()->Unit,active:Boolean=true,masked:Boolean=false){
    val deleting=kind==Decision.Delete
    val discard=kind==Decision.Discard
    val critical=deleting||discard
    val title=when(kind){
        Decision.Delete->"Hapus kendaraan?"
        Decision.Discard->"Buang perubahan?"
        Decision.Save->"Simpan perubahan?"
    }
    val primary=if(deleting)"Hapus" else if(discard)"Buang" else "Simpan"
    val tint=if(critical)style.red else mist
    val enter=garageTime(220,kind)
    BackHandler(enabled=active){close()}
    Box(Modifier.fillMaxSize().semantics{paneTitle=title;isTraversalGroup=true},Alignment.Center){
        Box(Modifier.fillMaxSize().background(Color.Black.copy(.54f)).motionClick(active){close()})
        Column(Modifier.padding(horizontal=22.dp).fillMaxWidth().graphicsLayer{
            val p=enter.value.garagePhase(220)
            alpha=p;scaleX=.96f+.04f*p;scaleY=scaleX;translationY=(1-p)*9.dp.toPx()
        }.reviewSurface(54).verticalScroll(rememberScrollState()).padding(20.dp)){
            Box(Modifier.fillMaxWidth().height(124.dp).clip(SoftCorner(33.dp))
                .background(Brush.verticalGradient(listOf(pigment("#0D0F13"),pigment("#25292F"))))
                .drawBehind {
                    val origin=Offset(size.width*.49f,size.height*.82f)
                    drawRect(Brush.radialGradient(listOf(Color(0xff8f9bb0).copy(.43f),Color.Transparent),origin,size.width*.57f))
                    drawRect(Brush.verticalGradient(listOf(white.copy(.11f),Color.Transparent),startY=size.height*.74f),Offset(0f,size.height*.74f))
                }.border(.7.dp,white.copy(.11f),SoftCorner(33.dp)),Alignment.Center){
                Image(photo,"Yamaha Fazzio",Modifier.size(178.dp,124.dp))
                Box(Modifier.align(Alignment.BottomEnd).padding(10.dp).size(32.dp)
                    .background(if(critical)Color(0xff492528) else Color(0xff313944),CircleShape),Alignment.Center){
                    GarageIcon(if(deleting)R.drawable.garage_trash_2 else if(discard)R.drawable.garage_undo_2 else R.drawable.garage_pencil_line,
                        if(critical)tint else snow,16)
                }
            }
            Spacer(Modifier.height(18.dp))
            GarageLabel(title,21f,Modifier.semantics{heading()},snow,730,spacing=-.037f,lines=2)
            Spacer(Modifier.height(6.dp))
            GarageLabel("Motor kampus   ·   Yamaha Fazzio",13f,color=mist,lines=2)
            Spacer(Modifier.height(17.dp))
            if(deleting){
                Row(Modifier.fillMaxWidth().heightIn(min=54.dp).background(pigment("#222429"),SoftCorner(21.dp)).padding(horizontal=13.dp),verticalAlignment=Alignment.CenterVertically){
                    GarageLabel("Nilai aset",13f,Modifier.weight(1f),mist)
                    Txt(if(masked)"••••••" else "Rp18.750.000",15,snow,600,true)
                }
            }else{
                Row(Modifier.fillMaxWidth().heightIn(min=54.dp).background(pigment("#222429"),SoftCorner(21.dp)).padding(horizontal=12.dp),
                    verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                    Txt(if(discard)"Rp18.750.000" else "Rp18.000.000",13,mist,500,true)
                    GarageIcon(R.drawable.garage_arrow_right,mist,17)
                    Txt(if(discard)"Rp18.000.000" else "Rp18.750.000",14,white,600,true)
                }
            }
            Spacer(Modifier.height(11.dp))
            GarageLabel(when(kind){
                Decision.Save->"Nilai aset naik Rp750.000. Kas tetap."
                Decision.Delete->"Kendaraan akan keluar dari daftar Garasi."
                Decision.Discard->"Nilai akan kembali seperti semula."
            },13f,color=mist,lines=3,leading=19f)
            Spacer(Modifier.height(22.dp))
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(10.dp)){
                for(i in 0..1){
                    val fill=if(i==0)pigment("#303237")else if(critical)style.red else enamel
                    Box(Modifier.weight(1f).heightIn(min=52.dp).testTag("answer$i")
                        .motionClick{if(i==0)close() else apply()}.background(fill,GarageCapsule),Alignment.Center){
                        Txt(if(i==0)"Batal" else primary,15,if(i==0)snow else pigment("#121316"),730)
                    }
                }
            }
        }
    }
}
