package id.lajur.mobile

import kotlin.test.*

class ServiceBoundariesTest{
    @Test fun bankRenameAndDisconnectDoNotAuthorizeAccountDeletion(){
        val c=SampleBankConnection("sample","Bank uji",listOf("a","b"),1000)
        assertEquals(BankConnectionState.Ready,c.stateAt(999))
        assertEquals(BankConnectionState.ConsentExpired,c.stateAt(1000))
        assertNull(c.rename("wrong","Test"))
        assertNull(c.rename("sample"," "))
        assertNull(c.rename("sample","x".repeat(256)))
        assertEquals("Nama baru",c.rename("sample"," Nama baru ")!!.name)
        assertNull(c.disconnect("sample",true))
        val disconnected=c.disconnect("sample",false)!!
        assertEquals(BankConnectionState.Disconnected,disconnected.stateAt(0))
        assertTrue(disconnected.accountIds.isEmpty())
        assertNull(disconnected.rename("sample","Again"))
    }
    @Test fun billingAccessRequiresVerifiedRoleAndNonexpiredEntitlement(){
        val active=BillingSubscription(BillingTier.Plus,BillingCycle.Year,BillingProvider.Apple,SubscriptionState.Active,1000)
        assertEquals(BillingPresentation.Unverified,BillingProjection(subscription=active).statusAt(1))
        val verified=BillingProjection(true,true,subscription=active)
        assertEquals(BillingPresentation.Active,verified.statusAt(999))
        assertEquals(BillingPresentation.Ended,verified.statusAt(1000))
        assertEquals(BillingManagement.AppStore,verified.management())
        assertEquals(BillingPresentation.PastDue,verified.copy(subscription=active.copy(state=SubscriptionState.PastDue)).statusAt(999))
        assertEquals(BillingPresentation.Ended,verified.copy(subscription=active.copy(state=SubscriptionState.PastDue)).statusAt(1000))
        assertEquals(BillingPresentation.Paused,verified.copy(subscription=active.copy(state=SubscriptionState.Paused)).statusAt(999))
        assertEquals(BillingPresentation.CancelScheduled,verified.copy(subscription=active.copy(cancelScheduled=true)).statusAt(999))
    }
    @Test fun trialLifetimeAndCheckoutAreDistinct(){
        val p=BillingProjection(true,true)
        assertEquals(BillingPresentation.Trial,p.copy(trialDaysLeft=12).statusAt(0))
        assertEquals(BillingPresentation.Ended,p.copy(readOnly=true,trialDaysLeft=0).statusAt(0))
        assertEquals(BillingPresentation.Lifetime,p.copy(lifetime=BillingTier.EarlyAdopter).statusAt(0))
        assertEquals(BillingPresentation.Activating,p.copy(checkoutPending=true).statusAt(0))
        assertEquals(BillingManagement.None,p.management())
    }
    @Test fun broadcastCannotExpandToEveryUserOrRealRecipients(){
        val a=SampleBroadcast("Uji","Pesan contoh","one@example.invalid, one@example.invalid; two@example.invalid",BroadcastIcon.Info)
        assertTrue(a.validForPreview(true))
        assertFalse(a.validForPreview(false))
        assertEquals(2,a.recipientList()!!.size)
        assertFalse(a.copy(recipients="").validForPreview(true))
        assertFalse(a.copy(recipients="someone@example.com").validForPreview(true))
        assertFalse(a.copy(title="x".repeat(201)).validForPreview(true))
    }
}
