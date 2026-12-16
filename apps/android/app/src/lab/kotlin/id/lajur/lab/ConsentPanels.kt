package id.lajur.lab

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*

internal data class SampleAppGrant(val clientId:String,val name:String,val host:String,val scopes:List<String>)
private fun sampleOffer()=ConsentOffer("sample-mcp","Aplikasi MCP uji","example.invalid",
    listOf("finance:read","finance:write","finance:delete","profile:read","offline_access",
        "toolset:budget-plans","toolset:investments","toolset:imports"),
    listOf(ConsentToolset("core",null,44),ConsentToolset("budget-plans","toolset:budget-plans",32),
        ConsentToolset("investments","toolset:investments",42),ConsentToolset("imports","toolset:imports",28)),true)
private fun Style.scopeName(scope:String):String=when(scope){
    "finance:read"->invoke("Baca data finansial","Read financial data")
    "finance:write"->invoke("Tambah dan ubah data","Create and change data")
    "finance:delete"->invoke("Hapus data finansial","Delete financial data")
    "profile:read"->invoke("Baca profil","Read profile")
    "offline_access"->invoke("Akses berkelanjutan","Offline access")
    "toolset:budget-plans"->invoke("Anggaran","Budget plans")
    "toolset:investments"->invoke("Investasi","Investments")
    "toolset:imports"->invoke("Impor","Imports")
    else->scope
}
private fun Style.scopeDetail(scope:String):String=when(scope){
    "finance:read"->invoke("Melihat akun dan transaksi yang diizinkan.","View authorized accounts and transactions.")
    "finance:write"->invoke("Dapat membuat atau mengubah data yang diizinkan.","Can create or change authorized data.")
    "finance:delete"->invoke("Dapat menghapus data yang diizinkan.","Can delete authorized data.")
    "profile:read"->invoke("Mengakses informasi profil terbatas.","Access limited profile information.")
    "offline_access"->invoke("Meminta akses saat pengguna tidak aktif.","Request access when the user is not present.")
    else->""
}

@Composable internal fun AiSettingsPanel(session:Session,model:LabModel){
    val s=style
    Card{
        Label(s("Pengaturan AI","AI settings"),17,true)
        Label(s("Tidak ada koneksi ke provider atau server pada lingkungan ini.","No provider or server connection in this environment."),13,color=s.muted)
    }
    CatalogGroup{
        CatalogRow(s("Model AI","AI models"),s("${session.aiConfiguration.profiles.size} profil uji","${session.aiConfiguration.profiles.size} test profiles"),modifier=Modifier.testTag("ai-models"),open={model.update{copy(panel=Panel.AiModels)}})
        SheetRule()
        CatalogRow(s("Fitur AI","AI features"),s("Pilihan model per fitur","Model selection by feature"),modifier=Modifier.testTag("ai-features"),open={model.update{copy(panel=Panel.AiFeatures)}})
        SheetRule()
        CatalogRow(s("Aplikasi terhubung","Connected apps"),s("${session.sampleApps.size} koneksi uji","${session.sampleApps.size} test connections"),
            modifier=Modifier.testTag("ai-connected-apps"),open={model.update{copy(panel=Panel.AiConnectedApps)}})
    }
}
@Composable internal fun ConnectedAppsPanel(session:Session,model:LabModel){
    val s=style
    var target by remember{mutableStateOf<String?>(null)}
    Card{
        Label(s("Koneksi MCP · mode uji","MCP connections · test mode"),16,true)
        Label(s("Tidak ada endpoint MCP atau token aktif. Izin di bawah hanya berasal dari simulasi consent.","No active MCP endpoint or token. The scopes below only come from synthetic consent."),12,color=s.muted)
        Action(s("Uji pemberian izin","Test consent"),Modifier.fillMaxWidth().testTag("consent-open"),primary=true){model.update{copy(panel=Panel.OAuthConsent)}}
    }
    if(session.sampleApps.isEmpty())Card{
        Label(s("Belum ada aplikasi uji","No test apps"),16,true)
        Label(s("Selesaikan alur persetujuan untuk melihat izinnya di sini.","Complete the consent flow to see the scopes here."),13,color=s.muted)
    }
    session.sampleApps.forEach{app->key(app.clientId){Card{
        Label(app.name,16,true)
        Label(app.host,12,color=s.muted)
        Label(s("Akses yang disetujui","Approved access"),13,true)
        app.scopes.filter{it!="claudeai"}.forEach{scope->Label(s.scopeName(scope),13,color=if(scope=="finance:delete")s.red else s.text)}
        if(target==app.clientId){
            Label(s("Cabut seluruh izin uji aplikasi ini?","Revoke all test scopes for this app?"),13,true)
            IntentAction(s("Cabut izin","Revoke access"),Modifier.fillMaxWidth().testTag("consent-revoke-confirm"),ActionIntent.Destructive,true){
                model.update{copy(sampleApps=sampleApps.filterNot{it.clientId==app.clientId})};target=null
            }
            Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){target=null}
        }else IntentAction(s("Cabut akses uji","Revoke test access"),Modifier.fillMaxWidth().testTag("consent-revoke-"+app.clientId),ActionIntent.Destructive,true){target=app.clientId}
    }}}
}

