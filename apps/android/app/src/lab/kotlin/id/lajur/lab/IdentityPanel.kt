package id.lajur.lab

import id.lajur.mobile.LajurSlot
import id.lajur.mobile.LocalLajurUi
import id.lajur.mobile.UiPart

import android.os.SystemClock
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.*
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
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

@Composable internal fun IdentityPasswordField(value:String,hint:String,tag:String,change:(String)->Unit): Unit = LajurSlot(UiPart.TextField) {
    val s=style
    var focused by remember{mutableStateOf(false)}
    LedgerTextInput(value,{change(it.take(128))},Modifier.fillMaxWidth().testTag(tag)
        .semantics{contentDescription=hint}.onFocusChanged{focused=it.isFocused}
        .heightIn(min=LocalLajurUi.current.metrics.fieldHeight).background(s.field,RoundedCornerShape(17.dp))
        .border(1.dp,if(focused)s.text.copy(.40f)else Color.Transparent,RoundedCornerShape(17.dp)).padding(LajurSpacing.content),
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
    IdentityPage.Complete->invoke("Akun uji siap","Test flow complete")
    IdentityPage.NotFound->invoke("Halaman tidak ditemukan","Page not found")
}

@Composable
private fun AccessInput(value:String, hint:String, tag:String, secret:Boolean, last:Boolean, enabled:Boolean,
    issue:String?, submit:()->Unit, change:(String)->Unit): Unit = LajurSlot(UiPart.TextField) {
    val s=style
    val focus=LocalFocusManager.current
    var active by remember { mutableStateOf(false) }
    val shape=RoundedCornerShape(18.dp)
    val accent=when { issue!=null -> s.red; active -> s.green; else -> Color.Transparent }
    Column(Modifier.fillMaxWidth(),verticalArrangement=Arrangement.spacedBy(LajurSpacing.compact)) {
        LedgerTextInput(value,{ change(it.take(if(secret)128 else 254)) },
            Modifier.fillMaxWidth().testTag(tag).semantics{
                contentDescription=hint
                if(secret)password()
                if(issue!=null)error(issue)
            }.onFocusChanged { active=it.isFocused }.heightIn(min=58.dp)
                .background(s.card,shape).border(1.dp,accent,shape).padding(horizontal=15.dp,vertical=12.dp),
            singleLine=true,enabled=enabled,textStyle=TextStyle(color=s.text,fontSize=16.sp),
            cursorBrush=SolidColor(s.green),
            keyboardOptions=KeyboardOptions(keyboardType=if(secret)KeyboardType.Password else KeyboardType.Email,
                imeAction=if(last)ImeAction.Done else ImeAction.Next,autoCorrectEnabled=false),
            keyboardActions=KeyboardActions(onNext={focus.moveFocus(FocusDirection.Next)},onDone={if(last && enabled)submit()}),
            visualTransformation=if(secret)PasswordVisualTransformation() else VisualTransformation.None,
            decorationBox={ editor ->
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                    LajurIcon(if(secret)LajurGlyph.Shield else LajurGlyph.Person,if(active)s.green else s.muted,Modifier.size(20.dp))
                    Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.space(3))) {
                        if(value.isNotEmpty())Label(hint,12,color=s.muted,modifier=Modifier.clearAndSetSemantics{})
                        Box(contentAlignment=Alignment.CenterStart) {
                            if(value.isEmpty()) Label(hint,15,color=s.muted,modifier=Modifier.clearAndSetSemantics{})
                            editor()
                        }
                    }
                }
            })
        if(issue!=null)AccessError(issue)
    }
}

@Composable private fun AccessError(message:String) {
    Label(message,13,color=style.red,modifier=Modifier.testTag("identity-error")
        .semantics{ liveRegion=LiveRegionMode.Polite })
}

@Composable private fun AccessLink(text:String,tag:String,action:()->Unit) {
    Box(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget).testTag(tag).motionClick(onClick=action),
        contentAlignment=Alignment.Center) { Label(text,14,true,style.blue,align=TextAlign.Center) }
}

