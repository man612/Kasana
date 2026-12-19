package id.lajur.lab

import java.util.UUID

internal enum class OptionalDraftField { Tags, Reference, Url }

internal fun Draft.hasOptionalValue(field:OptionalDraftField)=when(field){
    OptionalDraftField.Tags->tagIds.isNotEmpty()||heldCategoryTags.isNotEmpty()
    OptionalDraftField.Reference->!reference.isNullOrBlank()
    OptionalDraftField.Url->!url.isNullOrBlank()
}

internal fun Draft.withoutOptionalValue(field:OptionalDraftField):Draft=when(field){
    OptionalDraftField.Tags->copy(tagIds=emptySet(),autoCategoryTags=emptySet(),autoPayeeTags=emptySet(),heldCategoryTags=emptySet())
    OptionalDraftField.Reference->copy(reference=null)
    OptionalDraftField.Url->copy(url=null)
}

internal fun Session.requestOptionalRemoval(field:OptionalDraftField):Session{
    if(panel!=Panel.Editor||draft?.hasOptionalValue(field)!=true)return this
    return copy(panel=Panel.OptionalDraftRemove,pendingOptionalField=field)
}
internal fun Session.confirmOptionalRemoval():Session{
    if(panel!=Panel.OptionalDraftRemove)return this
    val field=pendingOptionalField?:return this
    val current=draft?:return this
    return copy(panel=Panel.Editor,draft=current.withoutOptionalValue(field),pendingOptionalField=null,saveFailed=false)
}

// Duplicate is a separate create draft, never a ledger write. Re-resolve
// accounts against the current manual picker, preserve direction and reset
// the synthetic time. Planned drafts must stay in the future in this lab.
internal fun Ledger.canDuplicateDraft(source:Draft):Boolean{
    if(manualAccounts().none{it.id==source.from.id})return false
    if(source.kind!=Kind.Transfer)return !source.category.protected
    val to=source.to?:return false
    return source.from.id!=to.id&&accounts.any{it.id==to.id}&&
        vehicle(to.id)==null&&loan(to.id)?.archived!=true&&!source.isPlanned
}
internal fun Ledger.duplicateDraft(source:Draft):Draft{
    require(canDuplicateDraft(source))
    val transfer=source.kind==Kind.Transfer
    return source.copy(key=UUID.randomUUID().toString(),editingId=null,
        from=manualAccounts().single{it.id==source.from.id},
        to=source.to?.takeIf{transfer}?.let{target->accounts.single{it.id==target.id}},
        date=if(source.isPlanned)asOf.plusDays(1)else asOf,time=asOfTime,
        payeeId=source.payeeId.takeUnless{transfer},reference=source.reference.takeUnless{transfer},
        url=source.url.takeUnless{transfer},splits=if(transfer)emptyList()else source.splits.map{it.copy(key=UUID.randomUUID().toString())},
        autoCategoryTags=emptySet(),autoPayeeTags=emptySet(),heldCategoryTags=emptySet(),categoryUserTouched=!transfer)
}
internal fun Ledger.canDuplicateReceipt(entry:Entry):Boolean {
    if(entry.balanceAdjustment||entry.outsideWallet||isLinkedLoanPayment(entry)||paymentLoan(entry)?.archived==true)return false
    val rows=if(entry.isPlanned)planned else entries
    if(entry !in rows)return false
    if(entry.transfer==null)return !entry.category.protected&&manualAccounts().any{it.id==entry.account.id}
    val pair=rows.filter{it.transfer==entry.transfer}
    if(pair.size!=2||entry.isPlanned)return false
    val from=pair.singleOrNull{it.signed<0}?.account?:return false
    val to=pair.singleOrNull{it.signed>0}?.account?:return false
    return from.id!=to.id&&manualAccounts().any{it.id==from.id}&&accounts.any{it.id==to.id}&&
        vehicle(to.id)==null&&loan(to.id)?.archived!=true
}

internal fun Session.requestDuplicate():Session {
    val l=ledger?:return this
    val allowed=when(panel){
        Panel.Receipt -> receipt?.let(l::canDuplicateReceipt)==true
        Panel.Editor -> draft?.takeIf{it.editingId!=null}?.let(l::canDuplicateDraft)==true &&
            receipt?.let(l::canDuplicateReceipt)==true
        else -> false
    }
    return if(allowed)copy(panel=Panel.Duplicate,duplicateOrigin=panel) else this
}
internal fun Session.confirmDuplicate():Session{
    if(panel!=Panel.Duplicate)return this
    val l=ledger?:return this
    val entry=receipt?.takeIf(l::canDuplicateReceipt)?:return this
    val source=when(duplicateOrigin){
        Panel.Receipt->runCatching{l.edit(entry)}.getOrNull()
        Panel.Editor->draft?.takeIf{it.editingId!=null}
        else->null
    }?:return this
    val next=runCatching{l.duplicateDraft(source)}.getOrNull()?:return this
    return copy(panel=Panel.Editor,draft=next,original=next,receipt=null,receiptOrigin=null,
        saved=false,saveFailed=false,createMore=false,appliedTemplateId=null,duplicateOrigin=null)
}
