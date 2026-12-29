package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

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
    scene: BookScene? = null, actions: (@Composable ColumnScope.() -> Unit)? = null): Unit = LajurSlot(UiPart.Empty) {
    val s = style
    val journal=icon==LajurGlyph.List && !LocalSheetContent.current
    val reveal = rememberReveal(icon, Motion.ContextChangeDuration)
    val compact=androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f
    val background=if(journal)Modifier else Modifier.ledgerCard()
    Column(modifier.fillMaxWidth().then(background)
        .padding(horizontal=if(journal)16.dp else 20.dp, vertical=if(journal && !compact)44.dp else 22.dp),
        horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.revealAt(reveal,0,7f)) {
            if(journal)BookArt(BookScene.Journal,Modifier.fillMaxWidth().height(if(compact)112.dp else 176.dp))
            else if(scene!=null)BookArt(scene,Modifier.fillMaxWidth().height(if(compact)96.dp else 136.dp))
            else EmptyMark(icon)
        }
        Spacer(Modifier.height(LajurSpacing.space(20)))
        Label(title, if(journal)23 else 18, true, align = TextAlign.Center, modifier = Modifier.testTag("empty-title").semantics { heading() })
        Spacer(Modifier.height(LajurSpacing.inset))
        Label(detail, 13, color = s.muted, align = TextAlign.Center,
            modifier = Modifier.testTag("empty-detail").widthIn(max = 300.dp).padding(horizontal = LajurSpacing.compact))
        if (actions != null) {
            Spacer(Modifier.height(LajurSpacing.section))
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.content), content = actions)
        }
    }
}

@Composable
internal fun BookUnavailable(local: Boolean, retry: () -> Unit, temporary: () -> Unit) {
    val s = style
    Column(Modifier.safeDrawingPadding().widthIn(max = 480.dp).fillMaxWidth()
        .verticalScroll(rememberScrollState()).padding(LajurSpacing.space(20))) {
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
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LajurSpacing.content)) {
            PanelHeading(LajurGlyph.Gauge, s("Periksa saldo", "Check balances"),
                s("Hanya data sesi ini", "Current session only"), tone = s.blue)
            if (done != null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.control)) {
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
internal fun BrandName() {
    val s=style
    Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
        Box(Modifier.size(30.dp).background(s.green.copy(.15f),RoundedCornerShape(10.dp)),contentAlignment=Alignment.Center) {
            LajurIcon(LajurGlyph.Wallet,s.green,Modifier.size(19.dp))
        }
        Label("Lajur.",21,true)
    }
}

