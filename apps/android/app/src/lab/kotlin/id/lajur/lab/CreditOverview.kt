package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import androidx.lifecycle.compose.collectAsStateWithLifecycle

internal enum class CreditBasis { Debt, Available }
internal data class CreditPosition(val limit:BigInteger,val used:BigInteger) {
    val available=(limit-used).max(BigInteger.ZERO)
    val excess=(used-limit).max(BigInteger.ZERO)
    val percent=contributionPercent(used,limit)
}
internal fun creditPosition(balance:Long,limit:Long,basis:CreditBasis):CreditPosition {
    require(limit>0)
    val cap=limit.toBigInteger()
    val drawn=if(basis==CreditBasis.Debt) -balance.toBigInteger() else cap-balance.toBigInteger()
    return CreditPosition(cap,drawn.max(BigInteger.ZERO))
}
@Composable internal fun CreditOverview(book:Ledger,model:LabModel,only:Account?=null){
    val s=style
    val accounts=remember(book,only) {
        book.manualAccounts().filter { (if(only==null)!book.isArchived(it.id) else it==only) && (book.catalog.accounts[it.id]?.creditLimit?:0L)>0 }
    }
    if(accounts.isEmpty())return
    var expanded by remember(book,only){mutableStateOf(false)}
    val session by model.state.collectAsStateWithLifecycle()
    val availableIds=session.general.availableCreditIds
    val positions=remember(availableIds,accounts,book){
        accounts.associateWith { a ->
            creditPosition(book.balances.getValue(a),book.catalog.accounts.getValue(a.id).creditLimit,
                if(a.id in availableIds)CreditBasis.Available else CreditBasis.Debt)
        }
    }
    Card {
        CatalogRow(s("Pemakaian kredit","Credit usage"),
            if (only==null) accounts.size.toString()+s(" rekening dengan limit"," accounts with limits")
            else s("Simulasi berdasarkan saldo","Estimate from balance"),
            glyph=LajurGlyph.Wallet,modifier=Modifier.testTag("credit-usage"),open={expanded=!expanded})
        if(expanded){
            Label(s("Centang hanya jika saldo menunjukkan sisa limit. Jika tidak, saldo negatif dihitung sebagai utang. Simulasi ini tidak mengubah saldo.",
                "Check only accounts whose balance shows remaining credit. Otherwise a negative balance counts as debt. This estimate leaves balances unchanged."),13,color=s.muted)
            for ((a,value) in positions) {
                SheetRule()
                CatalogRow(a.name,s("Saldo adalah sisa limit","Balance is available credit"),selected=a.id in availableIds,
                    multiple=true,modifier=Modifier.testTag("credit-basis-"+a.id),open={
                        model.update{
                            if(ledger!==book || !sectionReady())this else {
                                val ids=general.availableCreditIds
                                copy(general=general.copy(availableCreditIds=if(a.id in ids)ids-a.id else ids+a.id))
                            }
                        }
                    })
                if (LocalMaskedBalances.current) {
                    PrivateDigits(14)
                    continue
                }
                Label(s("Terpakai ","Used ")+s.grossMoney(value.used)+" · "+value.percent+"%",16,true,
                    modifier=Modifier.testTag("credit-used-"+a.id))
                RatioRail(listOf(value.used.min(value.limit).toDouble() to s.blue,value.available.toDouble() to s.field))
                Label(s("Sisa ","Remaining ")+s.grossMoney(value.available)+" · "+s("Limit ","Limit ")+s.grossMoney(value.limit),13,color=s.muted)
                if(value.excess.signum()>0)Label(s("Melebihi limit ","Over limit by ")+s.grossMoney(value.excess),14,true,s.red)
            }
            if(accounts.size>1 && !LocalMaskedBalances.current) {
                SheetRule()
                val sum=positions.values.fold(BigInteger.ZERO){total,pos->total+pos.used}
                val limits=positions.values.fold(BigInteger.ZERO){total,pos->total+pos.limit}
                Label(s("Total terpakai","Total drawn")+" · "+contributionPercent(sum,limits)+"%",14,true)
                Label(s.grossMoney(sum)+" / "+s.grossMoney(limits),16,true)
            }
        }
    }
}
