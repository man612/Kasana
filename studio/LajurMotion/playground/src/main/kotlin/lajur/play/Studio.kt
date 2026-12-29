package lajur.play

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.platform.*
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.*
import androidx.compose.ui.text.font.*
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.*
import kotlinx.coroutines.*
import lajur.kit.*
import lajur.motion.*
import kotlin.math.*

private fun LajurSpec.export() =
    "LajurSpec(stiffness = ${stiffness}f, damping = ${damping}f, pressScale = ${pressScale}f, " +
    "tempo = ${tempo}f, curve = ${curve}f, reduced = $reduced, haptics = $haptics, projectionMs = $projectionMs)"

private fun Context.prefs() = getSharedPreferences("lajur.lab", Context.MODE_PRIVATE)
internal fun Context.readSpec(id: String, fallback: LajurSpec): LajurSpec = with(prefs()) {
    runCatching {
        LajurSpec(getFloat(id+"k",fallback.stiffness),getFloat(id+"d",fallback.damping),
            getFloat(id+"p",fallback.pressScale), getFloat(id+"t",fallback.tempo),
            getFloat(id+"c",fallback.curve), getBoolean(id+"r",false),
            getBoolean(id+"h",false), getInt(id+"v",fallback.projectionMs))
    }.getOrDefault(fallback)
}
private fun Context.saveSpec(id: String, s: LajurSpec) {
    prefs().edit().putFloat(id+"k",s.stiffness).putFloat(id+"d",s.damping)
        .putFloat(id+"p",s.pressScale).putFloat(id+"t",s.tempo)
        .putFloat(id+"c",s.curve).putBoolean(id+"r",s.reduced)
        .putBoolean(id+"h",s.haptics).putInt(id+"v",s.projectionMs).apply()
}

@Composable private fun CardBlock(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(corners).background(Surface).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable private fun Options(labels: List<String>, selected: Int, pick: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(6.dp)) {
        labels.forEachIndexed { index, label ->
            Button(label,Modifier.weight(1f).semantics { this.selected = selected == index },
                selected == index, fs=13) { pick(index) }
        }
    }
}

@Composable internal fun Studio(activity: ComponentActivity, hz: Int, gallery: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var slot by rememberSaveable { mutableIntStateOf(0) }
    var a by remember { mutableStateOf(activity.readSpec("A", LajurSpec.Default)) }
    var b by remember { mutableStateOf(activity.readSpec("B", LajurSpec.Elastic)) }
    val spec = if (slot==0) a else b
    var notice by remember { mutableStateOf("") }
    val id = if(slot==0) "A" else "B"
    fun update(next: LajurSpec) {
        if (slot==0) a=next else b=next
        notice=""
    }
    val clipboard = activity.getSystemService(android.content.ClipboardManager::class.java)
    Column(Modifier.fillMaxSize().background(Base).windowInsetsPadding(WindowInsets.safeDrawing)
        .padding(horizontal=16.dp),horizontalAlignment=Alignment.CenterHorizontally) {
        Row(Modifier.widthIn(max=560.dp).fillMaxWidth().height(68.dp),verticalAlignment=Alignment.CenterVertically) {
            Canvas(Modifier.size(26.dp)) {
                repeat(3) { i ->
                    val x=size.width*(.1f+i*.26f)
                    drawLine(if(i==2) Paper else Mint, Offset(x,size.height*.78f),
                        Offset(x+size.width*.24f,size.height*.19f),size.width*.14f,StrokeCap.Round)
                }
            }
            Spacer(Modifier.width(10.dp))
            T("Motion Lab",21,Paper,680,Modifier.weight(1f))
            Button("Katalog 57",fs=13,onTap=gallery)
        }
        Column(Modifier.widthIn(max=560.dp).fillMaxWidth()) {
            Options(listOf("Coba","Setel","Uji A/B"),page) { page=it; notice="" }
            key(page) {
                Column(Modifier.fillMaxWidth().imePadding().verticalScroll(rememberScrollState())
                    .padding(vertical=16.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                    if (page!=2) {
                        Row(verticalAlignment=Alignment.CenterVertically) {
                            T("PRESET AKTIF",12,Fog,650,Modifier.weight(1f))
                            Button("A",Modifier.width(54.dp),slot==0) { slot=0;notice="" }
                            Spacer(Modifier.width(6.dp))
                            Button("B",Modifier.width(54.dp),slot==1) { slot=1;notice="" }
                        }
                    }
                    when(page) {
                        0 -> LajurMotion(spec) { Wallet() }
                        1 -> {
                            Tuning(spec,::update)
                            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                                Button("Simpan $id",Modifier.weight(1f),true) {
                                    activity.saveSpec(id,spec)
                                    notice="Preset $id tersimpan di perangkat."
                                }
                                Button("Salin Kotlin",Modifier.weight(1f)) {
                                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("Lajur $id", spec.export()))
                                    notice="Konfigurasi $id disalin tanpa data nominal."
                                }
                            }
                            T(notice.ifEmpty { "Perubahan langsung aktif. Simpan agar tetap ada setelah aplikasi ditutup." },
                                13,Fog,lines=3)
                        }
                        else -> LajurMotion(a) { Inspector(a,b,hz,activity) }
                    }
                    Spacer(Modifier.height(12.dp))
                }
            }
        }
    }
}