@Composable
internal fun StartBook(model: LabModel) {
    val s = style
    val setup by model.cashSetup.collectAsState()
    val options = setup != null
    val opening = setup.orEmpty()
    val validOpening = firstCashAmount(opening) != null
    fun cancelSetup() = model.editCashSetup(null)
    androidx.activity.compose.BackHandler(options) { cancelSetup() }
    key(options) {
        val show=rememberReveal(options,Motion.PickerDuration)
        BoxWithConstraints(Modifier.safeDrawingPadding().imePadding().widthIn(max=480.dp).fillMaxSize()) {
            val tight=maxWidth<355.dp || maxHeight<720.dp || androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f
            val minHeight=maxHeight
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min=minHeight)
                .padding(horizontal=if(tight)16.dp else 24.dp, vertical=16.dp).testTag("book-start"),
                verticalArrangement=Arrangement.SpaceBetween) {
                Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.SpaceBetween) {
                    BrandName()
                    if (!options) Action(s("Masuk", "Sign in"),Modifier.testTag("start-identity")) {
                        model.update {
                            if(firstRun && ledger==null && identityLab==null)copy(identityLab=id.lajur.mobile.IdentityFlow()) else this
                        }
                    } else Label(s("Buku baru", "New book"),13,true,s.muted)
                }
                Column(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.inset),horizontalAlignment=Alignment.CenterHorizontally) {
                    BookArt(if(options)BookScene.Storage else BookScene.Pocket,
                        Modifier.fillMaxWidth().height(if(options)84.dp else if(tight)112.dp else 190.dp).revealAt(show,0))
                    Spacer(Modifier.height(LajurSpacing.space(18)))
                    Column(Modifier.fillMaxWidth().revealAt(show,1),horizontalAlignment=Alignment.CenterHorizontally) {
                        Label(if(options)s("Siapkan buku", "Set up your book") else s("Mulai dari nol", "Start from zero"),
                            if(tight)25 else 30,true,modifier=Modifier.semantics { heading() },align=TextAlign.Center)
                        Spacer(Modifier.height(LajurSpacing.control))
                        Label(if(options)s("Buku ini hanya tersedia di HP ini.", "Your book stays on this device.")
                            else s("Mulai dengan satu dompet. Tambahkan rekening lain kapan saja.",
                                "Start with one wallet. Add other accounts anytime."),15,color=s.muted,
                            modifier=Modifier.widthIn(max=310.dp),align=TextAlign.Center)
                    }
                    Spacer(Modifier.height(LajurSpacing.section))
                    Column(Modifier.fillMaxWidth().revealAt(show,2).background(s.card,RoundedCornerShape(24.dp)).padding(LajurSpacing.space(18)),
                        verticalArrangement=Arrangement.spacedBy(LajurSpacing.content)) {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                            BookMark(if(options)LajurGlyph.Shield else LajurGlyph.Wallet)
                            Column(Modifier.weight(1f)) {
                                Label(if(options)s("Simpan otomatis","Autosave")else s("Tunai","Cash"),16,true)
                                if(!options) Label(s("Saldo awal","Opening balance"),13,color=s.muted)
                            }
                            if(!options)Label(s.money(0L),23,true)
                        }
                        if(options) {
                            Label(s("Saldo awal tunai (Rp)", "Opening cash (IDR)"), 14, true)
                            Field(opening, s("Saldo awal tunai", "Opening cash"), "start-opening", numeric = true) { model.editCashSetup(it) }
                            if (!validOpening) Label(s("Masukkan rupiah bulat, maksimal 12 angka.",
                                "Enter whole rupiah, up to 12 digits."), 13, color = s.red,
                                modifier = Modifier.testTag("start-invalid").semantics { liveRegion = LiveRegionMode.Polite })
                        }
                        if(options) Label(s("Buku dienkripsi. Jika HP hilang atau aplikasi dihapus, buku tidak bisa dipulihkan.",
                            "Your book is encrypted. Losing the device or uninstalling the app loses the book."),13,color=s.muted)
                    }
                }
                Column(Modifier.fillMaxWidth().revealAt(show,3).padding(bottom=8.dp),
                    horizontalAlignment=Alignment.CenterHorizontally,verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                    if(options) {
                        Action(s("Simpan di HP ini","Save on this device"),Modifier.fillMaxWidth().testTag("start-save"),true,validOpening){model.chooseBook(true)}
                        Action(s("Gunakan sementara","Use temporarily"),Modifier.fillMaxWidth().testTag("start-once"),enabled=validOpening){model.chooseBook(false)}
                        Label(s("Catatan sementara hilang saat sesi berakhir.","Temporary entries disappear when the session ends."),
                            13,color=s.muted,align=TextAlign.Center)
                        Box(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget).testTag("start-back").motionClick{cancelSetup()},contentAlignment=Alignment.Center) {
                            Label(s("Kembali","Back"),14,true)
                        }
                    } else {
                        Action(s("Buat buku kosong","Create empty book"),Modifier.fillMaxWidth().testTag("start-empty"),true){model.editCashSetup("")}
                        Action(s("Jelajahi data contoh","Explore sample data"),Modifier.fillMaxWidth().testTag("start-demo"),onClick={model.exploreSample()})
                        Label(s("Versi uji · Gunakan data rekaan saja","Test version · Use sample data only"),12,color=s.muted,align=TextAlign.Center)
                    }
                }
            }
        }
    }
}

