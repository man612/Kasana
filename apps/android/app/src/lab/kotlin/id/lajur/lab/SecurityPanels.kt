package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*

internal fun sampleSecurity(oauthOnly:Boolean=false):SecurityContract=SecurityContract(
    if(oauthOnly)listOf(LoginMethod("sample-oauth",LoginKind.OAuth,"Google"))else listOf(
        LoginMethod("sample-password",LoginKind.Password,"Password"),
        LoginMethod("sample-oauth",LoginKind.OAuth,"Google"),
        LoginMethod("sample-passkey",LoginKind.Passkey,"Kunci uji")),
    listOf(DeviceSession("current","Android uji"),DeviceSession("browser","Browser uji"),DeviceSession("tablet","Tablet uji")),"current")

private fun Style.methodName(method:LoginMethod)=when(method.kind){
    LoginKind.Password->invoke("Kata sandi","Password")
    LoginKind.Passkey->method.label
    LoginKind.OAuth->method.label
}
private fun Style.methodKind(method:LoginMethod)=when(method.kind){
    LoginKind.Password->invoke("Kredensial uji","Test credential")
    LoginKind.Passkey->invoke("Passkey sintetis","Synthetic passkey")
    LoginKind.OAuth->invoke("Provider sintetis","Synthetic provider")
}

@Composable internal fun SecurityPanel(session:Session,model:LabModel){
    val s=style
    val snapshot=session.securityLab
    fun open(panel:Panel){model.update{copy(panel=panel)}}
    Card{
        PanelHeading(LajurGlyph.Shield,s("Keamanan akun uji","Test account security"))
        Label(s("Metode masuk dan sesi ini hanya untuk simulasi.","Production identity is not connected. Sessions and methods below are synthetic."),13,color=s.muted)
    }
    Column(verticalArrangement=Arrangement.spacedBy(8.dp)){
        Action(s("Uji alur autentikasi","Test authentication flow"),Modifier.fillMaxWidth().testTag("identity-open"),primary=true){
            model.update{copy(identityLab=IdentityFlow())}
        }
        Action(s("Uji callback OAuth","Test OAuth callback"),Modifier.fillMaxWidth().testTag("callback-open")){model.update{copy(panel=Panel.OAuthCallbackLab)}}
    }
    Label(s("Akses dan sesi","Access and sessions"),14,true,s.muted)
    CatalogGroup{
        CatalogRow(s("Metode masuk","Login methods"),s("${snapshot.methods.size} metode uji","${snapshot.methods.size} test methods"),glyph=LajurGlyph.Person,modifier=Modifier.testTag("security-methods"),open={open(Panel.SecurityMethods)})
        SheetRule()
        CatalogRow(s("Sesi aktif","Active sessions"),s("${snapshot.sessions.size} sesi sintetis","${snapshot.sessions.size} synthetic sessions"),glyph=LajurGlyph.Clock,modifier=Modifier.testTag("security-sessions"),open={open(Panel.SecuritySessions)})
        SheetRule()
        CatalogRow(s("Kata sandi","Password"),if(snapshot.hasPassword)s("Kredensial uji tersedia","Test credential present")else s("Akun uji OAuth saja","OAuth-only test account"),
            glyph=LajurGlyph.Shield,modifier=Modifier.testTag("security-password"),open={open(Panel.SecurityPassword)})
        SheetRule()
        CatalogRow(s("Zona berbahaya","Danger zone"),s("Validasi konfirmasi saja","Confirmation validation only"),glyph=LajurGlyph.Trash,modifier=Modifier.testTag("security-danger"),open={open(Panel.SecurityDanger)})
    }
    Card {
        LocalStoragePanel(model.storage, rememberCommitStatus(model))
        Label(s("Proteksi lokal mencakup salinan aplikasi. File ekspor tetap bisa dibuka tanpa kunci.",
            "Local protection covers the app copy. Export files can be opened without the device key."),12,color=s.muted)
    }
    Card{
        Label(s("Skenario uji","Test scenario"),14,true)
        Label(s("Mengganti skenario hanya mereset contoh sesi dan metode masuk, bukan transaksi.","Changing scenarios resets only the sample sessions and login methods, not transactions."),12,color=s.muted)
        Action(s("Akun dengan kata sandi","Password account"),Modifier.fillMaxWidth().testTag("security-fixture-password")){model.update{copy(securityLab=sampleSecurity())}}
        Action(s("Akun OAuth saja","OAuth-only account"),Modifier.fillMaxWidth().testTag("security-fixture-oauth")){model.update{copy(securityLab=sampleSecurity(true))}}
    }
}

