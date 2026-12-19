package id.lajur.lab

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp

internal data class SettingLink(val feature:FeatureRoute, val page:Panel, val suffix:String)

// Mirror settings.vue order. Unverified billing/admin grants are never assumed
// by this index. The separate lab exercises remain available via search.
internal fun settingsLinks(billing:Boolean=false,admin:Boolean=false)=buildList {
    add(SettingLink(FeatureRoute.Appearance,Panel.Appearance,"appearance"))
    add(SettingLink(FeatureRoute.Language,Panel.Language,"language"))
    add(SettingLink(FeatureRoute.General,Panel.General,"general"))
    add(SettingLink(FeatureRoute.Security,Panel.SecurityMethods,"security"))
    if(billing)add(SettingLink(FeatureRoute.Billing,Panel.Billing,"plan-billing"))
    add(SettingLink(FeatureRoute.Currencies,Panel.Currencies,"currencies"))
    add(SettingLink(FeatureRoute.Categories,Panel.Categories,"categories"))
    add(SettingLink(FeatureRoute.Tags,Panel.TagDirectory,"tags"))
    add(SettingLink(FeatureRoute.Payees,Panel.PayeeDirectory,"payees"))
    add(SettingLink(FeatureRoute.AccountGroups,Panel.AccountGroups,"accounts"))
    add(SettingLink(FeatureRoute.ImportExport,Panel.DataImport,"data-management"))
    add(SettingLink(FeatureRoute.Ai,Panel.AiFeatures,"ai"))
    add(SettingLink(FeatureRoute.Sharing,Panel.SharedWithMe,"shared-with-me"))
    add(SettingLink(FeatureRoute.Household,Panel.Household,"household"))
    if(admin)add(SettingLink(FeatureRoute.Administration,Panel.Administration,"admin"))
}
private val localSettings=settingsLinks()
private val sampleAdmin=settingsLinks(admin=true)
private val sampleBilling=settingsLinks(billing=true)

internal fun Session.indexLinks()=when(settingsPreview.takeIf{settingsIndex}){
    RouteProfile.Admin->sampleAdmin
    RouteProfile.Billing->sampleBilling
    else->localSettings
}

internal fun Session.endSettingsPreview(expected:Ledger?,profile:RouteProfile):Session {
    if(!settingsIndex || !sectionReady() || expected!==ledger || profile!=settingsPreview ||
       (panel!=Panel.Directory && settingsPage()==null))return this
    return copy(settingsPreview=null,panel=Panel.Directory,feature=null,directoryReturn=null,
        sectionKeyboardFocus=null,sectionTrail=emptyList())
}
internal val originalReports=ReportKind.entries.filter{it!=ReportKind.Spending}

internal fun Session.settingsPage():SettingLink? {
    if(!settingsIndex || directoryReturn!=panel || panel==null)return null
    val parent=sectionLinks(panel).firstOrNull()?.target ?: panel
    return indexLinks().singleOrNull{it.page==parent}
}

internal fun Session.visitSetting(origin:Panel,expected:Ledger?,target:SettingLink):Session {
    if(!settingsIndex || panel!=origin || expected!==ledger || !sectionReady() ||
        (origin!=Panel.Directory && settingsPage()==null) || target !in indexLinks() ||
        settingsPage()==target)return this
    val opened=copy(panel=Panel.Directory).openInternalPath("/settings/"+target.suffix,expected)
    if(opened.panel!=target.page)return this
    return opened.copy(settingsIndex=true,settingsPreview=settingsPreview,directoryReturn=target.page,feature=target.feature)
}

internal fun Session.switchReport(expected:Ledger?,from:ReportKind,to:ReportKind):Session {
    if(panel!=Panel.Report || ledger!==expected || !sectionReady() || from!=report || from==to)return this
    return copy(report=to)
}

internal fun twoPaneSize(width:Int,height:Int,scale:Float)=width>=840 && height>=480 && scale<=1.6f
@Composable internal fun wideSections():Boolean {
    val window=LocalConfiguration.current
    return twoPaneSize(window.screenWidthDp,window.screenHeightDp,LocalDensity.current.fontScale)
}

@Composable private fun RailDestination(title:String,icon:LajurGlyph,tag:String,selected:Boolean,
                                        compact:Boolean,enabled:Boolean,open:()->Unit){
    val s=style
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).clip(RoundedCornerShape(15.dp))
        .then(if(selected)Modifier.background(s.field) else Modifier)
        .testTag(tag).selectable(selected,enabled=enabled,role=Role.Tab,onClick=open)
        .semantics { if(compact)contentDescription=title }
        .padding(horizontal=12.dp,vertical=10.dp),
        horizontalArrangement=if(compact)Arrangement.Center else Arrangement.spacedBy(12.dp),
        verticalAlignment=Alignment.CenterVertically){
        val color=if(selected)s.blue else s.text
        LajurIcon(icon,color,Modifier.size(20.dp))
        if(!compact)Label(title,14,selected,color,Modifier.weight(1f))
    }
}

