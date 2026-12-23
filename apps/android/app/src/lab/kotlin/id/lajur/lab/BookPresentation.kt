package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CancellationException

// Presentation only. Identity, permissions, money calculations and writes
// stay in the owning ledger. No conversion between CashRecord and Entry.
internal data class JournalItem(val title: String, val signed: Long, val cashFlow: Boolean)

@Composable
internal fun BookAccountLine(name: String, subtitle: String, balance: Long, tag: String,
    open: () -> Unit, mark: @Composable () -> Unit) {
    val s = style
    Row(Modifier.fillMaxWidth().heightIn(min = LajurSpacing.rowHeight).clip(RoundedCornerShape(13.dp))
        .testTag(tag).motionClick(onClick = open).padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
        Box(Modifier.componentEntrance(0,emblem=true)) { mark() }
        ValuePair(s.money(balance), Modifier.weight(1f), if (balance < 0) s.red else s.text, size = 14,
            stack = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp <= 355 ||
                androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.18f) {
            Column(verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(name, 15, true, lines = 2)
                Label(subtitle, 11, color = s.muted)
            }
        }
    }
}

@Composable
internal fun BookJournalRow(item: JournalItem, tag: String, mark: @Composable () -> Unit,
    open: () -> Unit, expanded: Boolean? = null, selected: Boolean? = null,
    enabled: Boolean = true, caption: @Composable () -> Unit) {
    val s = style
    val state = when (expanded) {
        true -> s("Detail terbuka", "Details expanded")
        false -> s("Detail tertutup", "Details collapsed")
        null -> null
    }
    val action = when {
        selected != null -> Modifier.motionCheckbox(selected, enabled, open)
        !enabled -> Modifier
        state != null -> Modifier.semantics { stateDescription = state }.motionClick(onClick = open)
        else -> Modifier.motionClick(onClick = open)
    }
    Row(Modifier.fillMaxWidth().heightIn(min = LajurSpacing.rowHeight).testTag(tag).clip(RoundedCornerShape(13.dp))
        .then(action).padding(vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
        Box(Modifier.componentEntrance(0,emblem=true)) { mark() }
        ValuePair(s.money(item.signed, true), Modifier.weight(1f),
            if (!item.cashFlow) s.muted else if (item.signed > 0) s.green else if (item.signed < 0) s.red else s.text, size = 14,
            stack = androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp <= 355 ||
                androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.18f) {
            Column(verticalArrangement = Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(item.title, 15, true, lines = 2)
                caption()
            }
        }
    }
}

@Composable
internal fun BookReceipt(item: JournalItem, timestamp: String, mark: @Composable () -> Unit,
    fields: @Composable ColumnScope.() -> Unit) {
    val s = style
    RevealItem(0) {
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
            Box(Modifier.componentEntrance(1,emblem=true)) { mark() }
            FittedRollingMoney(item.signed, 36, when {
                !item.cashFlow -> s.text
                item.signed > 0 -> s.green
                item.signed < 0 -> s.red
                else -> s.text
            },
                modifier = Modifier.testTag("receipt-amount"), signed = true, align = TextAlign.Center)
            Label(item.title, 18, true, align = TextAlign.Center)
            Label(timestamp, 13, color = s.muted)
            Spacer(Modifier.height(8.dp))
        }
    }
    RevealItem(2) {
        // Reserve the perforation below the last field, even under large type.
        Column(Modifier.fillMaxWidth().padding(bottom = LajurSpacing.item).drawBehind {
            val radius = CornerRadius(20.dp.toPx())
            for (layer in 2 downTo 1) {
                val inset = (layer * 5).dp.toPx().coerceAtMost(size.width / 2)
                drawRoundRect(s.field.copy(alpha = if (layer == 1) .95f else .55f),
                    Offset(inset, inset), Size(size.width - 2 * inset, size.height), radius)
            }
        }.background(s.sheetCard, RoundedCornerShape(20.dp)).drawBehind {
            val y = size.height - 18.dp.toPx()
            val gap = 12.dp.toPx()
            if (size.width > gap * 2) {
                drawLine(s.muted.copy(.42f), Offset(gap, y), Offset(size.width - gap, y), 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 4.dp.toPx()), 0f))
            }
        }.padding(horizontal = LajurSpacing.inset).padding(top = LajurSpacing.inset, bottom = 34.dp),
            verticalArrangement = Arrangement.spacedBy(LajurSpacing.item), content = fields)
    }
}

