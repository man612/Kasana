package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import id.lajur.mobile.parseLabAmount

// Only read-only sibling analyses opt into mutual exclusion. Forms retain their own drafts.
internal val LocalAnalysisSection = staticCompositionLocalOf<MutableState<String?>?> { null }

@Composable internal fun InsightFold(tag:String,title:String,glyph:LajurGlyph?=null,
    group:MutableState<String?>?=LocalAnalysisSection.current,content:@Composable ()->Unit){
    val s=style
    val local=if(group==null)rememberReading("fold."+tag,tag){mutableStateOf(false)} else null
    val expanded=local?.value ?: (group?.value==tag)
    if(local!=null && (LocalSheetContent.current || LocalPage.current)) {
        androidx.activity.compose.BackHandler(expanded){ local.value=false }
    }
    fun toggle(){
        if(group!=null)group.value=if(group.value==tag)null else tag
        else local?.let{it.value=!it.value}
    }
    Column(Modifier.fillMaxWidth().resizeForContent(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
        val target=Modifier.fillMaxWidth().testTag(tag)
            .semantics{stateDescription=if(expanded)s("Terbuka","Expanded")else s("Tertutup","Collapsed")}
        if (glyph == null) {
            Row(target.heightIn(min=LajurSpacing.touchTarget)
                .controlFace(s.field,LajurSpacing.fieldRadius)
                .motionClick { toggle() }
                .padding(horizontal=LajurSpacing.inset,vertical=LajurSpacing.related),
                verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,
                horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                Label(title,14,true,if(expanded)s.blue else s.text,modifier=Modifier.weight(1f))
                DisclosureArrow(expanded)
            }
        } else CatalogRow(title,glyph=glyph,modifier=target,mode=RowMode.Disclosure(expanded),open={toggle()})
        MotionVisibility(expanded,follow=true) {
            Column(Modifier.fillMaxWidth().padding(bottom=6.dp),
                verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)) {
                CompositionLocalProvider(LocalAnalysisSection provides null) { content() }
            }
        }
    }
}

@Composable internal fun SavingCapacity(book:Ledger,model:LabModel){
    val s=style
    val plan=remember(book){book.savingPlan()}
    if(plan.items.isEmpty())return
    FundingPreview(book,model)
    InsightFold("saving-capacity",s("Cek kemampuan menabung","Check saving capacity")){
        Card(Modifier.testTag("saving-plan")){
            Label(s("Kebutuhan per bulan","Monthly requirement"),13,color=s.muted)
            FittedRollingMoney(plan.required,26)
            val saving=plan.saving
            if(saving==null){
                Label(s("Perlu sedikitnya 3 bulan penuh untuk membandingkan arus kas.",
                    "At least 3 complete months are needed for a cash flow comparison."),13,color=s.muted)
            }else{
                ValuePair(s.money(saving)){Label(s("Median sisa uang","Median cash surplus"),13)}
                Label(plan.months.toString()+s(" bulan penuh · pemasukan dikurangi pengeluaran",
                    " full months · income less spending"),12,color=s.muted)
                val gap=saving.toBigInteger()-plan.required.toBigInteger()
                ValuePair(s.grossMoney(gap.abs()),ink=if(gap.signum()<0)s.red else s.green){
                    Label(if(gap.signum()<0)s("Kurang per bulan","Monthly shortfall")else s("Sisa per bulan","Monthly surplus"),14,true)
                }
            }
            if(plan.due>0){
                SheetRule()
                ValuePair(s.money(plan.due)){Label(s("Jatuh tempo dekat","Due soon"),14,true)}
                Label(s("Sudah lewat atau dalam 30 hari. Di luar hitungan bulanan.",
                    "Overdue or due in 30 days. Excluded from monthly totals."),12,color=s.muted)
            }
        }
        Label(s("Urutan berdasarkan tenggat","In deadline order"),14,true)
        CatalogGroup{
            for((index,need) in plan.items.withIndex()){
                if(index>0)SheetRule()
                val g=need.goal
                val caption=when {
                    need.near->s("Perlu segera","Due soon")
                    plan.saving==null->s("Per bulan","Monthly")
                    g.id in plan.funded->s("Terpenuhi per bulan","Fits monthly surplus")
                    else->s("Belum cukup per bulan","Monthly shortfall")
                }
                CatalogRow(g.name,caption,if(need.near)need.remaining else need.demand,
                    modifier=Modifier.testTag("saving-item-"+g.id),open={
                        model.update{if(panel!=Panel.Goals || ledger!==book)this else
                            copy(panel=Panel.GoalDetail,selectedEntityId=g.id,goalIssue=null)}
                    })
            }
        }
    }
}

