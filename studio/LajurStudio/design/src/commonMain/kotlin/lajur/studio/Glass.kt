package lajur.studio

import androidx.compose.foundation.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.unit.*
import kotlin.math.*

internal val StudioTheme.glass get() = palette == Palette.Glass || palette == Palette.Beam
internal val StudioTheme.beam get() = palette == Palette.Beam

/** Localized light leaves the bottom of the canvas black. The overlay contains no text. */
@Composable internal fun LightField(shift:()->Float, modifier:Modifier) {
    val theme=t
    if(!theme.glass) return
    Canvas(modifier.graphicsLayer()) {
        val w=size.width
        val h=size.height
        val light=if(theme.beam) Color(0xffadf329) else Color(0xffe9e1d7)
        val source=Offset(w*(.28f+shift()*.23f), -h*.16f)
        drawRect(Brush.radialGradient(listOf(light.copy(if(theme.beam).25f else .32f), Color.Transparent),source,h*.88f))
        drawRect(Brush.radialGradient(listOf(light.copy(.11f),Color.Transparent),Offset(w*.91f,h*.36f),h*.44f))
        val axis=Offset(w*.52f,w*.255f)
        drawRect(Brush.linearGradient(listOf(Color.Transparent,light.copy(.10f),Color.Transparent),
            source-axis,source+axis))
        drawRect(Brush.verticalGradient(listOf(Color.Transparent,Color.Black),h*.35f,h))
    }
}

// Rim intensity is deliberately asymmetric. Do not apply a blur or alpha to descendants.
private fun rim(beam:Boolean, strong:Boolean):Brush {
    val white=Color.White
    val edge=if(beam)Color(0xffd9ff87) else white
    return Brush.linearGradient(
        0f to white.copy(if(strong).94f else .58f),
        .24f to white.copy(.12f), .53f to white.copy(.055f),
        .82f to edge.copy(if(strong).32f else .15f), 1f to white.copy(.065f))
}

internal fun Modifier.pane(theme:StudioTheme,shape:Shape,fill:Color=theme.surface,strong:Boolean=false):Modifier {
    if(!theme.glass) return clip(shape).background(fill)
    val tint=if(theme.beam)Color(0xffcaff73) else Color(0xffeee9e4)
    return clip(shape).background(fill.copy(if(strong).965f else .84f))
        .background(Brush.linearGradient(listOf(tint.copy(if(strong).16f else .082f),Color.White.copy(.016f),tint.copy(.046f))))
        .border(1.dp,rim(theme.beam,strong),shape)
}

internal fun Modifier.sleeve(theme:StudioTheme,shape:Shape,dark:Boolean,tint:Color):Modifier {
    if(!theme.glass) return clip(shape).background(if(dark)Color(0xff111214) else tint)
        .border(1.dp,if(dark)Color(0xff37383c) else tint,shape)
    return clip(shape).background(Color(0xff0b0c0d).copy(.78f)).border(1.15.dp,rim(theme.beam,true),shape)
}

internal fun DrawScope.reflection(theme:StudioTheme,shift:Float) {
    val w=size.width
    val h=size.height
    val light=if(theme.beam)Color(0xffd2ff6a) else Color(0xfffff7ee)
    // Fade the decorative copy of the card into the opaque base before its bounds end.
    val base=if(theme.beam)Color(0xff0d100b) else Color(0xff111113)
    drawRect(Brush.verticalGradient(listOf(base.copy(.32f),base),0f,94.dp.toPx()))
    val x=w*(.15f+.49f*shift)
    drawRect(Brush.linearGradient(0f to Color.Transparent,.32f to Color.White.copy(.025f),
        .5f to Color.White.copy(.115f),.86f to Color.Transparent,
        start=Offset(x-.48f*w,0f),end=Offset(x+.46f*w,h*.83f)))
    drawRect(Brush.radialGradient(listOf(light.copy(.16f),Color.Transparent),Offset(.13f*w,-h*.4f),w*.58f))
    drawRect(Brush.radialGradient(listOf(theme.accent.copy(if(theme.beam).33f else .135f),Color.Transparent),
        Offset(w*(.98f+.06f*shift),h*.34f),w*.39f))
}