@Composable private fun AccessHeader(page:IdentityPage, tight:Boolean): Unit = LajurSlot(UiPart.Header) {
    val s=style
    val (scene,detail)=when(page) {
        IdentityPage.SignIn -> BookScene.Pass to s("Gunakan data contoh. Jangan masukkan email atau kata sandi asli.",
            "Use sample details. Never enter a real email or password.")
        IdentityPage.SignUp -> BookScene.NewPass to s("Buat akun latihan dengan data rekaan saja.",
            "Use made-up details for this practice account.")
        IdentityPage.Forgot -> BookScene.Mail to s("Buat tautan pemulihan lokal. Tidak ada email yang dikirim.",
            "Create a local recovery link. No email will be sent.")
        IdentityPage.Reset -> BookScene.Key to s("Gunakan 8–128 karakter. Hindari kata sandi asli.",
            "Use 8–128 characters. Never use a real password.")
        IdentityPage.Verify -> BookScene.Mail to s("Periksa alamat di bawah lalu lanjutkan simulasi. Tidak ada email yang dikirim.",
            "Check the address and continue the simulation. No email is sent.")
        IdentityPage.Welcome -> BookScene.Pocket to s("Mata uang dasar untuk latihan ini adalah rupiah.",
            "This exercise uses Indonesian rupiah.")
        IdentityPage.Complete -> BookScene.Confirm to s("Simulasi selesai. Tidak ada akses ke rekening atau perubahan pada bukumu.",
            "Simulation complete. No account access was granted or book changed.")
        IdentityPage.NotFound -> BookScene.Key to s("Tautan ini tidak dikenali.","This link is unknown.")
    }
    val steps=when(page){
        IdentityPage.Forgot, IdentityPage.Reset -> listOf(IdentityPage.Forgot,IdentityPage.Reset)
        else -> listOf(IdentityPage.SignUp,IdentityPage.Verify,IdentityPage.Welcome)
    }
    val step=steps.indexOf(page)
    val reveal=rememberReveal(page,Motion.IdentityStepDuration)
    Column(Modifier.fillMaxWidth().revealAt(reveal,0,8f),horizontalAlignment=Alignment.CenterHorizontally) {
        BookArt(scene,Modifier.fillMaxWidth().height(if(tight)90.dp else if(step==0)120.dp else 146.dp))
        if(step>=0) {
            val progress=s("Langkah ${step+1} dari ${steps.size}","Step ${step+1} of ${steps.size}")
            Row(Modifier.padding(vertical=LajurSpacing.item).semantics{contentDescription=progress},horizontalArrangement=Arrangement.spacedBy(LajurSpacing.space(5))){
                repeat(steps.size){i->Box(Modifier.size(if(i==step)26.dp else 12.dp,5.dp)
                    .background(if(i<=step)s.green else s.muted.copy(.35f),RoundedCornerShape(3.dp)))}
            }
        } else Spacer(Modifier.height(LajurSpacing.content))
        Label(s.identityTitle(page),if(tight)24 else 28,true,align=TextAlign.Center,
            modifier=Modifier.testTag("identity-title").semantics{heading()})
        Spacer(Modifier.height(LajurSpacing.related))
        Label(detail,14,color=s.muted,align=TextAlign.Center,modifier=Modifier.widthIn(max=320.dp))
    }
}

// Return only to the surface which opened the isolated exercise. No
// successful response in the simulator authorizes access to a real book.
internal fun Session.leaveIdentity(flow:IdentityFlow):Session{
    if(identityLab!==flow)return this
    val target=when {
        firstRun || ledger==null -> null
        identityReturn==Panel.RouteCheck || identityReturn==Panel.Directory -> identityReturn
        else -> Panel.Security
    }
    return copy(identityLab=null,identityReturn=null,identityEnglish=null,panel=target)
}

