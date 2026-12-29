package lajur.motion

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.Density
import kotlin.test.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

class RenderTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun renderAll() {
        var item by mutableStateOf(Cue.Expand)
        var reverse by mutableStateOf(false)
        var tick by mutableFloatStateOf(0f)
        val scene=ImageComposeScene(width=320,height=216,density=Density(1f)){
            MotionStage(item,Modifier.fillMaxSize(),{Touch(reverse=reverse)},blur=!reverse){tick}
        }
        val all=BufferedImage(320*6,216*10,BufferedImage.TYPE_INT_RGB)
        val graphics=all.createGraphics()
        graphics.color=java.awt.Color(28,32,31)
        graphics.fillRect(0,0,all.width,all.height)
        var clock=0L
        val missing=mutableListOf<String>()
        try {
            for (back in listOf(false,true)) {
              reverse=back
              for (cue in Cue.entries) {
                item=cue
                val samples=mutableSetOf<Int>()
                for (phase in listOf(0f,.11f,.32f,.55f,.78f,1f)){
                    tick=phase
                    clock+=20000000
                    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                    scene.render(clock-1)
                    val bytes=scene.render(clock).encodeToData()!!.bytes
                    samples+=bytes.contentHashCode()
                    if (!back && phase==.55f) graphics.drawImage(ImageIO.read(bytes.inputStream()),cue.ordinal%6*320,cue.ordinal/6*216,null)
                }
                if(samples.size<2)missing+=cue.name+":"+back
              }
            }
        } finally {scene.close();graphics.dispose()}
        val f=File("build/contact.png")
        f.parentFile.mkdirs()
        ImageIO.write(all,"png",f)
        assertEquals(57,Cue.entries.size)
        assertTrue(missing.isEmpty(),"Static: $missing")
    }
}
