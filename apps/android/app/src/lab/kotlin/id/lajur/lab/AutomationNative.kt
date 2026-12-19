package id.lajur.lab

import java.util.Locale

// Whole-IDR fixture contract. No remote providers, currency conversion or server writes.
internal enum class AutoField { Note, Merchant, Payee, Amount, Direction, Account, AccountGroup, Day }
internal enum class AutoOp { Contains, NotContains, Starts, Ends, Equals, Empty, In, NotIn, AtLeast, AtMost, Between }
internal enum class AutoActionKind { Category, Tags, Payee, Note }
internal enum class AutoNoteMode { Replace, Append, Prepend }
internal fun AutoField.operators():List<AutoOp> = when(this) {
    AutoField.Note,AutoField.Merchant -> listOf(AutoOp.Contains,AutoOp.NotContains,AutoOp.Starts,AutoOp.Ends,AutoOp.Equals,AutoOp.Empty)
    AutoField.Payee,AutoField.Account,AutoField.AccountGroup -> listOf(AutoOp.In,AutoOp.NotIn)
    AutoField.Amount -> listOf(AutoOp.AtLeast,AutoOp.AtMost,AutoOp.Between,AutoOp.Equals)
    AutoField.Direction -> listOf(AutoOp.Equals)
    AutoField.Day -> listOf(AutoOp.Between)
}
@kotlinx.serialization.Serializable
internal data class AutoCondition(val field:AutoField=AutoField.Note,val op:AutoOp=AutoOp.Contains,
    val text:String="",val ids:Set<String> = emptySet(),val lower:String="",val upper:String="",val direction:Kind=Kind.Expense) {
    val keywords get()=text.split(',').map{it.trim()}.filter{it.isNotEmpty()}
}
internal fun conditionFor(field:AutoField)=AutoCondition(field,field.operators().first(),lower=if(field==AutoField.Day)"1" else "",upper=if(field==AutoField.Day)"31" else "")
@kotlinx.serialization.Serializable
internal data class AutoAction(val kind:AutoActionKind=AutoActionKind.Category,val ids:Set<String> = emptySet(),
    val note:String="",val mode:AutoNoteMode=AutoNoteMode.Replace)
@kotlinx.serialization.Serializable
internal data class AutoRule(val id:String,val name:String="",val enabled:Boolean=true,val all:Boolean=true,
    val conditions:List<AutoCondition> = listOf(AutoCondition()),val actions:List<AutoAction> = listOf(AutoAction()),
    val matchCount:Int=0,val paused:Boolean=false)
// Ephemeral. Keep the exact local book that produced the proposed rows.
// A replaced ledger (including changed rules or referenced tags) needs a new review.
internal class HistoryReview(val source: Ledger, val ruleId: String, val proposed: Map<String, Entry>)
internal data class AutoPreview(val matches:List<Entry>,val scanned:Int,val settled:Int,
    val review: HistoryReview? = null, val hidden: Int = 0)
internal data class AutoResult(val ledger:Ledger,val applied:Int,val skipped:Int)

private fun Ledger.refIds(field:AutoField):Set<String> = when(field){
    AutoField.Payee -> catalog.payees.map{it.id}.toSet()
    AutoField.Account -> accounts.map{it.id}.toSet()
    AutoField.AccountGroup -> catalog.accountGroups.map{it.id}.toSet()
    else -> emptySet()
}
private fun Ledger.actionIds(kind:AutoActionKind):Set<String> = when(kind){
    AutoActionKind.Category -> categories.filterNot{it.protected}.map{it.id}.toSet()
    AutoActionKind.Tags -> catalog.tags.map{it.id}.toSet()
    AutoActionKind.Payee -> catalog.payees.map{it.id}.toSet()
    AutoActionKind.Note -> emptySet()
}
private fun AutoCondition.bounds(max:Long):Boolean {
    val lo=lower.toLongOrNull()
    val hi=upper.toLongOrNull()
    val digits = if (field == AutoField.Day) 2 else 12
    if (op != AutoOp.AtMost && !lower.wholeInput(digits)) return false
    if (op in listOf(AutoOp.AtMost, AutoOp.Between) && !upper.wholeInput(digits)) return false
    val minimum=if(field==AutoField.Day)1L else 0L
    return when(op){
        AutoOp.Between -> lo!=null&&hi!=null&&lo in minimum..max&&hi in lo..max
        AutoOp.AtMost -> hi!=null&&hi in minimum..max
        else -> lo!=null&&lo in minimum..max
    }
}
internal fun Ledger.validCondition(c:AutoCondition):Boolean {
    if(c.op !in c.field.operators())return false
    return when(c.field){
        AutoField.Note,AutoField.Merchant -> c.op==AutoOp.Empty || c.keywords.size in 1..20 && c.keywords.all{it.length<=64}
        AutoField.Payee,AutoField.Account,AutoField.AccountGroup -> c.ids.size in 1..20 && refIds(c.field).containsAll(c.ids)
        AutoField.Amount -> c.bounds(ACCOUNT_INPUT_LIMIT)
        AutoField.Direction -> c.direction!=Kind.Transfer
        AutoField.Day -> c.bounds(31)
    }
}
internal fun Ledger.validAction(a:AutoAction):Boolean=when(a.kind){
    AutoActionKind.Note -> a.note.trim().length in 1..200
    AutoActionKind.Tags -> a.ids.size in 1..20&&actionIds(a.kind).containsAll(a.ids)
    else -> a.ids.size==1&&actionIds(a.kind).containsAll(a.ids)
}
internal fun Ledger.validRule(r:AutoRule):Boolean =
    r.id.isNotBlank()&&r.name.trim().length in 1..120&&r.conditions.size in 1..10&&
    r.conditions.count{it.field==AutoField.Direction}<=1&&r.conditions.all{validCondition(it)}&&
    r.actions.size in 1..4&&r.actions.map{it.kind}.distinct().size==r.actions.size&&r.actions.all{validAction(it)}