@Composable internal fun SecurityMethodsPanel(session:Session,model:LabModel){
    val s=style
    val snapshot=session.securityLab
    var selectedRemove by remember{mutableStateOf<String?>(null)}
    var renameId by remember{mutableStateOf<String?>(null)}
    var newName by remember{mutableStateOf("")}
    var failed by remember{mutableStateOf(false)}
    PanelHeading(LajurGlyph.Link,s("Metode yang terhubung · uji","Connected methods · test"),snapshot.methods.size.toString()+s(" metode"," methods"))
    snapshot.methods.forEach{method->key(method.id){
        Card{
            Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween){
                Column(Modifier.weight(1f)){
                    Label(s.methodName(method),16,true)
                    Label(s.methodKind(method),12,color=s.muted)
                }
                Label(s("Terhubung","Linked"),12,color=s.green)
            }
            if(method.kind==LoginKind.Passkey)Action(s("Ubah nama uji","Rename test key"),Modifier.fillMaxWidth().testTag("security-rename-"+method.id)){
                renameId=method.id;newName=method.label;selectedRemove=null;failed=false
            }
            if(renameId==method.id){
                Field(newName,s("Nama passkey uji","Test passkey name"),"security-key-name",caption=true){newName=it.take(80);failed=false}
                if(failed)Label(s("Nama tidak valid.","Invalid name."),12,color=s.red)
                Action(s("Simpan nama","Save name"),Modifier.fillMaxWidth().testTag("security-save-name"),primary=true){
                    val next=snapshot.renamePasskey(method.id,newName)
                    if(next==null)failed=true else{model.update{copy(securityLab=next)};renameId=null}
                }
                Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){renameId=null}
            }
            if(method.kind!=LoginKind.Password){
                Action(s("Lepaskan metode uji","Remove test method"),Modifier.fillMaxWidth().testTag("security-remove-"+method.id),enabled=snapshot.canRemove(method.id)){
                    selectedRemove=method.id;renameId=null
                }
                if(!snapshot.canRemove(method.id))Label(s("Metode masuk terakhir tidak dapat dilepas.","The last login method cannot be removed."),12,color=s.muted)
            }
            if(selectedRemove==method.id){
                Label(s("Lepaskan metode sintetis ini?","Remove this synthetic method?"),13,true,color=s.red)
                IntentAction(s("Lepaskan","Remove"),Modifier.fillMaxWidth().testTag("security-remove-confirm"),ActionIntent.Destructive,snapshot.canRemove(method.id)){
                    model.update{securityLab.remove(method.id)?.let{copy(securityLab=it)}?:this};selectedRemove=null
                }
                Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){selectedRemove=null}
            }
        }
    }}
    Card{
        PanelHeading(LajurGlyph.Plus,s("Tambah metode","Add a method"))
        Label(s("Penyambungan OAuth dan penambahan passkey memerlukan provider, challenge server dan asosiasi aplikasi yang terverifikasi. Tidak ada tindakan jaringan di lab.","Linking OAuth and adding a passkey requires provider configuration, a server challenge and verified app association. No network action is available in the lab."),12,color=s.muted)
        if(!snapshot.hasPassword)Action(s("Atur kata sandi uji","Set test password"),Modifier.fillMaxWidth()){model.update{copy(panel=Panel.SecurityPassword)}}
    }
}