@Composable
internal fun ReceiptField(label: String, value: String) {
    val s = style
    if (LocalDensity.current.fontScale > 1.15f || value.length>21 || label.length>16) {
        Column(Modifier.fillMaxWidth().heightIn(min=28.dp).componentEntrance(2,byRow=true),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Label(label,12,color=s.muted)
            Label(value,14,true)
        }
    } else Row(Modifier.fillMaxWidth().heightIn(min=28.dp).componentEntrance(2,byRow=true),verticalAlignment=Alignment.CenterVertically,
        horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Label(label,13,color=s.muted,modifier=Modifier.weight(1f))
        Label(value,13,true,modifier=Modifier.weight(1.28f),align=TextAlign.End)
    }
}

@Composable
internal fun LedgerGlyph(glyph: LajurGlyph) {
    Box(Modifier.size(36.dp).background(style.field, CircleShape), contentAlignment = Alignment.Center) {
        LajurIcon(glyph, style.blue)
    }
}

@Composable
internal fun ServerJournalRecord(data: CashSnapshot, row: CashRecord, account: CashAccount,
    date: java.time.ZonedDateTime, grouped: Boolean, removed: Boolean, expanded: Boolean,
    choosing: Boolean, picked: Boolean, atLimit: Boolean,
    open: () -> Unit, actions: @Composable () -> Unit) {
    val s = style
    val category = data.categories.find { it.id == row.category }?.name
    val payee = data.payees.find { it.id == row.payee }?.name
    val tags = data.tags.filter { it.id in row.tags }.joinToString(" · ") { it.name }
    val transfer = row.pair != null
    val title = row.note.ifBlank { if (transfer) "Transfer" else category ?: account.name }
    val item = JournalItem(title, row.signed, !transfer && !removed)
    val glyph = when {
        removed -> LajurGlyph.Trash
        transfer -> LajurGlyph.Transfer
        row.split -> LajurGlyph.Layers
        row.linked -> LajurGlyph.Link
        else -> LajurGlyph.Wallet
    }
    val day = s.day(date.toLocalDate()) + " " + date.year
    val timestamp = day + " · " + date.format(java.time.format.DateTimeFormatter.ofPattern("HH:mm"))
    val badges = listOfNotNull(if (transfer) "Transfer" else null,
        if (row.shares.isNotEmpty()) s("Pembayaran terpisah", "Multiple accounts") else null,
        if (row.attachment) s("Ada lampiran", "Attachment present") else null,
        if (row.linked) s("Pengembalian tertaut", "Linked refund") else null,
        if (row.split) s("Beberapa kategori", "Multiple categories") else null)
    Column(Modifier.fillMaxWidth().padding(horizontal = LajurSpacing.inset)) {
        val pick = choosing && row.simple()
        BookJournalRow(item, (if (pick) "cash-pick-" else "cash-record-") + row.id,
            { if (pick) SelectionGlyph(picked) else LedgerGlyph(glyph) }, open,
            expanded = if (choosing) null else expanded, selected = if (pick) picked else null,
            enabled = !choosing || (pick && (picked || !atLimit))) {
            if (choosing && !pick) Label(s("Kelola satu per satu", "Manage individually"), 12, color = s.muted)
            Label(if (grouped) account.name else account.name + " · " + day, 12, color = s.muted, lines = 2)
            if (payee != null) Label(payee, 12, color = s.muted, lines = 2)
            if (badges.isNotEmpty()) Label(badges.joinToString(" · "), 12, color = s.muted)
            if (removed) data.expires[row.id]?.let {
                val expiry = it.atZone(date.zone).toLocalDate()
                Label(s("Kedaluwarsa ", "Expires ") + s.day(expiry) + " " + expiry.year, 12, color = s.muted)
            }
        }
        if (expanded) {
            val reveal = rememberReveal(row.id, Motion.RecordDetailDuration)
            CompositionLocalProvider(LocalReveal provides reveal) {
                Column(Modifier.fillMaxWidth().testTag("cash-detail-" + row.id),
                    verticalArrangement = Arrangement.spacedBy(LajurSpacing.related)) {
                    BookReceipt(item, timestamp, { LedgerGlyph(glyph) }) {
                        ReceiptField(s("Rekening", "Account"), account.name)
                        if (removed) ReceiptField(s("Status", "Status"), s("Di sampah", "In trash"))
                        if (transfer) {
                            val peer = runCatching { data.counterpart(row, if (removed) data.trash else data.posted) }.getOrNull()
                            ReceiptField(s("Akun lawan", "Other account"),
                                data.accounts.find { it.id == peer?.account }?.name ?: s("Belum termuat", "Not loaded"))
                        } else {
                            if (category != null) ReceiptField(s("Kategori", "Category"), category)
                            if (row.payment.isNotEmpty()) ReceiptField(s("Pembayaran", "Payment"),
                                paymentKinds[row.payment] ?: row.payment)
                            if (row.shares.isNotEmpty()) {
                                ReceiptField(s("Total pembayaran", "Payment total"),
                                    s.grossMoney(row.shares.fold(java.math.BigInteger.ZERO) { n, v -> n + v.amount.toBigInteger() }))
                                for (share in row.shares) ReceiptField(
                                    data.accounts.single { it.id == share.account }.name, s.money(share.amount))
                            }
                            if (row.attachment) Label(s("Isi lampiran tidak diunduh.",
                                "Attachment content has not been downloaded."), 13, color = s.muted)
                        }
                        payee?.let { ReceiptField(s("Mitra", "Payee / payer"), it) }
                        if (tags.isNotBlank()) ReceiptField(s("Tag", "Tags"), tags)
                        if (badges.isNotEmpty()) ReceiptField(s("Jenis", "Type"), badges.joinToString(" · "))
                    }
                    actions()
                    Action(s("Tutup rincian", "Close details"), Modifier.fillMaxWidth().testTag("cash-detail-close")) { open() }
                    Spacer(Modifier.height(6.dp))
                }
            }
        }
    }
}

