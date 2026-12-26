package id.lajur.lab

import androidx.compose.ui.layout.layout

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.onSizeChanged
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import id.lajur.mobile.AmountInput

// UI-only state lives at the sheet boundary. The draft and validation still belong to Session.
@Composable
internal fun Editor(
    draft: Draft, ledger: Ledger, model: LabModel, freshBook: Boolean, saving: Boolean, reduced: Boolean,
    returningFrom: Panel?, appliedTemplate:TransactionTemplate?, duplicateEligible:Boolean,
    more: Boolean, showOptions: (Boolean) -> Unit,
    confirmTransfer: Boolean, askTransfer: (Boolean) -> Unit, templateFocus: FocusRequester, open: (Panel) -> Unit
) {
    val s = style
    fun edit(change: Draft.() -> Draft) = model.update {
        val current = this.draft
        if (panel == Panel.Editor && current?.key == draft.key) {
            val next=current.change()
            copy(draft=next,saveFailed=false,appliedTemplateId=appliedTemplateId.takeIf{next.kind==current.kind})
        } else this
    }
    val source = remember { FocusRequester() }
    val other = remember { FocusRequester() }
    val payment = remember { FocusRequester() }
    val dateFocus = remember { FocusRequester() }
    val payeeFocus = remember { FocusRequester() }
    val tagsFocus = remember { FocusRequester() }
    val splitFocus = remember { FocusRequester() }
    val transfer = draft.kind == Kind.Transfer
    val kindChange = changePhase(transfer,Motion.EntryControlDuration)
    val invalidUrl = !validLink(draft.url)
    val badSplit = !draft.validSplits(ledger.categories)
    val expanded = more || invalidUrl || badSplit
    val summary = s.entrySummary(draft, ledger)
    LaunchedEffect(Unit) {
        // Restore focus to the opener, not the amount field (which would reopen the IME).
        when (returningFrom) {
            Panel.Source -> source.requestFocus()
            Panel.Category, Panel.Destination -> other.requestFocus()
            Panel.Payment -> payment.requestFocus()
            Panel.DatePicker -> dateFocus.requestFocus()
            Panel.Payee -> if (expanded && !transfer) payeeFocus.requestFocus()
            Panel.Tags -> if (expanded) tagsFocus.requestFocus()
            Panel.Split -> if (expanded && !transfer) splitFocus.requestFocus()
            Panel.Templates -> if(draft.templateVisible())templateFocus.requestFocus()
            else -> Unit
        }
    }
    RevealItem(0) { KindTrack(draft.kind, saving=saving, planned=draft.isPlanned || draft.splits.isNotEmpty()) { next ->
        val needsConfirmation = next == Kind.Transfer && draft.payeeId != null
        askTransfer(needsConfirmation)
        if (!needsConfirmation && next != null) edit { changeKind(next, ledger) }
    } }
    RevealItem(1) { Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            // Budget a whole grouped run including the currency and caret. Keep the same
            // editable node and selection, including at the 9 -> 10 digit boundary.
            val length = draft.digits.length.coerceIn(1,12)
            val em = 1.85f + length * .61f + ((length - 1) / 3) * .32f
            val font = ((maxWidth.value - 6f) / (em * LocalDensity.current.fontScale)).toInt().coerceIn(12,44)
            AmountInput(draft.digits, s("Jumlah rupiah", "Amount in rupiah"), "amount",
                s.text, s.field, s.muted, centered = true, enabled = !saving, fieldFontSize=font,
                groupSeparator=if(s.english) ',' else '.', fontFamily=FontFamily.SansSerif,
                displayWeight=FontWeight.Bold, wheel=true) { edit { copy(digits = entryDigits(it, s.english)) } }
        }
        if (draft.digits.isNotEmpty() && draft.amount == null) {
            Label(s("Masukkan 1–12 digit, lebih dari nol.", "Enter 1–12 digits, above zero."), 13, color = s.red,
                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }, align = TextAlign.Center)
        }
        val day = draft.date ?: ledger.asOf
        val dateIssue=ledger.draftDateIssue(draft)
        Row(Modifier.componentEntrance(3).heightIn(min = 48.dp).testTag("entry-date").focusRequester(dateFocus)
            .motionClick(enabled = !saving) { open(Panel.DatePicker) }
            .padding(vertical=5.dp).background(s.sheetCard,RoundedCornerShape(18.dp))
            .padding(horizontal=13.dp,vertical=6.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            LajurIcon(LajurGlyph.Calendar, if (draft.isPlanned) s.symbolGold else s.blue, Modifier.size(18.dp))
            Label(s.day(day) + " " + day.year + " · " + (draft.time ?: ledger.asOfTime).format(java.time.format.DateTimeFormatter.ofPattern("HH:mm")) + if (draft.isPlanned) s(" · terencana", " · planned") else "",
                13, color = if(dateIssue==null)s.text else s.red, align = TextAlign.Center,
                modifier = Modifier.weight(1f, fill = false))
            ChoiceChevron()
        }
        if(dateIssue!=null)Label(s.draftDateMessage(dateIssue),12,color=s.red,align=TextAlign.Center,
            modifier=Modifier.testTag("entry-date-error").semantics{liveRegion=LiveRegionMode.Polite})
    } }
    if (confirmTransfer) {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Label(s("Beralih ke transfer akan melepas mitra dan tag otomatisnya.",
                "Switching to transfer removes the payee and their automatic tags."), 13)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Action(s("Batal", "Cancel"), Modifier.weight(1f).testTag("keep-payee")) { askTransfer(false) }
                Action(s("Beralih", "Switch"), Modifier.weight(1f).testTag("switch-transfer"), enabled = !saving) {
                    edit { changeKind(Kind.Transfer, ledger) }
                }
            }
        }
    }
    if (draft.isPlanned || draft.splits.isNotEmpty()) {
        Label(s("Nonaktifkan jadwal dan pembagian untuk transfer.", "Transfers require no schedule or splits."),
            12, color = s.muted, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
    // Only an explicit reversal moves the two identities. Keep the role
    // labels, hit regions, focus and button still throughout the change.
    var swapTarget by remember(draft.key) { mutableStateOf<Pair<String,String>?>(null) }
    val swapProgress = if (!reduced && transfer && draft.to != null &&
        swapTarget == (draft.from.id to draft.to.id)) rememberReveal(swapTarget, Motion.ContextChangeDuration) else null
    @Composable fun Account(modifier: Modifier, narrow: Boolean = false, stacked: Boolean = false) {
        ChoiceTile(if (transfer) s("Dari", "From") else if (narrow) s("Akun", "Account") else s("Rekening", "Account"), draft.from.name, modifier.testTag("source").focusRequester(source),
            !saving, { open(Panel.Source) }, provider = draft.from.providerCaption(),
            swap = swapProgress, stacked = stacked, narrow = narrow, direction = 1f) { AccountMark(draft.from, 32.dp, captioned = true) }
    }
    @Composable fun Detail(modifier: Modifier, narrow: Boolean = false, stacked: Boolean = false) {
        val panel = if (transfer) Panel.Destination else Panel.Category
        ChoiceTile(if (transfer) s("Ke", "To") else s("Kategori", "Category"),
            if (transfer) draft.to?.name ?: s("Pilih tujuan", "Choose account") else draft.category.name,
            modifier.componentEntrance(3).testTag("other").focusRequester(other), !saving, { open(panel) }, missing = transfer && draft.to == null,
            provider = if (transfer) draft.to?.providerCaption() else null,
            swap = swapProgress, stacked = stacked, narrow = narrow, direction = -1f) {
            if (!transfer) Box(Modifier.size(32.dp)) { Entity(draft.category) }
            else if (draft.to != null) AccountMark(draft.to, 32.dp, captioned = true)
            else Entity(ledger.categories.single { it.icon == "arrow-swap-20-filled" })
        }
    }
    // Animate the measured live group. Never retain a stale category, payment
    // or account selector after the draft has changed kind.
    Column(Modifier.fillMaxWidth().resizeForContent(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        RevealItem(2) { BoxWithConstraints(Modifier.fillMaxWidth()) {
            val labels = listOf(draft.from.name, if (transfer) draft.to?.name ?: s("Pilih tujuan","Choose account") else draft.category.name)
            // Preserve two balanced touch targets on 320 dp devices. Measure
            // the actual padding and gaps used by ChoiceTile before pairing.
            val gap = if (maxWidth < 280.dp) LajurSpacing.related else LajurSpacing.item
            val cell = (maxWidth.value - gap.value) / 2f
            val narrow = cell < 150
            val accountLabel = if (transfer) s("Dari","From") else if (narrow) s("Akun","Account") else s("Rekening","Account")
            val detailLabel = if (transfer) s("Ke","To") else s("Kategori","Category")
            val contentWidth = cell - 2f * choiceInset(narrow).value
            val titleWidth = contentWidth - 32f - 16f - 2f * choiceGap(narrow).value
            if (cell >= 128 && LocalDensity.current.fontScale <= 1.25f &&
                fitsEntryRow(listOf(accountLabel), 11, titleWidth) &&
                fitsEntryRow(listOf(detailLabel), 11, titleWidth) &&
                fitsEntryRow(labels, 13, contentWidth)) {
                Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    Account(Modifier.weight(1f).fillMaxHeight(), narrow)
                    Detail(Modifier.weight(1f).fillMaxHeight(), narrow)
                }
            } else Column(verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                Account(Modifier.fillMaxWidth(), stacked = true)
                Detail(Modifier.fillMaxWidth(), stacked = true)
            }
        } }
        if (freshBook && transfer && ledger.accounts.size == 1) {
            Label(s("Tambahkan rekening kedua di menu Rekening untuk melakukan transfer.",
                "Add a second account in Accounts to transfer money."), 12, color = s.muted,
                modifier = Modifier.testTag("transfer-needs-account"))
        } else if (freshBook && draft.editingId == null && draft.amount != null) {
            if (draft.isPlanned) {
                Label(s("Rencana belum mengubah saldo.", "Plans do not change the balance yet."),
                    12, color = s.muted, modifier = Modifier.testTag("planned-balance"))
            } else if (ledger.accepts(draft)) {
                val after = ledger.balanceAfterEntry(draft)
                if (after != null) {
                    val tone = if (after < 0L) s.red else s.text
                    ValuePair(s.money(after), Modifier.fillMaxWidth().testTag("entry-balance")
                        .semantics(mergeDescendants = true) { }.padding(horizontal = 8.dp), tone) {
                        Label(if (transfer) s("Sisa di rekening asal", "Source balance after transfer")
                            else s("Saldo setelah dicatat", "Balance after posting"), 12, color = s.muted)
                    }
                }
            }
        }
        if (transfer && draft.to != null) {
            val reversed = ledger.reverseTransfer(draft)
            if (reversed != null) {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).reform(kindChange,4).testTag("swap-accounts")
                    .motionClick(!saving) {
                        swapTarget = reversed.from.id to draft.from.id
                        edit { ledger.reverseTransfer(this) ?: this }
                    },
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically) {
                    LajurIcon(LajurGlyph.Transfer, s.blue, Modifier.graphicsLayer {
                        rotationZ = if (swapProgress == null) 0f else 180f * Motion.reveal(swapProgress.value, 0)
                    })
                    Label(s("Tukar rekening", "Swap accounts"), 13, true, s.blue)
                }
            }
            if (draft.amount != null && !ledger.loanDraftAllowed(draft))
                Label(s("Periksa tujuan dan sisa pinjaman.", "Check destination and outstanding loan."),
                    13, color = s.red, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
        }
        if (!transfer) RevealItem(3) {
            DetailChoice(s("Pembayaran", "Payment"), s.payment(draft.payment),
                Modifier.testTag("payment").focusRequester(payment).reform(kindChange,4,-1f), !saving,LajurGlyph.Cards) { open(Panel.Payment) }
        }
    }
    RevealItem(4) {
        DraftNote(draft.note) { if (it.length <= 1000) edit { copy(note = it) } }
    }
    if (appliedTemplate != null && draft.templateVisible()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Label(appliedTemplate.name, 13, true, modifier = Modifier.weight(1f))
            Action(s("Lepas","Detach"), Modifier.testTag("template-detach"), enabled = !saving) {
                model.update { if(panel == Panel.Editor && this.draft?.key == draft.key) copy(appliedTemplateId=null) else this }
            }
        }
    }
    if(duplicateEligible&&draft.editingId!=null&&ledger.canDuplicateDraft(draft)) {
        Action(s("Duplikat sebagai draf","Duplicate as draft"),Modifier.fillMaxWidth().testTag("editor-duplicate"),
            enabled=!saving,onClick=model::duplicateReceipt)
    }
    RevealItem(5) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val locked = invalidUrl || badSplit
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("more-options")
                .motionClick(enabled = !saving && !locked) { showOptions(!more) }
                .semantics{stateDescription=if(expanded)s("Terbuka","Expanded")else s("Tertutup","Collapsed")},
                verticalAlignment = Alignment.CenterVertically) {
                LajurIcon(LajurGlyph.Sliders, if (expanded) s.blue else s.muted, Modifier.padding(horizontal=8.dp).size(19.dp))
                Column(Modifier.weight(1f).padding(vertical = 6.dp, horizontal = 4.dp)) {
                    Label(s("Opsi lainnya", "More options"), 14, true)
                    val hint = when {
                        invalidUrl -> s("Periksa tautan", "Check link")
                        badSplit -> s("Periksa pembagian", "Check split")
                        summary.isNotEmpty() -> summary
                        transfer -> s("Tag, referensi, tautan", "Tags, reference, link")
                        LocalDensity.current.fontScale > 1.3f -> s("Jadwal, mitra, tag", "Schedule, payee, tags")
                        else -> s("Jadwal, pembagian, mitra, tag", "Schedule, splits, payee, tags")
                    }
                    if (!expanded || locked || summary.isNotEmpty())
                        Label(hint, 12, color = if (locked) s.red else s.muted, lines = 2)
                }
                val turn = if (reduced) rememberUpdatedState(if (expanded) 90f else 0f)
                    else animateFloatAsState(if (expanded) 90f else 0f, spring(Motion.TravelDamping,Motion.LayoutStiffness),label="Details arrow")
                Box(Modifier.graphicsLayer { rotationZ=turn.value }) { ChoiceChevron() }
            }
            MotionVisibility(expanded, follow=true) {
                Column(Modifier.resizeForContent(),verticalArrangement = Arrangement.spacedBy(LajurSpacing.item)) {
                    if (ledger.canToggleDraftPlan(draft)) {
                        val label = s("Terencana", "Planned")
                        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start=12.dp),
                            horizontalArrangement=Arrangement.spacedBy(9.dp),verticalAlignment=Alignment.CenterVertically) {
                            LajurIcon(LajurGlyph.Clock,symbolColor(LajurGlyph.Clock),Modifier.size(20.dp))
                            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                                Label(label, 13, true, modifier = Modifier.clearAndSetSemantics { })
                                Label(if (draft.isPlanned) s("Belum masuk saldo", "Excluded from balance")
                                    else s("Jadwalkan untuk nanti", "Schedule for later"), 12, color = s.muted)
                            }
                            SmallToggle(draft.isPlanned, !saving, "planned-toggle", label) {
                                edit { ledger.setDraftPlan(this, !isPlanned) }
                            }
                        }
                    }
                    if (!transfer) DetailChoice(s("Pecah kategori", "Split categories"),
                        if (draft.splits.isEmpty()) s("Tambah", "Add") else draft.splits.size.toString() + s(" pembagian", " splits"),
                        Modifier.testTag("split-editor").focusRequester(splitFocus), !saving, LajurGlyph.Layers) { open(Panel.Split) }
                    if (!transfer) DetailChoice(s("Mitra transaksi", "Payee / payer"),
                        ledger.catalog.payee(draft.payeeId)?.name ?: s("Pilih", "Choose"),
                        Modifier.testTag("payee").focusRequester(payeeFocus), !saving, LajurGlyph.Person) { open(Panel.Payee) }
                    @Composable fun OptionalRow(field:OptionalDraftField,tag:String,description:String,
                        content:@Composable ()->Unit) {
                        val filled=draft.hasOptionalValue(field)
                        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                            Box(Modifier.weight(1f)) { content() }
                            if(filled) Box(Modifier.size(48.dp).testTag(tag).semantics{contentDescription=description}
                                .motionClick(enabled=!saving) { model.update { requestOptionalRemoval(field) } },
                                contentAlignment=Alignment.Center) {
                                LajurIcon(LajurGlyph.Trash,s.muted,Modifier.size(19.dp))
                            }
                        }
                    }
                    OptionalRow(OptionalDraftField.Tags,"optional-clear-tags",s("Lepas tag","Clear tags")) {
                        DetailChoice(s("Tag", "Tags"),
                            ledger.catalog.tags(draft.tagIds).joinToString(", ") { it.name }.ifEmpty { s("Pilih", "Choose") },
                            Modifier.testTag("tags").focusRequester(tagsFocus), !saving,LajurGlyph.Tag) { open(Panel.Tags) }
                    }
                    Card {
                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                            LajurIcon(LajurGlyph.Link,s.blue,Modifier.size(18.dp))
                            Label(s("Referensi dan tautan","Reference and link"),13,true)
                        }
                        OptionalRow(OptionalDraftField.Reference,"optional-clear-reference",s("Hapus referensi","Clear reference")) {
                            Field(draft.reference.orEmpty(), s("Nomor referensi", "Reference number"), "reference") {
                                if (it.length <= 255) edit { copy(reference = it.takeIf(String::isNotBlank)) }
                            }
                        }
                        OptionalRow(OptionalDraftField.Url,"optional-clear-url",s("Hapus tautan","Clear link")) {
                            Field(draft.url.orEmpty(), s("Tautan (https://…)", "Link (https://…)"), "url") {
                                if (it.length <= 2048) edit { copy(url = it.takeIf(String::isNotBlank)) }
                            }
                        }
                        if(invalidUrl)Label(s("Periksa alamat HTTP atau HTTPS.",
                            "Use a full address starting with http:// or https://."),13,color=s.red,
                            modifier=Modifier.testTag("url-error").semantics{liveRegion=LiveRegionMode.Polite})
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DraftNote(value: String, change: (String) -> Unit) {
    val bring = remember { BringIntoViewRequester() }
    var focused by remember { mutableStateOf(false) }
    var height by remember { mutableIntStateOf(0) }
    // Follow line growth only. The text field owns its caret and its own scroll
    // above three lines, so typing within a line never retargets the sheet.
    LaunchedEffect(focused, height) {
        if (focused && height > 0) {
            withFrameNanos { }
            bring.bringIntoView()
        }
    }
    Box(Modifier.fillMaxWidth().bringIntoViewRequester(bring)
        .onFocusChanged { focused = it.hasFocus }.onSizeChanged { height = it.height }) {
        TextEntry(value, style("Catatan opsional","Optional note"),"note",lines=3,change=change)
    }
}

