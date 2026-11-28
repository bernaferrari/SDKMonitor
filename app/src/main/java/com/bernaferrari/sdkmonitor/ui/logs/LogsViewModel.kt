package com.bernaferrari.sdkmonitor.ui.logs

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import com.bernaferrari.sdkmonitor.domain.repository.PreferencesRepository
import com.bernaferrari.sdkmonitor.ui.state.LogsUiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class LogsViewModel(
    private val appsRepository: AppsRepository,
    private val preferencesRepository: PreferencesRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow<LogsUiState>(LogsUiState.Loading)
    val uiState = _uiState.asStateFlow()
    private var observation: Job? = null

    init {
        refreshLogs()
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun refreshLogs() {
        observation?.cancel()
        observation =
            viewModelScope.launch {
                _uiState.value = LogsUiState.Loading
                preferencesRepository
                    .getUserPreferences()
                    .map { it.appFilter }
                    .distinctUntilChanged()
                    .flatMapLatest(appsRepository::getAppChangeLogs)
                    .map { logs -> LogsUiState.Success(logs, logs.size) }
                    .catch { e ->
                        _uiState.value = LogsUiState.Error(e.message ?: "Failed to load logs")
                    }.collect { _uiState.value = it }
            }
    }
}
