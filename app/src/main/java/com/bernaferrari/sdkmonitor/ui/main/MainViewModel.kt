package com.bernaferrari.sdkmonitor.ui.main

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.bernaferrari.sdkmonitor.core.AppManager
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.AppListLogic
import com.bernaferrari.sdkmonitor.domain.SortOption
import com.bernaferrari.sdkmonitor.domain.logic.StringNormalize
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import com.bernaferrari.sdkmonitor.domain.repository.PreferencesRepository
import com.bernaferrari.sdkmonitor.ui.state.MainUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@org.koin.core.annotation.KoinViewModel
class MainViewModel(
    appsRepository: AppsRepository,
    private val preferencesRepository: PreferencesRepository,
    private val appManager: AppManager,
) : ViewModel() {
    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    private val _appFilter = MutableStateFlow(AppFilter.ALL_APPS)
    val appFilter: StateFlow<AppFilter> = _appFilter.asStateFlow()

    private val _sortOption = MutableStateFlow(SortOption.NAME)
    val sortOption: StateFlow<SortOption> = _sortOption.asStateFlow()

    private val hasLoaded = MutableStateFlow(false)
    private val syncError = MutableStateFlow<Exception?>(null)
    private val observationAttempt = MutableStateFlow(0)
    private var sync: Job? = null

    // Expose first sync state
    val isFirstSync = appManager.isFirstSync
    val syncProgress = appManager.syncProgress

    @OptIn(ExperimentalCoroutinesApi::class)
    val uiState: StateFlow<MainUiState> =
        observationAttempt
            .flatMapLatest {
                combine(
                    appsRepository.getAppsWithVersions(),
                    preferencesRepository.getUserPreferences(),
                    _searchQuery,
                    hasLoaded,
                    combine(isFirstSync, syncError, ::Pair),
                ) { apps, prefs, query, hasLoaded, (isFirstSync, syncError) ->
                    // Update filter and sort states from preferences
                    _appFilter.value = prefs.appFilter
                    _sortOption.value = if (prefs.orderBySdk) SortOption.SDK else SortOption.NAME

                    val sort = if (prefs.orderBySdk) SortOption.SDK else SortOption.NAME
                    val orderedApps =
                        AppListLogic.applyListPipeline(
                            apps = apps,
                            filter = prefs.appFilter,
                            sortOption = sort,
                            orderBySdk = prefs.orderBySdk,
                            searchQuery = query,
                            normalize = StringNormalize::normalize,
                        )
                    val searchFiltered = orderedApps

                    // Show loading only if first sync or empty and not loaded yet
                    if (syncError != null) {
                        MainUiState.Error(syncError.message ?: "Failed to sync apps", syncError)
                    } else if ((!hasLoaded && orderedApps.isEmpty()) || isFirstSync) {
                        MainUiState.Loading
                    } else {
                        MainUiState.Success(
                            apps = apps,
                            filteredApps = searchFiltered,
                            totalCount = orderedApps.size,
                        )
                    }
                }.catch { e ->
                    emit(MainUiState.Error(e.message ?: "Failed to load apps", e))
                }
            }.stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(5000),
                initialValue = MainUiState.Loading,
            )

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun updateAppFilter(filter: AppFilter) {
        savePreference { preferencesRepository.updateAppFilter(filter) }
    }

    fun updateSortOption(option: SortOption) {
        savePreference { preferencesRepository.updateOrderBySdk(option == SortOption.SDK) }
    }

    private fun savePreference(write: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                write()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                syncError.value = e
            }
        }
    }

    fun retryLoadApps() {
        observationAttempt.update { it + 1 }
        loadApps()
    }

    fun loadApps() {
        if (sync?.isActive == true) return
        sync =
            viewModelScope.launch {
                syncError.value = null
                try {
                    val availableFilters = appManager.syncAllApps()
                    if (!hasLoaded.value &&
                        AppFilter.USER_APPS !in availableFilters &&
                        preferencesRepository.getUserPreferences().first().appFilter == AppFilter.USER_APPS
                    ) {
                        preferencesRepository.updateAppFilter(AppFilter.ALL_APPS)
                    }
                    hasLoaded.value = true
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    Logger.e(throwable = e) { "Failed to load apps" }
                    syncError.value = e
                }
            }
    }
}