@Composable
internal fun KindTrack(kind: Kind?, includeAll: Boolean = false, saving: Boolean = false,
    planned: Boolean = false, inlineJournal: Boolean = false, select: (Kind?) -> Unit) {
    val s = style
    val reduced = LocalReducedMotion.current
    val flat = LocalFlatControls.current
    val slots = Kind.entries.size + if (includeAll) 1 else 0
    val target = (kind?.ordinal?.plus(if (includeAll) 1 else 0) ?: 0).toFloat()
    val phase = if (reduced) rememberUpdatedState(target) else animateFloatAsState(
        target, Motion.choiceSpec(), label = "Transaction kind")
    val scale = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val kindSize = if (inlineJournal && maxWidth < 216.dp) 11 else if (includeAll || scale > 1.25f) 12 else 13
        val vertical = !includeAll && !fitsEntryRow(Kind.entries.map(s::kind), kindSize, (maxWidth.value - 6f) / slots - 26f)
        val radius = if (vertical) 18.dp else 28.dp
        val tones=remember(s,includeAll) {
            (if(includeAll) listOf(s.blue) else emptyList()) + Kind.entries.map {
                when(it){Kind.Expense->s.red;Kind.Income->s.green;Kind.Transfer->s.blue}
            }
        }
        val track = Modifier.selectableGroup().clip(RoundedCornerShape(radius))
            .background(s.field).padding(3.dp).drawBehind {
                val raw = phase.value.coerceIn(0f, (slots - 1).toFloat())
                val width = if (vertical) size.width else size.width / slots
                val height = if (vertical) size.height / slots else size.height
                val progress = if (layoutDirection == LayoutDirection.Rtl && !vertical) slots - 1 - raw else raw
                val left=raw.toInt()
                val ink=androidx.compose.ui.graphics.lerp(tones[left],tones[minOf(tones.lastIndex,left+1)],raw-left)
                drawChoice(s, flat, if (vertical) Offset(0f, progress * height) else Offset(progress * width, 0f),
                    Size(width, height), CornerRadius(if (vertical) 15.dp.toPx() else height / 2f),ink)
            }
        @Composable fun Option(item: Kind?, modifier: Modifier) {
            val selected = kind == item
            val available = !saving && !(planned && item == Kind.Transfer)
            val tag = if (includeAll) "quick-" + (item?.name ?: "all") else requireNotNull(item).name
            Box(modifier.componentEntrance((item?.ordinal ?: 0) + 1).heightIn(min = 48.dp).testTag(tag)
                .motionSelect(selected, enabled = available) { select(item) }
                .padding(horizontal = 2.dp, vertical = 4.dp), contentAlignment = Alignment.Center) {
                val tone = when(item) {
                    Kind.Expense -> s.red
                    Kind.Income -> s.green
                    else -> s.blue
                }
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(5.dp)) {
                    if (!includeAll && item!=null) {
                        val lift=animateFloatAsState(if(selected) 1f else 0f,
                            if(reduced) androidx.compose.animation.core.snap() else Motion.flowSpring(),label="Entry direction")
                        Canvas(Modifier.layout { child, _ ->
                            val edge=17.dp.roundToPx()
                            val icon=child.measure(androidx.compose.ui.unit.Constraints.fixed(edge,edge))
                            val w=(edge*lift.value.coerceIn(0f,1f)).toInt()
                            layout(w,edge){ icon.placeRelative((w-edge)/2,0) }
                        }.graphicsLayer {
                            val t=lift.value
                            val jump=4f*t*(1f-t)
                            rotationZ=if(item==Kind.Transfer) jump*18f else 0f
                            translationY=jump*4.dp.toPx()*(if(item==Kind.Expense)-1f else 1f)
                            scaleX=t.coerceIn(0f,1.12f)
                            scaleY=scaleX
                        }) {
                            val color=tone.copy(if(available)1f else .36f)
                            fun line(x:Float,y:Float,u:Float,v:Float) =
                                drawLine(color,Offset(x*size.width,y*size.height),Offset(u*size.width,v*size.height),
                                    1.9.dp.toPx(),StrokeCap.Round)
                            if(item==Kind.Transfer) {
                                line(.12f,.33f,.88f,.33f);line(.88f,.33f,.67f,.12f)
                                line(.88f,.67f,.12f,.67f);line(.12f,.67f,.33f,.88f)
                            } else {
                                line(.18f,.82f,.82f,.18f)
                                val end=if(item==Kind.Expense).82f else .18f
                                line(end,1f-end,end,.5f)
                                line(end,1f-end,.5f,1f-end)
                            }
                        }
                    }
                    val textColor = androidx.compose.animation.animateColorAsState(
                        if (selected && includeAll) tone else if (selected) s.text
                        else if (!available) s.muted.copy(.55f) else s.muted,
                        if(reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.tween(Motion.FilterChipDuration),
                        label="Kind label")
                    Label(if (item == null) s("Semua","All") else s.kind(item), kindSize,
                        selected,textColor.value,align = TextAlign.Center)
                }
            }
        }
        if (inlineJournal) {
            val width=maxOf(maxWidth,(maxOf(48f,48f*scale)*slots).dp)
            Row(Modifier.horizontalScroll(rememberScrollState()).width(width)
                .selectableGroup()
                .drawBehind {
                    val cell=size.width/slots
                    val raw=phase.value.coerceIn(0f,(slots-1).toFloat())
                    val p=if(layoutDirection==LayoutDirection.Rtl)slots-1-raw else raw
                    val tone=when(kind){Kind.Income->s.green;Kind.Expense->s.red;else->s.blue}
                    val extension=Motion.indicatorStretch(p)*.16f
                    drawRoundRect(if(flat)s.text else tone,Offset((p+.25f-extension)*cell,size.height-4.dp.toPx()),
                        Size(cell*(.5f+extension*2f),2.dp.toPx()),CornerRadius(1.dp.toPx()))
                },verticalAlignment=Alignment.CenterVertically) {
                Option(null, Modifier.weight(1f))
                Kind.entries.forEach { Option(it, Modifier.weight(1f)) }
            }
        } else if (includeAll && maxWidth < (68 * slots * scale + 6).dp) {
            // Keep every type visible with enlarged fonts. Animate the two axes
            // independently so a diagonal move never stops in a third segment.
            val x = animateFloatAsState(target % 2f, if (reduced) androidx.compose.animation.core.snap()
                else Motion.choiceSpec(), label="Journal type column")
            val y = animateFloatAsState((target.toInt()/2).toFloat(), if (reduced) androidx.compose.animation.core.snap()
                else Motion.choiceSpec(), label="Journal type row")
            Column(Modifier.selectableGroup().fillMaxWidth().height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(21.dp)).background(s.field).padding(3.dp).drawBehind {
                    val left = x.value.coerceIn(0f,1f)
                    val top = y.value.coerceIn(0f,1f)
                    val column = if (layoutDirection == LayoutDirection.Rtl) 1f-left else left
                    drawChoice(s, flat, Offset(column*size.width/2f,top*size.height/2f),
                        Size(size.width/2f,size.height/2f),CornerRadius(18.dp.toPx()))
                }) {
                (listOf<Kind?>(null)+Kind.entries).chunked(2).forEach { pair ->
                    Row(Modifier.fillMaxWidth().weight(1f)) {
                        pair.forEach { Option(it,Modifier.weight(1f).fillMaxHeight()) }
                    }
                }
            }
        } else if (vertical) Column(Modifier.fillMaxWidth().then(track)) {
            Kind.entries.forEach { Option(it, Modifier.fillMaxWidth()) }
        } else {
            val width = if (includeAll) maxOf(maxWidth, (68 * slots * scale + 6).dp) else maxWidth
            Row(Modifier.horizontalScroll(rememberScrollState()).width(width).then(track)
                .height(IntrinsicSize.Min)) {
                if (includeAll) Option(null, Modifier.weight(1f).fillMaxHeight())
                Kind.entries.forEach { Option(it, Modifier.weight(1f).fillMaxHeight()) }
            }
        }
    }
}

