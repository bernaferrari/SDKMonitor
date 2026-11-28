package com.bernaferrari.sdkmonitor

import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.lifecycle.viewModelScope
import androidx.room3.Room
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.platform.app.InstrumentationRegistry
import com.bernaferrari.sdkmonitor.data.repository.PreferencesRepositoryImpl
import com.bernaferrari.sdkmonitor.data.repository.RoomAppsRepository
import com.bernaferrari.sdkmonitor.data.source.local.AppDatabase
import com.bernaferrari.sdkmonitor.data.source.local.configureAppDatabase
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.TrackedApp
import com.bernaferrari.sdkmonitor.domain.TrackedVersion
import com.bernaferrari.sdkmonitor.ui.logs.LogsViewModel
import com.bernaferrari.sdkmonitor.ui.state.LogsUiState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import java.io.File

class LogsViewModelTest {
    @Test
    fun reflectsVersionWritesAndFilterChanges() =
        runBlocking<Unit> {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            val database = Room.inMemoryDatabaseBuilder<AppDatabase>(context).configureAppDatabase(BundledSQLiteDriver())
            val directory = File(context.cacheDir, "logs-regression-test")
            directory.mkdirs()
            val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
            val preferences =
                PreferencesRepositoryImpl(
                    PreferenceDataStoreFactory.create(scope = scope) { directory.resolve("settings.preferences_pb") },
                )
            preferences.updateAppFilter(AppFilter.USER_APPS)
            val repository = RoomAppsRepository(database)
            val viewModel = withContext(Dispatchers.Main) { LogsViewModel(repository, preferences) }
            try {
                val app = TrackedApp("com.example", "Example", 0, true)
                val version =
                    TrackedVersion(
                        versionCode = 1,
                        packageName = app.packageName,
                        versionName = "1",
                        lastUpdateTime = 1,
                        targetSdk = 34,
                    )
                repository.applyPackageChanges(listOf(app), listOf(version), emptyList())
                withTimeout(15_000) {
                    viewModel.uiState.first { it is LogsUiState.Success && it.logs.isEmpty() }
                }

                repository.insertVersion(version.copy(versionCode = 2, lastUpdateTime = 2, targetSdk = 35))
                val updated =
                    withTimeout(15_000) {
                        viewModel.uiState.first { it is LogsUiState.Success && it.logs.size == 1 }
                    } as LogsUiState.Success
                assertEquals(35, updated.logs.single().newSdk)

                preferences.updateAppFilter(AppFilter.SYSTEM_APPS)
                withTimeout(15_000) {
                    viewModel.uiState.first { it is LogsUiState.Success && it.logs.isEmpty() }
                }
            } finally {
                viewModel.viewModelScope.cancel()
                scope.cancel()
                database.close()
                directory.deleteRecursively()
            }
        }
}

class LogsScreenTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun logsTabExposesFilter() {
        val resources = compose.activity.resources
        compose.onNodeWithText(resources.getString(R.string.logs_title)).performClick()
        val filterLabel =
            hasText(resources.getString(R.string.user_apps)) or
                hasText(resources.getString(R.string.system_apps)) or
                hasText(resources.getString(R.string.all_apps))
        compose.waitUntil(15_000) { compose.onAllNodes(filterLabel).fetchSemanticsNodes().size == 1 }
        compose.onNode(filterLabel).performClick()
        compose.onNodeWithText(resources.getString(R.string.app_filter)).assertExists()
    }
}