@Composable private fun Wallet() {
    var raw by remember { mutableStateOf("999000") }
    var hidden by remember { mutableStateOf(false) }
    var expanded by remember { mutableStateOf(false) }
    var portion by remember { mutableFloatStateOf(.5f) }
    var preview by remember { mutableFloatStateOf(.5f) }
    var state by remember { mutableStateOf(Feedback.Idle) }
    val amount = raw.toLongOrNull() ?: 0L
    LaunchedEffect(state) {
        if(state==Feedback.Working) { delay(650); state=Feedback.Success }
    }
    CardBlock {
        Row(verticalAlignment=Alignment.CenterVertically) {
            T("Dompet contoh",15,Fog,550,Modifier.weight(1f))
            Button(if(hidden)"Tampilkan" else "Sembunyikan",fs=12) { hidden=!hidden }
        }
        LajurNumber(amount,TextStyle(color=Paper,fontWeight=FontWeight.Bold,fontSize=29.sp),
            Modifier.fillMaxWidth(), prefix="Rp", hidden=hidden)
        if (!hidden) {
            BasicTextField(raw,{ next ->
                if (next.length<=12 && next.all { it in '0'..'9' }) {
                    raw=next
                    state=Feedback.Idle
                }
            },Modifier.fillMaxWidth().heightIn(min=50.dp).clip(RoundedCornerShape(14.dp))
                .background(Base).padding(horizontal=14.dp,vertical=12.dp)
                .semantics { contentDescription="Nominal rupiah contoh" },
                singleLine=true,keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),
                cursorBrush=SolidColor(Mint),textStyle=TextStyle(color=Paper,fontSize=17.sp),
                decorationBox={ input ->
                    Row {
                        T("Rp",16,Mint)
                        Spacer(Modifier.width(10.dp))
                        Box { if(raw.isEmpty()) T("Ketik nominal",15,Muted); input() }
                    }
                })
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Button("− 1.000",Modifier.weight(1f)) { raw=(amount-1000).coerceAtLeast(0).toString();state=Feedback.Idle }
                Button("+ 1.000",Modifier.weight(1f),true) { raw=(amount+1000).coerceAtMost(999999999999L).toString();state=Feedback.Idle }
            }
        }
        Row(verticalAlignment=Alignment.CenterVertically) {
            T("Porsi tabungan",14,Fog,mod=Modifier.weight(1f))
            T("${(preview*100).roundToInt()}%",18,Mint,650)
        }
        LajurMagnet(portion, 4, { portion=it; preview=it; state=Feedback.Idle },
            Modifier.fillMaxWidth().padding(horizontal=14.dp).semantics { contentDescription="Porsi tabungan" },
            onPreview={preview=it}) { x, down ->
            LaunchedEffect(down) { if(!down) preview=portion }
            Canvas(Modifier.fillMaxWidth().height(50.dp)) {
                val rtl=layoutDirection==LayoutDirection.Rtl
                val at=if(rtl)1-x else x
                val head=Offset(at*size.width,center.y)
                drawLine(Tile,Offset(0f,center.y),Offset(size.width,center.y),6.dp.toPx(),StrokeCap.Round)
                drawLine(Mint,Offset(if(rtl) size.width else 0f,center.y),head,6.dp.toPx(),StrokeCap.Round)
                repeat(5) { drawCircle(Fog,2.dp.toPx(),Offset(it*size.width/4,center.y)) }
                drawCircle(Paper,(if(down)14 else 11).dp.toPx(),head)
                drawCircle(Ink,4.dp.toPx(),head)
            }
        }
        Column(Modifier.fillMaxWidth().lajurFlow()) {
            LajurMorph(expanded,Modifier.fillMaxWidth()
                .lajurClick(label=if(expanded)"Tutup rincian" else "Buka rincian") { expanded=!expanded }
                .clip(RoundedCornerShape(16.dp)).background(Tile)
                .padding(14.dp)) { open ->
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                    T(if(open)"−   Rincian" else "+   Rincian",15,Paper)
                    if(open) {
                        T("Masuk tabungan",13,Fog)
                        LajurNumber(amount*(portion*4).roundToInt()/4,TextStyle(color=Mint,fontSize=20.sp),
                            prefix="Rp",hidden=hidden)
                    }
                }
            }
        }
        Button(if (state==Feedback.Success) "Urungkan" else "Coba simpan",Modifier.fillMaxWidth(),
            selected=true,enabled=state!=Feedback.Working) {
            state=when {
                state==Feedback.Success -> Feedback.Undo
                amount==0L -> Feedback.Error
                portion==0f -> Feedback.Warning
                else -> Feedback.Working
            }
        }
        val message = when(state) {
            Feedback.Idle -> "Data contoh · tidak ada transaksi"
            Feedback.Working -> "Menyimpan…"
            Feedback.Success -> "✓  Simulasi berhasil"
            Feedback.Undo -> "Perubahan dibatalkan"
            Feedback.Warning -> "Pilih porsi di atas 0%."
            else -> "Masukkan nominal di atas nol."
        }
        LajurFeedback(state,message,TextStyle(fontSize=13.sp,
            color=if(state==Feedback.Error || state==Feedback.Warning) Coral else Fog))
    }
    T("Coba ketuk cepat, seret lalu balik arah, atau buka rincian sambil mengubah angka.",13,Muted,lines=4)
}

