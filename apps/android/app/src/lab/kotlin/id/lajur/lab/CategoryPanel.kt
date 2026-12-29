package id.lajur.lab

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import java.util.UUID

private val categoryIcons = linkedMapOf(
    "food" to ("Makanan" to "Food"), "vehicle-car" to ("Mobil" to "Car"),
    "shopping-bag" to ("Belanja" to "Shopping"), "briefcase" to ("Kerja" to "Work"),
    "people" to ("Orang" to "People"), "home" to ("Rumah" to "Home"),
    "heart-pulse" to ("Kesehatan" to "Health"), "movies-and-tv" to ("Hiburan" to "Entertainment"),
    "money" to ("Uang" to "Money"), "wallet" to ("Dompet" to "Wallet")
)
private fun Style.iconName(code: String) = categoryIcons[code.substringBefore("-20")]?.let { invoke(it.first, it.second) }
    ?: invoke("Lainnya", "Other")

private fun Style.categoryIssue(issue:CategoryIssue)=when(issue) {
    CategoryIssue.Invalid -> invoke("Periksa nama, warna, ikon dan tag.","Check name, color, icon and tags.")
    CategoryIssue.Missing -> invoke("Kategori tidak ditemukan.","Category no longer exists.")
    CategoryIssue.Protected -> invoke("Kategori sistem tidak dapat diubah atau dihapus.","System categories cannot be edited or deleted.")
    CategoryIssue.Hierarchy -> invoke("Kategori tidak dapat disusun melingkar atau melebihi tiga tingkat. Hapus subkategori terlebih dahulu.","Avoid cycles and more than three levels. Remove children first.")
    CategoryIssue.Replacement -> invoke("Pilih kategori pengganti untuk menjaga data terkait.","Choose a replacement to preserve linked data.")
    CategoryIssue.LoanLink -> invoke("Lepas pembayaran pinjaman terkait sebelum menghapus kategori ini.","Unlink the related loan payment before deleting this category.")
    CategoryIssue.Planning -> invoke("Anggaran terkait tidak dapat dipindahkan dengan aman.","Linked budget cannot be moved safely.")
}

@Composable
private fun CategoryChoice(c:Category,title:String,selected:Boolean?,tag:String,enabled:Boolean=true,open:()->Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min=52.dp).testTag(tag)
        .then(if(selected==null)Modifier else Modifier.choiceFill(style.blue.copy(if(selected).20f else 0f),RoundedCornerShape(LajurSpacing.fieldRadius)))
        .then(if(selected==null) Modifier.motionClick(enabled=enabled,onClick=open) else Modifier.motionSelect(selected,enabled,onClick=open))
        .padding(horizontal=12.dp,vertical=5.dp),
        verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
        Entity(c)
        Label(title,14,selected==true,modifier=Modifier.weight(1f))
        if(selected==null) ChoiceChevron() else SelectionGlyph(selected)
    }
}