@Composable internal fun SecuritySessionsPanel(session:Session,model:LabModel){
    val s=style
    val snapshot=session.securityLab
    var selected by remember{mutableStateOf<String?>(null)}
    var all by remember{mutableStateOf(false)}
    androidx.activity.compose.BackHandler(selected!=null || all){selected=null;all=false}
    PanelHeading(LajurGlyph.Clock,s("Perangkat contoh","Sample devices"),snapshot.otherSessions.size.toString()+s(" sesi lain"," other sessions"))
    if(selected==null && !all)CatalogGroup{
        snapshot.sessions.sortedByDescending{it.id==snapshot.currentId}.forEachIndexed{i,device->
            if(i>0)SheetRule()
            CatalogRow(device.device,if(device.id==snapshot.currentId)s("Perangkat saat ini","Current device")else s("Sesi uji","Test session"),
                glyph=if(device.id==snapshot.currentId)LajurGlyph.Shield else LajurGlyph.Clock,modifier=Modifier.testTag("security-session-"+device.id))
            if(snapshot.currentKnown&&device.id!=snapshot.currentId)Action(s("Cabut sesi uji","Revoke test session"),Modifier.fillMaxWidth().testTag("security-revoke-"+device.id)){
                selected=device.id;all=false
            }
        }
    }
    if(selected==null && !all && snapshot.otherSessions.isNotEmpty())IntentAction(s("Cabut semua sesi lain","Revoke all other sessions"),Modifier.fillMaxWidth().testTag("security-revoke-all"),ActionIntent.Destructive,enabled=snapshot.currentKnown){
        all=true;selected=null
    }
    if(selected!=null||all)Card{
        Label(if(all)snapshot.otherSessions.size.toString()+s(" perangkat lain"," other devices") else snapshot.sessions.firstOrNull{it.id==selected}?.device.orEmpty(),14,true,s.muted)
        Label(if(all)s("Cabut semua sesi uji lainnya?","Revoke all other test sessions?")else s("Cabut sesi uji ini?","Revoke this test session?"),15,true)
        Label(s("Hanya daftar perangkat contoh yang berubah. Perangkat ini tetap masuk.","Only the sample device list changes. You stay signed in here."),12,color=s.muted)
        IntentAction(s("Cabut sesi","Revoke session"),Modifier.fillMaxWidth().testTag("security-revoke-confirm"),ActionIntent.Destructive,snapshot.currentKnown){
            model.update{
                if(panel!=Panel.SecuritySessions || securityLab!==snapshot || ledger!==session.ledger || !sectionReady())return@update this
                val next=if(all)securityLab.revokeOthers() else selected?.let(securityLab::revoke)
                if(next==null)this else copy(securityLab=next)
            }
            selected=null;all=false
        }
        Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("security-revoke-cancel")){selected=null;all=false}
    }
    if(!snapshot.currentKnown)Label(s("Identitas sesi saat ini tidak diketahui; tindakan diblokir.","Current session is unknown; actions are blocked."),13,color=s.red)
    else if(snapshot.otherSessions.isEmpty())Label(s("Tidak ada sesi lain.","No other sessions."),13,color=s.muted)
}

@Composable internal fun SecurityPasswordPanel(session:Session,model:LabModel){
    val s=style
    @Composable fun PasswordInput(value:String,label:String,tag:String,change:(String)->Unit){
        Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(6.dp)){
            Label(label,13,true,s.muted)
            IdentityPasswordField(value,label,tag,change)
        }
    }
    val hasPassword=session.securityLab.hasPassword
    var current by remember{mutableStateOf("")}
    var password by remember{mutableStateOf("")}
    var confirmation by remember{mutableStateOf("")}
    var issue by remember{mutableStateOf<IdentityIssue?>(null)}
    var success by remember{mutableStateOf(false)}
    // Never put credentials or their contents in the retained review snapshot.
    val edits = LocalFormEdits.current
    androidx.compose.runtime.SideEffect {
        edits?.dirty = current.isNotEmpty() || password.isNotEmpty() || confirmation.isNotEmpty()
    }
    Card{
        Label(if(hasPassword)s("Ubah kata sandi uji","Change test password")else s("Atur kata sandi uji","Set test password"),17,true)
        Label(s("Tidak ada perubahan kata sandi akun nyata. Jangan gunakan kredensial asli.","No real account password is changed. Do not use real credentials."),12,color=s.muted)
        Label(s("Gunakan 8–128 karakter. Ulangi kata sandi yang sama.","Use 8–128 characters. Repeat the same password."),13,true)
        if(hasPassword)PasswordInput(current,s("Kata sandi uji saat ini","Current test password"),"security-current-password"){current=it;issue=null;success=false}
        PasswordInput(password,s("Kata sandi uji baru","New test password"),"security-new-password"){password=it;issue=null;success=false}
        PasswordInput(confirmation,s("Konfirmasi kata sandi","Confirm password"),"security-confirm-password"){confirmation=it;issue=null;success=false}
        issue?.let{Label(s.identityIssue(it),12,color=s.red)}
        if(success)Label(s("Validasi uji berhasil; tidak ada kata sandi yang disimpan.","Test validation succeeded; no password was saved."),13,color=s.green)
        Action(s("Isi data uji","Fill test data"),Modifier.fillMaxWidth().testTag("security-password-fill")){
            current="sample-only";password="sample-new";confirmation=password;issue=null;success=false
        }
        Action(s("Uji pengaturan kata sandi","Test password update"),Modifier.fillMaxWidth().testTag("security-password-submit"),primary=true){
            val validation=identityPasswordIssue(password,confirmation)
            issue=if(hasPassword&&current!="sample-only")IdentityIssue.Rejected else validation
            if(issue==null){model.update{copy(securityLab=securityLab.passwordConfirmed("sample-password")?:securityLab)};success=true}
            current="";password="";confirmation=""
        }
    }
}

