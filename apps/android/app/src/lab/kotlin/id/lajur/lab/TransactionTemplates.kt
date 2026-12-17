package id.lajur.lab

import java.util.UUID

// A template has no journal ID, date, refund, split or attachment. It is metadata
// for new ordinary transactions, never a transaction, payment request or recurring rule.
@kotlinx.serialization.Serializable
internal data class TransactionTemplate(
    val id:String, val name:String, val kind:Kind, val accountId:String?,
    val amountDigits:String?, val categoryId:String?, val payeeId:String?,
    val tagIds:Set<String>, val payment:String?, val note:String
) {
    val amount:Long? get()=amountDigits?.takeIf{it.length in 1..12 && it.all{c->c in '0'..'9'}}?.toLongOrNull()
}
internal enum class TemplateIssue { Name, Duplicate, Limit, Amount, Reference, Invalid }
internal enum class TemplateField { Account, Category, Payee, Tags, Payment }
internal data class TemplateEdit(val original:TransactionTemplate, val value:TransactionTemplate=original,
    val fromCurrent:Boolean=false) {
    val dirty get()=value!=original
}

internal fun TransactionTemplate.referencesAvailable(ledger:Ledger):Boolean =
    (accountId==null || ledger.manualAccounts().any{it.id==accountId}) &&
        (categoryId==null || ledger.categories.any{it.id==categoryId&&!it.protected}) &&
        (payeeId==null || ledger.catalog.payee(payeeId)!=null) &&
        tagIds.all{id->ledger.catalog.tags.any{it.id==id}}

internal fun TransactionTemplate.issue(ledger:Ledger, templates:List<TransactionTemplate>):TemplateIssue? = when {
    name.trim().length !in 1..100 -> TemplateIssue.Name
    templates.any{it.id!=id&&it.name.equals(name.trim(),ignoreCase=true)} -> TemplateIssue.Duplicate
    templates.size>=100 && templates.none{it.id==id} -> TemplateIssue.Limit // bounded isolated lab
    amountDigits!=null && (accountId==null||amount==null) -> TemplateIssue.Amount
    !referencesAvailable(ledger) -> TemplateIssue.Reference
    kind==Kind.Transfer || note.trim().length>1000 || (payment!=null&&payment !in payments) -> TemplateIssue.Invalid
    else -> null
}
internal fun TransactionTemplate.normalized()=copy(name=name.trim(),note=note.trim(),amountDigits=amount?.toString())

internal fun Draft.templateVisible()=editingId==null&&kind!=Kind.Transfer
internal fun Draft.hasTemplateInput()=templateVisible() &&
    (digits.isNotBlank()||note.isNotBlank()||payeeId!=null||tagIds.isNotEmpty()||categoryUserTouched)

internal fun Draft.toTemplate(ledger:Ledger, base:TransactionTemplate?=null):TransactionTemplate {
    require(templateVisible())
    val account=from.id.takeIf{ledger.manualAccounts().any{a->a.id==it} && (base==null||base.accountId!=null)}
    return TransactionTemplate(base?.id?:UUID.randomUUID().toString(),
        base?.name?:note.trim().take(96),kind,account,
        digits.takeIf{it.isNotEmpty()&&account!=null&&(base==null||base.amountDigits!=null)},
        category.id.takeIf{categoryUserTouched&&!category.protected},payeeId,tagIds,payment,note)
}

// Unspecified account retains the existing eligible account; an unspecified amount
// becomes blank. Metadata cannot silently select a new account or send a transaction.
internal fun TransactionTemplate.applyTo(draft:Draft,ledger:Ledger):Draft {
    require(draft.templateVisible()&&issue(ledger,emptyList())==null)
    val account=if(accountId==null) ledger.manualAccounts().single{it.id==draft.from.id}
        else ledger.manualAccounts().single{it.id==accountId}
    val category=categoryId?.let{id->ledger.categories.single{it.id==id}}?:ledger.defaultCategory
    return draft.copy(kind=kind,from=account,to=null,digits=amountDigits.orEmpty(),category=category,
        payeeId=payeeId,tagIds=tagIds,payment=payment?:draft.payment,note=note,
        reference=null,url=null,splits=emptyList(),autoCategoryTags=emptySet(),
        autoPayeeTags=emptySet(),heldCategoryTags=emptySet(),categoryUserTouched=categoryId!=null)
    // Preserve the lab's explicitly selected date, time and planned status; never
    // reuse a date from a saved template. Existing Ledger.accepts is the save gate.
}

internal fun Session.openTemplates():Session =
    if(panel==Panel.Editor&&draft?.templateVisible()==true)copy(panel=Panel.Templates)else this

internal fun Session.startTemplateEdit(id:String?, fromCurrent:Boolean):Session {
    if(panel!=Panel.Templates)return this
    val d=draft?.takeIf{it.templateVisible()}?:return this
    val l=ledger?:return this
    val base=id?.let{key->templates.singleOrNull{it.id==key}?:return this}
    if(fromCurrent&&!d.hasTemplateInput())return this
    if(!fromCurrent&&base==null)return this
    if(fromCurrent&&base!=null&&base.id!=appliedTemplateId)return this
    val next=if(fromCurrent)d.toTemplate(l,base)else requireNotNull(base)
    return copy(panel=Panel.TemplateEditor,templateEdit=TemplateEdit(next,fromCurrent=fromCurrent),templateField=null)
}

internal fun Session.modifyTemplate(change:TransactionTemplate.()->TransactionTemplate):Session {
    if(panel !in setOf(Panel.TemplateEditor,Panel.TemplateField))return this
    val current=templateEdit?:return this
    return copy(templateEdit=current.copy(value=current.value.change()))
}
internal fun Session.storeTemplate():Session {
    if(panel!=Panel.TemplateEditor)return this
    val l=ledger?:return this
    val edit=templateEdit?:return this
    val value=edit.value
    if(value.issue(l,templates)!=null)return this
    val saved=value.normalized()
    return copy(templates=(templates.filterNot{it.id==saved.id}+saved).sortedBy{it.name.lowercase()},
        appliedTemplateId=if(edit.fromCurrent)saved.id else appliedTemplateId,
        panel=Panel.Templates,templateEdit=null,templateField=null)
}
internal fun Session.chooseTemplate(id:String,confirmed:Boolean=false):Session {
    if(panel!=(if(confirmed)Panel.TemplateApply else Panel.Templates))return this
    if(confirmed&&pendingTemplateId!=id)return this
    val l=ledger?:return this
    val d=draft?.takeIf{it.templateVisible()}?:return this
    val template=templates.singleOrNull{it.id==id}?:return this
    if(template.issue(l,templates)!=null)return this
    if(!confirmed&&(d.splits.isNotEmpty()||d.reference!=null||d.url!=null))
        return copy(panel=Panel.TemplateApply,pendingTemplateId=id)
    val applied=runCatching{template.applyTo(d,l)}.getOrNull()?:return this
    return copy(panel=Panel.Editor,draft=applied,appliedTemplateId=id,pendingTemplateId=null,saveFailed=false)
}
internal fun Session.deleteTemplate():Session {
    if(panel!=Panel.TemplateDelete)return this
    val id=templateEdit?.value?.id?:return this
    if(templates.none{it.id==id})return this
    return copy(templates=templates.filterNot{it.id==id},appliedTemplateId=appliedTemplateId?.takeUnless{it==id},
        panel=Panel.Templates,templateEdit=null,templateField=null)
}
internal fun Session.closeTemplateEdit()=copy(panel=Panel.Templates,templateEdit=null,templateField=null)
