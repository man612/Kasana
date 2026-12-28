package id.lajur.lab

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

// Match the actual model. Never infer a trim or a 360 sequence from a category.
internal enum class GarageModel(val art: String, val title: String, val tone: Int) {
    Vario("vario","VARIO",0), Stargazer("mpv","STARGAZER",2),
    Fazzio("y31","FAZZIO",3), Urbano("bp1","URBANO",1)
}
internal fun VehicleProfile.studioModel(): GarageModel? =
    when (listOf(make,model,trim).joinToString(" ").trim().lowercase().replace(Regex("\\s+")," ")) {
        "honda vario 125" -> GarageModel.Vario
        "hyundai stargazer" -> GarageModel.Stargazer
        "yamaha fazzio" -> GarageModel.Fazzio
        "polygon urbano 5" -> GarageModel.Urbano
        else -> null
    }

internal fun Context.garageDir() = File(noBackupFilesDir,"garage-v1")

// Only exact registered images are admitted. Never use a ZIP path as a destination.
internal fun installGarageCatalog(context: Context, input: InputStream, progress:(Float)->Unit={}) {
    val registry = context.assets.open("garage_references.json").bufferedReader().use { JSONObject(it.readText()) }
    val expected = registry.keys().asSequence().associateBy { "$it.png" }.toMutableMap()
    val count=expected.size
    val stage = java.nio.file.Files.createTempDirectory(context.noBackupFilesDir.toPath(),"garage-").toFile()
    try {
        ZipInputStream(input.buffered()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                val key = requireNotNull(expected.remove(entry.name))
                val spec = registry.getJSONObject(key)
                val data = ByteArray(spec.getInt("bytes"))
                java.io.DataInputStream(zip).readFully(data)
                require(zip.read() == -1)
                val hash = MessageDigest.getInstance("SHA-256").digest(data).joinToString("") { "%02x".format(it) }
                require(hash == spec.getString("sha256"))
                File(stage,"$key.png").writeBytes(data)
                progress(1f-expected.size.toFloat()/count)
            }
        }
        require(expected.isEmpty())
        check(context.garageDir().isDirectory || stage.renameTo(context.garageDir()))
    } finally { stage.deleteRecursively() }
}

internal suspend fun readGaragePhoto(context: Context, uri: Uri): Bitmap? = withContext(Dispatchers.IO) {
    runCatching {
        val options=BitmapFactory.Options().apply { inSampleSize=1; inJustDecodeBounds=true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }
        require(options.outWidth>0 && options.outHeight>0)
        options.inJustDecodeBounds=false
        while (maxOf(options.outWidth,options.outHeight)/options.inSampleSize>1280) options.inSampleSize*=2
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it,null,options) }
    }.getOrNull()
}

// The cache contains only public studio references. User photos stay in the current book session.
internal class GarageMedia {
    val photos = mutableStateMapOf<String,Bitmap>()
    val tones = mutableStateMapOf<String,Int>()
    var ready by mutableStateOf(false)
    private val cache = object: android.util.LruCache<String,Bitmap>(16*1024*1024) {
        override fun sizeOf(key:String,value:Bitmap) = value.allocationByteCount
    }
    fun art(p:VehicleProfile) = if (ready && p.id !in photos) p.studioModel() else null
    fun clearBook() { photos.clear(); tones.clear() }
    fun cached(name:String) = cache.get(name)
    // The stage and list often ask for the same image on their first frame.
    // Serialize only decoding, so UI reads from the LRU never wait on file access.
    @Synchronized fun load(context: Context,name:String):Bitmap? {
        cached(name)?.let { return it }
        val file=File(context.garageDir(),"$name.png")
        val data=try { file.readBytes() } catch (_:java.io.IOException) { return null }
        val options=BitmapFactory.Options().apply { if(name=="vario") inSampleSize=2 }
        return BitmapFactory.decodeByteArray(data,0,data.size,options)?.also {it.setHasMipMap(true);cache.put(name,it)}
    }
}
@Composable internal fun garageImage(media:GarageMedia, p:VehicleProfile, frame:Int=30):ImageBitmap? {
    val context=LocalContext.current
    val custom=media.photos[p.id]
    val art=media.art(p)
    val name=if(art==GarageModel.Fazzio)"y${frame+1}" else art?.art
    return key(p.id,art,custom) {
        val bitmap by produceState(custom ?: name?.let(media::cached),name) {
            if(name!=null) value=media.cached(name) ?: withContext(Dispatchers.IO){ media.load(context,name) }
        }
        bitmap?.asImageBitmap()
    }
}
