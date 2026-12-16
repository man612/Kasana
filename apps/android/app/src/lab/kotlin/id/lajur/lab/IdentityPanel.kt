package id.lajur.lab

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.lajur.mobile.*
import kotlinx.coroutines.delay

// The only adapter in this offline variant. Never send mail, issue a cookie,
// change a real password, invoke an identity provider, or grant ledger access.
internal fun IdentityFlow.sampleRequest(op: IdentityOperation, address: String?, password: String?,
    confirmation: String?, now: Long): IdentityFlow {
    val needsMail = op in setOf(IdentityOperation.SignIn, IdentityOperation.SignUp, IdentityOperation.RequestReset)
    if (needsMail && (!validIdentityEmail(address.orEmpty()) || address?.trim()?.endsWith("@example.invalid",true) != true))
        return fail(IdentityIssue.InvalidEmail)
    if (op in setOf(IdentityOperation.SignIn,IdentityOperation.SignUp,IdentityOperation.ResetPassword)) {
        val reason = identityPasswordIssue(password.orEmpty(), if(op==IdentityOperation.SignIn)null else confirmation.orEmpty())
        if(reason!=null)return fail(reason)
    }
    val begun=begin(op,address,now)
    val flight=begun.pending ?:return begun
    if(pending!=null)return this
    val response=when(op){
        IdentityOperation.SignIn -> if(flight.email.equals("demo@example.invalid",true)&&password=="sample-only")
            IdentityReply.Session(true) else IdentityReply.Failure(IdentityIssue.Rejected)
        IdentityOperation.SignUp -> IdentityReply.VerificationRequired
        IdentityOperation.CheckVerification -> IdentityReply.Session(false)
        IdentityOperation.ResendVerification,IdentityOperation.RequestReset -> IdentityReply.Dispatched
        IdentityOperation.ResetPassword -> IdentityReply.ResetDone
        IdentityOperation.SetCurrency -> IdentityReply.CurrencySaved
    }
    return begun.complete(flight.id,response,now)
}

@Composable internal fun IdentityPasswordField(value:String,hint:String,tag:String,change:(String)->Unit){
    val s=style
    var focused by remember{mutableStateOf(false)}
    BasicTextField(value,{change(it.take(128))},Modifier.fillMaxWidth().testTag(tag)
        .semantics{contentDescription=hint}.onFocusChanged{focused=it.isFocused}
        .heightIn(min=52.dp).background(s.field,RoundedCornerShape(17.dp))
        .border(1.dp,if(focused)s.text.copy(.40f)else Color.Transparent,RoundedCornerShape(17.dp)).padding(14.dp),
        textStyle=TextStyle(color=s.text,fontSize=15.sp),cursorBrush=SolidColor(s.text),singleLine=true,
        keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Password),
        visualTransformation=PasswordVisualTransformation(),
        decorationBox={editor->Box{if(value.isEmpty())Label(hint,15,color=s.muted);editor()}})
}

internal fun Style.identityIssue(issue: IdentityIssue)=when(issue){
    IdentityIssue.InvalidEmail->invoke("Gunakan email uji berakhiran @example.invalid.","Use a test email ending in @example.invalid.")
    IdentityIssue.InvalidPassword->invoke("Kata sandi uji harus 8–128 karakter.","Test passwords must be 8–128 characters.")
    IdentityIssue.Mismatch->invoke("Konfirmasi kata sandi tidak sama.","Passwords do not match.")
    IdentityIssue.Rejected->invoke("Kredensial uji tidak cocok.","Test credentials did not match.")
    IdentityIssue.RateLimited->invoke("Tunggu sebelum mencoba kembali.","Wait before trying again.")
    IdentityIssue.Disabled->invoke("Layanan tidak tersedia.","Service is disabled.")
    IdentityIssue.Unavailable->invoke("Layanan tidak dapat dijangkau. Coba lagi.","Service unavailable. Retry.")
    IdentityIssue.InvalidLink->invoke("Tautan tidak valid atau sudah digunakan.","Link is invalid or already used.")
    IdentityIssue.Protocol->invoke("Respons tidak sesuai kontrak.","Unexpected response.")
}

