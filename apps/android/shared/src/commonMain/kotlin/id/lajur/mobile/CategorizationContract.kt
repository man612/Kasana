package id.lajur.mobile

const val CATEGORIZATION_RUN_LIMIT=5000
const val CATEGORIZATION_PAGE_SIZE=30

// The authenticated account owner, not the transaction creator, defines access.
// Real metadata and ownership must come from the backend, never from selection state.
data class CategorizationFacts(
    val id:String,val ownedAccount:Boolean,val defaultCategory:Boolean,
    val hasCategorizationMeta:Boolean,val transfer:Boolean,val paymentChild:Boolean,val planned:Boolean,
    val locallyProtected:Boolean=false
){
    val eligible get()=id.isNotBlank()&&ownedAccount&&defaultCategory&&!hasCategorizationMeta&&!transfer&&!paymentChild&&!planned&&!locallyProtected
}
sealed interface CategorizationPick{
    data object All:CategorizationPick
    data class Selected(val ids:Set<String>):CategorizationPick
}
data class CategorizationPlan(val ids:List<String>,val available:Int,val truncated:Boolean){
    val count get()=ids.size
}

// Input must already be in server run order (newest transaction first). A stale
// explicit selection must never become the unscoped all-candidate request.
fun planCategorization(rows:List<CategorizationFacts>,pick:CategorizationPick):CategorizationPlan?{
    if(rows.map{it.id}.distinct().size!=rows.size)return null
    val eligible=rows.filter{it.eligible}.map{it.id}
    val scoped=when(pick){
        CategorizationPick.All->eligible
        is CategorizationPick.Selected->{
            if(pick.ids.isEmpty()||pick.ids.size>CATEGORIZATION_RUN_LIMIT||
                !eligible.toSet().containsAll(pick.ids))return null
            eligible.filter{it in pick.ids}
        }
    }
    if(scoped.isEmpty())return null
    return CategorizationPlan(scoped.take(CATEGORIZATION_RUN_LIMIT),eligible.size,scoped.size>CATEGORIZATION_RUN_LIMIT)
}
