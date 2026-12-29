package id.lajur.lab

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.dp
import id.lajur.mobile.*

// Synthetic route policies only. These are neither account roles nor
// credentials. No profile is written to a book, saved state or IdentityFlow.
internal enum class RouteProfile(val access:IdentityAccess,val id:String,val en:String) {
    Guest(IdentityAccess.Guest,"Tamu","Guest"),
    Pending(IdentityAccess.VerificationPending,"Belum verifikasi","Awaiting verification"),
    Currency(IdentityAccess.NeedsCurrency,"Belum memilih mata uang","Currency required"),
    Member(IdentityAccess.Ready,"Anggota","Member"),
    Billing(IdentityAccess.Ready,"Pengelola langganan","Billing manager"),
    Admin(IdentityAccess.Ready,"Admin tanpa akses tagihan","Admin without billing");

    fun destination(request:CompatibilityRoute):CompatibilityRoute {
        val next=request.forIdentity(access,canSeeBilling=this==Billing)
        return if(next==CompatibilityRoute.Admin && this!=Admin)CompatibilityRoute.Screen(InternalPage.Directory)
        else next
    }
}

// Freeze a synthetic decision until it is explicitly delivered. Changing
// profile retires the old ticket even after a round trip to the same role.
// Keep this object in the composition only. Never retain a raw input string.
internal class RouteReview(private val origin:Session,private val request:CompatibilityRoute,
                           val profile:RouteProfile=RouteProfile.Guest,
                           val held:Boolean=false,val changed:Boolean=false) {
    fun select(next:RouteProfile)=if(next==profile)this else RouteReview(origin,request,next,changed=held||changed)
    fun hold()=if(held)this else RouteReview(origin,request,profile,held=true)
    fun deliver(current:Session,reply:RouteReview):Session {
        if(reply!==this || !held || current!==origin || current.panel!=Panel.RouteCheck ||
            !current.sectionReady())return current
        return current.openResolved(request,origin.ledger,profile)
    }
}

@Composable internal fun AccessReviewPanel(review:RouteReview,model:LabModel,
    update:(RouteReview)->Unit,cancel:()->Unit,latest:()->RouteReview?){
    val s=style
    BackHandler(onBack=cancel)
    Card{
        Label(s("Periksa akses","Review access"),18,true,modifier=Modifier.semantics{heading()})
        Label(s("Pilih kondisi contoh. Tahan hasil, lalu ubah kondisi untuk membatalkan hasil lama. Semuanya berlangsung di perangkat.",
            "Choose a sample state. Hold the result and change state to discard the old result. This exercise runs locally."),13,color=s.muted)
        Column(Modifier.fillMaxWidth().selectableGroup()){
            for(profile in RouteProfile.entries){
                val selected=profile==review.profile
                Row(Modifier.fillMaxWidth().heightIn(min=LajurSpacing.touchTarget).testTag("access-"+profile.name)
                    .choiceFill(s.blue.copy(if(selected).14f else 0f))
                    .motionSelect(selected,role=Role.RadioButton){update(review.select(profile))}
                    .padding(vertical=LajurSpacing.related),verticalAlignment=Alignment.CenterVertically){
                    Label(s(profile.id,profile.en),14,selected,if(selected)s.blue else s.text,Modifier.weight(1f))
                    SelectionGlyph(selected,Modifier.size(28.dp))
                }
            }
        }
        if(review.changed || review.held)Label(if(review.changed)
            s("Akses berubah. Hasil lama dibatalkan.","Access changed. The previous result was discarded.")
            else s("Hasil ditahan. Tujuan belum dibuka.","Result held. No destination has opened."),
            14,true,s.blue,Modifier.testTag("access-status").semantics{liveRegion=LiveRegionMode.Polite})
        if(!review.held)Action(s("Tahan hasil","Hold result"),Modifier.fillMaxWidth().testTag("access-hold"),true){
            update(review.hold())
        } else Action(s("Terapkan hasil","Apply result"),Modifier.fillMaxWidth().testTag("access-apply"),true){
            if(latest()===review){
                model.update { latest()?.deliver(this,review) ?: this }
                cancel()
            }
        }
        Action(s("Batal","Cancel"),Modifier.fillMaxWidth().testTag("access-cancel")){cancel()}
    }
}
