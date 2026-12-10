package com.xpend.app.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.xpend.app.MainActivity
import com.xpend.app.R
import com.xpend.app.data.db.TransactionType
import com.xpend.app.data.db.XpendDatabase
import com.xpend.app.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class XpendWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                updateWidgets(context, appWidgetManager, appWidgetIds)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_OPEN_ADD = "extra_open_add"

        fun requestUpdate(context: Context) {
            val manager = AppWidgetManager.getInstance(context)
            val ids = manager.getAppWidgetIds(ComponentName(context, XpendWidgetProvider::class.java))
            if (ids.isEmpty()) return
            CoroutineScope(Dispatchers.IO).launch {
                updateWidgets(context, manager, ids)
            }
        }

        private suspend fun updateWidgets(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray
        ) {
            val db = XpendDatabase.getInstance(context)
            val now = System.currentTimeMillis()
            val monthStart = FormatUtils.startOfMonthMillis(now)
            val dayStart = FormatUtils.startOfDayMillis(now)

            val monthTx = db.transactionDao().getInRange(monthStart, now)
            val monthSpent = monthTx.filter { it.type == TransactionType.EXPENSE }.sumOf { it.amountPaise }
            val todaySpent = monthTx.filter { it.type == TransactionType.EXPENSE && it.timestamp >= dayStart }
                .sumOf { it.amountPaise }
            val reviewCount = monthTx.count { it.needsReview }

            val openIntent = PendingIntent.getActivity(
                context,
                0,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val addIntent = PendingIntent.getActivity(
                context,
                1,
                Intent(context, MainActivity::class.java).apply { putExtra(EXTRA_OPEN_ADD, true) },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )

            for (appWidgetId in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.widget_xpend_summary).apply {
                    setTextViewText(R.id.widget_month_total, FormatUtils.formatCurrency(monthSpent))
                    setTextViewText(R.id.widget_today_total, "Today: ${FormatUtils.formatCompactCurrency(todaySpent)}")
                    setTextViewText(
                        R.id.widget_review_count,
                        if (reviewCount > 0) "$reviewCount to review" else "All caught up"
                    )
                    setOnClickPendingIntent(R.id.widget_root, openIntent)
                    setOnClickPendingIntent(R.id.widget_add_btn, addIntent)
                }
                appWidgetManager.updateAppWidget(appWidgetId, views)
            }
        }
    }
}
