package id.lajur.lab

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
private fun AccountTwoChoice(left: String, right: String, selected: Boolean, tag: String, enabled: Boolean=true, choose: (Boolean)->Unit) {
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AccountEditor(session:Session,ledger:Ledger,model:LabModel) {
    val s=style
    val editing=session.panel==Panel.AccountEdit
    val account=if(editing) ledger.accounts.firstOrNull{it.id==session.selectedAccountId} ?: return else null
    val info=account?.let{ledger.catalog.accounts[it.id]}
    val id=remember { account?.id ?: UUID.randomUUID().toString() }
    var name by remember{mutableStateOf(account?.name.orEmpty())}
    var initials by remember{mutableStateOf(account?.initials.orEmpty())}
    var cardStyle by remember { mutableStateOf(account?.cardStyle) }
    var logo by remember { mutableStateOf(account?.logoKey) }
    var color by remember{mutableStateOf(account?.color ?: "#4384ce")}
    var kind by remember { mutableStateOf(ManualAccountKind.entries.firstOrNull{it.key==info?.kind} ?: ManualAccountKind.General) }
    var payment by remember{mutableStateOf(info?.defaultPayment)}
    var opening by remember{mutableStateOf("0")}
    var negative by remember{mutableStateOf(false)}
    var limit by remember{mutableStateOf((info?.creditLimit ?: 0L).toString())}
    val picker=rememberFormPicker()
    val logoOpen=picker.value=="logo"
    val designOpen=picker.value=="design"
    val chooseKind=picker.value=="kind"
    val choosePayment=picker.value=="payment"
    var kindChosen by remember { mutableStateOf(false) }
    val summary = remember { BringIntoViewRequester() }
    var previewRevision by remember { mutableIntStateOf(0) }
    LaunchedEffect(previewRevision) {
        if (previewRevision > 0) {
            withFrameNanos { }
            summary.bringIntoView()
        }
    }
    val preview = Account(id, name, color, initials.ifBlank { name.take(2).uppercase() }.ifBlank { "?" }, 0, logoKey = logo, cardStyle = cardStyle)
    val openAmount=parseAccountAmount(opening)?.takeIf{it>=0}?.let{if(negative)-it else it}
    val credit=parseAccountAmount(limit)?.takeIf{it>=0}
    val enabled=!session.saving
    if(logoOpen || designOpen){
        FormWithPinnedAction(body={
            if(logoOpen)InstitutionPicker(preview,enabled,true,{picker.value=null}){logo=it;previewRevision++}
            else CardStylePicker(preview,enabled,true,{picker.value=null}){cardStyle=it;previewRevision++}
        },footer={
            Action(s("Kembali ke akun","Back to account"),Modifier.fillMaxWidth().testTag("account-return")){
                picker.value=null
            }
        })
        return
    }
    FormWithPinnedAction(body={
    RevealItem(0) { Card {
        Row(Modifier.bringIntoViewRequester(summary), verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            FolioCard(preview, Modifier.width(84.dp).aspectRatio(1.586f).testTag("account-preview"))
            Column(Modifier.weight(1f)) {
                Label(name.ifBlank{s("Akun baru","New account")},18,true)
                Label(preview.withProvider(s.accountKind(kind.key)+" · IDR"),12,color=s.muted)
            }
        }
        Label(s("Nama akun","Account name"),13,true,s.muted)
        Field(name,s("Nama akun","Account name"),"account-name"){if(enabled) name=it.take(120)}
        InstitutionPicker(preview, enabled, logoOpen, { picker.value=if(it)"logo" else null }) {
            logo = it
            previewRevision++
        }
        CardStylePicker(preview, enabled, designOpen, { picker.value=if(it)"design" else null }) {
            cardStyle=it
            previewRevision++
        }
        Label(s("Inisial cadangan","Fallback initials"),13,true,s.muted)
        Field(initials,s("Otomatis","Automatic"),"account-initials"){if(enabled) initials=it.take(8)}
        Palette(color,enabled){color=it}
    } }
    if(!editing) RevealItem(1) {
        Card {
            SignedAccountAmount(s("Saldo awal (IDR)","Opening balance (IDR)"),opening,negative,"account-opening",enabled,
                update={opening=it},sign={negative=it})
            Label(s("Saldo awal berlaku sejak tanggal pembuatan akun pada simulasi.","Opening balance starts on the account creation date in this simulation."),12,color=s.muted)
        }
    }
    RevealItem(2) { CatalogGroup {
        CatalogRow(s("Jenis akun","Account type"),s.accountKind(kind.key),glyph=LajurGlyph.Wallet,
            modifier=Modifier.testTag("account-kind"),expanded=chooseKind,open=if(enabled) ({picker.value=if(chooseKind)null else "kind"}) else null)
        MotionVisibility(chooseKind,follow=true) {
            CatalogGroup(picker=true) {
                ManualAccountKind.entries.forEach{type->
                    CatalogRow(s(type.id,type.en),selected=type==kind,
                        modifier=Modifier.testTag("account-kind-"+type.key),open={kind=type;kindChosen=true;picker.value=null})
                }
            }
        }
        SheetRule()
        CatalogRow(s("Metode pembayaran bawaan","Default payment"),payment?.let{s.payment(it)} ?: s("Tidak ada","None"),
            glyph=LajurGlyph.Transfer,modifier=Modifier.testTag("account-payment"),expanded=choosePayment,open=if(enabled)({picker.value=if(choosePayment)null else "payment"})else null)
        MotionVisibility(choosePayment,follow=true) {
            CatalogGroup(picker=true) {
                (listOf<String?>(null)+payments).forEach{value->
                    CatalogRow(value?.let{s.payment(it)} ?: s("Tidak ada","None"),selected=value==payment,
                        modifier=Modifier.testTag("account-payment-"+(value ?: "none")),open={payment=value;picker.value=null})
                }
            }
        }
    } }
    RevealItem(3) { Card {
        SignedAccountAmount(s("Limit kredit (IDR)","Credit limit (IDR)"),limit,false,"account-credit-limit",enabled,false,
            update={limit=it},sign={})
        Label(s("Limit disimpan terpisah. Mengubahnya tidak mengubah saldo atau riwayat.",
            "The limit is separate. Changes leave your balance and history intact."),12,color=s.muted)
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
            val change=if(editing) AccountChange.Edit(id,name,color,initials,payment,logo,cardStyle,
                kind.takeIf{kindChosen},requireNotNull(credit))
            else AccountChange.Create(id,name,color,initials,kind,payment,requireNotNull(openAmount),requireNotNull(credit),logo,cardStyle)
            model.applyAccount(change)
        }
    }
    })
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
    val current=page
    androidx.activity.compose.BackHandler(current!=null) { if(!session.saving) page=null }
    if(current!=null) {
        DetailHeading(s.pageTitle(current),"account-detail-back",account.name,!session.saving){page=null}
        key(current) {
            Column(Modifier.fillMaxWidth().fadedScroll(rememberScrollState()),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
                when(current) {
                    AccountPage.Changes -> AccountMovements(ledger,month,model,account)
                    AccountPage.Forecast -> PlannedBalance(ledger,account,model)
                    AccountPage.Credit -> CreditOverview(ledger,model,account)
                    AccountPage.Manage -> AccountLifecycle(session,ledger,account,model)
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
    Column(Modifier.fillMaxWidth().fadedScroll(mainScroll),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)) {
        val balance=ledger.balances.getValue(account)
        RevealItem(0) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(s.sheetCard)
                .portfolioWeave(s).padding(LajurSpacing.inset), verticalArrangement=Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
                FolioCard(account,Modifier.width(68.dp).aspectRatio(1.586f))
                Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                    Label(account.name,17,true)
                    Label(account.withProvider(s.accountCaption(ledger,account.id)+" · IDR"),12,color=s.muted)
                }
                BareAction(s("Ubah","Edit"),Modifier.testTag("account-edit")) {model.update{copy(panel=Panel.AccountEdit, saveFailed=false)}}
            }
            Column(verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Label(s("Saldo aktual","Current balance"),12,color=s.muted)
                FittedRollingMoney(balance,36,modifier=Modifier.testTag("account-balance"))
                if((info?.creditLimit ?: 0)>0) Label(s("Limit kredit ","Credit limit ")+s.money(info!!.creditLimit),12,color=s.muted)
            }
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                Action(s("Catat","Record"),Modifier.weight(1f).testTag("account-record"),true) {
                    model.update {contextEntry(ledger, Panel.AccountDetail)}
                }
                if(ledger.activeManual().any { it.id==account.id } && ledger.activeManual().size>1) {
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
        RevealItem(1) { CatalogGroup {
            Column(Modifier.padding(horizontal=14.dp,vertical=14.dp),verticalArrangement=Arrangement.spacedBy(12.dp)) {
                ReceiptField(s("Saldo awal","Opening balance"),s.money(account.opening))
                ReceiptField(s("Pembayaran","Payment method"),info?.defaultPayment?.let{s.payment(it)} ?: s("Tidak ada","None"))
            }
            SheetRule();CatalogRow(s("Semua transaksi rekening","All account transactions"),glyph=LajurGlyph.List,
                modifier=Modifier.testTag("account-journal"),open={model.update{copy(tab=Tab.Journal,panel=null,filter="",filters=JournalFilter(accountId=account.id),groupReturnId=null)}})
        } }
        Label(s("Saldo","Balance"),13,true,s.muted)
        CatalogGroup {
            destination(AccountPage.Changes,s.month(month.month))
            if (!ledger.isArchived(account.id)) {
                SheetRule()
                destination(AccountPage.Forecast,s("Berdasarkan transaksi terjadwal","Based on scheduled entries"))
            }
            if (manual && (info?.creditLimit ?: 0)>0) {
                SheetRule()
                destination(AccountPage.Credit,s("Limit dan sisa kredit","Limit and available credit"))
            }
        }
        Label(s("Pengaturan rekening","Account settings"),13,true,s.muted)
        CatalogGroup {
            CatalogRow(s("Sesuaikan saldo","Adjust balance"),s("Cocokkan dengan saldo saat ini","Match the current balance"),glyph=LajurGlyph.Sliders,
                modifier=Modifier.testTag("account-adjust"),open={ model.update{copy(panel=Panel.AccountAdjust,saveFailed=false)} })
            if(manual && info!=null) {
                SheetRule()
                destination(AccountPage.Manage,if(ledger.isArchived(account.id))s("Aktifkan kembali","Reactivate")
                    else s("Saldo awal dan arsip","Opening balance and archive"))
            }
            if(session.currentItem(ledger)!=null) {
                SheetRule()
                destination(AccountPage.Share,s("Tanpa mengirim undangan","No invitation is sent"))
            }
        }
        RevealItem(2) { Label(s("Transaksi terbaru","Recent transactions"),13,true,s.muted) }
        val rows=ledger.entries.filter{it.account.id==account.id}.take(12)
        if(rows.isEmpty()) RevealItem(3) {
            EmptyPanel(LajurGlyph.Wallet,s("Belum ada transaksi","No transactions yet"),
                s("Pilih Catat untuk menambahkan transaksi di rekening ini.",
                    "Choose Record to add an entry to this account."))
        }
        else RevealItem(3) { CatalogGroup {
            rows.forEachIndexed{i,e->
                if(i>0) SheetRule()
                CatalogRow(if(e.balanceAdjustment) s("Penyesuaian saldo","Balance adjustment") else e.note.ifBlank{e.category.name},
                    s.day(e.date),e.signed,modifier=Modifier.testTag("account-row-"+e.id),
                    open={model.update{copy(panel=Panel.Receipt,receipt=e,receiptOrigin=Panel.AccountDetail)}})
            }
        } }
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
    var byMode by remember { mutableStateOf(false) }
    var setAmount by remember { mutableStateOf("") }
    var adjustAmount by remember { mutableStateOf("") }
    var setNegative by remember { mutableStateOf(false) }
    var subtract by remember { mutableStateOf(false) }
    var day by remember { mutableStateOf(ledger.asOf) }
    var month by remember { mutableStateOf(YearMonth.from(day)) }
    var calendar by remember{mutableStateOf(false)}
    androidx.activity.compose.BackHandler(calendar){calendar=false}
    var clock by remember { mutableStateOf(ledger.asOfTime.format(DateTimeFormatter.ofPattern("HH:mm"))) }
    var note by remember { mutableStateOf("") }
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
        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            AccountMark(account,42.dp)
            Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(4.dp)) {
                Label(account.name,15,true)
                Label(s("Saldo saat ini","Current balance"),12,color=s.muted)
            }
        }
        FittedRollingMoney(current,26,modifier=Modifier.testTag("adjust-before"))
        Spacer(Modifier.height(4.dp))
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
            modifier=Modifier.testTag("adjust-date"),expanded=calendar,open={calendar=!calendar})
        if(calendar) {
            Column(Modifier.fillMaxWidth().padding(6.dp)) {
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
                                    CatalogRow(date.format(fmt),selected=day==date,modifier=Modifier.testTag("adjust-day-"+date),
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
                                            .padding(2.dp).clip(CircleShape).background(if(day==date)s.text else androidx.compose.ui.graphics.Color.Transparent),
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
        Column(Modifier.fillMaxWidth().padding(10.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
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
    CatalogGroup {
        AccountSort.entries.forEachIndexed{i,sort->
            if(i>0)SheetRule()
            val label=when(sort){AccountSort.Auto->s("Otomatis","Automatic");AccountSort.Name->s("Nama","Name");AccountSort.Balance->s("Saldo terbesar","Largest balance")}
            CatalogRow(label,selected=session.accountSort==sort,
                glyph=when(sort){AccountSort.Auto->LajurGlyph.Layers; AccountSort.Name->LajurGlyph.List; AccountSort.Balance->LajurGlyph.Wallet},
                modifier=Modifier.testTag("account-sort-"+sort.name),open={model.update{copy(accountSort=sort,panel=null)}})
        }
    }
}