// Deliberately owned by the signed-in book. No account ID is written to
// device-wide preferences or carried across sign-out.
internal data class HomeDisplay(val account: String? = null, val flow: Boolean = true,
    val plans: Boolean = true, val recent: Boolean = true, val period: FlowPeriod = FlowPeriod(),
    val plansFirst: Boolean = false) {
    fun widgets() = buildList {
        if (plans && plansFirst) add("plans")
        if (flow) add("flow")
        if (plans && !plansFirst) add("plans")
        if (recent) add("recent")
    }

    fun scoped(data: CashSnapshot): CashSnapshot? {
        val id = account ?: return data
        val selected = data.accounts.singleOrNull { it.id == id } ?: return null
        return data.copy(accounts = listOf(selected), posted = data.posted.filter { it.account == id },
            plans = data.plans.filter { it.account == id })
    }
}

@Composable
internal fun HomePreferences(accounts: List<CashAccount>, display: HomeDisplay, today: java.time.LocalDate, layout: HomeSettings?, set: (HomeDisplay) -> Unit) {
    val s = style
    var open by remember { mutableStateOf(false) }
    Action(if (open) s("Tutup pengaturan", "Close settings") else s("Atur beranda", "Customize home"),
        Modifier.fillMaxWidth().testTag("home-settings")) { open = !open }
    if (!open) return
    Label(s("Pilihan untuk sesi buku ini", "Settings for this book session"), 14, true)
    if (accounts.isNotEmpty()) BookChoice(s("Rekening", "Account"), "home-scope",
        mapOf("" to s("Semua rekening aktif", "All active accounts")) + accounts.associate { it.id to it.name },
        display.account.orEmpty()) { set(display.copy(account = it.ifEmpty { null })) }
    CatalogGroup {
        CatalogRow(s("Arus bersih", "Net flow"), selected = display.flow, multiple = true,
            modifier = Modifier.testTag("home-flow")) { set(display.copy(flow = !display.flow)) }
        CatalogRow(s("Rencana 7 hari", "Next 7 days"), selected = display.plans, multiple = true,
            modifier = Modifier.testTag("home-plans")) { set(display.copy(plans = !display.plans)) }
        CatalogRow(s("Mutasi terbaru", "Recent activity"), selected = display.recent, multiple = true,
            modifier = Modifier.testTag("home-recent")) { set(display.copy(recent = !display.recent)) }
    }
    if (display.plans && display.flow) {
        Action(if (display.plansFirst) s("Dahulukan arus bersih", "Show flow first")
            else s("Dahulukan rencana", "Show plans first"),
            Modifier.fillMaxWidth().testTag("home-order")) { set(display.copy(plansFirst = !display.plansFirst)) }
    }
    if (layout != null) {
        Label(s("Hanya susunan kartu yang tersimpan di akun ini. Rekening dan periode tetap sementara.",
            "Only the card layout is saved to this account. Account and dates stay temporary."), 13, color = s.muted)
        val saved = layout.confirmed == display.widgets()
        if (layout.failed) {
            Label(s("Susunan belum terkonfirmasi. Muat ulang sebelum menyimpan.",
                "Layout unconfirmed. Reload before saving."), 14, color = s.red)
        }
        Action(when {
            layout.pending -> s("Memeriksa…", "Checking…")
            layout.failed -> s("Muat susunan tersimpan", "Reload saved layout")
            saved -> s("Sesuai susunan akun", "Matches account layout")
            else -> s("Simpan susunan", "Save layout")
        }, Modifier.fillMaxWidth().testTag(if (saved && !layout.failed) "home-saved" else "home-save"),
            enabled = !layout.pending && (!saved || layout.failed)) { layout.sync(display, set) }
    }
    if (display.flow) FlowPeriodEditor(display.period, today) { set(display.copy(period = it)) }
}

