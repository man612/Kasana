package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import id.lajur.mobile.parseLabAmount
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

internal fun Style.goalStatus(status:GoalStatus)=when(status){
    GoalStatus.Active->invoke("Aktif","Active")
    GoalStatus.Paused->invoke("Dijeda","Paused")
    GoalStatus.Archived->invoke("Diarsipkan","Archived")
}
private fun Style.goalIssue(issue:GoalIssue)=when(issue){
    GoalIssue.Invalid->invoke("Periksa target, nama dan alokasi.","Check target, name and allocations.")
    GoalIssue.Missing->invoke("Tujuan tidak ditemukan.","Goal no longer exists.")
    GoalIssue.Capacity->invoke("Alokasi akun melebihi sisa persentase yang tersedia.","Account shares exceed available capacity.")
    GoalIssue.Account->invoke("Jenis akun ini tidak dapat menjadi sumber tujuan.","This account cannot fund a goal.")
    GoalIssue.Date->invoke("Tanggal target baru harus setelah hari ini.","New target date must be in the future.")
}
@Composable private fun GoalError(session:Session){session.goalIssue?.let{Label(style.goalIssue(it),13,color=style.red)}}

@Composable internal fun GoalDirectory(ledger:Ledger,model:LabModel){
    val s=style
    var query by rememberReading("GoalPanels.query"){mutableStateOf("")}
    var archived by rememberReading("GoalPanels.archived"){mutableStateOf(false)}
    RevealItem(0){Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related),verticalAlignment=Alignment.CenterVertically){
        Box(Modifier.weight(1f)){SearchEntry(query,if(androidx.compose.ui.platform.LocalDensity.current.fontScale>1.15f)s("Cari","Search")else s("Cari tujuan","Find goals"),"goal-search"){query=it.take(100)}}
        Action(s("Tambah","Add"),Modifier.testTag("goal-create"),true){model.update{copy(panel=Panel.GoalCreate,selectedEntityId=null,goalIssue=null)}}
    }}
    RevealItem(1){
        ChoiceSegments(listOf(s("Aktif & jeda","Active & paused"),s("Arsip","Archived")),
            if(archived)1 else 0,tag={if(it==0)"goal-current" else "goal-archived"},
            role=androidx.compose.ui.semantics.Role.Tab){archived=it==1}
    }
    var urgent by rememberReading("GoalPanels.urgent"){mutableStateOf(false)}
    var filter by rememberReading("GoalPanels.filter",archived){mutableStateOf(0)}
    val labels=listOf(s("Semua","All"),s("Belum tercapai","In progress"),s("Saldo mencapai target","At target"),
        s("Lewat tenggat","Overdue"),s("Dijeda","Paused"))
    if(!archived && ledger.catalog.goals.isNotEmpty())InsightFold("goal-status",
        s("Saring dan urutkan","Filter and sort")+" · "+labels[filter]+if(urgent)s(" · Terdekat"," · Due first")else ""){
        Card{
            if(ledger.catalog.goals.size>1)ChoiceCheck(s("Dahulukan target terdekat","Prioritize upcoming deadlines"),
                urgent,Modifier.fillMaxWidth().testTag("goal-order")){urgent=!urgent}
            Label(s("Progres","Progress"),13,true,s.muted)
            ChoiceSegments(labels,filter,tag={"goal-status-"+it},vertical=true){filter=it}
        }
    }
    val list=remember(ledger,query,archived,urgent,filter){
        ledger.goalOrder(query,archived,urgent && !archived).filter{g->when(filter){
            1->g.status==GoalStatus.Active && ledger.goalValue(g)<g.target
            2->ledger.goalValue(g)>=g.target
            3->g.status==GoalStatus.Active && g.due!=null && g.due<ledger.asOf && ledger.goalValue(g)<g.target
            4->g.status==GoalStatus.Paused
            else->true
        }}
    }
    list.forEachIndexed{index,goal->
        val progress=remember(ledger,goal){ledger.goalValue(goal)}
        RevealItem(index+2){CatalogGroup{
            CatalogRow(goal.name,s("Target ","Target ")+s.money(goal.target),progress,pigment(goal.color),
                modifier=Modifier.testTag("goal-"+goal.id),open={model.update{copy(panel=Panel.GoalDetail,selectedEntityId=goal.id,goalIssue=null)}})
            Meter(progress,goal.target,pigment(goal.color))
            Label(s.goalStatus(goal.status)+" · "+ledger.goalDateLabel(goal,s),12,color=s.muted,modifier=Modifier.padding(horizontal=12.dp,vertical=10.dp))
        }}
    }
    if(!archived && query.isBlank())SavingCapacity(ledger,model)
    if(list.isEmpty()) RevealItem(2){EmptyPanel(LajurGlyph.Target,s("Tidak ada tujuan","No goals"),
        if(query.isNotBlank() || archived || filter!=0)s("Coba kata lain atau periksa pilihan tampilan.","Try another search or check the selected view.")
        else s("Tetapkan nominal dan tanggal untuk memantau tabunganmu.","Set a target amount and date to track your savings."))}
}

