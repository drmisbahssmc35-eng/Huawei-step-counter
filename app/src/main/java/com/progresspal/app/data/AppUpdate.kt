package com.progresspal.app.data

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * Updates Progress Pal from inside the app: downloads the latest APK from the GitHub release, checks
 * that the whole file arrived, then installs it with Android's package installer. If Android refuses,
 * the exact reason is shown (instead of only "App not installed").
 */
object AppUpdate {
    private const val APK_URL = "https://github.com/drmisbahssmc35-eng/Huawei-step-counter/releases/latest/download/ProgressPal.apk"
    private const val API_URL = "https://api.github.com/repos/drmisbahssmc35-eng/Huawei-step-counter/releases/latest"

    data class State(
        val busy: Boolean = false,
        val progress: Float = 0f,
        val message: String? = null,
        val error: Boolean = false,
        /** Latest build on GitHub (ms) and its size, once checked. */
        val latestAt: Long = 0,
        val latestSize: Long = 0,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state

    fun installedAt(c: Context): Long = runCatching { c.packageManager.getPackageInfo(c.packageName, 0).lastUpdateTime }.getOrDefault(0L)

    /** Newer build on GitHub than the one installed (with 10 minutes of slack). */
    fun newer(c: Context): Boolean = _state.value.latestAt > installedAt(c) + 10 * 60_000L

    /** Reads the date and size of the latest APK on GitHub. */
    fun check() {
        runCatching {
            val con = (URL(API_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 20_000; readTimeout = 20_000
                setRequestProperty("Accept", "application/vnd.github+json")
            }
            val text = con.inputStream.bufferedReader().use { it.readText() }
            con.disconnect()
            val asset = Json.parseToJsonElement(text).jsonObject["assets"]!!.jsonArray
                .map { it.jsonObject }.first { it["name"]?.jsonPrimitive?.content == "ProgressPal.apk" }
            val at = java.time.Instant.parse(asset["updated_at"]!!.jsonPrimitive.content).toEpochMilli()
            _state.value = _state.value.copy(latestAt = at, latestSize = asset["size"]!!.jsonPrimitive.long)
        }
    }

    private fun set(busy: Boolean, msg: String?, error: Boolean = false, progress: Float = _state.value.progress) {
        _state.value = _state.value.copy(busy = busy, message = msg, error = error, progress = progress)
    }

    /** Can Progress Pal install apps? If not, opens the setting and returns false. */
    fun allowed(c: Context): Boolean {
        if (Build.VERSION.SDK_INT < 26 || c.packageManager.canRequestPackageInstalls()) return true
        set(false, "Allow “Install unknown apps” for Progress Pal, then come back and tap Update again.")
        c.startActivity(
            Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${c.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
        return false
    }

    /** Downloads the APK (checking its size) and hands it to the installer. Call off the main thread. */
    fun downloadAndInstall(c: Context) {
        val app = c.applicationContext
        set(true, "Downloading…", progress = 0f)
        try {
            if (_state.value.latestSize == 0L) check()
            val file = File(app.cacheDir, "update.apk")
            file.delete()
            var url = URL(APK_URL)
            var con: HttpURLConnection
            var hops = 0
            while (true) {
                con = (url.openConnection() as HttpURLConnection).apply { connectTimeout = 30_000; readTimeout = 60_000; instanceFollowRedirects = false }
                val code = con.responseCode
                if (code in 300..399 && hops++ < 6) { url = URL(url, con.getHeaderField("Location")); con.disconnect(); continue }
                if (code != 200) throw java.io.IOException("server answered $code")
                break
            }
            val expected = con.contentLengthLong.takeIf { it > 0 } ?: _state.value.latestSize
            var got = 0L
            con.inputStream.use { inp ->
                file.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    var lastShown = 0L
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        out.write(buf, 0, n); got += n
                        if (expected > 0 && got - lastShown > 256 * 1024) {
                            lastShown = got
                            set(true, "Downloading… ${got / 1_048_576} / ${expected / 1_048_576} MB", progress = got.toFloat() / expected)
                        }
                    }
                }
            }
            con.disconnect()
            if (expected > 0 && got != expected) throw java.io.IOException("download incomplete (${got / 1_048_576} of ${expected / 1_048_576} MB). Check the internet and try again")
            set(true, "Installing…", progress = 1f)
            install(app, file)
        } catch (e: Exception) {
            set(false, "Update failed: ${e.message}", error = true)
        }
    }

    private fun install(c: Context, file: File) {
        val pi = c.packageManager.packageInstaller
        val params = PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL)
        params.setAppPackageName(c.packageName)
        val id = pi.createSession(params)
        pi.openSession(id).use { s ->
            file.inputStream().use { inp ->
                s.openWrite("base.apk", 0, file.length()).use { out -> inp.copyTo(out); s.fsync(out) }
            }
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(c, 4711, Intent(c, UpdateReceiver::class.java).setPackage(c.packageName), flags)
            s.commit(pending.intentSender)
        }
    }

    internal fun result(status: Int, msg: String?) {
        val why = when (status) {
            PackageInstaller.STATUS_SUCCESS -> null
            PackageInstaller.STATUS_FAILURE_STORAGE -> "Not enough free storage on the phone. Free some space (about 300 MB) and try again."
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "The installed Progress Pal was signed with a different key, so Android won't update it."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "This phone can't run this version."
            PackageInstaller.STATUS_FAILURE_INVALID -> "The downloaded file was damaged. Try again."
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Installation was blocked by the phone (Samsung Auto Blocker or Play Protect). Turn Auto Blocker off in Settings → Security and privacy, then try again."
            PackageInstaller.STATUS_FAILURE_ABORTED -> "Installation was cancelled."
            else -> "Android refused the install."
        }
        if (why == null) set(false, "✅ Updated.") else set(false, why + (msg?.let { "\n($it)" } ?: ""), error = true)
    }
}

/** Gets the installer's answer: asks the user to confirm, or reports success / the reason it failed. */
class UpdateReceiver : BroadcastReceiver() {
    override fun onReceive(c: Context, i: Intent) {
        val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            @Suppress("DEPRECATION")
            val confirm = i.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
            if (confirm != null) runCatching { c.startActivity(confirm.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return
        }
        AppUpdate.result(status, i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE))
    }
}
