package lajur.motion

import kotlin.test.*
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.unit.Density

class GestureTest {
    @Test fun snapToAllBarsAndDismiss(){
        for (i in 0..6) {
            val x=(51f+i*36+9)/320
            val picker=ChartPicker()
            picker.follow(x)
            repeat(24){picker.advance(1/120f)}
            assertEquals(1f,picker.reveal)
            picker.release(x)
            repeat(50){picker.advance(1/120f)}
            assertEquals(i.toFloat(),picker.position,.001f)
            repeat(72){picker.advance(1/120f)}
            assertEquals(0f,picker.reveal)
        }
    }
    @Test fun reverseWhileMoving(){
        val p=ChartPicker()
        p.follow(1f)
        repeat(3){p.advance(1/120f)}
        val x=p.position
        assertTrue(x>0 && x<6)
        p.follow(0f)
        assertEquals(x,p.position)
        repeat(40){p.advance(1/120f);assertTrue(p.position in 0f..6f)}
        assertEquals(0f,p.position,.001f)
        p.follow(1f)
        p.advance(.01f,reduced=true)
        assertEquals(6f,p.position)
    }
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun dragMovesWithFrozenClock(){
        val p=ChartPicker(2f,1f)
        var input by mutableStateOf(Touch(tracking=true))
        val scene=ImageComposeScene(width=320,height=216,density=Density(1f)){
            MotionStage(Cue.Tip,Modifier.fillMaxSize(),{input}){1f}
        }
        val hashes=mutableSetOf<Int>()
        try{
            p.follow((51+3*36)/320f)
            repeat(14){
                p.advance(1/120f)
                input=Touch(x=p.position/6,force=p.reveal,tracking=true)
                hashes+=scene.render(it*8333333L).encodeToData()!!.bytes.contentHashCode()
            }
        }finally{scene.close()}
        assertTrue(hashes.size>=6,"Frames: "+hashes.size)
    }
}