@Composable internal fun GoalActions(goal:Goal,session:Session,model:LabModel){
    val s=style
    Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        if(goal.status!=GoalStatus.Archived)Action(s("Ubah tujuan","Edit goal"),Modifier.fillMaxWidth().testTag("goal-edit"),true,!session.saving){
            model.update{copy(panel=Panel.GoalEdit,goalIssue=null)}
        }
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
            if(goal.status!=GoalStatus.Archived){
                Action(if(goal.status==GoalStatus.Paused)s("Lanjutkan","Resume")else s("Jeda","Pause"),
                    Modifier.weight(1f).testTag("goal-pause"),enabled=!session.saving){
                    model.applyGoal(GoalChange.Status(goal.id,if(goal.status==GoalStatus.Paused)GoalStatus.Active else GoalStatus.Paused))
                }
            }
            Action(if(goal.status==GoalStatus.Archived)s("Pulihkan","Unarchive")else s("Arsipkan","Archive"),
                Modifier.weight(1f).testTag("goal-archive"),enabled=!session.saving){
                model.applyGoal(GoalChange.Status(goal.id,if(goal.status==GoalStatus.Archived)GoalStatus.Active else GoalStatus.Archived))
            }
        }
        IntentAction(s("Hapus tujuan","Delete goal"),Modifier.fillMaxWidth().testTag("goal-delete"),ActionIntent.Destructive,!session.saving){
            model.update{copy(panel=Panel.GoalDelete,goalIssue=null)}
        }
        GoalError(session)
    }
}

// Calendar stays in the editor, so changing its height does not navigate away
// or drop the account allocation draft.
@Composable internal fun PlanningDate(
    value: LocalDate?, earliest: LocalDate?, tag: String, title: String? = null, anchor: LocalDate? = null,
    picker: MutableState<String?> = rememberFormPicker(), latest: LocalDate? = null, required: Boolean = false,
    change: (LocalDate?) -> Unit
) {
    val s=style
    val expanded = picker.value == tag
    CatalogGroup{
        CatalogRow(title ?: s("Tanggal target","Target date"),value?.let{s.day(it)+" "+it.year} ?: s("Tidak ditentukan","Not set"),
            modifier=Modifier.testTag(tag),glyph=LajurGlyph.Calendar,mode=RowMode.Disclosure(expanded),
            open={picker.value=if(expanded)null else tag})
        MotionVisibility(expanded,follow=true){
            Column(Modifier.pickerSurface(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.caption)){
                PlanningCalendar(value,earliest,latest,tag,anchor,required,picker,change)
            }
        }
    }
}

