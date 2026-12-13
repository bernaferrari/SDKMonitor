package com.bernaferrari.sdkmonitor.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.bernaferrari.sdkmonitor.BuildConfig
import com.bernaferrari.sdkmonitor.R
import com.bernaferrari.sdkmonitor.domain.logic.HistoryRestoreState
import com.bernaferrari.sdkmonitor.domain.logic.RestoreError
import com.bernaferrari.sdkmonitor.ui.platform.sdkStrings
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

/**
 * Android shell for [AboutContent]: intents, export, BuildConfig.
 */
@Composable
fun AboutScreen(
    onNavigateBack: (() -> Unit)? = null,
    isDualPane: Boolean = false,
    settingsViewModel: SettingsViewModel = koinViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val s = sdkStrings()
    val restoreState by settingsViewModel.historyRestoreState.collectAsStateWithLifecycle()
    val restorePicker =
        rememberLauncherForActivityResult(
            ActivityResultContracts.OpenDocument(),
        ) { uri ->
            if (uri != null) settingsViewModel.previewHistory(context, uri)
        }

    AboutContent(
        appName = s.appName,
        versionName = BuildConfig.VERSION_NAME,
        onNavigateBack = onNavigateBack,
        showTopBar = !isDualPane,
        onOpenUrl = { url ->
            runCatching {
                context.startActivity(Intent(Intent.ACTION_VIEW, url.toUri()))
            }
        },
        onExportData = {
            scope.launch {
                val file = settingsViewModel.exportDataToCsv(context) ?: return@launch
                val uri =
                    FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        file,
                    )
                val share =
                    Intent(Intent.ACTION_SEND).apply {
                        type = "text/csv"
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                context.startActivity(Intent.createChooser(share, s.exportData))
            }
        },
        onRestoreHistory = {
            try {
                restorePicker.launch(
                    arrayOf(
                        "text/csv",
                        "text/comma-separated-values",
                        "application/csv",
                        "text/plain",
                        "application/octet-stream",
                        "application/vnd.ms-excel",
                    ),
                )
            } catch (e: ActivityNotFoundException) {
                settingsViewModel.showRestoreReadFailure()
            }
        },
        onContact = {
            runCatching {
                context.startActivity(
                    Intent(Intent.ACTION_SENDTO, "mailto:bernaferrari2+sdkmonitor@gmail.com".toUri()),
                )
            }
        },
    )

    when (val state = restoreState) {
        HistoryRestoreState.Reading -> {
            RestoreProgressDialog(
                title = s.restoreHistory,
                label = stringResource(R.string.restore_reading),
                onDismiss = settingsViewModel::dismissHistory,
                dismissText = s.cancel,
                onDismissClick = settingsViewModel::dismissHistory,
            )
        }

        HistoryRestoreState.Saving -> {
            RestoreProgressDialog(
                title = s.restoreHistory,
                label = stringResource(R.string.restore_saving),
                onDismiss = {},
                dismissText = null,
                onDismissClick = null,
            )
        }

        is HistoryRestoreState.Preview -> {
            AlertDialog(
                onDismissRequest = settingsViewModel::dismissHistory,
                confirmButton = {
                    TextButton(
                        onClick = if (state.summary.added > 0) settingsViewModel::confirmHistory else settingsViewModel::dismissHistory,
                    ) {
                        Text(if (state.summary.added > 0) s.restore else s.close)
                    }
                },
                dismissButton =
                    if (state.summary.added > 0) {
                        { TextButton(onClick = settingsViewModel::dismissHistory) { Text(s.cancel) } }
                    } else {
                        null
                    },
                title = { Text(s.restoreHistory) },
                text = { Text(stringResource(R.string.restore_preview_message, state.summary.added, state.summary.skipped)) },
            )
        }

        is HistoryRestoreState.Done -> {
            AlertDialog(
                onDismissRequest = settingsViewModel::dismissHistory,
                confirmButton = { TextButton(onClick = settingsViewModel::dismissHistory) { Text(s.close) } },
                title = { Text(s.restoreHistory) },
                text = { Text(stringResource(R.string.restore_done_message, state.summary.added, state.summary.skipped)) },
            )
        }

        is HistoryRestoreState.Error -> {
            val message =
                when (state.error) {
                    RestoreError.INVALID_FILE -> R.string.restore_error_invalid_file
                    RestoreError.TOO_LARGE -> R.string.restore_error_too_large
                    RestoreError.READ_FAILED -> R.string.restore_error_read_failed
                    RestoreError.WRITE_FAILED -> R.string.restore_error_write_failed
                }
            AlertDialog(
                onDismissRequest = settingsViewModel::dismissHistory,
                confirmButton = { TextButton(onClick = settingsViewModel::dismissHistory) { Text(s.close) } },
                title = { Text(s.restoreHistory) },
                text = { Text(stringResource(message)) },
            )
        }

        HistoryRestoreState.Idle -> {}
    }
}

@Composable
private fun RestoreProgressDialog(
    title: String,
    label: String,
    onDismiss: () -> Unit,
    dismissText: String?,
    onDismissClick: (() -> Unit)?,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {},
        dismissButton =
            if (dismissText != null && onDismissClick != null) {
                { TextButton(onClick = onDismissClick) { Text(dismissText) } }
            } else {
                null
            },
        title = { Text(title) },
        text = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.semantics { contentDescription = label })
                Spacer(Modifier.width(16.dp))
                Text(label)
            }
        },
    )
}
