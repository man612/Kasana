package id.lajur.mobile

sealed interface CompatibilityRoute {
    data object Dashboard:CompatibilityRoute
    data object Accounts:CompatibilityRoute
    data object Bills:CompatibilityRoute
    data class Bill(val id:String):CompatibilityRoute
    data class BankConnection(val id:String):CompatibilityRoute
    data object AiModels:CompatibilityRoute
    data object AiFeatures:CompatibilityRoute
    data object ConnectedApps:CompatibilityRoute
    data object SignIn:CompatibilityRoute
    data object AiCategorization:CompatibilityRoute
    data object Billing:CompatibilityRoute
    data object Statement:CompatibilityRoute
    data object Money:CompatibilityRoute
    data object Admin:CompatibilityRoute
    data class Screen(val page:InternalPage):CompatibilityRoute
    data class Record(val type:InternalRecord,val id:String):CompatibilityRoute
    data object Unknown:CompatibilityRoute
}

// Reuse the same rejection policy for the signed-out fallback. A malformed
// link is ignored before the first book is opened, never stored or displayed.
fun isPlainInternalPath(path:String):Boolean =
    path.length in 1..256 && path.startsWith('/') && !path.startsWith("//") &&
    path.none{it.isISOControl() || it.isWhitespace() || it in "?#%\\:"}

/**
 * Allowlisted internal path compatibility only; this is NOT an Android intent,
 * OAuth callback, URL parser or authorization gate. Never echo an unknown path
 * (which may contain sensitive query strings or reset credentials).
 */
fun resolveCompatibilityPath(path:String):CompatibilityRoute{
    if(!isPlainInternalPath(path))return CompatibilityRoute.Unknown
    fun segment(prefix:String):String?=path.takeIf{it.startsWith(prefix)}?.removePrefix(prefix)
        ?.takeIf(::validId)
    return when(path){
        "/","/app","/dashboard"->CompatibilityRoute.Dashboard
        "/accounts","/accounts/integrations"->CompatibilityRoute.Accounts
        "/planned","/planned/subscriptions","/planned/recurring-payments"->CompatibilityRoute.Bills
        "/settings/ai/keys","/settings/ai/endpoints","/settings/ai/models"->CompatibilityRoute.AiModels
        "/settings/ai","/settings/ai/features"->CompatibilityRoute.AiFeatures
        "/settings/ai-integrations","/settings/ai/connected-apps"->CompatibilityRoute.ConnectedApps
        "/auth","/sign-in"->CompatibilityRoute.SignIn
        "/transactions/optimizations/ai-categorization"->CompatibilityRoute.AiCategorization
        "/settings/plan-billing"->CompatibilityRoute.Billing
        "/settings/data-management/import/text-source"->CompatibilityRoute.Statement
        "/settings/data-management/import/ms-money"->CompatibilityRoute.Money
        "/settings/admin"->CompatibilityRoute.Admin
        else->{
            // Static children (manage, settings, new) take priority over IDs.
            pages[path]?.let { return CompatibilityRoute.Screen(it) }
            val bill=segment("/planned/subscriptions/")?:segment("/planned/recurring-payments/")
            val bank=segment("/accounts/integrations/")
            when{
                bill!=null->CompatibilityRoute.Bill(bill)
                bank!=null->CompatibilityRoute.BankConnection(bank)
                else->{
                    for(type in InternalRecord.entries){
                        if(!path.startsWith(type.prefix)||!path.endsWith(type.suffix))continue
                        val key=path.removePrefix(type.prefix).removeSuffix(type.suffix)
                        if(validId(key)) return CompatibilityRoute.Record(type,key)
                    }
                    CompatibilityRoute.Unknown
                }
            }
        }
    }
}

private fun validId(value:String)=value.length in 1..128 && value.all {
    it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' || it in "_-"
}

enum class InternalRecord(val prefix:String,val suffix:String="") {
    Account("/account/"),
    Vehicle("/accounts/vehicles/"),
    Loan("/loans/"),
    Portfolio("/portfolios/"),
    Trades("/portfolios/","/import-transactions"),
    Deal("/venture/deals/"),
    Budget("/budget/"),
    Tracker("/planned/trackers/"),
    Goal("/goals/"),
    Automation("/transactions/automations/"),
    Payee("/settings/payees/")
}

enum class InternalPage {
    Inventory,
    Loans,
    Investments,
    Venture,
    VenturePlatforms,
    Analysis,
    Trends,
    CashFlow,
    NetWorth,
    Fire,
    Drivers,
    Contributions,
    Pivot,
    InvestmentCalculator,
    Budget,
    Trackers,
    Goals,
    Journal,
    Trash,
    Groups,
    Optimizations,
    TransferScan,
    Reconciliation,
    Automations,
    NewAutomation,
    Directory,
    Categories,
    TagDirectory,
    PayeeDirectory,
    PayeeSettings,
    Currencies,
    AccountGroups,
    DataImport,
    DataExport,
    DataExportConfigure,
    Csv,
    Ynab,
    Wallet,
    Ofx,
    CsvHistory,
    Appearance,
    Language,
    General,
    SecurityMethods,
    SecuritySessions,
    SecurityPassword,
    SecurityDanger,
    SharedWithMe,
    Household,
    SignUp,
    Verify,
    Forgot,
    Reset,
    Welcome,
    Callback,
    Consent
}

