package id.lajur.lab

import id.lajur.mobile.checkedSum

@kotlinx.serialization.Serializable
internal data class AccountGroup(
    val id:String,val name:String,val parentId:String?,val accountIds:Set<String> = emptySet(),
    val initials:String="",val color:String="#557FC5"
)
internal enum class AccountGroupIssue{Invalid,Missing,Cycle,Account}
internal class AccountGroupFailure(val issue:AccountGroupIssue):IllegalArgumentException(issue.name)
internal sealed interface AccountGroupChange{
    val id:String
    data class Create(override val id:String,val name:String,val parentId:String?,val initials:String,val color:String):AccountGroupChange
    data class Edit(override val id:String,val name:String,val initials:String,val color:String):AccountGroupChange
    data class Move(override val id:String,val parentId:String?):AccountGroupChange
    data class Link(override val id:String,val accountIds:Set<String>):AccountGroupChange
    data class Unlink(override val id:String,val accountIds:Set<String>):AccountGroupChange
    data class Delete(override val id:String):AccountGroupChange
}
private fun groupAccountRequire(ok:Boolean,issue:AccountGroupIssue=AccountGroupIssue.Invalid){if(!ok)throw AccountGroupFailure(issue)}
internal fun Ledger.accountGroup(id:String?)=catalog.accountGroups.firstOrNull{it.id==id}
internal fun Ledger.groupForAccount(id:String)=catalog.accountGroups.firstOrNull{id in it.accountIds}
internal fun Ledger.childAccountGroups(parentId:String?)=catalog.accountGroups.filter{it.parentId==parentId}
    .sortedWith(compareBy<AccountGroup>{it.name.lowercase(java.util.Locale.ROOT)}.thenBy{it.id})
internal fun Ledger.accountGroupPath(id:String):List<AccountGroup>{
    val visited=mutableSetOf<String>()
    val path=mutableListOf<AccountGroup>()
    var current=accountGroup(id)
    while(current!=null){
        groupAccountRequire(visited.add(current.id),AccountGroupIssue.Cycle)
        path+=current
        current=accountGroup(current.parentId)
    }
    return path.asReversed()
}
internal fun Ledger.accountGroupTreeIds(id:String):Set<String>{
    val visited=mutableSetOf<String>()
    val todo=ArrayDeque<String>();todo.add(id)
    while(todo.isNotEmpty()){
        val next=todo.removeFirst()
        groupAccountRequire(visited.add(next),AccountGroupIssue.Cycle)
        childAccountGroups(next).forEach{todo.add(it.id)}
    }
    return visited
}
internal fun Ledger.accountGroupBalance(id:String):Long{
    val subtree=accountGroupTreeIds(id)
    val members=catalog.accountGroups.filter{it.id in subtree}.flatMap{it.accountIds}.toSet()
    return accounts.filter{it.id in members && !isArchived(it.id)}.fold(0L){sum,a->checkedSum(sum,balances.getValue(a))}
}
internal fun Ledger.moveAccountGroupTargets(id:String)=catalog.accountGroups.filter{it.id !in accountGroupTreeIds(id)}
    .sortedBy{accountGroupPath(it.id).joinToString("/") { g->g.name.lowercase(java.util.Locale.ROOT) }}
internal fun Ledger.changeAccountGroup(change:AccountGroupChange):Ledger{
    val groups=catalog.accountGroups
    fun existing()=accountGroup(change.id)?:throw AccountGroupFailure(AccountGroupIssue.Missing)
    fun validateMeta(name:String,initials:String,color:String){
        groupAccountRequire(name.trim().length in 1..120&&initials.trim().length<=8&&color.matches(Regex("#[0-9a-fA-F]{6}")))
    }
    fun parent(id:String?){groupAccountRequire(id==null||accountGroup(id)!=null,AccountGroupIssue.Missing)}
    val next=when(change){
        is AccountGroupChange.Create->{
            groupAccountRequire(change.id.isNotBlank()&&accountGroup(change.id)==null)
            validateMeta(change.name,change.initials,change.color);parent(change.parentId)
            groups+AccountGroup(change.id,change.name.trim(),change.parentId,initials=change.initials.trim(),color=change.color)
        }
        is AccountGroupChange.Edit->{
            val group=existing();validateMeta(change.name,change.initials,change.color)
            groups.map{if(it.id==group.id)it.copy(name=change.name.trim(),initials=change.initials.trim(),color=change.color)else it}
        }
        is AccountGroupChange.Move->{
            val group=existing();parent(change.parentId)
            groupAccountRequire(change.parentId !in accountGroupTreeIds(group.id),AccountGroupIssue.Cycle)
            groups.map{if(it.id==group.id)it.copy(parentId=change.parentId)else it}
        }
        is AccountGroupChange.Link->{
            val group=existing()
            groupAccountRequire(change.accountIds.isNotEmpty()&&accounts.map{it.id}.toSet().containsAll(change.accountIds),AccountGroupIssue.Account)
            // Membership is unique in the synthetic single-user organization.
            groups.map{if(it.id==group.id)it.copy(accountIds=it.accountIds+change.accountIds)else it.copy(accountIds=it.accountIds-change.accountIds)}
        }
        is AccountGroupChange.Unlink->{
            val group=existing()
            groupAccountRequire(change.accountIds.isNotEmpty()&&group.accountIds.containsAll(change.accountIds),AccountGroupIssue.Account)
            groups.map{if(it.id==group.id)it.copy(accountIds=it.accountIds-change.accountIds)else it}
        }
        is AccountGroupChange.Delete->{
            val group=existing()
            // Source delete unlinks this group's accounts and reparents direct children.
            groups.filterNot{it.id==group.id}.map{if(it.parentId==group.id)it.copy(parentId=group.parentId)else it}
        }
    }
    return copy(catalog=catalog.copy(accountGroups=next))
}
