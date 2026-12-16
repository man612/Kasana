package id.lajur.mobile

import kotlin.test.*

class SharingContractTest{
    private val invite=ShareInvite("i","owner@example.invalid","recipient@example.invalid","house","House","IDR",
        ShareAccess.normalized(ShareKind.Household,SharePermission.Write,ShareWriteScope.Own)!!,100)
    @Test fun householdNeverManageAndReadNeverCarriesWritePolicy(){
        assertNull(ShareAccess.normalized(ShareKind.Household,SharePermission.Manage))
        val read=ShareAccess.normalized(ShareKind.Account,SharePermission.Read,ShareWriteScope.All)!!
        assertNull(read.scope)
        assertFalse(read.canModifyExistingTransaction(true))
        assertTrue(invite.access.canModifyExistingTransaction(true))
        assertFalse(invite.access.canModifyExistingTransaction(false))
        assertTrue(ShareAccess.normalized(ShareKind.Account,SharePermission.Write)!!.canModifyExistingTransaction(false))
    }
    @Test fun trackerDoesNotGrantAccountMutationOrOtherUsersTransactionLink(){
        val tracker=ShareAccess.normalized(ShareKind.Tracker,SharePermission.Write)!!
        assertFalse(tracker.canModifyExistingTransaction(true))
        assertTrue(tracker.canLinkTrackerTransaction(true))
        assertFalse(tracker.canLinkTrackerTransaction(false))
    }
    @Test fun invitationAcceptanceRequiresRecipientCurrencyAndValidity(){
        assertTrue(invite.canAccept("recipient@example.invalid","IDR",99))
        assertFalse(invite.canAccept("someone@example.invalid","IDR",99))
        assertFalse(invite.canAccept("recipient@example.invalid","USD",99))
        assertFalse(invite.canAccept("recipient@example.invalid","IDR",100))
        assertFalse(invite.copy(status=ShareInvitationStatus.Revoked).canAccept("recipient@example.invalid","IDR",99))
        assertFalse(invite.copy(recipientEmail=invite.ownerEmail).canAccept(invite.ownerEmail,"IDR",99))
    }
    @Test fun resendBoundedAndOnlyOwnerCanRetryEligibleStates(){
        assertNull(invite.resend("recipient@example.invalid",101))
        val one=invite.resend(invite.ownerEmail,101)!!
        val two=one.resend(invite.ownerEmail,102)!!
        val three=two.resend(invite.ownerEmail,103)!!
        assertNull(three.resend(invite.ownerEmail,104))
        assertNotNull(three.resend(invite.ownerEmail,86_400_104))
        assertNull(invite.copy(status=ShareInvitationStatus.Accepted).resend(invite.ownerEmail,101))
    }
}
