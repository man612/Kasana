package lajur.play

import android.app.Activity
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.*
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.*
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.key.*
import androidx.compose.ui.input.pointer.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import lajur.motion.*
import lajur.samples.examples
import lajur.kit.*
import kotlin.math.roundToInt

class MainActivity:ComponentActivity(){
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val hz=preferFastScreen()
        val initial=Cue.entries.getOrNull(intent.getIntExtra("demo",1)-1)?:Cue.Expand
        setContent{ Lab(this,hz.roundToInt(),initial) }
    }
}
internal val Base=Color(0xff101311)
internal val Surface=Color(0xff1c201f)
internal val Muted=Color(0xffa3aba5)
internal val capsule=RoundedCornerShape(50)
internal val corners=RoundedCornerShape(22.dp)

@Composable internal fun T(s:String,sz:Int=14,c:Color=Paper,weight:Int=500,mod:Modifier=Modifier,lines:Int=1){
    BasicText(s,mod,style=TextStyle(color=c,fontSize=sz.sp,lineHeight=(sz+4).sp,fontWeight=FontWeight(weight)),
        maxLines=lines,overflow=TextOverflow.Ellipsis)
}
@Composable internal fun Button(s:String,mod:Modifier=Modifier,selected:Boolean=false,enabled:Boolean=true,fs:Int=14,onTap:()->Unit) {
    val bg by animateColorAsState(if(selected)Mint else Tile,tween(140))
    Box(mod.heightIn(min=48.dp).lajurClick(enabled=enabled,onClick=onTap).clip(capsule).background(bg)
        .padding(horizontal=12.dp,vertical=10.dp),contentAlignment=Alignment.Center){
        T(s,fs,if(selected)Ink else if(!enabled)Muted else Paper,600)
    }
}
@Composable private fun Lab(activity:ComponentActivity,hz:Int,initial:Cue) {
    val scope=rememberCoroutineScope()
    val p=remember{Player(scope,activity)}
    var studio by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(!activity.intent.hasExtra("demo")) }
    var native by androidx.compose.runtime.saveable.rememberSaveable {
        mutableStateOf(!activity.intent.hasExtra("demo") || activity.intent.getBooleanExtra("compose",false))
    }
    var number by androidx.compose.runtime.saveable.rememberSaveable { mutableIntStateOf(initial.ordinal+1) }
    var catalog by remember{mutableStateOf(false)}
    var result by remember(p.item,p.speed,p.blur){mutableStateOf("")}
    var task by remember { mutableStateOf<Job?>(null) }
    DisposableEffect(activity){
        val observer=LifecycleEventObserver{_,e->if(e==Lifecycle.Event.ON_PAUSE){task?.cancel();p.stop()} else if(e==Lifecycle.Event.ON_RESUME)p.readScale()}
        activity.lifecycle.addObserver(observer)
        onDispose{activity.lifecycle.removeObserver(observer);task?.cancel();p.stop()}
    }
    LaunchedEffect(studio,native,catalog){
        p.readScale()
        if (studio || native || catalog) p.stop()
        else p.show(Cue.entries[number-1])
    }
    if (studio) {
        Studio(activity, hz) { native=true;catalog=true;studio=false }
        return
    }
    BackHandler {
        when {
            p.testing -> task?.cancel()
            catalog -> { catalog=false; studio=true }
            else -> { if(!native) number=p.item.ordinal+1;catalog=true }
        }
    }
    if(native && !catalog) {
        ComponentGallery(activity,number,select={number=it},openCatalog={catalog=true},
            lab={studio=true},reference={native=false})
        return
    }
    Column(Modifier.fillMaxSize().background(Base).windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal=18.dp),horizontalAlignment=Alignment.CenterHorizontally){
        Row(Modifier.fillMaxWidth().height(69.dp),verticalAlignment=Alignment.CenterVertically){
            Canvas(Modifier.size(28.dp)){
                repeat(3){i->
                    val x=size.width*(.10f+i*.26f)
                    drawLine(if(i==2)Paper else Mint,Offset(x,size.height*.78f),Offset(x+size.width*.24f,size.height*.19f),size.width*.15f,StrokeCap.Round)
                }
            }
            Spacer(Modifier.width(9.dp))
            T("Lajur",18,Paper,650,Modifier.weight(1f))
            Button("Lab",enabled=!p.testing,fs=13){catalog=false;studio=true}
            Spacer(Modifier.width(6.dp))
            Button(if(catalog)"Kembali" else "Katalog 57",enabled=!p.testing,fs=13){
                if(!catalog) number=p.item.ordinal+1
                catalog=!catalog
            }
        }
        if(catalog){
            Catalog(number,native,{native=it}){number=it.ordinal+1;catalog=false}
        }else{
            val c=p.item
            Column(Modifier.widthIn(max=480.dp).fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom=20.dp)){
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    T(c.group.title.uppercase(),12,Mint,650,Modifier.weight(1f))
                    T("${(c.ordinal+1).toString().padStart(2,'0')}   /   57",13,Fog)
                }
                Spacer(Modifier.height(7.dp))
                T(c.title,23,Paper,620,lines=2)
                Spacer(Modifier.height(4.dp))
                T(c.action,14,Muted,400,lines=2)
                Spacer(Modifier.height(16.dp))
                Box(Modifier.fillMaxWidth().aspectRatio(320f/216f).clip(corners).background(Surface)
                    .border(1.dp,Tile,corners).semantics{
                        contentDescription=c.title+". "+c.action
                        onClick("Putar"){p.play(true,true);true}
                    }.onPreviewKeyEvent {
                        if(c==Cue.Focus && it.key==Key.Tab && it.type==KeyEventType.KeyDown) {
                            val x=if(p.touch.target<.5f).8f else .2f
                            p.down(x,.5f);p.up(x,.5f,0f,0f,false)
                            true
                        } else false
                    }.focusable().gestures(p)){
                    MotionStage(c,Modifier.fillMaxSize(),{if(p.end)p.touch else p.touch.copy(reverse=true)},p.blur){p.progress}
                }
                Timeline(p)
                Button("Coba komponen Compose",Modifier.fillMaxWidth(),enabled=!p.testing) {
                    number=c.ordinal+1; native=true
                }
                Spacer(Modifier.height(8.dp))
                if(c==Cue.Keypad) Button("Coba input rupiah di Lab",Modifier.fillMaxWidth(),enabled=!p.testing){studio=true}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Button("←",Modifier.weight(1f),enabled=!p.testing,fs=20){p.step(-1)}
                    Button("Putar ulang",Modifier.weight(2.35f),true,!p.testing){
                        p.show(c,replay=true)
                    }
                    Button("→",Modifier.weight(1f),enabled=!p.testing,fs=20){p.step(1)}
                }
                Spacer(Modifier.height(15.dp))
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                    T("Tempo",13,Muted,mod=Modifier.weight(1f))
                    T("${(c.ms/p.speed).roundToInt()} ms" + if(c.replayOnly)"" else "   ·   balik ${(c.closeMs/p.speed).roundToInt()} ms",13,Fog)
                }
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)){
                    listOf(.25f,.5f,1f,2f).forEachIndexed{i,s->
                        Button(listOf("¼×","½×","1×","2×")[i],Modifier.weight(1f),p.speed==s,!p.testing){
                            p.speed=s
                            p.show(c,replay=true)
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    Button(if(p.blur)"Blur aktif" else "Tanpa blur",Modifier.weight(1f),enabled=!p.testing,fs=13){
                        p.blur=!p.blur;p.show(c,replay=true)
                    }
                    Button(if(p.testing)"Hentikan uji" else "Uji FPS  ·  5 dtk",Modifier.weight(1.36f),fs=13){
                        if(p.testing)task?.cancel()
                        else task=scope.launch{
                            p.touch=Touch()
                            p.testing=true
                            result="Mengukur… Biarkan layar tetap terbuka."
                            try { result=activity.measureFrames(p) }
                            catch(e:CancellationException){result="Uji dibatalkan";throw e}
                            finally{p.testing=false}
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                T(result.ifEmpty{"Target layar $hz Hz   ·   2× = durasi separuh"},12,if(result.isEmpty())Muted else Mint,450,lines=2)
                Spacer(Modifier.height(10.dp))
                T("Simulasi lokal dengan data contoh",12,Muted,400)
            }
        }
    }
}
@Composable private fun Timeline(p:Player){
    Canvas(Modifier.fillMaxWidth().height(54.dp)
        .semantics {
            contentDescription="Posisi animasi"
            setProgress {p.seek(it);true}
        }.pointerInput(p.item,p.testing){
            if(p.testing)return@pointerInput
            awaitEachGesture {
                val first=awaitFirstDown()
                first.consume()
                fun scrub(x:Float)=p.seek(((x-8.dp.toPx())/(size.width-16.dp.toPx())).coerceIn(0f,1f))
                scrub(first.position.x)
                while(true){
                    val e=awaitPointerEvent().changes.firstOrNull{it.id==first.id}?:break
                    if(!e.pressed)break
                    scrub(e.position.x);e.consume()
                }
            }
        }){
        val a=8.dp.toPx()
        val w=size.width-2*a
        val x=a+p.progress*w
        val y=center.y
        drawLine(Tile,Offset(a,y),Offset(a+w,y),4.dp.toPx(),StrokeCap.Round)
        drawLine(Mint,Offset(a,y),Offset(x,y),4.dp.toPx(),StrokeCap.Round)
        drawCircle(Paper,7.dp.toPx(),Offset(x,y))
    }
}
@Composable private fun Catalog(number:Int,native:Boolean,setMode:(Boolean)->Unit,done:(Cue)->Unit){
    var filter by remember{mutableStateOf<Family?>(null)}
    var query by remember{mutableStateOf("")}
    val shown=Cue.entries.filter{
        (filter==null || it.group==filter) && (it.title.contains(query,true) || it.name.contains(query,true) || examples[it.ordinal].api.contains(query,true) || (it.ordinal+1).toString()==query)
    }
    Row(Modifier.fillMaxWidth().padding(bottom=10.dp),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Button("Compose",Modifier.weight(1f),native){setMode(true)}
        Button("Referensi",Modifier.weight(1f),!native){setMode(false)}
    }
    BasicTextField(query,{query=it},Modifier.fillMaxWidth().clip(capsule).background(Surface).padding(horizontal=17.dp,vertical=15.dp),
        singleLine=true,textStyle=TextStyle(color=Paper,fontSize=16.sp),cursorBrush=SolidColor(Mint),
        decorationBox={if(query.isEmpty())T("Cari nama atau nomor",15,Muted);it()})
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(vertical=12.dp),horizontalArrangement=Arrangement.spacedBy(6.dp)){
        Button("Semua",selected=filter==null,fs=13){filter=null}
        Family.entries.forEach{f->Button(f.title,selected=filter==f,fs=13){filter=f}}
    }
    if(shown.isEmpty())T("Tidak ada hasil di kategori ini.",14,Muted)
    key(filter,query){
        LazyColumn(Modifier.fillMaxWidth().imePadding()){
            items(shown,key={it.name}){c->
                Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                    .background(if(c.ordinal+1==number)Surface else Base)
                    .clickable{done(c)}.padding(horizontal=12.dp,vertical=13.dp),
                    verticalAlignment=Alignment.CenterVertically){
                    T((c.ordinal+1).toString().padStart(2,'0'),13,if(c.ordinal+1==number)Mint else Muted,mod=Modifier.width(34.dp))
                    Column(Modifier.weight(1f)){
                        T(c.title,16,if(c.ordinal+1==number)Mint else Paper,600,lines=2)
                        T(if(native)examples[c.ordinal].api else c.group.title+"  ·  "+c.name,12,Muted,400)
                    }
                    T(if(native)"→" else "${c.ms} ms",12,Fog)
                }
            }
        }
    }
}
