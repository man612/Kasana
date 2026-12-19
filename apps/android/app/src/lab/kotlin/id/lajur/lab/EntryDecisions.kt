package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.math.BigInteger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal fun Ledger.selectionTotals(rows:List<Entry>)=rows.filter{it.isCashFlow && !it.isPlanned}.map(refundIndex::net)
    .groupBy{it.account}.mapValues{(_,items)->
        items.sumOf{it.signed.coerceAtLeast(0).toBigInteger()} to items.sumOf{it.signed.coerceAtMost(0).toBigInteger()}.negate()
    }

internal fun Ledger.restoreImpact(batch:DeletedBatch):Map<Account,Pair<Long,Long>>?{
    if(deleted.none{it===batch})return null
    val restored=runCatching{changeTrash(TrashChange(TrashAction.Restore,batch.key))}.getOrNull()?:return null
    return balances.mapValues{(a,old)->old to restored.balances.getValue(a)}.filterValues{it.first!=it.second}
}

internal fun Ledger.reconciliationImpact(removals:List<Entry>):Map<Account,Pair<BigInteger,BigInteger>> =
    removals.groupBy{it.account}.mapValues{(a,rows)->
        val delta=-rows.sumOf{it.signed.toBigInteger()}
        delta to (balances.getValue(a).toBigInteger()+delta)
    }

@kotlinx.serialization.Serializable
internal enum class GroupSymbol(val glyph:LajurGlyph,val idText:String,val enText:String){
    Layers(LajurGlyph.Layers,"Grup","Group"),Home(LajurGlyph.Home,"Rumah","Home"),
    Trip(LajurGlyph.Plane,"Perjalanan","Travel"),Vehicle(LajurGlyph.Vehicle,"Kendaraan","Vehicle"),
    Work(LajurGlyph.Cards,"Pekerjaan","Work"),Family(LajurGlyph.Group,"Keluarga","Family"),
    Goal(LajurGlyph.Target,"Tujuan","Goal"),Shop(LajurGlyph.Box,"Belanja","Shopping")
}

internal data class RuleReach(val rule:AutoRule,val first:Int,val shadowed:Int)
internal fun Ledger.ruleReach():List<RuleReach>{
    val rules=catalog.automations.filter{it.enabled && !it.paused && validRule(it)}
    val eligible=entries.filter{automationEligible(it)}
    val won=mutableSetOf<String>()
    return rules.map{r->
        var first=0
        var lost=0
        for(row in eligible){
            if(!matchesValidated(row,r) || applyRuleActions(row,r)==row)continue
            if(won.add(row.id))first++ else lost++
        }
        RuleReach(r,first,lost)
    }
}

internal fun Ledger.ruleStarter(row:Entry):AutoRule?=if(row in entries)draftForImport(row)else null

internal fun Ledger.importDrafts()=entries.asSequence().filter{it.importedForAutomation}
    .mapNotNull{draftForImport(it)}.distinctBy{it.conditions}.take(10).toList()

private fun Ledger.draftForImport(row:Entry):AutoRule?{
    if(!automationEligible(row) || row.note.isBlank() || ',' in row.note || row.note.trim().length>64)return null
    val r=AutoRule("preview",name=row.note.trim(),conditions=listOf(
        AutoCondition(op=AutoOp.Equals,text=row.note.trim()),AutoCondition(AutoField.Account,AutoOp.In,ids=setOf(row.account.id))),
        actions=listOf(AutoAction(ids=setOf(row.category.id))))
    return r.takeIf{validRule(it) && matchesRule(row,it)}
}

internal data class RuleDifference(val gained:Int,val lost:Int,val revised:Int)
internal fun Ledger.ruleDifference(candidate:AutoRule):RuleDifference?{
    val before=rule(candidate.id)?:return null
    if(!validRule(candidate))return null
    var gained=0
    var lost=0
    var revised=0
    val live=before.enabled && !before.paused && validRule(before)
    for(row in entries){
        if(!automationEligible(row))continue
        val a=if(live && matchesValidated(row,before))applyRuleActions(row,before) else row
        val b=if(candidate.enabled && matchesValidated(row,candidate))applyRuleActions(row,candidate) else row
        when{
            a==b->Unit
            a==row->gained++
            b==row->lost++
            else->revised++
        }
    }
    return RuleDifference(gained,lost,revised)
}

@Composable internal fun RulePriority(book:Ledger){
    val s=style
    if(book.catalog.automations.size<2)return
    InsightFold("rule-priority",s("Dampak urutan aturan","Rule priority impact")){
        val result by produceState<List<RuleReach>?>(null,book){value=withContext(Dispatchers.Default){book.ruleReach()}}
        Label(s("Simulasi urutan saat ini pada catatan impor. Aturan pertama yang mengubah catatan menang.",
            "Replay on imported entries. The first rule to change each entry wins."),13,color=s.muted)
        val rows=result
        if(rows==null)Label(s("Menghitung…","Calculating…"),13)
        else if(rows.isEmpty())Label(s("Tidak ada aturan aktif.","No enabled rules."),14)
        else for(reach in rows)CatalogRow(reach.rule.name,s("Diterapkan ","Applied ")+reach.first+
            s(" · didahului "," · preempted ")+reach.shadowed)
    }
}

@Composable internal fun RuleTools(book:Ledger,rule:AutoRule,replace:(AutoRule)->Unit){
    val s=style
    if(book.rule(rule.id)!=null){
        InsightFold("rule-impact",s("Bandingkan dengan aturan tersimpan","Compare with saved rule")){
            val diff by key(rule,book){produceState<RuleDifference?>(null){
                value=withContext(Dispatchers.Default){book.ruleDifference(rule)}
            }}
            val data=diff
            if(!book.validRule(rule))Label(s("Lengkapi aturan dahulu.","Complete this rule first."),13)
            else if(data==null)Label(s("Menghitung…","Calculating…"),14)
            else Card{
                Label(s("Uji satu aturan pada impor, tanpa mengubah riwayat.","Single-rule comparison on imports. History is unchanged."),13,color=s.muted)
                Label(s("Baru terdampak ","Newly affected ")+data.gained,15,true)
                Label(s("Tidak lagi terdampak ","No longer affected ")+data.lost,15)
                Label(s("Hasil berubah ","Changed result ")+data.revised,15,modifier=Modifier.testTag("rule-revised"))
            }
        }
    }else if(rule==AutoRule(rule.id)){
        InsightFold("rule-from-entry",s("Mulai dari catatan impor","Start from an import")){
            val samples by key(book){produceState<List<AutoRule>?>(null){
                value=withContext(Dispatchers.Default){book.importDrafts()}
            }}
            val drafts=samples
            if(drafts==null)Label(s("Memeriksa…","Checking…"),13)
            else if(drafts.isEmpty())Label(s("Belum ada catatan impor yang sesuai.","No eligible imported records."),13)
            for((index,r) in drafts.orEmpty().withIndex()){
                val account=r.conditions.last().ids.single()
                CatalogRow(r.name,book.accounts.first{it.id==account}.name,modifier=Modifier.testTag("rule-seed-"+index),
                    open={replace(r.copy(id=rule.id))})
            }
        }
    }
}
