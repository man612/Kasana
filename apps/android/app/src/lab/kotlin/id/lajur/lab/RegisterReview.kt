package id.lajur.lab

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import java.util.Locale

// One item per economic event. Keep both original row numbers, even if
// the receiving account appears before the sending account in the file.
internal enum class RegisterKind { Opening, Income, Expense, Transfer }
internal class RegisterEvent(val row:RegisterRow,val credit:RegisterRow?) {
    val kind=when {
        credit!=null -> RegisterKind.Transfer
        row.opening -> RegisterKind.Opening
        row.signed>0 -> RegisterKind.Income
        else -> RegisterKind.Expense
    }
    val first=minOf(row.index,credit?.index?:row.index)
    private val terms=buildString {
        for(r in listOfNotNull(row,credit)){
            appendLine("#"+r.index)
            appendLine(r.account)
            appendLine(r.stamp.toLocalDate())
            appendLine(r.payee)
            appendLine(r.category)
            appendLine(r.note)
            appendLine(r.labels)
            appendLine(r.signed)
        }
    }.lowercase(Locale.ROOT)
    fun contains(term:String)=if(term.startsWith("#")) {
        val n=term.drop(1).toIntOrNull()
        n!=null && (row.index==n || credit?.index==n)
    }else term in terms
}

internal class RegisterBreakdown(preview:RegisterPreview) {
    init { require(preview.ready) }
    private val byIndex=preview.rows.associateBy{it.index}
    val events=preview.rows.filterNot{it.transfer && it.signed>0}.map { row->
        val credit=if(row.transfer)byIndex.getValue(preview.pairs.getValue(row.index)) else null
        RegisterEvent(row,credit)
    }.sortedBy{it.first}
    val opening=events.filter{it.kind==RegisterKind.Opening}.sumOf{it.row.signed}
    val incoming=events.filter{it.kind==RegisterKind.Income}.sumOf{it.row.signed}
    val outgoing=events.filter{it.kind==RegisterKind.Expense}.sumOf{it.row.signed}
    val moved=events.filter{it.kind==RegisterKind.Transfer}.sumOf{-it.row.signed}
    init {
        check(opening+incoming+outgoing==preview.total)
        check(events.size+preview.transferCount==preview.rows.size)
    }
    fun matching(query:String,filter:RegisterKind?):List<RegisterEvent> {
        val q=query.trim().lowercase(Locale.ROOT)
        return events.filter{(filter==null || it.kind==filter) && (q.isEmpty() || it.contains(q))}
    }
}

private fun Style.kindLabel(kind:RegisterKind)=when(kind){
    RegisterKind.Opening->invoke("Saldo awal","Opening")
    RegisterKind.Expense->invoke("Keluar","Outflow")
    RegisterKind.Income->invoke("Masuk","Inflow")
    RegisterKind.Transfer->"Transfer"
}

@Composable internal fun RegisterMovementSummary(p:RegisterPreview,open:()->Unit) {
    val s=style
    val info=p.breakdown
    Card {
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Label(s("Arus uang","Cash flow"),15,true,modifier=Modifier.weight(1f).semantics{heading()})
            Label(info.events.size.toString()+s(" rincian"," items"),12,color=s.muted)
        }
        if(info.events.any{it.kind==RegisterKind.Opening})
            ValuePair(s.money(info.opening)){Label(s("Saldo awal","Opening"),13,color=s.muted)}
        ValuePair(s.money(info.incoming,true),ink=s.green){Label(s("Pemasukan","Income"),13,color=s.muted)}
        ValuePair(s.money(info.outgoing),ink=if(info.outgoing==0L)s.text else s.red){
            Label(s("Pengeluaran","Expenses"),13,color=s.muted)
        }
        if(p.transferCount>0){
            ValuePair(s.money(info.moved)){Label(s("Antarrekening","Internal transfers"),13,color=s.muted)}
            Label(s("Transfer tidak menambah pemasukan atau pengeluaran.",
                "Internal transfers are excluded from income and expenses."),12,color=s.muted)
        }
        SheetRule()
        Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget).testTag("register-details")
            .motionClick(role=Role.Button,onClick=open),verticalAlignment=Alignment.CenterVertically){
            Label(s("Periksa transaksi","Inspect entries"),14,true,s.blue,Modifier.weight(1f))
            Label("›",22,color=s.blue,modifier=Modifier.clearAndSetSemantics{})
        }
    }
}

