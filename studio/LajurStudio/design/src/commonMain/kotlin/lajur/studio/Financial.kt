package lajur.studio

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.roundToInt
import lajur.kit.*

enum class Destination(val label:String,val icon:Symbol){
    Home("Dasbor",Symbol.Home), Accounts("Akun",Symbol.Wallet),
    Journal("Jurnal",Symbol.Journal), Analysis("Analisis",Symbol.Chart)
}
data class Entry(
    val title:String,val time:String,val value:Long,val account:Int,val icon:Symbol,
    val month:Int=6,val day:Int=14,val transferTo:Int?=null,val payment:String=""
) {
    fun belongsTo(id:Int)=id==0 || account==id || transferTo==id
    fun signed(id:Int)=when {
        transferTo==null -> if(belongsTo(id))value else 0L
        id==account -> value
        id==transferTo -> -value
        else -> 0L
    }
}
internal fun money(n:Long)=if(n<0)"−Rp"+groupedNumber(n).removePrefix("-") else "Rp"+groupedNumber(n)
@Composable fun ActivityLine(item:Entry,privateMode:Boolean,open:()->Unit,modifier:Modifier=Modifier,description:String=item.time) {
    val incoming=item.transferTo==null && item.value>0
    val color=when(item.icon){Symbol.Bag->t.lavender;Symbol.Cup->t.peach;Symbol.Work->t.accent;else->Color(0xff9adaff)}
    Row(modifier.fillMaxWidth().heightIn(min=t.row).lajurClick(onClick=open).padding(horizontal=15.dp,vertical=9.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        Box(Modifier.size(42.dp).background(color.copy(.13f),CircleShape),contentAlignment=Alignment.Center) { StudioIcon(item.icon,color,20) }
        BoxWithConstraints(Modifier.weight(1f)) {
            val label=if(privateMode)"•••••" else if(item.transferTo!=null)"↔ "+money(-item.value) else (if(incoming)"+" else "")+money(item.value)
            @Composable fun Title(){ Column(verticalArrangement=Arrangement.spacedBy(3.dp)){
                StudioText(item.title,TypeRole.Name)
                StudioText(description,TypeRole.Small,color=t.dim)
            }}
            @Composable fun Amount(){ StudioText(label,TypeRole.Value,color=if(incoming)t.positive else t.ink) }
            if(maxWidth.value/LocalDensity.current.fontScale<230 || label.length>14)
                Column(verticalArrangement=Arrangement.spacedBy(4.dp)){Title();Amount()}
            else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp),verticalAlignment=Alignment.CenterVertically) {
                Box(Modifier.weight(1f)){Title()};Amount()
            }
        }
    }
}

@Composable fun StudioDock(active:Destination,navigate:(Destination)->Unit,add:()->Unit){
    Row(Modifier.fillMaxWidth().padding(horizontal=t.inset),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        BoxWithConstraints(Modifier.weight(1f).background(t.surface,CircleShape).padding(5.dp)){
            val roomy=maxWidth>=272.dp && LocalDensity.current.fontScale<=1.12f
            val items=Destination.entries
            val spec=LocalLajur.current
            val extra=if(roomy)maxWidth-192.dp else 0.dp
            val step=(maxWidth-extra)/4
            val phase by androidx.compose.animation.core.animateFloatAsState(active.ordinal.toFloat(),spec.settle(),label="Tab")
            Box(Modifier.offset(x=step*phase.coerceIn(0f,3f)).width(step+extra).height(52.dp).background(t.accent,CircleShape))
            Row {
                items.forEach{ dest->
                    val chosen=dest==active
                    val center=step*dest.ordinal+(if(dest.ordinal>active.ordinal)extra else 0.dp)+(step+if(chosen)extra else 0.dp)/2
                    val left=step*phase.coerceIn(0f,3f)
                    val color=if(center>=left && center<=left+step+extra)t.canvas else t.ink
                    Row(Modifier.width(step+if(chosen)extra else 0.dp).height(52.dp).clip(CircleShape)
                        .semantics{selected=chosen;if(!chosen|| !roomy)contentDescription=dest.label}
                        .lajurClick(role=Role.Tab){if(!chosen)navigate(dest)},verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(6.dp,Alignment.CenterHorizontally)){
                        StudioIcon(dest.icon,color,20)
                        if(chosen && roomy)StudioText(dest.label,TypeRole.Body,color=color)
                    }
                }
            }
        }
        StudioButton("Catat transaksi",Symbol.Plus,add,t.accent,t.canvas,58)
    }
}

/** Values are supplied by the application. The selection callback never writes to a ledger. */
@Composable fun CategoryLine(label:String,amount:String,fraction:Float,icon:Symbol,color:Color,onOpen:()->Unit){
    val ratio=fraction.coerceIn(0f,1f)
    Column(Modifier.fillMaxWidth().lajurClick(onClick=onOpen).padding(horizontal=16.dp,vertical=13.dp),
        verticalArrangement=Arrangement.spacedBy(10.dp)){
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(7.dp)){
            StudioIcon(icon,color,18)
            StudioText(label,TypeRole.Body,Modifier.weight(1f))
            StudioText(if(ratio>0f && ratio<.01f)"<1%" else "${(ratio*100).roundToInt()}%",TypeRole.Small,color=t.dim)
            StudioText(amount,TypeRole.Value)
            StudioIcon(Symbol.Next,t.dim,14)
        }
        val progress by androidx.compose.animation.core.animateFloatAsState(
            ratio,LocalLajur.current.timed(Tempo.Layout),label="Proporsi")
        Box(Modifier.fillMaxWidth().height(6.dp).background(t.raised,CircleShape)){
            Box(Modifier.fillMaxWidth(progress).fillMaxHeight().background(color,CircleShape))
        }
    }
}
