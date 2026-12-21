package id.lajur.lab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import org.junit.Assert.*
import org.junit.Test

class ThemeContrastTest {
    private fun ratio(a:Color,b:Color):Float {
        val aa=a.luminance();val bb=b.luminance()
        return (maxOf(aa,bb)+.05f)/(minOf(aa,bb)+.05f)
    }
    @Test fun canonicalMobileSurfacesAndSemanticTextStayReadable() {
        for(dark in listOf(false,true)) for(accent in InterfaceAccent.entries) {
            val s=Style(dark,false,accent)
            assertEquals(if(dark) Color(0xff0b0c0e) else Color(0xfff2f2f7),s.canvas)
            assertEquals(if(dark) Color(0xff1b1d20) else Color.White,s.card)
            assertEquals(if(dark) Color(0xff292c30) else Color(0xffededf0),s.field)
            assertNotEquals(s.popup,s.sheetCard)
            assertTrue(ratio(s.actionText,s.text)>=4.5f)
            for(surface in listOf(s.canvas,s.card,s.field,s.popup,s.sheetCard)) {
                for(ink in listOf(s.text,s.muted,s.green,s.red,s.blue))
                    assertTrue("Theme dark=$dark ink=$ink surface=$surface ratio=${ratio(ink,surface)}",ratio(ink,surface)>=4.5f)
            }
        }
    }
}
