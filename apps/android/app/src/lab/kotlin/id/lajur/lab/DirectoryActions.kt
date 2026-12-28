package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

// Pin the order of siblings only. Parent links, historical allocations,
// posting references and the ledger's default category stay untouched.
internal fun Ledger.moveSibling(id:String,delta:Int):Ledger{
    require(delta==1 || delta== -1)
    val category=categories.single{it.id==id}
    val peers=orderedCategories().filter{it.parentId==category.parentId}.map{it.id}.toMutableList()
    val index=peers.indexOf(id)
    require(index>=0 && index+delta in peers.indices)
    java.util.Collections.swap(peers,index,index+delta)
    return copy(catalog=catalog.copy(categoryOrder=(catalog.categoryOrder-peers.toSet())+peers))
}

internal fun Session.reorderCategory(book:Ledger,id:String,delta:Int):Session{
    if(!sectionReady() || ledger!==book || panel!=Panel.Categories)return this
    return runCatching{
        val next=book.moveSibling(id,delta)
        copy(ledger=next,undoLedger=undoLedger?.copy(catalog=undoLedger.catalog.copy(
            categoryOrder=next.catalog.categoryOrder.filter{key->undoLedger.categories.any{it.id==key}})))
    }.getOrDefault(this)
}

internal fun Session.setPayeeModes(book:Ledger,ids:Set<String>,mode:PayeeCategoryMode):Session{
    if(!sectionReady() || ledger!==book || panel!=Panel.PayeeDirectory || ids.size !in 1..100 ||
        ids.any{book.catalog.payee(it)==null})return this
    fun Ledger.change()=copy(catalog=catalog.copy(payees=catalog.payees.map{if(it.id in ids)it.copy(categoryMode=mode)else it}))
    return copy(ledger=book.change(),undoLedger=undoLedger?.change())
}
internal fun Session.reminderSequence(book:Ledger,query:String):List<Pair<TxTag,TagEvaluation>>{
    val index=book.catalog.tags.associateBy{it.id}
    val tagged=book.entries.flatMap{row->row.tagIds.map{it to row}}.groupBy({it.first},{it.second})
    return tagAlerts.mapNotNull{rule->
        val tag=index[rule.tag]?:return@mapNotNull null
        if(!rule.enabled || !tag.name.contains(query.trim(),true))return@mapNotNull null
        tag to book.evaluateTag(rule,tagged[tag.id].orEmpty())
    }.sortedWith(compareBy<Pair<TxTag,TagEvaluation>>{it.second.next}.thenByDescending{it.second.triggered}.thenBy{it.first.name})
}

@Composable internal fun PayeeModes(book:Ledger,model:LabModel,query:String){
    val s=style
    InsightFold("payee-batch",s("Atur kategori beberapa penerima","Set category modes for selected payees")){
        var selection by rememberReading("DirectoryActions.selection",book,query){mutableStateOf(emptySet<String>())}
        var mode by rememberReading("DirectoryActions.mode"){mutableStateOf(PayeeCategoryMode.Hint)}
        var review by remember(book,query){mutableStateOf(false)}
        val rows=remember(book,query){book.catalog.payees.filter{it.name.contains(query,true)||it.aliases.any{a->a.contains(query,true)}}}
        if(review){
            Label(s.payeeMode(mode),16,true)
            Label(s("Hanya untuk impor berikutnya. Transaksi sebelumnya tetap.","Future imports only. Existing records stay unchanged."),13)
            for(p in rows.filter{it.id in selection})Label(p.name,14)
            Action(s("Terapkan","Apply"),Modifier.fillMaxWidth().testTag("payee-batch-apply"),true){
                val ids=selection
                model.update{setPayeeModes(book,ids,mode)}
                review=false
                selection=emptySet()
            }
            Action(s("Kembali","Back"),Modifier.fillMaxWidth()){review=false}
        }else{
            for(option in PayeeCategoryMode.entries)CatalogRow(s.payeeMode(option),modifier=Modifier.testTag("payee-batch-mode-"+option.name),mode=RowMode.Radio(option==mode),open={mode=option})
            var limit by remember(query){mutableIntStateOf(12)}
            for(p in rows.take(limit))CatalogRow(p.name,s.payeeMode(p.categoryMode),mode=RowMode.Check(p.id in selection),
                modifier=Modifier.testTag("batch-payee-"+p.id),open={
                    if(p.id in selection)selection=selection-p.id else if(selection.size<100)selection=selection+p.id
                })
            if(limit<rows.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){limit+=12}
            Action(s("Tinjau","Review")+" · "+selection.size+" / 100",Modifier.fillMaxWidth().testTag("payee-batch-review"),
                enabled=selection.isNotEmpty()){review=true}
        }
    }
}
@Composable internal fun TagCalendar(book:Ledger,model:LabModel,query:String){
    val s=style
    val session by model.state.collectAsState()
    if(session.tagAlerts.isEmpty())return
    InsightFold("tag-calendar",s("Jadwal pengingat","Reminder calendar")){
        val rows=remember(book,session.tagAlerts,query){session.reminderSequence(book,query)}
        if(rows.isEmpty())Label(s("Tidak ada aturan aktif yang cocok.","No matching active rules."),13)
        for((i,pair) in rows.withIndex()){
            val (tag,hit)=pair
            CatalogRow(tag.name,hit.next.toString()+if(hit.triggered)s(" · perlu ditinjau"," · needs review")else "",
                modifier=Modifier.testTag("reminder-"+i),
                open={model.update{if(ledger!==book || panel!=Panel.TagDirectory)this else copy(panel=Panel.TagDetail,selectedEntityId=tag.id)}})
        }
    }
}