@Composable
internal fun CreationInterrupted(retry: () -> Unit) {
    val s = style
    Column(Modifier.safeDrawingPadding().widthIn(max = 460.dp).fillMaxWidth()
        .verticalScroll(rememberScrollState()).padding(LajurSpacing.space(20))) {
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
    val compact=androidx.compose.ui.platform.LocalDensity.current.fontScale>1.2f ||
        androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp<355
    Column(Modifier.fillMaxWidth().padding(top = if(compact)2.dp else 10.dp).testTag("first-steps")) {
        val enter=rememberReveal(account.id,Motion.PickerDuration)
        Box(Modifier.fillMaxWidth().revealAt(enter,0)) {
            Box(Modifier.fillMaxWidth().padding(horizontal=LajurSpacing.space(23)).height(60.dp).background(s.green.copy(.23f),RoundedCornerShape(24.dp)))
            Box(Modifier.fillMaxWidth().padding(top=8.dp,start=11.dp,end=11.dp).height(60.dp).background(if(s.dark)androidx.compose.ui.graphics.Color(0xff285747) else androidx.compose.ui.graphics.Color(0xffa0d8bf),RoundedCornerShape(24.dp)))
            Column(Modifier.fillMaxWidth().padding(top=17.dp).background(s.card, RoundedCornerShape(26.dp)).padding(if(compact)16.dp else 20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    BookMark(LajurGlyph.Wallet)
                    Label(account.name, 16, true, modifier = Modifier.padding(start = 14.dp).weight(1f))
                    Label("IDR",13,true,s.muted)
                }
                Spacer(Modifier.height(if(compact)12.dp else 22.dp))
                Label(s("Saldo saat ini", "Current balance"), 13, color = s.muted)
                Spacer(Modifier.height(LajurSpacing.compact))
                Label(s.money(0L), 36, true, modifier = Modifier.testTag("first-zero"))
                Spacer(Modifier.height(if(compact)16.dp else 24.dp))
                Action(if(compact)s("Catat transaksi","Record entry")else s("Catat transaksi pertama", "Record first transaction"), Modifier.fillMaxWidth().testTag("first-entry"),
                    primary = true, onClick = model::openEditor)
                Spacer(Modifier.height(LajurSpacing.item))
                Action(s("Atur saldo tunai", "Set cash balance"), Modifier.fillMaxWidth().testTag("first-balance")) {
                    model.update {
                        if (panel != null || !startedEmpty || ledger == null || ledger.accounts.singleOrNull() != account ||
                            ledger.entries.isNotEmpty()) this
                        else copy(panel = Panel.AccountAdjust, selectedAccountId = account.id, saveFailed = false)
                    }
                }
            }
        }
        Spacer(Modifier.height(if(compact)12.dp else 20.dp))
        if(!compact)Label(s("Pengaturan buku","Book settings"),14,true,s.muted,Modifier.padding(start=8.dp,bottom=10.dp))
        CatalogGroup {
            CatalogRow(if (status == DiskStatus.Off) s("Sesi sementara", "Temporary session")
                else s("Penyimpanan", "Storage"),
                if (status == DiskStatus.Off) s("Catatan hilang saat sesi berakhir.", "Entries disappear when the session ends.")
                else s.commitMessage(status), glyph = if (status == DiskStatus.Off) LajurGlyph.Clock else LajurGlyph.Shield,
                modifier = Modifier.testTag("first-storage"), open = { model.update { copy(panel = Panel.General) } })
            SheetRule()
            CatalogRow(s("Tambah rekening", "Add account"), s("Bank atau dompet digital", "Bank or digital wallet"),
                glyph = LajurGlyph.Cards, modifier = Modifier.testTag("first-account"), open = {
                    model.update { copy(panel = Panel.AccountCreate, saveFailed = false) }
                })
        }
    }
}

// Keep existing postings readable during a date conflict. Deliberately no
// editing, undo, totals by the disputed date, or account switching here.
@Composable
internal fun ClockReview(ledger: Ledger, model: LabModel) {
    val s = style
    val calendar by model.bookCalendar.collectAsState()
    var history by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(history) { history = false }
    val frame = Modifier.safeDrawingPadding().widthIn(max = 460.dp).fillMaxWidth()
    if (!history) {
        Column(frame.verticalScroll(rememberScrollState()).padding(LajurSpacing.space(20))) {
            EmptyPanel(LajurGlyph.Clock, s("Periksa tanggal HP", "Check device date"),
                s("Ada catatan setelah tanggal HP. Periksa tanggal dan zona waktu sebelum mencatat lagi.",
                    "A record is later than your device date. Check the date and time zone before recording more."),
                Modifier.testTag("clock-conflict").semantics { liveRegion = LiveRegionMode.Polite }) {
                Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    ValuePair(s.day(calendar.today)+" "+calendar.today.year,Modifier.testTag("clock-device")){
                        Label(s("Tanggal HP","Device date"),14,true)
                    }
                    ValuePair(s.day(ledger.asOf)+" "+ledger.asOf.year,Modifier.testTag("clock-book")){
                        Label(s("Tanggal buku","Book date"),14,true)
                    }
                    Label(calendar.zone.id+" · "+s("Riwayat hanya bisa dibaca.","History is read-only."),13,color=s.muted)
                }
                Action(s("Periksa ulang", "Check again"), Modifier.fillMaxWidth().testTag("clock-recheck"), true) {
                    model.refreshClock()
                }
                Action(s("Lihat riwayat", "View history"), Modifier.fillMaxWidth().testTag("clock-review")) { history = true }
            }
        }
        return
    }
    Column(frame.fillMaxHeight().padding(LajurSpacing.inset).testTag("clock-history")) {
        Label(s("Riwayat", "History"), 22, true, modifier = Modifier.semantics { heading() })
        Label(s("Hanya baca · Tanggal asli", "Read only · Original dates"), 13, color = s.muted,
            modifier = Modifier.padding(top = 6.dp, bottom = 18.dp))
        val rows = remember(ledger) { ledger.entries.sortedWith(compareByDescending<Entry> { it.date }.thenByDescending { it.time }) }
        androidx.compose.foundation.lazy.LazyColumn(Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(LajurSpacing.control)) {
            if (rows.isEmpty()) item { Label(s("Belum ada transaksi.", "No transactions yet."), color = s.muted) }
            items(rows.size) { i ->
                val row = rows[i]
                Column(Modifier.fillMaxWidth().background(s.card, RoundedCornerShape(18.dp))
                    .padding(LajurSpacing.inset).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(LajurSpacing.compact)) {
                    Label(s.day(row.date) + " " + row.date.year + " · " + row.account.name, 13, color = s.muted)
                    Label(s.money(row.signed, true), 17, true)
                    Label(if (row.balanceAdjustment) s("Koreksi saldo", "Balance adjustment") else row.category.name, 13)
                    if (row.note.isNotBlank()) Label(row.note, 13, color = s.muted)
                }
            }
        }
        Spacer(Modifier.height(LajurSpacing.content))
        Action(s("Kembali", "Back"), Modifier.fillMaxWidth().testTag("clock-return")) { history = false }
    }
}
