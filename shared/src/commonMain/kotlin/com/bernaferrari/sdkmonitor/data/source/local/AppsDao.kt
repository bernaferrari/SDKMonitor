package com.bernaferrari.sdkmonitor.data.source.local

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Query
import androidx.room3.Upsert
import com.bernaferrari.sdkmonitor.data.App
import com.bernaferrari.sdkmonitor.data.Version
import kotlinx.coroutines.flow.Flow

@Dao
interface AppsDao {
    @Query(APPS_WITH_LATEST_VERSION)
    suspend fun getAppsWithLatestVersions(): List<AppWithLatestVersion>

    @Query(APPS_WITH_LATEST_VERSION)
    fun observeAppsWithLatestVersions(): Flow<List<AppWithLatestVersion>>

    @Query("DELETE FROM apps WHERE packageName IN (:packageNames)")
    suspend fun deleteApps(packageNames: List<String>)

    @Query("SELECT * FROM apps WHERE (isFromPlayStore = :hasKnownOrigin) ORDER BY title COLLATE NOCASE ASC")
    fun getAppsListFlowFiltered(hasKnownOrigin: Boolean): Flow<List<App>>

    @Query("SELECT * FROM apps ORDER BY title COLLATE NOCASE ASC")
    fun getAppsListFlow(): Flow<List<App>>

    @Query("SELECT * FROM apps")
    suspend fun getAppsList(): List<App>

    @Query("SELECT packageName FROM apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppString(packageName: String): String?

    @Query("SELECT * FROM apps WHERE packageName = :packageName LIMIT 1")
    suspend fun getApp(packageName: String): App?

    @Query("SELECT * FROM apps WHERE packageName = :packageName LIMIT 1")
    fun getAppFlow(packageName: String): Flow<App?>

    @Upsert
    suspend fun insertApp(app: App)

    @Upsert
    suspend fun insertApps(apps: List<App>)

    @Query("DELETE FROM apps WHERE packageName = :packageName")
    suspend fun deleteApp(packageName: String)

    @Query("DELETE FROM apps")
    suspend fun deleteAllApps()

    @Query("SELECT COUNT(*) FROM apps")
    suspend fun getAppsCount(): Int
}

data class AppWithLatestVersion(
    @Embedded val app: App,
    @Embedded(prefix = "latest_") val version: Version?,
)

private const val APPS_WITH_LATEST_VERSION = """
    SELECT apps.*, latest.versionId AS latest_versionId, latest.version AS latest_version,
        latest.packageName AS latest_packageName, latest.versionName AS latest_versionName,
        latest.lastUpdateTime AS latest_lastUpdateTime, latest.targetSdk AS latest_targetSdk
    FROM apps
    LEFT JOIN versions AS latest ON latest.versionId = (
        SELECT versionId FROM versions
        WHERE packageName = apps.packageName
        ORDER BY lastUpdateTime DESC, versionId DESC LIMIT 1
    )
    ORDER BY title COLLATE NOCASE
"""
