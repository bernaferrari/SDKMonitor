package com.bernaferrari.sdkmonitor

import android.app.Application
import androidx.work.Configuration
import co.touchlab.kermit.Logger
import com.bernaferrari.sdkmonitor.di.SdkMonitorKoinApp
import org.koin.android.ext.koin.androidContext
import org.koin.androidx.workmanager.factory.KoinWorkerFactory
import org.koin.androidx.workmanager.koin.workManagerFactory
import org.koin.plugin.module.dsl.startKoin

open class App :
    Application(),
    Configuration.Provider {
    override fun onCreate() {
        super.onCreate()
        Logger.setTag("SDKMonitor")
        if (!BuildConfig.DEBUG) Logger.setLogWriters()
        startKoin<SdkMonitorKoinApp> {
            androidContext(this@App)
            workManagerFactory()
        }
    }

    override val workManagerConfiguration: Configuration
        get() =
            Configuration
                .Builder()
                .setWorkerFactory(KoinWorkerFactory())
                .setMinimumLoggingLevel(if (BuildConfig.DEBUG) android.util.Log.DEBUG else android.util.Log.WARN)
                .build()
}
