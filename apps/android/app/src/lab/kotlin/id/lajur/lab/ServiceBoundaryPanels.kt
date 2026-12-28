package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*
import java.time.ZoneOffset

internal fun Ledger.sampleServiceTime()=asOf.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
internal fun sampleBank(ledger:Ledger)=SampleBankConnection("sample-bank","Bank contoh",
    ledger.accounts.take(2).map{it.id},ledger.sampleServiceTime()+7*86_400_000L)

@Composable internal fun BankConnectionsPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val connection=session.bankConnection
    Card{
        PanelHeading(LajurGlyph.Banknote,s("Koneksi rekening · uji","Bank connections · test"))
        Label(s("Tidak ada bank, kredensial, saldo eksternal atau sinkronisasi nyata. Contoh ini merujuk dua rekening sintetis dari jurnal.","No real bank, credentials, external balance or sync. This sample refers to two synthetic journal accounts."),13,color=s.muted)
    }
    if(connection==null||connection.disconnected)Card{
        Label(s("Tidak ada koneksi uji aktif","No active test connection"),16,true)
        Action(s("Buat ulang contoh lokal","Reset local sample"),Modifier.fillMaxWidth().testTag("bank-reset"),primary=true){model.update{copy(bankConnection=sampleBank(ledger),bankConnectionId=null)}}
    }else CatalogGroup{
        val ready=connection.stateAt(ledger.sampleServiceTime())==BankConnectionState.Ready
        val status=if(ready)s("Izin uji aktif","Test consent active") else s("Izin uji berakhir","Test consent expired")
        CatalogRow(connection.name,status+" · "+s("${connection.accountIds.size} rekening contoh","${connection.accountIds.size} sample accounts"),
            glyph=LajurGlyph.Cards,captionColor=if(ready)s.muted else s.red,
            modifier=Modifier.testTag("bank-open-"+connection.id),open={model.update{copy(panel=Panel.BankConnectionDetail,bankConnectionId=connection.id)}})
    }
}
@Composable internal fun BankConnectionDetailPanel(session:Session,ledger:Ledger,model:LabModel){
    val s=style
    val connection=session.bankConnection?.takeIf{it.id==session.bankConnectionId&&!it.disconnected}
    if(connection==null){Card{
        Label(s("Koneksi tidak ditemukan","Connection not found"),18,true)
        Action(s("Kembali ke koneksi","Back to connections"),Modifier.fillMaxWidth().testTag("bank-notfound-back")){model.update{copy(panel=Panel.BankConnections,bankConnectionId=null)}}
    };return}
    val now=ledger.sampleServiceTime()
    val state=connection.stateAt(now)
    var rename by remember{mutableStateOf(false)}
    var name by remember(connection.name){mutableStateOf(connection.name)}
    var disconnect by remember{mutableStateOf(false)}
    var error by remember{mutableStateOf(false)}
    Card{
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
            Badge(LajurGlyph.Link)
            Column(Modifier.weight(1f)) {
                Label(s("Simulasi lokal","Local simulation"),12,color=s.muted)
                Label(connection.name,20,true)
            }
        }
        Spacer(Modifier.height(5.dp))
        Label(when(state){
            BankConnectionState.Ready->s("Izin akses contoh aktif","Scenario: consent valid")
            BankConnectionState.ConsentExpired->s("Izin akses contoh berakhir","Scenario: consent expired")
            BankConnectionState.Disconnected->s("Terputus","Disconnected")
        },13,color=if(state==BankConnectionState.Ready)s.blue else s.red)
        Label(s("Saldo berasal dari Jurnal. Tidak ada akses ke bank.","Balances come from the journal. No live bank access."),12,color=s.muted)
        if(rename){
            Field(name,s("Nama koneksi contoh","Sample connection name"),"bank-name",caption=true){name=it.take(255);error=false}
            Action(s("Simpan nama uji","Save test name"),Modifier.fillMaxWidth().testTag("bank-save-name"),primary=true,enabled=name.isNotBlank()){
                model.update{val next=bankConnection?.rename(connection.id,name);error=next==null;if(next==null)this else copy(bankConnection=next)}
                if(!error)rename=false
            }
            Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){rename=false}
        }else Action(s("Ubah nama","Rename"),Modifier.fillMaxWidth().testTag("bank-rename")){name=connection.name;rename=true;disconnect=false}
        if(error)Label(s("Perubahan tidak valid.","Invalid change."),13,color=s.red)
    }
    Card{
        Label(s("Rekening terkait","Linked accounts (sample)"),16,true)
        connection.accountIds.forEach{accountId->ledger.accounts.firstOrNull{it.id==accountId}?.let{a->
            CatalogRow(a.name,amount=ledger.balances[a]?:0L,account=a)
        }}
    }
    Card{
        PanelHeading(LajurGlyph.Repeat,s("Sinkronisasi uji","Test sync"),connection.name)
        Action(s("Sinkronisasi belum terhubung","Sync not connected"),Modifier.fillMaxWidth().testTag("bank-sync"),enabled=false){}
        Action(if(state==BankConnectionState.Ready)s("Simulasikan izin berakhir","Test expired consent scenario")else s("Aktifkan kembali izin contoh","Test valid consent scenario"),Modifier.fillMaxWidth().testTag("bank-consent-scenario")){
            model.update{copy(bankConnection=bankConnection?.copy(consentUntil=if(state==BankConnectionState.Ready)now else now+7*86_400_000L))}
        }
    }
    Card{
        if(disconnect){
            Label(s("Lepas koneksi contoh?","Disconnect sample connection?"),16,true)
            Label(s("Rekening dan seluruh transaksi tetap dipertahankan; penghapusan rekening memerlukan layanan server dan tidak tersedia.","Accounts and all transactions are preserved; removing accounts requires the server and is unavailable."),13,color=s.muted)
            IntentAction(s("Putus koneksi contoh","Disconnect sample"),Modifier.fillMaxWidth().testTag("bank-disconnect-confirm"),ActionIntent.Destructive,true){
                model.update{val next=bankConnection?.disconnect(connection.id,false);if(next==null)this else copy(bankConnection=next,bankConnectionId=null,panel=Panel.BankConnections)}
            }
            Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){disconnect=false}
        }else IntentAction(s("Putus koneksi contoh","Disconnect sample"),Modifier.fillMaxWidth().testTag("bank-disconnect"),ActionIntent.Destructive,true){disconnect=true;rename=false}
    }
}

