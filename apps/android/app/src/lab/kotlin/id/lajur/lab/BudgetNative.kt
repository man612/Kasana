package id.lajur.lab

import id.lajur.mobile.checkedSum

internal enum class BudgetIssue { Missing, Invalid, CategoryConflict }
internal class BudgetFailure(val issue:BudgetIssue):IllegalArgumentException(issue.name)

// One explicit period only. This is not a recurrence or carry-forward engine.
internal sealed interface BudgetChange {
    data class Rename(val name:String):BudgetChange
    data class SaveLine(val id:String,val name:String,val categories:Set<String>,val groupId:String?,val create:Boolean,
        val firstMonth:java.time.YearMonth?=null, val initialAmount:Long=0L):BudgetChange
    data class Assign(val id:String,val amount:Long):BudgetChange
    data class DeleteLine(val id:String):BudgetChange
}

internal fun BudgetPlan.categoryOwners() = lines.flatMap { row -> row.categoryIds.map { it to row.id } }.toMap()

internal fun Ledger.lineOwner(id: String, owners: Map<String,String>) =
    owners[id] ?: categoryAncestors(id).firstNotNullOfOrNull { owners[it] }

internal fun Ledger.budgetAllocations(line:BudgetLine,plan:BudgetPlan):Sequence<Pair<Entry,Long>>{
    val holders=plan.categoryOwners()
    val covered=categories.filter{c->lineOwner(c.id, holders)==line.id}.map{it.id}.toSet()
    return entries.asSequence().filter{it.isCashFlow&&it.date>=plan.start&&it.date<plan.end}
        .mapNotNull{entry->
            val allocations=refundIndex.budgetParts(entry,plan).filter{it.first.id in covered}
            if(allocations.isEmpty())null else entry to allocations.fold(0L){sum,part->checkedSum(sum,part.second)}
        }
}

internal fun Ledger.budgetConflict(plan:BudgetPlan,categoryId:String,editing:String?):BudgetLine? =
    plan.lines.firstOrNull{line->line.id!=editing&&line.categoryIds.any{held->
        held==categoryId||held in categoryAncestors(categoryId)||categoryId in categoryAncestors(held)
    }}

internal fun Ledger.collapseBudgetCategories(ids:Set<String>):Set<String> =
    ids.filter{categoryAncestors(it).none{a->a in ids}}.toSet()

private fun need(value:Boolean,issue:BudgetIssue=BudgetIssue.Invalid){if(!value)throw BudgetFailure(issue)}
// Displaying the period and cancelling the editor must never create a plan.
internal fun initialBudget(month:java.time.YearMonth) =
    BudgetPlan("Anggaran",month.atDay(1),month.plusMonths(1).atDay(1),emptyList(),id="monthly-$month")

internal fun Ledger.changeBudget(change:BudgetChange):Ledger{
    val first=(change as? BudgetChange.SaveLine)?.firstMonth
    val plan=if(first!=null){
        need(catalog.budget==null && change is BudgetChange.SaveLine && change.create && first==java.time.YearMonth.from(asOf))
        initialBudget(first)
    }else catalog.budget?:throw BudgetFailure(BudgetIssue.Missing)
    val next=when(change){
        is BudgetChange.Rename->{
            need(change.name.trim().length in 1..100)
            plan.copy(name=change.name.trim())
        }
        is BudgetChange.SaveLine->{
            val old=plan.lines.firstOrNull{it.id==change.id}
            need((old==null)==change.create,BudgetIssue.Missing)
            need(change.id.isNotBlank()&&change.name.trim().length in 1..100&&change.categories.isNotEmpty())
            need(change.groupId==null||plan.groups.any{it.id==change.groupId})
            need(change.categories.all{id->categories.any{it.id==id&&!it.protected}})
            val ids=collapseBudgetCategories(change.categories)
            // Preserve pre-existing legacy hierarchy assignments on a rename;
            // new overlapping ownership is forbidden by the web picker.
            need(ids.all{it in old?.categoryIds.orEmpty()||budgetConflict(plan,it,change.id)==null},BudgetIssue.CategoryConflict)
            need(change.initialAmount in 0L..999_999_999_999L && (first!=null || change.initialAmount==0L))
            val line=BudgetLine(change.id,change.name.trim(),ids,old?.assigned?:change.initialAmount,change.groupId)
            plan.copy(lines=if(old==null)plan.lines+line else plan.lines.map{if(it.id==line.id)line else it})
        }
        is BudgetChange.Assign->{
            need(plan.lines.any{it.id==change.id},BudgetIssue.Missing)
            need(change.amount in 0..999_999_999_999L)
            plan.copy(lines=plan.lines.map{if(it.id==change.id)it.copy(assigned=change.amount)else it})
        }
        is BudgetChange.DeleteLine->{
            need(plan.lines.any{it.id==change.id},BudgetIssue.Missing)
            plan.copy(lines=plan.lines.filterNot{it.id==change.id})
        }
    }
    return copy(catalog=catalog.copy(budget=next))
}

// Compare equal day ranges against the current allocation rules. This is a
// read-only scenario, never a claim about a past month's configured budget.
internal data class BudgetWindow(val plan: BudgetPlan, val activity: Map<String,Long>) {
    val net = activity.values.fold(0L,::checkedSum)
    val assigned = plan.lines.fold(0L) { sum, row -> checkedSum(sum,row.assigned) }
    val available = checkedSum(assigned,net)
}

internal fun Ledger.budgetWindow(plan: BudgetPlan, from: java.time.LocalDate, until: java.time.LocalDate): BudgetWindow {
    require(from < until && until <= asOf.plusDays(1))
    val window = plan.copy(start=from,end=until)
    val totals = plan.lines.associate { it.id to 0L }.toMutableMap()
    val holders = plan.lines.flatMap { line -> line.categoryIds.map { it to line.id } }.toMap()
    val owners = categories.associate { cat ->
        cat.id to (listOf(cat.id)+categoryAncestors(cat.id)).firstNotNullOfOrNull { holders[it] }
    }
    for (entry in entries) {
        if (!entry.isCashFlow || entry.date < from || entry.date >= until) continue
        for ((category, amount) in refundIndex.budgetParts(entry,window)) {
            val id = owners[category.id] ?: continue
            totals[id]=checkedSum(totals.getValue(id),amount)
        }
    }
    return BudgetWindow(window,totals)
}

internal fun Ledger.compareBudget(plan: BudgetPlan, distance: Int): Pair<BudgetWindow,BudgetWindow> {
    require(distance in 1..11)
    val now = java.time.YearMonth.from(asOf)
    val prior = now.minusMonths(distance.toLong())
    val days = minOf(asOf.dayOfMonth,prior.lengthOfMonth())
    fun window(month: java.time.YearMonth) = budgetWindow(plan,month.atDay(1),month.atDay(days).plusDays(1))
    return window(now) to window(prior)
}
