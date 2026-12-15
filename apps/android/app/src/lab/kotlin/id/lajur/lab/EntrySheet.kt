package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import id.lajur.mobile.AmountInput

// UI-only state lives at the sheet boundary. The draft and validation still belong to Session.
@Composable
internal fun Editor(
    draft: Draft, ledger: Ledger, model: LabModel, saving: Boolean, reduced: Boolean,
    returningFrom: Panel?, open: (Panel) -> Unit
) {
    val s = style
    fun edit(change: Draft.() -> Draft) = model.update {
        val current = this.draft
        if (panel == Panel.Editor && current?.key == draft.key)
            copy(draft = current.change(), saveFailed = false) else this
    }
    val source = remember { FocusRequester() }
    val other = remember { FocusRequester() }
    val payment = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        // Restore focus to the opener, not the amount field (which would reopen the IME).
        when (returningFrom) {
            Panel.Source -> source.requestFocus()
            Panel.Category, Panel.Destination -> other.requestFocus()
            Panel.Payment -> payment.requestFocus()
            else -> Unit
        }
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        AmountInput(draft.digits, s("Jumlah rupiah", "Amount in rupiah"), "amount",
            s.text, s.field, s.muted, centered = true, enabled = !saving) { edit { copy(digits = it) } }
        if (draft.digits.isNotEmpty() && draft.amount == null) {
            Label(s("Masukkan 1–12 digit, lebih dari nol.", "Enter 1–12 digits, above zero."), 13, color = s.red,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, align = TextAlign.Center)
        }
        Label(s.day(ledger.asOf) + " " + ledger.asOf.year + s(" · sementara", " · session only"),
            13, color = s.muted, align = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
    }
    KindSelector(draft.kind, saving, reduced) { edit { copy(kind = it) } }
    val transfer = draft.kind == Kind.Transfer
    val large = LocalDensity.current.fontScale > 1.15f
    @Composable fun Account(modifier: Modifier) {
        ChoiceTile(s("Rekening", "Account"), draft.from.name, modifier.testTag("source").focusRequester(source),
            !saving, { open(Panel.Source) }) { AccountMark(draft.from) }
    }
    @Composable fun Detail(modifier: Modifier) {
        val panel = if (transfer) Panel.Destination else Panel.Category
        ChoiceTile(if (transfer) s("Tujuan", "Destination") else s("Kategori", "Category"),
            if (transfer) draft.to?.name ?: s("Pilih tujuan", "Choose account") else draft.category.name,
            modifier.testTag("other").focusRequester(other), !saving, { open(panel) }) {
            if (!transfer) Entity(draft.category)
            else if (draft.to != null) AccountMark(draft.to)
            else Entity(ledger.categories.single { it.icon == "arrow-swap-20-filled" })
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // 360dp viewport minus two 8dp gutters and two 16dp insets.
        if (maxWidth >= 312.dp && !large) {
            Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Account(Modifier.weight(1f).fillMaxHeight())
                Detail(Modifier.weight(1f).fillMaxHeight())
            }
        } else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Account(Modifier.fillMaxWidth())
            Detail(Modifier.fillMaxWidth())
        }
    }
    Column(Modifier.clip(RoundedCornerShape(17.dp)).background(s.field)) {
        Row(Modifier.fillMaxWidth().testTag("payment").focusRequester(payment).heightIn(min = 52.dp)
            .clickable(enabled = !saving, role = Role.Button) { open(Panel.Payment) }
            .padding(horizontal = 14.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Label(s("Pembayaran", "Payment"), 13, color = s.muted, modifier = Modifier.weight(1f))
            Label(s.payment(draft.payment), 14, true, modifier = Modifier.weight(1f), align = TextAlign.End)
            ChoiceChevron()
        }
        SheetRule()
        Field(draft.note, s("Catatan opsional", "Optional note"), "note") {
            if (it.length <= 160) edit { copy(note = it) }
        }
    }
}

