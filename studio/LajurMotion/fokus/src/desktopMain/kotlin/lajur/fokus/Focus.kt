package lajur.fokus

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.*
import androidx.compose.ui.*
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import kotlinx.coroutines.delay
import lajur.kit.*
import kotlin.math.roundToInt

fun main() = application {
    Window(onCloseRequest = ::exitApplication, title = "Fokus",
        state = rememberWindowState(width = 440.dp, height = 570.dp)) {
        Focus()
    }
}

private val ink = Color(0xff21204a)
private val accent = Color(0xff5447cc)
private val shape = RoundedCornerShape(22.dp)

@Composable private fun Label(text: String, size: Int, color: Color = ink) {
    BasicText(text, style = TextStyle(color = color, fontSize = size.sp, fontWeight = FontWeight.SemiBold))
}

@Composable internal fun Focus() = LajurMotion(LajurSpec.Precise) {
    var minutes by remember { mutableIntStateOf(25) }
    var remaining by remember { mutableLongStateOf(minutes * 60000L) }
    var running by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        if (running) {
            val deadline = System.nanoTime() + remaining * 1_000_000L
            while (remaining > 0) {
                delay(100)
                remaining = ((deadline - System.nanoTime()) / 1_000_000L).coerceAtLeast(0)
            }
            running = false
        }
    }
    Column(Modifier.fillMaxSize().background(Color(0xfff2f0fc)).verticalScroll(rememberScrollState())
        .padding(26.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Label("F O K U S     /     01", 14, accent)
        Label("Satu sesi dulu.", 30)
        Column(Modifier.fillMaxWidth().clip(shape).background(Color.White).padding(22.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val seconds = (remaining + 999) / 1000
            Label("Sisa waktu", 15)
            Row(verticalAlignment = Alignment.CenterVertically) {
                LajurNumber(seconds / 60, TextStyle(color = ink, fontSize = 54.sp, fontWeight = FontWeight.Bold))
                Label(" : ", 35, accent)
                LajurNumber(seconds % 60, TextStyle(color = ink, fontSize = 54.sp, fontWeight = FontWeight.Bold),
                    prefix = if (seconds % 60 < 10) "0" else "")
            }
            LajurFeedback(if (remaining == 0L) Feedback.Success else if (running) Feedback.Working else Feedback.Idle,
                if (remaining == 0L) "Sesi selesai" else if (running) "Sedang fokus" else "Siap saat kamu siap",
                TextStyle(color = accent, fontSize = 14.sp))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.weight(1f).lajurClick {
                if (remaining == 0L) remaining = minutes * 60000L
                running = !running
                editing = false
            }.clip(shape).background(accent).padding(16.dp), contentAlignment = Alignment.Center) {
                Label(if (running) "Jeda" else if (remaining == minutes * 60000L || remaining == 0L) "Mulai" else "Lanjut", 16, Color.White)
            }
            Box(Modifier.lajurClick { running = false; remaining = minutes * 60000L }
                .clip(shape).background(Color.White).padding(16.dp)) { Label("Ulang",16) }
        }
        if (!running) {
            Box(Modifier.fillMaxWidth().lajurClick { editing = !editing }.clip(shape).background(Color.White).padding(16.dp)) {
                LajurMorph(editing) { open -> Label(if (open) "Tutup pengaturan" else "Durasi   ·   $minutes menit", 16) }
            }
            Column(Modifier.fillMaxWidth().lajurFlow()) {
                if (editing) {
                    Label("$minutes menit", 15)
                    LajurMagnet((minutes-5)/50f,10, {
                        minutes = 5 + (it*10).roundToInt()*5
                        remaining = minutes*60000L
                    }, Modifier.fillMaxWidth().padding(horizontal=14.dp).semantics { contentDescription="Durasi sesi" }) { x, down ->
                        Box(Modifier.fillMaxWidth().height(5.dp).align(Alignment.Center).background(Color.White))
                        Box(Modifier.fillMaxWidth(x).height(5.dp).align(Alignment.CenterStart).background(accent))
                        BoxWithConstraints(Modifier.fillMaxWidth().align(Alignment.Center)) {
                            val width = if (down) 24.dp else 20.dp
                            Box(Modifier.offset(x = maxWidth*x-width/2).size(width).background(accent,shape))
                        }
                    }
                }
            }
        }
    }
}
