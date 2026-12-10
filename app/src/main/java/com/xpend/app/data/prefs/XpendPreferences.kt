package com.xpend.app.data.prefs

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class ThemeMode { SYSTEM, DARK, LIGHT }

data class XpendSettings(
    val onboardingDone: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.DARK,
    val currencySymbol: String = "₹",
    val autoDetectSms: Boolean = true,
    val autoDetectNotifications: Boolean = true,
    val showPostPaymentSheet: Boolean = true,
    val keepBackgroundMonitor: Boolean = true,
    val biometricLock: Boolean = false,
    val dailyReportEnabled: Boolean = true,
    val dailyReportHour: Int = 21,
    val weeklyReportEnabled: Boolean = true,
    val monthlyReportEnabled: Boolean = true
)

class XpendPreferences(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("xpend_prefs", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<XpendSettings> = _settings.asStateFlow()

    private fun load(): XpendSettings = XpendSettings(
        onboardingDone = prefs.getBoolean("onboarding_done", false),
        themeMode = ThemeMode.entries.getOrElse(prefs.getInt("theme_mode", ThemeMode.DARK.ordinal)) { ThemeMode.DARK },
        currencySymbol = prefs.getString("currency_symbol", "₹") ?: "₹",
        autoDetectSms = prefs.getBoolean("auto_detect_sms", true),
        autoDetectNotifications = prefs.getBoolean("auto_detect_notifications", true),
        showPostPaymentSheet = prefs.getBoolean("show_post_payment_sheet", true),
        keepBackgroundMonitor = prefs.getBoolean("keep_background_monitor", true),
        biometricLock = prefs.getBoolean("biometric_lock", false),
        dailyReportEnabled = prefs.getBoolean("daily_report_enabled", true),
        dailyReportHour = prefs.getInt("daily_report_hour", 21),
        weeklyReportEnabled = prefs.getBoolean("weekly_report_enabled", true),
        monthlyReportEnabled = prefs.getBoolean("monthly_report_enabled", true)
    )

    fun update(transform: (XpendSettings) -> XpendSettings) {
        val next = transform(_settings.value)
        prefs.edit()
            .putBoolean("onboarding_done", next.onboardingDone)
            .putInt("theme_mode", next.themeMode.ordinal)
            .putString("currency_symbol", next.currencySymbol)
            .putBoolean("auto_detect_sms", next.autoDetectSms)
            .putBoolean("auto_detect_notifications", next.autoDetectNotifications)
            .putBoolean("show_post_payment_sheet", next.showPostPaymentSheet)
            .putBoolean("keep_background_monitor", next.keepBackgroundMonitor)
            .putBoolean("biometric_lock", next.biometricLock)
            .putBoolean("daily_report_enabled", next.dailyReportEnabled)
            .putInt("daily_report_hour", next.dailyReportHour)
            .putBoolean("weekly_report_enabled", next.weeklyReportEnabled)
            .putBoolean("monthly_report_enabled", next.monthlyReportEnabled)
            .apply()
        _settings.value = next
    }
}
