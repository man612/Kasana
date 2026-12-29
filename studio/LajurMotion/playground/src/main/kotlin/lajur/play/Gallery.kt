package lajur.play

import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.unit.*
import lajur.kit.*
import lajur.motion.*
import lajur.samples.*
import kotlinx.coroutines.*

@Composable internal fun ComponentGallery(
    activity:ComponentActivity, number:Int, select:(Int)->Unit,
    openCatalog:()->Unit, lab:()->Unit, reference:()->Unit
) {
    var run by remember { mutableStateOf<Job?>(null) }
    var message by remember { mutableStateOf("") }
    var state by remember { mutableStateOf(ExampleState(number)) }
    val busy=run!=null
    val id=state.id
    val item=Cue.entries[id-1]
    val example=examples[id-1]
    val scope=rememberCoroutineScope()
    val host=LocalView.current
    val audit=remember { DeviceAudit(activity,host) }
    val profile=remember {activity.readSpec("A",LajurSpec.Default)}
    fun switch(n:Int) {
        select(n)
        state=ExampleState(n)
        message=""
    }
    fun test(range:IntRange) {
        if(busy)return
        run=scope.launch {
            val keep=host.keepScreenOn
            try {
                host.keepScreenOn=true
                message="Menunggu layar…"
                delay(250)
                message=audit.execute(range,{state=it},{message=it})
            } catch(e:CancellationException) {
                message="Uji dihentikan"
                throw e
            } catch(e:Exception) {
                message="Uji berhenti · "+e.javaClass.simpleName+" "+e.message.orEmpty().take(70)
            } finally {
                state=ExampleState(number)
                host.keepScreenOn=keep
                run=null
            }
        }
    }
    BackHandler(busy) { run?.cancel() }
    DisposableEffect(activity) {
        val obs=androidx.lifecycle.LifecycleEventObserver { _,event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_PAUSE) run?.cancel()
        }
        activity.lifecycle.addObserver(obs)
        onDispose {activity.lifecycle.removeObserver(obs);run?.cancel()}
    }
    Column(Modifier.fillMaxSize().background(Base).windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal=16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max=530.dp).fillMaxWidth().height(66.dp),
            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            T("Compose",19,Paper,650,Modifier.weight(1f))
            Button("Lab",enabled=!busy,fs=13,onTap=lab)
            Button("Katalog",enabled=!busy,fs=13,onTap=openCatalog)
        }
        val scroll=rememberScrollState()
        LaunchedEffect(busy) { if(busy) scroll.scrollTo(0) }
        Column(Modifier.widthIn(max=530.dp).fillMaxWidth().imePadding().verticalScroll(scroll,enabled=!busy)
            .padding(bottom=16.dp),verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                T("${id.toString().padStart(2,'0')}   /   57",13,Mint,600,Modifier.weight(1f))
                T(example.api,14,Fog,550)
            }
            T(item.title,23,Paper,640,lines=2)
            T(example.instruction,14,Muted,400,Modifier.heightIn(min=38.dp),lines=3)
            Box(Modifier.fillMaxWidth().clip(corners).background(Surface).padding(vertical=9.dp),
                contentAlignment=Alignment.Center) {
                LajurMotion(if(busy)LajurSpec.Default else profile) {
                    ExamplePane(state,Modifier.widthIn(max=if(busy)300.dp else 440.dp).fillMaxWidth()
                        .then(if(busy)Modifier.height(260.dp) else Modifier.heightIn(min=260.dp))
                        .then(if(busy)Modifier else Modifier.padding(horizontal=16.dp))
                        .onGloballyPositioned {audit.bounds=it.boundsInRoot();audit.windowBounds=it.boundsInWindow()}) {
                        val view=LocalView.current
                        Modifier.onGloballyPositioned { audit.popup=view; audit.popBounds=it.boundsInRoot() }
                    }
                }
            }
            if(!busy) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button("←",Modifier.weight(1f),fs=21){switch(if(id==1)57 else id-1)}
                    Button("Atur ulang",Modifier.weight(2.1f),true){switch(id)}
                    Button("→",Modifier.weight(1f),fs=21){switch(id%57+1)}
                }
                Button("Bandingkan dengan referensi",Modifier.fillMaxWidth(),fs=14,onTap=reference)
                T("Data contoh  ·  Preset A tersimpan",12,Muted)
            }
            if(message.isNotEmpty()) T(message,14,Mint,lines=4)
            if(busy) Button("Hentikan uji",Modifier.fillMaxWidth()){run?.cancel()}
            else {
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                    Button("Uji nomor ini",Modifier.weight(1f),fs=13){test(id..id)}
                    Button("Audit 57",Modifier.weight(1f),fs=13){test(1..57)}
                }
                T("Audit menjalankan sentuhan otomatis dengan data contoh dan menyimpan bukti lokal di folder aplikasi.",12,Muted,400,lines=4)
            }
        }
    }
}