@Composable internal fun PlanningCalendar(
    value:LocalDate?, earliest:LocalDate?, latest:LocalDate?, tag:String, anchor:LocalDate?,
    required:Boolean, picker:MutableState<String?>?, change:(LocalDate?)->Unit
) {
    val s=style
    val expanded=picker==null || picker.value==tag
    val initial = value ?: anchor ?: earliest ?: LocalDate.now()
    val first = initial.coerceAtLeast(earliest ?: LocalDate.MIN).coerceAtMost(latest ?: LocalDate.MAX)
    var month by remember(first,expanded){mutableStateOf(YearMonth.from(first))}
    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
        PeriodStep(false,s("Bulan sebelumnya","Previous month"),enabled=earliest==null||month.atDay(1)>earliest){month=month.minusMonths(1)}
        Label(s.month(month),14,true,modifier=Modifier.weight(1f),align=TextAlign.Center)
        PeriodStep(true,s("Bulan berikutnya","Next month"),enabled=latest==null||month.atEndOfMonth()<latest){month=month.plusMonths(1)}
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
        listOf("Sen","Sel","Rab","Kam","Jum","Sab","Min").zip(listOf("Mon","Tue","Wed","Thu","Fri","Sat","Sun")).forEach{
            Label(s(it.first,it.second),11,color=s.muted,modifier=Modifier.weight(1f),align=TextAlign.Center)
        }
    }
    val offset=month.atDay(1).dayOfWeek.value-1
    repeat((offset+month.lengthOfMonth()+6)/7){r->
        Row {
            repeat(7){c->
                val n=r*7+c-offset+1
                if(n !in 1..month.lengthOfMonth())Spacer(Modifier.weight(1f).height(LajurSpacing.touchTarget))
                else{
                    val d=month.atDay(n)
                    val enabled=(earliest==null||d>=earliest)&&(latest==null||d<=latest)
                    Box(Modifier.weight(1f).height(LajurSpacing.touchTarget).testTag(tag+"-"+d)
                        .semantics { contentDescription=s.day(d)+" "+d.year }
                        .motionSelect(d==value,enabled && expanded){change(d);picker?.value=null}
                        .padding(LajurSpacing.space(3)).clip(CircleShape).background(if(d==value)s.text else Color.Transparent),contentAlignment=Alignment.Center){
                        Label(n.toString(),14,d==value,if(d==value)s.actionText else if(enabled)s.text else s.muted.copy(.5f))
                    }
                }
            }
        }
    }
    Row(Modifier.fillMaxWidth().padding(LajurSpacing.compact),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
        Action("−1 "+s("tahun","year"),Modifier.weight(1f),enabled=earliest==null||month.minusYears(1).atEndOfMonth()>=earliest){month=month.minusYears(1)}
        Action("+1 "+s("tahun","year"),Modifier.weight(1f),enabled=latest==null||month.plusYears(1).atDay(1)<=latest){month=month.plusYears(1)}
        if(!required) Action(s("Kosongkan","Clear"),Modifier.weight(1f)){change(null);picker?.value=null}
        else if(picker!=null) Action(s("Tutup","Close"),Modifier.weight(1f)){picker.value=null}
    }
}
private data class ShareEdit(val fixed:Boolean,val amount:String,val position:String)
private fun ShareEdit.asShare(account:String):GoalShare?{
    if(fixed){
        val value=parseLabAmount(amount)?:return null
        val p=position.toIntOrNull()?.takeIf{it>=1}?:return null
        return GoalShare(account,0,fixedAmount=value,fixedPosition=p-1)
    }
    val percent=amount.replace(',','.').toBigDecimalOrNull()?:return null
    val points=runCatching{percent.movePointRight(2).intValueExact()}.getOrNull()?.takeIf{it in 1..10000}?:return null
    return GoalShare(account,points/100,points%100)
}

