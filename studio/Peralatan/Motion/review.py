from pathlib import Path
import re
d=Path("playground/src/main/kotlin/lajur/play")
s=(d/'Studio.kt').read_text()
m=(d/'MainActivity.kt').read_text()
colors=Path("motion/src/commonMain/kotlin/lajur/motion/Stage.kt").read_text()
s=re.sub('import (android\\.|androidx.activity|lajur.motion).*?\\n','',s)
s=s[:s.index('private fun LajurSpec.export')] + '''
import kotlin.test.*
import androidx.compose.animation.animateColorAsState
import java.io.File
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.input.pointer.*
''' + colors[colors.index("val Paper"):colors.index("private val background")] + m[m.index('internal val Base'):m.index('@Composable private fun Lab')] + s[s.index('@Composable private fun CardBlock'):]
s=s.replace('activity: ComponentActivity, hz: Int','start: Int, hz: Int').replace('mutableIntStateOf(0)','mutableIntStateOf(start)',1)
s=s.replace('activity.readSpec("A", LajurSpec.Default)','LajurSpec.Default').replace('activity.readSpec("B", LajurSpec.Elastic)','LajurSpec.Elastic')
s=re.sub(r'^( +)(val clipboard = activity|activity.saveSpec|clipboard.setPrimaryClip).*?$','',s,flags=re.M)
s=s.replace('Inspector(a,b,hz,activity)','Inspector(a,b,hz)').replace('hz:Int,activity:ComponentActivity','hz:Int')
s=s[:s.index('    DisposableEffect(activity)')] + s[s.index('    CardBlock {',s.index('    DisposableEffect(activity)')):]
s=s[:s.index('                    result=activity.measureMotion')]+'                    result="Desktop"\n'+s[s.index('                } finally {'):]
s+='''
class LabPreview {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun labLayout() {
        repeat(3) { page ->
            val scene = ImageComposeScene(width=720,height=1500,density=Density(2f)) { Studio(page,120) {} }
            try {
                repeat(5) { scene.render(it * 16000000L) }
                val bytes=scene.render(100000000L).encodeToData()!!.bytes
                File("build/page-$page.png").writeBytes(bytes)
                assertTrue(bytes.size>10000)
            } finally { scene.close() }
        }
    }
}
'''
Path("build/preview/LabPreview.kt").write_text(s)
