package id.lajur.lab

import id.lajur.mobile.*

internal const val SHARE_SAMPLE_EMAIL="demo@example.invalid"
private const val DAY_MS=86_400_000L
internal data class SharedProjection(val id:String,val resourceId:String,val resourceName:String,val ownerEmail:String,val access:ShareAccess)
internal data class HouseholdMember(val id:String,val email:String,val access:ShareAccess)
internal data class SharingLab(val received:List<SharedProjection>,val inbox:List<ShareInvite>,val sent:List<ShareInvite>,val members:List<HouseholdMember>,val nextId:Int=1){
    fun accept(id:String,now:Long):SharingLab?{
        val i=inbox.firstOrNull{it.id==id}?:return null
        if(!i.canAccept(SHARE_SAMPLE_EMAIL,"IDR",now)||received.any{it.resourceId==i.resourceId&&it.access.kind==i.access.kind})return null
        return copy(inbox=inbox.map{if(it.id==id)it.copy(status=ShareInvitationStatus.Accepted)else it},
            received=received+SharedProjection("accepted-"+i.id,i.resourceId,i.resourceName,i.ownerEmail,i.access))
    }
    fun decline(id:String,now:Long):SharingLab?{
        val i=inbox.firstOrNull{it.id==id}?:return null
        if(!i.canDecline(SHARE_SAMPLE_EMAIL,now))return null
        return copy(inbox=inbox.map{if(it.id==id)it.copy(status=ShareInvitationStatus.Declined)else it})
    }
    fun leave(id:String):SharingLab?=if(received.any{it.id==id})copy(received=received.filterNot{it.id==id})else null
    fun invite(address:String,permission:SharePermission,scope:ShareWriteScope?,now:Long):SharingLab?{
        val mail=address.trim().lowercase()
        val access=ShareAccess.normalized(ShareKind.Household,permission,scope)?:return null
        if(!validIdentityEmail(mail)||!mail.endsWith("@example.invalid")||mail==SHARE_SAMPLE_EMAIL||
            members.any{it.email.equals(mail,true)}||sent.any{it.recipientEmail.equals(mail,true)&&it.statusAt(now)==ShareInvitationStatus.Pending}||
            sent.count{it.statusAt(now)==ShareInvitationStatus.Pending}>=10)return null
        return copy(sent=sent+ShareInvite("sent-${nextId}",SHARE_SAMPLE_EMAIL,mail,"sample-own-household","Rumah tangga uji","IDR",access,now+7*DAY_MS),nextId=nextId+1)
    }
    fun resend(id:String,now:Long):SharingLab?{
        val invite=sent.firstOrNull{it.id==id}?:return null
        if(invite.statusAt(now)!=ShareInvitationStatus.Pending&&sent.count{it.statusAt(now)==ShareInvitationStatus.Pending}>=10)return null
        if(members.any{it.email.equals(invite.recipientEmail,true)}||sent.any{it.id!=id&&it.recipientEmail.equals(invite.recipientEmail,true)&&it.statusAt(now)==ShareInvitationStatus.Pending})return null
        val next=invite.resend(SHARE_SAMPLE_EMAIL,now)?:return null
        return copy(sent=sent.map{if(it.id==id)next else it})
    }
    fun cancel(id:String,now:Long):SharingLab?{
        val invite=sent.firstOrNull{it.id==id&&it.ownerEmail==SHARE_SAMPLE_EMAIL&&it.statusAt(now)==ShareInvitationStatus.Pending}?:return null
        return copy(sent=sent.map{if(it.id==invite.id)it.copy(status=ShareInvitationStatus.Revoked)else it})
    }
    fun changeMember(id:String,permission:SharePermission,scope:ShareWriteScope?):SharingLab?{
        val member=members.firstOrNull{it.id==id&&it.email!=SHARE_SAMPLE_EMAIL}?:return null
        val access=ShareAccess.normalized(ShareKind.Household,permission,scope)?:return null
        return copy(members=members.map{if(it.id==member.id)it.copy(access=access)else it})
    }
    fun revokeMember(id:String):SharingLab?=if(members.any{it.id==id&&it.email!=SHARE_SAMPLE_EMAIL})copy(members=members.filterNot{it.id==id})else null
}
internal fun emptySharing() = SharingLab(emptyList(), emptyList(), emptyList(), emptyList())

internal fun sampleSharing(now:Long=System.currentTimeMillis())=SharingLab(
    received=listOf(SharedProjection("share-account","sample-account","Tabungan keluarga uji","owner@example.invalid",ShareAccess.normalized(ShareKind.Account,SharePermission.Read)!!)),
    inbox=listOf(
        ShareInvite("invite-house","house@example.invalid",SHARE_SAMPLE_EMAIL,"sample-household","Rumah tangga contoh","IDR",
            ShareAccess.normalized(ShareKind.Household,SharePermission.Write,ShareWriteScope.Own)!!,now+7*DAY_MS),
        ShareInvite("invite-tracker","tracker@example.invalid",SHARE_SAMPLE_EMAIL,"sample-tracker","Pelacak perjalanan uji","USD",
            ShareAccess.normalized(ShareKind.Tracker,SharePermission.Read)!!,now+7*DAY_MS)),
    sent=emptyList(),members=listOf(HouseholdMember("member-1","family@example.invalid",ShareAccess.normalized(ShareKind.Household,SharePermission.Write,ShareWriteScope.Own)!!))
)
