package id.lajur.lab

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.*
import id.lajur.mobile.*

// A result belongs to one book, one destination and one format, even if
// an old picker returns while the same screen is open again.
internal class ImportRequest(val panel:Panel,val book:Ledger,c:Session){
    val key=java.util.UUID.randomUUID().toString()
    // Main-thread only. Keep the launch claim on the retained operation,
    // even if Compose reattaches before the original result is delivered.
    private var launched=false
    fun claimLaunch():Boolean {
        if(launched)return false
        launched=true
        return true
    }
    val format=c.csv.format
    private val register=c.register.format
    private val order=c.registerDateOrder
    private val portfolio=c.portfolioId
    fun matches(s:Session)=s.panel==panel && s.ledger===book && when(panel){
        Panel.CsvImport->s.csv.format==format && s.csv.stage==CsvStage.Upload
        Panel.RegisterImport->s.register.format==register && s.registerDateOrder==order
        Panel.PortfolioImport->s.portfolioId==portfolio && s.portfolioImport.stage==CsvStage.Upload
        Panel.MoneyImport,Panel.StatementImport->true
        else->false
    }
    fun types()=when{
        panel==Panel.MoneyImport || panel==Panel.StatementImport ||
            (panel==Panel.CsvImport && format==ImportFormat.Ofx)->arrayOf("*/*")
        else->arrayOf("text/*","application/csv","application/vnd.ms-excel")
    }
}
internal fun Uri.documentUri()=scheme=="content" && !authority.isNullOrBlank() && !path.isNullOrBlank()

// SIZE is optional and never used to allocate. Count the actual stream too.
internal fun android.content.ContentResolver.documentSize(uri:Uri,signal:android.os.CancellationSignal?=null):Long?{
    val cursor=try{query(uri,arrayOf(OpenableColumns.SIZE),null,null,null,signal)}
        catch(_:UnsupportedOperationException){null}
        catch(_:IllegalArgumentException){null}
    return cursor?.use{
        val col=it.getColumnIndex(OpenableColumns.SIZE)
        if(col<0 || !it.moveToFirst() || it.isNull(col))null else it.getLong(col).takeIf{n->n>=0}
    }
}

// Normal completion and cancellation compete for ownership of close().
// If openInputStream returns after cancellation, the first activity check
// inside consume throws and the reader closes the late stream itself.
internal class DocumentStream(private val release:()->Unit={}) {
    val signal=android.os.CancellationSignal()
    private val active=java.util.concurrent.atomic.AtomicReference<java.io.InputStream?>()
    private var finished=false
    private var closing=false
    @Volatile private var cancelled=false
    fun <T> consume(input:java.io.InputStream,read:(java.io.InputStream)->T):T {
        check(active.compareAndSet(null,input))
        try {
            if(cancelled)throw java.util.concurrent.CancellationException()
            return read(input)
        } finally {
            if(active.compareAndSet(input,null))input.close()
        }
    }

    // One admission covers both the original provider call and any
    // asynchronous close. Neither a stuck close nor a late open can
    // exhaust the executor with new work while reporting a free slot.
    @Synchronized fun workerFinished(){
        if(finished)return
        finished=true
        if(!closing)release()
    }
    @Synchronized private fun closeFinished(){
        closing=false
        if(finished)release()
    }
    fun closeAsync(executor:java.util.concurrent.Executor){
        synchronized(this){
            if(finished || cancelled)return
            cancelled=true
            closing=true
        }
        val stream=active.getAndSet(null)
        executor.execute {
            try {
                if(stream==null)signal.cancel() else stream.close()
            } catch(_:Exception) {
                // A retired result never commits, including on close failure.
            } finally {closeFinished()}
        }
    }
}

internal fun readSourcePreflight(context:Context,uri:Uri,source:ImportSource,handle:DocumentStream,checkActive:()->Unit):PreflightResult{
    if(!uri.documentUri())return PreflightResult.Rejected(PreflightIssue.Unreadable)
    val resolver=context.contentResolver
    val size=resolver.documentSize(uri,handle.signal)
    checkActive()
    if(size!=null && size>source.maxBytes())return PreflightResult.Rejected(PreflightIssue.Size)
    val name=resolver.query(uri,arrayOf(OpenableColumns.DISPLAY_NAME),null,null,null,handle.signal)?.use{cursor->
        if(cursor.moveToFirst())cursor.getString(0)else null
    }?:return PreflightResult.Rejected(PreflightIssue.Extension)
    // Read a bounded stream only. Retain no document bytes/URI or stored grant.
    // Do not trust provider-reported size; measure up to the format cap plus one.
    checkActive()
    val stream=resolver.openInputStream(uri)?:return PreflightResult.Rejected(PreflightIssue.Unreadable)
    return handle.consume(stream){input->
        val header=ByteArray(PREFLIGHT_HEADER_BYTES)
        val buffer=ByteArray(8192)
        var total=0L
        var head=0
        while(total<=source.maxBytes()){
            checkActive()
            val count=input.read(buffer,0,minOf(buffer.size.toLong(),source.maxBytes()+1-total).toInt())
            if(count==-1)break
            if(count<=0)return@consume PreflightResult.Rejected(PreflightIssue.Unreadable)
            val copy=minOf(count,header.size-head)
            if(copy>0){buffer.copyInto(header,head,0,copy);head+=copy}
            total+=count
        }
        if(total<=source.maxBytes() && size!=null && size!=total)
            return@consume PreflightResult.Rejected(PreflightIssue.Unreadable)
        checkImportFile(source,name,total,header.copyOf(head))
    }
}

