package id.lajur.lab

import id.lajur.mobile.*
import org.junit.Assert.*
import org.junit.Test

class SharingNativeTest{
    @Test fun inboxAcceptsOnlyEligibleSyntheticRecipientAndLeavesAccepted(){
        val lab=sampleSharing(0)
        assertNull(lab.accept("invite-tracker",100))
        val accepted=lab.accept("invite-house",100)!!
        assertEquals(2,accepted.received.size)
        assertNull(accepted.accept("invite-house",101))
        assertNull(accepted.leave("sample-own-household"))
        assertEquals(1,accepted.leave("accepted-invite-house")!!.received.size)
    }
    @Test fun invitationsAndHouseholdPermissionsStayBounded(){
        var lab=sampleSharing(0)
        assertNull(lab.invite(SHARE_SAMPLE_EMAIL,SharePermission.Read,null,1))
        assertNull(lab.invite("real@example.com",SharePermission.Read,null,1))
        assertNull(lab.invite("new@example.invalid",SharePermission.Manage,null,1))
        assertNull(lab.changeMember("member-1",SharePermission.Manage,null))
        lab=lab.changeMember("member-1",SharePermission.Read,ShareWriteScope.All)!!
        assertNull(lab.members.single().access.scope)
        for(i in 1..10)lab=lab.invite("new$i@example.invalid",SharePermission.Write,ShareWriteScope.Own,1)!!
        assertNull(lab.invite("extra@example.invalid",SharePermission.Read,null,1))
        assertNull(lab.invite("new1@example.invalid",SharePermission.Read,null,2))
        val canceled=lab.cancel("sent-1",2)!!
        assertNull(canceled.resend("sent-1",3))
        assertNotNull(canceled.invite("extra@example.invalid",SharePermission.Read,null,3))
    }
}
