package com.progresspal.app

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.progresspal.app.data.AutoTimers
import com.progresspal.app.data.SimpleTimeTracker

/**
 * Quran learning: opens the Rihlatul Arabiyya app and runs the STT activity
 * "Learning Quran Course By Rihlatul Arabia" while you are in it; it stops when you come back to Progress Pal.
 */
object QuranLearning {
    const val PKG = "com.rihlatularabiyya.twa"
    private const val PREFS = "quran_learning"

    private fun activity() = SimpleTimeTracker.cache.value.activities.let { acts ->
        listOf("rihlatul", "rihla", "learning quran", "quran course", "quran learning")
            .firstNotNullOfOrNull { w -> acts.firstOrNull { it.name.contains(w, ignoreCase = true) } }
    }

    fun open(ctx: Context) {
        val launch = ctx.packageManager.getLaunchIntentForPackage(PKG)
        val ok = runCatching {
            if (launch != null) ctx.startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            else ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://rihlatularabiyya.com/?source=app")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }.isSuccess
        if (!ok) { Toast.makeText(ctx, "Rihlatul Arabiyya app not found", Toast.LENGTH_SHORT).show(); return }
        if (!AutoTimers.on("quranlearn")) return
        val a = activity()
        if (a == null) { Toast.makeText(ctx, "Add \"Learning Quran Course By Rihlatul Arabia\" in Simple Time Tracker to record the time", Toast.LENGTH_LONG).show(); return }
        if (!SimpleTimeTracker.isRunning(a.id)) {
            SimpleTimeTracker.start(a, "Rihlatul Arabiyya")
            ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putLong("startedId", a.id).apply()
        }
    }

    /** Back in Progress Pal: stop the timer we started. */
    fun onBack(ctx: Context) {
        val p = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = p.getLong("startedId", -1L)
        if (id < 0) return
        p.edit().remove("startedId").apply()
        val a = SimpleTimeTracker.cache.value.activities.firstOrNull { it.id == id } ?: return
        if (SimpleTimeTracker.isRunning(a.id)) {
            SimpleTimeTracker.stop(a)
            Toast.makeText(ctx, "Stopped ${a.name}", Toast.LENGTH_SHORT).show()
        }
    }
}
