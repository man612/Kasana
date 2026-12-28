package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

// Archive affects the accounts workspace and default selection. Explicit
// postings, bank history, reports and the immutable transfer pairs survive.
internal fun Ledger.isArchived(id:String)=catalog.accounts[id]?.archived==true
internal fun Ledger.activeBalances()=balances.filterKeys{!isArchived(it.id)}
internal fun Ledger.activeManual()=manualAccounts().filterNot{isArchived(it.id)}
internal fun Style.accountCaption(book:Ledger,id:String)=
    accountKind(book.catalog.accounts[id]?.kind)+if(book.isArchived(id))invoke(" · Arsip"," · Archived")else ""

internal sealed interface AccountRevision {
    data class Archive(val value:Boolean):AccountRevision
    data class Opening(val amount:Long):AccountRevision
    data object RemoveUnused:AccountRevision
}

internal fun Ledger.unusedAccount(id:String):Boolean =
    manualAccounts().any{it.id==id && it.opening==0L} && !isArchived(id) && activeManual().size>1 &&
    entries.none{it.account.id==id} && planned.none{it.account.id==id} &&
    deleted.none{batch->batch.entries.any{it.account.id==id}} &&
    bills.none{it.accountId==id} && catalog.goals.none{goal->goal.shares.any{it.accountId==id}} &&
    catalog.csvBatches.none{it.accountId==id} && groupForAccount(id)==null &&
    catalog.automations.none{rule->rule.conditions.any{it.field==AutoField.Account && id in it.ids}}

internal fun Session.canRemoveAccount(book:Ledger,id:String)=book.unusedAccount(id) &&
    pivotBookmarks.none{it.account==id} && templates.none{it.accountId==id} && journalViews.none{it.criteria.accountId==id} &&
    general.defaultAccountId!=id && resourceInvites.none{it.resourceId==id} &&
    (undoLedger?.unusedAccount(id)!=false)

private fun Ledger.reviseAccount(id:String,change:AccountRevision):Ledger{
    val account=manualAccounts().single{it.id==id}
    val info=catalog.accounts.getValue(id)
    return when(change){
        is AccountRevision.Archive->{
            require(info.archived!=change.value && (!change.value || activeManual().size>1))
            copy(catalog=catalog.copy(accounts=catalog.accounts+(id to info.copy(archived=change.value))))
        }
        is AccountRevision.Opening->{
            require(!info.archived && change.amount in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT &&
                account.opening!=change.amount)
            val replacement=account.copy(opening=change.amount)
            fun revise(row:Entry)=if(row.account.id==id)row.copy(account=replacement)else row
            val next=copy(accounts=accounts.map{if(it.id==id)replacement else it},
                entries=entries.map(::revise),planned=planned.map(::revise),
                deleted=deleted.map{it.copy(entries=it.entries.map(::revise))})
            next.verifyBalances()
            next
        }
        AccountRevision.RemoveUnused->{
            require(unusedAccount(id))
            copy(accounts=accounts-account,catalog=catalog.copy(accounts=catalog.accounts-id))
        }
    }
}

internal fun Session.reviewAccount(book:Ledger,id:String,change:AccountRevision):Session{
    if(!sectionReady() || ledger!==book || panel!=Panel.AccountDetail || selectedAccountId!=id)return this
    if(change==AccountRevision.RemoveUnused && !canRemoveAccount(book,id))return this
    return runCatching {
        val next=book.reviseAccount(id,change)
        val opening=change is AccountRevision.Opening
        val remove=change==AccountRevision.RemoveUnused
        val prefs=when{
            remove->general.copy(availableCreditIds=general.availableCreditIds-id)
            change==AccountRevision.Archive(true) && general.defaultAccountId==id->general.copy(defaultAccountId=null)
            else->general
        }
        val updated=copy(ledger=next,general=prefs,saveFailed=false,
            undoLedger=if(opening)book else undoLedger?.reviseAccount(id,change),
            saved=opening || saved,correctionUndoAccountId=if(opening)id else correctionUndoAccountId)
        if(remove)updated.copy(tab=Tab.Accounts,panel=null,selectedAccountId=null,groupReturnId=null,
            directoryReturn=null,filters=if(filters.accountId==id)JournalFilter()else filters)
        else updated
    }.getOrElse{copy(saveFailed=true)}
}

