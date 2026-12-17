package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.semantics.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SplitPanel(draft: Draft, ledger: Ledger, model: LabModel) {
    val s = style
    val reduced = LocalReducedMotion.current
    val total = draft.amount
    val assigned = draft.splits.sumOf { it.amount ?: 0L }
    val remaining = total?.minus(assigned)
    var categoryPicker by remember { mutableStateOf<String?>(null) }
    fun edit(change: (List<SplitDraft>) -> List<SplitDraft>) = model.update {
        val active = this.draft
        if (panel != Panel.Split || active?.key != draft.key) this
        else copy(draft = active.copy(splits = change(active.splits)))
    }
    fun editRow(key: String, change: (SplitDraft) -> SplitDraft) = edit { rows ->
        rows.map { if (it.key == key) change(it) else it }
    }
    val picking = draft.splits.firstOrNull { it.key==categoryPicker }
    val focus=androidx.compose.ui.platform.LocalFocusManager.current
    if (picking!=null) {
        androidx.activity.compose.BackHandler { categoryPicker=null }
        var search by remember(picking.key) { mutableStateOf("") }
        val matches=remember(ledger,search) {
            ledger.orderedCategories().filter { !it.protected && ledger.categoryPath(it.id).contains(search.trim(),true) }
        }
        FormWithPinnedAction(body={
            SearchEntry(search,s("Cari kategori","Find category"),"split-search") { search=it }
            if(matches.isEmpty()) Label(s("Kategori tidak ditemukan","No matching category"),13,color=s.muted)
            CatalogGroup {
                matches.forEachIndexed { i,category ->
                    val used=draft.splits.any { it.key!=picking.key && it.category==category }
                    val active=picking.category==category
                    if(i>0) Box(Modifier.padding(start=64.dp)) { Hairline() }
                    Row(Modifier.fillMaxWidth().heightIn(min=60.dp).motionSelect(active,!used) {
                        editRow(picking.key) { it.copy(category=category) }
                        focus.clearFocus()
                        categoryPicker=null
                    }.padding(horizontal=12.dp,vertical=6.dp),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                        Entity(category)
                        Column(Modifier.weight(1f)) {
                            Label(category.name,14,true,if (used) s.muted else s.text)
                            if (used) Label(s("Sudah dipakai","Already used"),12,color=s.muted)
                        }
                        SelectionGlyph(active,Modifier.size(24.dp))
                    }
                }
            }
        },footer={
            Action(s("Kembali","Back"),Modifier.fillMaxWidth().testTag("split-category-back")) {
                focus.clearFocus()
                categoryPicker=null
            }
        })
        return
    }
    val valid=draft.validSplits(ledger.categories)
    val over=remaining!=null && remaining<0
    val progress=androidx.compose.animation.core.animateFloatAsState(
        (assigned.toDouble()/(total?:1L).coerceAtLeast(1L)).toFloat().coerceIn(0f,1f),
        if(reduced) androidx.compose.animation.core.snap() else androidx.compose.animation.core.spring(.89f,435f),
        label="Allocated fraction")
    FormWithPinnedAction(body={
        RevealItem(0) { Card {
            Label(s("Total transaksi","Transaction total"),12,color=s.muted)
            if(total!=null) FittedRollingMoney(total,26)
            else Label(s("Isi nominal transaksi dulu","Enter a transaction amount first"),14,true)
            Spacer(Modifier.height(3.dp))
            val primary=pigment(draft.category.color)
            val shares=draft.splits.map { (it.amount?:0L) to (it.category?.let { c->pigment(c.color) } ?: s.blue) }
            Canvas(Modifier.fillMaxWidth().height(9.dp).testTag("split-bar")) {
                val round=androidx.compose.ui.geometry.CornerRadius(size.height/2f)
                drawRoundRect(if(over)s.red else primary,cornerRadius=round)
                if(!over && assigned>0L) {
                    var x=0f
                    for((amount,tone) in shares) {
                        val w=(size.width*progress.value*amount.toDouble()/assigned).toFloat()
                        if(w>0f) drawRoundRect(tone,androidx.compose.ui.geometry.Offset(x,0f),
                            androidx.compose.ui.geometry.Size(w,size.height),round)
                        x+=w
                    }
                }
            }
            if(remaining!=null) Row(Modifier.fillMaxWidth().padding(top=7.dp),
                verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(9.dp).background(if(over)s.red else primary,androidx.compose.foundation.shape.CircleShape))
                ValuePair(s.money(kotlin.math.abs(remaining)),Modifier.weight(1f).testTag("split-remainder"),
                    if(over)s.red else s.text) {
                    Label(if(over)s("Kelebihan","Over total") else draft.category.name,13,true)
                }
            }
        } }
        draft.splits.forEachIndexed { index,row ->
            key(row.key) {
                RevealItem(index+1) { Card {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                        horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                        Row(Modifier.weight(1f).heightIn(min=52.dp).testTag("split-category-$index")
                            .motionClick { focus.clearFocus(); categoryPicker=row.key },
                            verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
                            row.category?.let { Entity(it) } ?: Box(Modifier.size(40.dp).background(s.field,RoundedCornerShape(13.dp)),
                                contentAlignment=Alignment.Center) { LajurIcon(LajurGlyph.Tiles,s.muted) }
                            Label(row.category?.name ?: s("Pilih kategori","Choose category"),14,true,modifier=Modifier.weight(1f))
                            ChoiceChevron()
                        }
                        Box(Modifier.size(48.dp).testTag("remove-split-$index").semantics {
                            contentDescription=s("Hapus pembagian ","Remove split ")+(index+1)
                        }.motionClick { edit { list->list.filterNot { it.key==row.key } } },contentAlignment=Alignment.Center) {
                            LajurIcon(LajurGlyph.Trash,s.muted,Modifier.size(19.dp))
                        }
                    }
                    Field(row.digits,s("Nominal","Amount"),"split-amount-$index",numeric=true) {
                        editRow(row.key) { old -> old.copy(digits=it) }
                    }
                    if(remaining!=null && remaining>0 && row.digits.isEmpty()) {
                        Action(s("Isi sisa ","Use remaining ")+s.money(remaining),Modifier.fillMaxWidth().testTag("split-fill-$index")) {
                            editRow(row.key) { it.copy(digits=remaining.toString()) }
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Field(row.note,s("Catatan opsional","Optional note"),"split-note-$index") {
                        editRow(row.key) { old -> old.copy(note=it.take(100)) }
                    }
                } }
            }
        }
        Action(s("+  Tambah kategori","+  Add category"),Modifier.fillMaxWidth().testTag("add-split"),
            enabled=draft.splits.size<10) { edit { it+SplitDraft() } }
        if(over) Label(s("Kurangi nominal agar sesuai total.","Reduce the allocations to fit the total."),13,color=s.red)
        else if(draft.splits.any { it.digits.isNotBlank() && it.amount==null }) {
            Label(s("Nominal harus lebih dari nol dan maksimal 12 digit.","Enter a positive amount up to 12 digits."),13,color=s.red)
        } else if (!valid) Label(s("Pilih kategori dan isi nominalnya.","Choose a category and amount."),13,color=s.muted)
    },footer={
        Action(s("Selesai","Done"),Modifier.fillMaxWidth().testTag("split-done"),primary=true,enabled=valid) {
            model.update {
                if(panel==Panel.Split && this.draft==draft && this.ledger===ledger && draft.validSplits(ledger.categories))
                    copy(panel=Panel.Editor,pickerBaseline=null,saveFailed=false) else this
            }
        }
    })
}
