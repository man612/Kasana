@file:kotlinx.serialization.UseSerializers(DateText::class)

package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.time.LocalDate
import java.time.YearMonth
import kotlin.math.abs

private val groupedIdr=Regex("""-?[0-9]{1,3}(?:[.][0-9]{3})+|-?[0-9]{1,3}(?:,[0-9]{3})+""")

internal sealed interface JournalSource {
    sealed interface Allocation: JournalSource
    data class Grid(val by:GridBy,val key:String?): Allocation
    data class Budget(val id: String): Allocation
    data class OutsideBudget(val plan:String,val category:String): Allocation
    data class Tracker(val id: String): JournalSource
    data class Import(val id: String): JournalSource
    data class Line(val tracker:String,val line:String?):JournalSource
}

internal enum class RecordDetail{
    Split,NoTags,NoNote,Reference,Link,Correction,Imported,Bill,Loan,OutsideWallet;
    fun matches(row:Entry)=when(this){
        Split->row.splits.isNotEmpty()
        NoTags->row.tagIds.isEmpty()
        NoNote->row.note.isBlank()
        Reference->!row.reference.isNullOrBlank()
        Link->!row.url.isNullOrBlank()
        Correction->row.balanceAdjustment
        OutsideWallet->row.outsideWallet
        Imported->row.csvOrigin!=null
        Bill,Loan->true // Resolve against the current book in collectJournal.
    }
}
@kotlinx.serialization.Serializable
internal data class JournalFilter(
    val accountId: String? = null, val categoryId: String? = null,
    val payeeId: String? = null, val tagId: String? = null, val kind: Kind? = null,
    val monthOnly: Boolean = false, val payment: String? = null, val noPayee: Boolean = false,
    val from: LocalDate? = null, val until: LocalDate? = null,
    val minimum: Long? = null, val maximum: Long? = null,
    val refundsOnly: Boolean = false, val cashOnly: Boolean = false,
    val window: JournalWindow? = null,
    @kotlinx.serialization.Transient val source: JournalSource? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val detail:RecordDetail?=null
) {
    val active get() = this != JournalFilter()
    val valid get() = (window==null || (!monthOnly && from==null && until==null)) && (minimum == null || minimum >= 0) && (maximum == null || maximum >= 0) &&
        (minimum == null || maximum == null || minimum <= maximum) &&
        (from == null || until == null || from <= until) && (!monthOnly || (from == null && until == null)) &&
        (!noPayee || payeeId == null) && (payment == null || payment in payments) &&
        (!cashOnly || kind != Kind.Transfer) && ((source !is JournalSource.Allocation && source !is JournalSource.Line) || categoryId == null)

    fun accepts(entry: Entry, month: YearMonth): Boolean =
        detail?.matches(entry)!=false && (accountId == null || entry.account.id == accountId) &&
        (categoryId == null || entry.categoryAllocations().any { it.first.id == categoryId }) &&
        (payeeId == null || entry.payeeId == payeeId) && (!noPayee || entry.payeeId == null) &&
        (tagId == null || tagId in entry.tagIds) && (payment == null || payment == entry.payment) &&
        (minimum == null || abs(entry.signed) >= minimum) && (maximum == null || abs(entry.signed) <= maximum) &&
        (from == null || entry.date >= from) && (until == null || entry.date <= until) &&
        (!monthOnly || YearMonth.from(entry.date) == month) &&
        (kind == null || when (kind) {
            Kind.Transfer -> entry.isTransfer
            Kind.Income -> entry.isCashFlow && entry.signed > 0
            Kind.Expense -> entry.isCashFlow && entry.signed < 0
        })
}

internal data class JournalQuery(val text:String, val filters:JournalFilter, val month:YearMonth)
internal fun Session.journalQuery(book:Ledger) =
    JournalQuery(filter,filters,book.months[offset.coerceIn(book.months.indices)].month)

