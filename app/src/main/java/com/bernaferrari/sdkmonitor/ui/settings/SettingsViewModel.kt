package com.bernaferrari.sdkmonitor.ui.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.bernaferrari.sdkmonitor.core.SyncScheduler
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.ColorStyle
import com.bernaferrari.sdkmonitor.domain.LocalTimeUnit
import com.bernaferrari.sdkmonitor.domain.SettingsPreferences
import com.bernaferrari.sdkmonitor.domain.ThemeMode
import com.bernaferrari.sdkmonitor.domain.ThemePalette
import com.bernaferrari.sdkmonitor.domain.logic.AnalyticsLogic
import com.bernaferrari.sdkmonitor.domain.logic.SyncInterval
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import com.bernaferrari.sdkmonitor.domain.repository.PreferencesRepository
import com.bernaferrari.sdkmonitor.ui.state.SettingsUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Enhanced Settings ViewModel with granular state management
 * Each preference update is handled independently with proper loading states
 */
@org.koin.core.annotation.KoinViewModel
class SettingsViewModel(
    private val preferencesRepository: PreferencesRepository,
    private val appsRepository: AppsRepository,
    private val syncScheduler: SyncScheduler,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            combine(preferencesRepository.getUserPreferences(), appsRepository.getAppsWithVersions()) { prefs, apps ->
                val (interval, unit) = SyncInterval.parse(prefs.syncInterval)
                val (distribution, filteredApps) = AnalyticsLogic.sdkDistribution(apps, prefs.appFilter)
                SettingsUiState(
                    isLoading = false,
                    isAnalyticsLoading = false,
                    preferences =
                        SettingsPreferences(
                            themeMode = prefs.themeMode,
                            themePalette = prefs.themePalette,
                            colorStyle = prefs.colorStyle,
                            appFilter = prefs.appFilter,
                            backgroundSync = prefs.backgroundSync,
                            syncInterval = interval,
                            syncLocalTimeUnit = unit,
                        ),
                    sdkDistribution = distribution,
                    totalApps = filteredApps.size,
                    allAppsForSdk = filteredApps,
                )
            }.catch { e ->
                _uiState.update {
                    it.copy(isLoading = false, isAnalyticsLoading = false, errorMessage = e.message)
                }
            }.collect { state ->
                _uiState.update { state.copy(errorMessage = it.errorMessage) }
            }
        }
    }

    fun updateAppFilter(filter: AppFilter) {
        viewModelScope.launch {
            try {
                preferencesRepository.updateAppFilter(filter)
                // Analytics will auto-refresh through preference observer
            } catch (e: Exception) {
                _uiState.value =
                    _uiState.value.copy(
                        errorMessage = "Failed to update app filter: ${e.message}",
                    )
            }
        }
    }

    fun updateThemeMode(themeMode: ThemeMode) {
        viewModelScope.launch {
            try {
                preferencesRepository.updateThemeMode(themeMode)
            } catch (e: Exception) {
                _uiState.value =
                    _uiState.value.copy(
//                    hasError = true,
                        errorMessage = "Failed to update theme: ${e.message}",
                    )
            }
        }
    }

    fun updateColorStyle(colorStyle: ColorStyle) {
        viewModelScope.launch { preferencesRepository.updateColorStyle(colorStyle) }
    }

    fun updateThemePalette(themePalette: ThemePalette) {
        viewModelScope.launch {
            try {
                preferencesRepository.updateThemePalette(themePalette)
            } catch (e: Exception) {
                _uiState.value =
                    _uiState.value.copy(
                        errorMessage = "Failed to update theme color: ${e.message}",
                    )
            }
        }
    }

    fun saveSyncSettings(
        enabled: Boolean,
        interval: String,
        unit: LocalTimeUnit,
    ) {
        viewModelScope.launch {
            try {
                syncScheduler.saveSettings(enabled, SyncInterval.format(interval, unit))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Logger.e(throwable = e) { "Failed to save background sync settings" }
                _uiState.update { it.copy(errorMessage = e.message) }
            }
        }
    }

    /**
     * Clear error state
     */
    fun clearError() {
        _uiState.value = _uiState.value.copy(errorMessage = null)
    }

    /**
     * Export all app and version data to CSV
     * Returns the created file for the UI to handle sharing
     */
    suspend fun exportDataToCsv(context: Context): File? =
        try {
            withContext(Dispatchers.IO) {
                val versions = appsRepository.getAllVersions()

                val timestamp = SimpleDateFormat("yyyy-MM-dd_HH-mm", Locale.getDefault()).format(Date())
                val fileName = "SDK_Monitor_Export_$timestamp.csv"

                val file = File(context.getExternalFilesDir(null), fileName)

                file.bufferedWriter().use { writer ->
                    // Write header with export info
                    writer.write("# SDK Monitor Data Export\n")
                    writer.write(
                        "# Generated on: ${
                            SimpleDateFormat(
                                "yyyy-MM-dd HH:mm:ss",
                                Locale.getDefault(),
                            ).format(Date())
                        }\n",
                    )
                    writer.write("# Total Versions: ${versions.size}\n")
                    writer.write("#\n")

                    // Write CSV header
                    writer.write("packageName,versionId,version,versionName,lastUpdateTime,targetSdk\n")

                    // Write versions data
                    versions.forEach { version ->
                        writer.write(
                            "${version.packageName},${version.versionId},${version.versionCode},\"${
                                version.versionName.replace(
                                    "\"",
                                    "\"\"",
                                )
                            }\",${version.lastUpdateTime},${version.targetSdk}\n",
                        )
                    }
                }

                file
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            _uiState.value =
                _uiState.value.copy(
                    errorMessage = "Failed to export data: ${e.message}",
                )
            null
        }
}
