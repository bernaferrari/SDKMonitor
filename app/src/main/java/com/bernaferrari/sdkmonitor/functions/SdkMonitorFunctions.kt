@file:OptIn(ExperimentalAppFunctionsApi::class)

package com.bernaferrari.sdkmonitor.functions

import android.app.PendingIntent
import androidx.annotation.RequiresApi
import androidx.appfunctions.AppFunctionDeclaration
import androidx.appfunctions.AppFunctionElementNotFoundException
import androidx.appfunctions.AppFunctionInvalidArgumentException
import androidx.appfunctions.AppFunctionService
import androidx.appfunctions.AppFunctionServiceEntryPoint
import androidx.appfunctions.ExperimentalAppFunctionsApi
import com.bernaferrari.sdkmonitor.MainActivity
import com.bernaferrari.sdkmonitor.core.AppManager
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.AppVersion
import com.bernaferrari.sdkmonitor.domain.logic.AnalyticsLogic
import com.bernaferrari.sdkmonitor.domain.logic.StringNormalize
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import com.bernaferrari.sdkmonitor.extensions.apiToVersion
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.koin.core.component.KoinComponent
import org.koin.core.component.inject

@RequiresApi(36)
@AppFunctionServiceEntryPoint(serviceName = "SdkMonitorAppFunctionService", appFunctionXmlFileName = "sdkmonitor_functions")
abstract class SdkMonitorFunctions :
    AppFunctionService(),
    KoinComponent {
    private val appManager by inject<AppManager>()
    private val appsRepository by inject<AppsRepository>()

    /** Find the current target and minimum Android SDK for an app by its name or package name. */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getAppTargetSdk(lookupAppParams: LookupAppParams): AppTargetSdk =
        withContext(Dispatchers.IO) {
            val query = lookupAppParams.query.trim()
            if (query.isEmpty()) {
                throw AppFunctionInvalidArgumentException("Query must not be empty")
            }

            val appVersion =
                resolveApp(query)
                    ?: throw AppFunctionElementNotFoundException("No installed app matches \"$query\"")

            toAppTargetSdk(appVersion)
        }

    /** Search tracked installed apps by name or package name and report their SDK levels. */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun searchApps(searchAppsParams: SearchAppsParams): AppTargetSdkSummary =
        withContext(Dispatchers.IO) {
            val query = searchAppsParams.query.trim()
            if (query.isEmpty()) {
                throw AppFunctionInvalidArgumentException("Search query must not be empty")
            }

            val limit = searchAppsParams.limit.takeUnless { it == 0 }?.coerceIn(1, 50) ?: 10
            val matches =
                appsRepository
                    .getAllAppsAsAppVersions()
                    .filter { appMatchesQuery(it, query) }
                    .take(limit)
                    .map { toAppTargetSdk(it) }

            AppTargetSdkSummary(apps = matches)
        }

    /** List installed apps targeting an Android API level below a given threshold, lowest first. */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun listAppsBelowTargetSdk(listAppsBelowTargetSdkParams: ListAppsBelowTargetSdkParams): AppTargetSdkSummary =
        withContext(Dispatchers.IO) {
            val threshold = listAppsBelowTargetSdkParams.targetSdk
            if (threshold <= 0) {
                throw AppFunctionInvalidArgumentException("targetSdk must be a positive API level")
            }

            val limit = listAppsBelowTargetSdkParams.limit.takeUnless { it == 0 }?.coerceIn(1, 100) ?: 20
            val apps =
                appsRepository
                    .getAllAppsAsAppVersions()
                    .filter { it.sdkVersion in 1 until threshold }
                    .sortedBy { it.sdkVersion }
                    .take(limit)
                    .map { toAppTargetSdk(it) }

            AppTargetSdkSummary(apps = apps)
        }

    /** List recorded target SDK changes, newest first. */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getRecentSdkChanges(recentSdkChangesParams: RecentSdkChangesParams): RecentSdkChangesResult =
        withContext(Dispatchers.IO) {
            val limit = recentSdkChangesParams.limit.takeUnless { it == 0 }?.coerceIn(1, 50) ?: 10
            val changes =
                appsRepository
                    .getAppChangeLogs()
                    .first()
                    .filter { entry -> entry.oldSdk != null && entry.oldSdk != entry.newSdk }
                    .take(limit)
                    .map { entry ->
                        SdkChange(
                            packageName = entry.packageName,
                            appName = entry.appName,
                            oldTargetSdk = entry.oldSdk,
                            newTargetSdk = entry.newSdk,
                            timestamp = entry.timestamp,
                        )
                    }

            RecentSdkChangesResult(changes = changes)
        }

    /** Count tracked installed apps grouped by their target Android API level. */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun getSdkDistribution(): SdkDistribution =
        withContext(Dispatchers.IO) {
            val (distribution, apps) =
                AnalyticsLogic.sdkDistribution(
                    appsRepository.getAllAppsAsAppVersions(),
                    AppFilter.ALL_APPS,
                )
            SdkDistribution(
                totalApps = apps.size,
                entries =
                    distribution.map {
                        SdkDistributionEntry(it.sdkVersion, it.sdkVersion.apiToVersion(), it.appCount)
                    },
            )
        }

    /** Return a launch action the user can use to open an installed app’s details in SDK Monitor. */
    @AppFunctionDeclaration(isDescribedByKDoc = true)
    suspend fun openAppDetails(openAppDetailsParams: OpenAppDetailsParams): PendingIntent =
        withContext(Dispatchers.IO) {
            val packageName = openAppDetailsParams.packageName.trim()
            if (packageName.isEmpty()) {
                throw AppFunctionInvalidArgumentException("packageName must not be empty")
            }

            if (appManager.getAppDetails(packageName) == null) {
                throw AppFunctionElementNotFoundException("No installed app with package \"$packageName\"")
            }

            MainActivity.appDetailsPendingIntent(applicationContext, packageName)
        }

    private suspend fun toAppTargetSdk(appVersion: AppVersion): AppTargetSdk {
        val details = appManager.getAppDetails(appVersion.packageName)
        val targetSdk = details?.targetSdk ?: appVersion.sdkVersion
        return AppTargetSdk(
            packageName = appVersion.packageName,
            appName = appVersion.title,
            targetSdk = targetSdk,
            androidVersion = targetSdk.apiToVersion(),
            minSdk = details?.minSdk ?: 0,
        )
    }

    private suspend fun resolveApp(query: String): AppVersion? {
        val apps = appsRepository.getAllAppsAsAppVersions()
        return apps.firstOrNull { it.packageName.equals(query, ignoreCase = true) }
            ?: apps.firstOrNull { it.title.equals(query, ignoreCase = true) }
            ?: apps.firstOrNull { appMatchesQuery(it, query) }
    }

    private fun appMatchesQuery(
        app: AppVersion,
        query: String,
    ): Boolean {
        val normalizedQuery = StringNormalize.normalize(query)
        return normalizedQuery.isNotEmpty() &&
            (
                StringNormalize.normalize(app.packageName).contains(normalizedQuery) ||
                    StringNormalize.normalize(app.title).contains(normalizedQuery)
            )
    }
}
