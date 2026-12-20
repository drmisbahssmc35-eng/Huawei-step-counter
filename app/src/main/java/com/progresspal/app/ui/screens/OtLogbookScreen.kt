package com.progresspal.app.ui.screens

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.util.Base64
import android.webkit.JavascriptInterface
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.webkit.WebViewAssetLoader
import androidx.webkit.WebViewClientCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.nio.ByteBuffer
import java.nio.channels.FileChannel

/**
 * Operation Theatre Logbook, running inside Progress Pal: the whole app (assets/otlog) in a WebView
 * served from https://appassets.androidplatform.net/assets/otlog/, with the same Android bridge as the
 * standalone app (save to Downloads/OT Logbook, share, Campbell's PDF linking and reading, links).
 * Its data lives in this WebView's storage; bring the old app's cases over with its Backup / Restore.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OtLogbookScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val main = remember { Handler(Looper.getMainLooper()) }
    val fileCallback = remember { arrayOfNulls<ValueCallback<Array<Uri>>>(1) }
    val bridge = remember { OtBridge(ctx.applicationContext) }
    // Fresh Simple Time Tracker records, so finished OT timers show up as cases.
    androidx.compose.runtime.LaunchedEffect(Unit) { com.progresspal.app.data.SimpleTimeTracker.syncSoon(1) }
    val web = remember {
        val loader = WebViewAssetLoader.Builder().addPathHandler("/assets/", WebViewAssetLoader.AssetsPathHandler(ctx)).build()
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            @Suppress("DEPRECATION")
            settings.databaseEnabled = true
            settings.allowFileAccess = false
            setBackgroundColor(0xFF0F172A.toInt())
            webViewClient = object : WebViewClientCompat() {
                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? =
                    loader.shouldInterceptRequest(request.url)
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (request.url.host == "appassets.androidplatform.net") return false
                    bridge.openExternal(request.url); return true
                }
            }
            addJavascriptInterface(bridge, "AndroidBridge")
            loadUrl("https://appassets.androidplatform.net/assets/otlog/index.html")
        }
    }

    // Backup restore: the page's <input type=file>.
    val chooser = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        fileCallback[0]?.onReceiveValue(uri?.let { arrayOf(it) })
        fileCallback[0] = null
    }
    // Linking Campbell's PDFs (several volumes at once), kept readable across restarts.
    val pdfPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        val arr = JSONArray()
        uris.forEach { u -> runCatching { arr.put(bridge.describe(u)) } }
        web.evaluateJavascript("window.onPdfPicked && window.onPdfPicked($arr)", null)
    }
    // Documents of a case: camera photo or gallery images, shrunk and handed to the page as data URLs.
    val sendImages: (List<Uri>) -> Unit = { uris ->
        Thread {
            val arr = JSONArray()
            uris.forEach { u -> bridge.imageDataUrl(u)?.let { arr.put(it) } }
            main.post { web.evaluateJavascript("window.onDocImages && window.onDocImages($arr)", null) }
        }.start()
    }
    val camUri = remember { arrayOfNulls<Uri>(1) }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val u = camUri[0]
        if (ok && u != null) sendImages(listOf(u))
    }
    val gallery = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris -> if (uris.isNotEmpty()) sendImages(uris) }
    remember(web) {
        bridge.onPickImages = { useCamera ->
            main.post {
                runCatching {
                    if (useCamera) {
                        val dir = File(ctx.cacheDir, "otcam").apply { mkdirs() }
                        val f = File(dir, "ot_${System.currentTimeMillis()}.jpg")
                        val u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".readingfiles", f)
                        camUri[0] = u
                        camera.launch(u)
                    } else gallery.launch("image/*")
                }.onFailure { Toast.makeText(ctx, "Couldn't open the ${if (useCamera) "camera" else "gallery"}: ${it.message}", Toast.LENGTH_LONG).show() }
            }
        }
        0
    }
    remember(web) {
        web.webChromeClient = object : WebChromeClient() {
            override fun onShowFileChooser(view: WebView, callback: ValueCallback<Array<Uri>>, params: FileChooserParams): Boolean {
                fileCallback[0]?.onReceiveValue(null)
                fileCallback[0] = callback
                return runCatching { chooser.launch("*/*"); true }.getOrElse { fileCallback[0] = null; false }
            }
        }
        bridge.pickPdfs = { main.post { runCatching { pdfPicker.launch(arrayOf("application/pdf")) }.onFailure { Toast.makeText(ctx, "No file picker available", Toast.LENGTH_SHORT).show() } } }
        0
    }

    // Back closes the page's dialogs / returns to its home tab first, then leaves.
    BackHandler { web.evaluateJavascript("window.handleBack ? window.handleBack() : false") { v -> if (v != "true") onBack() } }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_RESUME) web.evaluateJavascript("window.onAppResume && window.onAppResume()", null)
            // Reading in Campbell's only counts while it is on screen.
            if (e == Lifecycle.Event.ON_PAUSE) web.evaluateJavascript("window.onAppPause && window.onAppPause()", null)
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            // Leaving the Logbook: save the reading now, then close the page.
            web.evaluateJavascript("window.onAppPause && window.onAppPause()") { main.postDelayed({ bridge.close(); web.destroy() }, 50) }
        }
    }
    AndroidView({ web }, Modifier.fillMaxSize().background(Color(0xFF0F172A)).safeDrawingPadding())
}

/** window.AndroidBridge for the logbook: the same methods as the standalone app. */
private class OtBridge(private val ctx: Context) {
    var pickPdfs: () -> Unit = {}
    var onPickImages: (Boolean) -> Unit = {}

