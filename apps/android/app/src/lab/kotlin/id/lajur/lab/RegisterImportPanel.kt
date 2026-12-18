package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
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
    ImportPicker(session,model)
    @Composable fun Error(){
        if(w.issue!=null)Label(when(w.issue){
            CsvIssue.File->s("File tidak terbaca utuh. Pilih ulang file asli.","Could not read the complete file. Choose the original again.")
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
            Action(s("Lihat rekening","View accounts"),Modifier.fillMaxWidth().testTag("register-done"),true){model.update{copy(tab=Tab.Accounts,panel=null,register=RegisterWizard(),registerConsent=null)}}
            Action(s("Batal seluruh migrasi","Undo entire migration"),Modifier.fillMaxWidth().testTag("register-undo")){
                model.update{copy(panel=null,register=RegisterWizard(),registerConsent=null)}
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
                        model.prepareImport(session.panel)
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
            val blocked=!preview.ready || !preview.applies(session)
            val consent=session.registerConsent?.takeIf{it.preview===preview}
            val reason=when{
                !preview.applies(session)->s("Buku berubah. Periksa ulang file.","Book changed. Review the file again.")
                preview.replay->s("File ini sudah diimpor. Tidak ada perubahan.","Already imported. Nothing changed.")
                preview.full->s("Batas 100 rekening per file atau 100 migrasi tercapai.","Limit of 100 accounts per file or 100 migrations reached.")
                preview.conflict->s("Nama rekening sudah dipakai. Periksa daftar rekening.","Account name in use. Check the account list.")
                preview.problems.isNotEmpty() || preview.rows.isEmpty()->s("Perbaiki file sebelum melanjutkan.","Correct the file before continuing.")
                else->null
            }
            FormWithPinnedAction({
                Card{
                    PanelHeading(LajurGlyph.Layers,w.format.title,if(blocked)s("Migrasi ditahan","Migration on hold") else s("Saldo gabungan rekening baru","Combined balance of new accounts"))
                    if(!blocked)FittedRollingMoney(preview.total,27,modifier=Modifier.testTag("register-total"))
                    SheetRule()
                    ValuePair(preview.names.size.toString()){Label(s("Rekening baru","New accounts"),13,color=s.muted)}
                    ValuePair(preview.ordinaryCount.toString()){Label(s("Transaksi biasa","Ordinary entries"),13,color=s.muted)}
                    ValuePair(preview.transferCount.toString()){Label(s("Transfer berpasangan","Paired transfers"),13,color=s.muted)}
                    if(preview.unknownCurrency)Label(s("Mata uang belum diketahui. Pastikan semua rekening memakai IDR.","Unknown currency. Check that every account uses IDR."),13,color=symbolColor(LajurGlyph.Clock))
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
                Label(s("Rekening lama tetap. Kategori yang tidak cocok masuk ke kategori bawaan.",
                    "Existing accounts stay unchanged. Unmatched categories use the default."),12,color=s.muted)
                Error()
            },{
                if(reason!=null)Label(reason,13,true,s.red,Modifier.testTag("register-blocked").semantics{liveRegion=LiveRegionMode.Polite})
                else if(!blocked)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(12.dp)){
                    val confirm=s("Buat rekening baru dalam IDR","Create new IDR accounts")
                    Label(confirm,13,true,modifier=Modifier.weight(1f))
                    SmallToggle(consent!=null,!session.saving,"register-confirm",confirm){
                        model.confirmRegister(preview,consent)
                    }
                }
                Action(s("Buat rekening dan impor","Create accounts and import"),Modifier.fillMaxWidth().testTag("register-commit"),
                    true,!blocked&&consent!=null&&!session.saving){consent?.let(model::commitRegister)}
            })
        }
    }
}