@Composable private fun Dial(label: String, display: String, value: Float, steps: Int, change: (Float)->Unit) {
    Row(verticalAlignment=Alignment.CenterVertically) {
        T(label,14,Paper,mod=Modifier.weight(1f))
        T(display,14,Mint,600)
    }
    LajurMagnet(value.coerceIn(0f,1f),steps,change,
        Modifier.fillMaxWidth().padding(horizontal=10.dp).semantics { contentDescription=label; stateDescription=display },
        onPreview = { change((it*steps).roundToInt().toFloat()/steps) }) { x, down ->
        Canvas(Modifier.fillMaxWidth().height(48.dp)) {
            val y=center.y
            val w=size.width
            val rtl=layoutDirection==LayoutDirection.Rtl
            val head=Offset(w*if(rtl) 1-x else x,y)
            drawLine(Tile,Offset(0f,y),Offset(w,y),5.dp.toPx(),StrokeCap.Round)
            drawLine(Mint,Offset(if(rtl) w else 0f,y),head,5.dp.toPx(),StrokeCap.Round)
            drawCircle(if(down)Mint else Paper,10.dp.toPx(),head)
        }
    }
}

@Composable private fun Tuning(s:LajurSpec, update:(LajurSpec)->Unit) {
    val presets=listOf(LajurSpec.Precise,LajurSpec.Default,LajurSpec.Elastic)
    Options(listOf("Presisi","Lajur","Lentur"),presets.indexOf(s)) { update(presets[it]) }
    CardBlock {
        var open by remember { mutableStateOf(false) }
        LajurMotion(s) {
            LajurMorph(open,Modifier.fillMaxWidth().lajurClick { open=!open }
                .clip(RoundedCornerShape(18.dp)).background(Tile).padding(16.dp)) { active ->
                Column {
                    T(if(active)"−   Tutup contoh" else "+   Tekan untuk mencoba",15,Mint)
                    if(active) T("Perubahan ukuran mengikuti kurva. Lepas tekanan untuk mencoba pegas.",14,Paper,lines=4)
                }
            }
        }
        T("Pegas dan kurva waktu",14,Fog)
        val spring = remember(s) { flight(s) }
        Canvas(Modifier.fillMaxWidth().height(84.dp)) {
            val baseline=size.height*.8f
            drawLine(Tile,Offset(0f,size.height*.2f),Offset(size.width,size.height*.2f),2f)
            repeat(2) { j ->
                val path=Path()
                repeat(101) { i ->
                    val t=i/100f
                    val progress=if(j==0) spring.getValueFromNanos((spring.durationNanos*t).toLong())
                        else if(s.reduced) 1f else s.ease.transform(t)
                    val x=t*size.width
                    val y=baseline-progress*size.height*.6f
                    if(i==0) path.moveTo(x,y) else path.lineTo(x,y)
                }
                drawPath(path,if(j==0)Mint else Sky,style=androidx.compose.ui.graphics.drawscope.Stroke(2.dp.toPx()))
            }
        }
        Dial("Kekakuan",s.stiffness.roundToInt().toString(),(s.stiffness-200)/1200,60) {
            update(s.copy(stiffness=200+1200*it)) }
        Dial("Redaman","%.2f".format(s.damping),(s.damping-.5f)/.7f,35) {
            update(s.copy(damping=.5f+.7f*it)) }
        Dial("Skala tekan","%.1f%%".format(s.pressScale*100),(s.pressScale-.90f)/.1f,20) {
            update(s.copy(pressScale=(.90f+.1f*it).coerceAtMost(1f))) }
        Dial("Kurva waktu","%.2f".format(s.curve),(s.curve-.1f)/.8f,40) {
            update(s.copy(curve=.1f+.8f*it)) }
        Dial("Momentum","${s.projectionMs} ms",s.projectionMs/200f,40) {
            update(s.copy(projectionMs=(it*200).roundToInt())) }
        val speeds=listOf(.5f,1f,1.5f,2f)
        Options(listOf("½×","1×","1½×","2×"),speeds.indexOf(s.tempo)) { update(s.copy(tempo=speeds[it])) }
        Button("Kurangi gerak",Modifier.fillMaxWidth(),s.reduced) { update(s.copy(reduced=!s.reduced)) }
        Button("Getar saat ketuk",Modifier.fillMaxWidth(),s.haptics) { update(s.copy(haptics=!s.haptics)) }
    }
}