@Composable internal fun SecurityDangerPanel(){
    val s=style
    var operation by remember{mutableStateOf<DangerOperation?>(null)}
    var input by remember{mutableStateOf("")}
    var reviewed by remember{mutableStateOf(false)}
    var acknowledge by remember{mutableStateOf(false)}
    var done by remember{mutableStateOf(false)}
    // Explicit sample preview with a sharing dependency; never queries or
    // mutates the actual local journal. The server response is authoritative.
    val demoEmail="demo@example.invalid"
    fun choose(op:DangerOperation?){operation=op;input="";reviewed=false;acknowledge=false;done=false}
    androidx.activity.compose.BackHandler(operation!=null){choose(null)}
    if(operation==null){
        Card{
            Label(s("Penghapusan data","Data deletion"),17,true,color=s.red)
            Label(s("Simulasi ini memeriksa konfirmasi penghapusan catatan keuangan dan dampaknya pada akses bersama. Data tetap utuh.","Check the confirmation for wiping financial records and the impact on shared access. Data stays intact."),13,color=s.muted)
            IntentAction(s("Uji hapus semua data","Test wipe data"),Modifier.fillMaxWidth().testTag("security-wipe"),ActionIntent.Destructive,true){choose(DangerOperation.WipeData)}
        }
        Card{
            Label(s("Penghapusan akun","Account deletion"),17,true,color=s.red)
            Label(s("Simulasi ini memeriksa alamat akun uji. Tidak ada akun yang dihapus.","This simulation checks the test account address. No account is deleted."),13,color=s.muted)
            IntentAction(s("Uji hapus akun","Test delete account"),Modifier.fillMaxWidth().testTag("security-delete"),ActionIntent.Destructive,true){choose(DangerOperation.DeleteAccount)}
        }
        return
    }
    val op=operation ?: return
    val wipe=op==DangerOperation.WipeData
    val title=if(wipe)s("Uji hapus data","Test data wipe") else s("Uji hapus akun","Test account deletion")
    if(done){
        Card{
            PanelHeading(LajurGlyph.Shield,title,s("Simulasi selesai","Simulation complete"))
            Label(s("Konfirmasi uji lolos. Tidak ada akun, transaksi, sesi atau data yang dihapus.",
                "Test confirmation passed. No account, transaction, session or data was deleted."),14,color=s.green)
            Action(s("Selesai","Done"),Modifier.fillMaxWidth().testTag("security-danger-close")){choose(null)}
        }
        return
    }
    Card{
        val phrase=if(wipe)"WIPE MY DATA" else demoEmail
        PanelHeading(LajurGlyph.Shield,title,if(reviewed)s("2 dari 2 · Tinjau dampak","2 of 2 · Review the impact")
            else s("1 dari 2 · Ketik persis seperti di bawah","1 of 2 · Type the text below exactly"))
        Label(phrase,15,true)
        Field(input,s("Konfirmasi uji","Test confirmation"),"security-danger-confirm"){
            input=it.take(254)
            reviewed=false
            acknowledge=false
        }
        val decision=dangerDecision(op,input,demoEmail,wipe,acknowledge)
        when{
            reviewed && wipe->{
                Label(s("Buku contoh ini dipakai bersama. Menghapus catatan akan memengaruhi pengguna lain. Simulasi ini tidak menghapus data.",
                    "Other people use this sample book. Removing records would affect them too. This simulation keeps all data."),14,color=s.red)
                CatalogRow(s("Saya memahami dampaknya","I understand the impact"),mode=RowMode.Check(acknowledge),
                    modifier=Modifier.testTag("security-sharing-ack"),open={acknowledge=!acknowledge})
            }
            reviewed->Label(s("Akun uji $demoEmail tetap utuh. Konfirmasi hanya menyelesaikan simulasi.",
                "The test account $demoEmail stays intact. Confirming only finishes this simulation."),14,color=s.muted)
            input.isNotEmpty() && decision==DangerDecision.InvalidConfirmation->
                Label(s("Teks belum cocok. Periksa huruf dan spasi.","Text does not match. Check capitalization and spaces."),13,color=s.red)
            else->Label(s("Hanya simulasi. Data tetap utuh.","Simulation only. Your data stays intact."),13,color=s.muted)
        }
        if(reviewed){
            IntentAction(s("Konfirmasi simulasi","Confirm simulation"),Modifier.fillMaxWidth().testTag("security-danger-review"),
                ActionIntent.Destructive,decision==DangerDecision.ReadyForRequest){
                if(dangerDecision(op,input,demoEmail,wipe,acknowledge)==DangerDecision.ReadyForRequest){
                    input=""
                    acknowledge=false
                    done=true
                }
            }
        }else{
            Action(s("Periksa konfirmasi","Review confirmation"),Modifier.fillMaxWidth().testTag("security-danger-review"),
                enabled=decision!=DangerDecision.InvalidConfirmation){reviewed=true}
        }
        Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("security-danger-close")){choose(null)}
    }
}
