package com.bernaferrari.sdkmonitor

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.bernaferrari.sdkmonitor.core.AppManager
import com.bernaferrari.sdkmonitor.core.NotificationManager
import com.bernaferrari.sdkmonitor.data.repository.PreferencesRepositoryImpl
import com.bernaferrari.sdkmonitor.data.repository.RoomAppsRepository
import com.bernaferrari.sdkmonitor.data.source.local.AppDatabase
import com.bernaferrari.sdkmonitor.data.source.local.configureAppDatabase
import com.bernaferrari.sdkmonitor.domain.AppVersion
import com.bernaferrari.sdkmonitor.domain.TrackedApp
import com.bernaferrari.sdkmonitor.domain.TrackedVersion
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import com.bernaferrari.sdkmonitor.ui.main.MainViewModel
import com.bernaferrari.sdkmonitor.ui.state.MainUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.io.IOException

class MainViewModelRegressionTest {
    @Test
    fun upstreamFailureCanBeRetriedIntoSuccess() =
        runBlocking<Unit> {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val database =
                Room
                    .inMemoryDatabaseBuilder<AppDatabase>(context)
                    .configureAppDatabase(BundledSQLiteDriver())
            val repository = RoomAppsRepository(database)
            val pkg = context.packageManager.getPackageInfo(context.packageName, 0)
            val info = pkg.applicationInfo ?: error("Missing application info")
            val title =
                context.packageManager
                    .getApplicationLabel(info)
                    .toString()
                    .trim()
            repository.applyPackageChanges(
                listOf(TrackedApp(pkg.packageName, title, 0, isFromPlayStore = true)),
                listOf(
                    TrackedVersion(
                        versionCode = pkg.longVersionCode,
                        packageName = pkg.packageName,
                        versionName = pkg.versionName.orEmpty(),
                        lastUpdateTime = pkg.lastUpdateTime,
                        targetSdk = info.targetSdkVersion,
                    ),
                ),
                emptyList(),
            )

            var attempts = 0
            val failingRepository =
                object : AppsRepository by repository {
                    override fun getAppsWithVersions(): Flow<List<AppVersion>> =
                        flow {
                            if (attempts++ == 0) throw IOException("Read failed")
                            emitAll(repository.getAppsWithVersions())
                        }
                }
            val directory = File(context.cacheDir, "mainviewmodel-regression-${System.nanoTime()}")
            directory.mkdirs()
            val dataStoreScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            val preferences =
                PreferencesRepositoryImpl(
                    PreferenceDataStoreFactory.create(scope = dataStoreScope) {
                        directory.resolve("settings.preferences_pb")
                    },
                )
            val manager = AppManager(context, repository, NotificationManager(context))
            val viewModel = withContext(Dispatchers.Main) { MainViewModel(failingRepository, preferences, manager) }
            try {
                withTimeout(15_000) {
                    viewModel.uiState.first { it is MainUiState.Error }
                }

                withContext(Dispatchers.Main) { viewModel.retryLoadApps() }

                val success =
                    withTimeout(15_000) {
                        viewModel.uiState.first {
                            it is MainUiState.Success && it.apps.any { app -> app.packageName == pkg.packageName }
                        }
                    } as MainUiState.Success
                assertTrue(success.apps.any { it.packageName == pkg.packageName && it.title == title })
            } finally {
                viewModel.viewModelScope.cancel()
                dataStoreScope.cancel()
                database.close()
                directory.deleteRecursively()
            }
        }
}
