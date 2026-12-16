package id.lajur.lab

import id.lajur.mobile.checkedSum
import java.time.LocalDate
import java.math.BigDecimal
import java.math.RoundingMode
import org.json.JSONArray
import org.json.JSONObject

internal data class Payee(val id: String, val name: String, val color: String, val initials: String, val categoryId: String?,
    val aliases: Set<String> = emptySet(), val defaultTags: Set<String> = emptySet())
internal data class TxTag(val id: String, val name: String, val color: String,
    val description: String = "", val icon: String? = null)
internal data class RecordDetails(val payeeId: String?, val tagIds: Set<String>, val reference: String?, val url: String?)
internal data class TxGroup(val id: String, val name: String, val note: String, val transactionIds: Set<String>, val color: String? = null)
internal data class BudgetLine(val id: String, val name: String, val categoryIds: Set<String>, val assigned: Long)
internal data class BudgetPlan(val name: String, val start: LocalDate, val end: LocalDate, val lines: List<BudgetLine>)
internal data class GoalShare(val accountId: String, val percent: Int)
internal data class Goal(val id: String, val name: String, val target: Long, val due: LocalDate, val color: String,
    val initialValue: Long, val shares: List<GoalShare>)
internal data class Tracker(val id: String, val name: String, val start: LocalDate, val end: LocalDate,
    val limit: Long, val categoryIds: Set<String>, val color: String)
internal data class AccountInfo(val kind: String, val creditLimit: Long, val defaultPayment: String? = null)

internal data class Catalog(
    val accounts: Map<String, AccountInfo> = emptyMap(),
    val payees: List<Payee> = emptyList(),
    val tags: List<TxTag> = emptyList(),
    val records: Map<String, RecordDetails> = emptyMap(),
    val groups: List<TxGroup> = emptyList(),
    val budget: BudgetPlan? = null,
    val goals: List<Goal> = emptyList(),
    val trackers: List<Tracker> = emptyList()
) {
    fun payee(id: String?) = payees.firstOrNull { it.id == id }
    fun tags(ids: Set<String>) = tags.filter { it.id in ids }
}

private fun JSONObject.optionalString(key: String): String? = if (isNull(key)) null else getString(key)
private fun JSONArray.strings() = List(length()) { getString(it) }.toSet()
private fun <T> JSONArray.mapRows(transform: (JSONObject) -> T) = List(length()) { transform(getJSONObject(it)) }

internal fun parseCatalog(root: JSONObject): Catalog {
    val details = root.optJSONObject("details") ?: return Catalog()
    require(details.getInt("schema") == 1)
    val accounts = details.getJSONArray("accounts").mapRows {
        it.getString("id") to AccountInfo(it.getString("accountCategory"), it.getLong("creditLimit"))
    }.toMap()
    val payees = details.getJSONArray("payees").mapRows {
        Payee(it.getString("id"), it.getString("name"), it.getString("logoColor"),
            it.getString("logoInitials"), it.optionalString("defaultCategoryId"))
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
            BudgetLine(it.getString("lineId"), it.getString("name"), it.getJSONArray("categoryIds").strings(), it.getLong("assigned"))
        })
    val goals = details.getJSONArray("goals").mapRows { row ->
        Goal(row.getString("id"), row.getString("name"), row.getLong("target"),
            LocalDate.parse(row.getString("due")), row.getString("color"), row.getLong("current"),
            row.getJSONArray("shares").mapRows { GoalShare(it.getString("accountId"), it.getInt("percent")) })
    }
    val trackers = details.getJSONArray("trackers").mapRows {
        Tracker(it.getString("id"), it.getString("name"), LocalDate.parse(it.getString("startDate")),
            LocalDate.parse(it.getString("endDate")), it.getLong("limitAmount"),
            it.getJSONArray("categoryIds").strings(), it.getString("logoColor"))
    }
    return Catalog(accounts, payees, tags, records, groups, budget, goals, trackers)
}

internal fun Ledger.netForCategories(ids: Set<String>, start: LocalDate, endInclusive: LocalDate): Long {
    val covered=categories.filter{it.id in ids || categoryAncestors(it.id).any{parent->parent in ids}}.map{it.id}.toSet()
    return entries.asSequence().filter { it.isCashFlow && it.date >= start && it.date <= endInclusive }
        .flatMap { it.categoryAllocations().asSequence() }
        .filter { it.first.id in covered }
        .fold(0L) { sum, part -> checkedSum(sum, part.second) }
}

// A category allocation belongs to its exact line or closest ancestor line;
// all ancestors do not count on competing budget lines.
internal fun Ledger.budgetNet(line:BudgetLine,plan:BudgetPlan):Long {
    val holders=plan.lines.flatMap{row->row.categoryIds.map{it to row.id}}.toMap()
    val covered=categories.filter{c->(listOf(c.id)+categoryAncestors(c.id)).firstNotNullOfOrNull{holders[it]}==line.id}.map{it.id}.toSet()
    return entries.asSequence().filter{it.isCashFlow && it.date>=plan.start && it.date<plan.end}
        .flatMap{it.categoryAllocations().asSequence()}
        .filter{it.first.id in covered}
        .fold(0L){sum,part->checkedSum(sum,part.second)}
}

internal fun Ledger.goalValue(goal: Goal): Long = goal.shares.fold(0L) { sum, share ->
    val account = accounts.single { it.id == share.accountId }
    // Percent products are exact decimal IDR under this fixture's integer share contract.
    // Do not silently round fractional currency; scope this preview to whole IDR.
    val amount = BigDecimal.valueOf(balances.getValue(account).coerceAtLeast(0))
        .multiply(BigDecimal.valueOf(share.percent.toLong()))
        .divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP).longValueExact()
    checkedSum(sum, amount)
}
