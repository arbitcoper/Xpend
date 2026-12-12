package com.xpend.app

import android.app.Application
import com.xpend.app.data.db.XpendDatabase
import com.xpend.app.data.prefs.XpendPreferences
import com.xpend.app.data.repo.XpendRepository
import com.xpend.app.detection.BackgroundMonitorService
import com.xpend.app.ml.OnDevicePersonalizer
import com.xpend.app.ml.TxMlClassifier
import com.xpend.app.worker.NotificationHelper
import com.xpend.app.worker.XpendScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class XpendApplication : Application() {
    lateinit var database: XpendDatabase
        private set
    lateinit var preferences: XpendPreferences
        private set
    lateinit var repository: XpendRepository
        private set
    lateinit var mlClassifier: TxMlClassifier
        private set
    lateinit var mlPersonalizer: OnDevicePersonalizer
        private set

    override fun onCreate() {
        super.onCreate()
        database = XpendDatabase.getInstance(this)
        preferences = XpendPreferences(this)
        mlPersonalizer = OnDevicePersonalizer(this)
        mlClassifier = TxMlClassifier.getInstance(this)
        repository = XpendRepository(database, this)

        NotificationHelper.createChannels(this)
        XpendScheduler.scheduleAll(this)
        if (preferences.settings.value.keepBackgroundMonitor) {
            runCatching { BackgroundMonitorService.start(this) }
        }

        CoroutineScope(Dispatchers.IO).launch {
            XpendDatabase.seedDefaults(database)
            repository.purgeExpiredTrash()
        }
    }
}
