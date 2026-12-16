package id.lajur.mobile

val MCP_OPTIONAL_GROUPS=listOf("subscriptions","budget-plans","trackers","automations","review","groups-templates","investments","ventures","loans-vehicles","currencies","imports")
const val MCP_SAMPLE_TOOL_CAP=128
private val baseScopes=setOf("finance:read","finance:write","finance:delete","profile:read","offline_access","claudeai")
private val optionalScopes=MCP_OPTIONAL_GROUPS.map{"toolset:$it"}.toSet()
private val toggles=setOf("finance:write","finance:delete")
data class ConsentToolset(val id:String,val scope:String?,val count:Int)
data class ConsentOffer(
    val clientId:String,val clientName:String,val destinationHost:String,
    val requested:List<String>,val tools:List<ConsentToolset>,val verified:Boolean
){
    val valid:Boolean get()=verified&&clientId.isNotBlank()&&clientName.isNotBlank()&&destinationHost.isNotBlank()&&
        clientId.length<=256&&clientName.length<=160&&destinationHost.length<=253&&
        destinationHost.none{it.isWhitespace()||it.isISOControl()||it in "/@?#\\"}&&
        requested.isNotEmpty()&&requested.distinct().size==requested.size&&requested.all{it in baseScopes||it in optionalScopes}&&
        tools.map{it.id}.distinct().size==tools.size&&tools.count{it.id=="core"&&it.scope==null}==1&&
        tools.all{it.count in 0..10000&&if(it.id=="core")it.scope==null else it.id in MCP_OPTIONAL_GROUPS&&it.scope=="toolset:${it.id}"}
    val offered:List<ConsentToolset> get()=tools.filter{it.scope==null||it.scope in requested}
}
data class ConsentSelection(val offer:ConsentOffer,val allowedMutations:Set<String> = emptySet(),val selectedTools:Set<String> = emptySet()){
    val selectedCount:Int get()=offer.offered.filter{it.scope==null||it.scope in selectedTools}.sumOf{it.count}
    val totalCount:Int get()=offer.offered.sumOf{it.count}
    val overCap:Boolean get()=selectedCount>MCP_SAMPLE_TOOL_CAP
    fun mutation(scope:String,enabled:Boolean):ConsentSelection=if(scope in toggles&&scope in offer.requested)
        copy(allowedMutations=if(enabled)allowedMutations+scope else allowedMutations-scope)else this
    fun tool(scope:String,enabled:Boolean):ConsentSelection=if(offer.offered.any{it.scope==scope})
        copy(selectedTools=if(enabled)selectedTools+scope else selectedTools-scope)else this
    fun allTools()=copy(selectedTools=offer.offered.mapNotNull{it.scope}.toSet())
    fun coreOnly()=copy(selectedTools=emptySet())
    // Reject unknown or unverified offers. Output only originally requested
    // scopes in request order. Raw signed OAuth query and tokens stay outside UI.
    fun approvedScopes():List<String>?=if(!offer.valid)null else offer.requested.filter{
        when{
            it in optionalScopes->it in selectedTools&&offer.offered.any{t->t.scope==it}
            it in toggles->it in allowedMutations
            else->true
        }
    }
}
enum class OAuthOrigin{SignIn,SignUp,Link}
enum class OAuthDestination{SignIn,SignUp,Security,Welcome,Dashboard,Retry}
enum class OAuthOutcome{VerifiedReady,VerifiedNeedsCurrency,Denied,InvalidSession,Unavailable}
data class OAuthPending(val correlation:Long,val origin:OAuthOrigin){
    // A trusted platform/server adapter is responsible for correlation and
    // authorization-code verification. Never consume URL query-supplied origin
    // or arbitrary redirect destinations here.
    fun resolve(id:Long,outcome:OAuthOutcome):OAuthDestination?{
        if(correlation!=id)return null
        val originPage=when(origin){
            OAuthOrigin.SignIn->OAuthDestination.SignIn
            OAuthOrigin.SignUp->OAuthDestination.SignUp
            OAuthOrigin.Link->OAuthDestination.Security
        }
        return when(outcome){
            OAuthOutcome.VerifiedReady->if(origin==OAuthOrigin.Link)OAuthDestination.Security else OAuthDestination.Dashboard
            OAuthOutcome.VerifiedNeedsCurrency->if(origin==OAuthOrigin.Link)OAuthDestination.Security else OAuthDestination.Welcome
            OAuthOutcome.Denied->originPage
            OAuthOutcome.InvalidSession->OAuthDestination.SignIn
            OAuthOutcome.Unavailable->OAuthDestination.Retry
        }
    }
}
