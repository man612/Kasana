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
        PanelHeading(LajurGlyph.Spark,s("Simulasi lokal","Local demo"),tone=s.blue)
        Label(s("Tidak ada koneksi ke provider atau server pada lingkungan ini.","No provider or server connection in this environment."),13,color=s.muted)
    }
    Label(s("Model dan fitur","Models and features"),13,true,s.muted)
    CatalogGroup{
        CatalogRow(s("Model AI","AI models"),s("${session.aiConfiguration.profiles.size} profil uji","${session.aiConfiguration.profiles.size} test profiles"),glyph=LajurGlyph.Layers,tint=s.blue,modifier=Modifier.testTag("ai-models"),open={model.update{copy(panel=Panel.AiModels)}})
        SheetRule()
        CatalogRow(s("Fitur AI","AI features"),s("Pilihan model per fitur","Model selection by feature"),glyph=LajurGlyph.Spark,tint=s.blue,modifier=Modifier.testTag("ai-features"),open={model.update{copy(panel=Panel.AiFeatures)}})
    }
    CatalogGroup{
        CatalogRow(s("Aplikasi terhubung","Connected apps"),s("${session.sampleApps.size} koneksi uji","${session.sampleApps.size} test connections"),
            glyph=LajurGlyph.Link,tint=s.blue,modifier=Modifier.testTag("ai-connected-apps"),open={model.update{copy(panel=Panel.AiConnectedApps)}})
    }
}
private fun scopeIcon(value:String)=when(value) {
    "finance:delete" -> LajurGlyph.Trash
    "finance:read" -> LajurGlyph.Wallet
    "finance:write" -> LajurGlyph.Plus
    "profile:read" -> LajurGlyph.Person
    "offline_access" -> LajurGlyph.Clock
    "toolset:investments" -> LajurGlyph.Chart
    else -> LajurGlyph.Layers
}

@Composable private fun ScopeSummary(scopes:Collection<String>) {
    val s=style
    Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
        scopes.filterNot{it=="claudeai"}.forEach{scope->
            val glyph=scopeIcon(scope)
            val tone=symbolColor(glyph)
            Row(Modifier.fillMaxWidth().padding(vertical=LajurSpacing.caption),
                verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                LajurIcon(glyph,tone,Modifier.size(19.dp))
                Label(s.scopeName(scope),14,scope=="finance:delete",if(scope=="finance:delete")s.red else s.text)
            }
        }
    }
}