private fun choiceInset(narrow: Boolean) = if (narrow) LajurSpacing.related else LajurSpacing.item
private fun choiceGap(narrow: Boolean) = if (narrow) LajurSpacing.caption else 6.dp

@Composable
private fun ChoiceTile(
    name: String, value: String, modifier: Modifier, enabled: Boolean,
    open: () -> Unit, missing: Boolean = false, provider: String?, swap: State<Float>?,
    stacked: Boolean, narrow: Boolean, direction: Float, mark: @Composable () -> Unit
) {
    val s = style
    val iconReveal=changePhase(value to provider,Motion.EditorIconDuration)
    val roleChange=changePhase(name,Motion.EditorIconDuration)
    // Move the layout node in the existing padding. A translated offscreen
    // alpha layer clips the outermost letters at the start of the swap.
    // Relative offset also follows the current reading direction.
    fun travel(distance: Float) = if (swap == null) Modifier else Modifier.offset {
        val delta = (direction * distance * (1f - Motion.revealGeometry(swap.value, 0))).dp.roundToPx()
        if (stacked) IntOffset(0, delta) else IntOffset(delta, 0)
    }
    Column(modifier.heightIn(min = 80.dp).motionClick(enabled = enabled, onClick = open)
        .clip(RoundedCornerShape(LajurSpacing.fieldRadius)).background(s.field)
        .padding(horizontal=choiceInset(narrow),vertical=10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(choiceGap(narrow))) {
            Box(Modifier.height(32.dp).then(travel(3f)).graphicsLayer {
                val p=Motion.revealGeometry(iconReveal?.value ?: 1f,0)
                scaleX=.88f+.12f*p
                scaleY=scaleX
                alpha=.72f+.28f*Motion.reveal(iconReveal?.value ?: 1f,0)
            }){mark()}
            Label(name, 11, color = s.muted, modifier = Modifier.weight(1f).reform(roleChange,0))
            ChoiceChevron()
        }
        Label(value, 13, true, if (missing) s.blue else s.text, modifier = travel(7f).reform(if (swap == null) iconReveal else null,1))
        provider?.let { Label(it, 11, color = s.muted, modifier = travel(7f).reform(if (swap == null) iconReveal else null,1)) }
    }
}

