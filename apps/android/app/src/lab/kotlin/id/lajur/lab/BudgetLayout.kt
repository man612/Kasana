package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.UUID

// Work on a separate plan, then validate and publish all changes together.
// A move can only reuse assignment that has not already been spent.
internal fun BudgetLine.movable(net:Long)=
    (assigned.toBigInteger()+net.toBigInteger()).coerceIn(java.math.BigInteger.ZERO,assigned.toBigInteger()).toLong()

internal fun BudgetPlan.reallocate(source:String,target:String,amount:Long,net:Long):BudgetPlan {
    require(source!=target && amount>0)
    val from=lines.single{it.id==source}
    val to=lines.single{it.id==target}
    require(amount<=from.movable(net) && to.assigned<=999_999_999_999L-amount)
    return copy(lines=lines.map{when(it.id){
        source->it.copy(assigned=it.assigned-amount)
        target->it.copy(assigned=it.assigned+amount)
        else->it
    }})
}

internal fun BudgetPlan.placeLine(id:String,group:String?,step:Int=0):BudgetPlan{
    require(group==null || groups.any{it.id==group})
    require(step in -1..1)
    val item=lines.single{it.id==id}
    val remaining=lines.toMutableList()
    remaining.remove(item)
    val siblings=lines.filter{it.groupId==group}
    val index=if(step==0)remaining.size else {
        require(group==item.groupId)
        val next=siblings[siblings.indexOf(item)+step]
        remaining.indexOf(next)+if(step>0)1 else 0
    }
    remaining.add(index,item.copy(groupId=group))
    return copy(lines=remaining)
}

internal fun BudgetPlan.withGroups(next:List<BudgetGroup>):BudgetPlan{
    require(next.all{it.id.isNotBlank() && it.name==it.name.trim() && it.name.length in 1..80 &&
        it.name.none{c->c.isISOControl()}})
    require(next.distinctBy{it.id}.size==next.size && next.distinctBy{it.name.lowercase()}.size==next.size)
    val ids=next.map{it.id}.toSet()
    return copy(groups=next.mapIndexed{i,g->g.copy(order=i)},
        lines=lines.map{if(it.groupId in ids)it else it.copy(groupId=null)})
}

internal fun Ledger.validateLayout(before:BudgetPlan,after:BudgetPlan):BudgetPlan {
    require(before===catalog.budget && before!=after && before.start<=asOf && asOf<before.end)
    require(after.copy(lines=before.lines,groups=before.groups)==before)
    if(before.groups!=after.groups)require(after.withGroups(after.groups)==after)
    val original=before.lines.associateBy{it.id}
    require(original.size==after.lines.size && after.lines.distinctBy{it.id}.size==original.size)
    val amounts=budgetWindow(before,before.start,asOf.plusDays(1)).activity
    var delta=java.math.BigInteger.ZERO
    for(line in after.lines){
        val old=original.getValue(line.id)
        require(line==old.copy(groupId=line.groupId,assigned=line.assigned))
        require(line.groupId==null || after.groups.any{it.id==line.groupId})
        require(line.assigned in 0..999_999_999_999L)
        val moved=old.assigned-line.assigned
        require(moved<=old.movable(amounts.getValue(old.id)))
        Math.addExact(line.assigned,amounts.getValue(line.id))
        delta+=moved.toBigInteger()
    }
    require(delta.signum()==0)
    return after
}

