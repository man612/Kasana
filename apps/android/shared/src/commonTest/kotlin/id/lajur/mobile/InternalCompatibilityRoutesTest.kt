package id.lajur.mobile

import kotlin.test.*

class InternalCompatibilityRoutesTest{
    @Test fun redirectsResolveToCanonicalTypedDestinations(){
        assertEquals(CompatibilityRoute.Dashboard,resolveCompatibilityPath("/"))
        assertEquals(CompatibilityRoute.Dashboard,resolveCompatibilityPath("/app"))
        assertEquals(CompatibilityRoute.Accounts,resolveCompatibilityPath("/accounts/integrations"))
        assertEquals(CompatibilityRoute.Bills,resolveCompatibilityPath("/planned/subscriptions"))
        assertEquals(CompatibilityRoute.Bill("bill-1"),resolveCompatibilityPath("/planned/subscriptions/bill-1"))
        assertEquals(CompatibilityRoute.Bill("bill-1"),resolveCompatibilityPath("/planned/recurring-payments/bill-1"))
        assertEquals(CompatibilityRoute.AiModels,resolveCompatibilityPath("/settings/ai/keys"))
        assertEquals(CompatibilityRoute.AiModels,resolveCompatibilityPath("/settings/ai/endpoints"))
        assertEquals(CompatibilityRoute.ConnectedApps,resolveCompatibilityPath("/settings/ai-integrations"))
        assertEquals(CompatibilityRoute.SignIn,resolveCompatibilityPath("/auth"))
    }
    @Test fun rejectsExternalSecretBearingAndMalformedPaths(){
        listOf("https://example.invalid","//example.invalid","/auth?token=secret","/settings/ai/keys#token",
            "/planned/subscriptions/../x","/planned/subscriptions/a%2fb","/accounts/integrations/","/unknown",
            "/auth\\x","/planned/subscriptions/"+"a".repeat(129)).forEach{
            assertEquals(CompatibilityRoute.Unknown,resolveCompatibilityPath(it))
        }
        assertEquals(CompatibilityRoute.BankConnection("sample-bank"),resolveCompatibilityPath("/accounts/integrations/sample-bank"))
    }
}
