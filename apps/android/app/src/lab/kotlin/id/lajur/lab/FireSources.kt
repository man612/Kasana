package id.lajur.lab

import id.lajur.mobile.checkedSum

internal enum class FireSource{Portfolio,Venture,Vehicle,Loan}
internal data class FireSourceSnapshot(val cashAssets:Long,val cashDebt:Long,val portfolios:Long?,val ventures:Long?,val vehicles:Long,val loans:Long){
    fun value(source:FireSource):Long?=when(source){
        FireSource.Portfolio->portfolios
        FireSource.Venture->ventures
        FireSource.Vehicle->vehicles
        FireSource.Loan->loans
    }
    fun assumptions(selected:Set<FireSource>):Pair<Long,Long>?=runCatching{
        var assets=cashAssets;var debt=cashDebt
        for(s in selected){
            val value=value(s)?:error("No current valuation")
            if(s==FireSource.Loan)debt=checkedSum(debt,value) else assets=checkedSum(assets,value)
        }
        require(assets in 0..ACCOUNT_INPUT_LIMIT&&debt in 0..ACCOUNT_INPUT_LIMIT)
        assets to debt
    }.getOrNull()
}
internal fun Ledger.fireSources():FireSourceSnapshot{
    val cash=accounts.filter{val kind=catalog.accounts[it.id]?.kind;kind !in setOf("vehicle","loan","investment","crypto")&&vehicle(it.id)==null&&loan(it.id)==null}.map{balances.getValue(it)}
    fun sum(v:List<Long>)=v.fold(0L,::checkedSum)
    val positions=catalog.portfolios.filter{it.enabled}.map{it.balance(asOf).total}
    val deals=catalog.ventureDeals.map{it.metrics(asOf)}.filter{it.status!=VentureStatus.Unfunded}.map{it.nav}
    return FireSourceSnapshot(sum(cash.filter{it>0}),sum(cash.filter{it<0}.map{Math.negateExact(it)}),
        if(positions.any{it==null})null else sum(positions.filterNotNull()),
        if(deals.any{it==null})null else sum(deals.filterNotNull()),
        sum(catalog.vehicles.map{vehicleBalance(it.id).coerceAtLeast(0)}),
        sum(catalog.loans.map{outstanding(it.id)}))
}