private enum class BillingScenario { Trial, Active, PastDue, Paused, Cancellation, Ended, Lifetime, Activating, Apple }
private fun BillingScenario.snapshot(now:Long):BillingProjection{
    val active=BillingSubscription(BillingTier.Plus,BillingCycle.Year,BillingProvider.Stripe,SubscriptionState.Active,now+30*86_400_000L)
    val base=BillingProjection(verified=true,canSee=true)
    return when(this){
        BillingScenario.Trial->base.copy(trialDaysLeft=17)
        BillingScenario.Active->base.copy(subscription=active)
        BillingScenario.PastDue->base.copy(subscription=active.copy(state=SubscriptionState.PastDue))
        BillingScenario.Paused->base.copy(subscription=active.copy(state=SubscriptionState.Paused))
        BillingScenario.Cancellation->base.copy(subscription=active.copy(cancelScheduled=true))
        BillingScenario.Ended->base.copy(readOnly=true,subscription=active.copy(state=SubscriptionState.Canceled,periodEndsAt=now-1))
        BillingScenario.Lifetime->base.copy(lifetime=BillingTier.EarlyAdopter)
        BillingScenario.Activating->base.copy(checkoutPending=true)
        BillingScenario.Apple->base.copy(subscription=active.copy(provider=BillingProvider.Apple,cycle=BillingCycle.Month))
    }
}
private fun Style.billingStatus(status:BillingPresentation)=when(status){
    BillingPresentation.Unverified->invoke("Belum terverifikasi","Unverified")
    BillingPresentation.Trial->invoke("Masa percobaan","Trial")
    BillingPresentation.Active->invoke("Aktif","Active")
    BillingPresentation.PastDue->invoke("Pembayaran tertunda","Payment past due")
    BillingPresentation.Paused->invoke("Dijeda","Paused")
    BillingPresentation.CancelScheduled->invoke("Berakhir pada akhir periode","Ends at period end")
    BillingPresentation.Ended->invoke("Berakhir · baca saja","Ended · read only")
    BillingPresentation.Lifetime->invoke("Akses seumur hidup","Lifetime access")
    BillingPresentation.Activating->invoke("Menunggu aktivasi","Awaiting activation")
}
@Composable internal fun BillingPanel(ledger:Ledger){
    val s=style
    var sample by remember{mutableStateOf<BillingScenario?>(null)}
    var expanded by remember{mutableStateOf(false)}
    androidx.activity.compose.BackHandler(expanded){expanded=false}
    val now=ledger.sampleServiceTime()
    val projection=sample?.snapshot(now)?:BillingProjection()
    val status=projection.statusAt(now)
    Card{
        val late=status in setOf(BillingPresentation.PastDue,BillingPresentation.Ended)
        PanelHeading(LajurGlyph.Cards,if(sample==null)s("Status belum terverifikasi","Status unverified")
            else s("Contoh langganan","Sample subscription"),tone=if(late)s.red else s.blue)
        Label(s.billingStatus(status),21,true,color=if(status in setOf(BillingPresentation.PastDue,BillingPresentation.Ended))s.red else s.text,modifier=Modifier.testTag("billing-status"))
        projection.trialDaysLeft?.let{Label(s("$it hari tersisa dari 40 hari uji","$it days left of 40-day trial"),13,color=s.muted)}
        projection.subscription?.let{sub->Label(sub.tier.name+" · "+if(sub.cycle==BillingCycle.Year)s("Tahunan","Yearly")else s("Bulanan","Monthly"),14,true)}
        Label(when(projection.management()){
            BillingManagement.AppStore->s("Pengelolaan melalui App Store, bukan checkout web.","Managed through App Store, not web checkout.")
            BillingManagement.StripePortal->s("Pengelolaan melalui portal pembayaran.","Managed through billing portal.")
            BillingManagement.None->s("Tidak ada pengelolaan pembayaran tersedia.","No billing management available.")
        },12,color=s.muted)
        Hairline()
        Label(s("Simulasi lokal. Tidak ada pembayaran atau perubahan paket asli.","Local simulation. No payments or real plan changes."),12,color=s.muted)
        Action(s("Kelola langganan tidak tersedia","Subscription management unavailable"),Modifier.fillMaxWidth().testTag("billing-manage"),enabled=false){}
    }
    CatalogGroup{
        CatalogRow(s("Uji status paket","Preview plan status"),sample?.let{ if(it==BillingScenario.Apple)"App Store" else s.billingStatus(status) }
            ?:s("Pilih contoh","Select example"),glyph=LajurGlyph.Sliders,modifier=Modifier.testTag("billing-scenario"),mode=RowMode.Disclosure(expanded),open={expanded=!expanded})
        if(expanded){
            CatalogGroup(picker=true, radioGroup=true){
                CatalogRow(s("Kembali ke status tidak diketahui","Return to unknown status"),mode=RowMode.Radio(sample==null),open={sample=null;expanded=false})
                BillingScenario.entries.forEach{value->SheetRule();CatalogRow(
                    if(value==BillingScenario.Apple)"App Store"else s.billingStatus(value.snapshot(now).statusAt(now)),
                    mode=RowMode.Radio(sample==value),modifier=Modifier.testTag("billing-scenario-"+value.name),open={sample=value;expanded=false})}
            }
        }
    }
}

