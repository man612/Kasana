package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import kotlinx.serialization.Serializable

// Same calendar subtraction as records-filters/saved-views.ts, anchored
// to the synthetic book date, inclusive at both ends.
internal enum class JournalWindow(val months:Long) {
    Current(0), Quarter(3), HalfYear(6), Year(12);
    fun start(day:LocalDate):LocalDate =
        if(months==0L) day.withDayOfMonth(1) else day.minusMonths(months)
}

@Serializable
internal data class JournalView(val name:String, val criteria:JournalFilter) {
    init {
        require(name.isNotBlank() && name==name.trim() && name.length<=50 && name.none { it.isISOControl() })
        require(criteria.valid && criteria.source==null)
    }
    fun available(book:Ledger):Boolean = with(criteria) {
        (accountId==null || book.accounts.any { it.id==accountId }) &&
        (categoryId==null || book.categories.any { it.id==categoryId }) &&
        (payeeId==null || book.catalog.payees.any { it.id==payeeId }) &&
        (tagId==null || book.catalog.tags.any { it.id==tagId })
    }
}

internal fun Session.rememberView(title:String,criteria:JournalFilter):Session {
    val book=ledger ?: return this
    val name=title.trim()
    if(panel!=Panel.Filters || saving || !criteria.valid || criteria.source!=null ||
        name.length !in 1..50 || name.any { it.isISOControl() } ||
        journalViews.any { it.name.equals(name,true) }) return this
    val view=JournalView(name,criteria)
    return if(view.available(book)) copy(journalViews=journalViews+view) else this
}

@Composable
internal fun JournalViewList(session:Session,book:Ledger,model:LabModel,criteria:JournalFilter,
    load:(JournalFilter)->Unit) {
    val s=style
    var name by remember { mutableStateOf("") }
    var remove by remember { mutableStateOf<JournalView?>(null) }
    val duplicate=session.journalViews.any { it.name.equals(name.trim(),true) }
    Label(s("Filter tersimpan tidak menyertakan teks pencarian. Penyimpanan di perangkat mengikuti pengaturan lokal.",
        "Saved filters exclude search text. Device storage follows your local preference."),12,color=s.muted)
    if(criteria.source==null) {
        Field(name,s("Nama filter","Filter name"),"view-name") { value ->
            if(value.length<=50 && value.none { it.isISOControl() }) name=value
        }
        if(duplicate) Label(s("Nama sudah dipakai.","Name already in use."),12,color=s.red)
        Action(s("Simpan filter","Save filter"),Modifier.fillMaxWidth().testTag("view-save"),
            enabled=criteria.valid && name.isNotBlank() && !duplicate && JournalView(name.trim(),criteria).available(book)) {
            model.update { rememberView(name,criteria) }
            name=""
        }
    } else Label(s("Lepas sumber sebelum menyimpan filter.","Remove the source before saving a filter."),12,color=s.muted)
    session.journalViews.forEachIndexed { index,view ->
        val available=view.available(book)
        SheetRule()
        if(view==remove) {
            Label(s("Hapus filter ","Delete filter ")+view.name+"?",14,true)
            Row(horizontalArrangement=Arrangement.spacedBy(6.dp)) {
                Action(s("Batal","Cancel"),Modifier.weight(1f)) { remove=null }
                IntentAction(s("Hapus","Delete"),Modifier.weight(1f).testTag("view-confirm"),ActionIntent.Destructive,true) {
                    model.update { if(panel==Panel.Filters) copy(journalViews=journalViews-view) else this }
                    remove=null
                }
            }
        } else Row(verticalAlignment=Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) {
                CatalogRow(view.name,if(available) s("Gunakan","Use filter") else s("Data terkait sudah dihapus","Missing reference"),
                    modifier=Modifier.testTag("view-load-"+index),open=if(available) ({ load(view.criteria) }) else null)
            }
            Action(s("Hapus","Remove"),Modifier.testTag("view-remove-"+index)) { remove=view }
        }
    }
}