private val pages=mapOf(
    "/accounts/inventory" to InternalPage.Inventory,
    "/loans" to InternalPage.Loans,
    "/investments" to InternalPage.Investments,
    "/venture" to InternalPage.Venture,
    "/venture/platforms" to InternalPage.VenturePlatforms,
    "/analytics" to InternalPage.Analysis,
    "/analytics/trends-comparison" to InternalPage.Trends,
    "/analytics/cash-flow" to InternalPage.CashFlow,
    "/analytics/net-worth-history" to InternalPage.NetWorth,
    "/analytics/fire" to InternalPage.Fire,
    "/analytics/net-worth-drivers" to InternalPage.Drivers,
    "/analytics/investment-contributions" to InternalPage.Contributions,
    "/analytics/pivot-report" to InternalPage.Pivot,
    "/analytics/investment-calculator" to InternalPage.InvestmentCalculator,
    "/budget" to InternalPage.Budget,
    "/planned/trackers" to InternalPage.Trackers,
    "/goals" to InternalPage.Goals,
    "/transactions" to InternalPage.Journal,
    "/transactions/trash" to InternalPage.Trash,
    "/transaction-groups" to InternalPage.Groups,
    "/transactions/optimizations" to InternalPage.Optimizations,
    "/transactions/optimizations/transfers" to InternalPage.TransferScan,
    "/transactions/optimizations/reconciliation" to InternalPage.Reconciliation,
    "/transactions/automations" to InternalPage.Automations,
    "/transactions/automations/new" to InternalPage.NewAutomation,
    "/settings" to InternalPage.Directory,
    "/settings/categories" to InternalPage.Categories,
    "/settings/tags" to InternalPage.TagDirectory,
    "/settings/payees" to InternalPage.PayeeDirectory,
    "/settings/payees/manage" to InternalPage.PayeeDirectory,
    "/settings/payees/settings" to InternalPage.PayeeSettings,
    "/settings/currencies" to InternalPage.Currencies,
    "/settings/accounts" to InternalPage.AccountGroups,
    "/settings/data-management" to InternalPage.DataImport,
    "/settings/data-management/import" to InternalPage.DataImport,
    "/settings/data-management/export" to InternalPage.DataExport,
    "/settings/data-management/export/configure" to InternalPage.DataExportConfigure,
    "/settings/data-management/import/csv" to InternalPage.Csv,
    "/settings/data-management/import/ynab" to InternalPage.Ynab,
    "/settings/data-management/import/budget-bakers-wallet" to InternalPage.Wallet,
    "/settings/data-management/import/ofx" to InternalPage.Ofx,
    "/settings/data-management/import/history" to InternalPage.CsvHistory,
    "/settings/appearance" to InternalPage.Appearance,
    "/settings/language" to InternalPage.Language,
    "/settings/general" to InternalPage.General,
    "/settings/security" to InternalPage.SecurityMethods,
    "/settings/security/login-methods" to InternalPage.SecurityMethods,
    "/settings/security/sessions" to InternalPage.SecuritySessions,
    "/settings/security/password" to InternalPage.SecurityPassword,
    "/settings/security/danger" to InternalPage.SecurityDanger,
    "/settings/shared-with-me" to InternalPage.SharedWithMe,
    "/settings/household" to InternalPage.Household,
    "/sign-up" to InternalPage.SignUp,
    "/verify-email" to InternalPage.Verify,
    "/forgot-password" to InternalPage.Forgot,
    "/reset-password" to InternalPage.Reset,
    "/welcome" to InternalPage.Welcome,
    "/auth/callback" to InternalPage.Callback,
    "/oauth/authorize" to InternalPage.Consent
)

// Distinct from opening the isolated sign-in demonstration in an offline book.
// A route never grants authority. Pending verification cannot enter the book.
fun CompatibilityRoute.forIdentity(access:IdentityAccess,canSeeBilling:Boolean=false):CompatibilityRoute {
    if(this==CompatibilityRoute.Unknown)return this
    val page=(this as? CompatibilityRoute.Screen)?.page
    if(this==CompatibilityRoute.SignIn || page==InternalPage.SignUp) return when(access){
        IdentityAccess.Ready->CompatibilityRoute.Dashboard
        IdentityAccess.NeedsCurrency->CompatibilityRoute.Screen(InternalPage.Welcome)
        else->this
    }
    if(page in listOf(InternalPage.Forgot,InternalPage.Reset,InternalPage.Verify))return this
    if(access==IdentityAccess.Guest || access==IdentityAccess.VerificationPending)return CompatibilityRoute.SignIn
    if(access==IdentityAccess.NeedsCurrency)return CompatibilityRoute.Screen(InternalPage.Welcome)
    if(this==CompatibilityRoute.Billing && !canSeeBilling)return CompatibilityRoute.Screen(InternalPage.Directory)
    return this
}
