package com.example

import android.app.Application
import com.example.data.AppSettings
import com.example.data.SettingsRepository
import com.example.data.VoltDmDatabase
import com.example.engine.DownloadEngine
import com.example.engine.DownloadNotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class VoltDmApp : Application() {
    lateinit var database: VoltDmDatabase
        private set
    lateinit var settingsRepository: SettingsRepository
        private set
    lateinit var downloadEngine: DownloadEngine
        private set

    @Volatile
    private var cachedSettings: AppSettings = AppSettings()
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        DownloadNotificationHelper.ensureChannels(this)
        database = VoltDmDatabase.getInstance(this)
        settingsRepository = SettingsRepository(this)
        appScope.launch {
            settingsRepository.settingsFlow.collect { cachedSettings = it }
        }
        downloadEngine = DownloadEngine(
            context = this,
            downloadDao = database.downloadDao(),
            segmentDao = database.segmentDao(),
            queueDao = database.queueDao(),
            settingsProvider = { cachedSettings }
        )
    }
}
