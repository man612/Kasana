package id.lajur.lab

import id.lajur.mobile.checkedSum

internal enum class CategoryIssue { Invalid, Missing, Protected, Hierarchy, Replacement, Planning, LoanLink }
internal class CategoryFailure(val issue: CategoryIssue): IllegalArgumentException(issue.name)
internal sealed interface CategoryChange {
    val id: String
    data class Save(override val id:String,val name:String,val color:String,val icon:String,
        val parentId:String?,val tagIds:Set<String>,val ai:Boolean,val create:Boolean):CategoryChange
    data class Delete(override val id:String,val replacementId:String?):CategoryChange
}
internal const val CATEGORY_MAX_DEPTH = 3
private fun ensureCategory(condition:Boolean,issue:CategoryIssue=CategoryIssue.Invalid) {
    if (!condition) throw CategoryFailure(issue)
}

internal fun Ledger.categoryAncestors(id:String):List<String> {
    val byId=categories.associateBy{it.id}
    val visited=mutableSetOf(id)
    val ancestors=mutableListOf<String>()
    var next=byId[id]?.parentId
    while(next!=null) {
        val parent=next
        ensureCategory(visited.add(parent),CategoryIssue.Hierarchy)
        ancestors.add(parent)
        next=(byId[parent] ?: throw CategoryFailure(CategoryIssue.Missing)).parentId
    }
    return ancestors
}
internal fun Ledger.categoryPath(id:String):String =
    (categoryAncestors(id).reversed()+id).joinToString(" / "){ key->categories.single{it.id==key}.name }
internal fun Ledger.orderedCategories():List<Category> {
    val result=mutableListOf<Category>()
    val order=catalog.categoryOrder.withIndex().associate{it.value to it.index}
    fun visit(parent:String?) {
        categories.filter{it.parentId==parent}.sortedWith(compareBy<Category>{order[it.id]?:Int.MAX_VALUE}.thenBy{it.name.lowercase()}).forEach{c->result.add(c);visit(c.id)}
    }
    visit(null)
    return result
}
internal fun Ledger.validCategoryParent(id:String,parentId:String?):Boolean = runCatching {
    if(parentId==null) return@runCatching true
    val parent=categories.single{it.id==parentId}
    if(parent.protected || parent.id==id || id in categoryAncestors(parent.id)) return@runCatching false
    val height=categories.filter{id in categoryAncestors(it.id)}.maxOfOrNull{categoryAncestors(it.id).indexOf(id)+2} ?: 1
    categoryAncestors(parent.id).size + 1 + height <= CATEGORY_MAX_DEPTH
}.getOrDefault(false)
internal fun Ledger.categoryReferenceCount(id:String):Int =
    (entries+planned+deleted.flatMap{it.entries}).count{it.category.id==id || it.splits.any{s->s.category.id==id}}
internal fun Ledger.categoryRequiresReplacement(id:String):Boolean =
    id==defaultCategoryId || categoryReferenceCount(id)>0 || catalog.budget?.lines.orEmpty().any{id in it.categoryIds} ||
        catalog.trackers.any{id in it.categoryIds || it.lines.any{line->id in line.categoryIds}}

