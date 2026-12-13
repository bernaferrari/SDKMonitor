package com.bernaferrari.sdkmonitor.data.source.local

import androidx.room3.Dao
import androidx.room3.Embedded
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.Query
import com.bernaferrari.sdkmonitor.data.RestoredVersion
import com.bernaferrari.sdkmonitor.data.Version
import kotlinx.coroutines.flow.Flow

data class HistoryRow(
    @Embedded val version: Version,
    val restored: Boolean,
)

private const val HISTORY_ROWS = """SELECT v.versionId, v.version, v.packageName, v.versionName, v.lastUpdateTime, v.targetSdk, 0 AS restored FROM versions AS v
 UNION ALL SELECT r.versionId, r.version, r.packageName, r.versionName, r.lastUpdateTime, r.targetSdk, 1 AS restored FROM restored_versions AS r
 WHERE NOT EXISTS (SELECT 1 FROM versions AS v WHERE v.packageName=r.packageName AND v.lastUpdateTime=r.lastUpdateTime AND v.version=r.version AND v.versionName=r.versionName AND v.targetSdk=r.targetSdk)"""

@Dao
interface VersionsDao {
    @Query("SELECT targetSdk FROM versions WHERE packageName = :packageName ORDER BY lastUpdateTime DESC, versionId DESC LIMIT 1")
    suspend fun getLastTargetSDK(packageName: String): Int?

    @Query("SELECT * FROM versions WHERE packageName = :packageName ORDER BY lastUpdateTime DESC, versionId DESC LIMIT 1")
    suspend fun getLastValue(packageName: String): Version?

    @Query("SELECT * FROM ($HISTORY_ROWS) WHERE packageName=:packageName ORDER BY lastUpdateTime DESC, restored ASC, versionId DESC")
    suspend fun getAllValues(packageName: String): List<HistoryRow>

    @Query("SELECT * FROM ($HISTORY_ROWS) WHERE packageName=:packageName ORDER BY lastUpdateTime DESC, restored ASC, versionId DESC")
    fun getAllValuesFlow(packageName: String): Flow<List<HistoryRow>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVersion(version: Version)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertVersions(versions: List<Version>)

    @Query("DELETE FROM versions WHERE packageName = :packageName")
    suspend fun deleteAllVersionsForApp(packageName: String)

    @Query(
        "SELECT t2.* FROM ( SELECT * FROM versions GROUP BY packageName HAVING COUNT(*) > 1 ) T1 JOIN versions T2 ON T1.packageName = T2.packageName ORDER BY lastUpdateTime DESC",
    )
    fun getAllChangesFlow(): Flow<List<Version>>

    @Query(
        "SELECT COUNT(*) FROM ( SELECT * FROM versions GROUP BY packageName HAVING COUNT(*) > 1 ) T1 JOIN versions T2 ON T1.packageName = T2.packageName",
    )
    suspend fun countNumberOfChanges(): Int

    @Query("DELETE FROM versions WHERE packageName = :packageName")
    suspend fun deleteVersionsForPackage(packageName: String)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRestoredVersions(versions: List<RestoredVersion>)

    @Query("DELETE FROM restored_versions")
    suspend fun deleteAllRestoredVersions()

    @Query("DELETE FROM restored_versions WHERE packageName = :packageName")
    suspend fun deleteRestoredVersionsForApp(packageName: String)

    @Query("DELETE FROM versions")
    suspend fun deleteAllVersions()

    @Query("SELECT * FROM ($HISTORY_ROWS) ORDER BY lastUpdateTime DESC, restored ASC, versionId DESC")
    suspend fun getAllVersionsSync(): List<HistoryRow>

    @Query("SELECT * FROM ($HISTORY_ROWS) ORDER BY lastUpdateTime DESC, restored ASC, versionId DESC")
    fun getAllVersionsFlow(): Flow<List<HistoryRow>>
}
