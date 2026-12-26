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
    var managing by remember(session.journalViews){mutableStateOf<Int?>(null)}
    androidx.activity.compose.BackHandler(remove!=null || managing!=null) {
        remove=null
        managing=null
    }
    val index=managing
    if(index!=null) {
        Action(s("Kembali ke daftar filter","Back to saved filters"),Modifier.fillMaxWidth().testTag("view-back")){managing=null}
        ViewOptions(index,session.journalViews[index],criteria,session,book,model)
        return
    }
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
        if(view!=remove) CatalogRow(s("Kelola ","Manage ")+view.name,
            glyph=LajurGlyph.Gear,modifier=Modifier.testTag("view-options-"+index),open={remove=null;managing=index})
    }
}

internal fun Session.reviseView(expected:Ledger,index:Int,previous:JournalView,title:String,
    replacement:JournalFilter?=null,first:Boolean=false):Session{
    if(ledger!==expected || panel!=Panel.Filters || !sectionReady() || journalViews.getOrNull(index)!=previous)return this
    val name=title.trim()
    val filter=replacement?:previous.criteria
    if(name.length !in 1..50 || name.any{it.isISOControl()} || !filter.valid || filter.source!=null ||
        journalViews.withIndex().any{it.index!=index && it.value.name.equals(name,true)})return this
    val next=JournalView(name,filter)
    if(replacement!=null && !next.available(expected))return this
    val revised=journalViews.toMutableList()
    revised.removeAt(index)
    revised.add(if(first)0 else index,next)
    return copy(journalViews=revised)
}

@Composable private fun ViewOptions(index:Int,view:JournalView,criteria:JournalFilter,
    session:Session,book:Ledger,model:LabModel){
    val s=style
    key(index,view){
        Card{
            Label(view.name,16,true)
            var title by remember{mutableStateOf(view.name)}
            val unique=session.journalViews.withIndex().none{it.index!=index && it.value.name.equals(title.trim(),true)}
            Field(title,s("Nama baru","New name"),"view-title-"+index){
                if(it.length<=50 && it.none{c->c.isISOControl()})title=it
            }
            if(!unique)Label(s("Nama sudah dipakai.","Name already in use."),13,color=s.red)
            Action(s("Ganti nama","Rename"),Modifier.fillMaxWidth().testTag("view-rename-"+index),
                enabled=unique && title.isNotBlank() && title.trim()!=view.name){
                model.update{reviseView(book,index,view,title)}
            }
            if(index>0)Action(s("Pindah ke urutan pertama","Move to top"),Modifier.fillMaxWidth().testTag("view-first-"+index)){
                model.update{reviseView(book,index,view,view.name,first=true)}
            }
            if(criteria!=view.criteria && criteria.source==null && criteria.valid && JournalView(view.name,criteria).available(book)){
                var review by remember(criteria){mutableStateOf(false)}
                androidx.activity.compose.BackHandler(review){review=false}
                if(!review)Action(s("Gunakan pengaturan saat ini","Replace with current filters"),Modifier.fillMaxWidth().testTag("view-replace-"+index)){review=true}
                else{
                    val month=book.months[session.offset].month
                    val before=remember(book,month,view){book.journalResult(JournalQuery("",view.criteria,month)).count}
                    val after=remember(book,month,criteria){book.journalResult(JournalQuery("",criteria,month)).count}
                    Label(s("Ganti kriteria ","Replace criteria for ")+view.name+"?",15,true)
                    Label(s("Hasil tanpa teks pencarian","Matches without search text")+" · "+before+" → "+after,13,color=s.muted)
                    if(!criteria.active)Label(s("Semua catatan akan ditampilkan.","All entries will be shown."),13,color=s.red)
                    Action(s("Batalkan","Cancel"),Modifier.fillMaxWidth()){review=false}
                    Action(s("Simpan perubahan","Save changes"),Modifier.fillMaxWidth().testTag("view-replace-confirm-"+index),true){
                        model.update{reviseView(book,index,view,view.name,criteria)}
                    }
                }
            }
        }
    }
}
