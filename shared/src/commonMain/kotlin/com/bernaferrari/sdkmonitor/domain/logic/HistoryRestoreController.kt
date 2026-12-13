package com.bernaferrari.sdkmonitor.domain.logic

import com.bernaferrari.sdkmonitor.domain.TrackedVersion
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Coordinates the explicit read, preview, cancel, and confirm phases of a history restore. */
class HistoryRestoreController(
    private val scope: CoroutineScope,
    private val repository: AppsRepository,
    private val workDispatcher: CoroutineDispatcher,
) {
    private val mutableState = MutableStateFlow<HistoryRestoreState>(HistoryRestoreState.Idle)
    val state: StateFlow<HistoryRestoreState> = mutableState.asStateFlow()
    private var pendingRows: List<TrackedVersion> = emptyList()
    private var readingJob: Job? = null
    private var previewGeneration = 0L

    fun preview(readRows: suspend () -> List<TrackedVersion>) {
        if (mutableState.value is HistoryRestoreState.Reading || mutableState.value is HistoryRestoreState.Saving) return
        pendingRows = emptyList()
        val generation = ++previewGeneration
        mutableState.value = HistoryRestoreState.Reading
        val job =
            scope.launch {
                try {
                    val rows = withContext(workDispatcher) { readRows() }
                    val summary = withContext(workDispatcher) { repository.previewHistory(rows) }
                    currentCoroutineContext().ensureActive()
                    if (generation != previewGeneration) return@launch
                    pendingRows = rows
                    mutableState.value = HistoryRestoreState.Preview(summary)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    if (generation == previewGeneration) {
                        pendingRows = emptyList()
                        val reason =
                            when (e) {
                                is HistoryCsvException.TooLarge -> RestoreError.TOO_LARGE
                                is HistoryCsvException.Invalid -> RestoreError.INVALID_FILE
                                else -> RestoreError.READ_FAILED
                            }
                        mutableState.value = HistoryRestoreState.Error(reason)
                    }
                }
            }
        readingJob = job
    }

    fun confirm() {
        val preview = mutableState.value as? HistoryRestoreState.Preview ?: return
        if (preview.summary.added == 0) return
        val rows = pendingRows
        mutableState.value = HistoryRestoreState.Saving
        scope.launch {
            try {
                val summary = withContext(workDispatcher) { repository.restoreHistory(rows) }
                pendingRows = emptyList()
                mutableState.value = HistoryRestoreState.Done(summary)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                pendingRows = emptyList()
                mutableState.value = HistoryRestoreState.Error(RestoreError.WRITE_FAILED)
            }
        }
    }

    fun dismiss() {
        if (mutableState.value is HistoryRestoreState.Reading) {
            previewGeneration++
            readingJob?.cancel()
            readingJob = null
            pendingRows = emptyList()
            mutableState.value = HistoryRestoreState.Idle
        } else if (mutableState.value !is HistoryRestoreState.Saving) {
            pendingRows = emptyList()
            mutableState.value = HistoryRestoreState.Idle
        }
    }

    fun showReadFailure() {
        if (mutableState.value !is HistoryRestoreState.Reading && mutableState.value !is HistoryRestoreState.Saving) {
            pendingRows = emptyList()
            mutableState.value = HistoryRestoreState.Error(RestoreError.READ_FAILED)
        }
    }
}

enum class RestoreError {
    INVALID_FILE,
    TOO_LARGE,
    READ_FAILED,
    WRITE_FAILED,
}

sealed interface HistoryRestoreState {
    data object Idle : HistoryRestoreState

    data object Reading : HistoryRestoreState

    data class Preview(
        val summary: RestoreSummary,
    ) : HistoryRestoreState

    data object Saving : HistoryRestoreState

    data class Done(
        val summary: RestoreSummary,
    ) : HistoryRestoreState

    data class Error(
        val error: RestoreError,
    ) : HistoryRestoreState
}
