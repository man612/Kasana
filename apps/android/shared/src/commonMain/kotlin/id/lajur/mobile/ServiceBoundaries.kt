package id.lajur.mobile

enum class BankConnectionState { Ready, ConsentExpired, Disconnected }
data class SampleBankConnection(val id:String,val name:String,val accountIds:List<String>,val consentUntil:Long?,val disconnected:Boolean=false){
    fun stateAt(now:Long)=when{
        disconnected->BankConnectionState.Disconnected
        consentUntil!=null&&now>=consentUntil->BankConnectionState.ConsentExpired
        else->BankConnectionState.Ready
    }
    fun rename(id:String,name:String):SampleBankConnection?{
        val clean=name.trim()
        if(id!=this.id||disconnected||clean.isBlank()||clean.length>255||clean.any{it.isISOControl()})return null
        return copy(name=clean)
    }
    // Sample disconnect removes only the local connection projection. In a
    // production app removing associated accounts is a separate server mutation.
    fun disconnect(id:String,removeAccounts:Boolean):SampleBankConnection?=
        if(id!=this.id||disconnected||removeAccounts)null else copy(disconnected=true,accountIds=emptyList())
}

enum class BillingProvider { Stripe, Apple }
enum class BillingTier { Essential, Plus, EarlyAdopter }
enum class BillingCycle { Month, Year }
enum class SubscriptionState { Active, Trialing, PastDue, Paused, Canceled }
enum class BillingPresentation { Unverified, Trial, Active, PastDue, Paused, CancelScheduled, Ended, Lifetime, Activating }
enum class BillingManagement { None, StripePortal, AppStore }
data class BillingSubscription(val tier:BillingTier,val cycle:BillingCycle,val provider:BillingProvider,
    val state:SubscriptionState,val periodEndsAt:Long?,val cancelScheduled:Boolean=false){
    fun entitledAt(now:Long)=state in setOf(SubscriptionState.Active,SubscriptionState.Trialing,SubscriptionState.PastDue)&&
        periodEndsAt?.let{it>now}==true
}
data class BillingProjection(
    val verified:Boolean=false,val canSee:Boolean=false,val readOnly:Boolean=false,
    val lifetime:BillingTier?=null,val subscription:BillingSubscription?=null,
    val trialDaysLeft:Int?=null,val checkoutPending:Boolean=false
){
    fun statusAt(now:Long):BillingPresentation{
        if(!verified||!canSee)return BillingPresentation.Unverified
        val sub=subscription
        if(checkoutPending&&sub?.entitledAt(now)!=true)return BillingPresentation.Activating
        if(sub!=null){
            if(sub.state==SubscriptionState.Paused)return BillingPresentation.Paused
            if(sub.state==SubscriptionState.Canceled||readOnly||!sub.entitledAt(now))return BillingPresentation.Ended
            if(sub.state==SubscriptionState.PastDue)return BillingPresentation.PastDue
            if(sub.cancelScheduled)return BillingPresentation.CancelScheduled
            return BillingPresentation.Active
        }
        if(lifetime!=null&&!readOnly)return BillingPresentation.Lifetime
        if(readOnly||trialDaysLeft==0)return BillingPresentation.Ended
        return if(trialDaysLeft!=null&&trialDaysLeft in 1..40)BillingPresentation.Trial else BillingPresentation.Unverified
    }
    fun management():BillingManagement=if(!verified||!canSee||subscription==null)BillingManagement.None
        else if(subscription.provider==BillingProvider.Apple)BillingManagement.AppStore else BillingManagement.StripePortal
}

// UI-only draft validation. Never accept arbitrary email addresses, URLs, or
// a blank recipient list ('all users') in the disconnected laboratory.
enum class BroadcastIcon { Info, Announcement, Success, Warning }
data class SampleBroadcast(val title:String,val message:String,val recipients:String,val icon:BroadcastIcon){
    fun recipientList():Set<String>?{
        val parts=recipients.split(',', '\n', ';').map{it.trim().lowercase()}.filter{it.isNotBlank()}
        val addresses=parts.toSet()
        if(addresses.isEmpty()||addresses.size>20||addresses.any{!validIdentityEmail(it)||!it.endsWith("@example.invalid")})return null
        return addresses
    }
    fun validForPreview(sampleAdmin:Boolean):Boolean=
        sampleAdmin&&title.trim().isNotBlank()&&title.length<=200&&message.length<=1000&&recipientList()!=null
}
