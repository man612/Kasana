package id.lajur.lab

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.snap
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

@Composable
internal fun CatalogRow(title: String, subtitle: String? = null, amount: Long? = null,
    tint: Color? = null, modifier: Modifier = Modifier, glyph: LajurGlyph? = null, open: (() -> Unit)? = null) {
    val s = style
    Row(modifier.fillMaxWidth().heightIn(min = 58.dp)
        .then(if (open != null) Modifier.motionClick(onClick = open) else Modifier)
        .padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        if (glyph != null) Box(Modifier.size(34.dp).background(s.field, RoundedCornerShape(11.dp)), contentAlignment = Alignment.Center) { LajurIcon(glyph, s.text) }
        else if (tint != null) Box(Modifier.size(10.dp).background(tint, CircleShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Label(title, 14, true)
            subtitle?.let { Label(it, 12, color = s.muted) }
        }
        amount?.let { Label(s.money(it), 14, true, align = TextAlign.End) }
        if (open != null) ChoiceChevron()
    }
}

@Composable
internal fun CatalogGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(style.field), content = content)
}

@Composable
internal fun PlanningPanel(panel: Panel, ledger: Ledger, model: LabModel) {
    val s = style
    when (panel) {
        Panel.Planned -> {
            RevealItem(0) {
                Column(Modifier.fillMaxWidth().padding(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Label(s("Arus kas terencana", "Planned net flow"), 13, color = s.muted)
                    RollingMoney(ledger.planned.sumOf { it.signed }, 28, signed = true)
                    Label(s("Tidak memengaruhi saldo aktual", "Excluded from actual balances"), 12, color = s.muted)
                }
            }
            ledger.planned.sortedBy { it.date }.forEachIndexed { index, entry ->
                RevealItem(index + 1) {
                    Column {
                        Label(s.day(entry.date) + " " + entry.date.year, 12, color = s.muted)
                        EntryLine(entry, model, Panel.Planned)
                        Hairline()
                    }
                }
            }
            if (ledger.planned.isEmpty()) Label(s("Belum ada transaksi terencana", "No planned records"), color = s.muted)
        }
        Panel.Budget -> {
            val budget = ledger.catalog.budget
            if (budget == null) Label(s("Belum ada anggaran", "No budget"))
            else {
                val remaining = budget.lines.map { line -> line.assigned + ledger.netForCategories(line.categoryIds, budget.start, budget.end.minusDays(1)) }
                RevealItem(0) {
                    Column {
                        Label(budget.name, 15, true)
                        Label(s.day(budget.start) + " – " + s.day(budget.end.minusDays(1)), 12, color = s.muted)
                        RollingMoney(remaining.sum(), 28)
                        Label(s("Tersedia dari ", "Available of ") + s.money(budget.lines.sumOf { it.assigned }), 12, color = s.muted)
                    }
                }
                budget.lines.forEachIndexed { index, line ->
                    val used = line.assigned - remaining[index]
                    RevealItem(index + 1) {
                        CatalogGroup {
                            CatalogRow(line.name, s("Batas ", "Limit ") + s.money(line.assigned), remaining[index],
                                modifier = Modifier.testTag("budget-${line.id}"), open = {
                                    model.update { copy(tab = Tab.Journal, panel = null, filter = "", filters =
                                        JournalFilter(categoryId = line.categoryIds.singleOrNull(), monthOnly = true), offset = 0) }
                                })
                            Meter(used, line.assigned, if (used > line.assigned) s.red else s.green)
                        }
                    }
                }
            }
        }
        Panel.Goals -> {
            ledger.catalog.goals.forEachIndexed { index, goal ->
                val progress = ledger.goalValue(goal)
                RevealItem(index) {
                    CatalogGroup {
                        CatalogRow(goal.name, s("Target ", "Target ") + s.money(goal.target), progress, pigment(goal.color),
                            modifier = Modifier.testTag("goal-"+goal.id), open = { model.update { copy(panel = Panel.GoalDetail, selectedEntityId = goal.id) } })
                        Meter(progress, goal.target, pigment(goal.color))
                        Label(s("Target ", "Target ") + s.day(goal.due) + " " + goal.due.year, 12, color = s.muted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                }
            }
            if (ledger.catalog.goals.isEmpty()) Label(s("Belum ada tujuan", "No goals"))
        }
        Panel.Trackers -> {
            ledger.catalog.trackers.forEachIndexed { index, tracker ->
                val used = -ledger.netForCategories(tracker.categoryIds, tracker.start, tracker.end)
                RevealItem(index) {
                    CatalogGroup {
                        CatalogRow(tracker.name, s("Batas ", "Limit ") + s.money(tracker.limit), used, pigment(tracker.color),
                            modifier = Modifier.testTag("tracker-"+tracker.id),
                            open = { model.update { copy(panel = Panel.TrackerDetail, selectedEntityId = tracker.id) } })
                        Meter(used, tracker.limit, pigment(tracker.color))
                        Label(s.day(tracker.start) + " – " + s.day(tracker.end), 12, color = s.muted,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp))
                    }
                }
            }
            if (ledger.catalog.trackers.isEmpty()) Label(s("Belum ada pelacak", "No trackers"))
        }
        Panel.Groups -> {
            ledger.catalog.groups.forEachIndexed { index, group ->
                val rows = ledger.entries.filter { it.id in group.transactionIds }
                RevealItem(index) {
                    CatalogGroup {
                        CatalogRow(group.name, group.note, rows.sumOf { it.signed })
                        rows.forEach { row -> SheetRule(); EntryLine(row, model, Panel.Groups) }
                    }
                }
            }
        }
        Panel.PayeeDirectory -> {
            var query by remember { mutableStateOf("") }
            RevealItem(0) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(query,s("Cari penerima", "Find payee"),"directory-payee-search"){query=it.take(200)} }
                    Action(s("Tambah", "Add"),Modifier.testTag("add-payee-directory"),true) { model.openMetadata(MetadataKind.Payee,seed=query) }
                }
            }
            RevealItem(1) {
                CatalogGroup {
                    ledger.catalog.payees.filter { it.name.contains(query,true) || it.aliases.any { alias -> alias.contains(query,true) } }.forEachIndexed { index, payee ->
                        if (index > 0) SheetRule()
                        val rows = ledger.entries.filter { it.payeeId == payee.id }
                        CatalogRow(payee.name, rows.size.toString() + s(" transaksi", " entries"), rows.sumOf { it.signed },
                            pigment(payee.color), modifier = Modifier.testTag("payee-"+payee.id),
                            open = { model.update { copy(panel = Panel.PayeeDetail, selectedEntityId = payee.id) } })
                    }
                }
            }
        }
        Panel.TagDirectory -> {
            var query by remember { mutableStateOf("") }
            RevealItem(0) {
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp),verticalAlignment=Alignment.CenterVertically) {
                    Box(Modifier.weight(1f)) { Field(query,s("Cari tag", "Find tag"),"directory-tag-search"){query=it.take(100)} }
                    Action(s("Tambah", "Add"),Modifier.testTag("add-tag-directory"),true) { model.openMetadata(MetadataKind.Tag,seed=query) }
                }
            }
            RevealItem(1) {
                CatalogGroup {
                    ledger.catalog.tags.filter{it.name.contains(query,true)}.forEachIndexed { index, tag ->
                        if (index > 0) SheetRule()
                        val rows = ledger.entries.filter { tag.id in it.tagIds }
                        CatalogRow(tag.name, rows.size.toString() + s(" transaksi", " entries"), rows.sumOf { it.signed },
                            pigment(tag.color), modifier=Modifier.testTag("tag-directory-"+tag.id),
                            open = { model.update { copy(panel = Panel.TagDetail, selectedEntityId = tag.id) } })
                    }
                }
            }
        }
        else -> error("Not a catalog panel")
    }
}

