package id.lajur.lab

import id.lajur.mobile.LocalLajurUi

import android.app.ActivityManager
import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.*
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.lifecycle.ViewModel
import kotlin.coroutines.CoroutineContext

internal enum class MotionProfile { Quick, System, Reduced }

// No Context or book state. Keep the user's session choice across rotation.
internal class MotionPreferences : ViewModel() {
    var profile by mutableStateOf(MotionProfile.Quick)
}

// The Android window and deterministic Compose rules both supply this same context element.
// Base specs stay in design milliseconds. Never multiply an already scaled animation spec.
internal class MotionClock(val preferences: MotionPreferences = MotionPreferences()) : MotionDurationScale {
    var animator by mutableFloatStateOf(1f)
    var lightweight by mutableStateOf(false)
    var studioSpeed by mutableFloatStateOf(1f)

    var designScale by mutableFloatStateOf(1f)
    override val scaleFactor: Float
        get() = if (lightweight || animator <= 0f || !animator.isFinite()) 0f
        else when (preferences.profile) {
            MotionProfile.Quick -> Motion.QuickScale
            MotionProfile.System -> animator
            MotionProfile.Reduced -> 0f
        } * designScale / studioSpeed.coerceIn(.25f, 2f)

    fun read(resolver: ContentResolver) {
        animator = Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
    }
}

// Hosts that already own the frame clock (Compose tests) install the scale in effectContext.
internal interface MotionClockHost { val motionClock: MotionClock }

internal val LocalMotionClock = staticCompositionLocalOf<MotionClock?> { null }
internal val LocalMotionEffects = staticCompositionLocalOf { false }

@Composable
internal fun MotionEnvironment(lightweight: Boolean, content: @Composable () -> Unit) {
    val resolver = LocalContext.current.contentResolver
    val clock = (LocalActivity.current as? MainActivity)?.motionClock
        ?: remember(resolver) { MotionClock().also { it.read(resolver) } }
    DisposableEffect(resolver, clock) {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) = clock.read(resolver)
        }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        clock.read(resolver)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    val scale = LocalLajurUi.current.motion.durationScale
    SideEffect {
        clock.lightweight = lightweight
        clock.designScale = scale
    }
    val reduced = lightweight || scale == 0f || clock.scaleFactor == 0f
    CompositionLocalProvider(LocalMotionClock provides clock, LocalReducedMotion provides reduced,
        id.lajur.mobile.LocalAmountMotion provides !reduced, content = content)
}

@Composable
internal fun allowMotionEffects(powerSaving: Boolean): Boolean {
    val context = LocalContext.current
    val capable = remember(context) {
        Build.VERSION.SDK_INT >= 31 && !context.getSystemService(ActivityManager::class.java).isLowRamDevice
    }
    return capable && LocalView.current.isHardwareAccelerated && !powerSaving && !LocalReducedMotion.current
}

@Composable
internal fun MotionProfilePicker() {
    val clock = LocalMotionClock.current ?: return
    val s = style
    Label(s("Gerakan sesi ini", "Motion for this session"), 16, true)
    ChoiceSegments(listOf(s("Cepat", "Quick"), s("Sistem", "System"), s("Minim", "Reduced")),
        clock.preferences.profile.ordinal, tag = { "motion-profile-$it" }) {
        clock.preferences.profile = MotionProfile.entries[it]
    }
    if (clock.animator <= 0f || clock.lightweight) {
        Label(s("Gerakan dimatikan oleh sistem atau mode ringan.",
            "Motion is off in Android or lightweight mode."), 13, color = s.muted)
    }
}

// Manual integrators receive design milliseconds. Use the current scale per frame so changing
// the speed never rewrites elapsed time. Compose specs already do their own conversion.
internal fun CoroutineContext.motionDeltaMillis(nanos: Long): Float {
    val scale = this[MotionDurationScale]?.scaleFactor ?: 1f
    return if (scale > 0f) nanos.coerceAtLeast(0L) / 1_000_000f / scale else Float.POSITIVE_INFINITY
}
