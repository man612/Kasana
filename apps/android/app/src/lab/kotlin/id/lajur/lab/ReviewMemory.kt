package id.lajur.lab

import androidx.compose.runtime.*
import java.lang.ref.WeakReference

// One transfer between consecutive activities belonging to the same ViewModel.
// Never put financial values in the Android state bundle. The owner check also
// rejects a delayed snapshot after a write, book switch, reset or navigation.
internal class ReviewSnapshot(session:Session, val values:Map<String,Any?>) {
    private val owner=WeakReference(session)
    fun forSession(session:Session):Map<String,Any?> =
        if(owner.get()===session && session.sectionReady())values else emptyMap()
}

internal class ReviewMemory {
    private val active=mutableMapOf<String,MutableState<*>>()
    private var owner:WeakReference<Session>?=null
    private val pending=mutableMapOf<String,Any?>()
    fun restore(snapshot:ReviewSnapshot?,session:Session){
        owner=WeakReference(session)
        pending.clear()
        snapshot?.forSession(session)?.let { pending.putAll(it) }
    }
    // Only non-destructive report controls may travel to the journal and back.
    // Keep calculated rows, the ledger and editor state out of this snapshot.
    fun reportChoices()=active.filterKeys { key ->
        key.startsWith("report.") || key.startsWith("RangePanel.") ||
            key.startsWith("FirePanel.") || key.startsWith("WindowSeries.") || key.startsWith("SpendingReport.") ||
            key=="ReportDrilldown.daily" || key=="Explorer.history" || key=="trend.changes" ||
            key=="fold.account-movements" || key=="fold.pivot-months"
    }.mapValues{it.value.value}
    fun snapshot(session:Session)=ReviewSnapshot(session,active.mapValues{it.value.value})
    fun bind(key:String,state:MutableState<*>){
        pending.remove(key)
        active[key]=state
    }
    fun release(key:String,state:MutableState<*>){
        if(active[key]===state)active.remove(key)
    }
    fun checkOwner(session:Session){
        if(owner?.get()!==session)pending.clear()
    }
    @Suppress("UNCHECKED_CAST")
    fun <T> read(key:String,fallback:()->MutableState<T>):MutableState<T> =
        if(key in pending)mutableStateOf(pending[key] as T) else fallback()
}

internal val LocalReviewMemory=staticCompositionLocalOf<ReviewMemory?>{null}

// Only opt in view choices and draft inputs. Confirmation, destructive
// selections, pending work, callback references and computed results stay out.
@Composable internal fun <T> rememberReading(key:String,vararg inputs:Any?,initial:()->MutableState<T>):MutableState<T>{
    val memory=LocalReviewMemory.current
    val state=remember(memory,key,*inputs){memory?.read(key,initial)?:initial()}
    DisposableEffect(memory,key,state){
        memory?.bind(key,state)
        onDispose{memory?.release(key,state)}
    }
    return state
}
