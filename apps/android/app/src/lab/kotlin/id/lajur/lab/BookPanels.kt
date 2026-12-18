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
        Label(title, 17, true, align = TextAlign.Center, modifier = Modifier.testTag("empty-title").semantics { heading() })
        Spacer(Modifier.height(16.dp))
        Label(detail, 13, color = s.muted, align = TextAlign.Center,
            modifier = Modifier.testTag("empty-detail").widthIn(max = 300.dp).padding(horizontal = 6.dp))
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

@Composable
private fun BookMark(icon: LajurGlyph) {
    val s = style
    Box(Modifier.size(48.dp).background(s.green.copy(.14f), RoundedCornerShape(16.dp)),
        contentAlignment = Alignment.Center) { LajurIcon(icon, s.green, Modifier.size(25.dp)) }
}

@Composable
internal fun StartBook(model: LabModel) {
    val s = style
    var options by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(options) { options = false }
    key(options) {
        Column(Modifier.safeDrawingPadding().widthIn(max = 460.dp).fillMaxWidth()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 28.dp)
            .testTag("book-start")) {
            Label("Lajur.", 22, true, s.green)
            Spacer(Modifier.height(24.dp))
            Label(if (options) s("Simpan di mana?", "Where to save?")
                else s("Mulai dari nol", "Start from zero"), 29, true, modifier = Modifier.semantics { heading() })
            Spacer(Modifier.height(10.dp))
            Label(if (options) s("Buku ini hanya tersedia di HP ini.", "This book stays on this device.")
                else s("Versi uji. Gunakan data rekaan saja.", "Test version. Use made-up data only."), 14, color = s.muted)
            Spacer(Modifier.height(26.dp))
            Column(Modifier.fillMaxWidth().background(s.card, RoundedCornerShape(26.dp)).padding(20.dp)) {
                if (options) {
                    BookMark(LajurGlyph.Shield)
                    Spacer(Modifier.height(18.dp))
                    Label(s("Simpan otomatis", "Autosave"), 19, true)
                    Spacer(Modifier.height(10.dp))
                    Label(s("Buku dienkripsi di perangkat. Jika aplikasi dihapus atau HP hilang, buku tidak bisa dipulihkan.",
                        "The book is encrypted locally. Uninstalling the app or losing this device loses the book."), 14, color = s.muted)
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BookMark(LajurGlyph.Wallet)
                        Label(s("Tunai", "Cash"), 16, true, modifier = Modifier.padding(start = 14.dp))
                    }
                    Spacer(Modifier.height(22.dp))
                    Label(s.money(0L), 34, true)
                    Spacer(Modifier.height(8.dp))
                    Label(s("Satu dompet kosong. Tambahkan rekening lain kapan saja.",
                        "One empty wallet. Add more accounts anytime."), 14, color = s.muted)
                }
                Spacer(Modifier.height(24.dp))
                if (options) Action(s("Simpan di HP ini", "Save on this device"),
                    Modifier.fillMaxWidth().testTag("start-save"), primary = true) { model.chooseBook(true) }
                else Action(s("Buat buku kosong", "Create empty book"),
                    Modifier.fillMaxWidth().testTag("start-empty"), primary = true) { options = true }
            }
            Spacer(Modifier.height(22.dp))
            Label(if (options) s("Tanpa penyimpanan, catatan hilang saat sesi berakhir.", "Unsaved entries disappear when this session ends.")
                else s("Ingin melihat laporan yang sudah terisi?", "Want to see reports with sample entries?"),
                13, color = s.muted, modifier = Modifier.padding(horizontal = 6.dp))
            Spacer(Modifier.height(14.dp))
            if (options) {
                Action(s("Gunakan sementara", "Use temporarily"), Modifier.fillMaxWidth().testTag("start-once")) {
                    model.chooseBook(false)
                }
                Spacer(Modifier.height(12.dp))
                Action(s("Kembali", "Back"), Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("start-back")) { options = false }
            } else Action(s("Jelajahi data contoh", "Explore sample data"),
                Modifier.fillMaxWidth().testTag("start-demo"), onClick = model::exploreSample)
        }
    }
}

@Composable
internal fun CreationInterrupted(retry: () -> Unit) {
    val s = style
    Column(Modifier.safeDrawingPadding().widthIn(max = 460.dp).fillMaxWidth()
        .verticalScroll(rememberScrollState()).padding(20.dp)) {
        EmptyPanel(LajurGlyph.Shield, s("Penyimpanan belum pasti", "Save unconfirmed"),
            s("Periksa ulang untuk membuka buku yang tersimpan. Jika belum ada buku, kamu bisa memilih lagi.",
                "Check for a saved book before choosing how to start again."), Modifier.testTag("create-interrupted")) {
            Action(s("Periksa ulang", "Check again"), Modifier.fillMaxWidth().testTag("create-check"), true, onClick = retry)
        }
    }
}

