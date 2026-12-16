package id.lajur.mobile

// UI-safe projections: no provider tokens, session bearer credentials, IP
// addresses or passwords. A real gateway must authorize the server-side IDs.
enum class LoginKind { Password, OAuth, Passkey }
data class LoginMethod(val id:String,val kind:LoginKind,val label:String)
data class DeviceSession(val id:String,val device:String)
data class SecurityContract(
    val methods:List<LoginMethod>,
    val sessions:List<DeviceSession>,
    val currentId:String?
){
    init {
        require(methods.map{it.id}.distinct().size==methods.size)
        require(sessions.map{it.id}.distinct().size==sessions.size)
    }
    val currentKnown get()=currentId!=null&&sessions.any{it.id==currentId}
    val hasPassword get()=methods.any{it.kind==LoginKind.Password}
    val otherSessions get()=if(currentKnown)sessions.filter{it.id!=currentId}else emptyList()
    fun canRemove(id:String):Boolean=methods.size>1&&methods.any{it.id==id&&it.kind!=LoginKind.Password}
    fun remove(id:String):SecurityContract?=if(canRemove(id))copy(methods=methods.filterNot{it.id==id})else null
    fun renamePasskey(id:String,name:String):SecurityContract?{
        val label=name.trim()
        if(label.length !in 1..80||label.any{it.isISOControl()}||methods.none{it.id==id&&it.kind==LoginKind.Passkey})return null
        return copy(methods=methods.map{if(it.id==id)it.copy(label=label)else it})
    }
    fun revoke(id:String):SecurityContract?=
        if(currentKnown&&id!=currentId&&sessions.any{it.id==id})copy(sessions=sessions.filterNot{it.id==id})else null
    fun revokeOthers():SecurityContract?=
        if(currentKnown)copy(sessions=sessions.filter{it.id==currentId})else null
    // Only call after a confirmed successful server response in a connected implementation.
    fun passwordConfirmed(id:String):SecurityContract?=when{
        hasPassword->this
        id.isBlank()||methods.any{it.id==id}->null
        else->copy(methods=methods+LoginMethod(id,LoginKind.Password,"Password"))
    }
}
enum class DangerOperation { WipeData, DeleteAccount }
enum class DangerDecision { InvalidConfirmation, NeedSharingAcknowledgement, ReadyForRequest }
fun dangerDecision(operation:DangerOperation,typed:String,accountEmail:String?,requiresSharingAcknowledgement:Boolean,acknowledged:Boolean):DangerDecision{
    val valid=when(operation){
        DangerOperation.WipeData->typed=="WIPE MY DATA"
        DangerOperation.DeleteAccount->!accountEmail.isNullOrBlank()&&typed==accountEmail
    }
    return when{
        !valid->DangerDecision.InvalidConfirmation
        operation==DangerOperation.WipeData&&requiresSharingAcknowledgement&&!acknowledged->DangerDecision.NeedSharingAcknowledgement
        else->DangerDecision.ReadyForRequest
    }
}
