package id.lajur.lab

import java.text.Normalizer
import java.util.Locale

internal enum class MetadataKind { Payee, Tag }
internal data class MetadataContext(val kind: MetadataKind, val origin: Panel, val id: String? = null, val seed: String = "")

internal sealed interface MetadataChange {
    data class SavePayee(val id: String, val name: String, val color: String, val initials: String, val categoryId: String?, val create: Boolean, val defaultTags:Set<String>?=null,val mode:PayeeCategoryMode?=null) : MetadataChange
    data class SaveTag(val id: String, val name: String, val color: String, val description: String, val icon: String?, val create: Boolean) : MetadataChange
    data class DeletePayee(val id: String) : MetadataChange
    data class DeleteTag(val id: String) : MetadataChange
    data class MergePayee(val source: String, val target: String) : MetadataChange
    data class AddAlias(val id: String, val value: String) : MetadataChange
    data class DeleteAlias(val id: String, val value: String) : MetadataChange
}
internal enum class MetadataIssue { Invalid, Duplicate, Protected, Missing }
internal class MetadataFailure(val issue: MetadataIssue) : IllegalArgumentException(issue.name)

internal fun normalizePayeeName(value: String): String =
    Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
        .replace(Regex("[\\u0300-\\u036f]"), "")
        .replace(Regex("[^\\p{L}\\p{N}\\s]"), " ").replace(Regex("\\s+"), " ").trim()

internal fun coreTag(name: String): Boolean = name.trim().lowercase(Locale.forLanguageTag("id-ID")) in
    setOf("keinginan", "kebutuhan", "prioritas")

private fun checkMetadata(condition: Boolean, issue: MetadataIssue = MetadataIssue.Invalid) {
    if (!condition) throw MetadataFailure(issue)
}
private fun validColor(value: String) = Regex("^#[0-9A-Fa-f]{6}$").matches(value)
private fun Payee.names() = (aliases + name).map(::normalizePayeeName).toSet()

