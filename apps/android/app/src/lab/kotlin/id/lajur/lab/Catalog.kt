@file:kotlinx.serialization.UseSerializers(DateText::class, TimeText::class)

package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.time.LocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import org.json.JSONArray
import org.json.JSONObject

@kotlinx.serialization.Serializable
internal data class Payee(val id: String, val name: String, val color: String, val initials: String, val categoryId: String?,
    val aliases: Set<String> = emptySet(), val defaultTags: Set<String> = emptySet(),val categoryMode:PayeeCategoryMode=PayeeCategoryMode.Hint)
@kotlinx.serialization.Serializable
internal data class TxTag(val id: String, val name: String, val color: String,
    val description: String = "", val icon: String? = null)
@kotlinx.serialization.Serializable
internal data class RecordDetails(val payeeId: String?, val tagIds: Set<String>, val reference: String?, val url: String?)
@kotlinx.serialization.Serializable
internal data class TxGroup(val id: String, val name: String, val note: String, val transactionIds: Set<String>, val color: String? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val symbol:GroupSymbol=GroupSymbol.Layers)
@kotlinx.serialization.Serializable
internal data class BudgetLine(val id: String, val name: String, val categoryIds: Set<String>, val assigned: Long, val groupId:String?=null)
@kotlinx.serialization.Serializable
internal data class BudgetGroup(val id:String,val name:String,val order:Int)
@kotlinx.serialization.Serializable
internal data class BudgetPlan(val name: String, val start: LocalDate, val end: LocalDate, val lines: List<BudgetLine>,
    val id:String="session-budget",val groups:List<BudgetGroup> = emptyList())
@kotlinx.serialization.Serializable
internal data class GoalShare(val accountId: String, val percent: Int, val fraction: Int = 0,
    val fixedAmount: Long? = null, val fixedPosition: Int? = null) {
    val basisPoints get() = percent * 100 + fraction
    val percentText get() = java.math.BigDecimal.valueOf(basisPoints.toLong(), 2).stripTrailingZeros().toPlainString()
}
@kotlinx.serialization.Serializable
internal data class Goal(val id: String, val name: String, val target: Long, val due: LocalDate?, val color: String,
    val initialValue: Long, val shares: List<GoalShare>, val plannedMonthly: Long? = null,
    val status: GoalStatus = GoalStatus.Active, val holdDays: Int = 30)