@Composable internal fun AdministrationPanel(){
    val s=style
    var sampleAdmin by remember{mutableStateOf(false)}
    var notifications by remember{mutableStateOf(false)}
    var title by remember{mutableStateOf("")}
    var message by remember{mutableStateOf("")}
    var recipients by remember{mutableStateOf("")}
    var icon by remember{mutableStateOf(BroadcastIcon.Info)}
    var review by remember{mutableStateOf(false)}
    val draft=SampleBroadcast(title,message,recipients,icon)
    Card{
        PanelHeading(LajurGlyph.Shield,s("Status akses","Access status"),tone=s.muted)
        Label(s("Akses admin server tidak terverifikasi. Tidak ada operasi administratif yang dapat dijalankan.","Server admin access is unverified. No administrative operation can be performed."),13,color=s.red)
        if(!sampleAdmin)Action(s("Tinjau contoh antarmuka admin","Inspect sample admin interface"),Modifier.fillMaxWidth().testTag("admin-sample"),primary=true){sampleAdmin=true}
        else Action(s("Tutup contoh","Close sample"),Modifier.fillMaxWidth().testTag("admin-close-sample")){sampleAdmin=false;review=false;title="";message="";recipients=""}
    }
    if(!sampleAdmin)return
    PanelHeading(LajurGlyph.Sliders,s("Pratinjau admin","Admin preview"),s("Hak akses tetap sama","Access rights stay unchanged"))
    ChoiceSegments(listOf(s("Investasi","Investments"), s("Notifikasi","Notifications")),
        if (notifications) 1 else 0, { if(it == 0) "admin-invest" else "admin-notifications" },
        inverse=true, role=androidx.compose.ui.semantics.Role.Tab) {
        notifications = it == 1
        review = false
    }
    if(!notifications){
        Card{
            Label(s("Sinkronisasi harga","Price sync"),16,true)
            Label(s("Memerlukan otorisasi admin dan sumber harga server.","Requires server admin authorization and price source."),13,color=s.muted)
            Action(s("Sinkronisasi tidak tersedia","Sync unavailable"),Modifier.fillMaxWidth().testTag("admin-price-sync"),enabled=false){}
        }
        Card{
            Label(s("Unggah harga sekuritas","Upload security prices"),16,true)
            Label(s("Pilih sekuritas, petakan data dan periksa harga yang sudah ada melalui server sebelum unggah.","Choose security, map data and check existing prices through the server before upload."),13,color=s.muted)
            Action(s("Unggah tidak tersedia","Upload unavailable"),Modifier.fillMaxWidth().testTag("admin-price-upload"),enabled=false){}
        }
    }else Card{
        Label(s("Pratinjau notifikasi contoh","Preview sample notification"),16,true)
        Field(title,s("Judul contoh","Sample title"),"admin-title"){title=it.take(200);review=false}
        MultilineField(message,s("Pesan contoh","Sample message"),"admin-message"){message=it.take(1000);review=false}
        Field(recipients,s("Penerima @example.invalid","Sample @example.invalid recipients"),"admin-recipients"){recipients=it.take(2000);review=false}
        CatalogGroup(radioGroup=true){BroadcastIcon.entries.forEachIndexed{i,value->
            if(i>0)SheetRule()
            CatalogRow(when(value){
                BroadcastIcon.Info->s("Informasi","Info")
                BroadcastIcon.Announcement->s("Pengumuman","Announcement")
                BroadcastIcon.Success->s("Berhasil","Success")
                BroadcastIcon.Warning->s("Peringatan","Warning")
            },mode=RowMode.Radio(icon==value),modifier=Modifier.testTag("admin-icon-"+value.name),open={icon=value;review=false})
        }}
        Label(s("Penerima contoh wajib diisi, maksimum 20 alamat. Pengiriman ke semua pengguna diblokir.","Sample recipients required, maximum 20 addresses. Broadcast to all users is blocked."),12,color=s.muted)
        Action(s("Tinjau draf","Review draft"),Modifier.fillMaxWidth().testTag("admin-review"),primary=true,enabled=draft.validForPreview(sampleAdmin)){review=true}
        if(review&&draft.validForPreview(sampleAdmin)){
            Label(title,17,true)
            if(message.isNotBlank())Label(message,14)
            Label(s("${draft.recipientList()!!.size} penerima contoh","${draft.recipientList()!!.size} sample recipients"),13,color=s.muted)
            Action(s("Pengiriman tidak tersedia","Sending unavailable"),Modifier.fillMaxWidth().testTag("admin-send"),enabled=false){}
        }
    }
}