@Composable internal fun GoalScenario(book:Ledger,g:Goal,model:LabModel){
    val s=style
    if(g.status==GoalStatus.Archived)return
    key(g.id){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
        val need=remember(book,g){book.goalNeed(g)}
        val history=remember(book,g){book.goalHistory(g)}
        var digits by rememberReading("InsightPanels.digits",g){mutableStateOf(g.plannedMonthly?.toString().orEmpty())}
        val pace=if(digits.isBlank())history.pace else parseLabAmount(digits)
        val eta=monthsToSave(need.remaining,pace)
        Card{
            ValuePair(s.money(need.remaining)){Label(s("Sisa target","Still needed"),14,true)}
            Label(s("Tabungan per bulan","Monthly saving"),14,true)
            Field(digits,s("Nominal simulasi","Trial amount"),"scenario-amount",numeric=true){digits=it}
            Label(s("Hanya simulasi. Saldo dan target tetap.","Preview only. Balances and goals stay unchanged."),12,color=s.muted)
            if(need.monthly!=null && need.remaining>0){
                val label=if(need.near)s("Perlu segera","Due soon")else s("Perlu per bulan","Required each month")
                ValuePair(s.money(need.monthly)){Label(label,13)}
                Action(s("Pakai nominal ini","Use this amount"),Modifier.fillMaxWidth().testTag("scenario-use")){
                    digits=need.monthly.toString()
                }
            }
            SheetRule()
            val result=when {
                eta==0L->s("Target sudah terpenuhi","Target funded")
                eta==null->s("Isi nominal bulanan untuk melihat perkiraan.","Enter a monthly amount to see an estimate.")
                eta>1200L->s("Lebih dari 100 tahun","More than 100 years")
                else->{
                    val date=book.asOf.plusMonths(eta)
                    s.day(date)+" "+date.year+" · "+eta+s(" bulan"," months")
                }
            }
            Label(s("Perkiraan tercapai","Estimated completion"),12,color=s.muted)
            Label(result,17,true,modifier=Modifier.testTag("scenario-result").semantics{liveRegion=LiveRegionMode.Polite})
            if(eta!=null && eta in 1L..1200L && g.due!=null){
                val late=book.asOf.plusMonths(eta)>g.due
                Label(if(late)s("Melewati tenggat","After deadline")else s("Sesuai tenggat","On schedule"),
                    13,true,if(late)s.red else s.green)
            }
            if(digits.isBlank() && history.pace!=null && history.pace>0)
                Label(s("Menggunakan riwayat bulanan","Using historical monthly pace"),12,color=s.muted)
        }
        MonthlyProposal(book,g,digits,model)
        if(history.amounts.isNotEmpty())Card{
            Label(s("Riwayat perkiraan","Estimated history"),15,true)
            Label(s("Saldo akhir bulan dihitung dengan alokasi saat ini.","Month-end balances use today's allocations."),12,color=s.muted)
            history.pace?.let{rate->ValuePair(s.money(rate,true)){Label(s("Perubahan median","Median change"),13,true)}}
            for((month,value) in history.amounts.asReversed()){
                ValuePair(s.money(value)){Label(s.month(month),13,color=s.muted)}
                Meter(value,g.target,pigment(g.color))
            }
        }
    }}
}

@Composable internal fun TrackerBreakdown(book:Ledger,t:Tracker,model:LabModel){
    val s=style
    val target=t.kind==TrackerKind.IncomeTarget
    key(t.id){InsightFold("tracker-stats",s("Laju harian dan kategori","Daily pace and categories")){
        val stats=remember(book,t){book.trackerStats(t)}
        Card(Modifier.testTag("tracker-pace")){
            Label(stats.count.toString()+s(" tercatat · "," posted · ")+stats.planned+s(" terencana"," planned"),13,color=s.muted)
            if(stats.days!=null){
                Label(s("Hari berjalan","Days elapsed")+" · "+stats.elapsed+" / "+stats.days,14,true)
                stats.daily?.let{value->ValuePair(s.money(value)){Label(s("Rata-rata per hari","Daily average"),13)}}
                stats.allowance?.let{value->ValuePair(s.money(value)){
                    Label(if(target)s("Perlu per hari","Needed per day")else s("Sisa per hari","Left per day"),13)
                }}
                stats.projection?.let{total->
                    SheetRule()
                    Label(s("Perkiraan akhir periode","Projected total"),13,color=s.muted)
                    FittedRollingMoney(total,24,when(stats.onTrack){null->s.text;true->s.green;false->s.red})
                    val label=when(stats.onTrack){
                        null->s("Tanpa batas","No limit")
                        true->if(target)s("Target tercapai jika laju tetap","At this pace the target is met")else s("Masih dalam batas","Within limit")
                        false->if(target)s("Di bawah target","Below target")else s("Melewati batas","Over limit")
                    }
                    Label(label,13,true)
                    Label(s("Berdasarkan laju saat ini, tanpa rencana.","Based on current pace, excluding plans."),12,color=s.muted)
                }
            }else Label(s("Tentukan tanggal mulai dan akhir untuk melihat laju.","Set start and end dates to see daily pace."),13)
        }
        if(stats.categories.isNotEmpty()){
            Label(s("Rincian bersih per kategori","Net by category"),15,true)
            CatalogGroup{
                var shown by remember(t){mutableIntStateOf(8)}
                stats.categories.take(shown).forEachIndexed{i,(c,amount)->
                    if(i>0)SheetRule()
                    CatalogRow(c.name,amount=amount,tint=pigment(c.color),modifier=Modifier.testTag("tracker-category-"+c.id),open={
                        model.update{if(panel!=Panel.TrackerDetail||ledger!==book||selectedEntityId!=t.id)this else
                            openJournal(JournalFilter(source=JournalSource.Tracker(t.id),categoryId=c.id,cashOnly=true))}
                    })
                }
                if(shown<stats.categories.size)Action(s("Lihat lainnya","Show more"),Modifier.fillMaxWidth()){shown+=8}
            }
        }
        if(stats.monthly.size>1)Card{
            Label(s("Per bulan","By month"),14,true)
            var shown by remember(t){mutableIntStateOf(6)}
            stats.monthly.asReversed().take(shown).forEach{(m,v)->ValuePair(s.money(v,true)){Label(s.month(m),13)}}
            if(shown<stats.monthly.size)Action(s("Bulan sebelumnya","Earlier months"),Modifier.fillMaxWidth()){shown+=6}
        }
    }}
}