private fun flight(s:LajurSpec) = TargetBasedAnimation(
    s.settle<Float>(),Float.VectorConverter,0f,1f,AnimationVector1D(0f)
)

@Composable private fun Inspector(a:LajurSpec,b:LajurSpec,hz:Int,activity:ComponentActivity) {
    val models=remember(a,b){listOf(flight(a),flight(b))}
    val duration=models.maxOf { it.durationNanos }.coerceAtLeast(1L)
    val time=remember { Animatable(0f) }
    val scope=rememberCoroutineScope()
    val systemScale=scope.coroutineContext[MotionDurationScale]
    var task by remember { mutableStateOf<Job?>(null) }
    var result by remember { mutableStateOf("") }
    var stress by remember { mutableStateOf(false) }
    val frame=1e9f/(hz.coerceAtLeast(1).toFloat()*duration)
    fun seek(t:Float) {
        task?.cancel()
        task=scope.launch { time.snapTo(t.coerceIn(0f,1f)) }
    }
    DisposableEffect(activity) {
        val observer=androidx.lifecycle.LifecycleEventObserver { _, event ->
            if(event==androidx.lifecycle.Lifecycle.Event.ON_PAUSE) task?.cancel()
        }
        activity.lifecycle.addObserver(observer)
        onDispose { activity.lifecycle.removeObserver(observer);task?.cancel() }
    }
    CardBlock {
        T("Pegas A dan B",20,Paper,650)
        T("Dua setelan bergerak pada waktu yang sama.",13,Fog,lines=2)
        models.forEachIndexed { i, model ->
            val color=if(i==0) Mint else Sky
            val id=if(i==0)"A" else "B"
            Row(verticalAlignment=Alignment.CenterVertically) {
                T(id,16,color,700,Modifier.width(28.dp))
                Canvas(Modifier.weight(1f).height(56.dp)) {
                    val x=if(model.durationNanos==0L) 1f else model.getValueFromNanos((duration*time.value).toLong())
                    val left=size.width*.18f
                    val width=size.width*.64f
                    drawLine(Tile,Offset(left,center.y),Offset(left+width,center.y),5.dp.toPx(),StrokeCap.Round)
                    drawCircle(Fog,3.dp.toPx(),Offset(left+width,center.y))
                    drawCircle(color,12.dp.toPx(),Offset(left+x*width,center.y))
                }
                T("${model.durationNanos/1000000} ms",12,Fog)
            }
        }
        // The measuring loop reads playback only during drawing. Rebuilding a draggable
        // slider and reformatting its label on each vsync distorts the two-spring test.
        if (stress) {
            Row(verticalAlignment=Alignment.CenterVertically) {
                T("Garis waktu",14,Paper,mod=Modifier.weight(1f))
                T("A ↔ B",14,Mint,600)
            }
            Canvas(Modifier.fillMaxWidth().padding(horizontal=10.dp).height(48.dp)) {
                val head=Offset(size.width*time.value,center.y)
                drawLine(Tile,Offset(0f,center.y),Offset(size.width,center.y),5.dp.toPx(),StrokeCap.Round)
                drawLine(Mint,Offset(0f,center.y),head,5.dp.toPx(),StrokeCap.Round)
                drawCircle(Paper,10.dp.toPx(),head)
            }
        } else {
            LajurMotion(LocalLajur.current.copy(reduced=true, projectionMs=0)) {
                Dial("Garis waktu","${(time.value*duration/1e6).roundToInt()} ms", time.value, 500,::seek)
            }
        }
        Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Button("−1",Modifier.weight(1f),enabled=!stress) { seek(time.value-frame) }
            Button("Putar",Modifier.weight(1.6f),true,!stress) {
                task?.cancel()
                task=scope.launch {
                    time.snapTo(0f)
                    time.animateTo(1f,tween((duration/1000000).toInt().coerceAtLeast(1),easing=LinearEasing))
                }
            }
            Button("+1",Modifier.weight(1f),enabled=!stress) { seek(time.value+frame) }
        }
        T("Satu langkah ≈ %.2f ms pada target %d Hz.".format(1000f/hz,hz),13,Fog,lines=2)
        if (duration<=1L) T("Kedua preset mengurangi gerak.",13,Fog)
        Button(if(stress)"Hentikan" else "Uji bolak-balik · 5 detik",Modifier.fillMaxWidth(),enabled=duration>1L) {
            task?.cancel()
            if(!stress) task=scope.launch {
                stress=true
                result="Mengukur…"
                try {
                    result=activity.measureMotion {
                        if (systemScale?.scaleFactor==0f || duration<=1L) return@measureMotion
                        time.snapTo(0f)
                        time.animateTo(1f,infiniteRepeatable(
                            animation=tween((duration/1000000).toInt().coerceAtLeast(1),easing=LinearEasing),
                            repeatMode=RepeatMode.Reverse
                        ))
                    }
                } finally {
                    if(result=="Mengukur…")result="Pengukuran dihentikan."
                    stress=false
                }
            }
        }
        T(result.ifEmpty { "FrameMetrics mengukur jendela aplikasi saat dua pegas diputar." },13,Fog,lines=3)
    }
    CardBlock {
        T("Jejak sentuhan",16,Paper,650)
        val history=remember { mutableStateListOf<Float>() }
        var at by remember { mutableFloatStateOf(.5f) }
        LajurMagnet(at,8,{at=it},Modifier.fillMaxWidth().padding(horizontal=12.dp)
            .semantics { contentDescription="Jejak gesture dengan preset A" },
            onPreview={if(history.size>=48) history.removeAt(0);history.add(it)}) { x, down ->
            Canvas(Modifier.fillMaxWidth().height(88.dp)) {
                history.forEachIndexed { index, t ->
                    drawCircle(Sky.copy(alpha=(index+1f)/history.size),2.dp.toPx(),
                        Offset(t*size.width,size.height*(1f-(index+1f)/history.size)))
                }
                drawCircle(if(down) Paper else Mint,10.dp.toPx(),Offset(x*size.width,center.y))
            }
        }
        T("Seret cepat dan balik arah. Titik biru merekam 48 posisi terakhir.",13,Muted,lines=3)
    }
}