@Composable
internal fun FirstSteps(account: Account, model: LabModel) {
    val s = style
    val status = rememberCommitStatus(model)
    Column(Modifier.fillMaxWidth().padding(top = 10.dp).testTag("first-steps")) {
        Column(Modifier.fillMaxWidth().background(s.card, RoundedCornerShape(26.dp)).padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                BookMark(LajurGlyph.Wallet)
                Label(account.name, 16, true, modifier = Modifier.padding(start = 14.dp))
            }
            Spacer(Modifier.height(26.dp))
            Label(s("Saldo saat ini", "Current balance"), 13, color = s.muted)
            Spacer(Modifier.height(6.dp))
            Label(s.money(0L), 36, true, modifier = Modifier.testTag("first-zero"))
            Spacer(Modifier.height(24.dp))
            Action(s("Catat transaksi pertama", "Record first transaction"), Modifier.fillMaxWidth().testTag("first-entry"),
                primary = true, onClick = model::openEditor)
            Spacer(Modifier.height(12.dp))
            Action(s("Atur saldo tunai", "Set cash balance"), Modifier.fillMaxWidth().testTag("first-balance")) {
                model.update {
                    if (panel != null || !startedEmpty || ledger == null || ledger.accounts.singleOrNull() != account ||
                        ledger.entries.isNotEmpty()) this
                    else copy(panel = Panel.AccountAdjust, selectedAccountId = account.id, saveFailed = false)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        CatalogGroup {
            CatalogRow(s("Tambah rekening", "Add account"), s("Bank atau dompet digital", "Bank or digital wallet"),
                glyph = LajurGlyph.Cards, modifier = Modifier.testTag("first-account"), open = {
                    model.update { copy(panel = Panel.AccountCreate, saveFailed = false) }
                })
            SheetRule()
            CatalogRow(if (status == DiskStatus.Off) s("Sesi sementara", "Temporary session")
                else s("Penyimpanan", "Storage"),
                if (status == DiskStatus.Off) s("Catatan hilang saat sesi berakhir.", "Entries disappear when the session ends.")
                else s.commitMessage(status), glyph = if (status == DiskStatus.Off) LajurGlyph.Clock else LajurGlyph.Shield,
                modifier = Modifier.testTag("first-storage"), open = { model.update { copy(panel = Panel.General) } })
        }
    }
}

// Keep existing postings readable during a date conflict. Deliberately no
// editing, undo, totals by the disputed date, or account switching here.
@Composable
internal fun ClockReview(ledger: Ledger, model: LabModel) {
    val s = style
    var history by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(history) { history = false }
    val frame = Modifier.safeDrawingPadding().widthIn(max = 460.dp).fillMaxWidth()
    if (!history) {
        Column(frame.verticalScroll(rememberScrollState()).padding(20.dp)) {
            EmptyPanel(LajurGlyph.Clock, s("Periksa tanggal HP", "Check device date"),
                s("Ada catatan setelah tanggal HP. Periksa tanggal dan zona waktu sebelum mencatat lagi.",
                    "A record is later than your device date. Check the date and time zone before recording more."),
                Modifier.testTag("clock-conflict").semantics { liveRegion = LiveRegionMode.Polite }) {
                Action(s("Periksa ulang", "Check again"), Modifier.fillMaxWidth().testTag("clock-recheck"), true) {
                    model.refreshClock()
                }
                Spacer(Modifier.height(12.dp))
                Action(s("Lihat riwayat", "View history"), Modifier.fillMaxWidth().testTag("clock-review")) { history = true }
            }
        }
        return
    }
    Column(frame.fillMaxHeight().padding(16.dp).testTag("clock-history")) {
        Label(s("Riwayat", "History"), 22, true, modifier = Modifier.semantics { heading() })
        Label(s("Hanya baca · Tanggal asli", "Read only · Original dates"), 13, color = s.muted,
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
        val rows = remember(ledger) { ledger.entries.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.time }) }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (rows.isEmpty()) item { Label(s("Belum ada transaksi.", "No transactions yet."), color = s.muted) }
            items(rows.size) { i ->
                val row = rows[i]
                Column(Modifier.fillMaxWidth().background(s.card, RoundedCornerShape(18.dp))
                    .padding(16.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Label(s.day(row.date) + " " + row.date.year + " · " + row.account.name, 13, color = s.muted)
                    Label(s.money(row.signed, true), 17, true)
                    Label(if (row.balanceAdjustment) s("Koreksi saldo", "Balance adjustment") else row.category.name, 13)
                    if (row.note.isNotBlank()) Label(row.note, 13, color = s.muted)
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Action(s("Kembali", "Back"), Modifier.fillMaxWidth().testTag("clock-return")) { history = false }
    }
}
