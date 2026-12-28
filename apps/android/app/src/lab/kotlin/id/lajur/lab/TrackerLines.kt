package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.UUID

@kotlinx.serialization.Serializable
internal data class TrackerLine(val id:String,val name:String,val limit:Long?,val categoryIds:Set<String>)

internal fun validTrackerLines(lines:List<TrackerLine>,categories:List<Category>):Boolean {
    if(lines.isEmpty())return true
    val eligible=categories.filterNot{it.protected}.mapTo(hashSetOf()){it.id}
    val names=hashSetOf<String>()
    val ids=hashSetOf<String>()
    val assigned=hashSetOf<String>()
    return lines.all{line->
        line.id.isNotBlank() && ids.add(line.id) && line.name.trim()==line.name && line.name.length in 1..100 &&
        line.name.none{it.isISOControl()} && names.add(line.name.lowercase()) &&
        (line.limit==null || line.limit in 1..999_999_999_999L) &&
        line.categoryIds.isNotEmpty() && line.categoryIds.all{it in eligible && assigned.add(it)}
    }
}

// Closest selected ancestor owns a split exactly once. The line editor only
// allocates already linked transactions, never silently changes rule matches.
internal fun Ledger.lineTotals(t:Tracker):Map<String?,Long>{
    val owners=t.lines.flatMap{line->line.categoryIds.map{it to line.id}}.toMap()
    val result=mutableMapOf<String?,Long>()
    for((category,value) in trackerStats(t).categories){
        val owner=lineOwner(category.id,owners)
        result[owner]=Math.addExact(result[owner]?:0L,value)
    }
    return result
}

// Keep only the signed contribution allocated to this line. The receipt,
// split breakdown and export retain the original posting separately.
internal fun Ledger.trackerContributions(ref:JournalSource.Line):Map<String,Long>{
    val t=catalog.trackers.singleOrNull{it.id==ref.tracker}?:return emptyMap()
    if(ref.line!=null && t.lines.none{it.id==ref.line})return emptyMap()
    val owners=t.lines.flatMap{line->line.categoryIds.map{it to line.id}}.toMap()
    val covered=categories.filter{lineOwner(it.id,owners)==ref.line}.mapTo(hashSetOf()){it.id}
    return buildMap{
        for(row in trackerRows(t)){
            if(row.isPlanned || !row.isCashFlow)continue
            val parts=refundIndex.net(row).categoryAllocations().filter{it.first.id in covered}
            val amount=parts.fold(0L){n,part->Math.addExact(n,part.second)}
            if(amount!=0L)put(row.id,amount)
        }
    }
}

