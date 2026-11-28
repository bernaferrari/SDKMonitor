package com.bernaferrari.sdkmonitor.core

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.Operation
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import co.touchlab.kermit.Logger
import kotlinx.coroutines.CancellationException
import org.koin.android.annotation.KoinWorker

@KoinWorker
class PackageWorker(
    context: Context,
    workerParams: WorkerParameters,
    private val appManager: AppManager,
) : CoroutineWorker(context, workerParams) {
    companion object {
        private const val KEY_ACTION = "action"
        private const val KEY_PACKAGE_NAME = "package_name"
        private val supportedActions = setOf("SYNC_PACKAGE", "ADD_PACKAGE", "UPDATE_PACKAGE", "REMOVE_PACKAGE")

        fun enqueue(
            context: Context,
            packageName: String,
        ): Operation {
            val request =
                OneTimeWorkRequestBuilder<PackageWorker>()
                    .setInputData(workDataOf(KEY_ACTION to "SYNC_PACKAGE", KEY_PACKAGE_NAME to packageName))
                    .build()
            return WorkManager.getInstance(context).enqueue(request)
        }
    }

    override suspend fun doWork(): Result {
        val action = inputData.getString(KEY_ACTION)
        if (action !in supportedActions) return Result.failure()
        val packageName =
            inputData.getString(KEY_PACKAGE_NAME)?.takeIf { it.isNotBlank() }
                ?: return Result.failure()

        return try {
            // The package may have changed again while this request was queued.
            appManager.syncPackage(packageName)
            Result.success()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.e(throwable = e) { "Failed to sync package $packageName" }
            Result.retry()
        }
    }
}