private enum class ConsentStep { Permissions, Tools, Review }
@Composable internal fun ConsentPanel(model:LabModel){
    val s=style
    var state by remember{mutableStateOf(ConsentSelection(sampleOffer()))}
    var step by remember{mutableStateOf(ConsentStep.Permissions)}
    val offer=state.offer
    Card{
        Label(s("Permintaan izin sintetis","Synthetic consent request"),12,color=s.blue)
        Label(offer.clientName,21,true)
        Label(s("Tujuan callback uji: ","Test callback destination: ")+offer.destinationHost,13,color=s.muted)
        Label(s("Tidak ada otorisasi jaringan, redirect atau token.","No network authorization, redirect or token."),12,color=s.muted)
    }
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(4.dp)){
        ConsentStep.entries.forEach{part->
            Box(Modifier.weight(1f).height(4.dp).background(if(part.ordinal<=step.ordinal)s.blue else s.field,RoundedCornerShape(3.dp)))
        }
    }
    when(step){
        ConsentStep.Permissions->{
            Label(s("Izin yang diminta","Requested permissions"),18,true)
            CatalogGroup{
                offer.requested.filter{!it.startsWith("toolset:")&&it!="claudeai"}.forEachIndexed{i,scope->
                    if(i>0)SheetRule()
                    val optional=scope in setOf("finance:write","finance:delete")
                    CatalogRow(s.scopeName(scope),s.scopeDetail(scope),tint=if(scope=="finance:delete")s.red else s.muted,
                        selected=if(optional)scope in state.allowedMutations else null,multiple=true,modifier=Modifier.testTag("consent-scope-"+scope),
                        open=if(optional)({state=state.mutation(scope,scope !in state.allowedMutations)})else null)
                    if(!optional)Label(s("Wajib untuk permintaan ini","Required for this request"),11,color=s.muted,modifier=Modifier.padding(horizontal=12.dp))
                }
            }
            Action(s("Lanjut ke toolset","Continue to toolsets"),Modifier.fillMaxWidth().testTag("consent-next"),primary=true,enabled=offer.valid){step=ConsentStep.Tools}
        }
        ConsentStep.Tools->{
            Label(s("Pilih toolset","Choose toolsets"),18,true)
            Card{
                Label(s("${state.selectedCount} dari ${state.totalCount} tool uji","${state.selectedCount} of ${state.totalCount} test tools"),20,true)
                Box(Modifier.fillMaxWidth().height(8.dp).background(s.field,RoundedCornerShape(8.dp))){
                    Box(Modifier.fillMaxWidth(if(state.totalCount>0)state.selectedCount.toFloat()/state.totalCount else 0f)
                        .height(8.dp).background(if(state.overCap)s.red else s.blue,RoundedCornerShape(8.dp)))
                }
                Label(s("Batas kompatibilitas klien: 128 tool. Jumlah di sini adalah contoh sintetis.","Client compatibility cap: 128 tools. These counts are synthetic examples."),12,color=s.muted)
                if(state.overCap)Label(s("Pilihan melampaui batas kompatibilitas klien.","Selection exceeds client compatibility cap."),13,color=s.red)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Action(s("Hanya core","Core only"),Modifier.weight(1f).testTag("consent-core")){state=state.coreOnly()}
                Action(s("Pilih semua","Select all"),Modifier.weight(1f).testTag("consent-all")){state=state.allTools()}
            }
            CatalogGroup{
                offer.offered.forEachIndexed{i,tool->
                    if(i>0)SheetRule()
                    val scope=tool.scope
                    CatalogRow(if(scope==null)"Core"else s.scopeName(scope),
                        if(scope==null)s("${tool.count} tool · wajib","${tool.count} tools · required")else "${tool.count} tool",
                        selected=scope?.let{it in state.selectedTools},multiple=true,modifier=Modifier.testTag("consent-tool-"+tool.id),
                        open=scope?.let{v->{state=state.tool(v,v !in state.selectedTools)}})
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                Action(s("Kembali","Back"),Modifier.weight(1f)){step=ConsentStep.Permissions}
                Action(s("Tinjau izin","Review scopes"),Modifier.weight(1f).testTag("consent-review"),primary=true){step=ConsentStep.Review}
            }
        }
        ConsentStep.Review->{
            val scopes=state.approvedScopes()
            Label(s("Tinjau akses","Review access"),18,true)
            Card{
                scopes?.filter{it!="claudeai"}?.forEach{Label(s.scopeName(it),14,color=if(it=="finance:delete")s.red else s.text)}
                Label(s("${state.selectedCount} tool uji","${state.selectedCount} test tools"),13,color=s.muted)
                if(state.overCap)Label(s("Melebihi batas 128 tool klien.","Exceeds the 128-tool client cap."),13,color=s.red)
            }
            Action(s("Setujui simulasi","Approve simulation"),Modifier.fillMaxWidth().testTag("consent-approve"),primary=true,enabled=scopes!=null){
                scopes?.let{approved->model.update{copy(panel=Panel.AiConnectedApps,sampleApps=sampleApps.filterNot{it.clientId==offer.clientId}+
                    SampleAppGrant(offer.clientId,offer.clientName,offer.destinationHost,approved))}}
            }
            Action(s("Kembali","Back"),Modifier.fillMaxWidth()){step=ConsentStep.Tools}
        }
    }
    Action(s("Tolak permintaan","Deny request"),Modifier.fillMaxWidth().testTag("consent-deny")){model.update{copy(panel=Panel.AiConnectedApps)}}
}

