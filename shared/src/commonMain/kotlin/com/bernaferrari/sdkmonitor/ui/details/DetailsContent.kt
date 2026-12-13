package com.bernaferrari.sdkmonitor.ui.details

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.bernaferrari.sdkmonitor.domain.AppDetails
import com.bernaferrari.sdkmonitor.domain.AppVersion
import com.bernaferrari.sdkmonitor.ui.components.StatusMessage
import com.bernaferrari.sdkmonitor.ui.components.StatusTone
import com.bernaferrari.sdkmonitor.ui.details.components.AppDetailsCard
import com.bernaferrari.sdkmonitor.ui.details.components.VersionCard
import com.bernaferrari.sdkmonitor.ui.icons.MaterialSymbols
import com.bernaferrari.sdkmonitor.ui.platform.sdkStrings
import com.bernaferrari.sdkmonitor.ui.state.DetailsUiState

private val DetailsBackButtonEasing = CubicBezierEasing(0.25f, 0.1f, 0.25f, 1f)

@OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun DetailsContent(
    uiState: DetailsUiState,
    onRetry: () -> Unit = {},
    onAppInfoClick: ((packageName: String) -> Unit)? = null,
    onPlayStoreClick: ((packageName: String) -> Unit)? = null,
    onNavigateBack: (() -> Unit)? = null,
    contentModifier: Modifier = Modifier,
) {
    val s = sdkStrings()

    when (uiState) {
        is DetailsUiState.Loading -> {
            Box(
                modifier = contentModifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                LoadingIndicator(modifier = Modifier.size(72.dp))
                onNavigateBack?.let { navigateBack ->
                    DetailsBackButton(
                        onClick = navigateBack,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars),
                    )
                }
            }
        }

        is DetailsUiState.Error -> {
            Box(
                modifier = contentModifier.fillMaxSize(),
                contentAlignment = Alignment.Center,
            ) {
                StatusMessage(
                    icon = MaterialSymbols.Filled.Warning,
                    title = s.oopsSomethingWentWrong,
                    body = uiState.message,
                    tone = StatusTone.Error,
                    action = { FilledTonalButton(onClick = onRetry) { Text(s.retry) } },
                )
                onNavigateBack?.let { navigateBack ->
                    DetailsBackButton(
                        onClick = navigateBack,
                        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                        modifier = Modifier.align(Alignment.TopStart).windowInsetsPadding(WindowInsets.statusBars),
                    )
                }
            }
        }

        is DetailsUiState.Success -> {
            val scrollState = key(uiState.appDetails.packageName) { rememberLazyListState() }
            val isScrolled by remember(scrollState) {
                derivedStateOf {
                    scrollState.firstVisibleItemIndex > 0 || scrollState.firstVisibleItemScrollOffset > 0
                }
            }
            val backButtonContainerColor by
                animateColorAsState(
                    targetValue =
                        if (isScrolled) {
                            MaterialTheme.colorScheme.surfaceContainerHigh
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0f)
                        },
                    animationSpec =
                        tween(
                            durationMillis = 150,
                            easing = DetailsBackButtonEasing,
                        ),
                    label = "detailsBackButtonContainer",
                )
            Box(
                modifier =
                    contentModifier
                        .fillMaxSize()
                        .windowInsetsPadding(WindowInsets.statusBars),
            ) {
                DetailsBody(
                    appDetails = uiState.appDetails,
                    versions = uiState.versions,
                    onAppInfoClick = onAppInfoClick,
                    onPlayStoreClick = onPlayStoreClick,
                    showBackButton = onNavigateBack != null,
                    scrollState = scrollState,
                    contentModifier = Modifier.fillMaxSize(),
                )
                onNavigateBack?.let { navigateBack ->
                    DetailsBackButton(
                        onClick = navigateBack,
                        containerColor = backButtonContainerColor,
                    )
                }
            }
        }
    }
}

@Composable
private fun DetailsBackButton(
    onClick: () -> Unit,
    containerColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    val s = sdkStrings()
    FilledIconButton(
        onClick = onClick,
        modifier = modifier.padding(8.dp).size(48.dp),
        shape = CircleShape,
        colors =
            IconButtonDefaults.filledIconButtonColors(
                containerColor = containerColor,
                contentColor = MaterialTheme.colorScheme.onSurface,
            ),
    ) {
        Icon(MaterialSymbols.Filled.ArrowBack, contentDescription = s.back)
    }
}

@Composable
private fun DetailsBody(
    appDetails: AppDetails,
    versions: List<AppVersion>,
    onAppInfoClick: ((packageName: String) -> Unit)?,
    onPlayStoreClick: ((packageName: String) -> Unit)?,
    showBackButton: Boolean,
    scrollState: LazyListState,
    contentModifier: Modifier = Modifier,
) {
    val s = sdkStrings()

    Box(
        modifier = contentModifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            state = scrollState,
            modifier = Modifier.widthIn(max = 720.dp).fillMaxWidth(),
            contentPadding =
                PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (showBackButton) 64.dp else 16.dp,
                    bottom = 24.dp,
                ),
        ) {
            item {
                AppDetailsCard(
                    appDetails = appDetails,
                    modifier = Modifier.padding(bottom = 20.dp),
                    onAppInfoClick =
                        onAppInfoClick?.let { handler ->
                            { handler(appDetails.packageName) }
                        },
                    onPlayStoreClick =
                        onPlayStoreClick?.let { handler ->
                            { handler(appDetails.packageName) }
                        },
                )
            }

            if (versions.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 20.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = s.versionHistory,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Surface(
                            shape = RoundedCornerShape(999.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = versions.size.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
                itemsIndexed(versions) { index, version ->
                    VersionCard(
                        versionInfo = version,
                        isLatest = index == 0,
                        isLast = index == versions.lastIndex,
                    )
                }
            }
        }
    }
}
