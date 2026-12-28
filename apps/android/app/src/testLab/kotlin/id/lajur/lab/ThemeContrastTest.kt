package id.lajur.lab

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import org.junit.Assert.*
import org.junit.Test

class ThemeContrastTest {
    private fun ratio(a:Color,b:Color):Float {
        val aa=a.luminance();val bb=b.luminance()
        return (maxOf(aa,bb)+.05f)/(minOf(aa,bb)+.05f)
    }
    @Test fun surfaceVariantsKeepContrastAndFinancialColorsInBothModes() {
        for(dark in listOf(false,true)) for(accent in InterfaceAccent.entries) {
            val base=Style(dark,false,accent)
            for(tone in SurfaceTone.entries) {
                val s=Style(dark,false,accent,tone=tone)
                assertEquals(base.canvas,s.canvas)
                assertEquals(base.green,s.green)
                assertEquals(base.red,s.red)
                assertEquals(base.blue,s.blue)
                assertNotEquals(s.card,s.sheetCard)
                assertNotEquals(s.popup,s.sheetCard)
                assertNotEquals(s.sheetCard,s.field)
                if(tone!=SurfaceTone.Classic) {
                    val layers=listOf(s.popup,s.card,s.sheetCard,s.field).map { it.luminance() }
                    assertTrue("$tone order $layers",layers.zipWithNext().all{(a,b)->if(dark)a<b else a>b})
                }
                for(face in listOf(s.card,s.popup,s.sheetCard,s.field))
                    for(ink in listOf(s.text,s.muted,s.green,s.red,s.blue))
                        assertTrue("$tone $dark $ink $face contrast="+ratio(ink,face),ratio(ink,face)>=4.5f)
            }
        }
    }

    @Test fun canonicalMobileSurfacesAndSemanticTextStayReadable() {
        for(dark in listOf(false,true)) for(accent in InterfaceAccent.entries) {
            val s=Style(dark,false,accent)
            assertEquals(if(dark) Color(0xff000000) else Color(0xfff2f2f7),s.canvas)
            assertEquals(if(dark) Color(0xff1b1b19) else Color.White,s.card)
            assertEquals(if(dark) Color(0xff242422) else Color(0xffededf0),s.field)
            assertNotEquals(s.popup,s.sheetCard)
            if(dark) {
                assertEquals(Color(0xff111110),s.popup)
                assertEquals(Color(0xff1d1d1b),s.sheetCard)
                assertEquals(Color.White,s.text)
                assertEquals(Color(0xff35c77d),s.green)
                assertEquals(Color(0xffff6c70),s.red)
                assertEquals(when(accent) {
                    InterfaceAccent.Blue -> Color(0xff4f97ef)
                    InterfaceAccent.Purple -> Color(0xffb58af7)
                    InterfaceAccent.Green -> Color(0xff36c59c)
                },s.blue)
            }
            assertTrue(ratio(s.actionText,s.text)>=4.5f)
            for(surface in listOf(s.canvas,s.card,s.field,s.popup,s.sheetCard)) {
                for(ink in listOf(s.text,s.muted,s.green,s.red,s.blue))
                    assertTrue("Theme dark=$dark ink=$ink surface=$surface ratio=${ratio(ink,surface)}",ratio(ink,surface)>=4.5f)
            }
        }
    }
    @Test fun customMonogramsKeepHueWhenReadableAndPassContrastWhenDark() {
        val surface=Style(true,false).field
        val tones=listOf(Color(0xffe8b32d),Color(0xff035048),Color(0xff184f9c),Color.Black,Color.White)
        for(tone in tones) {
            val backing=tone.copy(.10f).compositeOver(surface)
            assertTrue(ratio(accountMarkInk(tone,surface),backing)>=4.5f)
        }
        assertEquals(tones.first(),accountMarkInk(tones.first(),surface))
    }
    @Test fun nativeTypeHasDistinctHeadingBodyAndExactMoneyRoles() {
        assertEquals(FontFamily.SansSerif,lajurType(26,true).fontFamily)
        assertEquals(28.sp,lajurType(26,true).fontSize)
        assertEquals(FontWeight.Bold,lajurType(26,true).fontWeight)
        assertEquals(15.sp,lajurType(14).fontSize)
        assertEquals(FontWeight.Normal,lajurType(14).fontWeight)
        assertEquals(38.sp,lajurType(36,true).fontSize)
        assertEquals(FontWeight.Bold,lajurType(36,true).fontWeight)
        assertEquals("tnum",lajurType(36,true).fontFeatureSettings)
    }
}