// One read-only return, scoped to this exact book. Do not retain a Session or
// restore old balances, permissions, confirmation flags or pending writes.
internal data class ReportOrigin(val owner:java.lang.ref.WeakReference<Ledger>,val tab:Tab,
    val panel:Panel?,val report:ReportKind,val offset:Int,val directory:Panel?,
    val text:String,val filters:JournalFilter,val choices:Map<String,Any?> = emptyMap(),
    val account:String?=null,val accountGroup:String?=null,val goal:String?=null,
    val entity:String?=null,val line:String?=null,val csvBatch:String?=null,
    val history:String?=null,val scheduled:Boolean=false){
    fun title(s:Style) = when(panel){
        null -> s("Akun","Accounts")
        Panel.Report -> s.reportName(report)
        Panel.Trend -> s.reportName(ReportKind.Trends)
        else -> s.title(panel)
    }
    fun valid(s:Session)=s.ledger!=null && owner.get()===s.ledger && s.tab==Tab.Journal
    fun returnTo(s:Session):Session{
        if(!valid(s) || !s.sectionReady() || s.panel!=null)return s
        return s.copy(tab=tab,panel=panel,offset=offset,report=report,directoryReturn=directory,
            filter=text,filters=filters,reportReturn=null,
            selectedAccountId=account,groupReturnId=accountGroup,accountGoalId=goal,
            selectedEntityId=entity,selectedBudgetLineId=line,selectedCsvBatchId=csvBatch,
            historyPlanId=history,fromSchedule=scheduled)
    }
}

internal fun Session.openJournal(criteria: JournalFilter):Session {
    // Keep only stable identifiers for read-only origins. Never capture a draft or a book.
    val canReturn=when(panel){
        null -> tab==Tab.Accounts
        Panel.Report,Panel.Trend,Panel.AccountDetail,Panel.BudgetLineDetail,Panel.PayeeDetail,
        Panel.CategoryDetail,Panel.TagDetail,Panel.CsvBatchDetail,Panel.TrackerDetail,Panel.Budget,Panel.Planned -> true
        else -> false
    }
    val source=if(ledger!=null && canReturn)
        ReportOrigin(java.lang.ref.WeakReference(ledger),tab,panel,report,offset,
            directoryReturn,filter,filters,account=selectedAccountId,accountGroup=groupReturnId,
            goal=accountGoalId,entity=selectedEntityId,line=selectedBudgetLineId,csvBatch=selectedCsvBatchId,
            history=historyPlanId,scheduled=fromSchedule)
    else null
    return copy(tab=Tab.Journal,panel=null,filter="",filters=criteria,saved=false,
        directoryReturn=null,reportReturn=source,groupReturnId=null)
}

internal fun pivotFilter(axis: PivotAxis, key: String?): JournalFilter {
    val base = JournalFilter(monthOnly=true, cashOnly=true)
    return when(axis) {
        PivotAxis.Category -> base.copy(categoryId=requireNotNull(key))
        PivotAxis.Account -> base.copy(accountId=requireNotNull(key))
        PivotAxis.Payee -> base.copy(payeeId=key,noPayee=key==null)
        PivotAxis.Payment -> base.copy(payment=requireNotNull(key))
    }
}

internal data class JournalResult(
    val groups:Map<LocalDate,List<Entry>>, val contributions:Map<String,Long>,
    val income:Long, val expense:Long
) {
    val net get() = Math.subtractExact(income,expense)
    val count get() = contributions.size
    fun netOn(date: LocalDate): Long = groups[date].orEmpty().fold(0L) { sum, row ->
        checkedSum(sum, contributions.getValue(row.id))
    }
}

// Use the original entry for receipts, search and edits. Only the attributed
// amount contributes to a report. A transfer leg or adjustment moves a balance
// but never creates income or spending. A missing source must never widen a query.
internal fun Ledger.journalResult(query:JournalQuery):JournalResult =
    if(query.text.isBlank() && !query.filters.active) allJournalRows else collectJournal(query)

