package com.bernaferrari.sdkmonitor

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.bernaferrari.sdkmonitor.core.AppManager
import com.bernaferrari.sdkmonitor.core.NotificationManager
import com.bernaferrari.sdkmonitor.data.repository.RoomAppsRepository
import com.bernaferrari.sdkmonitor.data.source.local.AppDatabase
import com.bernaferrari.sdkmonitor.data.source.local.configureAppDatabase
import com.bernaferrari.sdkmonitor.domain.TrackedApp
import com.bernaferrari.sdkmonitor.domain.TrackedVersion
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PackageSyncRegressionTest {
    private fun fixture(): Triple<AppDatabase, RoomAppsRepository, AppManager> {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val database =
            Room
                .inMemoryDatabaseBuilder<AppDatabase>(context)
                .configureAppDatabase(BundledSQLiteDriver())
        val repository = RoomAppsRepository(database)
        return Triple(database, repository, AppManager(context, repository, NotificationManager(context)))
    }

    @Test
    fun packageResyncWithSameTargetButDifferentBuildCreatesExactlyOneNewRecord() =
        runBlocking<Unit> {
            val (database, repository, manager) = fixture()
            try {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                val pkg = context.packageManager.getPackageInfo(context.packageName, 0)
                val info = pkg.applicationInfo ?: error("Missing application info")
                val staleCode = pkg.longVersionCode + 1
                val staleVersion =
                    TrackedVersion(
                        versionCode = staleCode,
                        packageName = pkg.packageName,
                        versionName = "stale-seed",
                        lastUpdateTime = pkg.lastUpdateTime - 60_000L,
                        targetSdk = info.targetSdkVersion,
                    )
                repository.applyPackageChanges(
                    listOf(TrackedApp(pkg.packageName, "Stale seeded title", 0, isFromPlayStore = true)),
                    listOf(staleVersion),
                    emptyList(),
                )

                manager.syncPackage(pkg.packageName)

                assertEquals(
                    listOf(pkg.longVersionCode, staleCode),
                    repository.getAppVersions(pkg.packageName).map { it.versionCode },
                )
                val latest = repository.getAllAppsAsAppVersions().single { it.packageName == pkg.packageName }
                val realTitle =
                    context.packageManager
                        .getApplicationLabel(info)
                        .toString()
                        .trim()
                assertEquals(realTitle, latest.title)
                assertTrue(repository.buildChangeLogs().isEmpty())

                manager.syncPackage(pkg.packageName)
                assertEquals(2, repository.getAppVersions(pkg.packageName).size)
            } finally {
                database.close()
            }
        }

    @Test
    fun fullScanWithSameTargetAndNameButDifferentCodeDoesNotCreateSdkLogOrRepeatRows() =
        runBlocking<Unit> {
            val (database, repository, manager) = fixture()
            try {
                val context = InstrumentationRegistry.getInstrumentation().targetContext
                val pkg = context.packageManager.getPackageInfo(context.packageName, 0)
                val info = pkg.applicationInfo ?: error("Missing application info")
                val realTitle =
                    context.packageManager
                        .getApplicationLabel(info)
                        .toString()
                        .trim()
                val staleCode = pkg.longVersionCode + 1
                repository.applyPackageChanges(
                    listOf(TrackedApp(pkg.packageName, realTitle, 0, isFromPlayStore = true)),
                    listOf(
                        TrackedVersion(
                            versionCode = staleCode,
                            packageName = pkg.packageName,
                            versionName = pkg.versionName.orEmpty(),
                            lastUpdateTime = pkg.lastUpdateTime - 60_000L,
                            targetSdk = info.targetSdkVersion,
                        ),
                    ),
                    emptyList(),
                )

                manager.syncAllApps()

                val versions = repository.getAppVersions(pkg.packageName)
                assertEquals(pkg.longVersionCode, versions.first().versionCode)
                assertTrue(repository.buildChangeLogs().isEmpty())
                val rowCount = repository.getAllVersions().size

                manager.syncAllApps()
                assertEquals(rowCount, repository.getAllVersions().size)
            } finally {
                database.close()
            }
        }
}