private fun Style.preflightIssue(issue:PreflightIssue)=when(issue){
    PreflightIssue.Extension->invoke("Ekstensi atau nama file tidak didukung.","Unsupported extension or file name.")
    PreflightIssue.Empty->invoke("File kosong.","Empty file.")
    PreflightIssue.Size->invoke("Ukuran melebihi batas.","File exceeds size limit.")
    PreflightIssue.Header->invoke("Isi awal file tidak sesuai format.","File header does not match the format.")
    PreflightIssue.Unreadable->invoke("File tidak dapat dibaca.","File could not be read.")
    PreflightIssue.Limit->invoke("Batas jumlah file uji tercapai.","Test file count limit reached.")
}
private fun Style.sourceKind(kind:PreflightKind)=when(kind){
    PreflightKind.Pdf->"PDF"
    PreflightKind.SignedPdfContainer->invoke("Kemungkinan PDF bertanda tangan","Possible signed PDF container")
    PreflightKind.Csv->"CSV"
    PreflightKind.Text->"TXT"
    PreflightKind.Jpeg->"JPEG"
    PreflightKind.Png->"PNG"
    PreflightKind.Webp->"WebP"
    PreflightKind.Money->invoke("MNY · nama/ukuran saja","MNY · name/size only")
}
@Composable internal fun SourceImportPanel(session:Session,model:LabModel){
    val s=style
    val money=session.panel==Panel.MoneyImport
    val source=if(money)ImportSource.Money else ImportSource.Statement
    val cap=if(money)1 else STATEMENT_LAB_MAX_FILES
    var paste by remember{mutableStateOf(CsvPaste(STATEMENT_PASTE_LIMIT))}
    var manual by remember{mutableStateOf(false)}
    val busy=session.readingImport!=null
    if(!money && !busy)ImportSelection(listOf(s("Dari file","From file"),s("Tempel teks","Paste text")),
        listOf("statement-file-mode","statement-text-mode"),if(manual)1 else 0,!session.saving){i->
        manual=i==1
        model.update{copy(sourceIssue=null,documentBusy=false,documentTimedOut=false)}
    }
    if(!manual || busy){
        ImportDocument(if(money)"Microsoft Money" else s("Berkas mutasi","Statement files"),
            if(money)"MNY · 50 MiB" else s("PDF, CSV, TXT, JPEG, PNG, WebP","PDF, CSV, TXT, JPEG, PNG, WebP"))
        if(!busy){
            Label(if(money)s("Pemeriksaan nama dan ukuran saja. Transaksi MNY belum dapat dibaca.","Only the name and size are checked. MNY transactions cannot be read.")
                else s("Pemeriksaan file saja · 10 MiB per file · ","File check only · 10 MiB per file · ")+session.sourceFiles.size+" / "+cap,13,color=s.muted)
            Label(s("Gunakan data contoh. File tetap di perangkat.","Sample data only. Files stay on this device."),12,color=s.muted)
        }
        if(session.sourceFiles.size<cap || busy)DocumentAction(session,model,s("Pilih file contoh","Choose sample file"),"source-pick",true)
        if(busy)return
    }
    session.sourceIssue?.let{Label(s.preflightIssue(it),13,color=s.red)}
    if(!manual)session.sourceFiles.forEachIndexed{i,file->key(i,file){Card{
        Label(file.name,15,true)
        Label(s.sourceKind(file.kind)+" · "+file.bytes.toString()+s(" byte"," bytes"),12,color=s.muted)
        Label(if(money||file.kind==PreflightKind.SignedPdfContainer)s("Perlu decoder server; belum terbaca.","Server decoder required; not parsed.")else s("Pemeriksaan awal lolos, belum diekstrak.","Initial check passed; not extracted."),13,color=s.blue)
        Action(s("Keluarkan","Remove"),Modifier.fillMaxWidth().testTag("source-remove-"+i),enabled=!session.saving){
            model.update{copy(sourceFiles=sourceFiles.filterIndexed{index,_->index!=i},sourceIssue=null)}
        }
    }}}
    if(money){
        Label(s("Pembacaan transaksi memerlukan layanan server. Jangan masukkan kata sandi.",
            "Reading transactions requires the server. Do not enter a password."),13,color=s.muted)
        Action(s("Pembaca MNY belum tersedia","MNY reader unavailable"),Modifier.fillMaxWidth().testTag("money-parse"),enabled=false){}
    }else if(manual){
        Label(s("Tabel transaksi","Transaction table"),16,true)
        Label(s("Sertakan tanggal dan nominal, atau kolom debit dan kredit.","Include a date with a signed amount or debit and credit columns."),13,color=s.muted)
        MultilineField(paste.text,s("Tempel tabel CSV sintetis","Paste synthetic CSV table"),"statement-paste"){if(!session.saving)paste=paste.edit(it)}
        CsvPasteProblem(paste)
        Action(if(session.saving)s("Memetakan…","Mapping…")else s("Petakan teks CSV","Map CSV text"),Modifier.fillMaxWidth().testTag("statement-map"),primary=true,
            enabled=paste.ready&&!session.saving){model.mapStatementText(paste.text)}
    }else{
        SheetRule()
        Label(s("Punya file CSV?","Have a CSV file?"),14,true)
        Label(s("Pilih langsung untuk mencocokkan kolom dan meninjau transaksi.","Go straight to column mapping and review."),13,color=s.muted)
        Action(s("Impor CSV","Import CSV"),Modifier.fillMaxWidth().testTag("statement-csv-file"),enabled=!session.saving){
            model.update{copy(panel=Panel.CsvImport,csv=CsvWizard(),csvFromStatement=true,sourceFiles=emptyList(),sourceIssue=null)}
        }
        Label(s("Ekstraksi AI belum tersedia","AI extraction unavailable"),13,color=s.muted,
            modifier=Modifier.testTag("statement-extract").semantics{disabled()})
    }
}
