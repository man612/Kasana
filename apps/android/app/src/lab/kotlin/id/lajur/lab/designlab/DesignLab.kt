package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Slider
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

@Composable
internal fun DesignLab(tuning: Tuning, opticalPreview: Boolean, model: LabModel) {
    val s = style
    val lab=requireNotNull(LocalDesignLab.current)
    val page=lab.page
    if(page!=null)DetailHeading(s(page.idTitle,page.enTitle),"lab-back"){lab.back()}
    if(page!=LabPage.Calibration){
        ComponentCatalog(tuning,opticalPreview)
        return
    }
    Label(s("Perubahan di sini berlaku selama sesi aplikasi.","Changes here apply to this app session."),13,color=s.muted)
    var paste by remember { mutableStateOf("") }
    var invalid by remember { mutableStateOf(false) }
    fun apply(next: Tuning) { model.update { copy(tuning = next) }; invalid = false }
    @Composable fun Adjust(name: String, value: Int, range: IntRange, change: (Int) -> Unit) {
        Label("$name  $value", 14, true)
        Slider(value.toFloat(), { change(it.roundToInt()) }, valueRange = range.first.toFloat()..range.last.toFloat(),
            steps = range.last - range.first - 1, modifier = Modifier.semantics { contentDescription = name })
    }
    Label(s("Pengaturan sesi · skema 1", "Session settings · schema 1"), color = s.muted)
    Adjust(s("Opasitas (%)", "Opacity (%)"), tuning.opacity, 86..100) { apply(tuning.copy(opacity = it)) }
    Adjust(s("Sudut (dp)", "Radius (dp)"), tuning.radius, 20..32) { apply(tuning.copy(radius = it)) }
    Adjust(s("Fokus latar (dp)", "Background blur (dp)"), tuning.blur, 0..6) { apply(tuning.copy(blur = it)) }
    Action(s("A · Bawaan", "A · Default"), Modifier.fillMaxWidth()) {
        model.update { copy(tuning = Tuning(), opticalPreview = true) }; invalid = false
    }
    Action(s("B · Solid", "B · Opaque"), Modifier.fillMaxWidth()) {
        model.update { copy(tuning = Tuning(solid = true), opticalPreview = false) }; invalid = false
    }
    // Session-only comparison, separate from the strict tuning JSON schema.
    Action(if(opticalPreview) s("Matikan kaca", "Turn glass off")
        else s("Aktifkan kaca", "Turn glass on"), Modifier.fillMaxWidth().testTag("optical-preview")) {
        model.update { copy(opticalPreview = !opticalPreview, tuning = tuning.copy(solid = false)) }
    }
    val source = LocalGlassSource.current
    if (s.dark && source != null && !LocalFlatControls.current && !tuning.solid && opticalPreview) {
        var compare by remember { mutableStateOf(false) }
        Action(if (compare) s("Tutup perbandingan", "Close comparison")
            else s("Bandingkan tepi dialog", "Compare dialog edges"),
            Modifier.fillMaxWidth().testTag("compare-edges")) { compare = !compare }
        if (compare) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                for (legacy in listOf(true, false)) {
                    Column(Modifier.weight(1f)) {
                        Label(if (legacy) "CP24" else "Kyant", 13, true)
                        Box(Modifier.fillMaxWidth().height(88.dp)) {
                            ConfirmationEdge(SheetStyle(tuning, tuning.radius.dp, false), source, comparison = legacy)
                        }
                    }
                }
            }
        }
    }
    LocalFrameProbe.current?.let { meter ->
        var report by remember(meter, s.english) { mutableStateOf(meter.summary(s.english)) }
        var active by remember(meter) { mutableStateOf(meter.active) }
        Label(s("Waktu render", "Frame timing"), 16, true)
        Label(report, 13, color = s.muted)
        Action(if (active) s("Berhenti dan lihat hasil", "Stop and show results")
            else s("Mulai pengukuran", "Start measurement"), Modifier.fillMaxWidth()) {
            if (meter.active) meter.stop() else meter.start()
            active = meter.active
            report = meter.summary(s.english)
        }
    }
    androidx.compose.foundation.text.selection.SelectionContainer { Label(tuning.encode(), 13) }
    Field(paste, s("Tempel JSON", "Paste JSON"), "preset") { paste = it.take(257) }
    Action(s("Terapkan", "Apply"), Modifier.fillMaxWidth()) {
        runCatching { Tuning.decode(paste) }.onSuccess { apply(it) }.onFailure { invalid = true }
    }
    if (invalid) Label(s("Format atau nilai tidak valid", "Invalid schema or value"), color = s.red)
}
