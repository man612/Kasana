package id.lajur.mobile

import androidx.compose.ui.text.AnnotatedString
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class RupiahGroupingTest {
    @Test fun groupingIsPresentationOnlyAndCursorMappingsAreMonotone() {
        val raw="123456789012"
        val transformed=RupiahGrouping('.').filter(AnnotatedString(raw))
        assertEquals("123.456.789.012",transformed.text.text)
        val mapping=transformed.offsetMapping
        for (i in 0..raw.length) {
            val cursor=mapping.originalToTransformed(i)
            assertTrue(cursor in 0..transformed.text.length)
            assertEquals(i,mapping.transformedToOriginal(cursor))
            if(i>0) assertTrue(cursor>=mapping.originalToTransformed(i-1))
        }
        for(i in 1..transformed.text.length)
            assertTrue(mapping.transformedToOriginal(i)>=mapping.transformedToOriginal(i-1))
        assertEquals("123,456",RupiahGrouping(',').filter(AnnotatedString("123456")).text.text)
    }
    @Test fun invalidInputIsNeverSanitizedOrInterpretedAsMoney() {
        listOf("","0","123","1x234","1.234","-5000","12 345").forEach{raw->
            val text=RupiahGrouping('.').filter(AnnotatedString(raw))
            assertEquals(raw,text.text.text)
            assertEquals(raw.length,text.offsetMapping.originalToTransformed(raw.length))
        }
    }
}