@Composable internal fun SectionMenu(session:Session,model:LabModel,rail:Boolean){
    val origin=session.panel ?: return
    val report=origin==Panel.Report
    val s=style
    val collapsed=rail && if(report)session.reportRailCollapsed else session.settingsRailCollapsed
    val enabled=session.sectionReady()
    val title=if(report)s("Analisis","Analysis") else s("Pengaturan","Settings")
    val current=session.settingsPage()
    var help by remember { mutableStateOf(false) }
    val scroll=rememberScrollState()
    Column((if(rail) Modifier.width(if(collapsed)64.dp else 232.dp) else Modifier.fillMaxWidth())
        .fillMaxHeight().testTag(if(rail)"section-rail" else "settings-index")
        .verticalScroll(scroll),verticalArrangement=Arrangement.spacedBy(5.dp)){
        if(rail){
            val action=if(collapsed)s("Perluas menu","Expand menu") else s("Ringkas menu","Collapse menu")
            Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("rail-toggle").motionClick(enabled) {
                model.update {
                    if(panel!=origin || ledger!==session.ledger || !sectionReady())this
                    else if(report)copy(reportRailCollapsed=!reportRailCollapsed)
                    else copy(settingsRailCollapsed=!settingsRailCollapsed)
                }
            }.semantics{ contentDescription=action }.padding(12.dp),
                horizontalArrangement=Arrangement.Center,verticalAlignment=Alignment.CenterVertically){
                if(!collapsed)Label(title,16,true,modifier=Modifier.weight(1f))
                LajurIcon(LajurGlyph.Tiles,s.blue,Modifier.size(20.dp))
            }
            SheetRule()
        }
        val sample=session.settingsPreview
        if(!report && sample!=null){
            val end=s("Akhiri simulasi","End simulation")
            if(!collapsed)Label(s("Contoh · ","Sample · ")+s(sample.id,sample.en),13,true,s.blue)
            Action(if(collapsed)"×" else end,Modifier.fillMaxWidth().testTag("end-preview").semantics{
                contentDescription=end
            },enabled=enabled){model.update{endSettingsPreview(session.ledger,sample)}}
        }
        @Composable fun group(label:String){
            if(!collapsed)Label(label,13,true,s.muted,Modifier.padding(start=12.dp,top=8.dp).semantics{heading()})
            else SheetRule()
        }
        Column(Modifier.fillMaxWidth().selectableGroup()){
            if(report){
                for(item in originalReports+ReportKind.Spending){
                    if(item==ReportKind.Drivers)group(s("Investasi dan target","Investing and goals"))
                    if(item==ReportKind.Spending)group(s("Rincian","Details"))
                    RailDestination(s.reportName(item),item.glyph(),"rail-report-"+item.name,
                        session.report==item,collapsed,enabled){
                        model.update{switchReport(session.ledger,session.report,item)}
                    }
                }
            } else {
                for(link in session.indexLinks()){
                    if(link.page==Panel.Appearance)group(s("Pribadi","Personal"))
                    if(link.page==Panel.Currencies)group(s("Ruang kerja","Workspace"))
                    RailDestination(s.featureName(link.feature),link.feature.glyph(),"setting-"+link.suffix,
                        current==link,collapsed,enabled){
                        model.update{visitSetting(origin,session.ledger,link)}
                    }
                }
            }
        }
        SheetRule()
        val home=s("Ke dasbor","Dashboard")
        Row(Modifier.fillMaxWidth().heightIn(min=48.dp).testTag("rail-home").motionClick(enabled){
            model.update{
                if(panel!=origin || ledger!==session.ledger || !sectionReady())this
                else copy(tab=Tab.Dashboard,panel=null,directoryReturn=null,feature=null,settingsIndex=false,settingsPreview=null,
                    sectionTrail=emptyList(),sectionKeyboardFocus=null)
            }
        }.semantics{contentDescription=home}.padding(12.dp),verticalAlignment=Alignment.CenterVertically,
            horizontalArrangement=if(collapsed)Arrangement.Center else Arrangement.spacedBy(12.dp)){
            LajurIcon(LajurGlyph.Wallet,s.blue,Modifier.size(20.dp))
            if(!collapsed)Label(home,14,true,s.blue)
        }
        if(!collapsed){
            Action(s("Panduan singkat","Quick guide"),Modifier.fillMaxWidth().testTag("rail-help")) { help=!help }
            if(help)Label(if(report)s.reportDescription(session.report) else
                s("Atur tampilan dan bahasa di Pribadi. Buka Ruang kerja untuk kategori, rekening, dan data. Fitur daring memakai contoh lokal.",
                  "Use Personal for display and language. Workspace contains categories, accounts and data. Online features use local examples."),
                13,color=s.muted,modifier=Modifier.testTag("rail-guide").padding(8.dp))
        }
    }
}