private fun Style.identityTitle(page:IdentityPage)=when(page){
    IdentityPage.SignIn->invoke("Masuk","Sign in")
    IdentityPage.SignUp->invoke("Buat akun","Create account")
    IdentityPage.Verify->invoke("Verifikasi email","Verify email")
    IdentityPage.Forgot->invoke("Lupa kata sandi","Forgot password")
    IdentityPage.Reset->invoke("Atur ulang kata sandi","Reset password")
    IdentityPage.Welcome->invoke("Siapkan akun","Set up account")
    IdentityPage.Complete->invoke("Alur uji selesai","Test flow complete")
    IdentityPage.NotFound->invoke("Halaman tidak ditemukan","Page not found")
}

@Composable internal fun IdentityScreen(flow:IdentityFlow,model:LabModel){
    val s=style
    val focus=LocalFocusManager.current
    // Passwords live only in the current composable; no SavedStateHandle,
    // ViewModel, fixture, log, disk, network or persistent clipboard content.
    var address by remember(flow.page){mutableStateOf("")}
    var password by remember(flow.page){mutableStateOf("")}
    var confirmation by remember(flow.page){mutableStateOf("")}
    var now by remember{mutableLongStateOf(SystemClock.elapsedRealtime())}
    val deadline=if(flow.page==IdentityPage.Verify)flow.verificationCooldownUntil else flow.resetCooldownUntil
    LaunchedEffect(deadline){
        now=SystemClock.elapsedRealtime()
        while(flow.cooldownSeconds(now)>0){
            delay(1000);now=SystemClock.elapsedRealtime()
        }
    }
    val waiting=flow.pending!=null
    val cooldown=flow.cooldownSeconds(now)
    fun edit(change:IdentityFlow.()->IdentityFlow)=model.update{copy(identityLab=identityLab?.change())}
    fun clear(){edit{clearError()}}
    fun go(page:IdentityPage){focus.clearFocus();edit{navigate(page)}}
    fun close(){focus.clearFocus();model.update{copy(identityLab=null,panel=Panel.Security)}}
    fun back(){
        when(flow.page){
            IdentityPage.SignIn,IdentityPage.Complete->close()
            else->go(IdentityPage.SignIn)
        }
    }
    fun submit(op:IdentityOperation){
        focus.clearFocus()
        edit{sampleRequest(op,address,password,confirmation,SystemClock.elapsedRealtime())}
        if(op in setOf(IdentityOperation.SignIn,IdentityOperation.SignUp,IdentityOperation.ResetPassword)){
            password="";confirmation=""
        }
        now=SystemClock.elapsedRealtime()
    }
    BackHandler{back()}
    Box(Modifier.fillMaxSize().safeDrawingPadding().imePadding().testTag("identity-screen"),contentAlignment=Alignment.TopCenter){
        Column(Modifier.widthIn(max=480.dp).fillMaxSize().padding(horizontal=20.dp,vertical=12.dp)
            .verticalScroll(rememberScrollState()),verticalArrangement=Arrangement.spacedBy(12.dp)){
            Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically){
                Label("Lajur.",24,true)
                Spacer(Modifier.weight(1f))
                Action(s("Keluar uji","Exit test"),Modifier.testTag("identity-exit")){close()}
            }
            Card{
                Label(s("Lingkungan pengujian","Test environment"),13,true,color=s.blue)
                Label(s("Tidak terhubung ke layanan akun. Jangan masukkan email atau kata sandi asli.","Not connected to account services. Never enter real email addresses or passwords."),12,color=s.muted)
            }
            Label(s.identityTitle(flow.page),26,true,modifier=Modifier.testTag("identity-title"))
            when(flow.page){
                IdentityPage.SignIn,IdentityPage.SignUp->{
                    val creating=flow.page==IdentityPage.SignUp
                    Field(address,s("Email uji","Test email"),"identity-email"){address=it.take(254);clear()}
                    IdentityPasswordField(password,s("Kata sandi uji","Test password"),"identity-password"){password=it;clear()}
                    if(creating)IdentityPasswordField(confirmation,s("Konfirmasi kata sandi","Confirm password"),"identity-confirm"){confirmation=it;clear()}
                    flow.issue?.let{Label(s.identityIssue(it),13,color=s.red)}
                    Action(s("Isi data uji","Fill test data"),Modifier.fillMaxWidth().testTag("identity-fill")){
                        address=if(creating)"new@example.invalid" else "demo@example.invalid";password="sample-only";confirmation=password;clear()
                    }
                    Action(if(creating)s("Daftar uji","Test sign up")else s("Masuk uji","Test sign in"),
                        Modifier.fillMaxWidth().testTag("identity-submit"),primary=true,enabled=!waiting){
                        submit(if(creating)IdentityOperation.SignUp else IdentityOperation.SignIn)
                    }
                    if(creating)Action(s("Sudah punya akun uji","Already have a test account"),Modifier.fillMaxWidth().testTag("identity-sign-in")){go(IdentityPage.SignIn)}
                    else{
                        Action(s("Buat akun uji","Create test account"),Modifier.fillMaxWidth().testTag("identity-sign-up")){go(IdentityPage.SignUp)}
                        Action(s("Lupa kata sandi","Forgot password"),Modifier.fillMaxWidth().testTag("identity-forgot")){go(IdentityPage.Forgot)}
                    }
                    Label(s("Google, Apple, OIDC dan passkey memerlukan konfigurasi server. Belum terhubung.","Google, Apple, OIDC and passkeys require server configuration. Not connected."),12,color=s.muted)
                }
                IdentityPage.Verify->{
                    Card{
                        Label(s("Email verifikasi uji","Test verification email"),16,true)
                        Label(flow.email.orEmpty(),14,color=s.muted)
                        Label(s("Tidak ada email yang dikirim. Gunakan verifikasi sintetis untuk menguji kelanjutan alur.","No email is sent. Use the synthetic verification to test the next step."),12,color=s.muted)
                    }
                    flow.issue?.let{Label(s.identityIssue(it),13,color=s.red)}
                    Action(s("Simulasikan verifikasi","Simulate verification"),Modifier.fillMaxWidth().testTag("identity-check"),primary=true,enabled=!waiting){submit(IdentityOperation.CheckVerification)}
                    Action(if(cooldown>0)s("Kirim ulang · ${cooldown} dtk","Resend · ${cooldown}s")else s("Kirim ulang uji","Test resend"),
                        Modifier.fillMaxWidth().testTag("identity-resend"),enabled=!waiting&&cooldown==0L){submit(IdentityOperation.ResendVerification)}
                    Action(s("Kembali ke masuk","Return to sign in"),Modifier.fillMaxWidth()){go(IdentityPage.SignIn)}
                }
                IdentityPage.Forgot->{
                    Field(address,s("Email uji","Test email"),"identity-reset-email"){address=it.take(254);clear()}
                    Action(s("Isi data uji","Fill test data"),Modifier.fillMaxWidth().testTag("identity-fill")){address="demo@example.invalid";clear()}
                    flow.issue?.let{Label(s.identityIssue(it),13,color=s.red)}
                    Action(if(cooldown>0)s("Kirim ulang · ${cooldown} dtk","Resend · ${cooldown}s")else s("Minta tautan uji","Request test link"),
                        Modifier.fillMaxWidth().testTag("identity-request-reset"),primary=true,enabled=!waiting&&cooldown==0L){submit(IdentityOperation.RequestReset)}
                    if(flow.resetDispatched){
                        Card{Label(s("Jika akun tersedia, tautan akan dikirim. Pada lingkungan ini tidak ada email nyata.","If the account exists a link will be sent. No real email is sent in this environment."),13)}
                        Action(s("Buka tautan sintetis","Open synthetic link"),Modifier.fillMaxWidth().testTag("identity-open-reset")){
                            edit{if(resetDispatched)trustedResetEntry()else this}
                        }
                    }
                    Action(s("Kembali ke masuk","Return to sign in"),Modifier.fillMaxWidth()){go(IdentityPage.SignIn)}
                }
                IdentityPage.Reset->{
                    if(flow.resetAuthorized){
                        IdentityPasswordField(password,s("Kata sandi baru uji","New test password"),"identity-new-password"){password=it;clear()}
                        IdentityPasswordField(confirmation,s("Konfirmasi kata sandi","Confirm password"),"identity-confirm"){confirmation=it;clear()}
                        flow.issue?.let{Label(s.identityIssue(it),13,color=s.red)}
                        Action(s("Isi data uji","Fill test data"),Modifier.fillMaxWidth().testTag("identity-fill")){password="sample-new";confirmation=password;clear()}
                        Action(s("Atur ulang uji","Test reset"),Modifier.fillMaxWidth().testTag("identity-reset-submit"),primary=true,enabled=!waiting){submit(IdentityOperation.ResetPassword)}
                    }else{
                        Label(s.identityIssue(IdentityIssue.InvalidLink),14,color=s.red)
                        Action(s("Minta tautan baru","Request a new link"),Modifier.fillMaxWidth()){go(IdentityPage.Forgot)}
                    }
                }
                IdentityPage.Welcome->{
                    Card{
                        Label(s("Mata uang dasar","Base currency"),14,color=s.muted)
                        CatalogRow("IDR",s("Rupiah Indonesia","Indonesian Rupiah"))
                        Label(s("Sesuai konfigurasi Indonesia-first. Saldo fixture tidak diubah.","Follows the Indonesia-first configuration. Fixture balances are unchanged."),12,color=s.muted)
                    }
                    flow.issue?.let{Label(s.identityIssue(it),13,color=s.red)}
                    Action(s("Simpan mata uang uji","Save test currency"),Modifier.fillMaxWidth().testTag("identity-currency"),primary=true,enabled=!waiting){submit(IdentityOperation.SetCurrency)}
                }
                IdentityPage.Complete->{
                    Card{
                        Label(s("Identitas sintetis siap","Synthetic identity ready"),20,true,color=s.green)
                        Label(flow.email.orEmpty(),13,color=s.muted)
                        Label(s("Ini hanya bukti alur lokal; bukan sesi autentikasi nyata dan tidak memberikan akses ke rekening.","This proves the local flow only; it is not an authenticated session or account access."),13,color=s.muted)
                    }
                    Action(s("Selesai uji","Finish test"),Modifier.fillMaxWidth().testTag("identity-complete"),primary=true,enabled=flow.canComplete){close()}
                }
                IdentityPage.NotFound->{
                    Label(s("Rute uji tidak dikenali.","Unknown test route."),14,color=s.muted)
                    Action(s("Kembali ke masuk","Return to sign in"),Modifier.fillMaxWidth()){go(IdentityPage.SignIn)}
                }
            }
        }
    }
}

@Composable internal fun SecurityPanel(session:Session,model:LabModel){
    val s=style
    Card{
        Label(s("Akun dan keamanan","Account and security"),17,true)
        Label(s("Identitas produksi belum terhubung. Buku keuangan tetap menggunakan fixture lokal.","Production identity is not connected. The financial ledger still uses a local fixture."),13,color=s.muted)
        Action(s("Uji alur autentikasi","Test authentication flow"),Modifier.fillMaxWidth().testTag("identity-open"),primary=true){
            model.update{copy(identityLab=IdentityFlow())}
        }
    }
}