internal fun Ledger.collectJournal(query:JournalQuery):JournalResult {
    val raw=query.filters
    require(raw.valid)
    val f=raw.window?.let { raw.copy(window=null,from=it.start(asOf),until=asOf) } ?: raw
    val budget = when(val ref=f.source) {
        is JournalSource.Grid -> gridContributions(ref)
        is JournalSource.OutsideBudget -> outsideBudgetRows(ref)
        is JournalSource.Budget ->
            catalog.planForLine(ref.id)?.let { plan ->
                plan.lines.singleOrNull { it.id==ref.id }?.let { line ->
                    budgetAllocations(line,plan).associate { it.first.id to it.second }
                }
            }.orEmpty()
        else -> null
    }
    val line=(f.source as? JournalSource.Line)?.let{trackerContributions(it)}
    val related=when(f.detail){
        RecordDetail.Bill->bills.flatMap{b->b.periods.mapNotNull{it.transactionId}}.toSet()
        RecordDetail.Loan->{
            val accounts=catalog.loans.mapTo(hashSetOf()){it.id}
            val pairs=entries.filter{it.account.id in accounts && it.signed>0}.mapNotNull{it.transfer}.toSet()
            entries.filter{it.transfer in pairs}.mapTo(hashSetOf()){it.id}
        }
        else->null
    }
    val ids = when(val src=f.source) {
        is JournalSource.Line -> requireNotNull(line).keys
        is JournalSource.Import -> csvBatch(src.id)?.rowIds.orEmpty()
        is JournalSource.Tracker -> catalog.trackers.singleOrNull { it.id==src.id }
            ?.let { it.ruleLinks+it.manualLinks }.orEmpty()
        is JournalSource.Allocation -> requireNotNull(budget).keys
        null -> null
    }
    val term=query.text.trim()
    val bankMatches = if (term.isEmpty()) emptySet() else accounts.filter { it.matchesAccount(term) }.mapTo(hashSetOf()) { it.id }
    val payees = if(term.isEmpty()) emptySet() else catalog.payees.filter { p ->
        p.name.contains(term,true) || p.aliases.any { it.contains(term,true) }
    }.mapTo(hashSetOf()) { it.id }
    val tags = if(term.isEmpty()) emptySet() else catalog.tags.filter { it.name.contains(term,true) }.mapTo(hashSetOf()) { it.id }
    val digits=term.removePrefix("Rp").removePrefix("rp").trim()
    val number=digits.toLongOrNull() ?: if(groupedIdr.matches(digits))
        digits.replace(".","").replace(",","").toLongOrNull() else null
    fun matches(e:Entry) = term.isEmpty() || e.note.contains(term,true) ||
        e.account.id in bankMatches || e.category.name.contains(term,true) ||
        e.reference?.contains(term,true)==true || e.payeeId in payees || e.tagIds.any { it in tags } ||
        e.splits.any { it.category.name.contains(term,true) || it.note.contains(term,true) } ||
        (number!=null && (abs(e.signed)==number || e.signed==number))
    val amounts=linkedMapOf<String,Long>()
    var income=0L
    var expense=0L
    val all=journal.groups("")
    val unfiltered=!f.active && term.isEmpty()
    val selected=linkedMapOf<LocalDate,List<Entry>>()
    for ((day,rows) in all) {
        // Discard whole days before running per-entry search and split allocation.
        if (f.from != null && day < f.from || f.until != null && day > f.until ||
            f.monthOnly && YearMonth.from(day) != query.month) continue
        val visible=if (unfiltered) null else mutableListOf<Entry>()
        for (row in rows) {
            if (!unfiltered && ((ids!=null && row.id !in ids) || (related!=null && row.id !in related) || (f.refundsOnly && !refundIndex.linked(row.id)) ||
                !f.accepts(row,query.month) || !matches(row))) continue
            val net=refundIndex.net(row)
            val amount=when {
                !row.isCashFlow -> 0L
                budget!=null -> budget.getValue(row.id)
                line!=null -> line.getValue(row.id)
                f.categoryId==null -> net.signed
                else -> net.categoryAllocations().fold(0L) { sum,part ->
                    if(part.first.id==f.categoryId) checkedSum(sum,part.second) else sum
                }
            }
            if (f.cashOnly && amount==0L) continue
            amounts[row.id]=amount
            visible?.add(row)
            if(amount>0) income=checkedSum(income,amount)
            if(amount<0) expense=checkedSum(expense,Math.negateExact(amount))
        }
        if(!visible.isNullOrEmpty()) selected[day]=visible
    }
    return JournalResult(if(unfiltered) all else selected,amounts,income,expense)
}
