package id.lajur.lab

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp

internal enum class BatchKind { Category, AddTag, RemoveTag, ReplaceTag, Payee, CreateGroup, JoinGroup, Trash }
internal data class JournalChange(val ids: Set<String>, val kind: BatchKind, val target: String? = null, val includePayeeTags:Boolean=false)

// Only standalone posted rows. Check the entire selection again at commit, even
// when it was constructed from the eligible list in the UI.
internal fun Ledger.applyJournalChange(change: JournalChange): Ledger {
    require(!change.includePayeeTags || change.kind==BatchKind.Payee)
    val ids = change.ids
    require(ids.size in 1..100)
    val rows = entries.filter { it.id in ids }
    require(rows.size == ids.size && rows.map { it.id }.toSet() == ids && rows.all { optimizationEligible(it) })
    if (change.kind == BatchKind.Trash) {
        require(change.target == null)
        return copy(entries = entries.filterNot { it.id in ids },
            deleted = deleted + rows.map { DeletedBatch(listOf(it), false) }).reconcileTrackers()
    }
    val target = requireNotNull(change.target)
    if(change.kind==BatchKind.CreateGroup)
        return changeGroup(GroupChange.Create(java.util.UUID.randomUUID().toString(),target,"",null,ids))
    if(change.kind==BatchKind.JoinGroup)return changeGroup(GroupChange.Add(target,ids))
    val payee=if(change.kind==BatchKind.Payee) catalog.payees.single{it.id==target} else null
    val defaults=if(change.includePayeeTags)requireNotNull(payee).defaultTags else emptySet()
    require(defaults.all { id -> catalog.tags.any{it.id==id} })
    val category = if (change.kind == BatchKind.Category) categories.single { !it.protected && it.id == target }
        else null
    if (category == null && payee==null) require(catalog.tags.any { it.id == target })
    val changed = entries.map { row ->
        if (row.id !in ids) row else when (change.kind) {
            BatchKind.Category -> if (row.category == category) row else row.copy(
                category = requireNotNull(category), automationCategoryProtected = true,
                tagIds = row.tagIds + requireNotNull(category).defaultTagIds)
            BatchKind.AddTag -> row.copy(tagIds = row.tagIds + target)
            BatchKind.RemoveTag -> row.copy(tagIds = row.tagIds - target)
            BatchKind.Payee -> row.copy(payeeId=target,tagIds=row.tagIds+defaults)
            BatchKind.ReplaceTag -> row.copy(tagIds=setOf(target))
            BatchKind.CreateGroup, BatchKind.JoinGroup, BatchKind.Trash -> error("Unexpected trash edit")
        }
    }
    require(changed != entries)
    return copy(entries = changed).reconcileTrackers().also { check(it.balances == balances) }
}

private fun Style.batchLabel(kind: BatchKind) = when(kind) {
    BatchKind.Category -> invoke("Ganti kategori","Change category")
    BatchKind.AddTag -> invoke("Tambah tag","Add tag")
    BatchKind.RemoveTag -> invoke("Lepas tag","Remove tag")
    BatchKind.Payee -> invoke("Ganti penerima","Change payee")
    BatchKind.CreateGroup -> invoke("Buat grup transaksi","Create transaction group")
    BatchKind.JoinGroup -> invoke("Tambahkan ke grup","Add to group")
    BatchKind.ReplaceTag -> invoke("Ganti semua tag","Replace all tags")
    BatchKind.Trash -> invoke("Pindah ke sampah","Move to trash")
}

@Composable
private fun BatchPages(page: Int, size: Int, update: (Int) -> Unit) {
    val s = style
    if (size > 8) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Action(s("Sebelumnya","Previous"), Modifier.weight(1f), enabled = page > 0) { update(page-1) }
        Action(s("Berikutnya","Next"), Modifier.weight(1f), enabled = (page+1)*8 < size) { update(page+1) }
    }
}

