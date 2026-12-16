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
    data object Unknown:CompatibilityRoute
}

/**
 * Allowlisted internal path compatibility only; this is NOT an Android intent,
 * OAuth callback, URL parser or authorization gate. Never echo an unknown path
 * (which may contain sensitive query strings or reset credentials).
 */
fun resolveCompatibilityPath(path:String):CompatibilityRoute{
    if(path.length>256||!path.startsWith('/')||path.startsWith("//")||
        path.any{it.isISOControl()||it.isWhitespace()||it in "?#%\\:"})return CompatibilityRoute.Unknown
    fun segment(prefix:String):String?=path.takeIf{it.startsWith(prefix)}?.removePrefix(prefix)
        ?.takeIf{it.length in 1..128&&it.all{c->c in 'a'..'z'||c in 'A'..'Z'||c in '0'..'9'||c in "_-"}}
    return when(path){
        "/","/app","/dashboard"->CompatibilityRoute.Dashboard
        "/accounts","/accounts/integrations"->CompatibilityRoute.Accounts
        "/planned/subscriptions","/planned/recurring-payments"->CompatibilityRoute.Bills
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
            val bill=segment("/planned/subscriptions/")?:segment("/planned/recurring-payments/")
            val bank=segment("/accounts/integrations/")
            when{
                bill!=null->CompatibilityRoute.Bill(bill)
                bank!=null->CompatibilityRoute.BankConnection(bank)
                else->CompatibilityRoute.Unknown
            }
        }
    }
}