@Composable
internal fun Meter(value: Long, total: Long, tone: Color) {
    val s = style
    val reduced = LocalReducedMotion.current
    val ratio = if (total <= 0) 0f else (value.toDouble() / total).toFloat().coerceIn(0f,1f)
    val fill = animateFloatAsState(ratio, if (reduced) snap() else spring(.84f, 370f), label = "Progress")
    Canvas(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).height(6.dp)
        .clip(CircleShape).background(s.muted.copy(.15f))) {
        drawRect(tone, size = Size(size.width * fill.value.coerceIn(0f,1f), size.height))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterPanel(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val filter = session.filters
    fun change(block: JournalFilter.() -> JournalFilter) = model.update {
        if (panel == Panel.Filters) copy(filters = filters.block()) else this
    }
    @Composable fun FilterGroup(label: String, options: List<Pair<String, String>>, selected: String?, choose: (String?) -> Unit) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(label, 13, true, color = s.muted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                options.forEach { (key, name) ->
                    val active = selected == key
                    Action(name, primary = active) { choose(key.takeUnless { active }) }
                }
            }
        }
    }
    RevealItem(0) {
        FilterGroup(s("Jenis", "Type"), Kind.entries.map { it.name to s.kind(it) }, filter.kind?.name) { key ->
            change { copy(kind = key?.let { Kind.valueOf(it) }) }
        }
    }
    RevealItem(1) {
        FilterGroup(s("Akun", "Accounts"), ledger.accounts.map { it.id to it.name }, filter.accountId) { key -> change { copy(accountId = key) } }
    }
    RevealItem(2) {
        FilterGroup(s("Kategori", "Category"), ledger.categories.map { it.id to it.name }, filter.categoryId) { key -> change { copy(categoryId = key) } }
    }
    RevealItem(3) {
        FilterGroup(s("Tag", "Tags"), ledger.catalog.tags.map { it.id to it.name }, filter.tagId) { key -> change { copy(tagId = key) } }
    }
    if (filter.payeeId != null) Action(s("Hapus filter penerima", "Clear payee filter"), Modifier.fillMaxWidth()) { change { copy(payeeId = null) } }
    RevealItem(4) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label(s("Hanya bulan yang dipilih", "Selected month only"), 14, true, modifier = Modifier.weight(1f))
            SmallToggle(filter.monthOnly, true, "filter-month") { change { copy(monthOnly = !monthOnly) } }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action(s("Reset", "Reset"), Modifier.weight(1f)) { change { JournalFilter() } }
        Action(s("Selesai", "Done"), Modifier.weight(1f), primary = true) { model.update { back() } }
    }
}
