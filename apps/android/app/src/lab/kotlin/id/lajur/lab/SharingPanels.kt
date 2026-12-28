package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*

internal fun Style.sharePermission(permission:SharePermission)=when(permission){
    SharePermission.Read->invoke("Baca saja","Read only")
    SharePermission.Write->invoke("Baca dan tulis","Read and write")
    SharePermission.Manage->invoke("Kelola penerima","Manage recipients")
}
private fun Style.shareScope(access:ShareAccess)=when(access.scope){
    ShareWriteScope.Own->invoke("Ubah transaksi sendiri saja","Edit own transactions only")
    ShareWriteScope.All->invoke("Ubah seluruh transaksi yang diizinkan","Edit all authorized transactions")
    null->if(access.kind==ShareKind.Tracker&&access.permission!=SharePermission.Read)
        invoke("Tautkan transaksi sendiri saja","Link own transactions only")else null
}
private fun Style.shareKind(kind:ShareKind)=when(kind){
    ShareKind.Account->invoke("Rekening","Account")
    ShareKind.Household->invoke("Rumah tangga","Household")
    ShareKind.Tracker->invoke("Pelacak","Tracker")
}
internal fun Style.inviteStatus(status:ShareInvitationStatus)=when(status){
    ShareInvitationStatus.Pending->invoke("Menunggu","Pending")
    ShareInvitationStatus.Accepted->invoke("Diterima","Accepted")
    ShareInvitationStatus.Declined->invoke("Ditolak","Declined")
    ShareInvitationStatus.Revoked->invoke("Dibatalkan","Revoked")
    ShareInvitationStatus.Expired->invoke("Kedaluwarsa","Expired")
}
@Composable internal fun ShareAccessLines(access:ShareAccess){
    val s=style
    Label(s.sharePermission(access.permission),13,true,color=s.blue)
    s.shareScope(access)?.let{Label(it,12,color=s.muted)}
}

@Composable internal fun SharedWithMePanel(session:Session,model:LabModel){
    val s=style
    val snapshot=session.sharingLab
    var review by remember{mutableStateOf<String?>(null)}
    var leaving by remember{mutableStateOf<String?>(null)}
    var issue by remember{mutableStateOf(false)}
    val now=System.currentTimeMillis()
    fun change(block:SharingLab.()->SharingLab?){
        model.update {
            if (panel!=session.panel || sharingLab!==snapshot || identityLab!=null) this
            else {
                val result=sharingLab.block()
                issue=result==null
                if(result==null)this else copy(sharingLab=result)
            }
        }
    }
    val pending=snapshot.inbox.filter{it.statusAt(now)==ShareInvitationStatus.Pending}
    if (pending.isEmpty() && snapshot.received.isEmpty()) {
        EmptyPanel(LajurGlyph.Group,s("Belum ada akses bersama","Nothing shared yet"),
            s("Undangan dan akses yang kamu terima akan muncul di sini. Simulasi ini tidak membuka buku orang lain.",
              "Invitations and accepted access will appear here. This simulation cannot open another person's book."),
            scene=BookScene.Mail) {
            Action(s("Lihat rumah tangga uji","View test household"),Modifier.fillMaxWidth().testTag("sharing-household"),true) {
                model.update { if (panel==Panel.SharedWithMe && sharingLab===snapshot) copy(panel=Panel.Household) else this }
            }
        }
        return
    }
    Card{
        Label(s("Berbagi dengan saya · uji","Shared with me · test"),17,true)
        Label(s("Sumber daya di bawah hanya contoh metadata. Tidak membuka akun, transaksi atau pelacak pihak lain.","The resources below are sample metadata only. They do not open another party's accounts, transactions or trackers."),12,color=s.muted)
    }
    if(issue)Label(s("Tindakan uji ditolak oleh aturan penerima, izin atau masa berlaku.","Test action refused by recipient, permission or expiry rules."),13,color=s.red)
    PanelHeading(LajurGlyph.Clock,s("Undangan masuk","Received invitations"),pending.size.toString())
    if(pending.isEmpty())Label(s("Tidak ada undangan menunggu.","No pending invitations."),13,color=s.muted)
    pending.forEach{invite->key(invite.id){Card{
        Label(invite.resourceName,16,true)
        Label(s.shareKind(invite.access.kind)+" · "+invite.ownerEmail,12,color=s.muted)
        ShareAccessLines(invite.access)
        if(review==invite.id){
            Label(s("Mata uang dasar pemilik: ","Owner base currency: ")+invite.ownerCurrency,13)
            if(invite.ownerCurrency!="IDR")Label(s("Mata uang dasar tidak sama. Penerimaan diblokir.","Base currencies differ. Acceptance is blocked."),13,color=s.red)
            Action(s("Terima undangan uji","Accept test invitation"),Modifier.fillMaxWidth().testTag("share-accept-"+invite.id),primary=true,
                enabled=invite.canAccept(SHARE_SAMPLE_EMAIL,"IDR",now)){
                change{accept(invite.id,System.currentTimeMillis())};review=null
            }
            Action(s("Tolak undangan","Decline invitation"),Modifier.fillMaxWidth().testTag("share-decline-"+invite.id),enabled=invite.canDecline(SHARE_SAMPLE_EMAIL,now)){
                change{decline(invite.id,System.currentTimeMillis())};review=null
            }
            Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){review=null}
        }else Action(s("Tinjau undangan","Review invitation"),Modifier.fillMaxWidth().testTag("share-review-"+invite.id)){review=invite.id;leaving=null;issue=false}
    }}}
    PanelHeading(LajurGlyph.Shield,s("Akses yang diterima","Accepted access"),snapshot.received.size.toString())
    if(snapshot.received.isEmpty())Label(s("Belum ada akses diterima.","No accepted access."),13,color=s.muted)
    ShareKind.entries.forEach{kind->
        val shares=snapshot.received.filter{it.access.kind==kind}
        if(shares.isNotEmpty())Label(s.shareKind(kind),13,true,color=s.muted)
        shares.forEach{row->key(row.id){Card{
            Label(row.resourceName,16,true)
            Label(row.ownerEmail,12,color=s.muted)
            ShareAccessLines(row.access)
            if(leaving==row.id){
                Label(s("Akses uji ini akan dilepas. Tidak menghapus data pemilik.","This test access will be removed. The owner's data is not deleted."),13,color=s.red)
                IntentAction(s("Keluar dari akses","Leave share"),Modifier.fillMaxWidth().testTag("share-leave-confirm"),ActionIntent.Destructive,true){
                    change{leave(row.id)};leaving=null
                }
                Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){leaving=null}
            }else Action(s("Keluar dari akses uji","Leave test share"),Modifier.fillMaxWidth().testTag("share-leave-"+row.id)){leaving=row.id;review=null;issue=false}
        }}}
    }
}

