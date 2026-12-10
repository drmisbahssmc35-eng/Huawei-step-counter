package com.progresspal.app.ui.screens

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.speech.tts.TextToSpeech
import android.webkit.JavascriptInterface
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
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.progresspal.app.data.SimpleTimeTracker
import java.util.Locale

/**
 * Arthroscopy Master (the Bengali 30-day knee arthroscopy course), running inside Progress Pal.
 * The whole app (assets/arthro/www) runs in a WebView exactly as in the standalone app, with the same
 * Bengali text-to-speech bridge; its progress is kept in this WebView's storage. Progress from the
 * standalone app comes over with the app's own Backup → copy code / Restore.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun ArthroscopyScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val bridge = remember { ArthroBridge(ctx.applicationContext) }
    val web = remember {
        WebView(ctx).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            @Suppress("DEPRECATION")
            settings.databaseEnabled = true
            settings.allowFileAccess = true
            settings.mediaPlaybackRequiresUserGesture = false
            settings.textZoom = 100
            setBackgroundColor(0xFF0B3D5C.toInt())
            addJavascriptInterface(bridge, "AndroidBridge")
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    val uri = request.url
                    if (uri.scheme == "file") return false
                    bridge.open(uri)
                    return true
                }
            }
            loadUrl("file:///android_asset/arthro/www/index.html")
        }
    }
    ArthroStt()

    // Back goes back inside the course first (lesson → home); at its home screen it leaves.
    BackHandler {
        web.evaluateJavascript("window.appBack ? window.appBack() : false") { v -> if (v != "true") onBack() }
    }
    // Pause the course's learning-time counter while Progress Pal is in the background.
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_PAUSE -> web.evaluateJavascript("window.appPause && window.appPause(true)", null)
                Lifecycle.Event.ON_RESUME -> web.evaluateJavascript("window.appPause && window.appPause(false)", null)
                else -> {}
            }
        }
        lifecycle.addObserver(obs)
        onDispose {
            lifecycle.removeObserver(obs)
            web.evaluateJavascript("window.appPause && window.appPause(true)", null)
            bridge.shutdown()
            web.destroy()
        }
    }
    AndroidView({ web }, Modifier.fillMaxSize().background(Color(0xFF0B3D5C)).safeDrawingPadding())
}

/** Runs the Arthroscopy activity in Simple Time Tracker while the course is open. */
@Composable
private fun ArthroStt() {
    val act = remember {
        val acts = SimpleTimeTracker.cache.value.activities
        listOf("arthroscopy", "arthro").firstNotNullOfOrNull { w -> acts.firstOrNull { it.name.contains(w, ignoreCase = true) } }
    }
    DisposableEffect(Unit) {
        val startedByUs = act != null && com.progresspal.app.data.AutoTimers.on("arthro") && !SimpleTimeTracker.isRunning(act.id)
        if (startedByUs) SimpleTimeTracker.start(act!!, "Arthroscopy Master")
        onDispose { if (startedByUs && SimpleTimeTracker.isRunning(act!!.id)) SimpleTimeTracker.toggle(act) }
    }
}

/** The same JavaScript bridge as the standalone app: Bengali TTS and opening links outside. */
private class ArthroBridge(private val ctx: Context) {
    private var ready = false
    private lateinit var tts: TextToSpeech
    init { tts = TextToSpeech(ctx) { status -> onInit(status) } }
    private fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            var r = tts.setLanguage(Locale("bn", "BD"))
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) r = tts.setLanguage(Locale("bn", "IN"))
            ready = r != TextToSpeech.LANG_MISSING_DATA && r != TextToSpeech.LANG_NOT_SUPPORTED
            tts.setSpeechRate(0.92f)
        }
    }

    @JavascriptInterface fun ttsAvailable(): Boolean = ready
    @JavascriptInterface fun speak(text: String) { if (ready) tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "lesson") }
    @JavascriptInterface fun stop() { runCatching { tts.stop() } }
    @JavascriptInterface fun openUrl(url: String) = open(Uri.parse(url))

    fun open(uri: Uri) {
        runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, uri).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    fun shutdown() { runCatching { tts.stop(); tts.shutdown() } }
}