@Composable
internal fun CategoryPanel(session:Session,ledger:Ledger,model:LabModel) {
    if (session.panel == Panel.Categories) {
        val remote by model.directorySession.collectAsState()
        remote?.let {
            DirectoryServerPanel(it, ServerDirectory.Category)
            return
        }
    }
    val s=style
    val category=ledger.categories.firstOrNull{it.id==session.selectedEntityId}
    val busy=session.saving
    val ordered=remember(ledger.categories,ledger.catalog.categoryOrder){ledger.orderedCategories()}
    fun edit(target:Panel) = model.update{copy(panel=target,categoryIssue=null)}
    fun create(parent:String?)=model.update{copy(panel=Panel.CategoryCreate,categoryParentId=parent,
        categoryOrigin=panel,categoryIssue=null)}
    @Composable fun Error() { session.categoryIssue?.let{Label(s.categoryIssue(it),13,color=s.red)} }
    when(session.panel) {
        Panel.Categories -> {
            var query by rememberReading("CategoryPanel.query"){mutableStateOf("")}
            RevealItem(0){Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                Column(Modifier.weight(1f)){Label(s("Kelola pengelompokan transaksi","Organize transactions"),13,color=s.muted)}
                Action(s("Tambah","Add"),Modifier.testTag("category-add"),true){create(null)}
            }}
            RevealItem(1){SearchEntry(query,s("Cari kategori","Search categories"),"category-search"){query=it.take(100)}}
            val sourceBook=ledger
            if(query.isNotBlank())Label(s("Hapus pencarian untuk mengurutkan kategori.","Clear the search to reorder categories."),12,color=s.muted)
            if(query.isBlank())InsightFold("category-move",s("Urutkan dalam grup","Reorder within parent")){
                var moving by rememberReading("CategoryPanel.moving"){mutableStateOf<String?>(null)}
                for(c in ordered){
                    CatalogRow(ledger.categoryPath(c.id),mode=RowMode.Radio(moving==c.id),modifier=Modifier.testTag("move-select-"+c.id),open={moving=c.id})
                    if(moving==c.id){
                        val peers=ordered.filter{it.parentId==c.parentId}
                        for(delta in listOf(-1,1))Action(if(delta<0)s("Naik","Move up")else s("Turun","Move down"),
                            Modifier.fillMaxWidth().testTag("move-category-"+delta),enabled=peers.indexOf(c)+delta in peers.indices){
                            model.update{reorderCategory(sourceBook,c.id,delta)}
                        }
                    }
                }
            }
            val matches=remember(query,ordered){ordered.filter{ledger.categoryPath(it.id).contains(query.trim(),true)}}
            if(matches.isEmpty()) RevealItem(2){Label(s("Tidak ada kategori","No categories"),color=s.muted)}
            CatalogGroup {
                matches.forEachIndexed{i,c->
                    if(i>0) SheetRule()
                    RevealItem(i+2) {
                        Box(Modifier.padding(start=(ledger.categoryAncestors(c.id).size*15).dp)) {
                            CategoryChoice(c,if(query.isBlank())c.name else ledger.categoryPath(c.id),null,"category-row-"+c.id) {
                                model.update{copy(panel=Panel.CategoryDetail,selectedEntityId=c.id,categoryIssue=null)}
                            }
                        }
                    }
                }
            }
        }
        Panel.CategoryDetail -> {
            if(category==null)return
            val children=ordered.filter{it.parentId==category.id}
            val count=remember(ledger,category.id){ledger.categoryReferenceCount(category.id)}
            RevealItem(0){Card{
                Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)) {
                    Entity(category)
                    Column(Modifier.weight(1f)){Label(category.name,22,true);Label(ledger.categoryPath(category.id),12,color=s.muted)}
                }
                Label(count.toString()+" "+s("transaksi terkait","linked transactions"),13,color=s.muted)
                if(category.protected) Label(s("Kategori sistem","System category"),13,color=s.muted)
                else Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Action(s("Ubah","Edit"),Modifier.weight(1f).testTag("category-edit"),true){edit(Panel.CategoryEdit)}
                    Action(s("Subkategori","Subcategory"),Modifier.weight(1f).testTag("category-child"),
                        enabled=ledger.categoryAncestors(category.id).size+1<CATEGORY_MAX_DEPTH){create(category.id)}
                }
            }}
            RevealItem(1){CatalogGroup {
                if (!category.protected) {
                    CatalogRow(s("Catat transaksi","Record transaction"), glyph = LajurGlyph.Plus,
                        modifier = Modifier.testTag("category-record"), open = { model.update { contextEntry(ledger, Panel.CategoryDetail) } })
                    SheetRule()
                }
                CatalogRow(s("Lihat transaksi","View transactions"),glyph=LajurGlyph.List,open={model.update{
                    openJournal(JournalFilter(categoryId=category.id))
                }})
                if(category.defaultTagIds.isNotEmpty()) {SheetRule();CatalogRow(s("Tag bawaan","Default tags"),
                    ledger.catalog.tags(category.defaultTagIds).joinToString(", "){it.name})}
            }}
            if(children.isNotEmpty()) RevealItem(2){Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                Label(s("Subkategori","Subcategories")+" · "+children.size,13,true,s.muted)
                CatalogGroup {
                    children.forEachIndexed{i,c->if(i>0)SheetRule();CategoryChoice(c,c.name,null,"category-row-"+c.id){
                        model.update{copy(selectedEntityId=c.id,categoryIssue=null)}
                    }}
                }}
            }
            if(!category.protected) RevealItem(3){
                IntentAction(s("Hapus kategori","Delete category"),Modifier.fillMaxWidth().testTag("category-delete"),
                    ActionIntent.Destructive,children.isEmpty()){edit(Panel.CategoryDelete)}
                if(children.isNotEmpty()) Label(s("Hapus atau pindahkan subkategori terlebih dahulu.","Remove or move subcategories first."),12,color=s.muted)
            }
        }
        Panel.CategoryCreate,Panel.CategoryEdit -> {
            val creating=session.panel==Panel.CategoryCreate
            if(!creating&&category==null)return
            val id=remember{if(creating)UUID.randomUUID().toString()else requireNotNull(category).id}
            var name by rememberReading("CategoryPanel.form0.name"){mutableStateOf(if(creating)"" else category?.name.orEmpty())}
            var parent by rememberReading("CategoryPanel.form0.parent"){mutableStateOf(if(creating)session.categoryParentId else category?.parentId)}
            var icon by rememberReading("CategoryPanel.form0.icon"){mutableStateOf(if(creating)"wallet-20-filled" else category?.icon ?: "wallet-20-filled")}
            var color by rememberReading("CategoryPanel.form0.color"){mutableStateOf(if(creating)ledger.categories.firstOrNull{it.id==parent}?.color ?: "#4384ce" else category?.color ?: "#4384ce")}
            var tags by rememberReading("CategoryPanel.form0.tags"){mutableStateOf(if(creating)emptySet() else category?.defaultTagIds.orEmpty())}
            var ai by rememberReading("CategoryPanel.form0.ai"){mutableStateOf(!creating && category?.applyDefaultTagsOnAiCategorization==true)}
            TrackPageChoices(name,parent,icon,color,tags,ai)
            var picker by rememberFormPicker()
            val validParents=remember(ledger.categories,id){ordered.filter{ledger.validCategoryParent(id,it.id)}}
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(LajurSpacing.control)){
                        Entity(Category(id,name,color,icon))
                        Column(Modifier.weight(1f)){Label(s("Nama kategori","Category name"),12,true,s.muted)
                            Field(name,s("Nama","Name"),"category-name"){name=it.take(200)}}
                    }
                    Palette(color,!busy){color=it}
                }}
                RevealItem(1){CatalogGroup {
                    CatalogRow(s("Kategori induk","Parent category"),parent?.let{ledger.categoryPath(it)} ?: s("Tidak ada","None"),
                        modifier=Modifier.testTag("category-parent"),mode=RowMode.Disclosure(picker=="parent"),open={picker=if(picker=="parent")null else "parent"})
                    MotionVisibility(picker=="parent",follow=true) {
                        CatalogGroup(picker=true, radioGroup=true){
                            CatalogRow(s("Tidak ada","None"),modifier=Modifier.testTag("category-parent-root"),mode=RowMode.Radio(parent==null),open={parent=null;picker=null})
                            validParents.forEach{candidate->SheetRule()
                                CategoryChoice(candidate,ledger.categoryPath(candidate.id),candidate.id==parent,"category-parent-"+candidate.id,!busy){
                                    parent=candidate.id;picker=null
                                }
                            }
                        }
                    }
                    SheetRule()
                    CatalogRow(s("Ikon","Icon"), s.iconName(icon), modifier=Modifier.testTag("category-icons"),
                        mode=RowMode.Disclosure(picker=="icons"),open={picker=if(picker=="icons")null else "icons"})
                    MotionVisibility(picker=="icons",follow=true) {
                        BoxWithConstraints(Modifier.pickerSurface()) {
                            val count = (maxWidth.value / 52).toInt().coerceIn(1,5)
                            Column {
                                categoryIcons.keys.chunked(count).forEach { icons ->
                                    Row(Modifier.fillMaxWidth()) {
                                        icons.forEach { value ->
                                            val code = "$value-20-filled"
                                            val title = s.iconName(code)
                                            val selection = if (icon == code) Modifier.background(s.blue.copy(.22f), RoundedCornerShape(14.dp))
                                                else Modifier
                                            Box(Modifier.weight(1f).height(52.dp).testTag("category-icon-"+value)
                                                .semantics { contentDescription = title }
                                                .motionSelect(icon==code,!busy){icon=code;picker=null},
                                                contentAlignment=Alignment.Center) {
                                                Box(Modifier.size(46.dp).then(selection), contentAlignment=Alignment.Center) {
                                                    Entity(Category(id,name,color,code))
                                                }
                                            }
                                        }
                                        repeat(count - icons.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                        }
                    }
                    SheetRule()
                    CatalogRow(s("Tag bawaan","Default tags"),if(tags.isEmpty())s("Tidak ada","None")else ledger.catalog.tags(tags).joinToString(", "){it.name},
                        modifier=Modifier.testTag("category-tags"),mode=RowMode.Disclosure(picker=="tags"),open={picker=if(picker=="tags")null else "tags"})
                    MotionVisibility(picker=="tags",follow=true) {
                        CatalogGroup(picker=true){
                            if(ledger.catalog.tags.isNotEmpty()) Label(s("Pilih hingga 20 tag · ","Choose up to 20 tags · ")+tags.size+"/20",13,color=s.muted,modifier=Modifier.padding(LajurSpacing.control))
                            if(ledger.catalog.tags.isEmpty())Label(s("Belum ada tag","No tags yet"),13,color=s.muted,modifier=Modifier.padding(LajurSpacing.item))
                            ledger.catalog.tags.forEachIndexed{i,tag->
                                if(i>0)SheetRule()
                                val checked=tag.id in tags
                                Row(Modifier.fillMaxWidth().heightIn(min=52.dp).testTag("category-tag-"+tag.id)
                                    .choiceFill(s.blue.copy(if(checked).20f else 0f),RoundedCornerShape(LajurSpacing.fieldRadius))
                                    .motionCheckbox(tag.id in tags,!busy && (checked || tags.size<20)){
                                        tags=if(checked)tags-tag.id else tags+tag.id
                                    }
                                    .padding(horizontal=10.dp,vertical=10.dp),
                                    horizontalArrangement=Arrangement.spacedBy(LajurSpacing.item),verticalAlignment=Alignment.CenterVertically){
                                    SelectionGlyph(checked,multiple=true)
                                    Label(tag.name,14,checked,modifier=Modifier.weight(1f))
                                }
                            }
                        }
                    }
                }}
                if (!session.freeBeta) RevealItem(2){Card{
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)){Label(s("Tag bawaan untuk AI","Default tags for AI"),14,true)
                            Label(s("Aturan disimpan; AI tidak dijalankan pada sesi offline.","Preference saved; AI is not run offline."),12,color=s.muted)}
                        SmallToggle(ai,!busy,"category-ai",s("Tag bawaan untuk AI","Default tags for AI")){ai=!ai}
                    }
                }}
                Error()
            },footer={
                Action(if(busy)s("Menyimpan…","Saving…")else s("Simpan","Save"),Modifier.fillMaxWidth().testTag("category-save"),
                    true,!busy && name.isNotBlank() && ledger.validCategoryParent(id,parent)){
                    model.applyCategory(CategoryChange.Save(id,name,color,icon,parent,tags,ai,creating))
                }
            })
        }
        Panel.CategoryDelete -> {
            if(category==null)return
            val requires=ledger.categoryRequiresReplacement(category.id)
            val available=ordered.filter{it.id!=category.id&&!it.protected}
            var replacement by remember{mutableStateOf<String?>(null)}
            var replacementExpanded by remember{mutableStateOf(requires)}
            var query by remember{mutableStateOf("")}
            androidx.activity.compose.BackHandler(!requires && replacementExpanded){replacementExpanded=false}
            FormWithPinnedAction(body={
                RevealItem(0){Card{
                    PanelHeading(LajurGlyph.Tag,ledger.categoryPath(category.id),ledger.categoryReferenceCount(category.id).toString()+s(" transaksi terkait"," linked transactions"))
                    Label(s("Kategori akan dihapus. Transaksi dan nominalnya tetap utuh.","The category will be deleted. Transactions and amounts stay intact."),14)
                    if(requires)Label(s("Pilih kategori pengganti untuk transaksi atau anggaran/pelacak terkait.","Choose a replacement for linked transactions or planning."),13,color=s.muted)
                }}
                if(!requires)RevealItem(1){CatalogGroup{
                    CatalogRow(s("Kategori pengganti (opsional)","Replacement category (optional)"),replacement?.let{ledger.categoryPath(it)}
                        ?: s("Tidak ada","None"),modifier=Modifier.testTag("category-replacement-options"),mode=RowMode.Disclosure(replacementExpanded),open={replacementExpanded=!replacementExpanded})
                }}
                MotionVisibility(replacementExpanded){
                    Column(verticalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                        SearchEntry(query,s("Cari pengganti","Find replacement"),"category-replacement-search"){query=it.take(100)}
                        CatalogGroup(picker=true) {
                            if(!requires)CatalogRow(s("Tanpa pengganti","No replacement"),modifier=Modifier.testTag("category-no-replacement"),open={replacement=null;replacementExpanded=false})
                            val matches=available.filter{ledger.categoryPath(it.id).contains(query.trim(),true)}
                            if(matches.isEmpty())Label(s("Tidak ada kategori yang cocok","No matching category"),13,color=s.muted,modifier=Modifier.padding(LajurSpacing.item))
                            matches.forEach{c->
                                SheetRule()
                                CategoryChoice(c,ledger.categoryPath(c.id),c.id==replacement,"category-replacement-"+c.id,!busy){replacement=c.id;if(!requires)replacementExpanded=false}
                            }
                        }
                    }
                }
                Error()
            },footer={
                replacement?.let{Label(s("Pindah ke ","Move to ")+ledger.categoryPath(it),13,true,modifier=Modifier.padding(bottom=6.dp))}
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(LajurSpacing.related)){
                    Action(s("Batal","Cancel"),Modifier.weight(1f),enabled=!busy){model.update{back()}}
                    IntentAction(s("Hapus kategori","Delete category"),Modifier.weight(1f).testTag("category-confirm"),
                        ActionIntent.Destructive,!busy&&(!requires||replacement!=null)){model.applyCategory(CategoryChange.Delete(category.id,replacement))}
                }
            })
        }
        else -> Unit
    }
}