@Composable
private fun KindSelector(kind: Kind, saving: Boolean, reduced: Boolean, select: (Kind) -> Unit) {
    val s = style
    val target = kind.ordinal.toFloat()
    val phase = if (reduced) rememberUpdatedState(target) else animateFloatAsState(
        target, spring(.9f, 510f), label = "Transaction kind")
    // Draw a single traveling island, never a second selected semantic node.
    val vertical = LocalDensity.current.fontScale > 1.25f
    val track = Modifier.fillMaxWidth().selectableGroup().clip(RoundedCornerShape(if (vertical) 18.dp else 28.dp))
        .background(s.field).padding(3.dp).drawBehind {
            val slots = Kind.entries.size
            val raw = phase.value.coerceIn(0f, (slots - 1).toFloat())
            val width = if (vertical) size.width else size.width / slots
            val height = if (vertical) size.height / slots else size.height
            val progress = if (layoutDirection == LayoutDirection.Rtl && !vertical) slots - 1 - raw else raw
            drawRoundRect(s.card, if (vertical) Offset(0f, progress * height) else Offset(progress * width, 0f),
                Size(width, height), CornerRadius(if (vertical) 15.dp.toPx() else height / 2f))
        }
    @Composable fun Option(item: Kind, modifier: Modifier) {
        val selected = kind == item
        Box(modifier.heightIn(min = 48.dp).testTag(item.name)
            .selectable(selected, enabled = !saving, role = Role.RadioButton) { select(item) }
            .padding(horizontal = 2.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
            Label(s.kind(item), 13, selected, if (selected) s.text else s.muted, align = TextAlign.Center)
        }
    }
    if (vertical) Column(track) { Kind.entries.forEach { Option(it, Modifier.fillMaxWidth()) } }
    else Row(track) { Kind.entries.forEach { Option(it, Modifier.weight(1f)) } }
}

@Composable
private fun ChoiceTile(
    name: String, value: String, modifier: Modifier, enabled: Boolean,
    open: () -> Unit, mark: @Composable () -> Unit
) {
    val s = style
    Column(modifier.clip(RoundedCornerShape(17.dp)).background(s.field)
        .clickable(enabled = enabled, role = Role.Button, onClick = open).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 40.dp), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween) {
            mark()
            ChoiceChevron()
        }
        Label(name, 12, color = s.muted)
        Label(value, 14, true)
    }
}

@Composable
private fun ChoiceChevron() {
    val ink = style.muted
    Canvas(Modifier.size(16.dp)) {
        val dx = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
        val pivot = center + Offset(dx * size.width * .13f, 0f)
        for (sign in listOf(-1f, 1f)) {
            drawLine(ink, pivot, pivot + Offset(-dx * size.width * .26f, sign * size.height * .26f),
                1.3.dp.toPx(), StrokeCap.Round)
        }
    }
}

@Composable
internal fun SheetRule() {
    Box(Modifier.fillMaxWidth().padding(horizontal = 14.dp).height(1.dp).background(style.text.copy(.07f)))
}

private data class Option(
    val title: String, val draft: Draft, val account: Account? = null, val category: Category? = null
)

@Composable
internal fun Picker(panel: Panel, draft: Draft, ledger: Ledger, model: LabModel) {
    val s = style
    var filter by remember { mutableStateOf("") }
    val options = remember(panel, draft, ledger, s) {
        when (panel) {
            Panel.Source -> ledger.accounts.map {
                Option(it.name, draft.copy(from = it, to = draft.to?.takeUnless { target -> target == it }), account = it)
            }
            Panel.Destination -> ledger.accounts.filterNot { it == draft.from }.map {
                Option(it.name, draft.copy(to = it), account = it)
            }
            Panel.Category -> ledger.categories.filterNot { it.icon.startsWith("arrow-swap") }.map {
                Option(it.name, draft.copy(category = it), category = it)
            }
            else -> payments.map { Option(s.payment(it), draft.copy(payment = it)) }
        }
    }
    val term = filter.trim()
    val matches = remember(options, term) { options.filter { it.title.contains(term, true) } }
    Field(filter, s("Cari", "Search"), "pickerSearch") { filter = it.take(100) }
    // Keep the search field still when narrowing a list; only the results scroll.
    val height = if (panel == Panel.Payment) 168.dp else 356.dp
    Column(Modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(17.dp)).background(s.field)
        .selectableGroup().verticalScroll(key(term) { rememberScrollState() })) {
        if (matches.isEmpty()) Label(s("Tidak ada hasil", "No matches"), color = s.muted,
            modifier = Modifier.padding(18.dp).semantics { liveRegion = LiveRegionMode.Polite })
        matches.forEachIndexed { index, option ->
            if (index > 0) SheetRule()
            val chosen = draft == option.draft
            Row(Modifier.fillMaxWidth().heightIn(min = 55.dp)
                .selectable(chosen, role = Role.RadioButton) {
                    model.update {
                        if (this.panel == panel && this.draft == draft)
                            copy(draft = option.draft, panel = Panel.Editor, saveFailed = false) else this
                    }
                }.padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                option.account?.let { AccountMark(it) }
                option.category?.let { Entity(it) }
                Column(Modifier.weight(1f)) {
                    Label(option.title, 14, chosen)
                    option.account?.let { Label(s.money(ledger.balances.getValue(it)), 12, color = s.muted) }
                }
                if (chosen) Canvas(Modifier.size(20.dp)) {
                    val corner = Offset(size.width * .39f, size.height * .72f)
                    drawLine(s.text, Offset(size.width * .16f, size.height * .50f), corner, 1.6.dp.toPx(), StrokeCap.Round)
                    drawLine(s.text, corner, Offset(size.width * .85f, size.height * .26f), 1.6.dp.toPx(), StrokeCap.Round)
                }
            }
        }
    }
}