    /** A picked / photographed image as a JPEG data URL, at most 1600 px on its long side, upright. */
    fun imageDataUrl(uri: Uri): String? = runCatching {
        val cr = ctx.contentResolver
        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { android.graphics.BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 1600) sample *= 2
        var bmp = cr.openInputStream(uri)?.use {
            android.graphics.BitmapFactory.decodeStream(it, null, android.graphics.BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return@runCatching null
        val rot = runCatching {
            cr.openInputStream(uri)?.use { android.media.ExifInterface(it) }?.let {
                when (it.getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    android.media.ExifInterface.ORIENTATION_ROTATE_90 -> 90f
                    android.media.ExifInterface.ORIENTATION_ROTATE_180 -> 180f
                    android.media.ExifInterface.ORIENTATION_ROTATE_270 -> 270f
                    else -> 0f
                }
            } ?: 0f
        }.getOrDefault(0f)
        val long = maxOf(bmp.width, bmp.height)
        if (long > 1600 || rot != 0f) {
            val k = if (long > 1600) 1600f / long else 1f
            val m = android.graphics.Matrix().apply { postScale(k, k); postRotate(rot) }
            bmp = android.graphics.Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true)
        }
        val out = java.io.ByteArrayOutputStream()
        bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 82, out)
        "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }.getOrNull()

    @JavascriptInterface fun pickImages(camera: Boolean) = onPickImages(camera)

    /**
     * Finished Simple Time Tracker records of an operation-theatre activity (started there or from a
     * Progress Pal timer), as JSON: [{key, start, end, activity}]. The logbook turns new ones into cases.
     */
    @JavascriptInterface
    fun sttOtRecords(): String {
        val c = com.progresspal.app.data.SimpleTimeTracker.cache.value
        val names = c.activities.associate { it.id to it.name }
        val arr = JSONArray()
        c.days.values.flatten().forEach { r ->
            val name = names[r.activityId] ?: r.activityName ?: return@forEach
            if (!isOtActivity(name) || r.endedAt - r.startedAt < 3 * 60_000) return@forEach
            arr.put(org.json.JSONObject().put("key", "${r.activityId}:${r.startedAt}").put("start", r.startedAt).put("end", r.endedAt).put("activity", name))
        }
        return arr.toString()
    }
    private val main = Handler(Looper.getMainLooper())
    private val books = HashMap<String, FileChannel>()
    private val fds = HashMap<String, ParcelFileDescriptor>()

    fun openExternal(uri: Uri) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            .onFailure { main.post { Toast.makeText(ctx, "No app can open this link", Toast.LENGTH_SHORT).show() } }
    }

    fun describe(uri: Uri): JSONObject {
        runCatching { ctx.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        var name = "Book.pdf"; var size = -1L
        ctx.contentResolver.query(uri, null, null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val n = c.getColumnIndex(OpenableColumns.DISPLAY_NAME); val z = c.getColumnIndex(OpenableColumns.SIZE)
                if (n >= 0) name = c.getString(n)
                if (z >= 0 && !c.isNull(z)) size = c.getLong(z)
            }
        }
        return JSONObject().put("uri", uri.toString()).put("name", name).put("size", size)
    }

    private fun channel(uri: String): FileChannel = synchronized(books) {
        books[uri]?.takeIf { it.isOpen } ?: run {
            val fd = ctx.contentResolver.openFileDescriptor(Uri.parse(uri), "r") ?: error("Cannot open file")
            FileInputStream(fd.fileDescriptor).channel.also { fds[uri] = fd; books[uri] = it }
        }
    }

    fun close() = synchronized(books) { fds.values.forEach { runCatching { it.close() } }; books.clear(); fds.clear() }

    @JavascriptInterface
    fun saveFile(name: String, mime: String, content: String): String = try {
        val bytes = content.toByteArray()
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, name); put(MediaStore.Downloads.MIME_TYPE, mime)
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/OT Logbook")
            }
            val uri = ctx.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, v) ?: error("Could not create file")
            ctx.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
            "Downloads/OT Logbook/$name"
        } else {
            val f = File(ctx.getExternalFilesDir(null), name); f.writeBytes(bytes); f.absolutePath
        }
    } catch (e: Exception) { "ERROR: ${e.message}" }

    @JavascriptInterface
    fun shareText(subject: String, text: String) {
        main.post {
            runCatching {
                ctx.startActivity(Intent.createChooser(
                    Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_SUBJECT, subject).putExtra(Intent.EXTRA_TEXT, text), "Share",
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
    }

    @JavascriptInterface fun pickPdf() = pickPdfs()

    @JavascriptInterface
    fun pdfSize(uri: String): Double = runCatching { channel(uri).size().toDouble() }.getOrDefault(-1.0)

    @JavascriptInterface
    fun readChunk(uri: String, offset: Double, length: Int): String = runCatching {
        val ch = channel(uri)
        val buf = ByteBuffer.allocate(length)
        val pos = offset.toLong()
        synchronized(ch) { while (buf.hasRemaining()) { if (ch.read(buf, pos + buf.position()) < 0) break } }
        Base64.encodeToString(buf.array(), 0, buf.position(), Base64.NO_WRAP)
    }.getOrDefault("")

    @JavascriptInterface fun openUrl(url: String) { main.post { openExternal(Uri.parse(url)) } }
}

/** "Operation theatre", "OT", "Surgery", "অপারেশন" … — an activity that means time in the OT. */
fun isOtActivity(name: String): Boolean {
    val n = name.trim().lowercase()
    if (listOf("learn", "video", "study", "read", "prep", "approach", "course").any { n.contains(it) }) return false
    return n == "ot" || n.startsWith("ot ") || n.endsWith(" ot") || n.contains(" ot ") || n.contains("o.t") ||
        n.contains("operation theat") || n.contains("operation") || n.contains("surgery") || n.contains("অপারেশন") || n.contains("ওটি")
}
