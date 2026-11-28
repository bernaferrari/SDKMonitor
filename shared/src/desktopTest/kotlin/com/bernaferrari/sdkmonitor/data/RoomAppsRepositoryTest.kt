package com.bernaferrari.sdkmonitor.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.bernaferrari.sdkmonitor.data.repository.RoomAppsRepository
import com.bernaferrari.sdkmonitor.data.source.local.AppDatabase
import com.bernaferrari.sdkmonitor.data.source.local.configureAppDatabase
import com.bernaferrari.sdkmonitor.domain.TrackedApp
import com.bernaferrari.sdkmonitor.domain.TrackedVersion
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFails
import kotlin.test.assertTrue

class RoomAppsRepositoryTest {
    private val driver = BundledSQLiteDriver()
    private val app = TrackedApp("com.example", "Example", 0, true)

    @Test
    fun versionOnlyWriteInvalidatesAppListAndAppUpsertPreservesHistory() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder<AppDatabase>().configureAppDatabase(driver)
            try {
                val repository = RoomAppsRepository(database)
                repository.applyPackageChanges(listOf(app), listOf(version(34, 100)), emptyList())
                val observedInitialVersion = CompletableDeferred<Unit>()
                val update =
                    async {
                        withTimeout(10_000) {
                            repository
                                .getAppsWithVersions()
                                .onEach { apps ->
                                    if (apps.single().sdkVersion == 34) observedInitialVersion.complete(Unit)
                                }.first { apps -> apps.single().sdkVersion == 35 }
                        }
                    }
                withTimeout(10_000) { observedInitialVersion.await() }
                repository.applyPackageChanges(emptyList(), listOf(version(35, 200)), emptyList())
                assertEquals(35, update.await().single().sdkVersion)
                repository.insertApp(app.copy(title = "Renamed"))
                assertEquals("Renamed", repository.getAllAppsAsAppVersions().single().title)
                assertEquals(listOf(35, 34), repository.getAppVersions(app.packageName).map { it.targetSdk })
                assertEquals(
                    2,
                    repository
                        .getAppVersions(app.packageName)
                        .map { it.versionId }
                        .toSet()
                        .size,
                )

                assertFails {
                    repository.applyPackageChanges(
                        listOf(app.copy(title = "Rolled back")),
                        listOf(version(36, 300).copy(packageName = "missing")),
                        emptyList(),
                    )
                }
                assertEquals("Renamed", repository.getApp(app.packageName)?.title)
                repository.applyPackageChanges(emptyList(), emptyList(), listOf(app.packageName))
                assertTrue(repository.getAppVersions(app.packageName).isEmpty())
            } finally {
                database.close()
            }
        }

    @Test
    fun migrationPreservesLegacyIdsAndAllowsNewRows() =
        runBlocking {
            val directory = Files.createTempDirectory("sdkmonitor-migration").toFile()
            val file = directory.resolve("legacy.db")
            try {
                driver.open(file.absolutePath).use { connection ->
                    connection.execSQL(
                        "CREATE TABLE apps (packageName TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, backgroundColor INTEGER NOT NULL, isFromPlayStore INTEGER NOT NULL)",
                    )
                    connection.execSQL("CREATE UNIQUE INDEX index_apps_packageName ON apps(packageName)")
                    connection.execSQL(
                        "CREATE TABLE versions (versionId INTEGER NOT NULL PRIMARY KEY, version INTEGER NOT NULL, packageName TEXT NOT NULL, versionName TEXT NOT NULL, lastUpdateTime INTEGER NOT NULL, targetSdk INTEGER NOT NULL, FOREIGN KEY(packageName) REFERENCES apps(packageName) ON DELETE CASCADE)",
                    )
                    connection.execSQL("CREATE UNIQUE INDEX index_versions_packageName_versionId ON versions(packageName, versionId)")
                    connection.execSQL("INSERT INTO apps VALUES ('com.example', 'Example', 0, 1)")
                    connection.execSQL("INSERT INTO versions VALUES (-2, 1, 'com.example', '1', 100, 34)")
                    connection.execSQL("INSERT INTO versions VALUES (7, 2, 'com.example', '2', 200, 35)")
                    connection.execSQL("PRAGMA user_version = 1")
                }
                val database = Room.databaseBuilder<AppDatabase>(file.absolutePath).configureAppDatabase(driver)
                try {
                    val repository = RoomAppsRepository(database)
                    assertEquals(listOf(7L, -2L), repository.getAppVersions(app.packageName).map { it.versionId })
                    repository.insertVersion(version(36, 300))
                    assertEquals(listOf(8L, 7L, -2L), repository.getAppVersions(app.packageName).map { it.versionId })
                } finally {
                    database.close()
                }
            } finally {
                directory.deleteRecursively()
            }
        }

    private fun version(
        sdk: Int,
        time: Long,
    ) = TrackedVersion(
        versionCode = sdk.toLong(),
        packageName = app.packageName,
        versionName = sdk.toString(),
        lastUpdateTime = time,
        targetSdk = sdk,
    )
}
