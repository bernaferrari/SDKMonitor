package com.bernaferrari.sdkmonitor.data

import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import com.bernaferrari.sdkmonitor.data.repository.RoomAppsRepository
import com.bernaferrari.sdkmonitor.data.source.local.AppDatabase
import com.bernaferrari.sdkmonitor.data.source.local.configureAppDatabase
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.TrackedApp
import com.bernaferrari.sdkmonitor.domain.TrackedVersion
import com.bernaferrari.sdkmonitor.domain.logic.HistoryCsv
import com.bernaferrari.sdkmonitor.domain.logic.HistoryRestoreController
import com.bernaferrari.sdkmonitor.domain.logic.HistoryRestoreState
import com.bernaferrari.sdkmonitor.domain.logic.RestoreError
import com.bernaferrari.sdkmonitor.domain.logic.RestoreSummary
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.IOException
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
                    repository.restoreHistory(listOf(version(30, 50).copy(packageName = "com.archive")))
                    assertEquals(1, repository.getAllVersions().count { it.packageName == "com.archive" && it.restored })
                } finally {
                    database.close()
                }
            } finally {
                directory.deleteRecursively()
            }
        }

    @Test
    fun restoreMergesHistoryIdempotentlyWithoutChangingInventory() =
        runBlocking {
            val sourceDatabase = Room.inMemoryDatabaseBuilder<AppDatabase>().configureAppDatabase(driver)
            val targetDatabase = Room.inMemoryDatabaseBuilder<AppDatabase>().configureAppDatabase(driver)
            try {
                val sourceRepository = RoomAppsRepository(sourceDatabase)
                val targetRepository = RoomAppsRepository(targetDatabase)
                val absentApp = app.copy(packageName = "com.absent")
                sourceRepository.applyPackageChanges(
                    listOf(app, absentApp),
                    listOf(
                        version(34, 100),
                        version(36, 200),
                        version(35, 150).copy(packageName = "com.absent"),
                    ),
                    emptyList(),
                )
                targetRepository.applyPackageChanges(listOf(app), listOf(version(34, 100)), emptyList())

                val export = StringBuilder()
                HistoryCsv.write(sourceRepository.getAllVersions(), "test", export)
                val exportedRows = HistoryCsv.parse(export.toString())
                // Legacy files can contain ids which collide across packages; only their relative order matters.
                val rows = exportedRows.map { it.copy(versionId = 99) } + exportedRows.first { it.packageName == "com.absent" }

                val initialHistory = CompletableDeferred<Unit>()
                val historyUpdate =
                    async {
                        withTimeout(10_000) {
                            targetRepository
                                .getAppVersionHistory(app.packageName)
                                .onEach { if (it.size == 1) initialHistory.complete(Unit) }
                                .first { it.size == 2 }
                        }
                    }
                val initialLog = CompletableDeferred<Unit>()
                val logUpdate =
                    async {
                        withTimeout(10_000) {
                            targetRepository
                                .getAppChangeLogs(AppFilter.ALL_APPS)
                                .onEach { if (it.isEmpty()) initialLog.complete(Unit) }
                                .first { it.isNotEmpty() }
                        }
                    }
                withTimeout(10_000) {
                    initialHistory.await()
                    initialLog.await()
                }

                assertEquals(
                    RestoreSummary(2, 2),
                    targetRepository.previewHistory(rows),
                )
                assertEquals(1, targetRepository.getAppVersions(app.packageName).size)
                assertEquals(
                    RestoreSummary(2, 2),
                    targetRepository.restoreHistory(rows),
                )

                assertEquals(2, historyUpdate.await().size)
                assertTrue(logUpdate.await().single().restored)
                assertEquals(listOf(36, 34), targetRepository.getAppVersions(app.packageName).map { it.targetSdk })
                assertEquals(34, targetRepository.getLastVersion(app.packageName)?.targetSdk)
                assertEquals(null, targetRepository.getLastVersion("com.absent"))
                assertEquals(listOf(app.packageName), targetRepository.getAllApps().map { it.packageName })
                assertEquals(listOf(app.packageName), targetRepository.getTrackedPackages().map { it.first.packageName })
                assertEquals(34, targetRepository.getAllAppsAsAppVersions().single().sdkVersion)
                assertEquals(3, targetRepository.getAllVersions().size)
                assertEquals(2, targetRepository.getAllVersions().count { it.restored })

                val reexport = StringBuilder()
                HistoryCsv.write(targetRepository.getAllVersions(), "again", reexport)
                assertEquals(3, HistoryCsv.parse(reexport.toString()).size)
                assertEquals(
                    RestoreSummary(0, 4),
                    targetRepository.restoreHistory(rows),
                )
                targetRepository.insertVersion(version(36, 200))
                assertEquals(3, targetRepository.getAllVersions().size)
            } finally {
                sourceDatabase.close()
                targetDatabase.close()
            }
        }

    @Test
    fun restoreRecountsRowsInsertedBetweenPreviewAndConfirm() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder<AppDatabase>().configureAppDatabase(driver)
            try {
                val repository = RoomAppsRepository(database)
                repository.applyPackageChanges(listOf(app), listOf(version(34, 100)), emptyList())
                val newer = version(36, 200)
                val absent = version(35, 150).copy(packageName = "com.absent")
                val rows = listOf(newer, absent)
                assertEquals(
                    RestoreSummary(2, 0),
                    repository.previewHistory(rows),
                )
                repository.insertVersion(newer)
                assertEquals(
                    RestoreSummary(1, 1),
                    repository.restoreHistory(rows),
                )
                assertEquals(36, repository.getLastVersion(app.packageName)?.targetSdk)
                assertEquals(null, repository.getLastVersion("com.absent"))
                assertEquals(3, repository.getAllVersions().size)
            } finally {
                database.close()
            }
        }

    @Test
    fun migrationFromV2PreservesDataAndAddsArchive() =
        runBlocking {
            val directory = Files.createTempDirectory("sdkmonitor-migration-v2").toFile()
            val file = directory.resolve("v2.db")
            try {
                driver.open(file.absolutePath).use { connection ->
                    connection.execSQL(
                        "CREATE TABLE apps (packageName TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, backgroundColor INTEGER NOT NULL, isFromPlayStore INTEGER NOT NULL)",
                    )
                    connection.execSQL("CREATE UNIQUE INDEX index_apps_packageName ON apps(packageName)")
                    connection.execSQL(
                        "CREATE TABLE versions (versionId INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, version INTEGER NOT NULL, packageName TEXT NOT NULL, versionName TEXT NOT NULL, lastUpdateTime INTEGER NOT NULL, targetSdk INTEGER NOT NULL, FOREIGN KEY(packageName) REFERENCES apps(packageName) ON DELETE CASCADE)",
                    )
                    connection.execSQL(
                        "CREATE INDEX index_versions_packageName_lastUpdateTime_versionId ON versions(packageName, lastUpdateTime, versionId)",
                    )
                    connection.execSQL("INSERT INTO apps VALUES ('com.example', 'Example', 0, 1)")
                    connection.execSQL(
                        "INSERT INTO versions(version,packageName,versionName,lastUpdateTime,targetSdk) VALUES (2,'com.example','2',200,35)",
                    )
                    connection.execSQL("PRAGMA user_version = 2")
                }
                val database = Room.databaseBuilder<AppDatabase>(file.absolutePath).configureAppDatabase(driver)
                try {
                    val repository = RoomAppsRepository(database)
                    assertEquals(listOf(35), repository.getAppVersions(app.packageName).map { it.targetSdk })
                    repository.restoreHistory(listOf(version(30, 50).copy(packageName = "com.archive")))
                    assertEquals(1, repository.getAllVersions().count { it.restored })
                } finally {
                    database.close()
                }
            } finally {
                directory.deleteRecursively()
            }
        }

    @Test
    fun restoreControllerCancelDoesNotWriteAndConfirmWrites() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder<AppDatabase>().configureAppDatabase(driver)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            try {
                val repository = RoomAppsRepository(database)
                val controller = HistoryRestoreController(scope, repository, Dispatchers.Unconfined)
                val row = version(36, 200)

                controller.preview { listOf(row) }
                assertEquals(
                    HistoryRestoreState.Preview(RestoreSummary(1, 0)),
                    withTimeout(5000) { controller.state.first { it is HistoryRestoreState.Preview } },
                )
                controller.dismiss()
                controller.confirm()
                assertEquals(HistoryRestoreState.Idle, controller.state.value)
                assertEquals(emptyList(), repository.getAllVersions())

                controller.preview { listOf(row) }
                withTimeout(5000) { controller.state.first { it is HistoryRestoreState.Preview } }
                controller.confirm()
                assertEquals(
                    HistoryRestoreState.Done(RestoreSummary(1, 0)),
                    withTimeout(5000) { controller.state.first { it is HistoryRestoreState.Done } },
                )
                assertEquals(1, repository.getAllVersions().size)
            } finally {
                scope.cancel()
                database.close()
            }
        }

    @Test
    fun restoreControllerCancelWhileReadingCannotReplaceNextPreview() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder<AppDatabase>().configureAppDatabase(driver)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            try {
                val repository = RoomAppsRepository(database)
                val controller = HistoryRestoreController(scope, repository, Dispatchers.Unconfined)
                val row = version(36, 200)
                val readerStarted = CompletableDeferred<Unit>()
                val releaseReader = CompletableDeferred<Unit>()

                controller.preview {
                    readerStarted.complete(Unit)
                    withContext(NonCancellable) { releaseReader.await() }
                    throw IOException("late read failure")
                }
                withTimeout(5000) { readerStarted.await() }
                controller.dismiss()

                controller.preview { listOf(row) }
                assertEquals(
                    HistoryRestoreState.Preview(RestoreSummary(1, 0)),
                    withTimeout(5000) { controller.state.first { it is HistoryRestoreState.Preview } },
                )

                releaseReader.complete(Unit)
                scope.coroutineContext[Job]!!
                    .children
                    .toList()
                    .joinAll()
                assertEquals(HistoryRestoreState.Preview(RestoreSummary(1, 0)), controller.state.value)

                controller.confirm()
                assertEquals(
                    HistoryRestoreState.Done(RestoreSummary(1, 0)),
                    withTimeout(5000) { controller.state.first { it is HistoryRestoreState.Done } },
                )
                assertEquals(listOf(36), repository.getAllVersions().map { it.targetSdk })
                assertTrue(repository.getAllVersions().single().restored)
            } finally {
                scope.cancel()
                database.close()
            }
        }

    @Test
    fun restoreControllerMapsInvalidAndTooLargeFailures() =
        runBlocking {
            val database = Room.inMemoryDatabaseBuilder<AppDatabase>().configureAppDatabase(driver)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
            try {
                val repository = RoomAppsRepository(database)
                val controller = HistoryRestoreController(scope, repository, Dispatchers.Unconfined)

                controller.preview {
                    throw com.bernaferrari.sdkmonitor.domain.logic.HistoryCsvException
                        .Invalid("bad")
                }
                assertEquals(
                    HistoryRestoreState.Error(RestoreError.INVALID_FILE),
                    withTimeout(5000) { controller.state.first { it is HistoryRestoreState.Error } },
                )
                controller.dismiss()
                controller.preview {
                    throw com.bernaferrari.sdkmonitor.domain.logic.HistoryCsvException
                        .TooLarge("large")
                }
                assertEquals(
                    HistoryRestoreState.Error(RestoreError.TOO_LARGE),
                    withTimeout(5000) { controller.state.first { it is HistoryRestoreState.Error } },
                )
            } finally {
                scope.cancel()
                database.close()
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
