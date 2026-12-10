package com.xpend.app.util

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

object FormatUtils {
    private val indianLocale = Locale("en", "IN")

    fun formatCurrency(paise: Long, symbol: String = "₹", showSign: Boolean = false): String {
        val absRupees = abs(paise) / 100.0
        val formatter = NumberFormat.getNumberInstance(indianLocale).apply {
            minimumFractionDigits = 2
            maximumFractionDigits = 2
        }
        val formatted = formatter.format(absRupees)
        val sign = when {
            paise < 0 -> "-"
            showSign && paise > 0 -> "+"
            else -> ""
        }
        return "$sign$symbol$formatted"
    }

    fun formatCompactCurrency(paise: Long, symbol: String = "₹"): String {
        val absRupees = abs(paise) / 100.0
        val prefix = if (paise < 0) "-" else ""
        return when {
            absRupees >= 100_000.0 -> String.format(indianLocale, "%s%s%.1fL", prefix, symbol, absRupees / 100_000.0)
            absRupees >= 1_000.0 -> String.format(indianLocale, "%s%s%.1fK", prefix, symbol, absRupees / 1_000.0)
            else -> String.format(indianLocale, "%s%s%.0f", prefix, symbol, absRupees)
        }
    }

    fun formatDate(millis: Long): String {
        val sdf = SimpleDateFormat("d MMM yyyy", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatShortDate(millis: Long): String {
        val sdf = SimpleDateFormat("d MMM", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatTime(millis: Long): String {
        val sdf = SimpleDateFormat("h:mm a", Locale.getDefault())
        return sdf.format(Date(millis))
    }

    fun formatDayHeader(millis: Long): String {
        val cal = Calendar.getInstance()
        val todayYear = cal.get(Calendar.YEAR)
        val todayDay = cal.get(Calendar.DAY_OF_YEAR)

        cal.timeInMillis = millis
        val targetYear = cal.get(Calendar.YEAR)
        val targetDay = cal.get(Calendar.DAY_OF_YEAR)

        return when {
            targetYear == todayYear && targetDay == todayDay -> "Today"
            targetYear == todayYear && targetDay == todayDay - 1 -> "Yesterday"
            else -> SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date(millis))
        }
    }

    fun startOfMonthMillis(referenceMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = referenceMillis
            set(Calendar.DAY_OF_MONTH, 1)
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }

    fun startOfDayMillis(referenceMillis: Long = System.currentTimeMillis()): Long {
        val cal = Calendar.getInstance().apply {
            timeInMillis = referenceMillis
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        return cal.timeInMillis
    }
}
