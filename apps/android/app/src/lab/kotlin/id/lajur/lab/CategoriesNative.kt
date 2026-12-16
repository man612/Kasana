package id.lajur.lab

import id.lajur.mobile.checkedSum

internal enum class CategoryIssue { Invalid, Missing, Protected, Hierarchy, Replacement, Planning }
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
    fun visit(parent:String?) {
        categories.filter{it.parentId==parent}.sortedBy{it.name.lowercase()}.forEach{c->result.add(c);visit(c.id)}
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
        catalog.trackers.any{id in it.categoryIds}

internal fun Draft.chooseCategory(next:Category):Draft {
    // Match scoped web auto-tag semantics: the previous source only retracts
    // tags it actually added; pre-existing/manual tags remain manual.
    val manual=tagIds-autoCategoryTags
    return copy(category=next,tagIds=manual+next.defaultTagIds,autoCategoryTags=next.defaultTagIds-manual)
}

internal fun Ledger.changeCategory(change:CategoryChange):Ledger {
    var nextCategories=categories
    var nextCatalog=catalog
    var nextDefault=defaultCategoryId
    val old=categories.firstOrNull{it.id==change.id}
    var replacement:String?=null
    when(change) {
        is CategoryChange.Save -> {
            ensureCategory((old==null)==change.create,CategoryIssue.Invalid)
            ensureCategory(old?.protected!=true,CategoryIssue.Protected)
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
            nextCatalog=catalog.copy(payees=catalog.payees.map{if(it.categoryId==change.id)it.copy(categoryId=null)else it},
                trackers=catalog.trackers.map{it.copy(categoryIds=mapped(it.categoryIds))},budget=revisedBudget)
            nextCategories=categories.filterNot{it.id==change.id}
        }
    }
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
    return copy(categories=nextCategories,defaultCategoryId=nextDefault,catalog=nextCatalog,
        entries=entries.map(::row),planned=planned.map(::row),deleted=deleted.map{it.copy(entries=it.entries.map(::row))}).reconcileTrackers()
}
