package id.lajur.mobile

import kotlin.test.*

class IdentityFlowTest {
    @Test fun guardedRoutesCannotCreateSessionOrGrantFromString() {
        val flow = IdentityFlow()
        assertEquals(IdentityPage.SignIn, flow.navigate(IdentityPage.Welcome).page)
        assertEquals(IdentityPage.SignIn, flow.navigate(IdentityPage.Complete).page)
        assertEquals(IdentityPage.SignUp, flow.navigate(IdentityPage.Verify).page)
        val invalid = flow.navigate(IdentityPage.Reset)
        assertEquals(IdentityIssue.InvalidLink, invalid.issue)
        assertNull(invalid.clearError().begin(IdentityOperation.ResetPassword, now=0).pending)
        for(path in listOf("https://host/sign-in","//host/sign-in","/sign-in?redirect=//bad","/reset-password?token=secret","/sign-in/","/SIGN-IN","/auth/callback"))
            assertEquals(IdentityPage.NotFound, identityPage(path))
        assertEquals(IdentityPage.Reset, identityPage("/reset-password"))
    }
    @Test fun signupVerificationAndCurrencyRequireMatchingServerReplies() {
        val mail = "created@example.invalid"
        var f = IdentityFlow().navigate(IdentityPage.SignUp).begin(IdentityOperation.SignUp, mail, 10)
        val signup = f.pending!!.id
        assertEquals(f,f.complete(signup+1,IdentityReply.Session(true),20))
        f = f.complete(signup,IdentityReply.VerificationRequired,20)
        assertEquals(IdentityPage.Verify,f.page)
        assertEquals(60L,f.cooldownSeconds(20))
        assertNull(f.begin(IdentityOperation.ResendVerification,now=30).pending)
        f=f.begin(IdentityOperation.ResendVerification,now=60_020)
        f=f.complete(f.pending!!.id,IdentityReply.Dispatched,60_021)
        assertEquals(60L,f.cooldownSeconds(60_021))
        f=f.begin(IdentityOperation.CheckVerification,now=61_000)
        f=f.complete(f.pending!!.id,IdentityReply.Session(false),61_001)
        assertEquals(IdentityPage.Welcome,f.page)
        assertFalse(f.canComplete)
        f=f.begin(IdentityOperation.SetCurrency,now=61_002)
        f=f.complete(f.pending!!.id,IdentityReply.CurrencySaved,61_003)
        assertTrue(f.canComplete)
        assertEquals(IdentityPage.Complete,f.navigate(IdentityPage.SignIn).page)
    }
    @Test fun passwordResetDoesNotGrantSessionAndDiscardsOldReply() {
        val f=IdentityFlow().navigate(IdentityPage.Forgot).begin(IdentityOperation.RequestReset,"known@example.invalid",0)
        val abandoned=f.navigate(IdentityPage.SignIn)
        assertEquals(abandoned,abandoned.complete(f.pending!!.id,IdentityReply.Dispatched,1))
        var reset=f.complete(f.pending!!.id,IdentityReply.Dispatched,1)
        assertTrue(reset.resetDispatched)
        reset=reset.trustedResetEntry().begin(IdentityOperation.ResetPassword,now=2)
        reset=reset.complete(reset.pending!!.id,IdentityReply.ResetDone,3)
        assertEquals(IdentityPage.SignIn,reset.page)
        assertEquals(IdentityAccess.Guest,reset.access)
        assertNull(reset.email)
        assertFalse(reset.canComplete)
    }
    @Test fun unexpectedResponseAndServerFailureFailClosed() {
        var flow=IdentityFlow().begin(IdentityOperation.SignIn,"demo@example.invalid",0)
        flow=flow.complete(flow.pending!!.id,IdentityReply.CurrencySaved,1)
        assertEquals(IdentityIssue.Protocol,flow.issue)
        assertEquals(IdentityAccess.Guest,flow.access)
        flow=flow.begin(IdentityOperation.SignIn,"demo@example.invalid",2)
        flow=flow.complete(flow.pending!!.id,IdentityReply.Failure(IdentityIssue.Unavailable),3)
        assertEquals(IdentityIssue.Unavailable,flow.issue)
        assertFalse(flow.canComplete)
        var reset=flow.trustedResetEntry().begin(IdentityOperation.ResetPassword,now=4)
        reset=reset.complete(reset.pending!!.id,IdentityReply.Failure(IdentityIssue.InvalidLink),5)
        assertNull(reset.clearError().begin(IdentityOperation.ResetPassword,now=6).pending)
    }
    @Test fun inputLimitsFromSharedWebContract() {
        assertTrue(validIdentityEmail("demo@example.invalid"))
        assertFalse(validIdentityEmail("a@"))
        assertFalse(validIdentityEmail("a @example.invalid"))
        assertFalse(validIdentityEmail("a@example..invalid"))
        assertEquals(IdentityIssue.InvalidPassword,identityPasswordIssue("1234567"))
        assertEquals(IdentityIssue.InvalidPassword,identityPasswordIssue("a".repeat(129)))
        assertEquals(IdentityIssue.Mismatch,identityPasswordIssue("12345678","87654321"))
        assertNull(identityPasswordIssue("a".repeat(128),"a".repeat(128)))
    }
}
