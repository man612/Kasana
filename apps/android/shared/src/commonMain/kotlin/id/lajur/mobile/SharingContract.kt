package id.lajur.mobile

enum class ShareKind { Account, Household, Tracker }
enum class SharePermission { Read, Write, Manage }
enum class ShareWriteScope { Own, All }
enum class ShareInvitationStatus{Pending,Accepted,Declined,Revoked,Expired}

data class ShareAccess(val kind:ShareKind,val permission:SharePermission,val scope:ShareWriteScope?){
    val valid:Boolean get()=!(kind==ShareKind.Household&&permission==SharePermission.Manage)&&
        (if(permission==SharePermission.Read||kind==ShareKind.Tracker)scope==null else scope!=null)
    fun canModifyExistingTransaction(createdByCaller:Boolean):Boolean=valid&&kind!=ShareKind.Tracker&&
        permission!=SharePermission.Read&&(scope==ShareWriteScope.All||createdByCaller)
    fun canLinkTrackerTransaction(createdByCaller:Boolean):Boolean=valid&&kind==ShareKind.Tracker&&
        permission!=SharePermission.Read&&createdByCaller
    companion object{
        fun normalized(kind:ShareKind,permission:SharePermission,scope:ShareWriteScope?=null):ShareAccess?{
            val access=ShareAccess(kind,permission,if(permission==SharePermission.Read||kind==ShareKind.Tracker)null else scope?:ShareWriteScope.All)
            return access.takeIf{it.valid}
        }
    }
}
data class ShareInvite(
    val id:String,val ownerEmail:String,val recipientEmail:String,val resourceId:String,val resourceName:String,
    val ownerCurrency:String,val access:ShareAccess,val expiresAt:Long,val status:ShareInvitationStatus=ShareInvitationStatus.Pending,
    val recentResends:List<Long> = emptyList()
){
    fun statusAt(now:Long):ShareInvitationStatus=if(status==ShareInvitationStatus.Pending&&now>=expiresAt)ShareInvitationStatus.Expired else status
    fun canAccept(email:String,currency:String,now:Long):Boolean=
        access.valid&&statusAt(now)==ShareInvitationStatus.Pending&&recipientEmail.equals(email,true)&&
            !ownerEmail.equals(email,true)&&ownerCurrency==currency
    fun canDecline(email:String,now:Long):Boolean=statusAt(now)==ShareInvitationStatus.Pending&&
        recipientEmail.equals(email,true)&&!ownerEmail.equals(email,true)
    fun canResend(email:String,now:Long):Boolean=ownerEmail.equals(email,true)&&
        statusAt(now) in setOf(ShareInvitationStatus.Pending,ShareInvitationStatus.Declined,ShareInvitationStatus.Expired)&&
        recentResends.count{it>now-86_400_000L} < 3
    fun resend(email:String,now:Long):ShareInvite?=if(canResend(email,now))
        copy(status=ShareInvitationStatus.Pending,expiresAt=now+7*86_400_000L,recentResends=recentResends.filter{it>now-86_400_000L}+now)else null
}