internal fun Ledger.rule(id:String?)=catalog.automations.firstOrNull{it.id==id}
internal fun Ledger.saveRule(r:AutoRule):Ledger {
    require(validRule(r))
    val old=rule(r.id)
    require(old!=null||catalog.automations.size<100)
    val saved=r.copy(name=r.name.trim(),paused=false,matchCount=old?.matchCount?:0)
    val rules=if(old==null)catalog.automations+saved else catalog.automations.map{if(it.id==r.id)saved else it}
    return copy(catalog=catalog.copy(automations=rules))
}
internal fun Ledger.removeRule(id:String):Ledger {
    require(rule(id)!=null)
    return copy(catalog=catalog.copy(automations=catalog.automations.filterNot{it.id==id}))
}
internal fun Ledger.moveRule(id:String,delta:Int):Ledger {
    require(delta==1||delta== -1)
    val rules=catalog.automations.toMutableList()
    val index=rules.indexOfFirst{it.id==id}
    require(index>=0&&index+delta in rules.indices)
    val moved=rules.removeAt(index);rules.add(index+delta,moved)
    return copy(catalog=catalog.copy(automations=rules))
}
internal fun Ledger.pauseInvalidRules():Ledger {
    val revised=catalog.automations.map{if(!validRule(it))it.copy(enabled=false,paused=true)else it}
    return if(revised==catalog.automations)this else copy(catalog=catalog.copy(automations=revised))
}
internal fun Ledger.automationEligible(e:Entry):Boolean =
    e.importedForAutomation && protections.ordinary(e)