@kotlinx.serialization.Serializable
internal data class Tracker(val id: String, val name: String, val start: LocalDate?, val end: LocalDate?,
    val limit: Long?, val categoryIds: Set<String>, val color: String,
    val kind:TrackerKind=TrackerKind.Spending,val status:TrackerStatus=TrackerStatus.Active,
    val tagIds:Set<String> = emptySet(),val rulesEnabled:Boolean=true,val rulesCleanup:Boolean=true,
    val ruleLinks:Set<String> = emptySet(),val manualLinks:Set<String> = emptySet(),val rejected:Set<String> = emptySet(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val lines:List<TrackerLine> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val archivePromptDismissed:Boolean=false)
@kotlinx.serialization.Serializable
internal data class AccountInfo(val kind: String, val creditLimit: Long, val defaultPayment: String? = null,
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val archived:Boolean=false)

@kotlinx.serialization.Serializable
internal data class Catalog(
    val accounts: Map<String, AccountInfo> = emptyMap(),
    val payees: List<Payee> = emptyList(),
    val tags: List<TxTag> = emptyList(),
    val records: Map<String, RecordDetails> = emptyMap(),
    val groups: List<TxGroup> = emptyList(),
    val budget: BudgetPlan? = null,
    val goals: List<Goal> = emptyList(),
    val trackers: List<Tracker> = emptyList(),
    val loans:List<LoanProfile> = emptyList(),
    val accountGroups:List<AccountGroup> = emptyList(),
    val vehicles:List<VehicleProfile> = emptyList(),
    val csvBatches:List<CsvBatch> = emptyList(),
    val automations:List<AutoRule> = emptyList(),val reconciliation:List<ReconcileEvent> = emptyList(),val portfolios:List<Portfolio> = emptyList(),
    val venturePlatforms:List<VenturePlatform> = emptyList(),val ventureDeals:List<VentureDeal> = emptyList(),
    val registerFingerprints:Set<String> = emptySet(),val payeeDetection:PayeeDetectionPrefs=PayeeDetectionPrefs(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val budgetHistory: List<BudgetPlan> = emptyList(),
    @OptIn(kotlinx.serialization.ExperimentalSerializationApi::class)
    @kotlinx.serialization.EncodeDefault(kotlinx.serialization.EncodeDefault.Mode.NEVER)
    val categoryOrder:List<String> = emptyList()
) {
    fun payee(id: String?) = payees.firstOrNull { it.id == id }
    fun tags(ids: Set<String>) = tags.filter { it.id in ids }
}

private fun JSONObject.optionalString(key: String): String? = if (isNull(key)) null else getString(key)
private fun JSONArray.strings() = List(length()) { getString(it) }.toSet()
private fun <T> JSONArray.mapRows(transform: (JSONObject) -> T) = List(length()) { transform(getJSONObject(it)) }

internal fun parseCatalog(root: JSONObject): Catalog {
    val details = root.optJSONObject("details") ?: return Catalog()
    require(details.getInt("schema") == 5)
    val accounts = details.getJSONArray("accounts").mapRows {
        it.getString("id") to AccountInfo(it.getString("accountCategory"), it.getLong("creditLimit"))
    }.toMap()
    val payees = details.getJSONArray("payees").mapRows {
        Payee(it.getString("id"), it.getString("name"), it.getString("logoColor"),
            it.getString("logoInitials"), it.optionalString("defaultCategoryId"),defaultTags=it.getJSONArray("defaultTagIds").strings())
    }
    val tags = details.getJSONArray("tags").mapRows {
        TxTag(it.getString("id"), it.getString("name"), it.getString("color"))
    }
    val records = details.getJSONArray("records").mapRows {
        it.getString("id") to RecordDetails(it.optionalString("payeeId"), it.getJSONArray("tagIds").strings(),
            it.optionalString("externalReference"), it.optionalString("externalUrl"))
    }.toMap()
    require(records.values.all { row ->
        (row.payeeId == null || payees.any { it.id == row.payeeId }) && row.tagIds.all { id -> tags.any { it.id == id } }
    })
    val groups = details.getJSONArray("groups").mapRows {
        TxGroup(it.getString("id"), it.getString("name"), it.getString("note"), it.getJSONArray("transactionIds").strings())
    }
    val b = details.getJSONObject("budget")
    val budget = BudgetPlan(b.getString("name"), LocalDate.parse(b.getString("start")), LocalDate.parse(b.getString("end")),
        b.getJSONArray("lines").mapRows {
            BudgetLine(it.getString("lineId"), it.getString("name"), it.getJSONArray("categoryIds").strings(), it.getLong("assigned"),it.optionalString("groupId"))
        },b.getString("id"),b.getJSONArray("groups").mapRows{BudgetGroup(it.getString("id"),it.getString("name"),it.getInt("sortOrder"))}.sortedBy{it.order})
    val goals = details.getJSONArray("goals").mapRows { row ->
        Goal(row.getString("id"), row.getString("name"), row.getLong("target"),
            row.optionalString("due")?.let(LocalDate::parse), row.getString("color"), row.getLong("current"),
            row.getJSONArray("shares").mapRows { GoalShare(it.getString("accountId"), it.getInt("percent")) },
            if(row.isNull("plannedMonthly"))null else row.getLong("plannedMonthly"),
            when(row.getString("status")){"active"->GoalStatus.Active;"paused"->GoalStatus.Paused;"archived"->GoalStatus.Archived;else->error("Invalid goal status")},
            row.getInt("holdDays"))
    }
    val trackers = details.getJSONArray("trackers").mapRows {
        Tracker(it.getString("id"), it.getString("name"),it.optionalString("startDate")?.let(LocalDate::parse),
            it.optionalString("endDate")?.let(LocalDate::parse),if(it.isNull("limitAmount"))null else it.getLong("limitAmount"),
            it.getJSONArray("categoryIds").strings(),it.getString("logoColor"),
            TrackerKind.entries.single{kind->kind.key==it.getString("limitKind")},
            TrackerStatus.entries.single{status->status.key==it.getString("status")},
            it.getJSONArray("tagIds").strings(),it.getBoolean("rulesEnabled"),it.getBoolean("rulesCleanup"),
            it.getJSONArray("ruleLinks").strings())
    }
    return Catalog(accounts, payees, tags, records, groups, budget, goals, trackers)
}

internal fun Ledger.netForCategories(ids: Set<String>, start: LocalDate, endInclusive: LocalDate): Long {
    val covered=categories.filter{it.id in ids || categoryAncestors(it.id).any{parent->parent in ids}}.map{it.id}.toSet()
    return entries.asSequence().filter { it.isCashFlow && it.date >= start && it.date <= endInclusive }
        .flatMap { refundIndex.net(it).categoryAllocations().asSequence() }
        .filter { it.first.id in covered }
        .fold(0L) { sum, part -> checkedSum(sum, part.second) }
}

// A category allocation belongs to its exact line or closest ancestor line;
// all ancestors do not count on competing budget lines.
internal fun Ledger.budgetNet(line:BudgetLine,plan:BudgetPlan):Long {
    return budgetAllocations(line,plan).fold(0L){sum,part->checkedSum(sum,part.second)}
}

internal fun Ledger.goalContribution(goal:Goal,share:GoalShare,at:Map<Account,Long> = balances):Long {
    val account = accounts.single { it.id == share.accountId }
    val available=checkedSum(at[account] ?: return 0L,-(catalog.accounts[account.id]?.creditLimit ?: 0L)).coerceAtLeast(0)
    val otherFixed=catalog.goals.filter{it.id!=goal.id && it.status!=GoalStatus.Archived}
        .flatMap{g->g.shares.filter{it.accountId==account.id && it.fixedAmount!=null}}
    val ahead=if(share.fixedAmount!=null)otherFixed.filter{(it.fixedPosition?:Int.MAX_VALUE)<(share.fixedPosition?:Int.MAX_VALUE)}else otherFixed
    val reserved=ahead.fold(0L){sum,it->checkedSum(sum,requireNotNull(it.fixedAmount))}
    val remainder=(available-reserved).coerceAtLeast(0)
    return share.fixedAmount?.let{minOf(it,remainder)} ?: BigDecimal.valueOf(remainder)
        .multiply(BigDecimal.valueOf(share.basisPoints.toLong()))
        .divide(BigDecimal.valueOf(10000), 0, RoundingMode.HALF_UP).longValueExact()
}
internal fun Ledger.goalValue(goal: Goal): Long = goal.shares.fold(0L) { sum, share ->
    checkedSum(sum,goalContribution(goal,share))
}
