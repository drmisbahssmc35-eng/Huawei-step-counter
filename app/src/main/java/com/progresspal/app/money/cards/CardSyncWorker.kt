package com.progresspal.app.money.cards

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.progresspal.app.MainActivity

/** Hourly background sync of the card's Gmail; tells you about each new card transaction. */
class CardSyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        CreditCards.init(applicationContext)
        if (!CreditCards.connected()) return Result.success()
        CreditCards.sync()
        val fresh = CreditCards.lastNewAlerts
        if (fresh.isNotEmpty()) notify(fresh)
        return Result.success()
    }

    private fun notify(list: List<CardTxn>) {
        val nm = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel("card", "Credit card", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            applicationContext, 91, Intent(applicationContext, MainActivity::class.java).putExtra(MainActivity.EXTRA_OPEN, "money")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun line(t: CardTxn) = (if (t.credit) "+" else "−") + (if (t.currency == "BDT") "৳%,.0f".format(t.bdt) else "${t.currency} %.2f".format(t.amount)) + " · " + t.description
        val n = NotificationCompat.Builder(applicationContext, "card")
            .setSmallIcon(android.R.drawable.ic_menu_agenda)
            .setContentTitle(if (list.size == 1) "💳 Card transaction" else "💳 ${list.size} card transactions")
            .setContentText(line(list.last()))
            .setStyle(NotificationCompat.InboxStyle().also { st -> list.takeLast(6).forEach { st.addLine(line(it)) } })
            .setContentIntent(open).setAutoCancel(true)
            .build()
        runCatching { nm.notify(7900, n) }
    }
}
