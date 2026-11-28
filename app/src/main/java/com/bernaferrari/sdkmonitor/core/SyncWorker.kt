package com.bernaferrari.sdkmonitor.core

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import co.touchlab.kermit.Logger
import com.bernaferrari.sdkmonitor.domain.repository.PreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import org.koin.android.annotation.KoinWorker

@KoinWorker
class SyncWorker(
    context: Context,
    workerParameters: WorkerParameters,
    private val appManager: AppManager,
    private val preferencesRepository: PreferencesRepository,
) : CoroutineWorker(context, workerParameters) {
    override suspend fun doWork(): Result =
        try {
            if (preferencesRepository.getUserPreferences().first().backgroundSync) appManager.syncAllApps()
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(throwable = e) { "Background sync failed" }
            Result.retry()
        }
}
