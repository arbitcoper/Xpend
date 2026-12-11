package com.xpend.app.worker

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.xpend.app.MainActivity
import com.xpend.app.R
import com.xpend.app.overlay.QuickConfirmActivity
import com.xpend.app.overlay.QuickConfirmOverlayService
import com.xpend.app.util.FormatUtils

object NotificationHelper {
    const val CHANNEL_DETECTION = "xpend_detection"
    const val CHANNEL_REPORTS = "xpend_reports"
    const val CHANNEL_ALERTS = "xpend_alerts"

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannels(
            listOf(
                NotificationChannel(
                    CHANNEL_DETECTION,
                    "Auto-Detected Payments",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply { description = "Quick-confirm alerts for auto-detected UPI & bank payments" },
                NotificationChannel(
                    CHANNEL_REPORTS,
                    "Spending Reports",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Daily, weekly, and monthly spending summaries" },
                NotificationChannel(
                    CHANNEL_ALERTS,
                    "Budgets & Reminders",
                    NotificationManager.IMPORTANCE_DEFAULT
                ).apply { description = "Budget pace warnings, bills, and subscription renewals" }
            )
        )
    }

    fun showQuickConfirmNotification(
        context: Context,
        txId: Long,
        merchant: String,
        amountPaise: Long,
        isIncome: Boolean
    ) {
        val intent = Intent(context, QuickConfirmActivity::class.java).apply {
            putExtra(QuickConfirmOverlayService.EXTRA_TX_ID, txId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            txId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val verb = if (isIncome) "received from" else "paid to"
        val notif = NotificationCompat.Builder(context, CHANNEL_DETECTION)
            .setSmallIcon(R.drawable.ic_xpend_notif)
            .setContentTitle("${FormatUtils.formatCurrency(amountPaise)} $verb $merchant")
            .setContentText("Tap to categorize · Saved to Needs Review")
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(10000 + txId.toInt(), notif)
    }

    fun showSummaryNotification(
        context: Context,
        notifId: Int,
        title: String,
        body: String
    ) {
        val intent = Intent(context, MainActivity::class.java)
        val pi = PendingIntent.getActivity(
            context,
            notifId,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notif = NotificationCompat.Builder(context, CHANNEL_REPORTS)
            .setSmallIcon(R.drawable.ic_xpend_notif)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .build()

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(notifId, notif)
    }
}
