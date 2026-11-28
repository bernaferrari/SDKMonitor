package com.bernaferrari.sdkmonitor.core

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import com.bernaferrari.sdkmonitor.domain.logic.SyncInterval
import com.bernaferrari.sdkmonitor.domain.repository.PreferencesRepository
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single
import java.util.concurrent.TimeUnit

@Single
class SyncScheduler(
    context: Context,
    private val preferencesRepository: PreferencesRepository,
) {
    private val workManager = WorkManager.getInstance(context)
    private val settingsMutex = Mutex()

    suspend fun saveSettings(
        enabled: Boolean,
        interval: String,
    ) = settingsMutex.withLock {
        withContext(NonCancellable) {
            val previous = preferencesRepository.getUserPreferences().first()
            preferencesRepository.updateSyncSettings(enabled, interval)
            try {
                if (enabled) {
                    val request =
                        PeriodicWorkRequestBuilder<SyncWorker>(
                            SyncInterval.periodicMinutes(interval),
                            TimeUnit.MINUTES,
                        ).setConstraints(Constraints.Builder().setRequiresBatteryNotLow(true).build())
                            .addTag(SYNC_WORK_NAME)
                            .build()
                    workManager.enqueueUniquePeriodicWork(SYNC_WORK_NAME, ExistingPeriodicWorkPolicy.UPDATE, request).await()
                } else {
                    workManager.cancelUniqueWork(SYNC_WORK_NAME).await()
                }
            } catch (e: Exception) {
                try {
                    preferencesRepository.updateSyncSettings(previous.backgroundSync, previous.syncInterval)
                } catch (rollbackFailure: Exception) {
                    e.addSuppressed(rollbackFailure)
                }
                throw e
            }
        }
    }

    private companion object {
        const val SYNC_WORK_NAME = "work"
    }
}
