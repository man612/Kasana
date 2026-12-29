package id.lajur.lab

import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import id.lajur.mobile.ShareKind
import id.lajur.mobile.ShareInvitationStatus

// Keep the task identifiers aligned with stores/onboarding.ts. A visit is
// distinct from evidence in the current book. Neither changes a web profile.
internal enum class StartTask(val group:Int,val code:String,val id:String,val en:String,val path:String){
    Account(0,"create-account","Buat rekening","Create an account","/accounts"),
    Entry(0,"add-transaction","Catat transaksi","Record a transaction","/transactions"),
    Transfer(1,"create-transfer","Transfer antar rekening","Transfer between accounts","/transactions"),
    Refund(1,"link-refund","Tautkan pengembalian dana","Link a refund","/transactions"),
    Group(1,"link-transactions","Kelompokkan transaksi","Group transactions","/transaction-groups"),
    Split(1,"split-transaction","Bagi transaksi per kategori","Split a transaction","/transactions"),
    Outside(1,"mark-transfer-out","Tandai transfer luar buku","Mark an external transfer","/transactions"),
    Category(2,"create-category","Buat kategori","Create a category","/settings/categories"),
    Tag(2,"create-tag","Buat tag","Create a tag","/settings/tags"),
    Tracker(2,"create-tracker","Buat pelacak","Create a tracker","/planned/trackers"),
    Accounts(2,"create-account-group","Kelompokkan rekening","Group accounts","/settings/accounts"),
    Reminder(2,"setup-tag-reminder","Atur pengingat tag","Set a tag reminder","/settings/tags"),
    Recurring(2,"create-subscription","Buat langganan","Create a subscription","/planned/recurring-payments"),
    Csv(3,"import-csv","Impor berkas CSV","Import CSV","/settings/data-management/import/csv"),
    Annual(4,"view-annual-overview","Buka analisis","Open analytics","/analytics"),
    Flow(4,"view-cash-flow","Lihat arus kas","View cash flow","/analytics/cash-flow"),
    Features(5,"review-ai-features","Tinjau fitur AI","Review AI features","/settings/ai/features"),
    Models(5,"configure-ai","Atur profil AI uji","Set up a test AI profile","/settings/ai/models"),
    Invite(6,"invite-household-member","Undang anggota uji","Invite a test member","/settings/household"),
    Share(6,"share-account","Bagikan rekening","Share an account","/accounts")
}

internal fun Session.guideEvidence(book:Ledger):Set<StartTask> = buildSet {
    if(book.manualAccounts().isNotEmpty())add(StartTask.Account)
    if(book.entries.any{it.isCashFlow})add(StartTask.Entry)
    val accounts=book.manualAccounts().map{it.id}.toSet()
    val incoming=book.entries.asSequence().filter{it.account.id in accounts && it.transfer!=null && it.signed>0}
        .associate{requireNotNull(it.transfer) to it.account.id}
    if(book.entries.any{it.account.id in accounts && it.signed<0 && it.transfer!=null &&
        incoming[it.transfer]?.let{target->target!=it.account.id}==true})add(StartTask.Transfer)
    if(book.entries.any{it.outsideWallet})add(StartTask.Outside)
    if(book.refunds.any{it.original!=null})add(StartTask.Refund)
    if(book.catalog.groups.any{it.transactionIds.size>=2})add(StartTask.Group)
    if(book.entries.any{it.splits.size>=2})add(StartTask.Split)
    if(book.categories.any{!it.protected && it.type=="custom"})add(StartTask.Category)
    if(book.catalog.tags.any{!coreTag(it.name)})add(StartTask.Tag)
    if(tagAlerts.any{alert->book.catalog.tags.any{it.id==alert.tag}})add(StartTask.Reminder)
    if(book.catalog.trackers.isNotEmpty())add(StartTask.Tracker)
    if(book.catalog.accountGroups.isNotEmpty())add(StartTask.Accounts)
    if(book.bills.any{it.type==BillType.Subscription})add(StartTask.Recurring)
    if(book.catalog.csvBatches.isNotEmpty())add(StartTask.Csv)
    if(aiConfiguration.profiles.isNotEmpty())add(StartTask.Models)
    if(resourceInvites.any{it.access.kind==ShareKind.Account && it.resourceId in accounts &&
        it.statusAt(System.currentTimeMillis())==ShareInvitationStatus.Pending})add(StartTask.Share)
    if(sharingLab.sent.any{it.access.kind==ShareKind.Household &&
        it.statusAt(System.currentTimeMillis()) in setOf(ShareInvitationStatus.Pending,ShareInvitationStatus.Accepted)})
        add(StartTask.Invite)
}

private fun StartTask.available(beta:Boolean) =
    !beta || (this!=StartTask.Features && this!=StartTask.Models)

