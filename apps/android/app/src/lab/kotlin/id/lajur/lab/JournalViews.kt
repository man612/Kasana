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
    managing:Int?,manage:(Int)->Unit,load:(JournalFilter)->Unit) {
    val s=style
    var name by remember { mutableStateOf("") }
    if(managing!=null) {
        ViewOptions(managing,session.journalViews[managing],criteria,session,book,model)
        return
    }
    val duplicate=session.journalViews.any { it.name.equals(name.trim(),true) }
    Label(s("Yang disimpan hanya filter. Kata pencarian tidak ikut disimpan.",
        "Only filters are saved. Search words are excluded."),13,color=s.muted)
    if(model.storage.state.value==DiskStatus.Off) Label(s("Tersedia selama sesi ini.","Available during this session."),13,true,s.muted)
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
        Row(verticalAlignment=Alignment.CenterVertically) {
            CatalogRow(view.name,if(available) s("Gunakan filter","Use filter") else s("Data terkait sudah dihapus","Missing reference"),
                modifier=Modifier.weight(1f).testTag("view-load-"+index),open=if(available) ({ load(view.criteria) }) else null)
            LajurIconAction(s("Kelola","Manage"),LajurGlyph.Gear,Modifier.testTag("view-options-"+index)){manage(index)}
        }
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
        var removing by remember{mutableStateOf(false)}
        var review by remember(criteria){mutableStateOf(false)}
        androidx.activity.compose.BackHandler(removing || review){removing=false; review=false}
        if(removing) {
            Label(s("Hapus filter ","Delete filter ")+view.name+"?",16,true)
            Label(s("Transaksi dan hasil jurnal tetap sama.","Entries and journal results stay the same."),14,color=s.muted)
            IntentAction(s("Hapus filter","Delete filter"),Modifier.fillMaxWidth().testTag("view-confirm"),ActionIntent.Destructive,true) {
                model.update { if(panel==Panel.Filters && journalViews.getOrNull(index)==view) copy(journalViews=journalViews-view) else this }
            }
            BareAction(s("Batal","Cancel"),Modifier.fillMaxWidth()){removing=false}
            return@key
        }
        if(!review){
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
                Action(s("Ganti dengan filter saat ini","Replace with current filters"),Modifier.fillMaxWidth().testTag("view-replace-"+index)){review=true}
            }
            Hairline()
            IntentAction(s("Hapus filter","Delete filter"),Modifier.fillMaxWidth().testTag("view-remove-"+index),ActionIntent.Destructive,true){removing=true}
        } else {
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
