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
        glyph=LajurGlyph.Transfer,modifier=Modifier.testTag("outside-review"),expanded=false,
        open=if(saving)null else ({task.outside=true}))
    else Card{
        Label(title,16,true)
        ValuePair(s.money(row.signed,true),Modifier.fillMaxWidth(),size=16){
            Label(row.note.ifBlank{row.category.name},14,true)
        }
        Label(if(row.outsideWallet)s("Masukkan kembali nominal ini ke laporan pemasukan atau pengeluaran.",
            "Include this amount in income or expense reports again.")else
            s("Keluarkan dari pemasukan, pengeluaran dan anggaran. Tidak ada uang yang dikirim.",
                "Exclude from income, expenses and budgets. No money will be sent."),13)
        ValuePair(s.money(book.balances.getValue(row.account)),Modifier.fillMaxWidth()){
            Label(s("Saldo tetap · ","Unchanged balance · ")+row.account.name,13,color=s.muted)
        }
        Action(title,Modifier.fillMaxWidth().testTag("outside-apply"),true,!saving){
            model.update{classifyOutside(book,row)}
        }
        Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("outside-cancel"),enabled=!saving){task.outside=false}
    }
}
