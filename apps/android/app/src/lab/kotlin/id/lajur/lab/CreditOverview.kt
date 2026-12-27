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
        if(only==null) CatalogRow(s("Pemakaian kredit","Credit usage"),
            accounts.size.toString()+s(" rekening dengan limit"," accounts with limits"),
            glyph=LajurGlyph.Wallet,modifier=Modifier.testTag("credit-usage"),expanded=expanded,open={expanded=!expanded})
        if(expanded || only!=null){
            if(only==null)Label(s("Centang hanya jika saldo menunjukkan sisa limit. Jika tidak, saldo negatif dihitung sebagai utang. Simulasi ini tidak mengubah saldo.",
                "Check only accounts whose balance shows remaining credit. Otherwise a negative balance counts as debt. This estimate leaves balances unchanged."),13,color=s.muted)
            for ((a,value) in positions) {
                if(only==null)SheetRule()
                val usesAvailable=a.id in availableIds
                val caption=if(usesAvailable)s("Saldo menunjukkan sisa limit","Balance represents available credit")
                    else s("Saldo negatif dihitung sebagai utang","A negative balance counts as debt")
                if(only!=null){
                    Label(s("Kredit terpakai","Credit used")+" · "+(if(s.masked)MASKED_AMOUNT else value.percent.toString()+"%"),13,true,s.muted)
                    BookBalanceAmount(value.used,30,Modifier.testTag("credit-used-"+a.id))
                    RatioRail(listOf(value.used.min(value.limit).toDouble() to s.blue,value.available.toDouble() to s.field))
                    ReceiptField(s("Sisa limit","Available credit"),s.grossMoney(value.available))
                    ReceiptField(s("Limit kredit","Credit limit"),s.grossMoney(value.limit))
                    if(value.excess.signum()>0)Label(s("Melebihi limit ","Over limit by ")+s.grossMoney(value.excess),14,true,s.red)
                    SheetRule()
                    ReceiptField(s("Saldo akun","Account balance"),s.money(book.balances.getValue(a)))
                }
                CatalogRow(if(only==null)a.name else s("Saldo adalah sisa limit","Balance is available credit"),
                    if(only==null)s("Saldo adalah sisa limit","Balance is available credit") else null,selected=usesAvailable,
                    multiple=true,modifier=Modifier.testTag("credit-basis-"+a.id),open={
                        model.update{
                            if(ledger!==book || !sectionReady())this else {
                                val ids=general.availableCreditIds
                                copy(general=general.copy(availableCreditIds=if(a.id in ids)ids-a.id else ids+a.id))
                            }
                        }
                    })
                if(only!=null){
                    Label(caption+s(". Saldo akun tidak berubah.",". Your account balance stays the same."),13,color=s.muted)
                    continue
                }
                Label(s("Terpakai ","Used ")+s.grossMoney(value.used)+" · "+(if(s.masked) MASKED_AMOUNT else value.percent.toString()+"%"),16,true,
                    modifier=Modifier.testTag("credit-used-"+a.id))
                RatioRail(listOf(value.used.min(value.limit).toDouble() to s.blue,value.available.toDouble() to s.field))
                Label(s("Sisa ","Remaining ")+s.grossMoney(value.available)+" · "+s("Limit ","Limit ")+s.grossMoney(value.limit),13,color=s.muted)
                if(value.excess.signum()>0)Label(s("Melebihi limit ","Over limit by ")+s.grossMoney(value.excess),14,true,s.red)
            }
            if(accounts.size>1) {
                SheetRule()
                val sum=positions.values.fold(BigInteger.ZERO){total,pos->total+pos.used}
                val limits=positions.values.fold(BigInteger.ZERO){total,pos->total+pos.limit}
                Label(s("Total terpakai","Total drawn")+" · "+(if(s.masked) MASKED_AMOUNT else contributionPercent(sum,limits).toString()+"%"),14,true)
                Label(s.grossMoney(sum)+" / "+s.grossMoney(limits),16,true)
            }
        }
    }
}
