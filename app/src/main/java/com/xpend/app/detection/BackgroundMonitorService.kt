package com.xpend.app.detection

import android.app.AlarmManager
import android.app.Notification
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.xpend.app.MainActivity
import com.xpend.app.R
import com.xpend.app.worker.NotificationHelper

class BackgroundMonitorService : Service() {

    companion object {
        private const val NOTIF_ID = 9001

        fun start(context: Context) {
            val intent = Intent(context, BackgroundMonitorService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BackgroundMonitorService::class.java))
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, NotificationHelper.CHANNEL_DETECTION)
            .setSmallIcon(R.drawable.ic_xpend_notif)
            .setContentTitle("Xpend Auto-Detection Active")
            .setContentText("Listening locally for bank SMS & UPI payments")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_MIN)
            .setContentIntent(openIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_STICKY
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        super.onTaskRemoved(rootIntent)
        val app = applicationContext as? com.xpend.app.XpendApplication
        if (app?.preferences?.settings?.value?.keepBackgroundMonitor == true) {
            val restartIntent = Intent(applicationContext, BackgroundMonitorService::class.java)
            val pi = PendingIntent.getForegroundService(
                applicationContext,
                9002,
                restartIntent,
                PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
            )
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.set(AlarmManager.ELAPSED_REALTIME, SystemClock.elapsedRealtime() + 1000L, pi)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
