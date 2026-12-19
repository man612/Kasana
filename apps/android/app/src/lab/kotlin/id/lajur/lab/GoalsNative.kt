package id.lajur.lab

import java.time.LocalDate

internal enum class GoalStatus { Active, Paused, Archived }
internal enum class GoalIssue { Invalid, Missing, Capacity, Account, Date }
internal class GoalFailure(val issue:GoalIssue):IllegalArgumentException(issue.name)
internal sealed interface GoalChange {
    val id:String
    data class Save(override val id:String,val name:String,val amount:Long,val date:LocalDate?,val monthly:Long?,
        val color:String,val shares:List<GoalShare>,val holdDays:Int,val create:Boolean):GoalChange
    data class Monthly(override val id:String,val amount:Long?):GoalChange
    data class Status(override val id:String,val status:GoalStatus):GoalChange
    data class Delete(override val id:String):GoalChange
}
private fun ensureGoal(condition:Boolean,issue:GoalIssue=GoalIssue.Invalid) {
    if(!condition)throw GoalFailure(issue)
}
private val eligibleGoalKinds=setOf("general","cash","current-account","saving","investment","crypto")
internal fun Ledger.goalEligibleAccounts()=accounts.filter{catalog.accounts[it.id]?.kind in eligibleGoalKinds}
internal fun Ledger.goalFreeBasisPoints(account:String,exceptGoal:String):Int =
    10000-catalog.goals.filter{it.id!=exceptGoal&&it.status!=GoalStatus.Archived}
        .flatMap{it.shares}.filter{it.accountId==account&&it.fixedAmount==null}.sumOf{it.basisPoints}

internal fun Ledger.changeGoal(change:GoalChange):Ledger {
    val existing=catalog.goals.firstOrNull{it.id==change.id}
    var next=catalog.goals
    when(change) {
        is GoalChange.Save -> {
            ensureGoal((existing==null)==change.create,GoalIssue.Missing)
            ensureGoal(change.id.isNotBlank()&&change.name.trim().length in 1..100&&change.amount in 1..999_999_999_999L &&
                (change.monthly==null||change.monthly in 1..999_999_999_999L)&&change.holdDays in 0..365&&
                    Regex("^#[0-9a-fA-F]{6}$").matches(change.color))
            ensureGoal(change.date==null||change.date>asOf||change.date==existing?.due,GoalIssue.Date)
            ensureGoal(change.shares.distinctBy{it.accountId}.size==change.shares.size)
            val eligible=goalEligibleAccounts().map{it.id}.toSet()
            change.shares.forEach{share->
                ensureGoal(share.accountId in eligible,GoalIssue.Account)
                if(share.fixedAmount!=null)ensureGoal(share.fixedAmount in 1..999_999_999_999L&&share.basisPoints==0)
                else {
                    ensureGoal(share.basisPoints in 1..10000&&share.percent in 0..100&&share.fraction in 0..99)
                    if(existing?.status!=GoalStatus.Archived)ensureGoal(share.basisPoints<=goalFreeBasisPoints(share.accountId,change.id),GoalIssue.Capacity)
                }
            }
            val goal=Goal(change.id,change.name.trim(),change.amount,change.date,change.color.lowercase(),
                existing?.initialValue ?: 0,change.shares,change.monthly,existing?.status ?: GoalStatus.Active,change.holdDays)
            next=if(existing==null)next+goal else next.map{if(it.id==goal.id)goal else it}
        }
        is GoalChange.Monthly -> {
            val goal=existing?:throw GoalFailure(GoalIssue.Missing)
            ensureGoal(goal.status!=GoalStatus.Archived)
            ensureGoal(change.amount==null || change.amount in 1..999_999_999_999L)
            return copy(catalog=catalog.copy(goals=next.map{if(it.id==goal.id)it.copy(plannedMonthly=change.amount)else it}))
        }
        is GoalChange.Status -> {
            val goal=existing?:throw GoalFailure(GoalIssue.Missing)
            if(change.status!=GoalStatus.Archived)goal.shares.filter{it.fixedAmount==null}.forEach{
                ensureGoal(it.basisPoints<=goalFreeBasisPoints(it.accountId,goal.id),GoalIssue.Capacity)
            }
            next=next.map{if(it.id==goal.id)it.copy(status=change.status)else it}
        }
        is GoalChange.Delete -> {
            ensureGoal(existing!=null,GoalIssue.Missing)
            next=next.filterNot{it.id==change.id}
        }
    }
    // Reorder the changed fixed allocation into its requested position among
    // other holding goals. Each account's order is contiguous; archived links
    // do not reserve money or shares and are appended on restore.
    val changed=next.firstOrNull{it.id==change.id}
    val ordered=mutableMapOf<Pair<String,String>,Int>()
    accounts.forEach{account->
        val holders=next.filter{it.status!=GoalStatus.Archived&&it.id!=change.id}.mapNotNull{g->
            g.shares.firstOrNull{it.accountId==account.id&&it.fixedAmount!=null}?.let{g.id to it}
        }.sortedBy{it.second.fixedPosition?:Int.MAX_VALUE}.toMutableList()
        if(changed!=null&&changed.status!=GoalStatus.Archived)changed.shares.firstOrNull{
            it.accountId==account.id&&it.fixedAmount!=null
        }?.let{share->
            val position=if(existing?.status==GoalStatus.Archived&&change is GoalChange.Status)holders.size
                else (share.fixedPosition?:holders.size).coerceIn(0,holders.size)
            holders.add(position,changed.id to share)
        }
        holders.forEachIndexed{i,(id,_)->ordered[id to account.id]=i}
    }
    next=next.map{g->g.copy(shares=g.shares.map{share->
        if(share.fixedAmount==null)share.copy(fixedPosition=null)
        else share.copy(fixedPosition=ordered[g.id to share.accountId]?:share.fixedPosition)
    })}
    return copy(catalog=catalog.copy(goals=next))
}

internal fun Ledger.goalDateLabel(goal:Goal,style:Style)=goal.due?.let{style.day(it)+" "+it.year}
    ?: style("Tanpa tanggal target","No target date")
