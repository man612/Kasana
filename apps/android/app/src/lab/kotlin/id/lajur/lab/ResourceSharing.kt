package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import id.lajur.mobile.*

internal data class SharedItem(val kind:ShareKind,val id:String,val name:String){
    fun appliesTo(i:ShareInvite)=i.resourceId==id && i.access.kind==kind
}

internal fun Session.currentItem(book:Ledger):SharedItem?{
    if(book!==ledger || !sectionReady())return null
    return when(panel){
        Panel.AccountDetail->book.manualAccounts().singleOrNull{it.id==selectedAccountId}?.let{
            SharedItem(ShareKind.Account,it.id,it.name)
        }
        Panel.TrackerDetail->book.catalog.trackers.singleOrNull{it.id==selectedEntityId && it.status!=TrackerStatus.Archived}?.let{
            SharedItem(ShareKind.Tracker,it.id,it.name)
        }
        else->null
    }
}

// Disposable, synthetic invitations. No external delivery or real permissions.
internal fun Session.previewInvite(book:Ledger,item:SharedItem,address:String,access:ShareAccess,now:Long):ShareInvite?{
    if(currentItem(book)!=item || access.kind!=item.kind || !access.valid)return null
    val email=address.trim().lowercase()
    if(!validIdentityEmail(email) || !email.endsWith("@example.invalid") || email==SHARE_SAMPLE_EMAIL)return null
    val pending=resourceInvites.filter{item.appliesTo(it) && it.statusAt(now)==ShareInvitationStatus.Pending}
    if(pending.size>=10 || pending.any{it.recipientEmail==email})return null
    return ShareInvite("resource-"+resourceInvites.size,SHARE_SAMPLE_EMAIL,email,item.id,item.name,"IDR",access,now+604800000L)
}

internal fun Session.confirmInvite(book:Ledger,item:SharedItem,review:ShareInvite,now:Long):Session{
    if(review.statusAt(now)!=ShareInvitationStatus.Pending || review.ownerEmail!=SHARE_SAMPLE_EMAIL ||
        review.resourceName!=item.name || !item.appliesTo(review))return this
    val next=previewInvite(book,item,review.recipientEmail,review.access,now) ?:return this
    if(next.id!=review.id)return this
    return copy(resourceInvites=resourceInvites+next)
}

internal fun Session.changeInvite(book:Ledger,item:SharedItem,previous:ShareInvite,cancel:Boolean,now:Long):Session{
    if(currentItem(book)!=item || !item.appliesTo(previous) || resourceInvites.none{it===previous})return this
    val active=previous.statusAt(now)==ShareInvitationStatus.Pending
    val next=if(cancel){
        if(!active)return this
        previous.copy(status=ShareInvitationStatus.Revoked)
    }else{
        if(!active && previewInvite(book,item,previous.recipientEmail,previous.access,now)==null)return this
        previous.resend(SHARE_SAMPLE_EMAIL,now) ?:return this
    }
    return copy(resourceInvites=resourceInvites.map{if(it===previous)next else it})
}

