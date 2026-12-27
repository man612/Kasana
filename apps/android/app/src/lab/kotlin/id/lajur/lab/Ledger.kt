@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import id.lajur.mobile.checkedSum
import id.lajur.mobile.parseLabAmount
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.OffsetDateTime
import java.time.ZoneId
import org.json.JSONArray
import org.json.JSONObject

// Lab only: positive, whole IDR API units. No conversion of DB cents or production writes.
@kotlinx.serialization.Serializable
internal data class Account(val id: String, val name: String, val color: String, val initials: String, val opening: Long, val openingDate: LocalDate? = null,
    val logoKey: String? = null, val cardStyle: String? = null)
@kotlinx.serialization.Serializable
internal data class Category(val id: String, val name: String, val color: String, val icon: String,
    val parentId: String? = null, val type: String = "custom",
    val defaultTagIds: Set<String> = emptySet(), val applyDefaultTagsOnAiCategorization: Boolean = false) {
    val protected get() = type == "internal" || icon.startsWith("arrow-swap")
}
@kotlinx.serialization.Serializable
internal data class Bill(
    val id:String,val name:String,val due:LocalDate?,val expectedAmount:Long?,
    val type:BillType,val frequency:BillFrequency,val direction:Kind,val active:Boolean,
    val start:LocalDate,val end:LocalDate?,val anchorDay:Int?,val accountId:String?,val categoryId:String?,
    val payeeId:String?=null,val tagIds:Set<String> = emptySet(),val notes:String="",val color:String="#467fe0",
    val maxOccurrences:Int?=null,val historicalPaid:Int=0,val historicalLinks:Int=0,val periods:List<BillPeriod> = emptyList(),
    val completed:Boolean=false,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val originalDue:LocalDate?=null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val stopped:Boolean=false
) {
    val amount get()=expectedAmount ?: 0L
}
@kotlinx.serialization.Serializable
internal data class Entry(
    val id: String, val date: LocalDate, val account: Account, val category: Category,
    val note: String, val signed: Long, val payment: String, val transfer: String?,
    val payeeId: String? = null, val tagIds: Set<String> = emptySet(),
    val reference: String? = null, val url: String? = null, val isPlanned: Boolean = false,
    val splits: List<SplitAllocation> = emptyList(), val time: LocalTime = LocalTime.NOON,
    val balanceAdjustment: Boolean = false,
    val importedForAutomation:Boolean=false,val automationCategoryProtected:Boolean=true,val csvOrigin:CsvOrigin?=null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val outsideWallet:Boolean=false
) {
    init {
        require(!outsideWallet || (transfer==null && !balanceAdjustment && !isPlanned &&
            splits.isEmpty() && !category.protected && signed!=0L))
    }
    // A pair ID is only present for an internal transfer. Reports include both kinds.
    val isTransfer get() = transfer != null || outsideWallet
    val isCashFlow get() = !isTransfer && !balanceAdjustment
}
internal enum class Kind { Expense, Income, Transfer }
internal data class Draft(
    val key: String, val kind: Kind = Kind.Expense, val digits: String = "", val note: String = "",
    val from: Account, val to: Account? = null, val category: Category, val payment: String = "bankTransfer",
    val date: LocalDate? = null, val isPlanned: Boolean = false, val payeeId: String? = null,
    val tagIds: Set<String> = emptySet(), val reference: String? = null, val editingId: String? = null,
    val url: String? = null, val splits: List<SplitDraft> = emptyList(), val time: LocalTime? = null,
    val autoCategoryTags: Set<String> = emptySet(), val autoPayeeTags:Set<String> = emptySet(),
    val heldCategoryTags:Set<String> = emptySet(), val categoryUserTouched:Boolean=false
) {
    val amount get() = parseLabAmount(digits)
    val valid get() = amount != null && (kind != Kind.Transfer || (to != null && to != from))
}
private fun List<Entry>.signedSum(initial: Long = 0L) = fold(initial) { value, entry -> checkedSum(value, entry.signed) }