@Composable private fun RegisterItem(event:RegisterEvent) {
    val r=event.row
    val other=event.credit
    val s=style
    val title=when(event.kind){
        RegisterKind.Transfer->r.account+" → "+requireNotNull(other).account
        RegisterKind.Opening->s.kindLabel(event.kind)
        else->r.payee.ifBlank{r.category}.ifBlank{s.kindLabel(event.kind)}
    }
    val amount=if(other!=null)s.money(-r.signed) else s.money(r.signed,true)
    val tone=when(event.kind){
        RegisterKind.Income->s.green
        RegisterKind.Expense->s.red
        else->s.text
    }
    var expanded by remember(event){mutableStateOf(false)}
    val day=r.stamp.toLocalDate()
    val ref="#"+r.index+(if(other!=null)" + #"+other.index else "")
    val notes=listOfNotNull(r,other).flatMap{listOf(it.category,it.note,it.labels)}
        .filter{it.isNotBlank() && it!=title}.distinct()
    val expandable=notes.isNotEmpty() || title.length>32
    Column(Modifier.fillMaxWidth().testTag("register-row-"+r.index)
        .semantics(mergeDescendants=true){
            if(expandable)stateDescription=if(expanded)s("Terbuka","Expanded") else s("Tertutup","Collapsed")
        }.then(if(expandable)Modifier.semantics { onClick(s("Rincian","Details"),null) }.motionClick(role=Role.Button){expanded=!expanded} else Modifier)
        .padding(vertical=LajurSpacing.control),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
        Label(s.day(day)+" "+day.year+"   ·   "+ref,12,color=s.muted)
        ValuePair(amount,ink=tone,size=15){Label(title,15,true,lines=if(expanded)Int.MAX_VALUE else 2)}
        Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
            Label(if(other!=null)s("Transfer internal","Internal transfer") else r.account,13,color=s.muted,
                modifier=Modifier.weight(1f))
            if(expandable)Label(if(expanded)"−" else "+",16,color=s.muted,modifier=Modifier.clearAndSetSemantics{})
        }
        if(expanded)for(note in notes)Label(note,13)
    }
}

@Composable internal fun RegisterItems(p:RegisterPreview,back:()->Unit) {
    val s=style
    val info=p.breakdown
    var query by remember(p){mutableStateOf("")}
    var filter by remember(p){mutableStateOf<RegisterKind?>(null)}
    val rows=remember(p,query,filter){info.matching(query,filter)}
    val choices=remember(p){listOf<RegisterKind?>(null)+info.events.map{it.kind}.distinct()}
    fun title(kind:RegisterKind?)=kind?.let{s.kindLabel(it)}?:s("Semua","All")
    val scale=LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth()){
        val compact=maxWidth.value < (choices.size*81+6)*scale || choices.size>4
        var picking by remember(p,compact){mutableStateOf(false)}
        @Composable fun Count(){
            Label(rows.size.toString()+s(" dari "," of ")+info.events.size,12,true,s.muted,
                Modifier.testTag("register-count").semantics{liveRegion=LiveRegionMode.Polite})
        }
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
            SearchEntry(query,s("Cari transaksi atau #baris","Search or #row"),"register-search"){query=it;picking=false}
            if(compact){
                // Keep the live result count outside the button's merged
                // semantics so a filter change announces a separate count.
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                    Row(Modifier.weight(1f).heightIn(min=LajurSpacing.touchTarget).testTag("register-picker")
                        .motionClick(role=Role.Button){picking=!picking}
                        .semantics{stateDescription=if(picking)s("Terbuka","Expanded") else s("Tertutup","Collapsed")},
                        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
                        Label(s("Jenis · ","Type · ")+title(filter),14,true,s.blue,Modifier.weight(1f,fill=false))
                        Label(if(picking)"−" else "+",18,color=s.blue,modifier=Modifier.clearAndSetSemantics{})
                    }
                    Count()
                }
            }else{
                val choice = remember { ChoiceMotion() }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).selectableGroup()
                    .then(choice.track(s.text,20.dp,s.field)),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
                    choices.forEach { kind ->
                        RegisterFilter(choice,title(kind),kind?.name?:"All",kind==filter){filter=kind}
                    }
                }
                Count()
            }
            if(picking){
                LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false).selectableGroup().testTag("register-options")){
                    items(choices){kind->
                        Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget).testTag("register-kind-"+(kind?.name?:"All"))
                            .motionSelect(kind==filter,role=Role.RadioButton){filter=kind;picking=false},
                            verticalAlignment=Alignment.CenterVertically){
                            Label(title(kind),14,kind==filter,modifier=Modifier.weight(1f))
                            SelectionGlyph(kind==filter,Modifier.size(26.dp))
                        }
                    }
                }
            }else key(p,query,filter){
                LazyColumn(Modifier.fillMaxWidth().weight(1f,fill=false).testTag("register-list")){
                    if(rows.isEmpty())item {
                        Label(s("Tidak ada yang cocok. Ubah pencarian atau filter.","No matches. Change the search or filter."),
                            14,modifier=Modifier.padding(vertical=LajurSpacing.inset).testTag("register-no-match"))
                    }
                    items(rows,key={it.row.index}){event->
                        RegisterItem(event)
                        if(event!==rows.last())SheetRule()
                    }
                }
            }
            Action(s("Kembali ke ringkasan","Back to summary"),Modifier.fillMaxWidth().testTag("register-summary"),true){back()}
        }
    }
}

@Composable private fun RegisterFilter(choice:ChoiceMotion,label:String,tag:String,chosen:Boolean,apply:()->Unit){
    val s=style
    Box(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("register-kind-"+tag)
        .motionSelect(chosen,role=Role.RadioButton,onClick=apply),contentAlignment=Alignment.Center){
        Label(label,13,chosen,if(choice.covered(tag,chosen))s.actionText else s.text,
            choice.field(tag,chosen)
                .padding(horizontal=14.dp,vertical=8.dp))
    }
}