@Composable
internal fun SecondPaymentFields(editor: CashEditor, accounts: List<CashAccount>) {
    val s = style
    Action(if (editor.twoSources) s("Gunakan satu rekening", "Use one account")
        else s("Bayar dari dua rekening", "Pay from two accounts"),
        Modifier.fillMaxWidth().testTag("second-source")) { editor.twoSources = !editor.twoSources }
    if (!editor.twoSources) return
    Label(s("Nominal di atas adalah total pengeluaran.", "The amount above is the total expense."), 14)
    val available = accounts.filterNot { it == editor.selected }
    BookChoice(s("Rekening kedua", "Second account"), "second-account",
        available.associate { it.id to it.name }, editor.additional?.id.orEmpty()) { key ->
        editor.additional = available.single { it.id == key }
    }
    Field(editor.contribution, s("Bagian rekening kedua (Rp)", "Second contribution (IDR)"), "second-value",
        numeric = true) { editor.contribution = it }
    val total = id.lajur.mobile.parseLabAmount(editor.amount)
    val share = id.lajur.mobile.parseLabAmount(editor.contribution)
    if (total != null && share != null && share in 1 until total)
        Label(s("Bagian rekening pertama", "First contribution") + " · " + s.money(total - share), 15, true,
            modifier = Modifier.testTag("first-value"))
    else Label(s("Bagian kedua harus lebih dari nol dan kurang dari total.",
        "Second contribution must be positive and less than the total."), 14, color = s.red)
}

@Composable
internal fun ReceivedAccounts(session: DirectorySession, rows: List<ReceivedAccount>) {
    val s = style
    var opened by remember(session, rows) { mutableStateOf<ReceivedAccount?>(null) }
    Label(s("Dibagikan kepadamu", "Shared with you"), 16, true)
    Label(s("Di luar saldo milikmu. Tampilan ini hanya untuk membaca.",
        "Excluded from your total. This view is read-only."), 13, color = s.muted)
    CatalogGroup {
        for (account in rows) key(account.id) {
            val permission = when (account.permission) {
                "manage" -> s("Kelola", "Manage")
                "write" -> s("Tulis sesuai izin", "Write within policy")
                else -> s("Baca", "Read")
            }
            val source = if (account.source == "household") s("Rumah tangga", "Household")
                else s("Dibagikan langsung", "Direct share")
            CatalogRow(account.name, source + " · " + permission, glyph = LajurGlyph.Group,
                modifier = Modifier.testTag("received-" + account.id)) {
                opened = if (opened == account) null else account
            }
            if (opened == account) {
                var amount by remember { mutableStateOf<Long?>(null) }
                var failed by remember { mutableStateOf(false) }
                val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
                DisposableEffect(lifecycle) {
                    val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
                        if (event == androidx.lifecycle.Lifecycle.Event.ON_PAUSE) opened = null
                    }
                    lifecycle.addObserver(observer)
                    onDispose { lifecycle.removeObserver(observer) }
                }
                LaunchedEffect(account, session) {
                    try {
                        val value = withContext(Dispatchers.IO) { session.readReceived(account) }
                        if (!session.expired && opened == account) amount = value
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        if ((e as? BookRequestFailure)?.problem == ServerProblem.Expired) session.close()
                        else failed = true
                    }
                }
                Column(Modifier.fillMaxWidth().padding(LajurSpacing.inset)) {
                    val value = amount
                    when {
                        failed -> Label(s("Periksa izin dan muat ulang daftar.", "Check access and reload accounts."),
                            14, true, s.red)
                        value == null -> Label(s("Memeriksa izin…", "Checking access…"), 14)
                        else -> BookBalanceAmount(value.toBigInteger(), 20, Modifier.testTag("received-balance"))
                    }
                }
            }
        }
    }
}