internal data class DayPoint(val date: LocalDate, val value: Long)
internal data class MonthView(
    val month: YearMonth, val opening: Long, val points: List<DayPoint>, val entries: List<Entry>,
    private val reportRows: List<Entry> = entries
) {
    private val flows = reportRows.filter { it.isCashFlow }
    val income = flows.filter { it.signed > 0 }.signedSum()
    val expense = Math.negateExact(flows.filter { it.signed < 0 }.signedSum())
    val spending: List<Pair<Category, Long>> = run {
        // Keep first-seen order on ties without materializing a list per category.
        val totals = linkedMapOf<Category, Long>()
        for (row in flows) if (row.signed < 0) {
            for ((category, value) in row.categoryAllocations()) {
                totals[category] = checkedSum(totals[category] ?: 0L, value)
            }
        }
        totals.map { (category, value) -> category to Math.negateExact(value) }.sortedByDescending { it.second }
    }
    val closing get() = points.last().value
}
@kotlinx.serialization.Serializable
internal data class DeletedBatch(val entries: List<Entry>, val planned: Boolean)
internal data class Ledger(
    val asOf: LocalDate, val accounts: List<Account>, val categories: List<Category>,
    val entries: List<Entry>, val planned: List<Entry>, val bills: List<Bill>,
    val catalog: Catalog = Catalog(), val appliedDrafts: Set<String> = emptySet(),
    val deleted: List<DeletedBatch> = emptyList(), val asOfTime: LocalTime = LocalTime.of(18, 0),
    val defaultCategoryId: String = categories[2].id,
    val refunds: List<RefundShare> = emptyList()
) {
    val refundIndex = RefundIndex(entries, deleted, refunds)
    val journal = JournalIndex(entries)
    // Share the same day buckets between the chart and manual-entry checks.
    // No per-keystroke scan of a full journal on the UI thread.
    internal val postedByDay = journal.groups("")
    internal val plannedByDay = planned.groupBy { it.date }
    val allJournalRows by lazy { collectJournal(JournalQuery("",JournalFilter(),YearMonth.from(asOf))) }
    // Dashboard, account list and wallet request the same order. Keep the
    // derived list on this immutable revision so a copy never reuses old rows.
    val activeAccountsByName by lazy { orderAccounts(AccountSort.Name, archived = false) }
    // Derived only on demand. A ledger copy always owns a new index.
    val protections by lazy { EntryProtections(this) }
    val balances: Map<Account, Long> = run {
        val totals = accounts.associate { it.id to it.opening }.toMutableMap()
        for (row in entries) totals[row.account.id] = checkedSum(totals.getValue(row.account.id), row.signed)
        accounts.associateWith { totals.getValue(it.id) }
    }
    // Partition the journal once, then carry each closing balance into the next
    // month. Zero-activity months and records older than the window still count.
    val months: List<MonthView> = run {
        val first = YearMonth.from(asOf).minusMonths(11)
        val floor = first.atDay(1)
        val openingDates = accounts.groupBy { it.openingDate }
        val byMonth = entries.groupBy { YearMonth.from(it.date) }
        val initial = accounts.filter { it.openingDate == null || it.openingDate < floor }
            .fold(0L) { total, account -> checkedSum(total, account.opening) }
        var total = entries.filter { it.date < floor }.signedSum(initial)
        List(12) { index ->
            val month = first.plusMonths(index.toLong())
            val opening = total
            val rows = byMonth[month].orEmpty()
            val points = (1..minOf(asOf, month.atEndOfMonth()).dayOfMonth).map { d ->
                val day = month.atDay(d)
                for (account in openingDates[day].orEmpty()) total = checkedSum(total, account.opening)
                total = postedByDay[day].orEmpty().signedSum(total)
                DayPoint(day, total)
            }
            MonthView(month, opening, points, rows, if (refunds.isEmpty()) rows else rows.map(refundIndex::net))
        }.reversed()
    }
    val defaultCategory get() = categories.single { it.id == defaultCategoryId }
    fun begin(account: Account = manualAccounts().first()) = Draft(java.util.UUID.randomUUID().toString(), from = account, category = defaultCategory,
        payment = catalog.accounts[account.id]?.defaultPayment ?: "bankTransfer", date = asOf, time = asOfTime)

    fun createMore(previous: Draft) = begin().copy(kind = previous.kind, from = previous.from,
        to = previous.to.takeIf { previous.kind == Kind.Transfer }, payment = previous.payment,
        date = minOf(previous.date ?: asOf, asOf))

    fun accepts(draft: Draft): Boolean {
        return draft.valid && !refundIndex.linked(draft.editingId) && draftDateIssue(draft)==null && loanDraftAllowed(draft) &&
            (draft.kind == Kind.Transfer || !draft.category.protected) &&
            draft.from in accounts && draft.category in categories &&
            (draft.editingId == null || (entries + planned).any { it.id == draft.editingId && !it.balanceAdjustment && !it.outsideWallet }) &&
            (draft.kind != Kind.Transfer || draft.to in accounts) &&
            draft.payment in payments && draft.note.length <= 1000 &&
            (draft.payeeId == null || catalog.payee(draft.payeeId) != null) &&
            draft.tagIds.all { id -> catalog.tags.any { it.id == id } } && draft.validSplits(categories) &&
            (draft.reference?.length ?: 0) <= 255 && validLink(draft.url)
    }

    fun edit(entry: Entry): Draft {
        val all = entries + planned
        require(all.any { it.id == entry.id } && !entry.balanceAdjustment && !entry.outsideWallet)
        val source = if (entry.transfer != null) all.single { it.transfer == entry.transfer && it.signed < 0 } else entry
        val destination = if (source.transfer != null) all.single { it.transfer == source.transfer && it.signed > 0 }.account else null
        return begin().copy(kind = if (destination != null) Kind.Transfer else if (source.signed > 0) Kind.Income else Kind.Expense,
            digits = kotlin.math.abs(source.signed).toString(), note = source.note, from = source.account,
            to = destination, category = source.category, payment = source.payment, date = source.date,
            isPlanned = source.isPlanned, payeeId = source.payeeId, tagIds = source.tagIds,
            reference = source.reference, editingId = source.id, url = source.url, time = source.time,
            splits = source.splits.map { SplitDraft(category = it.category, digits = it.amount.toString(), note = it.note) })
    }

    fun erase(id: String): Ledger {
        val row = (entries + planned).single { it.id == id }
        fun retain(entry: Entry) = entry.id != row.id && (row.transfer == null || entry.transfer != row.transfer)
        return copy(entries = entries.filter(::retain), planned = planned.filter(::retain))
    }

    fun trash(id: String): Ledger {
        val row = (entries + planned).single { it.id == id }
        require(!(row.balanceAdjustment&&(loan(row.account.id)!=null||vehicle(row.account.id)!=null)))
        require(paymentLoan(row)?.archived!=true&&!isLinkedLoanPayment(row))
        val batch = (entries + planned).filter { it.id == id || (row.transfer != null && it.transfer == row.transfer) }
        val removed = batch.map { it.id }.toSet()
        return copy(entries = entries.filterNot { it.id in removed }, planned = planned.filterNot { it.id in removed },
            deleted = deleted + DeletedBatch(batch, row.isPlanned))
    }
    fun restore(batch: DeletedBatch): Ledger {
        require(batch in deleted && batch.entries.none { row -> (entries + planned).any { it.id == row.id } } && loanRestoreAllowed(batch.entries))
        return (if (batch.planned) copy(planned = (planned + batch.entries).sortedBy { it.date }, deleted = deleted - batch)
        else copy(entries = (entries + batch.entries).sortedByDescending { it.date }, deleted = deleted - batch)).reconcileTrackers()
    }

    // Both transfer legs are published together, or neither. A replay of the same draft is a no-op.
    fun simulate(draft: Draft): Ledger {
        val incomingId = draft.key + ":in"
        fun usesKey(row: Entry) = row.id == draft.key || row.id == incomingId
        if (draft.key in appliedDrafts || entries.any(::usesKey) || planned.any(::usesKey) ||
            deleted.any { batch -> batch.entries.any(::usesKey) }) return this
        require(accepts(draft))
        val prior = draft.editingId?.let { id -> (entries + planned).single { it.id == id } }
        val base = prior?.let { erase(it.id) } ?: this
        val value = requireNotNull(draft.amount)
        val pair = draft.kind == Kind.Transfer
        val category = if (pair) categories.single { it.icon == "arrow-swap-20-filled" } else draft.category
        val rootId = prior?.id ?: draft.key
        val transferId = if (pair) prior?.transfer ?: rootId else null
        val primary = Entry(rootId, draft.date ?: asOf, draft.from, category, draft.note.trim(),
            if (draft.kind == Kind.Income) value else -value, draft.payment, transferId,
            draft.payeeId.takeUnless { pair }, draft.tagIds, draft.reference?.trim()?.takeIf { it.isNotEmpty() },
            draft.url, draft.isPlanned, draft.splits.map {
                SplitAllocation(requireNotNull(it.category), requireNotNull(it.amount), it.note.trim())
            }, draft.time ?: asOfTime, importedForAutomation=false,automationCategoryProtected=true,csvOrigin=prior?.csvOrigin)
        val next = if (pair) {
            val target = requireNotNull(draft.to)
            require(target in accounts)
            val oldDestination = prior?.transfer?.let { id -> (entries + planned).firstOrNull { it.transfer == id && it.signed > 0 }?.id }
            val destinationId = oldDestination ?: rootId + ":in"
            // An edit keeps the original posting ID, not the fresh draft key.
            // A matching ID in trash is still reserved for a future restore.
            require(destinationId != rootId)
            fun conflicts(row: Entry) = row.id == destinationId || row.transfer == transferId
            require(base.entries.none(::conflicts) && base.planned.none(::conflicts) &&
                base.deleted.none { batch -> batch.entries.any(::conflicts) })
            listOf(primary, primary.copy(id = destinationId, account = target, signed = value))
        } else listOf(primary)
        // Stable date sort: new same-day rows retain insertion order and both transfer legs.
        return (if (draft.isPlanned) base.copy(planned = (next + base.planned).sortedBy { it.date },
            appliedDrafts = appliedDrafts + draft.key)
        else base.copy(entries = (next + base.entries).sortedByDescending { it.date },
            appliedDrafts = appliedDrafts + draft.key)).reconcileTrackers()
    }
}

