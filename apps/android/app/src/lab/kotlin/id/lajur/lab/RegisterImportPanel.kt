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
    RegisterIssue.AmbiguousAmount->invoke("Pemisah angka ambigu. Tulis rupiah tanpa titik atau koma, misalnya 12000.",
        "Ambiguous separator. Use whole rupiah without periods or commas, for example 12000.")
    RegisterIssue.Direction->invoke("Jenis bukan Income/Expense","Unsupported direction")
    RegisterIssue.Metadata->invoke("Metadata terlalu panjang","Metadata too long")
    RegisterIssue.Opening->invoke("Saldo awal ganda atau setelah transaksi","Multiple or late opening balances")
    RegisterIssue.Transfer->invoke("Pasangan transfer tidak unik / hilang","Missing or ambiguous transfer counterpart")
}
@Composable internal fun RegisterImportPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style;val w=session.register
    @Composable fun Error(){
        if(w.issue!=null)Label(when(w.issue){
            CsvIssue.File->s("File tidak terbaca utuh. Pilih ulang file asli.","Could not read the complete file. Choose the original again.")
            CsvIssue.Format->s("Kolom tidak cocok. Pilih file transaksi yang menyertakan nama rekening dan tanggal.","Check that the transaction file includes account and date columns.")
            CsvIssue.Mapping->s("Periksa pemetaan.","Check mapping.")
            CsvIssue.Commit->s("Impor ditolak. Nama rekening mungkin sudah digunakan atau data tidak konsisten. Tidak ada saldo yang berubah.","Import rejected. Account names may already exist or data is inconsistent. No balances changed.")
        },13,color=s.red)
    }
    val result=w.result
    val preview=w.preview
    val draft=if(result==null)remember(w.format,ledger){ImportDraft()} else null
    when{
        result!=null->{
            ImportChoiceForm({
                ImportStorageNotice(session,model)
                Card{
                    PanelHeading(LajurGlyph.Wallet,w.format.title,s("Saldo rekening baru","New account balance"),s.green)
                    FittedRollingMoney(result.total,27)
                    SheetRule()
                    ValuePair(result.accounts.toString()){Label(s("Rekening baru","New accounts"),13,color=s.muted)}
                    ValuePair(result.transactions.toString()){Label(s("Transaksi","Transactions"),13,color=s.muted)}
                    if(result.transfers>0)ValuePair(result.transfers.toString()){Label(s("Transfer berpasangan","Paired transfers"),13,color=s.muted)}
                }
                Action(s("Urungkan impor","Undo import"),Modifier.fillMaxWidth().testTag("register-undo")){
                    model.finishRegister(w,true)
                }
            },{
                Action(s("Lihat rekening","View accounts"),Modifier.fillMaxWidth().testTag("register-done"),true){model.finishRegister(w,false)}
            })
        }
        preview==null->{
            val ynab=w.format==RegisterFormat.Ynab
            ImportEntry(session,model,if(ynab)s("Riwayat transaksi","Transaction history") else "Wallet CSV",
                if(ynab)s("Register YNAB · CSV atau TSV","YNAB Register · CSV or TSV") else s("Rekening baru · Rupiah","New accounts · IDR"),
                (if(ynab)s("Pilih file transaksi YNAB, bukan anggaran. Impor membuat rekening baru. Saldo awal dan pasangan transfer dipisahkan.",
                    "Use the YNAB transaction file, not the budget. Import creates new accounts. Opening balances and transfer pairs are separated.")
                else s("Gunakan ekspor Wallet dengan pemisah titik koma.","Use a semicolon-separated Wallet export."))+
                    s(" Gunakan data contoh UTF-8, rupiah bulat, hingga 2 MiB dan 2.000 baris dalam 12 periode.",
                        " Use sample UTF-8 data, whole IDR, up to 2 MiB and 2,000 rows in 12 periods."),
                if(ynab)"Account,Date,Payee,Outflow,Inflow" else "account;date;type;amount;currency;category",
                "register-file","register-paste","register-read",model::pasteRegister,allowTsv=ynab,draft=draft,options={
                    if(ynab){
                        Label(s("Format tanggal di file","Date format in file"),13,true,modifier=Modifier.padding(top=6.dp))
                        RegisterDateOptions(session.registerDateOrder,!session.saving){order->
                            model.update{copy(registerDateOrder=order,register=register.copy(issue=null))}
                        }
                    }
                }){Error()}
        }
        else->{
            if(w.inspecting && preview.ready && preview.book===ledger){
                RegisterItems(preview){
                    model.update{if(panel==Panel.RegisterImport && register===w)back() else this}
                }
                return
            }
            val blocked=!preview.ready || !preview.applies(session)
            val consent=session.registerConsent?.takeIf{it.preview===preview}
            val reason=when{
                !preview.applies(session)->s("Buku berubah. Periksa ulang file.","Book changed. Review the file again.")
                preview.replay->s("File ini sudah diimpor. Tidak ada perubahan.","Already imported. Nothing changed.")
                preview.problems.isNotEmpty() || preview.rows.isEmpty()->s("Perbaiki data untuk melanjutkan.","Correct the data to continue.")
                preview.full->s("Batas 100 rekening per file atau 100 migrasi tercapai.","Limit of 100 accounts per file or 100 migrations reached.")
                preview.conflict->s("Nama rekening sudah dipakai. Periksa daftar rekening.","Account name in use. Check the account list.")
                else->null
            }
            ImportChoiceForm({
                if(w.example!=null && w.alternate!=null && !preview.replay && preview.applies(session)){
                    val sample=w.example
                    val day=preview.order==CsvDateOrder.DayFirst
                    val current=if(day)sample.dayFirst else sample.monthFirst
                    val other=if(day)sample.monthFirst else sample.dayFirst
                    fun display(date:java.time.LocalDate?)=if(date==null)s("Tidak valid","Invalid") else s.day(date)+" "+date.year
                    Card(Modifier.testTag("register-date-example")){
                        Label(s("Cek tanggal","Check the date")+" · #"+sample.index,13,true,color=s.muted)
                        Label(sample.input+" → "+display(current),16,true,
                            modifier=Modifier.testTag("register-date-reading").semantics{liveRegion=LiveRegionMode.Polite})
                        val choice=if(other!=null)s("Gunakan ","Use ")+display(other) else
                            if(day)s("Bulan dulu","Month first")else s("Hari dulu","Day first")
                        Action(choice,Modifier.fillMaxWidth().testTag("register-switch-date"),enabled=!session.saving){
                            model.switchRegisterDates(w)
                        }
                    }
                }
                if(preview.problems.isNotEmpty()){
                    Card(Modifier.testTag("register-issues")){
                        Label(s("Perlu diperbaiki","Needs attention")+" · "+preview.problems.size,15,true,
                            modifier=Modifier.semantics{heading()})
                        PanelList(Modifier.fillMaxWidth().heightIn(max=200.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                            items(preview.problems){p->
                                Column(Modifier.fillMaxWidth().semantics(mergeDescendants=true){},
                                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(3))){
                                    Label(s("Data ke-","Data row ")+p.index,12,true,color=s.red)
                                    Label(s.registerIssue(p.issue),14)
                                }
                            }
                        }
                    }
                }
                if(preview.rows.isNotEmpty() && !preview.replay)Card{
                    PanelHeading(LajurGlyph.Layers,w.format.title,if(blocked)s("Impor ditahan","Import on hold") else s("Saldo setelah impor","Balance after import"))
                    if(!blocked)FittedRollingMoney(preview.total,27,modifier=Modifier.testTag("register-total"))
                    SheetRule()
                    if(!blocked && preview.firstDate!=null && preview.lastDate!=null){
                        val first=preview.firstDate
                        val last=preview.lastDate
                        val period=if(first==last)s.day(first)+" "+first.year else
                            s.day(first)+(if(first.year!=last.year)" "+first.year else "")+" – "+s.day(last)+" "+last.year
                        ValuePair(period,Modifier.testTag("register-period")){Label(s("Tanggal","Dates"),13,color=s.muted)}
                    }
                    ValuePair(preview.names.size.toString()){Label(s("Rekening baru","New accounts"),13,color=s.muted)}
                    ValuePair(preview.ordinaryCount.toString()){Label(s("Transaksi","Transactions"),13,color=s.muted)}
                    if(preview.transferCount>0)ValuePair(preview.transferCount.toString()){Label(s("Transfer berpasangan","Paired transfers"),13,color=s.muted)}
                    if(!blocked && preview.unknownCurrency)Label(s("Mata uang belum diketahui. Pastikan semua rekening memakai IDR.","Unknown currency. Check that every account uses IDR."),13,color=symbolColor(LajurGlyph.Clock))
                }
                if(!blocked)RegisterMovementSummary(preview){model.inspectRegister(preview)}
                if(preview.replay)Card{
                    PanelHeading(LajurGlyph.Shield,w.format.title,s("Salinan terdeteksi","Duplicate detected"),s.blue)
                    Label(s("Rekening dan transaksi yang sama tidak ditambahkan lagi.",
                        "Matching accounts and entries were not added again."),14)
                }
                if(blocked)Action(if(draft?.manual==true)s("Edit teks","Edit text")else s("Ganti file","Change file"),
                    Modifier.fillMaxWidth().testTag("register-retry"),true,!session.saving){
                    model.update{if(panel==Panel.RegisterImport && register.preview===preview)back() else this}
                }
                if(!blocked && preview.names.isNotEmpty())PanelHeading(LajurGlyph.Wallet,s("Rincian rekening","Account details"),w.format.title)
                if(!blocked && preview.names.isNotEmpty())PanelList(Modifier.fillMaxWidth().heightIn(max=240.dp),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    items(preview.names,key={it}){name->
                        val rows=preview.byAccount.getValue(name)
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
                if(!blocked)Label(s("Rekening lama tetap. Kategori yang tidak cocok masuk ke kategori bawaan.",
                    "Existing accounts stay unchanged. Unmatched categories use the default."),12,color=s.muted)
                Error()
            },{
                if(reason!=null)Label(reason,13,true,if(preview.replay)s.muted else s.red,Modifier.testTag("register-blocked").semantics{liveRegion=LiveRegionMode.Polite})
                else if(!blocked)Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,
                    horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                    val confirm=if(preview.unknownCurrency)s("Semua nominal dalam rupiah. Buat rekening baru.",
                        "All amounts are in IDR. Create new accounts.")else s("Buat rekening baru dalam IDR","Create new IDR accounts")
                    Label(confirm,13,true,modifier=Modifier.weight(1f))
                    SmallToggle(consent!=null,!session.saving,"register-confirm",confirm){
                        model.confirmRegister(preview,consent)
                    }
                }
                Action(s("Konfirmasi impor","Confirm import"),Modifier.fillMaxWidth().testTag("register-commit"),
                    true,!blocked&&consent!=null&&!session.saving){consent?.let(model::commitRegister)}
            })
        }
    }
}
