package id.lajur.lab

internal enum class PayeeCategoryMode{Enforce,Hint,Off}
@kotlinx.serialization.Serializable
internal data class PayeeDetectionPrefs(val description:Boolean=false,val ignored:Map<String,String> = emptyMap())
internal fun Ledger.detectExistingPayee(raw:String):Payee?{
    val name=normalizePayeeName(raw)
    if(name.isBlank()||name in catalog.payeeDetection.ignored)return null
    return catalog.payees.singleOrNull{p->normalizePayeeName(p.name)==name||p.aliases.any{normalizePayeeName(it)==name}}
}
internal fun Ledger.setPayeeDescription(enabled:Boolean)=copy(catalog=catalog.copy(payeeDetection=catalog.payeeDetection.copy(description=enabled)))
internal fun Ledger.ignorePayeeName(raw:String):Ledger{
    val cleaned=raw.trim();val normalized=normalizePayeeName(cleaned)
    require(cleaned.length in 1..200&&normalized.isNotBlank()&&normalized !in catalog.payeeDetection.ignored&&catalog.payeeDetection.ignored.size<500)
    // Ignore only future automatic matching. Unlike server force-delete, this
    // deliberately preserves existing manual payee records and history.
    return copy(catalog=catalog.copy(payeeDetection=catalog.payeeDetection.copy(ignored=catalog.payeeDetection.ignored+(normalized to cleaned))))
}
internal fun Ledger.unignorePayeeName(normalized:String):Ledger{
    require(normalized in catalog.payeeDetection.ignored)
    return copy(catalog=catalog.copy(payeeDetection=catalog.payeeDetection.copy(ignored=catalog.payeeDetection.ignored-normalized)))
}
internal fun Ledger.bulkPayeeCategoryMode(mode:PayeeCategoryMode)=copy(catalog=catalog.copy(payees=catalog.payees.map{it.copy(categoryMode=mode)}))