@Composable
internal fun BatchPanel(session: Session, ledger: Ledger, model: LabModel) {
    val s = style
    val month = ledger.months[session.offset].month
    val matching = remember(ledger,session.filter,session.filters,month) {
        ledger.journalResult(session.journalQuery(ledger)).groups.values.flatten()
    }
    val eligible = remember(matching,ledger) { matching.filter { ledger.optimizationEligible(it) } }
    var ids by remember(eligible) { mutableStateOf(emptySet<String>()) }
    var page by remember(eligible) { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf<BatchKind?>(null) }
    var target by remember(kind) { mutableStateOf<String?>(null) }
    var search by remember(kind) { mutableStateOf("") }
    var groupName by remember(kind){mutableStateOf("")}
    var includeTags by remember(kind,target){mutableStateOf(false)}
    var optionPage by remember(kind,search) { mutableIntStateOf(0) }
    val selected = remember(ids,eligible) { eligible.filter { it.id in ids } }
    val action = kind
    val locked = matching.size - eligible.size
    Card {
        Row(verticalAlignment=androidx.compose.ui.Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) {
            Badge(LajurGlyph.Layers)
            Column(Modifier.weight(1f)) {
                Label(ids.size.toString()+s(" dipilih"," selected")+" · "+eligible.size+s(" tersedia"," available"),
                    15,true,modifier=Modifier.testTag("batch-count"))
                Label(s("Maksimal 100 transaksi","100 entries maximum"),12,color=s.muted)
            }
        }
        Spacer(Modifier.height(5.dp))
        RatioRail(listOf(ids.size.toDouble() to s.blue,(100-ids.size).toDouble() to s.muted.copy(.12f)))
    }
    if (!editing) {
        Label(s("$locked transaksi terkunci atau tertaut disembunyikan.",
            "Up to 100. $locked protected or linked transactions are hidden."),12,color=s.muted)
        val visible = eligible.drop(page*8).take(8)
        if (visible.isEmpty()) return
        Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            val all = visible.all { it.id in ids }
            val combined = ids + visible.map { it.id }
            Action(if(all) s("Lepas halaman","Clear page") else s("Pilih halaman","Select page"),
                Modifier.weight(1f).testTag("batch-page"),enabled=combined.size<=100) {
                ids = if (all) ids - visible.map { it.id }.toSet() else combined
            }
            Action(s("Lanjut","Continue"),Modifier.weight(1f).testTag("batch-next"),true,ids.isNotEmpty()) { editing=true }
        }
        CatalogGroup {
            visible.forEachIndexed { index, row ->
                if (index>0) SheetRule()
                val checked = row.id in ids
                CatalogRow(row.note.ifBlank { row.category.name }, s.day(row.date)+" · "+row.account.name,
                    amount=row.signed, account=row.account, selected=checked,multiple=true,modifier=Modifier.testTag("batch-row-$index"),
                    open=if (checked || ids.size<100) ({ ids=if(checked) ids-row.id else ids+row.id }) else null)
            }
        }
        BatchPages(page,eligible.size) { page=it }
        return
    }
    if (action == null) {
        CatalogGroup {
            BatchKind.entries.forEachIndexed { index, item ->
                if(index>0) SheetRule()
                val reason=when{
                    item==BatchKind.CreateGroup && ids.size !in 2..50 -> s("Pilih 2–50 transaksi","Select 2–50 entries")
                    item==BatchKind.JoinGroup && ledger.catalog.groups.none{it.transactionIds.size+ids.size<=50} ->
                        s("Tidak ada grup yang muat","No group with enough room")
                    else -> null
                }
                CatalogRow(s.batchLabel(item),reason,modifier=Modifier.testTag("batch-"+item.name),
                    open=if(reason==null) ({kind=item}) else null)
            }
        }
        Action(s("Ubah pilihan","Edit selection"),Modifier.fillMaxWidth()) { editing=false }
        return
    }
    val options = remember(action,ledger,selected) {
        when(action) {
            BatchKind.Category -> ledger.categories.filter { cat -> !cat.protected && selected.any { it.category != cat } }
                .map { it.id to it.name }
            BatchKind.AddTag, BatchKind.RemoveTag -> ledger.catalog.tags.filter { tag ->
                selected.any { (tag.id in it.tagIds) == (action == BatchKind.RemoveTag) }
            }.map { it.id to it.name }
            BatchKind.ReplaceTag -> ledger.catalog.tags.filter{t->selected.any{it.tagIds!=setOf(t.id)}}.map{it.id to it.name}
            BatchKind.Payee -> ledger.catalog.payees.filter{p->selected.any{it.payeeId!=p.id || !it.tagIds.containsAll(p.defaultTags)}}.map{it.id to it.name}
            BatchKind.JoinGroup -> ledger.sortedTransactionGroups(2).filter{it.transactionIds.size+selected.size<=50}
                .map{it.id to it.name+" · "+it.transactionIds.size+" → "+(it.transactionIds.size+selected.size)+"/50"}
            BatchKind.CreateGroup, BatchKind.Trash -> emptyList()
        }
    }
    val choice = if(action==BatchKind.CreateGroup) target?.let{it to it} else options.find { it.first==target }
    val trash = action == BatchKind.Trash
    Label(s.batchLabel(action),14,true,if(trash) s.red else s.text)
    if (action==BatchKind.CreateGroup && choice==null) {
        val focus=androidx.compose.ui.platform.LocalFocusManager.current
        Field(groupName,s("Nama grup","Group name"),"batch-group-name"){groupName=it.take(100)}
        Action(s("Periksa grup","Review group"),Modifier.fillMaxWidth().testTag("batch-group-review"),enabled=groupName.isNotBlank()){
            focus.clearFocus()
            target=groupName.trim()
        }
        Action(s("Kembali","Back"),Modifier.fillMaxWidth()){kind=null}
        return
    }
    if (!trash && choice == null) {
        if (options.isEmpty()) Label(s("Tidak ada perubahan yang tersedia.","No changes available."),13,color=s.muted)
        if (options.size>8) Field(search,s("Cari","Search"),"batch-search") { search=it.take(100) }
        val found = options.filter { it.second.contains(search.trim(),true) }
        CatalogGroup {
            found.drop(optionPage*8).take(8).forEachIndexed { index, option ->
                if(index>0) SheetRule()
                CatalogRow(option.second,modifier=Modifier.testTag("batch-target-$index"),open={target=option.first})
            }
        }
        BatchPages(optionPage,found.size) { optionPage=it }
        Action(s("Kembali","Back"),Modifier.fillMaxWidth()) { kind=null }
        return
    }
    val defaults=if(action==BatchKind.Payee)ledger.catalog.payee(target)?.defaultTags.orEmpty() else emptySet()
    val changed = selected.filter { row -> when(action) {
        BatchKind.Category -> row.category.id!=target
        BatchKind.AddTag -> target !in row.tagIds
        BatchKind.RemoveTag -> target in row.tagIds
        BatchKind.Payee -> row.payeeId!=target || includeTags && !row.tagIds.containsAll(defaults)
        BatchKind.ReplaceTag -> row.tagIds!=setOf(target)
        BatchKind.CreateGroup, BatchKind.JoinGroup, BatchKind.Trash -> true
    } }
    choice?.let { Label(it.second,18,true) }
    if(defaults.isNotEmpty()) CatalogGroup {
        CatalogRow(s("Tambahkan tag penerima","Add payee tags"),ledger.catalog.tags.filter{it.id in defaults}.joinToString{it.name},
            selected=includeTags,multiple=true,modifier=Modifier.testTag("batch-payee-tags"),open={includeTags=!includeTags})
    }
    if(action==BatchKind.ReplaceTag)Label(s("Semua tag lama akan diganti dengan satu tag ini.","This tag replaces all existing tags."),14,true,s.red)
    if(action==BatchKind.CreateGroup || action==BatchKind.JoinGroup)
        Label(s("Hanya keanggotaan grup yang berubah. Saldo tetap.","Only group membership changes. Balances stay the same."),13,color=s.muted)
    if (action==BatchKind.Category) Label(s("Tag lama tetap ada. Tag bawaan kategori baru ikut ditambahkan.",
        "Keep existing tags and add the new category defaults."),12,color=s.muted)
    if (trash) Label(s("Saldo akan berubah. Transaksi bisa dipulihkan dari sampah.",
        "Balances will change. Transactions can be restored from trash."),13,color=s.muted)
    if (session.saveFailed) Label(s("Perubahan gagal. Tidak ada transaksi yang diubah.",
        "Could not apply. No transactions changed."),13,color=s.red)
    Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(8.dp)) {
        Action(s("Kembali","Back"),Modifier.weight(1f),enabled=!session.saving) {
            if (trash) kind=null else target=null
        }
        IntentAction((if(trash) s("Pindahkan ","Move ") else s("Terapkan ","Apply "))+changed.size,
            Modifier.weight(1f).testTag("batch-confirm"),if(trash || action==BatchKind.ReplaceTag) ActionIntent.Destructive else ActionIntent.Primary,
            !session.saving && changed.isNotEmpty()) { model.commitJournalBatch(ledger,JournalChange(ids,action,target,includeTags)) }
    }
    val reviewPage = remember(action,target,includeTags) { mutableIntStateOf(0) }
    CatalogGroup {
        changed.drop(reviewPage.intValue*8).take(8).forEachIndexed { index,row ->
            if(index>0) SheetRule()
            val detail=when(action){
                BatchKind.Payee -> (ledger.catalog.payee(row.payeeId)?.name ?: "—")+" → "+choice?.second
                BatchKind.ReplaceTag -> ledger.catalog.tags.filter{it.id in row.tagIds}.joinToString{it.name}.ifBlank{"—"}+" → "+choice?.second
                else -> row.category.name+" · "+row.account.name
            }
            CatalogRow(row.note.ifBlank { row.category.name },detail,amount=row.signed)
        }
    }
    BatchPages(reviewPage.intValue,changed.size) { reviewPage.intValue=it }
}