// Per-source ownership mirrors the web category/payee auto-tag contract.
private fun swapTags(current:Set<String>,previous:Set<String>,other:Set<String>,next:Set<String>):Pair<Set<String>,Set<String>> {
    val selected=(current-(previous-other))+next
    val owned=next.filter{it !in current||it in previous||it in other}.toSet()
    return selected to owned
}
internal fun Draft.chooseCategory(next:Category):Draft {
    if(kind==Kind.Transfer)return copy(category=next,heldCategoryTags=next.defaultTagIds)
    val (selected,owned)=swapTags(tagIds,autoCategoryTags,autoPayeeTags,next.defaultTagIds)
    return copy(category=next,tagIds=selected,autoCategoryTags=owned)
}
internal fun Draft.choosePayee(payee:Payee?,ledger:Ledger):Draft {
    val (selected,owned)=swapTags(tagIds,autoPayeeTags,autoCategoryTags,payee?.defaultTags.orEmpty())
    val revised=copy(payeeId=payee?.id,tagIds=selected,autoPayeeTags=owned)
    if(payee==null||categoryUserTouched||kind==Kind.Transfer)return revised
    val preferred=payee.categoryId ?: ledger.entries.filter{it.payeeId==payee.id&&it.isCashFlow}
        .groupingBy{it.category.id}.eachCount().entries.sortedWith(compareByDescending<Map.Entry<String,Int>>{it.value}.thenBy{it.key}).firstOrNull()?.key
    return ledger.categories.firstOrNull{it.id==preferred&&!it.protected}?.let{revised.chooseCategory(it)}?:revised
}
internal fun Draft.changeKind(next:Kind,ledger:Ledger):Draft {
    if(next==kind)return this
    if(next==Kind.Transfer) {
        val revised=choosePayee(null,ledger)
        val held=revised.autoCategoryTags.intersect(revised.tagIds)
        return revised.copy(kind=next,heldCategoryTags=held,tagIds=revised.tagIds-held,autoCategoryTags=emptySet())
    }
    val resumed=copy(kind=next,tagIds=tagIds+heldCategoryTags,autoCategoryTags=heldCategoryTags,heldCategoryTags=emptySet())
    return if(category.protected)resumed.chooseCategory(ledger.defaultCategory)else resumed
}
internal fun Draft.contentOnly()=copy(autoCategoryTags=emptySet(),autoPayeeTags=emptySet(),heldCategoryTags=emptySet(),categoryUserTouched=false)

