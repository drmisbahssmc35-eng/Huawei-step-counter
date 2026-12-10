package com.progresspal.app.ui.screens

import android.annotation.SuppressLint
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import com.progresspal.app.data.SimpleTimeTracker
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

/** Progress of Ortho Approach Guru, copied from the course each time it saves (for the Home card). */
object OrthoApproach {
    private fun prefs(c: Context) = c.getSharedPreferences("ortho_approach", Context.MODE_PRIVATE)
    fun save(c: Context, json: String) = prefs(c).edit().putString("state", json).apply()

    /** "⭐ 320 XP · 🔥 5 · 6/20 lessons · 4 tests", or null before the first use. */
    fun summary(c: Context): String? = runCatching {
        val o = Json.parseToJsonElement(prefs(c).getString("state", null) ?: return null) as JsonObject
        val xp = o["xp"]?.jsonPrimitive?.intOrNull ?: 0
        val streak = ((o["streak"] as? JsonObject)?.get("count"))?.jsonPrimitive?.intOrNull ?: 0
        val lessons = (o["lessonsRead"] as? JsonObject)?.size ?: 0
        val tests = (o["attempts"] as? JsonArray)?.size ?: 0
        "⭐ $xp XP · 🔥 $streak · $lessons/20 lessons · $tests tests"
    }.getOrNull()
}

/**
 * Ortho Approach Guru (orthopaedic surgical approaches step by step in Bengali), running inside
 * Progress Pal from assets/orthoapproach/www, exactly as the standalone app (v1.0.2). A small bridge
 * stands in for its native parts (Bengali voice, opening YouTube / Google Images, back button). Progress
 * from the standalone app comes over with its "ডেটা ব্যাকআপ" code: copy it there and open this screen.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun OrthoApproachScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val bridge = remember { OrthoApproachBridge(ctx.applicationContext) }
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            @Suppress("DEPRECATION")
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.textZoom = 100
            setBackgroundColor(0xFF0B1220.toInt())
            addJavascriptInterface(bridge, "AndroidBridge")
            webChromeClient = WebChromeClient() // shows the course's confirm() / alert() dialogs
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    if (uri.scheme == "file") return false
                    bridge.open(uri)
                    return true
                }
            }
        }
    }
    OrthoApproachStt()
    // Back: closes a dialog / goes back inside the course; at a main tab it leaves.
    BackHandler {
        web.evaluateJavascript("window.appBack ? window.appBack() : false") { v -> if (v != "true") onBack() }
    }
    DisposableEffect(Unit) {
        onDispose {
            web.evaluateJavascript("localStorage.getItem('oag_state_v1')") { v ->
                runCatching { Json.parseToJsonElement(v).jsonPrimitive.content }.getOrNull()?.let { OrthoApproach.save(ctx.applicationContext, it) }
                runCatching { web.destroy() }
            }
            bridge.shutdown()
        }
    }
    // Load only once the WebView is on screen with its real size (so the page measures the screen correctly).
    AndroidView({ web.also { w -> if (w.url == null) w.post { w.loadUrl("file:///android_asset/orthoapproach/www/index.html") } } },
        Modifier.fillMaxSize().background(Color(0xFF0B1220)).safeDrawingPadding())
}

/** Runs the matching Simple Time Tracker activity (name with "Approach") while the course is open. */
@Composable
private fun OrthoApproachStt() {
    val act = remember {
        SimpleTimeTracker.cache.value.activities.firstOrNull { it.name.contains("approach", ignoreCase = true) || it.name.contains("অ্যাপ্রোচ") }
    }
    DisposableEffect(Unit) {
        val startedByUs = act != null && com.progresspal.app.data.AutoTimers.on("approach") && !SimpleTimeTracker.isRunning(act.id)
        if (startedByUs) SimpleTimeTracker.start(act!!, "Ortho Approach Guru")
        onDispose { if (startedByUs && SimpleTimeTracker.isRunning(act!!.id)) SimpleTimeTracker.toggle(act) }
    }
}

private class OrthoApproachBridge(private val ctx: Context) {
    private var ready = false
    private lateinit var tts: TextToSpeech
    init { tts = TextToSpeech(ctx) { status -> onInit(status) } }
    private fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            var r = tts.setLanguage(Locale("bn", "BD"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) r = tts.setLanguage(Locale("bn", "IN"))
            ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            tts.setSpeechRate(0.9f)
        }
    }

    @JavascriptInterface fun ttsAvailable(): Boolean = ready
    @JavascriptInterface fun speak(text: String) { if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "approach") }
    @JavascriptInterface fun stop() { runCatching { tts.stop() } }
    @JavascriptInterface fun openUrl(url: String) = open(Uri.parse(url))
    @JavascriptInterface fun saveState(json: String) = OrthoApproach.save(ctx, json)
    @JavascriptInterface fun clipboard(): String = runCatching {
        val cm = ctx.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(ctx)?.toString().orEmpty()
    }.getOrDefault("")

    fun open(uri: Uri) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun shutdown() { runCatching { tts.stop(); tts.shutdown() } }
}