@Composable
internal fun ChoiceChevron(standalone: Boolean = false) {
    val ink = androidx.compose.ui.graphics.lerp(style.muted, style.text, .28f)
    val tint = style.text.copy(if (style.dark) .115f else .075f)
    Canvas(Modifier.size(if (standalone) 34.dp else 16.dp)) {
        if (standalone) drawCircle(tint)
        val side = if (standalone) 16.dp.toPx() else size.width * .92f
        val dx = if (layoutDirection == LayoutDirection.Ltr) 1f else -1f
        val pivot = center + Offset(dx * side * .13f, 0f)
        for (sign in -1..1 step 2) {
            drawLine(ink, pivot, pivot + Offset(-dx * side * .26f, sign * side * .26f),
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
            Panel.Source -> ledger.manualAccounts().filterNot { draft.kind == Kind.Transfer && it == draft.to }.map {
                Option(if(ledger.isArchived(it.id))it.name+s(" · Arsip"," · Archived")else it.name, draft.copy(from = it, to = draft.to?.takeUnless { target -> target == it },
                    payment = if (it == draft.from) draft.payment else ledger.catalog.accounts[it.id]?.defaultPayment ?: draft.payment), account = it)
            }
            Panel.Destination -> ledger.accounts.filterNot { it == draft.from || ledger.loan(it.id)?.archived==true || ledger.vehicle(it.id)!=null }.sortedBy{ledger.isArchived(it.id)}.map {
                Option(if(ledger.isArchived(it.id))it.name+s(" · Arsip"," · Archived")else it.name, draft.copy(to = it), account = it)
            }
            Panel.Category -> ledger.orderedCategories().filterNot { it.protected }.map {
                Option(ledger.categoryPath(it.id), draft.chooseCategory(it).copy(categoryUserTouched=true), category = it)
            }
            else -> payments.map { Option(s.payment(it), draft.copy(payment = it)) }
        }
    }
    val term = filter.trim()
    val matches = remember(options, term) {
        options.filter { it.title.contains(term,true) || it.account?.matchesAccount(term)==true }
    }
    if (panel!=Panel.Payment) RevealItem(0) {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(6.dp)) {
            Box(Modifier.weight(1f)) {
                val hint = if (panel==Panel.Category) s("Cari kategori","Find category") else s("Cari rekening","Find account")
                SearchEntry(filter,hint,"pickerSearch") { filter=it }
            }
            if (panel==Panel.Category) {
                Box(Modifier.size(48.dp).testTag("picker-category-create")
                    .semantics { contentDescription=s("Tambah kategori","Add category") }
                    .motionClick {
                        model.update { if(this.panel==Panel.Category) copy(panel=Panel.CategoryCreate,categoryOrigin=Panel.Category,
                            categoryParentId=null,categoryIssue=null) else this }
                    }.background(s.field,RoundedCornerShape(16.dp)),contentAlignment=Alignment.Center) {
                    LajurIcon(LajurGlyph.Plus,s.text)
                }
            }
        }
    }
    // With an on-screen keyboard keep the search target stable. A short list
    // shrinks naturally when the keyboard is hidden or a physical keyboard is used.
    val ime = WindowInsets.ime.getBottom(LocalDensity.current)>0
    val reserve = if (ime && panel!=Panel.Payment) (options.size*58).coerceIn(58,340).dp else 0.dp
    val reveal = LocalReveal.current
    Column(Modifier.fillMaxWidth().heightIn(min=reserve,max=356.dp)
        .selectableGroup().fadedScroll(key(term) { rememberScrollState() })) {
        CatalogGroup {
            if (matches.isEmpty()) Label(s("Tidak ada hasil. Coba kata lain.","No results. Try a different word."),13,
                color=s.muted, modifier=Modifier.padding(16.dp).testTag("picker-empty").semantics { liveRegion = LiveRegionMode.Polite })
            matches.forEachIndexed { index, option ->
                if (index > 0) SheetRule()
                // Selection follows the visible field, even if changing the
                // source would also refresh a default payment preference.
                val chosen = when (panel) {
                    Panel.Source -> draft.from.id==option.account?.id
                    Panel.Destination -> draft.to?.id==option.account?.id
                    Panel.Category -> draft.category.id==option.category?.id
                    else -> draft.payment==option.draft.payment
                }
                val id = option.account?.id ?: option.category?.id ?: option.draft.payment
                Row(Modifier.fillMaxWidth().testTag("pick-$id")
                    .then(if (reveal!=null) Modifier.revealAt(reveal,index,7f,initialAlpha=.55f) else Modifier)
                    .heightIn(min=LajurSpacing.rowHeight).motionSelect(chosen) {
                        model.update {
                            if (this.panel == panel && this.draft == draft)
                                copy(draft=option.draft,panel=Panel.Editor,saveFailed=false) else this
                        }
                    }.choiceFill(if(chosen) s.blue.copy(.085f) else androidx.compose.ui.graphics.Color.Transparent)
                    .padding(horizontal=LajurSpacing.inset,vertical=10.dp),
                    horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item),verticalAlignment=Alignment.CenterVertically) {
                    option.account?.let { AccountMark(it, captioned = true) }
                    option.category?.let { Entity(it) }
                    if (panel==Panel.Payment) LajurIcon(when(option.draft.payment) {
                        "cash" -> LajurGlyph.Wallet
                        "qris" -> LajurGlyph.Scan
                        else -> LajurGlyph.Transfer
                    },if(chosen) s.blue else s.muted)
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                        Label(option.title,14,chosen)
                        option.account?.let { Label(it.withProvider(s.money(ledger.balances.getValue(it))),12,color=s.muted) }
                    }
                    SelectionGlyph(chosen, Modifier.size(28.dp))
                }
            }
        }
    }
}

@Composable
internal fun DisclosureArrow(expanded:Boolean) {
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == LayoutDirection.Rtl
    val progress = animateFloatAsState(if(expanded) 1f else 0f,
        if(LocalReducedMotion.current) androidx.compose.animation.core.snap() else Motion.choiceSpec(),
        label="Disclosure")
    Box(Modifier.graphicsLayer {
        val t=progress.value
        rotationZ=if(rtl) -90f*t else 90f*t
        scaleY=1f-.21f*Motion.indicatorStretch(t)
    }) { ChoiceChevron() }
}