@Composable internal fun OAuthCallbackPanel(){
    val s=style
    var origin by remember{mutableStateOf(OAuthOrigin.SignIn)}
    var pending by remember{mutableStateOf<OAuthPending?>(OAuthPending(1,origin))}
    var nextId by remember{mutableLongStateOf(2)}
    var result by remember{mutableStateOf<OAuthDestination?>(null)}
    fun restart(next:OAuthOrigin){origin=next;pending=OAuthPending(nextId++,next);result=null}
    Card{
        Label(s("Callback OAuth · uji","OAuth callback · test"),20,true)
        Label(s("Hanya menguji respons terverifikasi dari adapter sintetis. Tidak menerima URL, cookie, kode OAuth atau token sungguhan.","Tests verified responses from the synthetic adapter only. No real URLs, cookies, OAuth codes or tokens are accepted."),13,color=s.muted)
    }
    CatalogGroup{
        OAuthOrigin.entries.forEachIndexed{i,item->
            if(i>0)SheetRule()
            CatalogRow(when(item){
                OAuthOrigin.SignIn->s("Asal masuk","Sign-in origin")
                OAuthOrigin.SignUp->s("Asal daftar","Sign-up origin")
                OAuthOrigin.Link->s("Sambungkan metode","Link method")
            },selected=origin==item,modifier=Modifier.testTag("callback-origin-"+item.name),open={restart(item)})
        }
    }
    OAuthOutcome.entries.forEach{outcome->
        val text=when(outcome){
            OAuthOutcome.VerifiedReady->s("Sesi uji terverifikasi","Verified test session")
            OAuthOutcome.VerifiedNeedsCurrency->s("Sesi uji perlu mata uang","Test session needs currency")
            OAuthOutcome.Denied->s("Persetujuan ditolak","Consent denied")
            OAuthOutcome.InvalidSession->s("Sesi tidak valid","Invalid session")
            OAuthOutcome.Unavailable->s("Layanan tidak tersedia","Service unavailable")
        }
        Action(text,Modifier.fillMaxWidth().testTag("callback-"+outcome.name),enabled=pending!=null){
            pending?.let{request->result=request.resolve(request.correlation,outcome);pending=null}
        }
    }
    result?.let{destination->Card{
        Label(s("Tujuan internal hasil uji","Internal test destination"),13,color=s.muted)
        Label(when(destination){
            OAuthDestination.SignIn->s("Masuk","Sign in")
            OAuthDestination.SignUp->s("Daftar","Sign up")
            OAuthDestination.Security->s("Keamanan","Security")
            OAuthDestination.Welcome->s("Onboarding","Onboarding")
            OAuthDestination.Dashboard->s("Dasbor","Dashboard")
            OAuthDestination.Retry->s("Coba lagi","Retry")
        },18,true,modifier=Modifier.testTag("callback-result"))
        Label(s("Tidak ada sesi produksi yang diberikan.","No production session is granted."),12,color=s.muted)
        Action(s("Ulangi simulasi","Restart simulation"),Modifier.fillMaxWidth().testTag("callback-restart")){restart(origin)}
    }}
}
