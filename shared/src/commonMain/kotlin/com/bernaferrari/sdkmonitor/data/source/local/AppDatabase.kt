package com.bernaferrari.sdkmonitor.data.source.local

import androidx.room3.ConstructedBy
import androidx.room3.Database
import androidx.room3.RoomDatabase
import androidx.room3.RoomDatabaseConstructor
import androidx.room3.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.SQLiteDriver
import androidx.sqlite.execSQL
import com.bernaferrari.sdkmonitor.data.App
import com.bernaferrari.sdkmonitor.data.RestoredVersion
import com.bernaferrari.sdkmonitor.data.Version
import kotlinx.coroutines.Dispatchers

/**
 * Room 3 database in [commonMain] — entities/DAOs/DB definition are fully multiplatform.
 * Platform code only supplies [androidx.room3.Room.databaseBuilder] + [SQLiteDriver].
 */
@Database(entities = [App::class, Version::class, RestoredVersion::class], version = 3, exportSchema = true)
@ConstructedBy(AppDatabaseConstructor::class)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appsDao(): AppsDao

    abstract fun versionsDao(): VersionsDao
}

@Suppress("NO_ACTUAL_FOR_EXPECT")
expect object AppDatabaseConstructor : RoomDatabaseConstructor<AppDatabase> {
    override fun initialize(): AppDatabase
}

/** Shared builder finish: driver + coroutine context (works on JVM/Android/wasmJs). */
fun RoomDatabase.Builder<AppDatabase>.configureAppDatabase(driver: SQLiteDriver): AppDatabase =
    this
        .addMigrations(Migration1To2, Migration2To3)
        .setDriver(driver)
        .setQueryCoroutineContext(Dispatchers.Default)
        .build()

internal object Migration1To2 : Migration(1, 2) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            """
            CREATE TABLE versions_new (
                versionId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                version INTEGER NOT NULL,
                packageName TEXT NOT NULL,
                versionName TEXT NOT NULL,
                lastUpdateTime INTEGER NOT NULL,
                targetSdk INTEGER NOT NULL,
                FOREIGN KEY(packageName) REFERENCES apps(packageName) ON DELETE CASCADE
            )
            """.trimIndent(),
        )
        connection.execSQL("INSERT INTO versions_new SELECT * FROM versions")
        connection.execSQL("DROP TABLE versions")
        connection.execSQL("ALTER TABLE versions_new RENAME TO versions")
        connection.execSQL(
            "CREATE INDEX index_versions_packageName_lastUpdateTime_versionId ON versions(packageName, lastUpdateTime, versionId)",
        )
    }
}

internal object Migration2To3 : Migration(2, 3) {
    override suspend fun migrate(connection: SQLiteConnection) {
        connection.execSQL(
            "CREATE TABLE IF NOT EXISTS restored_versions (versionId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, version INTEGER NOT NULL, packageName TEXT NOT NULL, versionName TEXT NOT NULL, lastUpdateTime INTEGER NOT NULL, targetSdk INTEGER NOT NULL)",
        )
        connection.execSQL(
            "CREATE UNIQUE INDEX IF NOT EXISTS index_restored_versions_packageName_lastUpdateTime_version_versionName_targetSdk ON restored_versions(packageName,lastUpdateTime,version,versionName,targetSdk)",
        )
    }
}