@Composable internal fun TrackerLinesPanel(book:Ledger,t:Tracker,model:LabModel,busy:Boolean){
    val s=style
    key(t.id){
        InsightFold("tracker-lines",s("Pos per kategori","Category lines")+" · "+t.lines.size){
            val totals=remember(book,t){book.lineTotals(t)}
            val editable=t.status!=TrackerStatus.Archived && !busy
            var edit by remember(t.lines){mutableStateOf<TrackerLine?>(null)}
            var dropping by remember(t.lines){mutableStateOf<TrackerLine?>(null)}
            fun save(lines:List<TrackerLine>)=model.applyTracker(TrackerChange.Lines(t.id,lines),book)
            fun inspect(line:String?){
                model.update{
                    if(panel!=Panel.TrackerDetail || selectedEntityId!=t.id || ledger!==book || !sectionReady())this
                    else openJournal(JournalFilter(source=JournalSource.Line(t.id,line),cashOnly=true))
                }
            }
            for((index,line) in t.lines.withIndex()){
                val amount=totals[line.id]?:0L
                Card{
                    Label(line.name,16,true)
                    Label(s.money(amount),19,true,modifier=Modifier.testTag("tracker-total-"+index))
                    line.limit?.let{limit->
                        val target=t.kind==TrackerKind.IncomeTarget
                        val diff=if(target)amount.toBigInteger()-limit.toBigInteger() else limit.toBigInteger()-amount.toBigInteger()
                        Label((if(target)s("Di atas target ","Above target ")else s("Sisa ","Remaining "))+s.grossMoney(diff),14,true,
                            if(diff.signum()<0)s.red else s.green)
                    }
                    Label(book.categories.filter{it.id in line.categoryIds}.joinToString(" · "){it.name},13,color=s.muted)
                    if(edit==null && dropping==null && line.id in totals)
                        Action(s("Lihat transaksi pos","View line entries"),Modifier.fillMaxWidth().testTag("tracker-view-"+index)){inspect(line.id)}
                    if(editable && edit==null && dropping==null){
                        Action(s("Ubah pos","Edit line"),Modifier.fillMaxWidth().testTag("tracker-line-edit-"+index)){edit=line}
                        if(index>0)Action(s("Naik","Move up"),Modifier.fillMaxWidth().testTag("tracker-line-up-"+index)){
                            val next=t.lines.toMutableList()
                            next.add(index-1,next.removeAt(index))
                            save(next)
                        }
                        Action(s("Hapus pos","Remove line"),Modifier.fillMaxWidth().testTag("tracker-line-drop-"+index)){dropping=line}
                    }
                }
            }
            totals[null]?.let{CatalogRow(s("Belum dibagi","Unallocated"),amount=it,
                modifier=Modifier.testTag("tracker-unallocated"),open=if(edit==null && dropping==null)({inspect(null)})else null)}
            val removed=dropping
            if(removed!=null){
                Label(s("Hapus pos tanpa menghapus transaksi? ","Remove the line and keep its entries? ")+removed.name,15,true)
                Action(s("Batalkan","Cancel"),Modifier.fillMaxWidth()){dropping=null}
                Action(s("Hapus pos ini","Remove this line"),Modifier.fillMaxWidth().testTag("tracker-line-confirm"),enabled=editable){save(t.lines-removed)}
            }
            val item=edit
            if(item==null && removed==null && editable)Action(s("Tambah pos","Add line"),Modifier.fillMaxWidth().testTag("tracker-line-new")){
                edit=TrackerLine(UUID.randomUUID().toString(),"",null,emptySet())
            }
            if(item!=null)key(item){
                var name by remember{mutableStateOf(item.name)}
                var digits by remember{mutableStateOf(item.limit?.toString().orEmpty())}
                var selected by remember{mutableStateOf(item.categoryIds)}
                var query by remember{mutableStateOf("")}
                val other=t.lines.filterNot{it.id==item.id}.flatMap{it.categoryIds}.toSet()
                val revised=item.copy(name=name.trim(),limit=digits.toLongOrNull(),categoryIds=selected)
                val lines=if(item in t.lines)t.lines.map{if(it.id==item.id)revised else it} else t.lines+revised
                Card{
                    Field(name,s("Nama pos","Line name"),"tracker-line-name",caption=true){if(it.length<=100)name=it}
                    Field(digits,s("Nominal opsional","Optional amount"),"tracker-line-amount",true){digits=it}
                    Label(s("Pilih kategori. Subkategori masuk ke pos terdekat. Hanya transaksi terkait yang dihitung.",
                        "Select categories. The closest parent gets each subcategory. Only linked entries count."),13,color=s.muted)
                    SearchEntry(query,s("Cari kategori","Search categories"),"tracker-line-search"){query=it}
                    var shown by remember(query){mutableIntStateOf(10)}
                    val choices=book.categories.filter{!it.protected && it.id !in other && it.name.contains(query.trim(),true)}
                    for(c in choices.take(shown))CatalogRow(c.name,mode=RowMode.Check(c.id in selected),
                        modifier=Modifier.testTag("tracker-line-category-"+c.id),open={
                            selected=if(c.id in selected)selected-c.id else selected+c.id
                        })
                    if(shown<choices.size)Action(s("Lainnya","More"),Modifier.fillMaxWidth()){shown+=10}
                    Action(s("Simpan pos","Save line")+" · "+selected.size,Modifier.fillMaxWidth().testTag("tracker-line-save"),
                        true,editable && (digits.isEmpty() || revised.limit!=null) && validTrackerLines(lines,book.categories) && lines!=t.lines){save(lines)}
                    Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("tracker-line-cancel")){edit=null}
                }
            }
        }
    }
}
