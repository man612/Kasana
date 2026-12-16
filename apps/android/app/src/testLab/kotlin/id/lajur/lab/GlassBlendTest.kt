package id.lajur.lab

import org.junit.Assert.*
import org.junit.Test

class GlassBlendTest {
    @Test fun opticalRimTransmitsMoreBackdropThanReadableCenter(){
        listOf(.81f,.85f,.87f,.93f).forEach{tint->
            val layer=glassBlend(tint)
            assertTrue(layer.edge>=.50f && layer.edge<=.74f)
            assertTrue(layer.inner in 0f..1f)
            assertTrue(layer.center>=.92f)
            assertTrue(layer.center-layer.edge>=.20f)
        }
    }
}
