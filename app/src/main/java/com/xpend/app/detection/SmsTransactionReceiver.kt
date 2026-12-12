package com.xpend.app.detection

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Telephony
import com.xpend.app.XpendApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SmsTransactionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Telephony.Sms.Intents.SMS_RECEIVED_ACTION) return
        val app = context.applicationContext as? XpendApplication ?: return
        if (!app.preferences.settings.value.autoDetectSms) return

        val messages = Telephony.Sms.Intents.getMessagesFromIntent(intent) ?: return
        if (messages.isEmpty()) return

        // Group multi-part SMS by originating address
        val grouped = messages.groupBy { it.originatingAddress.orEmpty() }
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for ((sender, parts) in grouped) {
                    val fullBody = parts.joinToString("") { it.messageBody.orEmpty() }
                    val ts = parts.firstOrNull()?.timestampMillis ?: System.currentTimeMillis()
                    val mlPred = app.mlClassifier.predict(fullBody, app.mlPersonalizer)
                    val parsed = TransactionParser.parseSms(sender, fullBody, ts, mlPred)
                    if (parsed != null) {
                        AutoDetectionEngine.processParsedTransaction(context, parsed)
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
