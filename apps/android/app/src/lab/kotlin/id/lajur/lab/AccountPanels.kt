package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.UiPart

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.text.style.TextAlign
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import java.util.UUID
import kotlin.math.roundToInt
import id.lajur.mobile.checkedSum

@Composable
private fun AccountTwoChoice(left: String, right: String, selected: Boolean, tag: String, enabled: Boolean=true, choose: (Boolean)->Unit): Unit = LajurSlot(UiPart.Selector) {
    ChoiceSegments(listOf(left, right), if (selected) 1 else 0, { "$tag-$it" },
        enabled = { enabled }, inverse = true) { choose(it == 1) }
}

@Composable
internal fun SignedAccountAmount(label:String, raw:String, negative:Boolean, tag:String, enabled:Boolean,
    allowNegative:Boolean=true, update:(String)->Unit, sign:(Boolean)->Unit) {
    val s=style
    Label(label,13,true,s.muted)
    if(allowNegative) AccountTwoChoice(s("Positif","Positive"),s("Negatif","Negative"),negative,"$tag-sign",enabled,sign)
    Field(raw,label,tag,true) { if(enabled) update(it) }
    if(raw.isNotEmpty() && parseAccountAmount(raw)==null) Label(s("Masukkan maksimal 12 digit.","Enter up to 12 digits."),12,color=s.red)
}

