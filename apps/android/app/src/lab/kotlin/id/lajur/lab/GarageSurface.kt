package id.lajur.lab

import id.lajur.mobile.LocalLajurUi

import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.*
import kotlin.math.*

internal data class SoftCorner(val radius:Dp,val exponent:Float=3.5f,val topOnly:Boolean=false): Shape {
    init { require(exponent>=2 && exponent<=6 && radius.value>=0) }
    override fun createOutline(size: Size, layoutDirection:LayoutDirection, density: Density): Outline {
        val r=min(with(density){radius.toPx()},size.minDimension/2)
        val path=Path()
        val d=.5f.pow(1f/exponent)
        val w=size.width; val h=size.height
        path.moveTo(r,0f)
        for(k in 0..3)for(i in 0..64){
            if(topOnly && k in 1..2){
                if(i==0)path.lineTo(if(k==1)w else 0f,h)
                continue
            }
            val a=d*min(i,64-i)/32
            val b=(1f-a.pow(exponent)).pow(1f/exponent)
            val x=r*(if(i<=32)a else b)
            val y=r*(if(i<=32)b else a)
            when(k){
                0->path.lineTo(w-r+x,r-y)
                1->path.lineTo(w-r+y,h-r+x)
                2->path.lineTo(r-x,h-r+y)
                else->path.lineTo(r-y,r-x)
            }
        }
        path.close()
        return Outline.Generic(path)
    }
}
// Slightly eased ends for capsules, stronger smoothing for panels.
internal val GarageCapsule = SoftCorner(999.dp,2.30f)


@Composable
internal fun ChoiceSegments(
    labels: List<String>, active: Int, tagPrefix: String, select: (Int) -> Unit
) {
    if (labels.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        GaragePillTabs(labels, active, tagPrefix, (maxWidth - 6.dp) / labels.size, onSelect = select)
    }
}

@Composable internal fun GaragePillTabs(
    labels:List<String>,index:Int,tag:String,cell:Dp=72.54.dp,
    small:Boolean=false,
    tags:List<String>?=null,onSelect:(Int)->Unit
){
    require(index in labels.indices && (tags==null || tags.size==labels.size))
    LocalLajurUi.current.Segments(labels, index, { tags?.get(it) ?: "$tag$it" }, { true }, onSelect) {
        GaragePillTrack(labels, index, tag, cell, small, tags, onSelect)
    }
}

@Composable
private fun GaragePillTrack(
    labels: List<String>, index: Int, tag: String, cell: Dp,
    small: Boolean, tags: List<String>?, onSelect: (Int) -> Unit
) {
    val flat=LocalFlatControls.current
    val pinch=changePhase(index,Motion.ChoiceDuration)
    val shift=animateFloatAsState(index.toFloat(),
        if(LocalReducedMotion.current)snap() else tween(Motion.ChoiceDuration,easing=Motion.VehicleEase),label="Garasi pill")
    BoxWithConstraints(Modifier.height(48.dp).width(cell*labels.size+6.dp).selectableGroup(),Alignment.Center){
        val width=(maxWidth-6.dp)/labels.size
        Box(Modifier.fillMaxWidth().height(37.dp).background(night.copy(.55f),CircleShape).padding(LajurSpacing.space(3))){
            Box(Modifier.offset{IntOffset((width.toPx()*shift.value).roundToInt(),0)}
                .size(width,31.dp)
                .then(if(pinch==null)Modifier else Modifier.graphicsLayer{
                    // Carry the library's pinch through the moving background only. Labels and hit areas stay still.
                    val t=pinch.value
                    val frame=lajur.motion.FilterMotion.frame(t)
                    val compression=((76f-8f*t-frame.width)/46f).coerceIn(0f,1f)
                    scaleX=1f-.20f*compression
                    scaleY=1f-.08f*compression
                })
                .then(if(flat)Modifier else Modifier.shadow(2.dp,CircleShape))
                .garageFace(garageSelected,if(flat)0f else .13f,CircleShape))
        }
        Row(Modifier.fillMaxHeight()){
            labels.forEachIndexed{i,label->
                Box(Modifier.width(width).fillMaxHeight().testTag(tags?.get(i) ?: "$tag$i")
                    .semantics{selected=i==index}.motionClick(role=Role.RadioButton){onSelect(i)},Alignment.Center){
                    GarageLabel(label,if(small)10f else 11.5f,color=if(i==index)snow else mist,weight=650)
                }
            }
        }
    }
}
