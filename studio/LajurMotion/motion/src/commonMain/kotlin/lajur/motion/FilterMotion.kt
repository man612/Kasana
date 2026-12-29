package lajur.motion

import androidx.compose.ui.graphics.lerp
import kotlin.math.*

/** A single, reversible coordinate for both playback and direct manipulation. */
object FilterMotion {
    data class Frame(
        val cx:Float,val cy:Float,val width:Float,val height:Float,
        val before:Float,val after:Float,val glyphX:Float,val angle:Float,
        val labelOut:Float,val labelIn:Float,val outline:Float
    )
    fun drag(start:Float,deltaY:Float)=(start+deltaY/76f).unit()
    fun destination(at:Float,velocityY:Float) =
        at + (velocityY*.080f/76f).coerceIn(-.32f,.32f) >= .5f

    fun frame(progress:Float):Frame{
        val t=progress.unit()
        fun segment(a:Float,b:Float)=smooth(t.part(a,b))
        val pinch=segment(.02f,.41f)
        val reopen=segment(.61f,.93f)
        val fall=segment(.18f,.79f)
        val land=t.part(.74f,1f).pulse().pow(2)
        val press=t.part(0f,.23f).pulse().pow(2)
        val width=76-46*pinch+38*reopen+2.6f*land-2*press
        val height=36-6*pinch+2*reopen-1.6f*land-2*press
        val x=165+10*pinch-15*segment(.37f,.90f)
        val y=100-2.2f*t.part(.04f,.30f).pulse().pow(2)+53*fall+2.2f*land
        // Keep the sides at a constant clearance while the middle pill narrows.
        val join=segment(.505f,.835f)
        val settle=1.65f*t.part(.74f,1f).pulse().pow(2)
        val r=15+23*(1-pinch)
        val left=mix(x-r-8,161f,join)+settle
        val right=mix(x+r+8,169f,join)-settle
        return Frame(x,y,width,height,left,right,
            x+19*(1-pinch)-17*reopen,
            45+45*segment(.18f,.74f)+5*t.part(.60f,.94f).pulse().pow(2),
            segment(.055f,.32f),segment(.69f,.94f),segment(.47f,.88f))
    }
}

internal fun Stage.filterChip(){
    val f=FilterMotion.frame(t)
    val x=f.cx
    val y=f.cy
    label("Filter aktif",160f,54f,14,Fog)
    rect(f.before-86,82f,86f,36f,18f)
    label("Bulan ini",f.before-43,100f,14)
    rect(f.after,82f,76f,36f,18f)
    label("Jajan",f.after+38,100f,14)
    scaleAt(x,y,1-.055f*u.force){
        val left=x-f.width/2
        val top=y-f.height/2
        val bg=lerp(Mint,Tile,f.outline)
        rect(left,top,f.width,f.height,19f,bg)
        rect(left+.5f,top+.5f,f.width-1,f.height-1,18f,Mint,.55f*f.outline,1f)
        val out=f.labelOut
        if(out<1f){
            val lx=x-10+7*out
            soft(lx-21,y-17,42f,34f,2.2f*out){
                scaleAt(lx,y,1-.34f*out){label("Kas",lx,y-3*out,14,Ink,1-out)}
            }
        }
        val enter=f.labelIn
        if(enter>0f){
            val lx=x+9-5*(1-enter)
            soft(lx-21,y-17,42f,34f,1.7f*(1-enter)){
                scaleAt(lx,y,.85f+.15f*enter){label("Kas",lx,y+3*(1-enter),13,Mint,enter)}
            }
        }
        val radius=6+1.15f*t.part(.23f,.74f).pulse()
        val color=lerp(Ink,Mint,f.outline)
        // A neutral backing keeps the moving glyph legible through the fill change.
        val contrast=f.outline.pulse().unit()
        dot(f.glyphX,y,9f,Ink,contrast)
        spin(f.glyphX,y,f.angle) {
            val fg=lerp(color,Paper,contrast)
            line(f.glyphX-radius,y,f.glyphX+radius,y,1.9f,fg)
            line(f.glyphX,y-radius,f.glyphX,y+radius,1.9f,fg)
        }
    }
}