@Composable internal fun ConnectedAppsPanel(session:Session,model:LabModel){
    val s=style
    var target by remember{mutableStateOf<String?>(null)}
    Card{
        PanelHeading(LajurGlyph.Link,s("Akses aplikasi","App access"),
            session.sampleApps.size.toString()+s(" aplikasi uji"," test apps"))
        Label(s("Izin hanya berlaku dalam simulasi. Tidak ada koneksi MCP atau token aktif.","Local simulation only. No active MCP connection or token."),12,color=s.muted)
        Action(s("Uji pemberian izin","Test consent"),Modifier.fillMaxWidth().testTag("consent-open"),primary=true){model.update{copy(panel=Panel.OAuthConsent)}}
    }
    if(session.sampleApps.isEmpty())EmptyPanel(LajurGlyph.Link,s("Belum ada aplikasi uji","No test apps"),
        s("Izin setiap aplikasi muncul di sini setelah kamu menyetujuinya.","App permissions appear here after consent."))
    session.sampleApps.forEach{app->key(app.clientId){Card{
        PanelHeading(LajurGlyph.Tiles,app.name,app.host)
        Hairline()
        Label(s("Akses yang disetujui","Approved access"),13,true)
        ScopeSummary(app.scopes)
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
        PanelHeading(LajurGlyph.Shield,offer.clientName,offer.destinationHost)
        Label(s("Simulasi lokal. Akses asli dan token tidak diberikan.","Local simulation. No real access or tokens are granted."),12,color=s.muted)
    }
    StageIndicator(step.ordinal,ConsentStep.entries.size,when(step){
        ConsentStep.Permissions -> s("Izin aplikasi","App permissions")
        ConsentStep.Tools -> s("Fitur yang diizinkan","Allowed tools")
        ConsentStep.Review -> s("Periksa pilihan","Review selection")
    })
    when(step){
        ConsentStep.Permissions->{
            val scopes=offer.requested.filter{!it.startsWith("toolset:")&&it!="claudeai"}
            val additional=setOf("finance:write","finance:delete")
            for(optional in listOf(false,true)){
                val items=scopes.filter{(it in additional)==optional}
                if(items.isEmpty())continue
                Label(if(optional)s("Izin tambahan · opsional","Additional permissions · optional") else s("Izin wajib","Required permissions"),14,true)
                CatalogGroup{
                    items.forEachIndexed{i,scope->
                        if(i>0)SheetRule()
                        val title=if(optional)s.scopeName(scope) else s.scopeName(scope)+s(" · Wajib"," · Required")
                        CatalogRow(title,s.scopeDetail(scope),glyph=scopeIcon(scope),
                            captionColor=if(scope=="finance:delete")s.red else s.muted,
                            mode=(if(optional)scope in state.allowedMutations else null)?.let { RowMode.Check(it) } ?: RowMode.Plain,modifier=Modifier.testTag("consent-scope-"+scope),
                            open=if(optional)({state=state.mutation(scope,scope !in state.allowedMutations)})else null)
                    }
                }
            }
            Action(s("Pilih fitur","Continue to toolsets"),Modifier.fillMaxWidth().testTag("consent-next"),primary=true,enabled=offer.valid){step=ConsentStep.Tools}
        }
        ConsentStep.Tools->{
            Label(s("Kelompok fitur","Choose toolsets"),18,true)
            Card{
                Label(s("${state.selectedCount} dari ${state.totalCount} fitur uji","${state.selectedCount} of ${state.totalCount} test tools"),20,true)
                Box(Modifier.fillMaxWidth().height(8.dp).background(s.field,RoundedCornerShape(8.dp))){
                    Box(Modifier.fillMaxWidth(if(state.totalCount>0)state.selectedCount.toFloat()/state.totalCount else 0f)
                        .height(8.dp).background(if(state.overCap)s.red else s.blue,RoundedCornerShape(8.dp)))
                }
                Label(s("Aplikasi ini mendukung hingga 128 fitur. Jumlah ini hanya contoh.","Client compatibility cap: 128 tools. These counts are synthetic examples."),12,color=s.muted)
                if(state.overCap)Label(s("Pilihan melampaui batas kompatibilitas klien.","Selection exceeds client compatibility cap."),13,color=s.red)
            }
            Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                Action(s("Fitur inti","Core only"),Modifier.weight(1f).testTag("consent-core")){state=state.coreOnly()}
                Action(s("Pilih semua","Select all"),Modifier.weight(1f).testTag("consent-all")){state=state.allTools()}
            }
            CatalogGroup{
                offer.offered.forEachIndexed{i,tool->
                    if(i>0)SheetRule()
                    val scope=tool.scope
                    CatalogRow(if(scope==null)s("Fitur inti","Core")else s.scopeName(scope),
                        if(scope==null)s("${tool.count} fitur · wajib","${tool.count} tools · required")else tool.count.toString()+s(" fitur"," tools"),
                        mode=(scope?.let{it in state.selectedTools})?.let { RowMode.Check(it) } ?: RowMode.Plain,modifier=Modifier.testTag("consent-tool-"+tool.id),
                        open=scope?.let{v->{state=state.tool(v,v !in state.selectedTools)}})
                }
            }
            Row(horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                Action(s("Kembali","Back"),Modifier.weight(1f)){step=ConsentStep.Permissions}
                Action(s("Tinjau izin","Review scopes"),Modifier.weight(1f).testTag("consent-review"),primary=true){step=ConsentStep.Review}
            }
        }
        ConsentStep.Review->{
            val scopes=state.approvedScopes()
            Label(s("Tinjau akses","Review access"),18,true)
            Card{
                if(scopes!=null) ScopeSummary(scopes)
                Label(s("${state.selectedCount} fitur uji","${state.selectedCount} test tools"),13,color=s.muted)
                if(state.overCap)Label(s("Melebihi batas 128 fitur.","Exceeds the 128-tool client cap."),13,color=s.red)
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
    Label(s("Asal permintaan","Request origin"),14,true,s.muted)
    CatalogGroup(radioGroup=true){
        OAuthOrigin.entries.forEachIndexed{i,item->
            if(i>0)SheetRule()
            CatalogRow(when(item){
                OAuthOrigin.SignIn->s("Asal masuk","Sign-in origin")
                OAuthOrigin.SignUp->s("Asal daftar","Sign-up origin")
                OAuthOrigin.Link->s("Sambungkan metode","Link method")
            },mode=RowMode.Radio(origin==item),modifier=Modifier.testTag("callback-origin-"+item.name),open={restart(item)})
        }
    }
    Label(s("Pilih hasil simulasi","Choose a simulated result"),14,true,s.muted)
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
