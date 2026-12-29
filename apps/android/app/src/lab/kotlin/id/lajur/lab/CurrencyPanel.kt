package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

// All accepted ledger values are whole IDR. A change of language can
// change the display separators but must never revalue a book.
@Composable internal fun CurrencyPanel(book: Ledger) {
    val s=style
    val accounts=book.accounts
    var showAccounts by remember(book) { mutableStateOf(false) }
    var help by remember { mutableStateOf(false) }
    var guide by remember(help) { mutableStateOf(false) }
    Card {
        Label(s("Mata uang utama","Base currency"),13,true,s.muted,Modifier.semantics { heading() })
        Label(s("IDR · Rupiah Indonesia","IDR · Indonesian rupiah"),19,true)
        Label(s("Contoh","Example")+"  "+s.money(1250000L),15,true,s.blue,Modifier.testTag("currency-example"))
        Hairline()
        val toggle=s("Rekening yang memakai IDR","Accounts using IDR")
        CatalogRow(toggle,accounts.size.toString()+s(" rekening"," accounts"),glyph=LajurGlyph.Wallet,
            modifier=Modifier.testTag("currency-usage").semantics {
                stateDescription=if(showAccounts)s("Terbuka","Expanded") else s("Tertutup","Collapsed")
            },open={ showAccounts=!showAccounts })
        if (showAccounts) PanelList(Modifier.fillMaxWidth().heightIn(max=300.dp)) {
            itemsIndexed(accounts,key={_,account->account.id}) { i,account ->
                if(i>0) SheetRule()
                CatalogRow(account.name,s.accountKind(book.catalog.accounts[account.id]?.kind)+" · IDR",
                    account=account,modifier=Modifier.testTag("currency-account-"+account.id))
            }
        }
    }
    Card {
        Label(s("Belum ada mata uang tambahan","No additional currencies"),16,true)
        Label(s("Saat ini hanya rupiah yang tersedia. Nilai transaksi dicatat dalam rupiah penuh.",
            "Only IDR is available. Transactions are recorded in whole rupiah."),13,color=s.muted)
        Action(s("Tambah mata uang","Add currency"),Modifier.fillMaxWidth().testTag("currency-add"),enabled=false) {}
        Action(s("Cara kerja mata uang","How currency works"),Modifier.fillMaxWidth().testTag("currency-help").semantics {
            stateDescription=if(help)s("Terbuka","Expanded") else s("Tertutup","Collapsed")
        }) { help=!help }
        if (help) {
            Label(s("Saldo, anggaran, dan laporan memakai satu mata uang. Mengganti bahasa hanya mengubah format angka dan tanggal. Tidak ada konversi kurs.",
            "Balances, budgets and reports use one currency. Language changes only number and date formats. No exchange rates are applied."),
                14,modifier=Modifier.testTag("currency-explanation"))
            Action(if(guide)s("Tutup panduan","Close guide") else s("Panduan rupiah","Rupiah guide"),
                Modifier.fillMaxWidth().testTag("currency-more")) { guide=!guide }
            if(guide) Column(Modifier.fillMaxWidth().testTag("currency-guide"),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                Label(s("Satu nilai, dua format","One value, two formats"),14,true,modifier=Modifier.semantics{heading()})
                Label("Indonesia · Rp1.250.000\nEnglish · Rp1,250,000",14,true,s.blue)
                Label(s("Untuk mencatat transaksi, ketik 1250000. Aplikasi memisahkan ribuan sesuai bahasa. Jangan masukkan nominal mata uang asing sebagai rupiah.",
                    "Enter 1250000 to record this amount. Thousands separators follow the display language. Do not enter a foreign currency amount as rupiah."),13,color=s.muted)
            }
        }
    }
}