internal fun Ledger.changeCategory(change:CategoryChange):Ledger {
    var nextCategories=categories
    var nextCatalog=catalog
    var nextDefault=defaultCategoryId
    val old=categories.firstOrNull{it.id==change.id}
    // A replacement or reparenting can silently move historical spending.
    if(old!=null && catalog.budgetHistory.isNotEmpty()){
        val target = when(change) {
            is CategoryChange.Delete -> change.replacementId
            is CategoryChange.Save -> change.parentId
        }
        if(change is CategoryChange.Delete || old.parentId!=target) {
            for(period in catalog.budgetHistory) {
                val owners=period.categoryOwners()
                ensureCategory(lineOwner(old.id,owners)==null && (target==null || lineOwner(target,owners)==null),CategoryIssue.Planning)
            }
        }
    }
    var replacement:String?=null
    when(change) {
        is CategoryChange.Save -> {
            ensureCategory((old==null)==change.create,CategoryIssue.Invalid)
            ensureCategory(old?.protected!=true,CategoryIssue.Protected)
            ensureCategory(catalog.loans.none{change.id in it.linkedCategories.values},CategoryIssue.LoanLink)
            ensureCategory(change.id.isNotBlank() && change.name.trim().length in 1..200 &&
                Regex("^#[0-9a-fA-F]{6}$").matches(change.color) && change.icon.length in 1..50 &&
                !change.icon.startsWith("arrow-swap") && change.tagIds.size<=20 &&
                change.tagIds.all{id->catalog.tags.any{it.id==id}})
            ensureCategory(validCategoryParent(change.id,change.parentId),CategoryIssue.Hierarchy)
            val value=Category(change.id,change.name.trim(),change.color.lowercase(),change.icon,
                change.parentId,old?.type ?: "custom",change.tagIds,change.ai)
            nextCategories=if(change.create) categories+value else categories.map{if(it.id==change.id)value else it}
        }
        is CategoryChange.Delete -> {
            ensureCategory(old!=null,CategoryIssue.Missing)
            ensureCategory(old?.protected!=true,CategoryIssue.Protected)
            ensureCategory(catalog.loans.none{change.id in it.linkedCategories.values},CategoryIssue.LoanLink)
            ensureCategory(categories.none{it.parentId==change.id},CategoryIssue.Hierarchy)
            replacement=change.replacementId
            ensureCategory(replacement==null || categories.any{it.id==replacement && it.id!=change.id && !it.protected},CategoryIssue.Replacement)
            // Never erase an allocation/limit just because category metadata is removed.
            ensureCategory(!categoryRequiresReplacement(change.id) || replacement!=null,CategoryIssue.Replacement)
            if(nextDefault==change.id) nextDefault=requireNotNull(replacement)
            fun mapped(ids:Set<String>) = if(change.id !in ids) ids else
                (ids-change.id)+listOfNotNull(replacement)
            val revisedBudget=catalog.budget?.let{plan->
                val holder=plan.lines.singleOrNull{replacement!=null && replacement in it.categoryIds}
                var transferred=0L
                val lines=plan.lines.mapNotNull{line->
                    if(change.id !in line.categoryIds) line
                    else {
                        val kept=if(holder!=null && holder.id!=line.id) line.categoryIds-change.id else mapped(line.categoryIds)
                        if(kept.isEmpty()) {
                            ensureCategory(holder!=null && holder.id!=line.id,CategoryIssue.Planning)
                            transferred=checkedSum(transferred,line.assigned)
                            null
                        } else line.copy(categoryIds=kept)
                    }
                }.map{line->if(line.id==holder?.id)line.copy(assigned=checkedSum(line.assigned,transferred))else line}
                ensureCategory(lines.flatMap{it.categoryIds}.let{it.size==it.distinct().size},CategoryIssue.Planning)
                plan.copy(lines=lines)
            }
            nextCatalog=catalog.copy(categoryOrder=catalog.categoryOrder-change.id,payees=catalog.payees.map{if(it.categoryId==change.id)it.copy(categoryId=null)else it},
                trackers=catalog.trackers.map{tracker->
                    tracker.copy(categoryIds=mapped(tracker.categoryIds),lines=tracker.lines.map{line->
                        line.copy(categoryIds=mapped(line.categoryIds))
                    })
                },budget=revisedBudget)
            nextCategories=categories.filterNot{it.id==change.id}
        }
    }
    ensureCategory(nextCatalog.trackers.all{validTrackerLines(it.lines,nextCategories)},CategoryIssue.Planning)
    val byId=nextCategories.associateBy{it.id}
    fun mapped(c:Category):Category = byId.getValue(if(change is CategoryChange.Delete && c.id==change.id) requireNotNull(replacement) else c.id)
    fun row(e:Entry):Entry {
        val splits=e.splits.sortedBy{if(change is CategoryChange.Delete && it.category.id==change.id)1 else 0}.map{it.copy(category=mapped(it.category))}.groupBy{it.category.id}.values.map{parts->
            // The source web merges same-target allocations; retain target note
            // when one already exists, otherwise keep source note.
            val keeper=parts.first()
            keeper.copy(amount=parts.fold(0L){sum,part->checkedSum(sum,part.amount)},
                note=parts.firstOrNull{it.note.isNotBlank()}?.note.orEmpty())
        }
        return e.copy(category=mapped(e.category),splits=splits)
    }
    val revisedBills=if(change is CategoryChange.Delete)bills.map{b->if(b.categoryId==change.id)b.copy(categoryId=replacement)else b}else bills
    val revisedRefunds = if (change is CategoryChange.Delete) refunds.map {
        if (it.splitCategory == change.id) it.copy(splitCategory = requireNotNull(replacement)) else it
    } else refunds
    return copy(refunds=revisedRefunds,categories=nextCategories,defaultCategoryId=nextDefault,catalog=nextCatalog,bills=revisedBills,
        entries=entries.map(::row),planned=planned.map(::row),deleted=deleted.map{it.copy(entries=it.entries.map(::row))}).reconcileTrackers()
}
