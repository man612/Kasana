package id.lajur.lab

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.checkedSum

private fun Style.registerIssue(issue:RegisterIssue)=when(issue){
    RegisterIssue.Width->invoke("Jumlah kolom berbeda","Column count differs")
    RegisterIssue.Account->invoke("Nama rekening tidak valid","Invalid account name")
    RegisterIssue.Currency->invoke("Mata uang bukan IDR atau tidak ditemukan","Unsupported or missing currency")
    RegisterIssue.Date->invoke("Tanggal di luar periode atau format salah","Date outside supported period or invalid")
    RegisterIssue.Amount->invoke("Nominal tidak valid / pecahan / nol","Invalid, fractional or zero amount")
    RegisterIssue.Direction->invoke("Jenis bukan Income/Expense","Unsupported direction")
    RegisterIssue.Metadata->invoke("Metadata terlalu panjang","Metadata too long")
    RegisterIssue.Opening->invoke("Saldo awal ganda atau setelah transaksi","Multiple or late opening balances")
    RegisterIssue.Transfer->invoke("Pasangan transfer tidak unik / hilang","Missing or ambiguous transfer counterpart")
}
@Composable internal fun RegisterImportPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style;val w=session.register
    val launcher=rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()){model.completeRegisterSelection(it)}
    @Composable fun Error(){
        if(w.issue!=null)Label(when(w.issue){
            CsvIssue.File->s("File tidak dapat dibaca.","Could not read the file.")
            CsvIssue.Format->s("Header/format tidak sesuai atau seluruh baris tidak didukung.","Header/format mismatch or no supported rows.")
            CsvIssue.Mapping->s("Periksa pemetaan.","Check mapping.")
            CsvIssue.Commit->s("Impor ditolak. Nama rekening mungkin sudah digunakan atau data tidak konsisten. Tidak ada saldo yang berubah.","Import rejected. Account names may already exist or data is inconsistent. No balances changed.")
        },13,color=s.red)
    }
    val result=w.result
    val preview=w.preview
    when{
        result!=null->{
            Card{
                Label(s("Migrasi selesai","Migration complete"),17,true)
                FittedRollingMoney(result.total,27)
                Label(s("Saldo seluruh rekening baru","Total balance of new accounts"),12,color=s.muted)
                CatalogGroup{
                    CatalogRow(s("Rekening dibuat","Accounts created"),result.accounts.toString());SheetRule()
                    CatalogRow(s("Transaksi biasa","Ordinary transactions"),result.transactions.toString());SheetRule()
                    CatalogRow(s("Transfer berpasangan","Paired transfers"),result.transfers.toString())
                }
            }
            Action(s("Lihat rekening","View accounts"),Modifier.fillMaxWidth().testTag("register-done"),true){model.update{copy(tab=Tab.Accounts,panel=null,register=RegisterWizard(),registerConfirm=false)}}
            Action(s("Batal seluruh migrasi","Undo entire migration"),Modifier.fillMaxWidth().testTag("register-undo")){
                model.update{copy(panel=null,register=RegisterWizard(),registerConfirm=false)}
                model.undo()
            }
        }
        preview==null->{
            var paste by remember(w.format){mutableStateOf(CsvPaste(TRADE_PASTE_LIMIT))}
            FormWithPinnedAction({
                Card{
                    Label(w.format.title,17,true)
                    Label(if(w.format==RegisterFormat.Ynab)s("Register.csv UTF-8. Saldo awal dan transfer timbal balik dipisahkan.","UTF-8 Register.csv. Opening balances and reciprocal transfers are separated.")else s("Ekspor Wallet CSV UTF-8 dengan pemisah titik koma. Income/Expense dan transfer dikenali dari format sumber.","UTF-8 semicolon Wallet CSV. Income/Expense and transfers are recognized from the source format."),13,color=s.muted)
                    Label(s("Rekening baru saja · IDR bulat · maksimal 2 MB / 2.000 baris · 12 periode lab.","New accounts only · whole IDR · up to 2 MB / 2,000 rows · 12 lab periods."),12,color=s.muted)
                    if(w.format==RegisterFormat.Ynab){
                        Label(s("Urutan tanggal pada CSV","CSV date order"),13,true)
                        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                            Action("DD/MM/YYYY",Modifier.weight(1f),session.registerDateOrder==CsvDateOrder.DayFirst){model.update{copy(registerDateOrder=CsvDateOrder.DayFirst)}}
                            Action("MM/DD/YYYY",Modifier.weight(1f),session.registerDateOrder==CsvDateOrder.MonthFirst){model.update{copy(registerDateOrder=CsvDateOrder.MonthFirst)}}
                        }
                    }
                    Action(s("Pilih file CSV","Choose CSV file"),Modifier.fillMaxWidth().testTag("register-file"),false,!session.saving){
                        if(model.prepareRegisterSelection())try{launcher.launch(arrayOf("text/*","application/csv","application/vnd.ms-excel"))}catch(_:Exception){model.failRegisterSelection()}
                    }
                }
                Label(s("Atau tempel isi CSV","Or paste CSV"),14,true)
                MultilineField(paste.text,if(w.format==RegisterFormat.Ynab)"Account,Date,Payee,Outflow,Inflow" else "account;date;type;amount;currency;category","register-paste"){paste=paste.edit(it)}
                CsvPasteProblem(paste)
                Error()
            },{
                Action(s("Periksa isi CSV","Review CSV"),Modifier.fillMaxWidth().testTag("register-read"),true,paste.ready&&!session.saving){model.pasteRegister(paste.text)}
            })
        }
        else->{
            val conflict=preview.names.any{name->ledger.accounts.any{it.name.equals(preview.accountName(name),true)}}
            val blocked=preview.problems.isNotEmpty()||conflict||preview.fingerprint in ledger.catalog.registerFingerprints
            FormWithPinnedAction({
                Card{
                    Label(s("Tinjau migrasi","Review migration"),16,true)
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        Column(Modifier.weight(1f)){Label(preview.names.size.toString(),22,true);Label(s("Rekening baru","New accounts"),12,color=s.muted)}
                        Column(Modifier.weight(1f)){Label(preview.ordinaryCount.toString(),22,true);Label(s("Transaksi","Transactions"),12,color=s.muted)}
                        Column(Modifier.weight(1f)){Label(preview.transferCount.toString(),22,true);Label(s("Transfer","Transfers"),12,color=s.muted)}
                    }
                    if(blocked)Label(s("Migrasi diblokir; perbaiki file atau konflik rekening sebelum melanjutkan.","Migration blocked; resolve file issues or account conflicts before continuing."),13,color=s.red)
                    if(preview.unknownCurrency)Label(s("Mata uang sebagian rekening YNAB tidak terdeteksi. Konfirmasi hanya jika semuanya IDR.","Some YNAB currencies are unknown. Confirm only if all are IDR."),13,color=s.red)
                }
                Label(s("Rekening yang akan dibuat","Accounts to create"),14,true)
                PanelList(Modifier.fillMaxWidth().heightIn(max=240.dp),verticalArrangement=Arrangement.spacedBy(8.dp)){
                    items(preview.names,key={it}){name->
                        val rows=preview.rows.filter{it.account==name}
                        val net=rows.fold(0L){sum,r->checkedSum(sum,r.signed)}
                        Card{
                            CatalogRow(preview.accountName(name),rows.count{!it.opening}.toString()+s(" transaksi"," rows"),net)
                            if(w.format==RegisterFormat.Ynab){
                                val opening=rows.filter{it.opening}.sumOf{it.signed}
                                Label(s("Saldo awal: ","Opening balance: ")+s.money(opening),12,color=s.muted)
                            }
                        }
                    }
                }
                if(preview.problems.isNotEmpty()){
                    Label(preview.problems.size.toString()+s(" masalah"," issues"),14,true,color=s.red)
                    PanelList(Modifier.fillMaxWidth().heightIn(max=200.dp),verticalArrangement=Arrangement.spacedBy(6.dp)){
                        items(preview.problems){p->Label(s("Baris ","Row ")+p.index+" · "+s.registerIssue(p.issue),13,color=s.red)}
                    }
                }
                Label(s("Kategori dan penerima yang cocok digunakan; metadata sumber lainnya tetap di catatan. Kategori yang tidak cocok memakai kategori bawaan. Seluruh migrasi dibatalkan jika ada baris yang tidak didukung.","Matching categories/payees are used; other source metadata is retained in notes. Unmatched categories use the default. Unsupported rows block the entire migration."),12,color=s.muted)
                if(!blocked)Row(verticalAlignment=Alignment.CenterVertically){
                    Label(s("Konfirmasi semua rekening IDR dan tujuan rekening baru","Confirm all accounts are IDR and new accounts are intended"),13,modifier=Modifier.weight(1f))
                    SmallToggle(session.registerConfirm,!session.saving,"register-confirm"){model.update{copy(registerConfirm=!registerConfirm)}}
                }
                Error()
            },{
                Action(s("Buat rekening dan impor","Create accounts and import"),Modifier.fillMaxWidth().testTag("register-commit"),true,!blocked&&session.registerConfirm&&!session.saving){model.commitRegister()}
            })
        }
    }
}