private fun AutoCondition.matchesText(value:String):Boolean {
    val hay=value.lowercase(Locale.ROOT)
    val words=keywords.map{it.lowercase(Locale.ROOT)}
    return when(op){
        AutoOp.Contains -> words.any{hay.contains(it)}
        AutoOp.NotContains -> words.none{hay.contains(it)}
        AutoOp.Starts -> words.any{hay.startsWith(it)}
        AutoOp.Ends -> words.any{hay.endsWith(it)}
        AutoOp.Equals -> words.any{hay==it}
        AutoOp.Empty -> hay.isBlank()
        else -> false
    }
}
private fun AutoCondition.matchesIds(actual:Set<String>)=when(op){
    AutoOp.In -> actual.any{it in ids}
    AutoOp.NotIn -> actual.none{it in ids}
    else -> false
}
private fun AutoCondition.matchesNumber(value:Long):Boolean {
    val lo=lower.toLongOrNull();val hi=upper.toLongOrNull()
    return when(op){
        AutoOp.AtLeast -> lo!=null&&value>=lo
        AutoOp.AtMost -> hi!=null&&value<=hi
        AutoOp.Between -> lo!=null&&hi!=null&&value in lo..hi
        AutoOp.Equals -> lo!=null&&value==lo
        else -> false
    }
}
internal fun Ledger.matchesRule(e:Entry,r:AutoRule):Boolean {
    if(!automationEligible(e)||r.conditions.isEmpty()||!r.conditions.all{validCondition(it)})return false
    return matchesValidated(e,r)
}
internal fun Ledger.matchesValidated(e:Entry,r:AutoRule):Boolean {
    fun match(c:AutoCondition):Boolean=when(c.field){
        AutoField.Note,AutoField.Merchant -> c.matchesText(e.note) // provider merchant metadata not present in the lab
        AutoField.Payee -> c.matchesIds(setOfNotNull(e.payeeId))
        AutoField.Account -> c.matchesIds(setOf(e.account.id))
        AutoField.AccountGroup -> c.matchesIds(groupForAccount(e.account.id)?.let{accountGroupPath(it.id).map{g->g.id}.toSet()}.orEmpty())
        AutoField.Amount -> c.matchesNumber(kotlin.math.abs(e.signed))
        AutoField.Direction -> (e.signed>0)==(c.direction==Kind.Income)
        AutoField.Day -> c.matchesNumber(e.date.dayOfMonth.toLong())
    }
    return if(r.all)r.conditions.all(::match) else r.conditions.any(::match)
}
internal fun Ledger.applyRuleActions(e:Entry,r:AutoRule):Entry {
    var next=e
    for(a in r.actions){
        next=when(a.kind){
            AutoActionKind.Category -> if(next.automationCategoryProtected)next else next.copy(category=categories.single{it.id==a.ids.single()})
            AutoActionKind.Tags -> next.copy(tagIds=next.tagIds+a.ids)
            AutoActionKind.Payee -> next.copy(payeeId=a.ids.single())
            AutoActionKind.Note -> {
                val value=a.note.trim()
                val note=when(a.mode){
                    AutoNoteMode.Replace -> value
                    AutoNoteMode.Append -> if(next.note.endsWith(value))next.note else (next.note+" "+value).trim()
                    AutoNoteMode.Prepend -> if(next.note.startsWith(value))next.note else (value+" "+next.note).trim()
                }.take(1000)
                next.copy(note=note)
            }
        }
    }
    return next
}
internal fun Ledger.previewRule(r:AutoRule,history:Boolean=false):AutoPreview {
    require(r.conditions.isNotEmpty()&&r.conditions.all{validCondition(it)}&&r.conditions.count{it.field==AutoField.Direction}<=1)
    if(history)require(validRule(r))
    val eligible=entries.asSequence().filter{automationEligible(it)}.sortedWith(compareByDescending<Entry>{it.date}.thenByDescending{it.time}.thenByDescending{it.id})
        .take(if(history)5000 else 1000).toList()
    val matched=eligible.filter{matchesValidated(it,r)}
    val pending=if(history)matched.filter{applyRuleActions(it,r)!=it}else matched
    val visible=pending.take(if(history)500 else 5)
    val review=if(history)HistoryReview(this,r.id,visible.associate { it.id to applyRuleActions(it,r) }) else null
    return AutoPreview(visible,eligible.size,matched.size-pending.size,review,pending.size-visible.size)
}
internal fun Ledger.applyHistory(id:String,ids:Set<String>):AutoResult {
    val rule=requireNotNull(rule(id));require(validRule(rule));require(ids.size in 1..500)
    var applied=0
    val updated=entries.map{e->
        if(e.id in ids&&automationEligible(e)&&matchesValidated(e,rule)){
            val next=applyRuleActions(e,rule)
            if(next!=e)applied++
            next
        }else e
    }
    val next=if(applied==0)this else copy(entries=updated).reconcileTrackers()
    return AutoResult(next,applied,ids.size-applied)
}
// Apply first effective enabled rule only, after a bounded import is committed.
// A stale reference pauses the rule; a protected/no-op action falls through.
internal fun Ledger.applyLiveRules(newIds:Set<String>):Ledger {
    val base=pauseInvalidRules()
    if(newIds.isEmpty()||base.catalog.automations.none{it.enabled&&!it.paused})return base
    val hits=mutableMapOf<String,Int>()
    val updated=base.entries.map{e->
        if(e.id !in newIds||!base.automationEligible(e))return@map e
        for(rule in base.catalog.automations){
            if(rule.enabled&&!rule.paused&&base.matchesValidated(e,rule)){
                val next=base.applyRuleActions(e,rule)
                if(next!=e){hits[rule.id]=(hits[rule.id]?:0)+1;return@map next}
            }
        }
        e
    }
    if(hits.isEmpty())return base
    val rules=base.catalog.automations.map{r->r.copy(matchCount=Math.addExact(r.matchCount,hits[r.id]?:0))}
    return base.copy(entries=updated,catalog=base.catalog.copy(automations=rules)).reconcileTrackers()
}
