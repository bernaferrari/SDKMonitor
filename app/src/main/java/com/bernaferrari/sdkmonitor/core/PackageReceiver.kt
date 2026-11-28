package com.bernaferrari.sdkmonitor.core

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import co.touchlab.kermit.Logger

class PackageReceiver : BroadcastReceiver() {
    override fun onReceive(
        context: Context,
        intent: Intent,
    ) {
        when (intent.action) {
            Intent.ACTION_PACKAGE_ADDED -> if (intent.getBooleanExtra(Intent.EXTRA_REPLACING, false)) return
            Intent.ACTION_PACKAGE_REPLACED, Intent.ACTION_PACKAGE_FULLY_REMOVED -> Unit
            else -> return
        }
        val packageName = intent.data?.schemeSpecificPart?.takeIf { it.isNotBlank() } ?: return
        val pending = goAsync()
        try {
            val result = PackageWorker.enqueue(context, packageName).result
            result.addListener({
                try {
                    result.get()
                } catch (e: Exception) {
                    Logger.e(throwable = e) { "Could not enqueue package sync" }
                } finally {
                    pending.finish()
                }
            }, Runnable::run)
        } catch (e: Exception) {
            pending.finish()
            Logger.e(throwable = e) { "Could not enqueue package sync" }
        }
    }
}
