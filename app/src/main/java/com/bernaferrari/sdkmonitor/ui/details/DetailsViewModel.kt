package com.bernaferrari.sdkmonitor.ui.details

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.bernaferrari.sdkmonitor.R
import com.bernaferrari.sdkmonitor.core.AppManager
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import com.bernaferrari.sdkmonitor.ui.state.DetailsUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import org.koin.core.annotation.KoinViewModel

@KoinViewModel
class DetailsViewModel(
    private val appsRepository: AppsRepository,
    private val appManager: AppManager,
    private val context: Context,
) : ViewModel() {
    private val _uiState = MutableStateFlow<DetailsUiState>(DetailsUiState.Loading)
    val uiState = _uiState.asStateFlow()
    private var load: Job? = null

    fun loadAppDetails(packageName: String) {
        load?.cancel()
        _uiState.value = DetailsUiState.Loading
        load =
            viewModelScope.launch {
                appsRepository
                    .getVersionsForPackage(packageName)
                    .map { versions ->
                        val details = appManager.getAppDetails(packageName)
                        if (details == null) {
                            DetailsUiState.Error(context.getString(R.string.app_not_found))
                        } else {
                            DetailsUiState.Success(details, versions.map { it.toAppVersion(details, context) })
                        }
                    }.catch { e ->
                        _uiState.value = DetailsUiState.Error(e.message ?: context.getString(R.string.unknown_error))
                    }.collect { _uiState.value = it }
            }
    }

    fun refreshDetails(packageName: String) = loadAppDetails(packageName)
}
