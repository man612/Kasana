package id.lajur.mobile

enum class AiProvider { OpenAi, Anthropic, Google, Custom }
enum class AiFeature { Categorization, StatementParsing, InvestmentParsing, ReceiptParsing, TrackerMatching, TransferMatching }
enum class AiHealth { Valid, Invalid }
data class AiProfile(val id:String,val name:String,val provider:AiProvider,val model:String,val health:AiHealth)
sealed interface AiPick {
    data object Automatic:AiPick
    data object Server:AiPick
    data class Connection(val id:String):AiPick
}
sealed interface AiResolution {
    data class Configured(val profile:AiProfile):AiResolution
    data class Default(val profile:AiProfile):AiResolution
    data class AllConnectionsDown(val first:AiProfile):AiResolution
    data object ConfiguredServer:AiResolution
    data object ServerDefault:AiResolution
    data object Unserved:AiResolution
}

// UI-safe configuration projection. Secrets, network endpoints, live validation,
// entitlement checks and actual inference belong to a trusted backend adapter.
data class AiConfiguration(
    val profiles:List<AiProfile> = emptyList(),
    val picks:Map<AiFeature,AiPick> = emptyMap(),
    val instructions:String="",
    val nextId:Long=1
) {
    fun resolve(feature:AiFeature,serverAvailable:Boolean=false,excluded:Set<String> = emptySet()):AiResolution{
        when(val pick=picks[feature]){
            is AiPick.Connection->profiles.firstOrNull{it.id==pick.id&&it.id !in excluded}?.let{return AiResolution.Configured(it)}
            AiPick.Server->if(serverAvailable)return AiResolution.ConfiguredServer
            else->Unit
        }
        profiles.firstOrNull{it.health==AiHealth.Valid&&it.id !in excluded}?.let{return AiResolution.Default(it)}
        // Privacy boundary: owning any private connections prohibits automatic
        // server fallback, including when every connection is invalid/excluded.
        if(profiles.isNotEmpty())return AiResolution.AllConnectionsDown(profiles.first())
        return if(serverAvailable)AiResolution.ServerDefault else AiResolution.Unserved
    }
    private fun validName(name:String,ignoreId:String?=null):Boolean=
        name.isNotBlank()&&name.length<=50&&name.none{it.isISOControl()}&&
            profiles.none{it.id!=ignoreId&&it.name.equals(name,true)}
    private fun validModel(model:String):Boolean=model.isNotBlank()&&model.length<=200&&model.none{it.isISOControl()}
    fun add(name:String,provider:AiProvider,model:String):AiConfiguration?{
        val n=name.trim();val m=model.trim()
        if(profiles.size>=20||!validName(n)||!validModel(m)||nextId<=0||nextId==Long.MAX_VALUE)return null
        val id="sample-ai-$nextId"
        if(profiles.any{it.id==id})return null
        // A newly created local fixture has no validated credential.
        return copy(profiles=profiles+AiProfile(id,n,provider,m,AiHealth.Invalid),nextId=nextId+1)
    }
    fun edit(id:String,name:String,provider:AiProvider,model:String):AiConfiguration?{
        val old=profiles.firstOrNull{it.id==id}?:return null
        val n=name.trim();val m=model.trim()
        if(!validName(n,id)||!validModel(m))return null
        val changed=old.provider!=provider||old.model!=m
        return copy(profiles=profiles.map{if(it.id==id)old.copy(name=n,provider=provider,model=m,
            health=if(changed)AiHealth.Invalid else old.health)else it})
    }
    fun duplicate(id:String,name:String):AiConfiguration?{
        val old=profiles.firstOrNull{it.id==id}?:return null
        return add(name,old.provider,old.model)
    }
    fun makeDefault(id:String):AiConfiguration?{
        val old=profiles.firstOrNull{it.id==id}?:return null
        return copy(profiles=listOf(old)+profiles.filterNot{it.id==id})
    }
    fun remove(id:String):AiConfiguration?{
        if(profiles.none{it.id==id})return null
        return copy(profiles=profiles.filterNot{it.id==id},
            picks=picks.filterValues{it!=AiPick.Connection(id)})
    }
    // Synthetic only: caller supplies a scenario result, never claims a live test.
    fun sampleHealth(id:String,value:AiHealth):AiConfiguration?=
        if(profiles.none{it.id==id})null else copy(profiles=profiles.map{if(it.id==id)it.copy(health=value)else it})
    fun choose(feature:AiFeature,pick:AiPick,serverAvailable:Boolean=false):AiConfiguration?{
        if(pick is AiPick.Connection&&profiles.none{it.id==pick.id})return null
        if(pick==AiPick.Server&&!serverAvailable)return null
        return copy(picks=if(pick==AiPick.Automatic)picks-feature else picks+(feature to pick))
    }
    fun saveInstructions(value:String):AiConfiguration?{
        if(profiles.isEmpty()||value.length>2000)return null
        return copy(instructions=value.trim())
    }
    fun instructionsFor(feature:AiFeature,serverAvailable:Boolean=false):String?=
        when(resolve(feature,serverAvailable)){
            is AiResolution.Configured,is AiResolution.Default->instructions.takeIf{it.isNotEmpty()}
            else->null
        }
}