internal fun validLink(value: String?): Boolean = value == null || (value.length <= 2048 &&
    runCatching { java.net.URI(value).let { it.scheme?.lowercase() in setOf("http", "https") && !it.host.isNullOrBlank() } }.getOrDefault(false))
internal val payments = listOf("bankTransfer", "qris", "cash")
private fun <T> JSONArray.read(map: (JSONObject) -> T) = List(length()) { map(getJSONObject(it)) }
private val zone = ZoneId.of("Asia/Jakarta")
private fun date(value: String) = OffsetDateTime.parse(value).atZoneSameInstant(zone).toLocalDate()
private fun time(value: String) = OffsetDateTime.parse(value).atZoneSameInstant(zone).toLocalTime()

internal fun parseLedger(text: String): Ledger {
    val json = JSONObject(text)
    val catalog = parseCatalog(json)
    val accountRows = json.getJSONArray("accounts")
    val accounts = accountRows.read {
        Account(it.getString("id"), it.getString("name"), it.getString("logoColor"),
            it.getString("logoInitials"), it.getLong("initialBalance"))
    }.associateBy { it.id }
    val details=json.getJSONObject("details")
    val categoryMetadata=details.getJSONArray("categoryMetadata").read{it}.associateBy{it.getString("id")}
    val categories = json.getJSONArray("categories").read {
        val meta=categoryMetadata.getValue(it.getString("id"))
        val tags=meta.getJSONArray("defaultTagIds")
        Category(it.getString("id"), it.getString("name"), it.getString("color"), it.getString("icon"),
            if(meta.isNull("parentId"))null else meta.getString("parentId"),meta.getString("type"),
            List(tags.length()){i->tags.getString(i)}.toSet(),meta.getBoolean("applyDefaultTagsOnAiCategorization"))
    }.associateBy { it.id }
    fun rows(key: String) = json.getJSONArray(key).read {
        val amount = it.getLong("amount")
        require(amount > 0)
        val signed = when (it.getString("transactionType")) {
            "income" -> amount
            "expense" -> -amount
            else -> error("Unknown direction")
        }
        val id = it.getString("id")
        val details = catalog.records[id]
        Entry(id, date(it.getString("time")), accounts.getValue(it.getString("accountId")),
            categories.getValue(it.getString("categoryId")), it.getString("note"), signed,
            it.getString("paymentType"), if (it.isNull("transferId")) null else it.getString("transferId"),
            details?.payeeId, details?.tagIds.orEmpty(), details?.reference, details?.url, key == "planned", time = time(it.getString("time")))
    }
    val bills = details.getJSONArray("subscriptionMetadata").read { row->
        fun opt(key:String)=if(row.isNull(key))null else row.getString(key)
        val tags=row.getJSONArray("tagIds")
        Bill(row.getString("id"),row.getString("name"),opt("dueDate")?.let(LocalDate::parse),
            if(row.isNull("expectedAmount"))null else row.getLong("expectedAmount"),
            BillType.entries.single{it.key==row.getString("type")},BillFrequency.entries.single{it.key==row.getString("frequency")},
            if(row.getString("transactionType")=="expense")Kind.Expense else Kind.Income,row.getBoolean("isActive"),
            LocalDate.parse(row.getString("startDate")),opt("endDate")?.let(LocalDate::parse),
            if(row.isNull("anchorDay"))null else row.getInt("anchorDay"),opt("accountId"),opt("categoryId"),opt("payeeId"),
            List(tags.length()){tags.getString(it)}.toSet(),opt("notes").orEmpty(),row.getString("logoColor"),
            if(row.isNull("maxOccurrences"))null else row.getInt("maxOccurrences"),row.getInt("paidPeriodsCount"),row.getInt("linkedTransactionsCount"))
    }.sortedWith(compareBy<Bill>{it.due==null}.thenBy{it.due})
    val ledger = Ledger(date(json.getString("asOf")), accounts.values.toList(), categories.values.toList(),
        rows("transactions"), rows("planned"), bills, catalog, asOfTime = time(json.getString("asOf")),
        defaultCategoryId=details.getString("defaultCategoryId"))
    require(ledger.accounts.size == 6 && ledger.entries.size == 572 && ledger.entries.distinctBy { it.id }.size == 572)
    if (catalog.records.isNotEmpty()) {
        require(catalog.records.keys == (ledger.entries + ledger.planned).map { it.id }.toSet())
        require(catalog.accounts.keys == ledger.accounts.map { it.id }.toSet())
        catalog.goals.forEach { require(ledger.goalValue(it) == it.initialValue) }
    }
    require(ledger.entries.all { it.date <= ledger.asOf } && ledger.planned.all { it.date > ledger.asOf })
    ledger.entries.filter { it.transfer != null }.groupBy { it.transfer }.values.forEach { legs ->
        require(legs.size == 2 && legs[0].account != legs[1].account && legs.signedSum() == 0L)
    }
    accountRows.read { require(ledger.balances.getValue(accounts.getValue(it.getString("id"))) == it.getLong("currentBalance")) }
    return ledger
}


// Built with the new immutable ledger on its existing worker. Blank/default journal
// reuses groups; searching no longer builds a temporary list for each transaction.
internal class JournalIndex(private val entries: List<Entry>) {
    private val defaultGroups = entries.groupBy { it.date }

    fun groups(filter: String): Map<LocalDate, List<Entry>> {
        val term = filter.trim()
        if (term.isEmpty()) return defaultGroups
        return entries.asSequence().filter {
            it.note.contains(term, true) || it.account.name.contains(term, true) || it.category.name.contains(term, true)
        }.groupBy { it.date }
    }
}
