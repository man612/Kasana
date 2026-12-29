package lajur.play

import android.app.Activity
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect as AndroidRect
import android.os.*
import android.view.*
import android.view.inputmethod.EditorInfo
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.geometry.Rect
import kotlinx.coroutines.*
import java.io.File
import kotlin.coroutines.resume
import kotlin.math.roundToInt
import lajur.samples.*

/** Runs only in this app on an explicit test-button click. No global input or screenshot permission. */
internal class DeviceAudit(private val activity:Activity,private val host:View) {
    var bounds=Rect.Zero
    var windowBounds=Rect.Zero
    var popup:View?=null
    var popBounds=Rect.Zero

    private suspend fun touch(path:TouchPath,cancel:Boolean=false,hold:Long=36,
                              button:View?=null,beforeUp:suspend ()->Unit={}) {
        val view=button ?: host
        val rect=if(button!=null)popBounds else bounds
        check(view.isAttachedToWindow && rect.width>0 && rect.height>0)
        val start=SystemClock.uptimeMillis()
        fun send(action:Int,f:Float) {
            val x=(path.x+(path.toX-path.x)*f)/300f
            val y=(path.y+(path.toY-path.y)*f)/260f
            val event=MotionEvent.obtain(start,SystemClock.uptimeMillis(),action,
                rect.left+rect.width*x,rect.top+rect.height*y,0)
            event.source=InputDevice.SOURCE_TOUCHSCREEN
            try { view.dispatchTouchEvent(event) } finally {event.recycle()}
        }
        send(MotionEvent.ACTION_DOWN,0f)
        var ended=false
        try {
            if(path.drag) for(i in 1..12) {
                delay(15)
                send(MotionEvent.ACTION_MOVE,i/12f)
            }
            delay(hold)
            beforeUp()
            send(if(cancel)MotionEvent.ACTION_CANCEL else MotionEvent.ACTION_UP,1f)
            ended=true
        } finally { if(!ended)send(MotionEvent.ACTION_CANCEL,1f) }
    }

    private suspend fun image(file:File,secondary:Boolean=false):Boolean {
        val target=if(secondary)popup else null
        val dest=Bitmap.createBitmap(300,260,Bitmap.Config.ARGB_8888)
        val result=if(target!=null && target.width>0 && target.height>0) {
            val canvas=Canvas(dest)
            canvas.drawColor(0xff1c201f.toInt())
            val scale=minOf(300f/target.width,260f/target.height)
            canvas.translate((300-target.width*scale)/2,(260-target.height*scale)/2)
            canvas.scale(scale,scale)
            target.draw(canvas)
            PixelCopy.SUCCESS
        } else {
            val r=windowBounds
            val rect=AndroidRect(r.left.roundToInt(),r.top.roundToInt(),r.right.roundToInt(),r.bottom.roundToInt())
            suspendCancellableCoroutine<Int> { continuation ->
                PixelCopy.request(activity.window,rect,dest,{ code ->
                    if(continuation.isActive)continuation.resume(code)
                },Handler(Looper.getMainLooper()))
            }
        }
        if(result!=PixelCopy.SUCCESS)return false
        return withContext(Dispatchers.IO) {
            file.outputStream().use { dest.compress(Bitmap.CompressFormat.PNG,100,it) }.also {dest.recycle()}
        }
    }

    private fun commit(text:String):Boolean {
        val editor=host.onCreateInputConnection(EditorInfo()) ?: return false
        return editor.commitText(text,1)
    }