// Only returning from an actual child page moves the parent. The first
// opening is owned by the sheet. Keep its pinned action and form together.
@Composable
private fun accountReturnMotion(inChild:Boolean):Modifier {
    val visited=remember{booleanArrayOf(false)}
    if(inChild){
        SideEffect{visited[0]=true}
        return Modifier
    }
    if(!visited[0] || LocalReducedMotion.current)return Modifier
    val phase=rememberReveal(Unit,Motion.PickerDuration)
    return Modifier.graphicsLayer{
        translationX=-12.dp.toPx()*(1f-Motion.revealGeometry(phase.value,0))
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AccountEditor(session:Session,ledger:Ledger,model:LabModel) {
    val s=style
    val editing=session.panel==Panel.AccountEdit
    val account=if(editing) ledger.accounts.firstOrNull{it.id==session.selectedAccountId} ?: return else null
    val info=account?.let{ledger.catalog.accounts[it.id]}
    val id=rememberReading("accountForm.id",account?.id) { mutableStateOf(account?.id ?: UUID.randomUUID().toString()) }.value
    var name by rememberReading("accountForm.name",id){mutableStateOf(account?.name.orEmpty())}
    var initials by rememberReading("accountForm.initials",id){mutableStateOf(account?.initials.orEmpty())}
    var cardStyle by rememberReading("accountForm.cardStyle",id){ mutableStateOf(account?.cardStyle) }
    var logo by rememberReading("accountForm.logo",id){ mutableStateOf(account?.logoKey) }
    var color by rememberReading("accountForm.color",id){mutableStateOf(account?.color ?: "#4384ce")}
    var kind by rememberReading("accountForm.kind",id){ mutableStateOf(ManualAccountKind.entries.firstOrNull{it.key==info?.kind} ?: ManualAccountKind.General) }
    var payment by rememberReading("accountForm.payment",id){mutableStateOf(info?.defaultPayment)}
    var opening by rememberReading("accountForm.opening",id){mutableStateOf("0")}
    var negative by rememberReading("accountForm.negative",id){mutableStateOf(false)}
    var limit by rememberReading("accountForm.limit",id){mutableStateOf((info?.creditLimit ?: 0L).toString())}
    val picker=rememberFormPicker()
    TrackPageChoices(name,initials,cardStyle,logo,color,kind,payment,opening,negative,limit)
    val logoOpen=picker.value=="logo"
    val designOpen=picker.value=="design"
    val chooseKind=picker.value=="kind"
    val choosePayment=picker.value=="payment"
    var showLimit by rememberReading("accountForm.showLimit",id){ mutableStateOf(false) }
    var kindChosen by rememberReading("accountForm.kindChosen",id){ mutableStateOf(false) }
    val mainScroll=rememberScrollState()
    val focus=LocalFocusManager.current
    // Keep the original design in the draft while typing. A different issuer
    // cannot display that artwork. Preview and save use the same resolution.
    val draft=Account(id,name.trim(),color,initials.trim().ifBlank{name.trim().take(2).uppercase()}.ifBlank{"?"},
        0,logoKey=logo,cardStyle=cardStyle)
    val incompatible=WalletArt.entries.any{it.key==cardStyle && it.owner!=draft.markKey()}
    val preview=if(incompatible)draft.copy(cardStyle=null) else draft
    var previewRevision by remember { mutableIntStateOf(0) }
    val previewPhase=if(previewRevision>0)rememberReveal(previewRevision,Motion.PickerDuration)else null
    fun open(step:String?){
        focus.clearFocus()
        picker.value=step
    }
    fun chooseLogo(value:String?){
        if(logo!=value){logo=value;previewRevision++}
    }
    fun chooseStyle(value:String?){
        if(cardStyle!=value){cardStyle=value;previewRevision++}
    }
    val openAmount=parseAccountAmount(opening)?.takeIf{it>=0}?.let{if(negative)-it else it}
    val credit=parseAccountAmount(limit)?.takeIf{it>=0}
    val enabled=!session.saving
    val returning=accountReturnMotion(picker.value!=null)
    if(picker.value!=null){
        val phase=rememberReveal(picker.value,Motion.PickerDuration)
        key(picker.value){
            FormWithPinnedAction(body={
                Column(Modifier.fillMaxWidth().revealAt(phase,0,travel=0f,initialAlpha=.65f,lateral=14f),
                    verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                    when {
                        logoOpen -> InstitutionPicker(preview,enabled,true,{open(null)},::chooseLogo)
                        designOpen -> CardStylePicker(preview,enabled,true,{open(null)},::chooseStyle)
                        chooseKind -> {
                            PanelHeading(LajurGlyph.Wallet,s("Jenis akun","Account type"),preview.name.ifBlank{s("Akun baru","New account")})
                            CatalogGroup(radioGroup=true){
                                ManualAccountKind.entries.forEachIndexed{i,type->
                                    if(i>0)SheetRule()
                                    CatalogRow(s(type.id,type.en),mode=RowMode.Radio(type==kind),
                                        modifier=Modifier.testTag("account-kind-"+type.key),
                                        open={kind=type;kindChosen=true;open(null)})
                                }
                            }
                        }
                        choosePayment -> {
                            PanelHeading(LajurGlyph.Transfer,s("Metode pembayaran","Payment method"),
                                s("Dipilih saat mencatat transaksi baru","Preselected for new entries"))
                            CatalogGroup(radioGroup=true){
                                (listOf<String?>(null)+payments).forEachIndexed{i,value->
                                    if(i>0)SheetRule()
                                    CatalogRow(value?.let{s.payment(it)} ?: s("Tidak ada","None"),mode=RowMode.Radio(value==payment),
                                        modifier=Modifier.testTag("account-payment-"+(value ?: "none")),
                                        open={payment=value;open(null)})
                                }
                            }
                        }
                    }
                }
            },footer={
                Action(s("Kembali ke akun","Back to account"),Modifier.fillMaxWidth().testTag("account-return")){open(null)}
            })
        }
        return
    }
    Box(Modifier.fillMaxWidth().then(returning)){
    ScrollableFormWithPinnedAction(mainScroll,body={
    RevealItem(0) { Card {
        Row(Modifier.fillMaxWidth(), verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(LajurSpacing.inset)) {
            FolioCard(preview,Modifier.fillMaxWidth(.37f).aspectRatio(1.586f).testTag("account-preview")
                .graphicsLayer{
                    val p=previewPhase?.let{Motion.reveal(it.value,0)} ?: 1f
                    scaleX=.94f+.06f*p
                    scaleY=scaleX
                    rotationZ=-3f*(1f-p)
                })
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(name.trim().ifBlank{s("Akun baru","New account")},18,true)
                Label(s.accountKind(kind.key)+" · IDR",13,color=s.muted)
            }
        }
        Label(s("Nama akun","Account name"),13,true,s.muted,modifier=Modifier.padding(top=4.dp))
        Field(name,s("Nama akun","Account name"),"account-name"){if(enabled) name=it.take(120)}
    } }
    RevealItem(1) { CatalogGroup {
        CatalogRow(s("Jenis akun","Account type"),s.accountKind(kind.key),glyph=LajurGlyph.Wallet,
            modifier=Modifier.testTag("account-kind"),open=if(enabled) ({open("kind")}) else null)
        SheetRule()
        InstitutionPicker(preview,enabled,false,{open("logo")},::chooseLogo)
        SheetRule()
        CardStylePicker(preview,enabled,false,{open("design")},::chooseStyle)
        if(incompatible)Label(s("Desain lama tidak cocok dengan logo baru. Kartu akan mengikuti logo.",
            "The previous design does not match this logo. The card will follow the logo."),
            12,color=s.muted,modifier=Modifier.padding(horizontal=14.dp,vertical=8.dp).testTag("account-design-reset"))
    } }
    RevealItem(2) { Card {
        if(preview.markKey()==INITIALS || preview.markKey()==null){
            Label(s("Inisial di logo","Logo initials"),13,true,s.muted)
            Field(initials,s("Otomatis","Automatic"),"account-initials"){if(enabled) initials=it.take(8)}
        }
        Palette(color,enabled){color=it}
    } }
    if(!editing) RevealItem(2) {
        Card {
            SignedAccountAmount(s("Saldo awal (IDR)","Opening balance (IDR)"),opening,negative,"account-opening",enabled,
                update={opening=it},sign={negative=it})
            Label(s("Saldo awal berlaku sejak tanggal pembuatan akun pada simulasi.","Opening balance starts on the account creation date in this simulation."),12,color=s.muted)
        }
    }
    CatalogGroup {
        CatalogRow(s("Pembayaran bawaan","Default payment"),payment?.let{s.payment(it)} ?: s("Tidak ada","None"),
            glyph=LajurGlyph.Transfer,modifier=Modifier.testTag("account-payment"),open=if(enabled)({open("payment")})else null)
    }
    val limitRequired=kind==ManualAccountKind.CreditCard || kind==ManualAccountKind.Overdraft ||
        (info?.creditLimit ?: 0L)>0L || credit!=0L
    if(!limitRequired && !showLimit)CatalogGroup {
        CatalogRow(s("Tambahkan limit kredit","Add credit limit"),s("Opsional","Optional"),glyph=LajurGlyph.Cards,
            modifier=Modifier.testTag("account-add-limit"),mode=RowMode.Disclosure(false),open={showLimit=true})
    }
    MotionVisibility(limitRequired || showLimit,follow=true) { Card {
        SignedAccountAmount(s("Limit kredit (IDR)","Credit limit (IDR)"),limit,false,"account-credit-limit",enabled,false,
            update={limit=it},sign={})
        Label(s("Limit disimpan terpisah. Mengubahnya tidak mengubah saldo atau riwayat.",
            "The limit is separate. Changes leave your balance and history intact."),12,color=s.muted)
        if(!limitRequired)BareAction(s("Tutup","Close"),Modifier.testTag("account-hide-limit")){showLimit=false}
        if(account!=null && credit!=null && credit!=info?.creditLimit &&
            ledger.catalog.goals.any{goal->goal.shares.any{it.accountId==id}}) {
            Label(s("Limit mengurangi saldo yang dihitung untuk target tabungan.",
                "Credit limits reduce the balance counted toward savings goals."),13,true,s.muted)
        }
    } }
    },footer={
    if(session.saveFailed) Label(s("Akun gagal disimpan. Periksa data.","Account could not be saved. Check the input."),13,color=s.red)
    RevealItem(4) {
        Action(s("Simpan akun","Save account"),Modifier.fillMaxWidth().testTag("account-save"),true,
            enabled=enabled&&name.isNotBlank()&&credit!=null&&(editing || openAmount!=null)) {
            val change=if(editing) AccountChange.Edit(id,name,color,initials,payment,logo,preview.cardStyle,
                kind.takeIf{kindChosen},requireNotNull(credit))
            else AccountChange.Create(id,name,color,initials,kind,payment,requireNotNull(openAmount),requireNotNull(credit),logo,preview.cardStyle)
            model.applyAccount(change)
        }
    }
    })
    }
}

private enum class AccountPage(val tag:String,val glyph:LajurGlyph) {
    Changes("account-movements",LajurGlyph.Activity),
    Forecast("account-forecast",LajurGlyph.Calendar),
    Credit("credit-usage",LajurGlyph.Wallet),
    Manage("account-manage",LajurGlyph.Gear),
    Share("resource-share",LajurGlyph.Group)
}

private fun Style.pageTitle(page:AccountPage)=when(page) {
    AccountPage.Changes -> invoke("Perubahan saldo","Balance changes")
    AccountPage.Forecast -> invoke("Perkiraan saldo","Balance forecast")
    AccountPage.Credit -> invoke("Pemakaian kredit","Credit usage")
    AccountPage.Manage -> invoke("Kelola rekening","Manage account")
    AccountPage.Share -> invoke("Simulasi berbagi","Simulate sharing")
}

@Composable
internal fun AccountDetails(session:Session,ledger:Ledger,model:LabModel) {
    val s=style
    val account=ledger.accounts.firstOrNull{it.id==session.selectedAccountId} ?: return
    val info=ledger.catalog.accounts[account.id]
    val month=ledger.months[session.offset.coerceIn(ledger.months.indices)]
    val manual=ledger.manualAccounts().any{it.id==account.id}
    // Keep the list position while visiting a page. A different book or a committed edit starts at details.
    var page by rememberReading("AccountDetail.page",ledger,account.id){mutableStateOf<AccountPage?>(null)}
    val mainScroll=rememberScrollState()
    var showMore by remember(account.id){mutableStateOf(false)}
    val current=page
    val archived=ledger.isArchived(account.id)
    val active=manual && !archived
    val period=remember(ledger,month,account){ledger.periodAccounts(month).firstOrNull{it.account.id==account.id}}
    val recent=remember(ledger,account.id){ledger.entries.asSequence().filter{it.account.id==account.id}.take(12).toList()}
    androidx.activity.compose.BackHandler(current!=null) { if(!session.saving) page=null }
    val returning=accountReturnMotion(current!=null)
    if(current!=null) {
        if(current==AccountPage.Manage){
            AccountLifecycle(session,ledger,account,model){page=null}
            return
        }
        DetailHeading(s.pageTitle(current),"account-detail-back",account.name,!session.saving){page=null}
        key(current) {
            val phase=rememberReveal(current,Motion.PickerDuration)
            Column(Modifier.fillMaxWidth().revealAt(phase,0,travel=0f,initialAlpha=.65f,lateral=14f)
                .fadedScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                when(current) {
                    AccountPage.Changes -> AccountMovements(ledger,month,model,account)
                    AccountPage.Forecast -> PlannedBalance(ledger,account,model)
                    AccountPage.Credit -> CreditOverview(ledger,model,account)
                    AccountPage.Manage -> Unit
                    AccountPage.Share -> ResourceSharing(session,ledger,model)
                }
            }
        }
        return
    }
    @Composable fun destination(target:AccountPage,detail:String) {
        CatalogRow(s.pageTitle(target),detail,glyph=target.glyph,
            modifier=Modifier.testTag(target.tag),open={page=target})
    }
    Column(Modifier.fillMaxWidth().then(returning).fadedScroll(mainScroll),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        val balance=ledger.balances.getValue(account)
        RevealItem(0) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.sheetCard)
                .portfolioWeave(s).padding(LajurSpacing.inset), verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                FolioCard(account,Modifier.width(80.dp).aspectRatio(1.586f))
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                    Label(account.name,17,true)
                    Label(account.withProvider(s.accountCaption(ledger,account.id)+" · IDR"),12,color=s.muted)
                }
                if(manual && info!=null)BareAction(s("Ubah","Edit"),Modifier.testTag("account-edit")) {model.update{copy(panel=Panel.AccountEdit, saveFailed=false)}}
            }
            Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(s("Saldo saat ini","Current balance"),13,color=s.muted)
                FittedRollingMoney(balance,36,modifier=Modifier.testTag("account-balance"))
                if((info?.creditLimit ?: 0)>0) Label(s("Limit kredit ","Credit limit ")+s.money(info!!.creditLimit),12,color=s.muted)
            }
            if(active) Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                Action(s("Catat transaksi","Record entry"),Modifier.weight(1f).testTag("account-record"),true) {
                    model.update {contextEntry(ledger, Panel.AccountDetail)}
                }
                if(ledger.activeManual().size>1) {
                    Action(s("Transfer","Transfer"),Modifier.weight(1f).testTag("account-transfer")) {
                        model.update {
                            val next=contextEntry(ledger,Panel.AccountDetail)
                            if(next===this) this else {
                                val draft=next.draft?.changeKind(Kind.Transfer,ledger) ?: return@update this
                                next.copy(draft=draft,original=draft)
                            }
                        }
                    }
                }
            }
            MotionVisibility(session.correctionUndoAccountId==account.id && session.undoLedger!=null) {
                Action(s("Urungkan perubahan saldo","Undo balance change"),Modifier.fillMaxWidth().testTag("account-undo-adjustment"),
                    onClick=model::undoAccountCorrection)
            }
        } }
        if(archived) CatalogGroup {
            CatalogRow(s("Akun diarsipkan","Archived account"),s("Aktifkan kembali untuk mencatat transaksi","Reactivate to record entries"),
                glyph=LajurGlyph.Wallet,modifier=Modifier.testTag("account-manage"),open={page=AccountPage.Manage})
        }
        RevealItem(1) { CatalogGroup {
            CatalogRow(s("Perubahan saldo","Balance changes"),if(period!=null)s.month(month.month)
                else s("Belum dibuka pada periode ini","Not open in this period"),period?.change,
                glyph=AccountPage.Changes.glyph,modifier=Modifier.testTag("account-movements"),open={page=AccountPage.Changes})
            if (active) {
                SheetRule()
                destination(AccountPage.Forecast,s("Setelah transaksi terjadwal","After scheduled entries"))
            }
            if (manual && (info?.creditLimit ?: 0)>0) {
                SheetRule()
                destination(AccountPage.Credit,s("Limit dan sisa kredit","Limit and available credit"))
            }
        } }
        RevealItem(2) { CatalogGroup {
            CatalogRow(s("Semua transaksi","All transactions"),s("Buka jurnal akun ini","Open this account’s journal"),
                glyph=LajurGlyph.List,modifier=Modifier.testTag("account-journal"),open={
                    model.update{openJournal(JournalFilter(accountId=account.id))}
                })
            if(recent.isNotEmpty()){
                SheetRule()
                Label(s("Terbaru","Latest"),12,true,s.muted,modifier=Modifier.padding(start=14.dp,top=10.dp))
                @Composable fun entry(e:Entry){
                    CatalogRow(if(e.balanceAdjustment)s("Penyesuaian saldo","Balance adjustment")else e.note.ifBlank{e.category.name},
                        s.day(e.date),e.signed,modifier=Modifier.testTag("account-row-"+e.id),
                        open={model.update{copy(panel=Panel.Receipt,receipt=e,receiptOrigin=Panel.AccountDetail)}})
                }
                recent.take(3).forEachIndexed{i,e->if(i>0)SheetRule();entry(e)}
                if(recent.size>3){
                    MotionVisibility(showMore){Column{recent.drop(3).forEach{e->SheetRule();entry(e)}}}
                    SheetRule()
                    CatalogRow(if(showMore)s("Ringkas","Show less")else s("Tampilkan ${recent.size-3} lagi","Show ${recent.size-3} more"),
                        mode=RowMode.Disclosure(showMore),modifier=Modifier.testTag("account-more"),open={showMore=!showMore})
                }
            }else{
                SheetRule()
                Label(s("Belum ada transaksi di akun ini.","No transactions in this account yet."),13,color=s.muted,
                    modifier=Modifier.padding(LajurSpacing.content))
            }
        } }
        Label(s("Pengaturan akun","Account settings"),13,true,s.muted)
        CatalogGroup {
            if(active && info!=null) {
                CatalogRow(s("Sesuaikan saldo","Adjust balance"),s("Cocokkan dengan saldo hari ini","Match today’s balance"),
                    glyph=LajurGlyph.Sliders,modifier=Modifier.testTag("account-adjust"),
                    open={model.update{copy(panel=Panel.AccountAdjust,saveFailed=false)}})
                SheetRule()
                destination(AccountPage.Manage,s("Saldo awal dan arsip","Opening balance and archive"))
                SheetRule()
            }
            Column(Modifier.padding(LajurSpacing.content),verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                ReceiptField(s("Saldo awal","Opening balance"),s.money(account.opening))
                ReceiptField(s("Pembayaran bawaan","Default payment"),info?.defaultPayment?.let{s.payment(it)} ?: s("Tidak ada","None"))
                ledger.groupForAccount(account.id)?.let{ReceiptField(s("Grup akun","Account group"),it.name)}
            }
            if(session.currentItem(ledger)!=null) {
                SheetRule()
                destination(AccountPage.Share,s("Tanpa mengirim undangan","No invitation is sent"))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AccountAdjustment(session:Session,ledger:Ledger,model:LabModel) {
    val s=style
    val account=ledger.accounts.firstOrNull{it.id==session.selectedAccountId} ?: return
    val current=ledger.balances.getValue(account)
    val enabled=!session.saving
    val earliest=maxOf(ledger.months.last().month.atDay(1),account.openingDate ?: ledger.months.last().month.atDay(1))
    var byMode by rememberReading("AccountPanels.form0.byMode"){mutableStateOf(false) }
    var setAmount by rememberReading("AccountPanels.form0.setAmount"){mutableStateOf("") }
    var adjustAmount by rememberReading("AccountPanels.form0.adjustAmount"){mutableStateOf("") }
    var setNegative by rememberReading("AccountPanels.form0.setNegative"){mutableStateOf(false) }
    var subtract by rememberReading("AccountPanels.form0.subtract"){mutableStateOf(false) }
    var day by rememberReading("AccountPanels.form0.day"){mutableStateOf(ledger.asOf) }
    var month by rememberReading("AccountPanels.form0.month"){mutableStateOf(YearMonth.from(day)) }
    var calendar by rememberReading("AccountPanels.form0.calendar"){mutableStateOf(false)}
    androidx.activity.compose.BackHandler(calendar){calendar=false}
    var clock by rememberReading("AccountPanels.form0.clock"){mutableStateOf(ledger.asOfTime.format(DateTimeFormatter.ofPattern("HH:mm"))) }
    var note by rememberReading("AccountPanels.form0.note"){mutableStateOf("") }
    TrackPageChoices(byMode,setAmount,adjustAmount,setNegative,subtract,day,clock,note)
    val id=remember { UUID.randomUUID().toString() }
    val raw=parseAccountAmount(if(byMode)adjustAmount else setAmount)?.takeIf{it>=0}
    val target=raw?.let{
        runCatching { if(byMode) checkedSum(current,if(subtract)-it else it) else if(setNegative)-it else it }.getOrNull()
    }?.takeIf { it in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT }
    val delta=target?.let{runCatching{checkedSum(it,-current)}.getOrNull()}?.takeIf{it in -ACCOUNT_INPUT_LIMIT..ACCOUNT_INPUT_LIMIT}
    val time=runCatching { LocalTime.parse(clock) }.getOrNull()
    val valid=delta!=null&&delta!=0L&&time!=null&&(day!=ledger.asOf||time<=ledger.asOfTime)
    FormWithPinnedAction(body={
    RevealItem(0) { Card {
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
            AccountMark(account,42.dp)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)) {
                Label(account.name,15,true)
                Label(s("Saldo saat ini","Current balance"),12,color=s.muted)
            }
        }
        FittedRollingMoney(current,26,modifier=Modifier.testTag("adjust-before"))
        Spacer(Modifier.height(LajurSpacing.caption))
        AccountTwoChoice(s("Atur ke","Set to"),s("Ubah sebesar","Adjust by"),byMode,"adjust-mode",enabled){byMode=it}
        if(byMode) {
            AccountTwoChoice(s("Tambah","Increase"),s("Kurangi","Decrease"),subtract,"adjust-direction",enabled){subtract=it}
            Field(adjustAmount,s("Nominal perubahan","Adjustment amount"),"adjust-amount",true){if(enabled)adjustAmount=it}
        } else SignedAccountAmount(s("Saldo tujuan","Target balance"),setAmount,setNegative,"adjust-target",enabled,
            update={setAmount=it},sign={setNegative=it})
    } }
    if(target!=null) RevealItem(1) { Card {
        val tone=when { s.masked || delta==null || delta==0L -> s.muted; delta<0 -> s.red; else -> s.green }
        ValuePair(if(delta!=null)s.money(delta,true) else "",ink=tone,size=15) {
            Label(s("Selisih","Difference"),13,true)
        }
        Label(s("Saldo setelah koreksi","Corrected balance"),12,color=s.muted)
        FittedRollingMoney(target,26,modifier=Modifier.testTag("adjust-preview"))
        if(delta!=null) {
            if(delta==0L) Label(s("Saldo sudah sesuai.","Balance already matches."),12,color=s.muted)
        }
        Label(s("Koreksi masuk riwayat tanpa mengubah arus kas.",
            "Corrections appear in history without counting as income or expense."),12,color=s.muted)
    } }
    RevealItem(2) { CatalogGroup {
        CatalogRow(s("Tanggal efektif","Effective date"),s.day(day)+" "+day.year,glyph=LajurGlyph.Calendar,
            modifier=Modifier.testTag("adjust-date"),mode=RowMode.Disclosure(calendar),open={calendar=!calendar})
        if(calendar) {
            Column(Modifier.fillMaxWidth().padding(LajurSpacing.compact)) {
                Row(verticalAlignment=Alignment.CenterVertically) {
                    PeriodStep(false,s("Bulan sebelumnya","Previous month"),enabled=month.atDay(1)>earliest){month=month.minusMonths(1)}
                    Label(s.month(month),15,true,modifier=Modifier.weight(1f),align=TextAlign.Center)
                    PeriodStep(true,s("Bulan berikutnya","Next month"),enabled=month.atEndOfMonth()<ledger.asOf){month=month.plusMonths(1)}
                }
                val locale=if(s.english)Locale.ENGLISH else Locale.forLanguageTag("id-ID")
                BoxWithConstraints(Modifier.fillMaxWidth()){
                    if(maxWidth<336.dp || !fitsEntryRow(listOf("Min","Wed"),12,maxWidth.value/7f-4f)){
                        val first=maxOf(month.atDay(1),earliest)
                        val last=minOf(month.atEndOfMonth(),ledger.asOf)
                        val dates=remember(first,last){generateSequence(first){it.plusDays(1)}.takeWhile{it<=last}.toList()}
                        // Keep the form as the only vertical scroll owner. Page
                        // four dates at a time so month navigation stays nearby.
                        val pageSize=4
                        val start=dates.indexOf(day).coerceAtLeast(0)/pageSize
                        var page by remember(month){mutableIntStateOf(start)}
                        val firstIndex=page*pageSize
                        val visible=dates.drop(firstIndex).take(pageSize)
                        val fmt=DateTimeFormatter.ofPattern("EEEE, d MMM",locale)
                        val reveal=remember { BringIntoViewRequester() }
                        LaunchedEffect(month,page){
                            withFrameNanos { }
                            reveal.bringIntoView()
                        }
                        Column(Modifier.fillMaxWidth().bringIntoViewRequester(reveal).padding(bottom=24.dp)){
                            Row(verticalAlignment=Alignment.CenterVertically) {
                                PeriodStep(false,s("Tanggal sebelumnya","Earlier dates"),Modifier.testTag("adjust-earlier"),enabled=page>0){page--}
                                Label(visible.first().dayOfMonth.toString()+"–"+visible.last().dayOfMonth,13,true,
                                    modifier=Modifier.weight(1f).semantics{liveRegion=LiveRegionMode.Polite},align=TextAlign.Center)
                                PeriodStep(true,s("Tanggal berikutnya","Later dates"),Modifier.testTag("adjust-later"),
                                    enabled=firstIndex+pageSize<dates.size){page++}
                            }
                            Column(Modifier.fillMaxWidth().selectableGroup()){
                                visible.forEach { date->
                                    CatalogRow(date.format(fmt),mode=RowMode.Radio(day==date),modifier=Modifier.testTag("adjust-day-"+date),
                                        open=if(enabled)({day=date;calendar=false})else null)
                                }
                            }
                        }
                    } else Column {
                        Row { java.time.DayOfWeek.entries.forEach{weekday->Label(weekday.getDisplayName(java.time.format.TextStyle.SHORT,locale),11,
                            color=s.muted,modifier=Modifier.weight(1f),align=TextAlign.Center)} }
                        val start=month.atDay(1).dayOfWeek.value-1
                        repeat((start+month.lengthOfMonth()+6)/7){week->
                            Row{
                                repeat(7){column->
                                    val n=week*7+column-start+1
                                    if(n !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f).height(44.dp))
                                    else {
                                        val date=month.atDay(n);val allowed=date in earliest..ledger.asOf
                                        Box(Modifier.weight(1f).height(48.dp).testTag("adjust-day-"+date).semantics{contentDescription=date.toString()}
                                            .motionSelect(day==date,enabled&&allowed){day=date;calendar=false}
                                            .padding(LajurSpacing.space(2)).clip(CircleShape).background(if(day==date)s.text else androidx.compose.ui.graphics.Color.Transparent),
                                            contentAlignment=Alignment.Center) {
                                            Label(n.toString(),13,day==date,if(!allowed)s.muted.copy(.4f) else if(day==date)s.actionText else s.text)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        Column(Modifier.fillMaxWidth().padding(LajurSpacing.control),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
            Label(s("Jam (HH:mm)","Time (HH:mm)"),13,true,s.muted)
            Field(clock,s("Jam","Time"),"adjust-clock"){if(enabled)clock=it.take(5)}
            Label(s("Catatan","Note"),13,true,s.muted)
            Field(note,s("Opsional","Optional"),"adjust-note"){if(enabled)note=it.take(1000)}
        }
    } }
    },footer={
    if(time==null || (day==ledger.asOf && time>ledger.asOfTime)){
        val error=if(time==null)s("Gunakan jam 00:00–23:59.","Use 00:00–23:59.")
            else s("Pilih jam hingga ","Choose a time up to ")+ledger.asOfTime.format(DateTimeFormatter.ofPattern("HH:mm"))
        Label(error,12,color=s.red,modifier=Modifier.testTag("adjust-time-error").semantics{liveRegion=LiveRegionMode.Polite})
    }
    if((if(byMode)adjustAmount else setAmount).isNotBlank() && (target==null || delta==null))
        Label(s("Nominal melampaui batas.","Amount exceeds the limit."),13,color=s.red,modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
    if(session.saveFailed) Label(s("Koreksi gagal disimpan. Data tetap utuh.","Correction failed. Data is unchanged."),13,color=s.red)
    RevealItem(3) {
        Action(s("Simpan koreksi","Save correction"),Modifier.fillMaxWidth().testTag("adjust-save"),true,enabled&&valid) {
            model.applyAccount(AccountChange.Adjust(account.id,id,requireNotNull(target),day,requireNotNull(time),note))
        }
    }
    })
}

@Composable
internal fun AccountSortPanel(session:Session,model:LabModel) {
    val s=style
    CatalogGroup(radioGroup=true){
        AccountSort.entries.forEachIndexed{i,sort->
            if(i>0)SheetRule()
            val label=when(sort){AccountSort.Auto->s("Otomatis","Automatic");AccountSort.Name->s("Nama","Name");AccountSort.Balance->s("Saldo terbesar","Largest balance")}
            CatalogRow(label,mode=RowMode.Radio(session.accountSort==sort),
                glyph=when(sort){AccountSort.Auto->LajurGlyph.Layers; AccountSort.Name->LajurGlyph.List; AccountSort.Balance->LajurGlyph.Wallet},
                modifier=Modifier.testTag("account-sort-"+sort.name),open={model.update{copy(accountSort=sort,panel=null)}})
        }
    }
}
