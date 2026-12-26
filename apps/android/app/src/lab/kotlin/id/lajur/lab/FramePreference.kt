package id.lajur.lab

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.PowerManager
import android.view.View
import android.view.Window
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect

// Prefer a real mode at the current resolution. A faster panel need not
// support 120 Hz, and selecting a mode ID could change its resolution.
internal fun preferredRate(rates: Sequence<Float>): Float? =
    rates.filter { it > 60f && it <= 120.1f }.maxOrNull()

// A View vote alone did not produce 120 Hz during tap transitions on G45.
// Keep the window preference scoped to foreground use and yield to power saver.
@Composable
internal fun PreferFastFrames(enabled: Boolean): Boolean {
    val view = LocalView.current
    val window = LocalActivity.current?.window ?: return false
    if (!view.isHardwareAccelerated) return false
    val context = view.context
    val power = remember(context) { context.getSystemService(PowerManager::class.java) }
    var saving by remember(power) { mutableStateOf(power.isPowerSaveMode) }
    LifecycleResumeEffect(view, window, enabled) {
        var restore: (() -> Unit)? = null
        fun update() {
            saving = power.isPowerSaveMode
            if (saving || !enabled) {
                restore?.invoke()
                restore = null
            } else if (restore == null) {
                restore = requestFastFrames(view, window)
            }
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = update()
        }
        ContextCompat.registerReceiver(context, receiver,
            IntentFilter(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        update()
        onPauseOrDispose {
            context.unregisterReceiver(receiver)
            restore?.invoke()
        }
    }
    return saving
}

private fun requestFastFrames(view: View, window: Window): (() -> Unit)? {
    val display = view.display ?: return null
    val mode = display.mode
    val rate = preferredRate(display.supportedModes.asSequence()
        .filter { it.physicalWidth == mode.physicalWidth && it.physicalHeight == mode.physicalHeight }
        .map { it.refreshRate }) ?: return null
    return applyFramePreference(view, window, rate)
}

internal fun applyFramePreference(view: View, window: Window, rate: Float): (() -> Unit)? {
    val params = window.attributes
    if (params.preferredDisplayModeId != 0 || params.preferredRefreshRate != 0f) return null
    params.preferredRefreshRate = rate
    window.attributes = params
    val original = if (Build.VERSION.SDK_INT >= 35) view.requestedFrameRate else null
    if (Build.VERSION.SDK_INT >= 35) view.requestedFrameRate = rate
    return {
        val current = window.attributes
        if (current.preferredRefreshRate == rate) {
            current.preferredRefreshRate = 0f
            window.attributes = current
        }
        if (Build.VERSION.SDK_INT >= 35 && original != null && view.requestedFrameRate == rate) {
            view.requestedFrameRate = original
        }
    }
}