@Composable
private fun FlowPeriodEditor(period: FlowPeriod, today: java.time.LocalDate, set: (FlowPeriod) -> Unit) {
    val s = style
    val window = period.window(today)
    val visible = window.observed(today, null)
    val full = Modifier.fillMaxWidth()
    Label(s("Periode arus bersih", "Net flow period"), 16, true)
    Label(s("Saldo sekarang dan rencana tujuh hari tetap sama.",
        "Current balance and seven-day plans stay unchanged."), 13, color = s.muted)
    val choices = mapOf(
        "Current" to s("Periode ini", "This period"),
        "Three" to s("3 periode terakhir", "Last 3 periods"),
        "Six" to s("6 periode terakhir", "Last 6 periods"),
        "Twelve" to s("12 periode terakhir", "Last 12 periods"),
        "Year" to s("Tahun ini", "This year"),
        "PreviousYear" to s("Tahun lalu", "Last year")
    )
    val options = if (period.fixed == null) choices else
        mapOf("Fixed" to s("Tanggal pilihan", "Selected dates")) + choices
    BookChoice(s("Rentang", "Range"), "flow-range", options,
        if (period.fixed == null) period.range.name else "Fixed") {
        if (it != "Fixed") set(period.copy(range = FlowRange.valueOf(it), fixed = null))
    }
    if (period.fixed == null && period.range.months > 0) {
        BookChoice(s("Mulai tiap tanggal", "Monthly start day"), "flow-payday",
            (1..28).associate { it.toString() to it.toString() }, period.payday.toString()) {
            set(period.copy(payday = it.toInt()))
        }
    }
    if (visible != null) Label(visible.from.toString() + " – " + visible.through.toString(), 15, true,
        modifier = Modifier.testTag("flow-dates"))
    val back = period.shift(false, today)
    val next = period.shift(true, today)
    var editing by remember(period, today) { mutableStateOf(false) }
    if (!editing) BookPeriodRail(window, s("Pilih tanggal", "Choose dates"), "flow-custom",
        s("Periode sebelumnya", "Previous period"), s("Periode berikutnya", "Next period"),
        back != null, next != null, { editing = true }, { back?.let(set) }, { next?.let(set) }, wide = true)
    if (editing) {
        androidx.activity.compose.BackHandler { editing = false }
        var from by remember { mutableStateOf(visible?.from?.toString().orEmpty()) }
        var through by remember { mutableStateOf(visible?.through?.toString().orEmpty()) }
        Label(s("Dari · TTTT-BB-HH", "From · YYYY-MM-DD"), 14)
        Field(from, "2026-01-01", "flow-start") { from = it }
        Label(s("Sampai · TTTT-BB-HH", "Through · YYYY-MM-DD"), 14)
        Field(through, today.toString(), "flow-end") { through = it }
        val candidate = period.custom(from, through, today)
        if (candidate == null) Label(s("Periksa tanggal, urutan, dan batas hari ini.",
            "Check dates, order and today's limit."), 14, color = s.red)
        Action(s("Terapkan", "Apply"), full.testTag("flow-apply"), true, candidate != null) {
            candidate?.let(set)
            editing = false
        }
        Action(s("Batal", "Cancel"), full.testTag("flow-cancel")) { editing = false }
    }
    if (period.fixed != null || period.range != FlowRange.Current) {
        Action(s("Kembali ke periode ini", "Back to current period"), full.testTag("flow-reset")) {
            set(FlowPeriod(payday = period.payday))
        }
    }
}
