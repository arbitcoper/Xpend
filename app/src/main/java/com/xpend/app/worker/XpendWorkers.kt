package com.xpend.app.worker

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.*
import com.xpend.app.XpendApplication
import com.xpend.app.data.db.RecurrenceFrequency
import com.xpend.app.data.db.TransactionEntity
import com.xpend.app.data.db.TransactionSource
import com.xpend.app.data.db.TransactionType
import com.xpend.app.util.FormatUtils
import java.util.Calendar
import java.util.concurrent.TimeUnit

class DailyReportWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as XpendApplication
        val prefs = app.preferences.settings.value
        val db = app.database
        val now = System.currentTimeMillis()
        val categories = db.categoryDao().getAll().associateBy { it.id }

        if (prefs.dailyReportEnabled) {
            val startOfDay = FormatUtils.startOfDayMillis(now)
            val todayTx = db.transactionDao().getInRange(startOfDay, now)
                .filter { it.type == TransactionType.EXPENSE }
            val totalPaise = todayTx.sumOf { it.amountPaise }
            if (todayTx.isNotEmpty()) {
                val topCat = todayTx.groupBy { it.categoryId }
                    .maxByOrNull { (_, list) -> list.sumOf { it.amountPaise } }
                val topCatName = topCat?.key?.let { categories[it]?.name } ?: "Spending"
                val topCatSum = topCat?.value?.sumOf { it.amountPaise } ?: 0L
                NotificationHelper.showSummaryNotification(
                    context = applicationContext,
                    notifId = 2001,
                    title = "Today: ${FormatUtils.formatCurrency(totalPaise)} spent",
                    body = "${todayTx.size} payments · $topCatName ${FormatUtils.formatCurrency(topCatSum)}"
                )
            }
        }

        val cal = Calendar.getInstance().apply { timeInMillis = now }
        if (prefs.weeklyReportEnabled && cal.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY) {
            val weekStart = now - 7L * 24 * 60 * 60 * 1000
            val weekTx = db.transactionDao().getInRange(weekStart, now)
                .filter { it.type == TransactionType.EXPENSE }
            val totalPaise = weekTx.sumOf { it.amountPaise }
            if (weekTx.isNotEmpty()) {
                NotificationHelper.showSummaryNotification(
                    context = applicationContext,
                    notifId = 2002,
                    title = "Last week: ${FormatUtils.formatCurrency(totalPaise)} spent",
                    body = "${weekTx.size} payments recorded across your accounts"
                )
            }
        }

        if (prefs.monthlyReportEnabled && cal.get(Calendar.DAY_OF_MONTH) == 1) {
            val prevMonthCal = Calendar.getInstance().apply {
                timeInMillis = now
                add(Calendar.MONTH, -1)
                set(Calendar.DAY_OF_MONTH, 1)
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
            }
            val startPrev = prevMonthCal.timeInMillis
            val endPrev = FormatUtils.startOfMonthMillis(now) - 1
            val monthTx = db.transactionDao().getInRange(startPrev, endPrev)
                .filter { it.type == TransactionType.EXPENSE }
            val totalPaise = monthTx.sumOf { it.amountPaise }
            if (monthTx.isNotEmpty()) {
                NotificationHelper.showSummaryNotification(
                    context = applicationContext,
                    notifId = 2003,
                    title = "Monthly summary: ${FormatUtils.formatCurrency(totalPaise)} spent",
                    body = "${monthTx.size} payments last month · Tap to view Reports"
                )
            }
        }

        return Result.success()
    }
}

class RecurringAndSubscriptionWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = applicationContext as XpendApplication
        val db = app.database
        val repo = app.repository
        val now = System.currentTimeMillis()
        val notifPrefs = applicationContext.getSharedPreferences("xpend_notif_dedup", Context.MODE_PRIVATE)
        val dayKey = FormatUtils.formatDate(now)

        fun shouldNotifyOnceToday(tag: String): Boolean {
            val key = "${tag}_$dayKey"
            if (notifPrefs.getBoolean(key, false)) return false
            notifPrefs.edit().putBoolean(key, true).apply()
            return true
        }

        // 1. Advance reminders (up to 2 days ahead) for active recurring rules
        val allRules = db.recurringRuleDao().getDueRules(now + 2L * 24 * 60 * 60 * 1000)
        for (rule in allRules) {
            if (rule.nextDueMillis > now) {
                if (shouldNotifyOnceToday("rec_adv_${rule.id}")) {
                    NotificationHelper.showSummaryNotification(
                        context = applicationContext,
                        notifId = 3500 + rule.id.toInt(),
                        title = "Upcoming recurring: ${rule.title}",
                        body = "${FormatUtils.formatCurrency(rule.amountPaise)} due on ${FormatUtils.formatDate(rule.nextDueMillis)}"
                    )
                }
            }
        }

        // 2. Process due recurring rules (on-day)
        val dueRules = db.recurringRuleDao().getDueRules(now)
        for (rule in dueRules) {
            if (rule.autoAdd) {
                repo.addTransaction(
                    TransactionEntity(
                        type = rule.type,
                        amountPaise = rule.amountPaise,
                        merchantName = rule.title,
                        description = "Recurring · ${rule.frequency.name.lowercase()}",
                        categoryId = rule.categoryId,
                        accountId = rule.accountId,
                        timestamp = now,
                        source = TransactionSource.RECURRING,
                        needsReview = false
                    )
                )
                NotificationHelper.showSummaryNotification(
                    context = applicationContext,
                    notifId = 3000 + rule.id.toInt(),
                    title = "Auto-added today: ${rule.title}",
                    body = "${FormatUtils.formatCurrency(rule.amountPaise)} recorded (${rule.frequency.name.lowercase()})"
                )
            } else {
                NotificationHelper.showSummaryNotification(
                    context = applicationContext,
                    notifId = 3000 + rule.id.toInt(),
                    title = "Payment due today: ${rule.title}",
                    body = "Amount: ${FormatUtils.formatCurrency(rule.amountPaise)}"
                )
            }
            val nextDue = computeNextDue(rule.nextDueMillis, rule.frequency)
            db.recurringRuleDao().update(rule.copy(nextDueMillis = nextDue))
        }

        // 3. Check upcoming & on-day subscription renewals
        val subs = db.subscriptionDao().getActive()
        for (sub in subs) {
            val remindWindow = sub.reminderDaysBefore.coerceAtLeast(1) * 24L * 60 * 60 * 1000
            if (sub.nextRenewalMillis in (now + 1)..(now + remindWindow)) {
                if (shouldNotifyOnceToday("sub_adv_${sub.id}")) {
                    NotificationHelper.showSummaryNotification(
                        context = applicationContext,
                        notifId = 4000 + sub.id.toInt(),
                        title = "Renewal soon: ${sub.name}",
                        body = "${FormatUtils.formatCurrency(sub.amountPaise)} renews on ${FormatUtils.formatDate(sub.nextRenewalMillis)}"
                    )
                }
            }
            if (sub.nextRenewalMillis <= now) {
                if (shouldNotifyOnceToday("sub_due_${sub.id}")) {
                    NotificationHelper.showSummaryNotification(
                        context = applicationContext,
                        notifId = 4500 + sub.id.toInt(),
                        title = "Renews today: ${sub.name}",
                        body = "${FormatUtils.formatCurrency(sub.amountPaise)} subscription payment due today"
                    )
                }
                val nextRenewal = computeNextDue(sub.nextRenewalMillis, sub.billingCycle)
                db.subscriptionDao().update(sub.copy(nextRenewalMillis = nextRenewal))
            }
        }

        return Result.success()
    }

    private fun computeNextDue(fromMillis: Long, freq: RecurrenceFrequency): Long {
        val cal = Calendar.getInstance().apply { timeInMillis = fromMillis }
        when (freq) {
            RecurrenceFrequency.DAILY -> cal.add(Calendar.DAY_OF_YEAR, 1)
            RecurrenceFrequency.WEEKLY -> cal.add(Calendar.WEEK_OF_YEAR, 1)
            RecurrenceFrequency.MONTHLY -> cal.add(Calendar.MONTH, 1)
            RecurrenceFrequency.YEARLY -> cal.add(Calendar.YEAR, 1)
        }
        return cal.timeInMillis
    }
}

object XpendScheduler {
    fun scheduleAll(context: Context) {
        val wm = WorkManager.getInstance(context)

        val reportWork = PeriodicWorkRequestBuilder<DailyReportWorker>(12, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            "xpend_reports_worker",
            ExistingPeriodicWorkPolicy.KEEP,
            reportWork
        )

        val recurringWork = PeriodicWorkRequestBuilder<RecurringAndSubscriptionWorker>(6, TimeUnit.HOURS)
            .build()
        wm.enqueueUniquePeriodicWork(
            "xpend_recurring_worker",
            ExistingPeriodicWorkPolicy.KEEP,
            recurringWork
        )
    }

    fun checkRecurringNow(context: Context) {
        WorkManager.getInstance(context)
            .enqueue(OneTimeWorkRequestBuilder<RecurringAndSubscriptionWorker>().build())
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            XpendScheduler.scheduleAll(context)
            val app = context.applicationContext as? XpendApplication
            if (app?.preferences?.settings?.value?.keepBackgroundMonitor == true) {
                runCatching { com.xpend.app.detection.BackgroundMonitorService.start(context) }
            }
        }
    }
}