// Metadata writes never mutate financial amounts, dates, account identity, or split allocations.
// Include planned and trash rows: restoring a deleted transaction cannot revive a deleted foreign key.
// The immutable result is published atomically, including the pre-existing transaction undo snapshot.
internal fun Ledger.changeMetadata(change: MetadataChange): Ledger {
    val old = catalog
    var next = old
    var mapPayee: (String?) -> String? = { it }
    var mapTags: (Set<String>) -> Set<String> = { it }
    fun payee(id: String) = old.payee(id) ?: throw MetadataFailure(MetadataIssue.Missing)
    fun tag(id: String) = old.tags.firstOrNull { it.id == id } ?: throw MetadataFailure(MetadataIssue.Missing)
    fun Ledger.uniquePayee(value: String, except: String) {
        val normalized = normalizePayeeName(value)
        checkMetadata(normalized.isNotEmpty())
        checkMetadata(catalog.payees.none { it.id != except && normalized in it.names() }, MetadataIssue.Duplicate)
    }
    when (change) {
        is MetadataChange.SavePayee -> {
            val name = change.name.trim()
            checkMetadata(name.length in 1..200 && validColor(change.color) && change.initials.length <= 8)
            checkMetadata(change.categoryId == null || categories.any { it.id == change.categoryId && !it.protected })
            checkMetadata(change.defaultTags==null||change.defaultTags.all { id->old.tags.any{it.id==id} })
            uniquePayee(name, change.id)
            val previous = old.payee(change.id)
            checkMetadata(if (change.create) previous == null else previous != null, MetadataIssue.Missing)
            val aliases = previous?.aliases.orEmpty().toMutableSet()
            if (previous != null && normalizePayeeName(previous.name) != normalizePayeeName(name)) aliases += previous.name
            val current = Payee(change.id, name, change.color.lowercase(), change.initials.ifBlank { name.take(2).uppercase() },
                change.categoryId, aliases.filter { normalizePayeeName(it) != normalizePayeeName(name) }.toSet(),
                change.defaultTags ?: previous?.defaultTags.orEmpty(),change.mode?:previous?.categoryMode?:PayeeCategoryMode.Hint)
            next = old.copy(payees = if (previous == null) old.payees + current else old.payees.map { if (it.id == current.id) current else it })
        }
        is MetadataChange.SaveTag -> {
            val name = change.name.trim()
            checkMetadata(name.length in 1..100 && validColor(change.color) && change.description.length <= 500 && (change.icon?.length ?: 0) <= 50)
            val previous = old.tags.firstOrNull { it.id == change.id }
            checkMetadata(if (change.create) previous == null else previous != null, MetadataIssue.Missing)
            if (previous != null && coreTag(previous.name)) checkMetadata(name == previous.name, MetadataIssue.Protected)
            checkMetadata(old.tags.none { it.id != change.id && (it.name == name || (coreTag(it.name) && coreTag(name) && it.name.equals(name, true))) }, MetadataIssue.Duplicate)
            val current = TxTag(change.id, name, change.color.lowercase(), change.description.trim(), change.icon)
            next = old.copy(tags = if (previous == null) old.tags + current else old.tags.map { if (it.id == current.id) current else it })
        }
        is MetadataChange.DeletePayee -> {
            payee(change.id)
            next = old.copy(payees = old.payees.filterNot { it.id == change.id })
            mapPayee = { if (it == change.id) null else it }
        }
        is MetadataChange.DeleteTag -> {
            checkMetadata(!coreTag(tag(change.id).name), MetadataIssue.Protected)
            next = old.copy(tags = old.tags.filterNot { it.id == change.id },
                payees = old.payees.map { it.copy(defaultTags = it.defaultTags - change.id) })
            mapTags = { it - change.id }
        }
        is MetadataChange.MergePayee -> {
            checkMetadata(change.source != change.target)
            val source = payee(change.source)
            val target = payee(change.target)
            val normalized = target.names().toMutableSet()
            val aliases = target.aliases.toMutableSet()
            (listOf(source.name) + source.aliases).forEach { if (normalized.add(normalizePayeeName(it))) aliases += it }
            val merged = target.copy(aliases = aliases, defaultTags = target.defaultTags + source.defaultTags)
            next = old.copy(payees = old.payees.filterNot { it.id == source.id }.map { if (it.id == target.id) merged else it })
            mapPayee = { if (it == source.id) target.id else it }
        }
        is MetadataChange.AddAlias -> {
            val source = payee(change.id)
            val value = change.value.trim()
            checkMetadata(value.length in 1..500)
            uniquePayee(value, source.id)
            checkMetadata(normalizePayeeName(value) !in source.names(), MetadataIssue.Duplicate)
            next = old.copy(payees = old.payees.map { if (it.id == source.id) it.copy(aliases = it.aliases + value) else it })
        }
        is MetadataChange.DeleteAlias -> {
            val source = payee(change.id)
            checkMetadata(change.value in source.aliases, MetadataIssue.Missing)
            next = old.copy(payees = old.payees.map { if (it.id == source.id) it.copy(aliases = it.aliases - change.value) else it })
        }
    }
    val revisedCategories = if (change is MetadataChange.DeleteTag) categories.map {
        it.copy(defaultTagIds = it.defaultTagIds - change.id)
    } else categories
    val byCategory = revisedCategories.associateBy { it.id }
    fun remap(entry: Entry): Entry {
        val payee = mapPayee(entry.payeeId)
        val tags = mapTags(entry.tagIds)
        return entry.copy(payeeId = payee, tagIds = tags, category = byCategory.getValue(entry.category.id),
            splits = entry.splits.map { it.copy(category = byCategory.getValue(it.category.id)) })
    }
    val current = entries.map(::remap)
    val future = planned.map(::remap)
    // Keep fixture-derived lookup in sync with live rows, rather than retaining stale metadata.
    if(change is MetadataChange.DeleteTag)next=next.copy(trackers=next.trackers.map{tracker->
        val tags=tracker.tagIds-change.id
        tracker.copy(tagIds=tags,rulesEnabled=tracker.rulesEnabled&&(tracker.categoryIds.isNotEmpty()||tags.isNotEmpty()))
    })
    next = next.copy(records = (current + future).associate { it.id to RecordDetails(it.payeeId, it.tagIds, it.reference, it.url) })
    return copy(bills=bills.map{it.copy(payeeId=mapPayee(it.payeeId),tagIds=mapTags(it.tagIds))},categories = revisedCategories, entries = current, planned = future, deleted = deleted.map { it.copy(entries = it.entries.map(::remap)) }, catalog = next).reconcileTrackers()
}
