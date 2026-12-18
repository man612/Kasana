package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun EmptyPanel(icon: LajurGlyph, title: String, detail: String, modifier: Modifier = Modifier,
    actions: (@Composable ColumnScope.() -> Unit)? = null) {
    val s = style
    val tone = symbolColor(icon)
    val reveal = rememberReveal(icon, 280)
    Column(modifier.fillMaxWidth().background(if (LocalSheetContent.current) s.sheetCard else s.card,
        RoundedCornerShape(22.dp)).padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.revealAt(reveal, 0, 5f).size(56.dp)
            .background(tone.copy(.13f), RoundedCornerShape(19.dp)), contentAlignment = Alignment.Center) {
            LajurIcon(icon, tone, Modifier.size(28.dp))
        }
        Spacer(Modifier.height(20.dp))
        Label(title, 17, true, align = TextAlign.Center, modifier = Modifier.semantics { heading() })
        Spacer(Modifier.height(12.dp))
        Label(detail, 13, color = s.muted, align = TextAlign.Center,
            modifier = Modifier.widthIn(max = 300.dp).padding(horizontal = 6.dp))
        if (actions != null) {
            Spacer(Modifier.height(24.dp))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), content = actions)
        }
    }
}

@Composable
internal fun BookUnavailable(local: Boolean, retry: () -> Unit, temporary: () -> Unit) {
    val s = style
    Column(Modifier.safeDrawingPadding().widthIn(max = 480.dp).fillMaxWidth()
        .verticalScroll(rememberScrollState()).padding(20.dp)) {
        EmptyPanel(if (local) LajurGlyph.Shield else LajurGlyph.Box,
            if (local) s("Buku belum bisa dibuka", "Unable to open your book")
            else s("Data contoh belum tersedia", "Sample data unavailable"),
            if (local) s("Salinan di perangkat belum diubah. Coba lagi atau buka data contoh tanpa menimpa salinan itu.",
                "The device copy is untouched. Retry or open temporary sample data without replacing it.")
            else s("Coba muat ulang data contoh.", "Try loading the sample data again."),
            Modifier.testTag("book-unavailable").semantics { liveRegion = LiveRegionMode.Polite }) {
            Action(s("Coba lagi", "Retry"), Modifier.fillMaxWidth().testTag("book-retry"), primary = true, onClick = retry)
            if (local) Action(s("Buka contoh sementara", "Open temporary sample"),
                Modifier.fillMaxWidth().testTag("book-example"), onClick = temporary)
        }
    }
}

// Re-run only on demand and invalidate the result when the ledger changes.
@Composable
internal fun BalanceCheckPanel(ledger: Ledger) {
    val s = style
    var running by remember(ledger) { mutableStateOf(false) }
    var checked by remember(ledger) { mutableStateOf<BookCheck?>(null) }
    var failed by remember(ledger) { mutableStateOf(false) }
    LaunchedEffect(ledger, running) {
        if (running) {
            val result = withContext(Dispatchers.Default) {
                runCatching { ledger.verifyBalances() }.getOrNull()
            }
            checked = result
            failed = result == null
            running = false
        }
    }
    val done = checked
    Card(Modifier.resizeForContent().testTag("balance-check")) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            PanelHeading(LajurGlyph.Gauge, s("Periksa saldo", "Check balances"),
                s("Hanya data sesi ini", "Current session only"), tone = s.blue)
            if (done != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LajurIcon(LajurGlyph.Shield, s.green, Modifier.size(20.dp))
                    Label(s("Saldo sesuai catatan", "Balances match entries"), 15, true, s.green,
                        Modifier.testTag("check-result").semantics { liveRegion = LiveRegionMode.Polite })
                }
                Hairline()
                @Composable fun Line(label: String, amount: Int) {
                    ValuePair(amount.toString()) { Label(label, 13, color = s.muted) }
                }
                Line(s("Hari diperiksa", "Days checked"), done.days)
                Line(s("Rekening", "Accounts"), done.accounts)
                Line(s("Baris transaksi", "Transaction rows"), done.entries)
                Line(s("Pasangan transfer", "Transfer pairs"), done.transfers)
                Line(s("Transaksi terbagi", "Split entries"), done.splitEntries)
                Label(s("Saldo harian dan arus kas bulanan cocok. Bandingkan juga dengan mutasi bank.",
                    "Daily balances and monthly cash flows match. Compare with your bank statement separately."), 12, color = s.muted)
                Action(s("Tutup hasil", "Hide result"), Modifier.fillMaxWidth().testTag("check-hide")) { checked = null }
            } else {
                if (failed) Label(s("Hasil belum cocok. Periksa transaksi dan transfer sebelum melanjutkan.",
                    "Mismatch detected. Review entries and transfers before continuing."), 13, color = s.red,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                else Label(s("Cek saldo harian, arus kas dan kedua sisi transfer tanpa mengubah catatan.",
                    "Check daily balances, cash flows and transfer pairs without changing any entries."), 13, color = s.muted)
                Action(if (running) s("Memeriksa…", "Checking…") else s("Periksa sekarang", "Check now"),
                    Modifier.fillMaxWidth().testTag("check-start"), primary = true, enabled = !running) { running = true; failed = false }
            }
        }
    }
}
