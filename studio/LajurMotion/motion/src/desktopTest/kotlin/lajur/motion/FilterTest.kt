package lajur.motion

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.Density
import kotlin.test.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class FilterTest {
    @Test fun geometry(){
        for(i in 0..1000) {
            val f=FilterMotion.frame(i/1000f)
            assertTrue(f.before>=86 && f.after+76<=320 && f.after-f.before>=4)
            assertTrue(f.glyphX-8>=f.cx-f.width/2 && f.glyphX+8<=f.cx+f.width/2)
            if(f.cy-f.height/2<118f) {
                assertTrue(f.cx-f.width/2>=f.before && f.cx+f.width/2<=f.after,"overlap at $i")
            }
        }
    }
    @Test fun dragAndFling(){
        assertEquals(.5f,FilterMotion.drag(0f,38f))
        assertEquals(.5f,FilterMotion.drag(1f,-38f))
        assertTrue(FilterMotion.destination(.41f,190f))
        assertFalse(FilterMotion.destination(.59f,-190f))
        assertEquals(0f,FilterMotion.drag(.4f,-85f))
        assertEquals(1f,FilterMotion.drag(.4f,85f))
    }
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun reversible(){
        var tick by mutableFloatStateOf(0f)
        var back by mutableStateOf(false)
        val scene=ImageComposeScene(width=320,height=216,density=Density(1f)){
            MotionStage(Cue.Chip,Modifier.fillMaxSize(),{Touch(reverse=back)}){tick}
        }
        val all=BufferedImage(960,648,BufferedImage.TYPE_INT_RGB)
        val graphics=all.createGraphics()
        graphics.color=java.awt.Color(28,32,31)
        graphics.fillRect(0,0,all.width,all.height)
        val frames=mutableListOf<BufferedImage>()
        val differences=mutableListOf<String>()
        val allBack=BufferedImage(960,648,BufferedImage.TYPE_INT_RGB)
        val reverseDraw=allBack.createGraphics()
        reverseDraw.color=graphics.color
        reverseDraw.fillRect(0,0,960,648)
        var ns=0L
        try {
            for(dir in listOf(false,true)) {
                back=dir
                for(i in (if(dir)8 downTo 0 else 0..8)){
                    tick=i/8f
                    // Flush snapshot changes before rendering. An offscreen scene has no Android frame dispatcher.
                    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                    scene.render(ns+8000000).close()
                    ns+=16000000
                    val bytes=scene.render(ns).encodeToData()!!.bytes
                    val h=ImageIO.read(bytes.inputStream())
                    if(!dir){
                        frames+=h
                        graphics.drawImage(h,i%3*320,i/3*216,null)
                    } else {
                        reverseDraw.drawImage(h,i%3*320,i/3*216,null)
                    }
                }
            }
        } finally {scene.close();graphics.dispose();reverseDraw.dispose()}
        ImageIO.write(all,"png",File("build/filter.png"))
        ImageIO.write(allBack,"png",File("build/filterBack.png"))
        val stats=StringBuilder()
        for(i in 0..8){
            val x=i%3*320
            val y=i/3*216
            val a=all.getRGB(x,y,320,216,null,0,320)
            val b=allBack.getRGB(x,y,320,216,null,0,320)
            var max=0
            var different=0
            var visible=0
            for(j in a.indices){
                if(a[j]==b[j])continue
                different++
                val delta=(0..2).maxOf{ch->kotlin.math.abs((a[j] shr (8*ch) and 255)-(b[j] shr (8*ch) and 255))}
                max=maxOf(max,delta)
                if(delta>8)visible++
            }
            stats.appendLine("$i different=$different max=$max visible=$visible")
            if(visible>0)differences+="$i: $visible"
        }
        File("build/filterStats.txt").writeText(stats.toString())
        assertTrue(differences.isEmpty(),differences.toString())
        assertEquals(9,frames.map{it.getRGB(0,0,320,216,null,0,320).contentHashCode()}.toSet().size)
    }
}
