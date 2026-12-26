package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

// All interactions mutate local examples only. Never construct a second ledger.
@Composable
internal fun ComponentCatalog(tuning: Tuning, opticalPreview: Boolean) {
    val s = style
    val source = LocalGlassSource.current
    val status = when {
        tuning.solid || LocalFlatControls.current || !opticalPreview ->
            s("Mode solid", "Solid mode")
        source == null -> s("Sumber kaca tidak tersedia", "Backdrop unavailable")
        tuning.blur == 0 -> s("Sumber tersedia · blur panel 0", "Source available · panel blur 0")
        else -> s("Sumber tersedia · periksa dock dan kepala panel", "Source available · inspect dock and sheet header")
    }
    Label(status, 13, color = s.muted, modifier = Modifier.testTag("lab-optics-status"))
    var expanded by remember { mutableStateOf(false) }
    Action(if (expanded) s("Tutup contoh", "Hide examples") else s("Contoh komponen", "Component examples"),
        Modifier.fillMaxWidth().testTag("lab-catalog")) { expanded = !expanded }
    MotionVisibility(expanded) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
            var kind by remember { mutableStateOf<Kind?>(Kind.Expense) }
            var selected by remember { mutableStateOf(false) }
            var amount by remember { mutableLongStateOf(1250000L) }
            var sample by remember { mutableStateOf("1250000") }
            var replay by remember { mutableIntStateOf(0) }
            val phase = rememberReveal(replay)
            CompositionLocalProvider(LocalReveal provides phase, LocalBeat provides 0) {
                RevealItem(0) {
                    Label(s("Contoh lokal", "Local examples"), 22, true)
                    Label(s("Tidak mengubah buku.", "Does not change your book."), color = s.muted)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        LajurIconButton(s("Ulangi gerak", "Replay motion"), { replay++ },
                            Modifier.testTag("lab-replay")) { LajurIcon(LajurGlyph.Repeat, s.text) }
                        Action(s("Nonaktif", "Disabled"), Modifier.weight(1f), enabled = false) {}
                    }
                }
                RevealItem(1) {
                    KindTrack(kind, includeAll = true) { kind = it }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label(s("Pilih baris", "Select row"), modifier = Modifier.weight(1f))
                        SmallToggle(selected, true, "lab-switch", s("Pilih baris", "Select row")) { selected = !selected }
                    }
                }
                RevealItem(2) {
                    Card {
                        FittedRollingMoney(amount, 28)
                        RatioRail(listOf(amount.toDouble() to s.green, 2500000.0 - amount to s.red))
                        Action(s("Ubah nominal", "Change amount"), Modifier.fillMaxWidth(), primary = true) {
                            amount = if (amount == 1250000L) 1875000L else 1250000L
                        }
                    }
                    Field(sample, s("Nominal contoh", "Sample amount"), "lab-amount", numeric = true) { sample = it }
                }
                RevealItem(3) {
                    val signed = if (kind == Kind.Expense) -amount else amount
                    BookJournalRow(JournalItem(s("Catatan contoh", "Sample entry"), signed, kind != Kind.Transfer),
                        "lab-row", { SelectionGlyph(selected,multiple=true) }, { selected = !selected }, selected = selected) {
                        Label(kind?.let { s.kind(it) } ?: s("Semua", "All"), color = s.muted)
                    }
                    IntentAction(s("Atur ulang contoh", "Reset examples"), Modifier.fillMaxWidth(),
                        ActionIntent.Destructive, true) {
                        selected = false
                        amount = 1250000L
                        sample = "1250000"
                        kind = Kind.Expense
                    }
                }
            }
        }
    }
}