@Composable internal fun HouseholdPanel(session:Session,model:LabModel){
    val s=style
    val snapshot=session.sharingLab
    var email by remember{mutableStateOf("")}
    var permission by remember{mutableStateOf(SharePermission.Read)}
    var scope by remember{mutableStateOf(ShareWriteScope.Own)}
    var memberId by remember{mutableStateOf<String?>(null)}
    var memberPermission by remember{mutableStateOf(SharePermission.Read)}
    var memberScope by remember{mutableStateOf(ShareWriteScope.Own)}
    var revokeId by remember{mutableStateOf<String?>(null)}
    var cancelId by remember{mutableStateOf<String?>(null)}
    var issue by remember{mutableStateOf(false)}
    val now=System.currentTimeMillis()
    fun change(block:SharingLab.()->SharingLab?){
        model.update {
            if (panel!=session.panel || sharingLab!==snapshot || identityLab!=null) this
            else {
                val result=sharingLab.block()
                issue=result==null
                if(result==null)this else copy(sharingLab=result)
            }
        }
    }
    Card{
        PanelHeading(LajurGlyph.Home,SHARE_SAMPLE_EMAIL,s("Pemilik · rumah tangga uji","Owner · test household"))
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            StatTile(s("Anggota lain","Other members"),snapshot.members.size.toString(),s.blue,Modifier.weight(1f))
            val pending=snapshot.sent.count{it.statusAt(now)==ShareInvitationStatus.Pending}
            StatTile(s("Undangan aktif","Active invitations"),pending.toString(),symbolColor(LajurGlyph.Clock),Modifier.weight(1f))
        }
        Label(s("Simulasi lokal tanpa email atau akses jurnal sungguhan.","Local simulation without real email or journal access."),12,color=s.muted)
    }
    if(issue)Label(s("Tindakan uji tidak valid atau batas undangan tercapai.","Invalid test action or invitation limit reached."),13,color=s.red)
    Label(s("Anggota","Members"),16,true)
    if(snapshot.members.isEmpty()) EmptyPanel(LajurGlyph.Group,s("Belum ada anggota lain","No other members yet"),
        s("Gunakan alamat contoh di bawah untuk mencoba izin baca atau tulis. Undangan hanya berlaku selama sesi ini.",
          "Try read or write access with a sample address below. Invites last only for this session."))
    snapshot.members.forEach{member->key(member.id){Card{
        PanelHeading(LajurGlyph.Person,member.email,s.sharePermission(member.access.permission))
        s.shareScope(member.access)?.let{Label(it,12,color=s.muted)}
        if(memberId==member.id){
            SharePolicyPicker(memberPermission,memberScope,"house-member",{memberPermission=it},{memberScope=it})
            Action(s("Simpan izin uji","Save test permission"),Modifier.fillMaxWidth().testTag("house-member-save"),primary=true){
                change{changeMember(member.id,memberPermission,memberScope)};memberId=null
            }
            Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){memberId=null}
        }else if(revokeId==member.id){
            Label(s("Cabut akses uji untuk ","Revoke test access for ")+member.email+"?",13,color=s.red)
            IntentAction(s("Cabut akses","Revoke access"),Modifier.fillMaxWidth().testTag("house-member-revoke-confirm"),ActionIntent.Destructive,true){change{revokeMember(member.id)};revokeId=null}
            Action(s("Batal","Cancel"),Modifier.fillMaxWidth()){revokeId=null}
        }else Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            Action(s("Ubah izin","Edit permission"),Modifier.weight(1f).testTag("house-member-edit-"+member.id)){
                memberId=member.id;memberPermission=member.access.permission;memberScope=member.access.scope?:ShareWriteScope.Own;revokeId=null
            }
            Action(s("Cabut","Revoke"),Modifier.weight(1f).testTag("house-member-revoke-"+member.id)){revokeId=member.id;memberId=null}
        }
    }}}
    PanelHeading(LajurGlyph.Person,s("Undang anggota uji","Invite test member"))
    Card{
        Field(email,s("Email @example.invalid","Email @example.invalid"),"house-invite-email",caption=true,keyboardType=androidx.compose.ui.text.input.KeyboardType.Email){email=it.take(254);issue=false}
        SharePolicyPicker(permission,scope,"house-invite",{permission=it},{scope=it})
        Action(s("Buat undangan lokal","Create local invitation"),Modifier.fillMaxWidth().testTag("house-invite-create"),primary=true,
            enabled=validIdentityEmail(email)&&email.endsWith("@example.invalid",true)){
            change{invite(email,permission,scope,System.currentTimeMillis())}
            if(!issue)email=""
        }
        Label(s("Berlaku 7 hari. Maksimal 10 undangan aktif. Tidak ada email atau tautan asli.","Expires in 7 days; up to 10 pending invitations per household. No real mail or link is created."),12,color=s.muted)
    }
    if(snapshot.sent.isNotEmpty()) Label(s("Undangan terkirim · uji","Sent invitations · test"),16,true)
    snapshot.sent.asReversed().forEach{invite->key(invite.id){Card{
        PanelHeading(LajurGlyph.Clock,invite.recipientEmail,s.inviteStatus(invite.statusAt(now)))
        ShareAccessLines(invite.access)
        if(cancelId==invite.id){
            Label(s("Batalkan undangan lokal ini?","Cancel this local invitation?"),13,color=s.red)
            IntentAction(s("Batalkan undangan","Cancel invitation"),Modifier.fillMaxWidth().testTag("house-invite-cancel-confirm"),ActionIntent.Destructive,true){change{cancel(invite.id,System.currentTimeMillis())};cancelId=null}
            Action(s("Kembali","Back"),Modifier.fillMaxWidth()){cancelId=null}
        }else{
            if(invite.canResend(SHARE_SAMPLE_EMAIL,now))Action(s("Kirim ulang uji","Test resend"),Modifier.fillMaxWidth().testTag("house-invite-resend-"+invite.id)){change{resend(invite.id,System.currentTimeMillis())}}
            if(invite.statusAt(now)==ShareInvitationStatus.Pending)Action(s("Batalkan","Cancel"),Modifier.fillMaxWidth().testTag("house-invite-cancel-"+invite.id)){cancelId=invite.id}
        }
    }}}
    Label(s("Rumah tangga yang saya ikuti","Households I joined"),16,true)
    snapshot.received.filter{it.access.kind==ShareKind.Household}.forEach{row->Card{Label(row.resourceName,15,true);ShareAccessLines(row.access)}}
    Action(s("Lihat akses dan undangan masuk","View access and received invitations"),Modifier.fillMaxWidth().testTag("house-shared-inbox")){model.update{copy(panel=Panel.SharedWithMe)}}
}
@Composable private fun SharePolicyPicker(permission:SharePermission,scope:ShareWriteScope,tag:String,changePermission:(SharePermission)->Unit,changeScope:(ShareWriteScope)->Unit){
    val s=style
    Label(s("Izin","Permission"),13,true)
    CatalogGroup(radioGroup=true){
        listOf(SharePermission.Read,SharePermission.Write).forEachIndexed{i,p->
            if(i>0)SheetRule()
            CatalogRow(if(p==SharePermission.Read)s("Baca saja","Read only")else s("Baca dan tulis","Read and write"),
                mode=RowMode.Radio(permission==p),modifier=Modifier.testTag(tag+"-"+p.name),open={changePermission(p)})
        }
    }
    if(permission==SharePermission.Write){
        Label(s("Cakupan perubahan transaksi","Transaction write scope"),13,true)
        CatalogGroup(radioGroup=true){
            ShareWriteScope.entries.forEachIndexed{i,item->
                if(i>0)SheetRule()
                CatalogRow(if(item==ShareWriteScope.Own)s("Transaksi sendiri","Own transactions")else s("Semua transaksi","All transactions"),
                    mode=RowMode.Radio(scope==item),modifier=Modifier.testTag(tag+"-"+item.name),open={changeScope(item)})
            }
        }
    }
}
