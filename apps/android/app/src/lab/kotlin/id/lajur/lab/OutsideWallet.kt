package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

// An external wallet is absent from this book. Preserve the single posting,
// never invent a counterpart or turn it into a balance adjustment.
internal fun Ledger.canClassifyOutside(row:Entry):Boolean =
    row in entries && if(row.outsideWallet) row.account in manualAccounts() else optimizationEligible(row)

internal fun Session.classifyOutside(book:Ledger,row:Entry):Session{
    if(!sectionReady() || panel!=Panel.Receipt || ledger!==book || receipt!=row || !book.canClassifyOutside(row))return this
    val changed=row.copy(outsideWallet=!row.outsideWallet)
    val next=runCatching{
        book.copy(entries=book.entries.map{if(it.id==row.id)changed else it}).reconcileTrackers()
    }.getOrNull() ?:return this
    return copy(ledger=next,receipt=null,receiptOrigin=null,panel=null,tab=Tab.Journal,
        undoLedger=book,saved=true,saveFailed=false,correctionUndoAccountId=null)
}

@Composable internal fun OutsideWallet(row:Entry,book:Ledger,model:LabModel,task:ReceiptTask,saving:Boolean){
    val s=style
    androidx.activity.compose.BackHandler(task.outside){if(!saving)task.outside=false}
    val title=if(row.outsideWallet)s("Kembalikan ke arus kas","Include in cash flow again")
        else s("Tandai transfer luar buku","Mark as outside-wallet transfer")
    if(!task.outside) CatalogRow(title,s("Hanya mengubah laporan","Changes reporting only"),
        glyph=LajurGlyph.Transfer,modifier=Modifier.testTag("outside-review"),
        open=if(saving)null else ({task.outside=true}))
    else {
        DetailHeading(s("Transfer luar buku","External transfer"),"outside-cancel",enabled=!saving){task.outside=false}
        Card {
            ValuePair(s.money(row.signed,true),Modifier.fillMaxWidth(),size=16){
                Label(row.note.ifBlank{row.category.name},14,true)
            }
            Label(row.account.name+" · "+s.day(row.date)+" "+row.date.year,13,color=s.muted)
            Hairline()
            Label(s("Dampak pada laporan","Effect on reports"),14,true)
            Label(if(row.outsideWallet)s("Nominal ini akan dihitung kembali sebagai pemasukan atau pengeluaran.",
                "This amount will count as income or spending again.") else
                s("Nominal ini tidak akan dihitung dalam pemasukan, pengeluaran, atau anggaran.",
                    "This amount will no longer count towards income, expenses or budgets."),14)
            Hairline()
            ValuePair(s.money(book.balances.getValue(row.account)),Modifier.fillMaxWidth()){
                Label(s("Saldo tetap","Unchanged balance"),14,true)
            }
            Label(s("Tidak ada uang yang dikirim.","No money will be sent."),13,color=s.muted)
        }
        Action(title,Modifier.fillMaxWidth().testTag("outside-apply"),true,!saving){
            model.update{classifyOutside(book,row)}
        }
    }
}