@Composable internal fun GoalEditorPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val goal=ledger.catalog.goals.firstOrNull{it.id==session.selectedEntityId}
    val creating=session.panel==Panel.GoalCreate
    if(!creating&&goal==null)return
    if(session.panel==Panel.GoalDelete){
        if(goal==null)return
        Confirmation(s("Hapus tujuan?","Delete goal?"),
            s("Tujuan akan dihapus. Saldo akun dan transaksi tidak berubah.","The goal will be deleted. Account balances and transactions stay unchanged."),
            s("Batal","Cancel"),s("Hapus tujuan","Delete goal"),"goal-confirm",!session.saving,session.goalIssue!=null,
            {model.update{back()}},subject=goal.name+" · "+s.money(ledger.goalValue(goal))+
                " · "+goal.shares.size+s(" akun"," accounts")){model.applyGoal(GoalChange.Delete(goal.id))}
        return
    }
    val id=remember{goal?.id ?: UUID.randomUUID().toString()}
    var name by rememberReading("GoalPanels.form0.name"){mutableStateOf(goal?.name.orEmpty())}
    var target by rememberReading("GoalPanels.form0.target"){mutableStateOf(goal?.target?.toString().orEmpty())}
    var date by rememberReading("GoalPanels.form0.date"){mutableStateOf(goal?.due)}
    var monthly by rememberReading("GoalPanels.form0.monthly"){mutableStateOf(goal?.plannedMonthly?.toString().orEmpty())}
    var color by rememberReading("GoalPanels.form0.color"){mutableStateOf(goal?.color ?: "#4384ce")}
    var hold by rememberReading("GoalPanels.form0.hold"){mutableStateOf((goal?.holdDays ?: 30).toString())}
    val picker=rememberFormPicker()
    val allocationsOpen=picker.value=="allocations"
    val links=rememberReading("goalForm.shares"){mutableStateOf(mutableStateMapOf<String,ShareEdit>().apply{
        goal?.shares?.forEach{share->put(share.accountId,ShareEdit(share.fixedAmount!=null,share.fixedAmount?.toString()?:share.percentText,
            (1+(share.fixedPosition?:0)).toString()))}
    })}.value
    TrackPageChoices(name,target,date,monthly,color,hold,links.toMap())
    val eligible=ledger.goalEligibleAccounts()
    val parsed=links.map{it.value.asShare(it.key)}
    val valid=parsed.all{it!=null}&&parsed.filterNotNull().all{
        it.fixedAmount!=null||it.basisPoints<=ledger.goalFreeBasisPoints(it.accountId,id)
    }
    FormWithPinnedAction(body={
        RevealItem(0){Card{
            PanelHeading(LajurGlyph.Target,s("Nama tujuan","Goal name"),
                goal?.let{s("Target saat ini · ","Current target · ")+s.money(it.target)},pigment(color))
            Field(name,s("Nama","Name"),"goal-name",caption=true){name=it.take(100)}
            Label(s("Nominal target","Target amount"),12,true,s.muted)
            Field(target,s("Rp 0","Rp 0"),"goal-target",numeric=true,amountSize=25){target=it}
            Palette(color,!session.saving){color=it}
        }}
        RevealItem(1){PlanningDate(date,ledger.asOf.plusDays(1),"goal-date",picker=picker){date=it}}
        RevealItem(2){Card{
            Label(s("Rencana tabungan per bulan","Monthly savings plan"),13,true)
            Field(monthly,s("Opsional","Optional"),"goal-monthly",numeric=true){monthly=it}
            Label(s("Hari toleransi setelah tercapai","Days to hold reached status"),12,true,s.muted)
            Field(hold,"30","goal-hold",keyboardType=androidx.compose.ui.text.input.KeyboardType.Number){hold=it.filter(Char::isDigit).take(3)}
        }}
        RevealItem(3){CatalogGroup{
            CatalogRow(s("Alokasi akun","Account allocations"),links.size.toString()+" "+s("akun","accounts"),
                modifier=Modifier.testTag("goal-allocations"),mode=RowMode.Disclosure(allocationsOpen),open={picker.value=if(allocationsOpen)null else "allocations"})
            MotionVisibility(allocationsOpen,follow=true){
                Column(Modifier.pickerSurface(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    eligible.forEach{account->
                        val linked=links[account.id]
                        val free=ledger.goalFreeBasisPoints(account.id,id)
                        CatalogRow(account.name,s("Tersedia ","Available ")+java.math.BigDecimal.valueOf(free.toLong(),2).stripTrailingZeros().toPlainString()+"%",
                            account=account,mode=RowMode.Check(linked!=null),modifier=Modifier.testTag("goal-link-"+account.id),open={
                                if(linked!=null)links.remove(account.id)else links[account.id]=ShareEdit(free<=0,
                                    if(free>0)java.math.BigDecimal.valueOf(free.toLong(),2).stripTrailingZeros().toPlainString()else "","1")
                            })
                        if(linked!=null){
                            ChoiceSegments(listOf(s("Persentase","Share"),s("Nominal tetap","Fixed amount")),
                                if(linked.fixed)1 else 0,tag={"goal-mode-"+account.id+"-"+it},enabled={it==1 || free>0}){i->
                                if(i==0 && linked.fixed)links[account.id]=linked.copy(fixed=false,
                                    amount=java.math.BigDecimal.valueOf(free.toLong(),2).stripTrailingZeros().toPlainString())
                                if(i==1 && !linked.fixed)links[account.id]=linked.copy(fixed=true,amount="",
                                    position=(1+ledger.catalog.goals.filter{it.id!=id&&it.status!=GoalStatus.Archived}.count{
                                        g->g.shares.any{it.accountId==account.id&&it.fixedAmount!=null}}).toString())
                            }
                            Field(linked.amount,if(linked.fixed)s("Nominal","Amount")else s("Persentase (%)","Share (%)"),
                                "goal-share-"+account.id,numeric=linked.fixed){links[account.id]=linked.copy(amount=it.take(15))}
                            if(linked.fixed)Field(linked.position,s("Urutan prioritas (1 teratas)","Priority (1 first)"),"goal-position-"+account.id){
                                links[account.id]=linked.copy(position=it.filter(Char::isDigit).take(3))
                            }
                        }
                        SheetRule()
                    }
                    Label(s("Nominal tetap didahulukan. Persentase menggunakan saldo yang tersisa. Alokasi tidak memindahkan dana.","Fixed amounts take priority. Shares use remaining balance. Allocations do not move money."),12,color=s.muted,
                        modifier=Modifier.padding(bottom=8.dp))
                }
            }
        }}
        GoalError(session)
    },footer={
        val amount=parseLabAmount(target)
        val plan=parseLabAmount(monthly)
        val days=hold.toIntOrNull()
        if(amount!=null && valid && name.isNotBlank()){
            val preview=GoalChange.Save(id,name,amount,date,plan,color,parsed.filterNotNull(),days?:30,creating)
            val saved=remember(ledger,preview){
                try {
                    val updated=ledger.changeGoal(preview)
                    updated.goalValue(updated.catalog.goals.first{it.id==id})
                } catch(_:IllegalArgumentException){null} catch(_:ArithmeticException){null}
            }
            if(saved!=null) ValuePair(s.money((amount-saved).coerceAtLeast(0L)),
                Modifier.fillMaxWidth().padding(bottom=6.dp).testTag("goal-gap")) {
                Label(s("Sisa target","Remaining to goal"),13,true)
            }
        }
        Action(if(session.saving)s("Menyimpan…","Saving…")else s("Simpan tujuan","Save goal"),Modifier.fillMaxWidth().testTag("goal-save"),
            true,!session.saving&&name.isNotBlank()&&amount!=null&&(monthly.isBlank()||plan!=null)&&valid&&days!=null&&days in 0..365){
            if(amount!=null&&days!=null)model.applyGoal(GoalChange.Save(id,name,amount,date,plan,color,parsed.filterNotNull(),days,creating))
        }
    })
}
