package id.lajur.lab

// Named local objects only. No transaction notes, external links, credential
// fields or remote search. The index is scoped to the current ledger instance.
internal data class DirectoryHit(
    val route: FeatureRoute, val id: String, val title: String, val aliases: String = ""
) {
    val key get() = route.name + "-" + id
    fun matches(tokens: List<String>): Boolean {
        val haystack = "$title $aliases ${route.id} ${route.en}"
        return tokens.all { haystack.contains(it, true) }
    }
}

internal fun Ledger.directoryIndex(): List<DirectoryHit> = buildList {
    accounts.forEach {
        val route = when {
            loan(it.id) != null -> FeatureRoute.Loans
            vehicle(it.id) != null -> FeatureRoute.Inventory
            else -> FeatureRoute.AccountList
        }
        add(DirectoryHit(route, it.id, it.name, it.initials))
    }
    catalog.accountGroups.forEach { add(DirectoryHit(FeatureRoute.AccountGroups, it.id, it.name)) }
    catalog.portfolios.forEach { add(DirectoryHit(FeatureRoute.Investments, it.id, it.name)) }
    catalog.ventureDeals.forEach { add(DirectoryHit(FeatureRoute.Venture, it.id, it.name)) }
    catalog.groups.forEach { add(DirectoryHit(FeatureRoute.Groups, it.id, it.name)) }
    catalog.automations.forEach { add(DirectoryHit(FeatureRoute.Automations, it.id, it.name)) }
    catalog.budget?.lines?.forEach { add(DirectoryHit(FeatureRoute.Budget, it.id, it.name)) }
    catalog.goals.forEach { add(DirectoryHit(FeatureRoute.Goals, it.id, it.name)) }
    catalog.trackers.forEach { add(DirectoryHit(FeatureRoute.Trackers, it.id, it.name)) }
    bills.forEach { add(DirectoryHit(FeatureRoute.Subscriptions, it.id, it.name)) }
    orderedCategories().forEach { add(DirectoryHit(FeatureRoute.Categories, it.id, categoryPath(it.id))) }
    catalog.payees.forEach { add(DirectoryHit(FeatureRoute.Payees, it.id, it.name, it.aliases.joinToString(" "))) }
    catalog.tags.forEach { add(DirectoryHit(FeatureRoute.Tags, it.id, it.name)) }
}

internal fun Session.openDirectoryHit(expected: Ledger, hit: DirectoryHit): Session {
    if (panel != Panel.Directory || ledger !== expected || saving || draft != null || identityLab != null ||
        hit !in expected.directoryIndex()) return this
    val id = hit.id
    val base = copy(groupReturnId = null, feature = hit.route, saveFailed = false)
    val next = with(base) {
        when (hit.route) {
            FeatureRoute.AccountList -> copy(panel = Panel.AccountDetail, selectedAccountId = id)
            FeatureRoute.Loans -> copy(panel = Panel.LoanDetail, selectedLoanId = id, selectedLoanPaymentId = null, loanIssue = null)
            FeatureRoute.Inventory -> copy(panel = Panel.VehicleDetail, selectedVehicleId = id, vehicleIssue = null)
            FeatureRoute.Investments -> copy(panel = Panel.PortfolioDetail, portfolioId = id, portfolioError = false)
            FeatureRoute.Venture -> copy(panel = Panel.VentureDealDetail, ventureDealId = id, ventureError = false)
            FeatureRoute.AccountGroups -> copy(panel = Panel.AccountGroupDetail, selectedAccountGroupId = id, accountGroupIssue = null)
            FeatureRoute.Groups -> copy(panel = Panel.GroupDetail, selectedGroupId = id, selectedGroupMemberId = null, groupIssue = null)
            FeatureRoute.Automations -> return editAutomation(expected.catalog.automations.single { it.id == id })
            FeatureRoute.Budget -> copy(panel = Panel.BudgetLineDetail, selectedBudgetLineId = id, budgetIssue = null)
            FeatureRoute.Goals -> copy(panel = Panel.GoalDetail, selectedEntityId = id, goalIssue = null)
            FeatureRoute.Trackers -> copy(panel = Panel.TrackerDetail, selectedEntityId = id, trackerIssue = null)
            FeatureRoute.Subscriptions -> copy(panel = Panel.BillDetail, selectedBillId = id, billIssue = null)
            FeatureRoute.Categories -> copy(panel = Panel.CategoryDetail, selectedEntityId = id, categoryIssue = null)
            FeatureRoute.Payees -> copy(panel = Panel.PayeeDetail, selectedEntityId = id)
            FeatureRoute.Tags -> copy(panel = Panel.TagDetail, selectedEntityId = id)
            else -> return this
        }
    }
    return next.copy(directoryReturn = next.panel)
}

internal fun Session.contextEntry(expected: Ledger, origin: Panel): Session {
    if (ledger !== expected || saving || panel != origin || draft != null || identityLab != null) return this
    val seed = general.draft(expected)
    val next = when (origin) {
        Panel.AccountDetail -> general.draft(expected,
            expected.manualAccounts().singleOrNull { it.id == selectedAccountId } ?: return this)
        Panel.CategoryDetail -> seed.chooseCategory(expected.categories.singleOrNull {
            it.id == selectedEntityId && !it.protected
        } ?: return this).copy(categoryUserTouched = true)
        Panel.TagDetail -> seed.copy(tagIds = setOf(expected.catalog.tags.singleOrNull {
            it.id == selectedEntityId
        }?.id ?: return this))
        Panel.PayeeDetail -> seed.choosePayee(expected.catalog.payee(selectedEntityId) ?: return this, expected)
        Panel.Planned -> expected.setDraftPlan(seed, true)
        else -> return this
    }
    return copy(panel = Panel.Editor, entryOrigin = origin, draft = next, original = next, receipt = null,
        receiptOrigin = null, saveFailed = false, saved = false, createMore = false, appliedTemplateId = null)
}
