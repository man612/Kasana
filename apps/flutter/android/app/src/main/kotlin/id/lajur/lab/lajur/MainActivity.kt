package id.lajur.lab.lajur

import android.app.Activity
import android.content.Intent
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

class MainActivity : FlutterActivity() {
    private data class Export(val bytes: ByteArray, val reply: MethodChannel.Result)

    private var channel: MethodChannel? = null
    private var export: Export? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        channel = MethodChannel(flutterEngine.dartExecutor.binaryMessenger, "id.lajur.lab.lajur/csv")
        channel?.setMethodCallHandler { call, reply ->
            if (call.method != "save") {
                reply.notImplemented()
                return@setMethodCallHandler
            }
            val bytes = call.argument<ByteArray>("bytes")
            val name = call.argument<String>("name")
            if (bytes == null || bytes.isEmpty() || name == null || name !in allowedNames) {
                reply.error("invalid_csv", null, null)
                return@setMethodCallHandler
            }
            if (export != null) {
                reply.error("export_busy", null, null)
                return@setMethodCallHandler
            }
            export = Export(bytes, reply)
            val picker = Intent(Intent.ACTION_CREATE_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "text/csv"
                putExtra(Intent.EXTRA_TITLE, name)
            }
            try {
                startActivityForResult(picker, csvRequest)
            } catch (_: RuntimeException) {
                export = null
                reply.error("picker_unavailable", null, null)
            }
        }
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        channel?.setMethodCallHandler(null)
        channel = null
        export?.reply?.success(false)
        export = null
        super.cleanUpFlutterEngine(flutterEngine)
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != csvRequest) return
        val pending = export ?: return
        if (resultCode != Activity.RESULT_OK) {
            export = null
            pending.reply.success(false)
            return
        }
        val target = data?.data
        if (target == null || target.scheme != "content") {
            export = null
            pending.reply.error("invalid_document", null, null)
            return
        }
        val resolver = applicationContext.contentResolver
        Thread {
            val written = try {
                resolver.openOutputStream(target, "wt")?.use { stream ->
                    stream.write(pending.bytes)
                    true
                } ?: false
            } catch (_: Exception) {
                false
            }
            runOnUiThread {
                if (export === pending) {
                    export = null
                    if (written) pending.reply.success(true)
                    else pending.reply.error("write_failed", null, null)
                }
            }
        }.start()
    }

    companion object {
        private const val csvRequest = 0x4c43
        private val allowedNames = setOf(
            "LAJUR-jurnal-lokal.csv",
            "LAJUR-jurnal-server.csv",
            "LAJUR-portofolio.csv",
            "LAJUR-perbandingan-arus-kas.csv",
        )
    }
}
