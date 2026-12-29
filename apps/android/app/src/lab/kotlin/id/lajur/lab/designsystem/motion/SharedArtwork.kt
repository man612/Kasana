package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned

// The caller passes geometry from the matching artwork on either leg. Only the live
// destination is drawn. No outgoing view, financial text, image cache or duplicate semantics.
@Composable internal fun SharedArtwork(source:Rect?,modifier:Modifier,content:@Composable ()->Unit): Unit = LajurSlot(UiPart.Artwork) {
    val reduced=LocalReducedMotion.current
    val origin = source?.takeUnless { it.isEmpty }
    var destination by remember(origin) { mutableStateOf<Rect?>(null) }
    val phase=remember(origin){Animatable(if(origin==null || reduced)1f else 0f)}
    LaunchedEffect(phase,destination!=null,reduced) {
        if(reduced)phase.snapTo(1f)
        else if(destination!=null && origin!=null)phase.animateTo(1f,Motion.artworkSpring())
    }
    Box(modifier.onGloballyPositioned { if(destination==null)destination=it.boundsInRoot() }) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val end=destination
            if(origin!=null && end!=null && end.width>0 && origin.width>0) {
                val t=1-phase.value
                transformOrigin=TransformOrigin(.5f,1f)
                translationX=(origin.center.x-end.center.x)*t
                translationY=(origin.bottom-end.bottom)*t
                scaleX=1+((origin.width/end.width).coerceIn(.22f,3f)-1)*t
                scaleY=scaleX
            }
        },Alignment.Center){content()}
    }
}