private fun Style.step(task:StartTask,needsAccount:Boolean):String = when(task){
    StartTask.Account -> invoke("Beri nama dan isi saldo awal.","Enter a name and opening balance.")
    StartTask.Entry -> invoke("Pilih uang masuk atau keluar, lalu isi nominal.","Choose income or expense and enter an amount.")
    StartTask.Transfer -> if(needsAccount)invoke("Buat rekening kedua dahulu.","Add a second account first.")
        else invoke("Pilih rekening asal dan tujuan.","Choose the source and destination accounts.")
    StartTask.Refund -> invoke("Buka uang masuk, lalu pilih pengeluaran asal.","Open the incoming payment and link the original expense.")
    StartTask.Group -> invoke("Gabungkan catatan untuk satu keperluan.","Keep related entries together.")
    StartTask.Split -> invoke("Isi nominal lalu pilih Bagi transaksi.","Enter the amount, then split the transaction.")
    StartTask.Outside -> invoke("Buka detail transaksi, lalu tandai transfer luar buku.","Open a transaction and mark it as an external transfer.")
    StartTask.Category -> invoke("Pisahkan belanja, makan dan kebutuhan lain.","Separate groceries, meals and other costs.")
    StartTask.Tag -> invoke("Beri penanda, misalnya Liburan.","Add a label such as Vacation.")
    StartTask.Tracker -> invoke("Pantau pengeluaran sesuai batas pilihanmu.","Track spending against a limit.")
    StartTask.Accounts -> invoke("Lihat total beberapa rekening sekaligus.","See the total across several accounts.")
    StartTask.Reminder -> invoke("Pilih tag, lalu buka pengingat.","Choose a tag, then open reminders.")
    StartTask.Recurring -> invoke("Pilih nominal dan jadwal tagihan.","Set a bill amount and schedule.")
    StartTask.Csv -> invoke("Pilih berkas, lalu periksa kolom transaksi.","Choose a file and review the columns.")
    StartTask.Annual -> invoke("Pilih laporan yang ingin dilihat.","Choose a report to explore.")
    StartTask.Flow -> invoke("Bandingkan uang masuk dan keluar.","Compare money in and out.")
    StartTask.Features -> invoke("Lihat fungsi yang tersedia di simulasi.","See the features available in the demo.")
    StartTask.Models -> invoke("Pilih model untuk simulasi lokal.","Choose a model for the local demo.")
    StartTask.Invite -> invoke("Coba undangan dengan anggota contoh.","Practice inviting a sample member.")
    StartTask.Share -> invoke("Buka rincian rekening dan periksa izin akses.","Open account details and review permissions.")
}

internal fun Session.startTask(book:Ledger,task:StartTask):Session{
    if(!task.available(freeBeta) || panel!=Panel.Directory || settingsIndex || ledger!==book || !sectionReady())return this
    val next=when(task){
        StartTask.Account->copy(panel=Panel.AccountCreate,saveFailed=false)
        StartTask.Entry,StartTask.Split,StartTask.Transfer->{
            val current=general.draft(book)
            val target=book.manualAccounts().firstOrNull{it.id!=current.from.id}
            if(task==StartTask.Transfer && target==null)return copy(panel=Panel.AccountCreate,saveFailed=false)
            val form=when(task){
                StartTask.Transfer->current.copy(kind=Kind.Transfer,to=target)
                StartTask.Split->current.copy(kind=Kind.Expense)
                else->current
            }
            copy(panel=Panel.Editor,draft=form,original=form,saved=false,saveFailed=false,
                createMore=false,appliedTemplateId=null,entryOrigin=null,receipt=null,receiptOrigin=null)
        }
        StartTask.Share->copy(panel=Panel.AccountDetail,selectedAccountId=general.source(book).id,groupReturnId=null)
        StartTask.Refund->openJournal(JournalFilter(kind=Kind.Income))
        else->openInternalPath(task.path,book)
    }
    return if(next===this || next.panel==Panel.NotFound)this else next.copy(guideVisited=guideVisited+task)
}

@Composable internal fun StartGuide(book:Ledger,model:LabModel,close:()->Unit){
    val s=style
    val session=model.state.collectAsStateWithLifecycle().value
    val present=remember(book,session.aiConfiguration,session.sharingLab,session.tagAlerts,session.resourceInvites){session.guideEvidence(book)}
    val tasks=remember(session.freeBeta){StartTask.entries.filter{it.available(session.freeBeta)}}
    val knownCount=tasks.count{it in present}
    val needsAccount=remember(book){book.manualAccounts().size<2}
    val groups=listOf(s("Mulai","Start"),s("Transaksi lanjutan","Advanced transactions"),
        s("Pengaturan buku","Organize your book"),s("Impor","Import"),s("Analisis","Analytics"),
        s("AI","AI"),s("Berbagi","Sharing"))
    var remaining by remember{mutableStateOf(false)}
    BackHandler(onBack=close)
    Action(s("Kembali ke menu","Back to menu"),Modifier.fillMaxWidth().testTag("guide-back")){close()}
    LazyColumn(Modifier.fillMaxSize().testTag("guide-list"),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        item("progress"){
            Label(s("Mau melakukan apa?","What would you like to do?"),18,true,
                modifier=Modifier.semantics{heading()})
            Label(if(session.startedEmpty)s("Pilih langkah untuk membuka menunya.","Choose a task to open its screen.")
                else s("Buku contoh sudah berisi beberapa transaksi.","This sample book already has some entries."),
                13,color=s.muted,modifier=Modifier.padding(vertical=LajurSpacing.compact))
            ChoiceCheck(s("Sembunyikan yang sudah ada ($knownCount)","Hide existing items ($knownCount)"),remaining,
                Modifier.fillMaxWidth().testTag("guide-filter")){remaining=!remaining}
        }
        for((index,title) in groups.withIndex()){
            val rows=tasks.filter{it.group==index && (!remaining || it !in present)}
            if(rows.isNotEmpty()){
                item("heading-"+index){
                    Label(title,15,true,modifier=Modifier.padding(top=6.dp).semantics{heading()})
                }
                for(task in rows)item(task.code){
                    val hint=s.step(task,needsAccount)
                    CatalogGroup{
                        CatalogRow(s(task.id,task.en),hint,
                            modifier=Modifier.testTag("guide-"+task.code),
                            open={model.update{startTask(book,task)}})
                    }
                }
            }
        }
    }
}