internal fun Modifier.glint(theme:StudioTheme):Modifier {
    if(!theme.glass)return this
    return background(Brush.linearGradient(listOf(Color.White.copy(.42f), Color.Transparent,Color.Black.copy(.11f))))
        .border(1.dp,rim(theme.beam,true),androidx.compose.foundation.shape.CircleShape)
}

/** A faceted bipyramid with two offset rings. Vertex depth determines drawing order. */
private data class Vertex(val p:Offset,val z:Float)
private data class Facet(val a:Vertex,val b:Vertex,val c:Vertex,val index:Int) {
    val depth=a.z+b.z+c.z
}
@Composable fun Crystal(shift:Float,modifier:Modifier=Modifier) {
    Canvas(modifier) {
        val r=size.minDimension*.345f
        val origin=center+Offset(0f,size.height*.04f)
        drawCircle(Brush.radialGradient(listOf(Color(0x9879ff51),Color.Transparent),origin,r*1.54f),r*1.54f,origin)
        val yaw=.31f+shift*.75f
        val pitch=.32f-shift*.23f
        fun project(x:Float,y:Float,z:Float):Vertex {
            val u=x*cos(yaw)+z*sin(yaw)
            val d=z*cos(yaw)-x*sin(yaw)
            val v=y*cos(pitch)-d*sin(pitch)
            val depth=d*cos(pitch)+y*sin(pitch)
            return Vertex(origin+Offset(u*.966f+v*.259f,v*.966f-u*.259f)*(r*(1+depth*.09f)),depth)
        }
        fun ring(n:Int, radius:Float, y:Float, phase:Float)=List(n){i->
            val a=phase+i*2f*PI.toFloat()/n
            project(radius*cos(a),y,radius*sin(a))
        }
        val rows=listOf(ring(9,.55f,-.83f,0f),ring(9,1f,-.19f,.31f),ring(9,.89f,.49f,.1f),ring(9,.45f,.9f,.46f))
        val facets=mutableListOf<Facet>()
        for(i in 0..8){
            val j=(i+1)%9
            for(k in 0..2){
                val a=rows[k];val b=rows[k+1]
                facets.add(Facet(a[i],a[j],b[i],i*7+k*2))
                facets.add(Facet(b[i],a[j],b[j],i*7+k*2+1))
            }
            facets.add(Facet(rows.first()[i],rows.first()[j],project(0f,-.98f,0f),i+3))
            facets.add(Facet(rows.last()[i],rows.last()[j],project(0f,1f,0f),i+1))
        }
        val shades=listOf(0xff185833,0xff9af759,0xff347c3b,0xffceff98,0xff559845,0xff064a32,0xff66dd7e,0xff119467,0xffe2fc92,0xff46b545,0xff097d46)
        for(f in facets.sortedBy{it.depth}) {
            val a=f.a.p;val b=f.b.p;val c=f.c.p
            val path=Path().apply { moveTo(a.x,a.y);lineTo(b.x,b.y);lineTo(c.x,c.y);close() }
            val brightness=((origin.y-(a.y+b.y+c.y)/3)/r*.25f + .12f + .13f*sin(f.index*3f+yaw*4)).coerceIn(0f,.55f)
            val tone=lerp(Color(shades[f.index%shades.size]), Color(0xfff6ffb2),brightness)
            drawPath(path,Brush.linearGradient(listOf(tone,lerp(tone,Color(0xff003b20),.41f)),a,c))
            drawPath(path,Color(0x56eaffbf),style=Stroke(.52.dp.toPx()))
        }
        val spark=rows.first().maxBy { it.z }.p
        drawCircle(Brush.radialGradient(listOf(Color.White,Color.Transparent),spark,r*.22f),r*.22f,spark)
        drawCircle(Color.White,1.5.dp.toPx(),spark)
    }
}
