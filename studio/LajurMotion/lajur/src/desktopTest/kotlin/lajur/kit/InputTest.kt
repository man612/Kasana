package lajur.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.*
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.unit.*
import kotlin.test.*

@OptIn(ExperimentalComposeUiApi::class)
class InputTest {
    private class Rig(content: @Composable () -> Unit) : AutoCloseable {
        val scene = ImageComposeScene(width=300,height=100,density=Density(1f),content=content)
        private var ms = 0L
        fun draw(name: String? = null): Int {
            ms += 16
            Snapshot.sendApplyNotifications()
            val bytes = scene.render(ms*1000000).encodeToData()!!.bytes
            if (name!=null) java.io.File("build/$name.png").writeBytes(bytes)
            return bytes.contentHashCode()
        }
        init { repeat(3) { draw() } }
        fun send(type: PointerEventType, x: Float, y: Float = 40f) {
            scene.sendPointerEvent(type,Offset(x,y), timeMillis=ms, type=PointerType.Touch)
            draw()
        }
        override fun close() { scene.close() }
    }

    @Test fun dragReverseCancelAndTap() {
        var saved by mutableFloatStateOf(.5f)
        var commits = 0
        val trace = mutableListOf<Float>()
        Rig {
            LajurMagnet(saved,4,{ saved=it; commits++ },Modifier.fillMaxSize(),{ trace.add(it) }) { _, _ -> }
        }.use { r ->
            r.send(PointerEventType.Press,150f)
            r.send(PointerEventType.Move,265f)
            r.send(PointerEventType.Move,40f)
            r.send(PointerEventType.Release,10f)
            assertEquals(0f,saved)
            assertTrue(trace.first() > trace.last())
            r.send(PointerEventType.Press,60f)
            r.send(PointerEventType.Move,62f,95f)
            r.send(PointerEventType.Release,62f,95f)
            assertEquals(1,commits)
            r.send(PointerEventType.Press,230f)
            r.send(PointerEventType.Release,230f)
            assertEquals(.75f,saved)
            assertEquals(2,commits)
        }
    }

    @Test fun releaseRapidClicksAndCancel() {
        var taps=0
        lateinit var focus: androidx.compose.ui.focus.FocusManager
        Rig {
            focus=androidx.compose.ui.platform.LocalFocusManager.current
            Box(Modifier.size(160.dp,80.dp).lajurClick { taps++ }.background(Color.Red))
        }.use { r ->
            val initial=r.draw("normal")
            r.send(PointerEventType.Press,70f)
            repeat(10) { r.draw() }
            assertNotEquals(initial,r.draw("down"))
            r.send(PointerEventType.Move,290f)
            r.send(PointerEventType.Release,290f)
            assertEquals(0,taps)
            repeat(12) {
                r.send(PointerEventType.Press,70f)
                r.send(PointerEventType.Release,70f)
            }
            assertEquals(12,taps)
            // Compare idle states with no keyboard focus or pointer indication.
            focus.clearFocus(force=true)
            r.send(PointerEventType.Exit,290f)
            repeat(70) { r.draw() }
            assertEquals(initial,r.draw("released"))
        }
    }
}
