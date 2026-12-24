package com.progresspal.app

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Shader
import android.view.View
import android.widget.RemoteViews
import androidx.core.graphics.drawable.toBitmap
import com.progresspal.app.data.SimpleTimeTracker

/** The two floating buttons (Simple Time Tracker and Money Management), also shown on the widgets. */
object WidgetFabs {
    private var sttIcon: Bitmap? = null

    private fun round(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = BitmapShader(src, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP) }
        Canvas(out).drawCircle(src.width / 2f, src.height / 2f, src.width / 2f, p)
        return out
    }

    fun apply(context: Context, views: RemoteViews, requestBase: Int) {
        val pm = context.packageManager
        val launch = pm.getLaunchIntentForPackage(SimpleTimeTracker.PKG)
        if (launch != null) {
            val icon = sttIcon ?: runCatching { round(pm.getApplicationIcon(SimpleTimeTracker.PKG).toBitmap(128, 128)) }.getOrNull()?.also { sttIcon = it }
            if (icon != null) views.setImageViewBitmap(R.id.fab_stt_icon, icon)
            views.setViewVisibility(R.id.fab_stt, View.VISIBLE)
            views.setOnClickPendingIntent(R.id.fab_stt, PendingIntent.getActivity(
                context, requestBase + 1, launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ))
        } else views.setViewVisibility(R.id.fab_stt, View.GONE)
        views.setOnClickPendingIntent(R.id.fab_money, PendingIntent.getActivity(
            context, requestBase + 2,
            Intent(context, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "money?add=true")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ))
    }
}
