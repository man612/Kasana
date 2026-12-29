package lajur.motion

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.*
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import kotlin.test.*
import lajur.kit.*
import lajur.samples.*

@OptIn(ExperimentalComposeUiApi::class)
class ExamplesTest {
    private class Rig(id:Int,reduced:Boolean=false) : AutoCloseable {
        val state=ExampleState(id)
        var clock=0L
        val scene=ImageComposeScene(width=300,height=260,density=Density(1f)) {
            LajurMotion(LajurSpec(reduced=reduced)) {
                ExamplePane(state,Modifier.fillMaxSize().background(Color(0xff1c201f)))
            }
        }
        fun render(ms:Int=16):ByteArray {
            clock+=ms
            Snapshot.sendApplyNotifications()
            scene.render(clock*1000000-1)
            return scene.render(clock*1000000).encodeToData()!!.bytes
        }
        fun advance(ms:Int=32) {
            clock+=ms
            Snapshot.sendApplyNotifications()
            scene.render(clock*1000000)
        }
        fun send(type:PointerEventType,x:Int,y:Int) {
            scene.sendPointerEvent(type,Offset(x.toFloat(),y.toFloat()),timeMillis=clock,type=PointerType.Touch)
            advance(20)
        }
        fun act(p:TouchPath) {
            send(PointerEventType.Press,p.x,p.y)
            if(p.drag) for(i in 1..12) send(PointerEventType.Move,
                p.x+(p.toX-p.x)*i/12,p.y+(p.toY-p.y)*i/12)
            send(PointerEventType.Release,p.toX,p.toY)
        }
        override fun close() { scene.close() }
    }
    @Test fun perComponent() {
        assertEquals(57,examples.map{it.api}.distinct().size)
        val sheet=BufferedImage(300*6,260*10,BufferedImage.TYPE_INT_RGB)
        val g=sheet.createGraphics()
        val report=File("build/compose.tsv")
        report.writeText("id\tapi\tinitial\taction\tfollowup\tresult\n")
        val failures=mutableListOf<String>()
        for(id in 1..57) {
            Rig(id).use { r ->
                r.advance()
                val before=r.render(640)
                val init=r.state.snapshot()
                val path=primaryPath(id)
                r.act(path)
                repeat(3){r.advance(45)}
                val intermediate=r.render()
                // Desktop scenes have no software keyboard. Input commits run on Android.
                val result=when(id) {
                    39,55 -> if(r.state.focused)"focused" else "no focus"
                    else -> r.state.snapshot()
                }
                val target=when(id) { 37->"1";39,55->"focused";else->expected(id) }
                repeat(4){r.advance(130)}
                val after=r.render()
                g.drawImage(ImageIO.read(after.inputStream()),(id-1)%6*300,(id-1)/6*260,null)
                val next=if(id==37) null else followUp(id)
                if(next!=null) {r.act(next.first);repeat(4){r.advance(96)}}
                val back=r.state.snapshot()
                val changed=!before.contentEquals(intermediate) || !before.contentEquals(after)
                val ok=result==target && (next==null || next.second==back) && (changed || id in listOf(5,6,19,55))
                val trace="$id\t${examples[id-1].api}\t$init\t$result\t$back\t${if(ok)"PASS" else "CHECK"}"
                report.appendText(trace+"\n")
                if(!ok) failures.add("$trace expected $target then ${next?.second} changed=$changed")
            }
        }
        g.dispose()
        ImageIO.write(sheet,"png",File("build/compose.png"))
        assertTrue(failures.isEmpty(),failures.joinToString("\n"))
    }

    @Test fun reducedMotionAndBoundaryData() {
        for(id in 1..57) Rig(id,true).use { r ->
            r.advance(); r.state.toggle(); r.advance(); r.state.toggle(); r.advance()
        }
        val scene=ImageComposeScene(width=246,height=480,density=Density(1f,1.4f)) {
            Column {
                LajurLineChart(emptyList(),0,{})
                LajurChartPicker(listOf(Long.MIN_VALUE,0,Long.MAX_VALUE),2,{})
                LajurLineChart(listOf(100),0,{})
                LajurPager(0,0,{})
                LajurTabs(emptyList(),0,{})
                LajurReorder(emptyList<Int>(),{it},{_,_->}){}
            }
        }
        try { scene.render(0L); scene.render(20_000_000L) } finally { scene.close() }
    }
}