    suspend fun execute(range:IntRange, show:(ExampleState)->Unit, status:(String)->Unit):String {
        val folder=File(activity.getExternalFilesDir(null) ?: activity.filesDir,
            if(range.count()==57)"audit-57" else "audit-${range.first}-single")
        check(folder.isDirectory || folder.mkdirs())
        val log=File(folder,"results.tsv")
        val failures=mutableListOf<Int>()
        val started=SystemClock.elapsedRealtime()
        log.writeText("id\tapi\tinitial\tcancel\taction\texpected\treturn\ttarget\textra\tproof\tstatus\n")
        for(id in range) {
            currentCoroutineContext().ensureActive()
            val s=ExampleState(id)
            val number=id.toString().padStart(2,'0')
            popup=null
            popBounds=Rect.Zero
            status("Audit $number / 57   ·   ${failures.size} perlu diperiksa")
            show(s)
            withFrameNanos { }
            withFrameNanos { }
            delay(80)
            val path=primaryPath(id)
            val modal=id==5 || id==6
            val initial=s.snapshot()
            var evidence=0
            suspend fun capture(suffix:String,window:Boolean=false) {
                if(image(File(folder,"$number-$suffix.png"),window))evidence++
            }
            capture("a")
            // A focus request itself is the intended result of a down for fields.
            val cancellable=id !in listOf(19,38,39,55)
            if(cancellable) {
                touch(path,cancel=true,hold=18)
                delay(if(path.drag)230 else 50)
            }
            val afterCancel=if(cancellable)s.snapshot() else "-"
            val hold=if(id==36)220L else 36L
            var previewOk=true
            val captureDown=id in listOf(11,18,19,34,35,36,41,44,46,53,56)
            touch(path,hold=hold) {
                if(captureDown) capture("b")
                if(id==35)previewOk=s.preview>.97f && s.n==0
            }
            delay(when(id){39,55 -> 300L; 5,6 -> 150L; else -> 75L})
            if(id==39 || id==55) {
                commit(if(id==39)"Sarapan" else "845000")
                delay(95)
            }
            if(!captureDown)capture("b",modal)
            delay(when(id) {37 -> 700L; 13,26,31 -> 510L;else -> 260L})
            val result=s.snapshot()
            capture("c",modal)
            val follow=followUp(id)
            var target=follow?.second ?: "-"
            var back="-"
            when {
                modal -> {
                    target=if(id==5)"Terbaru" else "ok"
                    val dialog=popup
                    if(dialog!=null && !popBounds.isEmpty) touch(TouchPath(),button=dialog)
                    delay(180)
                    back=if(s.n==0)s.text else "open"
                }
                id==55 -> {
                    commit("x")
                    delay(75)
                    target="len=6"
                    back=s.snapshot()
                }
                id==39 -> {
                    commit("!")
                    delay(75)
                    target="len=8"
                    back=s.snapshot()
                }
                id==13 -> {
                    touch(TouchPath(84,130))
                    delay(260)
                    commit("Kopi")
                    delay(80)
                    back=s.snapshot()
                    target="len=4"
                }
                id==19 -> {
                    touch(path.back(),cancel=true)
                    delay(110)
                    target="released"
                    back=s.snapshot()
                }
                follow!=null -> {
                    touch(follow.first)
                    delay(125)
                    back=s.snapshot()
                }
            }
            // Exercise reversals before the previous animation finishes, and confirm destructive
            // sample actions only after the swipe has settled.
            suspend fun tap(p:TouchPath,wait:Long=55):String {
                touch(p,hold=26)
                delay(wait)
                return s.snapshot()
            }
            val extra=when(id) {
                2,9,23,25,28,52 -> tap(path)=="1" && tap(path)=="0"
                35 -> previewOk && tap(TouchPath(150,142),360)=="2" && kotlin.math.abs(s.preview-.5f)<.02f
                36 -> (3..7).all { tap(path,40)==it.toString() }
                44 -> {
                    delay(300)
                    tap(TouchPath(150,99),410)=="0" && tap(TouchPath(150,157))=="1"
                }
                56 -> tap(path,420)=="1" && tap(TouchPath(254),175)=="deleted" && tap(TouchPath())=="0"
                else -> null
            }
            val ok=extra!=false && (!cancellable || afterCancel==initial) && result==expected(id) && back==target && evidence==3
            if(!ok)failures.add(id)
            val line=listOf(number,examples[id-1].api,initial,afterCancel,result,expected(id),back,target,
                extra?.toString() ?: "-",evidence,if(ok)"PASS" else "CHECK").joinToString("\t")
            withContext(Dispatchers.IO){log.appendText(line+"\n")}
            android.util.Log.i("LajurAudit",line)
        }
        val duration=(SystemClock.elapsedRealtime()-started)/1000
        val report="${range.count()-failures.size}/${range.count()} lulus · $duration dtk"+
            if(failures.isEmpty())"" else " · Cek "+failures.joinToString()
        File(folder,"summary.txt").writeText(report)
        return report
    }
}
