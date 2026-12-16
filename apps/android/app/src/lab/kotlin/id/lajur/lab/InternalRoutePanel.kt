package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import id.lajur.mobile.*

// Only called by the internal lab path tester. Never access financial content
// while the disposable sign-in shell or an unsaved transaction is active.
internal fun Session.openInternalPath(path:String):Session{
    if(saving||draft!=null||identityLab!=null)return this
    fun missing()=copy(panel=Panel.NotFound,notFoundFromCheck=panel==Panel.RouteCheck)
    return when(val route=resolveCompatibilityPath(path)){
        CompatibilityRoute.Dashboard->copy(tab=Tab.Dashboard,panel=null)
        CompatibilityRoute.Accounts->copy(tab=Tab.Accounts,panel=null)
        CompatibilityRoute.Bills->copy(panel=Panel.Bills,selectedBillId=null)
        is CompatibilityRoute.Bill->if(ledger?.bills?.any{it.id==route.id}==true)
            copy(panel=Panel.BillDetail,selectedBillId=route.id,billIssue=null)else missing()
        is CompatibilityRoute.BankConnection->{
            val connection=bankConnection?:ledger?.let(::sampleBank)
            if(connection!=null&&connection.id==route.id&&!connection.disconnected)
                copy(panel=Panel.BankConnectionDetail,bankConnection=connection,bankConnectionId=route.id)else missing()
        }
        CompatibilityRoute.AiModels->copy(panel=Panel.AiModels,aiReturnToCategorization=false)
        CompatibilityRoute.AiFeatures->copy(panel=Panel.AiFeatures,aiReturnToCategorization=false)
        CompatibilityRoute.ConnectedApps->copy(panel=Panel.AiConnectedApps)
        CompatibilityRoute.SignIn->copy(panel=null,identityLab=IdentityFlow())
        CompatibilityRoute.AiCategorization->copy(panel=Panel.AiCategorization)
        CompatibilityRoute.Billing->copy(panel=Panel.Billing)
        CompatibilityRoute.Statement->copy(panel=Panel.StatementImport,sourceFiles=emptyList(),sourceIssue=null)
        CompatibilityRoute.Money->copy(panel=Panel.MoneyImport,sourceFiles=emptyList(),sourceIssue=null)
        CompatibilityRoute.Admin->copy(panel=Panel.Administration)
        CompatibilityRoute.Unknown->missing()
    }
}

@Composable internal fun RouteCheckPanel(model:LabModel){
    val s=style
    var path by remember{mutableStateOf("")}
    Card{
        Label(s("Uji rute internal","Test internal route"),18,true)
        Label(s("Pemeriksaan rute kompatibilitas lab, bukan deep link Android. Jangan masukkan URL atau kredensial.","Lab compatibility path check, not an Android deep link. Do not enter URLs or credentials."),13,color=s.muted)
        Field(path,"/settings/ai/keys","route-check-value"){path=it.take(256)}
        Action(s("Buka rute uji","Open test route"),Modifier.fillMaxWidth().testTag("route-check-open"),primary=true,enabled=path.isNotBlank()){model.update{openInternalPath(path)}}
    }
    CatalogGroup{
        listOf("/accounts/integrations","/planned/subscriptions","/settings/ai/keys","/settings/ai/endpoints","/settings/ai-integrations","/auth").forEachIndexed{i,value->
            if(i>0)SheetRule()
            CatalogRow(value,modifier=Modifier.testTag("route-example-"+i),open={model.update{openInternalPath(value)}})
        }
    }
}
@Composable internal fun NotFoundPanel(session:Session,model:LabModel){
    val s=style
    Card{
        Label("404",36,true,color=s.blue)
        Label(s("Rute tidak tersedia","Route unavailable"),21,true)
        Label(s("Rute tidak dikenali dalam pengujian kompatibilitas native. Tidak ada data yang berubah.","This route is unrecognized by the native compatibility test. No data changed."),13,color=s.muted)
        if(session.notFoundFromCheck)Action(s("Kembali ke pengujian","Back to route check"),Modifier.fillMaxWidth().testTag("route-notfound-back")){model.update{copy(panel=Panel.RouteCheck,notFoundFromCheck=false)}}
        Action(s("Ke dasbor","Home"),Modifier.fillMaxWidth().testTag("route-notfound-home"),primary=true){model.update{copy(tab=Tab.Dashboard,panel=null,notFoundFromCheck=false)}}
    }
}
