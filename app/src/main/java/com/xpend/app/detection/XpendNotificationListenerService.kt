package com.xpend.app.detection

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.xpend.app.XpendApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class XpendNotificationListenerService : NotificationListenerService() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val recentNotifKeys = LinkedHashMap<String, Long>(32, 0.75f, true)

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        sbn ?: return
        if (sbn.packageName == packageName) return
        val app = applicationContext as? XpendApplication ?: return
        if (!app.preferences.settings.value.autoDetectNotifications) return

        val extras = sbn.notification?.extras ?: return
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty()

        // Deduplicate repeated notification updates for the same sbn.key within 2 minutes
        val dedupKey = "${sbn.key}|${title.trim()}|${text.trim()}"
        val now = System.currentTimeMillis()
        synchronized(recentNotifKeys) {
            val prev = recentNotifKeys[dedupKey]
            if (prev != null && now - prev < 120_000L) return
            recentNotifKeys[dedupKey] = now
            if (recentNotifKeys.size > 50) {
                val eldest = recentNotifKeys.keys.firstOrNull()
                if (eldest != null) recentNotifKeys.remove(eldest)
            }
        }

        val mlPred = app.mlClassifier.predict("$title\n$text", app.mlPersonalizer)
        val parsed = TransactionParser.parseNotification(
            packageName = sbn.packageName,
            title = title,
            text = text,
            timestamp = sbn.postTime,
            mlPrediction = mlPred
        ) ?: return

        serviceScope.launch {
            AutoDetectionEngine.processParsedTransaction(applicationContext, parsed)
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
    }
}