@Composable internal fun IdentityScreen(flow:IdentityFlow,model:LabModel): Unit = LajurSlot(UiPart.Page) {
    val s=style
    val focus=LocalFocusManager.current
    val page=flow.page
    // One page, one transient set of fields. Never save credentials to a
    // bundle, the session model, disk, logger or a clipboard.
    var address by remember(page){mutableStateOf("")}
    var secret by remember(page){mutableStateOf("")}
    var confirmation by remember(page){mutableStateOf("")}
    var now by remember{mutableLongStateOf(SystemClock.elapsedRealtime())}
    val deadline=if(page==IdentityPage.Verify)flow.verificationCooldownUntil else flow.resetCooldownUntil
    LaunchedEffect(page,deadline){
        now=SystemClock.elapsedRealtime()
        while(flow.cooldownSeconds(now)>0){
            delay(1000);now=SystemClock.elapsedRealtime()
        }
    }
    val waiting=flow.pending!=null
    val cooldown=flow.cooldownSeconds(now)
    fun edit(change:IdentityFlow.()->IdentityFlow)=model.update{
        // A stale callback cannot drive a later page or reopen a closed flow.
        if(identityLab!==flow)this else copy(identityLab=flow.change())
    }
    fun clear(){if(flow.issue!=null)edit{clearError()}}
    fun go(target:IdentityPage){focus.clearFocus();edit{navigate(target)}}
    fun close(){
        focus.clearFocus()
        model.update{leaveIdentity(flow)}
    }
    fun submit(op:IdentityOperation){
        if(waiting)return
        focus.clearFocus()
        edit{sampleRequest(op,address,secret,confirmation,SystemClock.elapsedRealtime())}
        if(op in setOf(IdentityOperation.SignIn,IdentityOperation.SignUp,IdentityOperation.ResetPassword)){
            secret="";confirmation=""
        }
        now=SystemClock.elapsedRealtime()
    }
    val creating=page==IdentityPage.SignUp
    val forgot=page==IdentityPage.Forgot
    val reset=page==IdentityPage.Reset
    val operation=when(page){
        IdentityPage.SignUp->IdentityOperation.SignUp
        IdentityPage.Forgot->IdentityOperation.RequestReset
        IdentityPage.Reset->IdentityOperation.ResetPassword
        else->IdentityOperation.SignIn
    }
    BackHandler{
        if(page in setOf(IdentityPage.SignIn,IdentityPage.Complete,IdentityPage.Welcome,IdentityPage.NotFound))close()
        else go(IdentityPage.SignIn)
    }
    val large=LocalDensity.current.fontScale>1.2f
    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().imePadding().testTag("identity-screen"),
        contentAlignment=Alignment.TopCenter) {
        val tight=large || maxWidth<355.dp || maxHeight<740.dp
        val showBrand=!large && maxWidth>=360.dp
        val minHeight=maxHeight
        key(page) {
            val reveal=rememberReveal(page,Motion.ContextChangeDuration)
            Column(Modifier.widthIn(max=460.dp).fillMaxWidth().verticalScroll(rememberScrollState())
                .heightIn(min=minHeight).padding(horizontal=if(tight)16.dp else 24.dp,vertical=16.dp),
                verticalArrangement=Arrangement.SpaceBetween){
                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.SpaceBetween){
                    if(showBrand) BrandName()
                    Action(s("EN","ID"),Modifier.widthIn(min=48.dp).testTag("identity-language").semantics {
                        contentDescription=s("Switch to English","Ganti ke Bahasa Indonesia")
                    },enabled=!waiting){
                        focus.clearFocus()
                        model.update{if(identityLab===flow && flow.pending==null)copy(identityEnglish=!s.english) else this}
                    }
                    Action(s("Keluar uji","Exit test"),Modifier.testTag("identity-exit")){close()}
                }
                Spacer(Modifier.height(LajurSpacing.control))
                AccessHeader(page,tight)
                Spacer(Modifier.height(LajurSpacing.inset))
                Column(Modifier.fillMaxWidth().revealAt(reveal,1,8f),verticalArrangement=Arrangement.spacedBy(LajurSpacing.item)){
                    val issue=flow.issue
                    val message=issue?.let{s.identityIssue(it)}
                    val notice=s("Simulasi lokal","Local simulation")
                    if(waiting) Label(s("Memeriksa…","Checking…"),14,color=s.muted,
                        modifier=Modifier.semantics{liveRegion=LiveRegionMode.Polite})
                    if(issue!=null && issue !in listOf(IdentityIssue.InvalidEmail,IdentityIssue.InvalidPassword,IdentityIssue.Mismatch))
                        AccessError(requireNotNull(message))
                    when(page) {
                        IdentityPage.SignIn,IdentityPage.SignUp,IdentityPage.Forgot,IdentityPage.Reset -> {
                            if(reset && !flow.resetAuthorized) {
                                if(issue==null)AccessError(s.identityIssue(IdentityIssue.InvalidLink))
                                Action(s("Minta tautan baru","Request a new link"),Modifier.fillMaxWidth().testTag("identity-new-link"),true){go(IdentityPage.Forgot)}
                            } else {
                                Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                                    Label(notice,13,true,s.muted,Modifier.weight(1f))
                                    Row(Modifier.heightIn(min=LajurSpacing.touchTarget).testTag("identity-fill").motionClick(!waiting){
                                        focus.clearFocus()
                                        address=if(creating)"new@example.invalid" else "demo@example.invalid"
                                        if(!forgot){secret=if(reset)"sample-new" else "sample-only";confirmation=secret}
                                        clear()
                                    }.padding(horizontal=LajurSpacing.compact),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.compact)){
                                        LajurIcon(LajurGlyph.Spark,s.blue,Modifier.size(16.dp))
                                        Label(s("Isi contoh","Fill sample"),14,true,s.blue)
                                    }
                                }
                                if(!reset) AccessInput(address,s("Email uji","Test email"),if(forgot)"identity-reset-email" else "identity-email",
                                    false,forgot,!waiting,message.takeIf{issue==IdentityIssue.InvalidEmail},
                                    {if(!forgot || cooldown==0L)submit(operation)}){address=it;clear()}
                                if(!forgot)AccessInput(secret,if(reset)s("Kata sandi baru","New password") else s("Kata sandi uji","Test password"),
                                    if(reset)"identity-new-password" else "identity-password",true,!creating&&!reset,!waiting,
                                    message.takeIf{issue==IdentityIssue.InvalidPassword},{submit(operation)}){secret=it;clear()}
                                if(creating||reset)AccessInput(confirmation,s("Konfirmasi kata sandi","Confirm password"),"identity-confirm",true,true,!waiting,
                                    message.takeIf{issue==IdentityIssue.Mismatch},{submit(operation)}){confirmation=it;clear()}
                                if(forgot&&flow.resetDispatched){
                                    Label(s("Tautan uji siap di perangkat ini.","The test link is ready on this device."),13,true,s.green,
                                        Modifier.semantics{liveRegion=LiveRegionMode.Polite})
                                    Action(s("Buka tautan uji","Open test link"),Modifier.fillMaxWidth().testTag("identity-open-reset"),true,!waiting){
                                        edit{if(resetDispatched)trustedResetEntry()else this}
                                    }
                                }
                                val action=when{
                                    creating->s("Buat akun uji","Create test account")
                                    reset->s("Atur ulang kata sandi","Reset password")
                                    forgot&&cooldown>0->s("Kirim ulang · ${cooldown} dtk","Resend · ${cooldown}s")
                                    forgot->s("Minta tautan uji","Request test link")
                                    else->s("Masuk","Sign in")
                                }
                                val tag=when{forgot->"identity-request-reset";reset->"identity-reset-submit";else->"identity-submit"}
                                Action(action,Modifier.fillMaxWidth().testTag(tag),!forgot||!flow.resetDispatched,!waiting&&(!forgot||cooldown==0L)){submit(operation)}
                                if(page==IdentityPage.SignIn){
                                    AccessLink(s("Lupa kata sandi?","Forgot password?"),"identity-forgot"){go(IdentityPage.Forgot)}
                                    Hairline()
                                    Action(s("Buat akun","Create account"),Modifier.fillMaxWidth().testTag("identity-sign-up")){go(IdentityPage.SignUp)}
                                }else AccessLink(if(creating)s("Sudah punya akun? Masuk","Have an account? Sign in")
                                    else s("Kembali ke masuk","Back to sign in"),"identity-sign-in"){go(IdentityPage.SignIn)}
                            }
                        }
                        IdentityPage.Verify->{
                            Card{CatalogRow(s("Email uji","Test email"),flow.email.orEmpty(),glyph=LajurGlyph.Person)}
                            Action(s("Simulasikan verifikasi","Simulate verification"),Modifier.fillMaxWidth().testTag("identity-check"),true,!waiting){submit(IdentityOperation.CheckVerification)}
                            Action(if(cooldown>0)s("Kirim ulang · ${cooldown} dtk","Resend · ${cooldown}s")else s("Kirim ulang uji","Test resend"),
                                Modifier.fillMaxWidth().testTag("identity-resend"),enabled=!waiting&&cooldown==0L){submit(IdentityOperation.ResendVerification)}
                            AccessLink(s("Kembali ke masuk","Return to sign in"),"identity-sign-in"){go(IdentityPage.SignIn)}
                        }
                        IdentityPage.Welcome->{
                            Card{CatalogRow("IDR",s("Rupiah Indonesia","Indonesian rupiah"),glyph=LajurGlyph.Globe,mode=RowMode.Radio(true))}
                            Action(s("Gunakan rupiah","Use rupiah"),Modifier.fillMaxWidth().testTag("identity-currency"),true,!waiting){submit(IdentityOperation.SetCurrency)}
                        }
                        IdentityPage.Complete->{
                            Card{CatalogRow(s("Akun uji","Test account"),flow.email.orEmpty(),glyph=LajurGlyph.Shield)}
                            Action(s("Selesai","Done"),Modifier.fillMaxWidth().testTag("identity-complete"),true,flow.canComplete){close()}
                        }
                        IdentityPage.NotFound->AccessLink(s("Kembali ke masuk","Return to sign in"),"identity-sign-in"){go(IdentityPage.SignIn)}
                    }
                }
                Spacer(Modifier.height(LajurSpacing.inset))
            }
        }
    }
}
