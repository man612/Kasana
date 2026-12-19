package id.lajur.lab

import id.lajur.mobile.checkedSum

internal enum class GroupIssue { Invalid, AlreadyGrouped, Size, Dissolve }
internal class GroupFailure(val issue: GroupIssue): IllegalArgumentException(issue.name)
internal sealed interface GroupChange {
    val id: String
    data class Create(override val id:String,val name:String,val note:String,val color:String?,val members:Set<String>,val symbol:GroupSymbol=GroupSymbol.Layers):GroupChange
    data class Edit(override val id:String,val name:String,val note:String,val color:String?,val symbol:GroupSymbol?=null):GroupChange
    data class Add(override val id:String,val members:Set<String>):GroupChange
    data class Remove(override val id:String,val members:Set<String>,val force:Boolean=false):GroupChange
    data class Delete(override val id:String):GroupChange
}
internal fun Ledger.groupRows(group:TxGroup):List<Entry> = (entries+planned).filter{it.id in group.transactionIds}
internal fun List<Entry>.groupTotal():Long=fold(0L){sum,row->checkedSum(sum,row.signed)}
internal fun Ledger.expandGroupMembers(ids:Set<String>):Set<String> {
    val live=entries+planned
    if(ids.isEmpty() || !live.map{it.id}.toSet().containsAll(ids)) throw GroupFailure(GroupIssue.Invalid)
    val transfers=live.filter{it.id in ids}.mapNotNull{it.transfer}.toSet()
    return ids+live.filter{it.transfer!=null && it.transfer in transfers}.map{it.id}
}
internal fun Ledger.changeGroup(change:GroupChange):Ledger {
    val groups=catalog.groups
    val original=groups.singleOrNull{it.id==change.id}
    fun invalid():Nothing=throw GroupFailure(GroupIssue.Invalid)
    fun validMeta(name:String,note:String,color:String?) {
        if(name.trim().length !in 1..100 || note.length>500 || color?.matches(Regex("#[0-9a-fA-F]{6}"))==false) invalid()
    }
    fun validMembers(members:Set<String>,except:String?=null) {
        if(members.size !in 2..50) throw GroupFailure(GroupIssue.Size)
        if(groups.filter{it.id!=except}.any{group->group.transactionIds.any{it in members}}) throw GroupFailure(GroupIssue.AlreadyGrouped)
    }
    val next=when(change) {
        is GroupChange.Create -> {
            if(original!=null || change.id.isBlank()) invalid()
            validMeta(change.name,change.note,change.color)
            // The API requires two requested IDs, before automatic transfer-pair expansion.
            if(change.members.size !in 2..50) throw GroupFailure(GroupIssue.Size)
            val members=expandGroupMembers(change.members)
            validMembers(members)
            groups+TxGroup(change.id,change.name.trim(),change.note,members,change.color,change.symbol)
        }
        is GroupChange.Edit -> {
            val group=original ?: invalid()
            validMeta(change.name,change.note,change.color)
            groups.map{if(it.id==group.id) it.copy(name=change.name.trim(),note=change.note,color=change.color,symbol=change.symbol?:it.symbol) else it}
        }
        is GroupChange.Add -> {
            val group=original ?: invalid()
            val members=group.transactionIds+expandGroupMembers(change.members)
            if(members==group.transactionIds) return this
            validMembers(members,group.id)
            groups.map{if(it.id==group.id) it.copy(transactionIds=members) else it}
        }
        is GroupChange.Remove -> {
            val group=original ?: invalid()
            if(!group.transactionIds.containsAll(change.members)) invalid()
            val rest=group.transactionIds-expandGroupMembers(change.members)
            val liveCount=(entries+planned).count{it.id in rest}
            if(liveCount<2) {
                if(!change.force) throw GroupFailure(GroupIssue.Dissolve)
                groups-group
            } else groups.map{if(it.id==group.id) it.copy(transactionIds=rest) else it}
        }
        is GroupChange.Delete -> groups-(original ?: invalid())
    }
    // Grouping is metadata only: never touch ledger values or transaction identities.
    return copy(catalog=catalog.copy(groups=next))
}

internal fun Ledger.sortedTransactionGroups(order:Int,query:String=""):List<TxGroup>{
    val term=query.trim()
    val groups=catalog.groups.filter{it.name.contains(term,true)||it.note.contains(term,true)}
    if(order==2 || order==3){
        val names=NaturalNameOrder()
        val cmp=Comparator<TxGroup>{x,y->names.compare(x.name,y.name)}
        return groups.sortedWith(if(order==2)cmp else cmp.reversed())
    }
    val live=(entries+planned).associateBy{it.id}
    if(order==4 || order==5){
        val totals=groups.associateWith{g->g.transactionIds.mapNotNull(live::get).groupTotal()}
        return if(order==4)groups.sortedByDescending{totals.getValue(it)} else groups.sortedBy{totals.getValue(it)}
    }
    val dates=groups.associateWith{g->g.transactionIds.mapNotNull(live::get).maxOfOrNull{it.date}}
    val cmp=if(order==1)naturalOrder<java.time.LocalDate>() else reverseOrder<java.time.LocalDate>()
    return groups.sortedWith(compareBy<TxGroup,java.time.LocalDate?>(nullsLast(cmp)){dates[it]})
}