@Composable internal fun AccountLifecycle(session:Session,book:Ledger,account:Account,model:LabModel,back:()->Unit){
    val s=style
    val id=account.id
    if(book.manualAccounts().none{it.id==id} || id !in book.catalog.accounts)return
    val archived=book.isArchived(id)
    key(id,book){
        var editing by remember{mutableStateOf(false)}
        var negative by remember{mutableStateOf(account.opening<0)}
        var raw by remember{mutableStateOf(account.opening.toBigInteger().abs().toString())}
        var review by remember{mutableStateOf<AccountRevision?>(null)}
        fun previous(){
            if(!session.saving)when{
                review!=null -> review=null
                editing -> {
                    editing=false
                    raw=account.opening.toBigInteger().abs().toString()
                    negative=account.opening<0
                }
                else -> back()
            }
        }
        androidx.activity.compose.BackHandler { previous() }
        val pending=review
        val canRemove=remember(book,session.templates,session.general,session.pivotBookmarks,session.journalViews,session.resourceInvites,session.undoLedger){
            session.canRemoveAccount(book,id)
        }
        val archiveTitle=if(archived)s("Aktifkan kembali","Reactivate")else s("Arsipkan rekening","Archive account")
        val openingTitle=s("Ubah saldo awal","Edit opening balance")
        val deleteTitle=s("Hapus rekening kosong","Remove unused account")
        val title=when{
            pending!=null -> s("Tinjau perubahan","Review changes")
            editing -> openingTitle
            else -> s("Kelola akun","Manage account")
        }
        DetailHeading(title,"account-detail-back",account.name,!session.saving){previous()}
        val phase=rememberReveal(title,Motion.PickerDuration)
        Column(Modifier.fillMaxWidth().revealAt(phase,0,travel=0f,initialAlpha=.65f,lateral=12f)
            .fadedScroll(androidx.compose.foundation.rememberScrollState()),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
        if(pending==null && !editing){
            CatalogGroup{
                if(!archived){
                    CatalogRow(openingTitle,s("Saat akun dibuat","At account opening"),account.opening,
                        glyph=LajurGlyph.Sliders,modifier=Modifier.testTag("opening-edit"),open=if(session.saving)null else ({editing=true}))
                    SheetRule()
                }
                val allowed=archived || book.activeManual().size>1
                val reason=when{
                    !allowed->s("Sisakan satu akun aktif untuk pencatatan.","Keep one active account to record entries.")
                    archived->s("Tampilkan lagi dalam saldo aktif","Include in active balances again")
                    else->s("Keluarkan dari saldo aktif. Riwayat tetap ada.","Remove from active totals and keep history.")
                }
                CatalogRow(archiveTitle,reason,glyph=LajurGlyph.Wallet,modifier=Modifier.testTag("account-archive"),
                    open=if(allowed && !session.saving)({review=AccountRevision.Archive(!archived)})else null)
            }
            if(canRemove)IntentAction(deleteTitle,Modifier.fillMaxWidth().testTag("account-remove-unused"),
                ActionIntent.Destructive,!session.saving){review=AccountRevision.RemoveUnused}
            else if(!archived)Label(s("Hapus hanya tersedia untuk akun kosong tanpa saldo awal, riwayat atau kaitan.",
                "Only unused accounts with no opening balance, history or links can be removed."),13,color=s.muted)
            if(session.saveFailed)Label(s("Perubahan gagal disimpan.","Could not save changes."),13,color=s.red)
        }else Card{
            if(session.saveFailed)Label(s("Perubahan gagal. Periksa saldo dan coba lagi.","Changes failed. Check balances and retry."),13,color=s.red)
            if(pending!=null){
                when(pending){
                    is AccountRevision.Opening->{
                        Label(openingTitle,14,true)
                        ReceiptField(s("Saldo awal lama","Previous opening"),s.money(account.opening))
                        ReceiptField(s("Saldo awal baru","New opening"),s.money(pending.amount))
                        SheetRule()
                        val current=book.balances.getValue(account).toBigInteger()
                        ReceiptField(s("Saldo saat ini","Current balance"),s.grossMoney(current))
                        ReceiptField(s("Setelah disimpan","After saving"),
                            s.grossMoney(current-account.opening.toBigInteger()+pending.amount.toBigInteger()))
                        Label(s("Riwayat saldo berubah sejak awal rekening. Arus kas dan transaksi tetap.",
                            "Balances change from account opening. Posted amounts and cash flow stay the same."),13,color=s.muted)
                    }
                    is AccountRevision.Archive->{
                        Label(archiveTitle,15,true)
                        Label(s("Total rekening aktif berubah. Saldo buku, riwayat, dan transaksi terencana tetap ada.",
                            "Active totals change. Book balances, history and planned entries remain."),13)
                        if(pending.value && session.general.defaultAccountId==id)Label(
                            s("Rekening bawaan kembali ke Otomatis.","Default account returns to Automatic."),13)
                    }
                    AccountRevision.RemoveUnused->Label(s("Rekening kosong ini akan dihapus permanen dari buku.",
                        "Permanently remove this unused account from the book."),14,true,s.red)
                }
                IntentAction(when(pending){
                    AccountRevision.RemoveUnused->deleteTitle
                    is AccountRevision.Opening->s("Simpan saldo awal","Save opening balance")
                    is AccountRevision.Archive->archiveTitle
                },Modifier.fillMaxWidth().testTag("account-revision-confirm"),
                    if(pending==AccountRevision.RemoveUnused)ActionIntent.Destructive else ActionIntent.Primary,!session.saving){
                    model.submitAccountRevision(book,id,pending)
                    review=null
                }
                Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("account-revision-cancel")){review=null}
            }else if(editing){
                SignedAccountAmount(s("Saldo awal baru","New opening balance"),raw,negative,"opening-revise",!session.saving,
                    update={raw=it},sign={negative=it})
                val amount=parseAccountAmount(raw)?.takeIf{it>=0}?.let{if(negative)-it else it}
                Action(s("Tinjau saldo","Review balance"),Modifier.fillMaxWidth().testTag("opening-review"),
                    true,amount!=null && amount!=account.opening && !session.saving){
                    review=AccountRevision.Opening(requireNotNull(amount))
                }
            }
        }
        }
    }
}
