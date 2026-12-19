package id.lajur.lab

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
internal enum class StartTask(val group:Int,val code:String,val id:String,val en:String,val path:String?){
    Account(0,"create-account","Buat rekening","Create an account","/accounts"),
    Entry(0,"add-transaction","Catat transaksi","Record a transaction","/transactions"),
    Transfer(1,"create-transfer","Transfer antar rekening","Transfer between accounts","/transactions"),
    Refund(1,"link-refund","Tautkan pengembalian dana","Link a refund","/transactions"),
    Group(1,"link-transactions","Kelompokkan transaksi","Group transactions","/transaction-groups"),
    Split(1,"split-transaction","Bagi transaksi per kategori","Split a transaction","/transactions"),
    Outside(1,"mark-transfer-out","Tandai transfer keluar","Mark an external transfer","/transactions"),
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

internal fun Session.startTask(book:Ledger,task:StartTask):Session{
    if(panel!=Panel.Directory || settingsIndex || ledger!==book || !sectionReady())return this
    val path=task.path ?: return this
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
        else->openInternalPath(path,book)
    }
    return if(next===this || next.panel==Panel.NotFound)this else next.copy(guideVisited=guideVisited+task)
}

@Composable internal fun StartGuide(book:Ledger,model:LabModel,close:()->Unit){
    val s=style
    val session=model.state.value
    val present=remember(book,session.aiConfiguration,session.sharingLab,session.tagAlerts,session.resourceInvites){session.guideEvidence(book)}
    val groups=listOf(s("Mulai","Start"),s("Transaksi lanjutan","Advanced transactions"),
        s("Pengaturan buku","Organize your book"),s("Impor","Import"),s("Analisis","Analytics"),
        s("AI","AI"),s("Berbagi","Sharing"))
    var remaining by remember{mutableStateOf(false)}
    BackHandler(onBack=close)
    Action(s("Kembali ke menu","Back to menu"),Modifier.fillMaxWidth().testTag("guide-back")){close()}
    LazyColumn(Modifier.fillMaxSize().testTag("guide-list"),verticalArrangement=Arrangement.spacedBy(8.dp)){
        item("progress"){
            Card{
                Label(s("Panduan mulai","Quick start"),18,true,modifier=Modifier.semantics{heading()})
                Label(s("Terdeteksi di buku atau sesi ini","Present in this book or session")+" · "+present.size+
                    s(" dari "," of ")+StartTask.entries.size,14,true)
                Label(s("Data contoh juga dihitung. Membuka menu tidak menyelesaikan tugas.",
                    "Includes sample data. Opening a screen does not complete a task."),13,color=s.muted)
                Action(if(remaining)s("Tampilkan semua","Show all")else s("Sembunyikan yang sudah ada","Hide detected items"),
                    Modifier.fillMaxWidth().testTag("guide-filter")){remaining=!remaining}
            }
        }
        for((index,title) in groups.withIndex()){
            val rows=StartTask.entries.filter{it.group==index && (!remaining || it !in present)}
            if(rows.isNotEmpty()){
                item("heading-"+index){Label(title,15,true,modifier=Modifier.semantics{heading()})}
                for(task in rows)item(task.code){
                    val hint=when{
                        task.path==null->s("Belum tersedia di perangkat","Unavailable in the lab")
                        task==StartTask.Transfer && book.manualAccounts().size<2->s("Buat rekening kedua dahulu","Create a second account first")
                        task in present->s("Terdeteksi","Detected")
                        task==StartTask.Outside->s("Buka rincian transaksi biasa","Open an ordinary transaction")
                        task==StartTask.Reminder->s("Pilih tag lalu buka pengingat","Choose a tag and open reminders")
                        task==StartTask.Refund->s("Buka rincian pemasukan","Open an income record")
                        task==StartTask.Split->s("Isi nominal lalu pilih bagi transaksi","Enter an amount, then split it")
                        task in session.guideVisited->s("Pernah dibuka","Previously opened")
                        else->s("Buka","Open")
                    }
                    CatalogGroup{
                        CatalogRow(s(task.id,task.en),hint,modifier=Modifier.testTag("guide-"+task.code),
                            open=if(task.path==null)null else {{model.update{startTask(book,task)}}})
                    }
                }
            }
        }
    }
}
