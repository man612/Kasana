package id.lajur.mobile

import kotlin.test.*

class RouteGuardTest {
    @Test fun guardRunsOnCanonicalDestinationForAllAliases(){
        val aliases=listOf("/","/app","/accounts/integrations","/planned/subscriptions",
            "/planned/subscriptions/a","/settings/ai/keys","/settings/ai/endpoints","/settings/ai-integrations")
        for(path in aliases){
            val result=resolveCompatibilityPath(path)
            assertEquals(CompatibilityRoute.SignIn,result.forIdentity(IdentityAccess.Guest))
            assertEquals(CompatibilityRoute.SignIn,result.forIdentity(IdentityAccess.VerificationPending))
            assertEquals(CompatibilityRoute.Screen(InternalPage.Welcome),result.forIdentity(IdentityAccess.NeedsCurrency))
            assertEquals(result,result.forIdentity(IdentityAccess.Ready))
        }
        val auth=resolveCompatibilityPath("/auth")
        assertEquals(CompatibilityRoute.SignIn,auth.forIdentity(IdentityAccess.Guest))
        assertEquals(CompatibilityRoute.Dashboard,auth.forIdentity(IdentityAccess.Ready))
        assertEquals(CompatibilityRoute.Screen(InternalPage.Welcome),auth.forIdentity(IdentityAccess.NeedsCurrency))
    }
    @Test fun closedByDefaultAndNeverPromotesUnknownOrCredentialBearingInput(){
        val billing=resolveCompatibilityPath("/settings/plan-billing")
        assertEquals(resolveCompatibilityPath("/settings"),billing.forIdentity(IdentityAccess.Ready))
        assertEquals(billing,billing.forIdentity(IdentityAccess.Ready,true))
        for(access in IdentityAccess.entries)for(path in listOf("/auth?next=/","/goal","/auth/callback?code=fake","/settings/security/","//app")){
            assertEquals(CompatibilityRoute.Unknown,resolveCompatibilityPath(path).forIdentity(access,true))
        }
    }
}
