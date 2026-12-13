package com.bernaferrari.sdkmonitor.core

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.core.graphics.drawable.toBitmap
import co.touchlab.kermit.Logger
import com.bernaferrari.sdkmonitor.domain.AppDetails
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.TrackedApp
import com.bernaferrari.sdkmonitor.domain.TrackedVersion
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import com.bernaferrari.sdkmonitor.extensions.convertTimestampToDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.core.annotation.Single
import java.io.File

@Single
class AppManager(
    private val context: Context,
    private val appsRepository: AppsRepository,
    private val notificationManager: NotificationManager,
) {
    private val packageManager = context.packageManager
    private val syncMutex = Mutex()
    private val iconCache = LruCache<String, Drawable>(128)
    private val _iconRevision = MutableStateFlow(0)
    val iconRevision = _iconRevision.asStateFlow()

    companion object {
        /** A store-capture build lists only its sample apps. */
        @Volatile
        var onlyPackages: Set<String>? = null
    }

    private val _isFirstSync = MutableStateFlow(false)
    val isFirstSync = _isFirstSync.asStateFlow()

    private val _syncProgress = MutableStateFlow(SyncProgress())
    val syncProgress = _syncProgress.asStateFlow()

    data class SyncProgress(
        val current: Int = 0,
        val total: Int = 0,
        val isActive: Boolean = false,
    )

    private fun isUserApp(info: ApplicationInfo): Boolean {
        val systemFlags = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        return info.flags and systemFlags == 0
    }

    private fun includesPackage(packageName: String): Boolean = onlyPackages?.contains(packageName) ?: true

    private fun getPackageInfo(packageName: String): PackageInfo? =
        try {
            packageManager.getPackageInfo(packageName, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    suspend fun getAppDetails(packageName: String): AppDetails? =
        withContext(Dispatchers.IO) {
            val pkg = getPackageInfo(packageName) ?: return@withContext null
            val info = pkg.applicationInfo ?: return@withContext null
            AppDetails(
                packageName = packageName,
                title = packageManager.getApplicationLabel(info).toString().trim(),
                versionName = pkg.versionName.orEmpty(),
                versionCode = pkg.longVersionCode,
                targetSdk = info.targetSdkVersion,
                minSdk = info.minSdkVersion,
                size = (listOfNotNull(info.sourceDir) + info.splitSourceDirs.orEmpty()).sumOf { File(it).length() },
                lastUpdateTime = pkg.lastUpdateTime.convertTimestampToDate(context),
                isSystemApp = !isUserApp(info),
            )
        }

    fun getAppIconCached(packageName: String): Drawable? =
        iconCache.get(packageName) ?: try {
            packageManager.getApplicationIcon(packageName).also { iconCache.put(packageName, it) }
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }

    suspend fun syncPackage(packageName: String) =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                if (!includesPackage(packageName)) return@withLock
                iconCache.remove(packageName)
                _iconRevision.value++
                val pkg = getPackageInfo(packageName)
                val info = pkg?.applicationInfo
                if (pkg == null || info == null) {
                    appsRepository.deleteApp(packageName)
                    return@withLock
                }
                val app = trackedApp(info, appsRepository.getApp(packageName))
                val previous = appsRepository.getLastVersion(packageName)
                val version = changedVersion(pkg, info, previous)
                appsRepository.applyPackageChanges(listOf(app), listOfNotNull(version), emptyList())
                if (version != null) notifySdkChange(app, previous, version)
            }
        }

    suspend fun syncAllApps(): Set<AppFilter> =
        withContext(Dispatchers.IO) {
            syncMutex.withLock {
                val tracked = appsRepository.getTrackedPackages().associateBy { it.first.packageName }
                val firstSync = tracked.isEmpty()
                _isFirstSync.value = firstSync
                try {
                    val installed = packageManager.getInstalledPackages(0).filter { includesPackage(it.packageName) }
                    val removed = tracked.keys - installed.map { it.packageName }.toSet()
                    val changedApps = mutableListOf<TrackedApp>()
                    val changedVersions = mutableListOf<TrackedVersion>()
                    val notifications = mutableListOf<Triple<TrackedApp, TrackedVersion, TrackedVersion>>()
                    val availableFilters = mutableSetOf(AppFilter.ALL_APPS)
                    installed.forEachIndexed { index, pkg ->
                        val info = pkg.applicationInfo
                        if (info != null) {
                            val (oldApp, previous) = tracked[pkg.packageName] ?: (null to null)
                            val app = trackedApp(info, oldApp)
                            availableFilters += if (app.isSystemApp) AppFilter.SYSTEM_APPS else AppFilter.USER_APPS
                            if (app != oldApp) changedApps += app
                            changedVersion(pkg, info, previous)?.let { version ->
                                changedVersions += version
                                iconCache.remove(pkg.packageName)
                                if (previous != null && previous.targetSdk != version.targetSdk) {
                                    notifications += Triple(app, previous, version)
                                }
                            }
                        }
                        if (firstSync) _syncProgress.value = SyncProgress(index + 1, installed.size, true)
                    }
                    appsRepository.applyPackageChanges(changedApps, changedVersions, removed.toList())
                    removed.forEach { iconCache.remove(it) }
                    if (removed.isNotEmpty() || changedVersions.isNotEmpty()) _iconRevision.value++
                    notifications.forEach { (app, previous, version) -> notifySdkChange(app, previous, version) }
                    availableFilters
                } finally {
                    _syncProgress.value = SyncProgress()
                    _isFirstSync.value = false
                }
            }
        }

    private fun trackedApp(
        info: ApplicationInfo,
        previous: TrackedApp?,
    ): TrackedApp =
        TrackedApp(
            packageName = info.packageName,
            title = packageManager.getApplicationLabel(info).toString().trim(),
            backgroundColor = previous?.backgroundColor ?: 0,
            isFromPlayStore = isUserApp(info),
        )

    private fun changedVersion(
        pkg: PackageInfo,
        info: ApplicationInfo,
        previous: TrackedVersion?,
    ): TrackedVersion? =
        if (previous?.targetSdk == info.targetSdkVersion &&
            previous.versionCode == pkg.longVersionCode &&
            previous.versionName == pkg.versionName.orEmpty()
        ) {
            null
        } else {
            TrackedVersion(
                versionCode = pkg.longVersionCode,
                packageName = pkg.packageName,
                versionName = pkg.versionName.orEmpty(),
                lastUpdateTime = pkg.lastUpdateTime,
                targetSdk = info.targetSdkVersion,
            )
        }

    private fun notifySdkChange(
        app: TrackedApp,
        previous: TrackedVersion?,
        version: TrackedVersion,
    ) {
        if (previous == null || previous.targetSdk == version.targetSdk || app.isSystemApp) return
        try {
            notificationManager.showSdkChangeNotification(
                appName = app.title,
                packageName = app.packageName,
                oldSdk = previous.targetSdk,
                newSdk = version.targetSdk,
                appIcon = getAppIconCached(app.packageName)?.toBitmap(),
            )
        } catch (e: Exception) {
            Logger.w(throwable = e) { "Could not post SDK change notification for ${app.packageName}" }
        }
    }
}
