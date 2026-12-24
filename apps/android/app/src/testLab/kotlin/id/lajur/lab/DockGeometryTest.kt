package id.lajur.lab

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DockGeometryTest {
    @Test fun addWaterFollowsVerticalScrollWithoutConsumingIt() {
        val current = AddCurrent(2f)
        fun drag(x: Float, y: Float) {
            assertEquals(Offset.Zero, current.onPostScroll(Offset(x, y), Offset(0f, 50f), NestedScrollSource.UserInput))
        }
        drag(250f, 0f)
        assertEquals(0f, current.turns, .001f)
        drag(0f, 250f)
        assertEquals(-.1f, current.turns, .001f)
        drag(0f, -250f)
        assertEquals(0f, current.turns, .001f)
    }

    @Test fun dockPartitionsOneTrackDuringJumpAndReversal() {
        for (width in listOf(164f, 224f, 294f, 430f)) {
            for (frame in (-4..34) + (34 downTo -4)) {
                val geometry = DockGeometry(width, frame / 10f)
                val lowerBound = minOf(width / 4f, 48f)
                assertTrue(geometry.highlightLeft >= 0f)
                assertTrue(geometry.highlightLeft + geometry.highlightWidth <= width + .001f)
                var expectedLeft = 0f
                for (tab in 0..3) {
                    val cell = geometry.width(tab)
                    assertTrue(cell >= lowerBound)
                    assertEquals(expectedLeft, geometry.left(tab), .001f)
                    expectedLeft += cell
                }
                assertEquals(width, expectedLeft, .001f)
            }
        }
    }

    @Test fun settledTrackHasOneExpandedSelectedCellAndAlignedHighlight() {
        for (selected in 0..3) {
            val geometry = DockGeometry(294f, selected.toFloat())
            assertEquals(geometry.left(selected), geometry.highlightLeft, .001f)
            for (tab in 0..3) {
                val expected = if (tab == selected) 112f else (294f - 112f) / 3f
                assertEquals(expected, geometry.width(tab), .001f)
                assertEquals(tab == selected, geometry.highlightedCenter(tab))
            }
        }
    }
}