@Composable internal fun LayoutEditor(book:Ledger,base:BudgetPlan,net:Map<String,Long>,model:LabModel,busy:Boolean){
    val s=style
    if(book.asOf<base.start || book.asOf>=base.end)return
    var expanded by remember(book){mutableStateOf(false)}
    var plan by remember(book){mutableStateOf(base)}
    var selected by remember(book){mutableStateOf<String?>(null)}
    var group by remember(book){mutableStateOf<String?>(null)}
    var name by remember(book){mutableStateOf("")}
    var review by remember(book){mutableStateOf(false)}
    fun cancel(){expanded=false;plan=base;selected=null;group=null;name="";review=false}
    BackHandler(expanded){if(!busy){if(review)review=false else cancel()}}
    if(!expanded){
        Action(s("Atur grup dan pindah alokasi","Organize and move funds"),Modifier.fillMaxWidth().testTag("layout-open"),enabled=!busy){expanded=true}
        return
    }
    Card(Modifier.testTag("layout-editor")){
        Label(s("Susun anggaran","Organize budget"),18,true)
        Label(s("Perubahan berlaku setelah disimpan. Saldo rekening tetap.",
            "Changes take effect after saving. Account balances stay the same."),13,color=s.muted)
        if(review){
            Label(s("Tinjau urutan dan nominal baru","Review new order and amounts"),15,true)
            for(g in plan.groups+listOf(null)){
                Label(g?.name?:s("Tanpa grup","Ungrouped"),14,true,s.blue)
                for(row in plan.lines.filter{it.groupId==g?.id}){
                    val was=base.lines.single{it.id==row.id}.assigned
                    CatalogRow(row.name,if(was==row.assigned)null else s("Sebelumnya ","Was ")+s.money(was),row.assigned)
                }
            }
            Action(s("Simpan perubahan","Save changes"),Modifier.fillMaxWidth().testTag("layout-save"),true,!busy){
                model.applyBudget(BudgetChange.Layout(base,plan),book)
            }
            Action(s("Perbaiki","Edit draft"),Modifier.fillMaxWidth().testTag("layout-edit"),enabled=!busy){review=false}
        }else{
            Label(s("Grup alokasi","Allocation groups"),14,true)
            for((i,g) in plan.groups.withIndex()){
                CatalogRow(g.name,selected=group==g.id,modifier=Modifier.testTag("layout-group-"+g.id),
                    open={group=g.id;name=g.name})
                if(group==g.id){
                    OrderButtons(i,plan.groups.size,"layout-group"){step->
                        val list=plan.groups.toMutableList()
                        list.add(i+step,list.removeAt(i))
                        plan=plan.withGroups(list)
                    }
                    Action(s("Lepas grup, pertahankan alokasi","Remove group and keep lines"),Modifier.fillMaxWidth().testTag("layout-drop")){
                        plan=plan.withGroups(plan.groups-g);group=null;name=""
                    }
                }
            }
            if(group!=null)Action(s("Buat grup lain","New group"),Modifier.fillMaxWidth()){group=null;name=""}
            Field(name,s("Nama grup","Group name"),"layout-name"){if(it.length<=80 && it.none{c->c.isISOControl()})name=it}
            val valid=name.isNotBlank() && plan.groups.none{it.id!=group && it.name.equals(name.trim(),true)}
            Action(if(group==null)s("Tambah grup","Add group") else s("Ubah nama grup","Rename group"),
                Modifier.fillMaxWidth().testTag("layout-name-apply"),enabled=valid){
                val next=if(group==null)plan.groups+BudgetGroup(UUID.randomUUID().toString(),name.trim(),plan.groups.size)
                    else plan.groups.map{if(it.id==group)it.copy(name=name.trim())else it}
                plan=plan.withGroups(next);group=null;name=""
            }
            Hairline()
            Label(s("Pilih alokasi untuk mengatur urutan, grup, atau nominal.","Choose a line to change its order, group or amount."),14,true)
            for(g in plan.groups+listOf(null)){
                val rows=plan.lines.filter{it.groupId==g?.id}
                if(rows.isNotEmpty())Label(g?.name?:s("Tanpa grup","Ungrouped"),13,true,s.muted)
                for(row in rows)CatalogRow(row.name,amount=row.assigned,selected=row.id==selected,
                    modifier=Modifier.testTag("layout-line-"+row.id),open={selected=row.id})
            }
            plan.lines.singleOrNull{it.id==selected}?.let{line->
                val siblings=plan.lines.filter{it.groupId==line.groupId}
                Label(line.name,16,true,s.blue)
                OrderButtons(siblings.indexOf(line),siblings.size,"layout-line"){step->
                    plan=plan.placeLine(line.id,line.groupId,step)
                }
                for(g in plan.groups+listOf(null))if(g?.id!=line.groupId){
                    Action(s("Pindah ke ","Move to ")+(g?.name?:s("Tanpa grup","Ungrouped")),
                        Modifier.fillMaxWidth().testTag("layout-place-"+(g?.id?:"none"))){plan=plan.placeLine(line.id,g?.id)}
                }
                if(plan.lines.size>1)key(plan,line.id){
                    var target by remember{mutableStateOf<String?>(null)}
                    var digits by remember{mutableStateOf("")}
                    val free=line.movable(net.getValue(line.id))
                    Label(s("Bisa dipindah ","Available to move ")+s.money(free),14,true)
                    if(free>0L){
                        for(other in plan.lines.filter{it.id!=line.id}){
                            val balance=Math.addExact(other.assigned,net.getValue(other.id))
                            CatalogRow(other.name,s("Sisa ","Remaining ")+s.money(balance),selected=target==other.id,
                                modifier=Modifier.testTag("layout-target-"+other.id),open={target=other.id})
                            if(balance<0 && target==other.id)Action(s("Tutup kekurangan","Cover shortfall"),
                                Modifier.fillMaxWidth().testTag("layout-cover")){
                                digits=(-balance.toBigInteger()).min(free.toBigInteger()).toString()
                            }
                        }
                        Field(digits,s("Nominal","Amount"),"layout-amount",true){digits=it}
                        val amount=digits.toLongOrNull()
                        val dest=plan.lines.singleOrNull{it.id==target}
                        val allowed=amount!=null && amount in 1L..free && dest!=null &&
                            dest.assigned<=999_999_999_999L-amount && net.getValue(dest.id)<=Long.MAX_VALUE-dest.assigned-amount
                        Action(s("Pindahkan alokasi","Move allocation"),Modifier.fillMaxWidth().testTag("layout-move"),enabled=allowed){
                            plan=plan.reallocate(line.id,requireNotNull(target),requireNotNull(amount),net.getValue(line.id))
                        }
                    }
                }
            }
            Action(s("Tinjau perubahan","Review changes"),Modifier.fillMaxWidth().testTag("layout-review"),true,plan!=base && !busy){review=true}
        }
        Action(s("Batalkan semua perubahan","Discard changes"),Modifier.fillMaxWidth().testTag("layout-cancel"),enabled=!busy){cancel()}
    }
}

@Composable private fun OrderButtons(index:Int,count:Int,tag:String,move:(Int)->Unit){
    if(count<2)return
    val s=style
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)){
        Action(s("Naik","Move up"),Modifier.weight(1f).testTag(tag+"-up"),enabled=index>0){move(-1)}
        Action(s("Turun","Move down"),Modifier.weight(1f).testTag(tag+"-down"),enabled=index<count-1){move(1)}
    }
}
