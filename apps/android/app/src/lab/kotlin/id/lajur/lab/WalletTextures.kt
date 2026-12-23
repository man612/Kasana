package id.lajur.lab

import android.content.res.Resources
import android.util.LruCache
import androidx.annotation.DrawableRes
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

// Keep only packaged WebP pixels, never rendered cards or account data.
// Android's LruCache creates outside its lock, so a tap cannot block on
// an unrelated decode in the worker. Drawn bitmaps outlive eviction safely.
internal class WalletTextures(private val resources: Resources, bytes: Int = 10 * 1024 * 1024) :
    LruCache<Int, ImageBitmap>(bytes) {
    override fun sizeOf(key: Int, value: ImageBitmap) = value.asAndroidBitmap().allocationByteCount
    override fun create(key: Int) = ImageBitmap.imageResource(resources, key).also { it.prepareToDraw() }
}

internal val LocalWalletTextures = staticCompositionLocalOf<WalletTextures?> { null }

@Composable
internal fun walletTexture(@DrawableRes id: Int): ImageBitmap {
    val textures = LocalWalletTextures.current ?: return ImageBitmap.imageResource(id)
    return remember(textures, id) { textures.get(id) }
}

@Composable
internal fun rememberWalletTextures(ledger: Ledger?, warm: Boolean): WalletTextures? {
    if (ledger == null) return null
    val resources = LocalContext.current.resources
    val textures = remember(resources, LocalConfiguration.current) { WalletTextures(resources) }
    // Prepare just the four faces used by AccountLayers after Dashboard's
    // first frame. A direct visit always draws the original full-size image.
    if (warm) LaunchedEffect(textures, ledger) {
        withFrameNanos { }
        withContext(Dispatchers.Default) {
            for (entry in AccountMix(ledger.activeBalances()).positive.take(4)) {
                ensureActive()
                entry.key.artwork()?.resource?.let { textures.get(it) }
            }
        }
    }
    return textures
}
