package lajur.fokus

import androidx.compose.ui.*
import androidx.compose.ui.unit.Density
import java.io.File
import kotlin.test.*

class FocusTest {
    @OptIn(ExperimentalComposeUiApi::class)
    @Test fun desktopIntegration() {
        for (width in listOf(320,440)) {
            val scene = ImageComposeScene(width=width,height=560,density=Density(1f)) { Focus() }
            try {
                scene.render(0L)
                val png = scene.render(20_000_000L).encodeToData()!!.bytes
                assertTrue(png.size>2000)
                File("build/fokus-$width.png").writeBytes(png)
            } finally { scene.close() }
        }
    }
}