@Composable internal fun ResourceSharing(session:Session,book:Ledger,model:LabModel){
    val item=session.currentItem(book) ?:return
    val s=style
    key(item){
        @Composable fun Form(){
            var email by remember{mutableStateOf("")}
            var permission by remember{mutableStateOf(SharePermission.Read)}
            var scope by remember{mutableStateOf(ShareWriteScope.Own)}
            var review by remember{mutableStateOf<ShareInvite?>(null)}
            var cancel by remember{mutableStateOf<ShareInvite?>(null)}
            var stale by remember{mutableStateOf(false)}
            androidx.activity.compose.BackHandler(review!=null || cancel!=null) {
                if(cancel!=null) cancel=null else review=null
            }
            val held=review
            val now=System.currentTimeMillis()
            Label(s("Hanya alamat @example.invalid. Undangan uji selama sesi ini tidak mengirim surel atau membuka data.",
                "Only @example.invalid addresses. Session simulations send no email and give no data access."),13,color=s.muted)
            if(stale)Label(s("Data berubah. Tinjau kembali.","Data changed. Review again."),13,color=s.red)
            if(held==null){
                Card{
                    Field(email,s("Email penerima","Recipient email"),"resource-email",caption=true,keyboardType=androidx.compose.ui.text.input.KeyboardType.Email){email=it.take(128);stale=false}
                    for(p in SharePermission.entries)CatalogRow(s.sharePermission(p),mode=RowMode.Radio(permission==p),
                        modifier=Modifier.testTag("resource-permission-"+p.name),open={permission=p})
                    if(permission!=SharePermission.Read && item.kind==ShareKind.Account){
                        for(option in ShareWriteScope.entries)CatalogRow(
                            if(option==ShareWriteScope.Own)s("Transaksi sendiri","Own transactions")else s("Semua transaksi","All transactions"),
                            mode=RowMode.Radio(scope==option),modifier=Modifier.testTag("resource-scope-"+option.name),open={scope=option})
                    }
                    val access=ShareAccess.normalized(item.kind,permission,scope)!!
                    val proposal=session.previewInvite(book,item,email,access,now)
                    if(email.isNotBlank() && proposal==null)Label(s("Periksa alamat, undangan aktif atau batas 10 penerima.",
                        "Check the address, pending invitations or 10-recipient limit."),13,color=s.red)
                    Action(s("Tinjau undangan","Review invitation"),Modifier.fillMaxWidth().testTag("resource-review"),true,proposal!=null){
                        cancel=null;review=proposal
                    }
                }
            }else{
                Card{
                    Label(item.name,16,true)
                    Label(held.recipientEmail,14,true)
                    ShareAccessLines(held.access)
                    if(item.kind==ShareKind.Account && session.sharingLab.members.any{it.email.equals(held.recipientEmail,true)})
                        Label(s("Alamat ini juga anggota rumah tangga uji. Periksa izin yang sudah ada.",
                            "Also a test household member. Review existing permissions."),13,color=s.muted)
                    Action(s("Buat undangan uji","Create test invitation"),Modifier.fillMaxWidth().testTag("resource-confirm"),true){
                        model.update{
                            val changed=confirmInvite(book,item,held,System.currentTimeMillis())
                            stale=changed===this
                            changed
                        }
                        review=null;email="";permission=SharePermission.Read;scope=ShareWriteScope.Own
                    }
                    Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("resource-back")){review=null}
                }
            }
            for(i in session.resourceInvites.filter(item::appliesTo).asReversed()){
                Card{
                    Label(i.recipientEmail,14,true)
                    Label(s.inviteStatus(i.statusAt(now)),13,color=s.muted)
                    ShareAccessLines(i.access)
                    if(held==null){
                        if(cancel===i){
                            Action(s("Batalkan undangan ini","Confirm cancellation"),Modifier.fillMaxWidth().testTag("resource-stop-"+i.id)){
                                model.update{changeInvite(book,item,i,true,System.currentTimeMillis())}
                                cancel=null
                            }
                            Action(s("Pertahankan","Keep"),Modifier.fillMaxWidth()){cancel=null}
                        }else{
                            if(i.canResend(SHARE_SAMPLE_EMAIL,now))Action(s("Ulangi undangan uji","Resend test invitation"),
                                Modifier.fillMaxWidth().testTag("resource-repeat-"+i.id)){
                                model.update{
                                    val next=changeInvite(book,item,i,false,System.currentTimeMillis())
                                    stale=next===this
                                    next
                                }
                            }
                            if(i.statusAt(now)==ShareInvitationStatus.Pending)Action(s("Batalkan undangan","Cancel invitation"),
                                Modifier.fillMaxWidth().testTag("resource-cancel-"+i.id)){cancel=i}
                        }
                    }
                }
            }
        }
        if(session.panel==Panel.AccountDetail) Form()
        else InsightFold("resource-share",s("Bagikan · simulasi","Share · simulation")) { Form() }
    }
}
