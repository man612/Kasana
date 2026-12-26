package id.lajur.mobile

import kotlin.test.Test
import kotlin.test.assertContentEquals

class DigitMotionTest {
    @Test fun separatorsAndStablePlacesDoNotTravel() {
        assertContentEquals(intArrayOf(2,6),movingPlaces("Rp1.240","Rp2.249",false))
        assertContentEquals(intArrayOf(2),movingPlaces("Rp999","Rp1.999",false))
        assertContentEquals(intArrayOf(),movingPlaces("−Rp1.000","Rp1,000",false))
        assertContentEquals(intArrayOf(),movingPlaces("Rp100","",false))
    }

    @Test fun editingNeverRollsTheCursorOrSeparator() {
        assertContentEquals(intArrayOf(4), movingPlaces("123","1.234",true))
        assertContentEquals(intArrayOf(), movingPlaces("1.234","123",true))
        assertContentEquals(intArrayOf(2), movingPlaces("1.234","1.734",true))
    }
}
