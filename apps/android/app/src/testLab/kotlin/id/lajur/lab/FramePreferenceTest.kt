package id.lajur.lab

import android.app.Activity
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FramePreferenceTest {
    @Test fun onlyRequestAdvertisedRates() {
        assertNull(preferredRate(emptySequence()))
        assertNull(preferredRate(sequenceOf(60f, 144f)))
        assertEquals(90f, preferredRate(sequenceOf(90f, 144f, 60f))!!, 0f)
        assertEquals(119.88f, preferredRate(sequenceOf(60f, 119.88f, 90f))!!, 0f)
        assertEquals(120f, preferredRate(sequenceOf(60f, 90f, 120f))!!, 0f)
    }

    @Test fun restoreBothVotesWithoutOverwritingAnotherOwner() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup()
        try {
            val window = activity.get().window
            val view = window.decorView
            val initial = view.requestedFrameRate
            val restore = requireNotNull(applyFramePreference(view, window, 120f))
            assertEquals(120f, window.attributes.preferredRefreshRate, 0f)
            assertEquals(120f, view.requestedFrameRate, 0f)
            assertNull(applyFramePreference(view, window, 90f))
            restore()
            assertEquals(0f, window.attributes.preferredRefreshRate, 0f)
            assertEquals(initial, view.requestedFrameRate, 0f)

            val release = requireNotNull(applyFramePreference(view, window, 120f))
            window.attributes = window.attributes.apply { preferredRefreshRate = 90f }
            view.requestedFrameRate = 90f
            release()
            assertEquals(90f, window.attributes.preferredRefreshRate, 0f)
            assertEquals(90f, view.requestedFrameRate, 0f)
        } finally {
            activity.pause().stop().destroy()
        }
    }

    @Test fun reuseFullSizeArtworkAndKeepEvictedReferencesDrawable() {
        val textures = WalletTextures(RuntimeEnvironment.getApplication().resources, 3 * 1024 * 1024)
        val leather = textures.get(R.drawable.folio_pocket)
        assertSame(leather, textures.get(R.drawable.folio_pocket))
        assertEquals(1074, leather.width)
        assertEquals(666, leather.height)
        textures.get(R.drawable.mandiri_2)
        assertTrue(textures.evictionCount() > 0)
        assertTrue(textures.size() <= textures.maxSize())
        leather.prepareToDraw()
    }
}
