package lajur.play

import android.app.Activity
import android.os.*
import android.view.*
import kotlinx.coroutines.*

@Suppress("DEPRECATION")
fun Activity.preferFastScreen():Float {
    val display=windowManager.defaultDisplay
    val mode=display.mode
    val best=display.supportedModes.filter{
        it.physicalWidth==mode.physicalWidth && it.physicalHeight==mode.physicalHeight && it.refreshRate<=120.5f
    }.maxByOrNull{it.refreshRate} ?: mode
    window.attributes=window.attributes.apply{
        preferredDisplayModeId=best.modeId
        preferredRefreshRate=best.refreshRate
    }
    return best.refreshRate
}

/** Counts frames submitted by this window. No claims on panel presentation. */
@Suppress("DEPRECATION")
suspend fun Activity.measureFrames(p:Player):String=measureMotion { p.loop() }

@Suppress("DEPRECATION")
suspend fun Activity.measureMotion(run: suspend () -> Unit):String=coroutineScope {
    val times=mutableListOf<Long>()
    val durations=mutableListOf<Long>()
    var lost=0
    val listener=Window.OnFrameMetricsAvailableListener{_,m,drops->
        val time=m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP)
        val total=m.getMetric(FrameMetrics.TOTAL_DURATION)
        if(time>0 && total>0 && time>(times.lastOrNull()?:0L)){
            times.add(time)
            durations.add(total)
        }
        lost+=drops
    }
    val runner=launch{run()}
    try{
        delay(500)
        if(!runner.isActive)return@coroutineScope "Animasi sistem dimatikan"
        window.addOnFrameMetricsAvailableListener(listener,Handler(Looper.getMainLooper()))
        try{delay(5000)}finally{window.removeOnFrameMetricsAvailableListener(listener)}
        val hz=windowManager.defaultDisplay.refreshRate
        if(times.size<8)return@coroutineScope "Sampel frame belum cukup"
        val fps=(times.size-1)*1e9/(times.last()-times.first())
        val p95=durations.sorted()[((durations.size-1)*.95).toInt()]/1e6
        "%.1f fps · %.0f Hz · P95 %.1f ms · %d hilang".format(fps,hz,p95,lost)
    }finally{
        runner.cancelAndJoin()
    }
}
