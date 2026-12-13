package com.bernaferrari.sdkmonitor.ui.main

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.focusTarget
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.AppVersion
import com.bernaferrari.sdkmonitor.domain.SortOption
import com.bernaferrari.sdkmonitor.ui.components.StatusLoading
import com.bernaferrari.sdkmonitor.ui.components.StatusMessage
import com.bernaferrari.sdkmonitor.ui.components.StatusTone
import com.bernaferrari.sdkmonitor.ui.components.expressiveListItemPosition
import com.bernaferrari.sdkmonitor.ui.icons.MaterialSymbols
import com.bernaferrari.sdkmonitor.ui.main.components.FastScroller
import com.bernaferrari.sdkmonitor.ui.main.components.MainAppCard
import com.bernaferrari.sdkmonitor.ui.platform.sdkStrings
import com.bernaferrari.sdkmonitor.ui.state.MainUiState

private const val FAST_SCROLLER_SECTION_THRESHOLD = 8

@Composable
fun MainContent(
    uiState: MainUiState,
    searchQuery: String,
    appFilter: AppFilter,
    sortOption: SortOption,
    isFirstSync: Boolean = false,
    syncProgress: Float = 0f,
    selectedPackageName: String? = null,
    onSearchQueryChange: (String) -> Unit,
    onAppFilterChange: (AppFilter) -> Unit,
    onSortOptionChange: (SortOption) -> Unit,
    onAppClick: (String) -> Unit,
    onRetry: () -> Unit,
    contentModifier: Modifier = Modifier,
) {
    val s = sdkStrings()
    var showSortMenu by remember { mutableStateOf(false) }
    var showFilterMenu by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current

    Column(modifier = contentModifier.fillMaxSize()) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        ) {
            // The card runs under the status bar; its content starts below it.
            Column(
                modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                // The window hands focus to the first focusable when it opens; landing on the title
                // rather than the search field keeps the keyboard closed. Tab still reaches search.
                Row(
                    modifier = Modifier.fillMaxWidth().focusTarget(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(s.appName, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                    if (uiState is MainUiState.Success) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                        ) {
                            Text(
                                text = s.appCountLabel(uiState.filteredApps.size),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                            )
                        }
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        modifier =
                            Modifier
                                .weight(1f)
                                .focusRequester(focusRequester)
                                .semantics { contentDescription = s.searchApps },
                        placeholder = { Text(s.searchApps, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)) },
                        leadingIcon = {
                            Icon(
                                MaterialSymbols.Filled.Search,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp),
                            )
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = {
                                    onSearchQueryChange("")
                                    focusRequester.requestFocus()
                                }) {
                                    Icon(MaterialSymbols.Filled.Clear, contentDescription = s.clear)
                                }
                            }
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
                        shape = RoundedCornerShape(topStart = 20.dp, bottomStart = 20.dp, topEnd = 10.dp, bottomEnd = 10.dp),
                        colors =
                            TextFieldDefaults.colors(
                                focusedIndicatorColor = Color.Transparent,
                                unfocusedIndicatorColor = Color.Transparent,
                                disabledIndicatorColor = Color.Transparent,
                                focusedContainerColor = MaterialTheme.colorScheme.surface,
                                unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            ),
                    )

                    Box {
                        IconButton(
                            onClick = { showFilterMenu = true },
                            shape = RoundedCornerShape(10.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier =
                                Modifier.width(48.dp).height(56.dp).semantics {
                                    stateDescription =
                                        when (appFilter) {
                                            AppFilter.ALL_APPS -> s.allApps
                                            AppFilter.USER_APPS -> s.userApps
                                            AppFilter.SYSTEM_APPS -> s.systemApps
                                        }
                                },
                        ) {
                            Icon(
                                imageVector =
                                    when (appFilter) {
                                        AppFilter.ALL_APPS -> MaterialSymbols.Filled.Apps
                                        AppFilter.USER_APPS -> MaterialSymbols.Filled.InstallMobile
                                        AppFilter.SYSTEM_APPS -> MaterialSymbols.Filled.Android
                                    },
                                contentDescription = s.appFilter,
                            )
                        }
                        DropdownMenu(expanded = showFilterMenu, onDismissRequest = {
                            showFilterMenu = false
                        }, shape = RoundedCornerShape(12.dp), containerColor = MaterialTheme.colorScheme.surface) {
                            Text(
                                s.appFilter,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                            AppFilter.entries.forEach { filter ->
                                val label =
                                    when (filter) {
                                        AppFilter.ALL_APPS -> s.allApps
                                        AppFilter.USER_APPS -> s.userApps
                                        AppFilter.SYSTEM_APPS -> s.systemApps
                                    }
                                DropdownMenuItem(
                                    text = { Text(label, fontWeight = FontWeight.Normal) },
                                    trailingIcon = {
                                        if (appFilter == filter) {
                                            Icon(MaterialSymbols.Filled.Check, contentDescription = null)
                                        } else {
                                            Spacer(Modifier.size(24.dp))
                                        }
                                    },
                                    modifier = Modifier.semantics { selected = appFilter == filter },
                                    onClick = {
                                        onAppFilterChange(filter)
                                        showFilterMenu = false
                                    },
                                )
                            }
                        }
                    }

                    Box {
                        IconButton(
                            onClick = { showSortMenu = true },
                            shape = RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp, topEnd = 20.dp, bottomEnd = 20.dp),
                            colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.surface),
                            modifier =
                                Modifier.width(48.dp).height(56.dp).semantics {
                                    stateDescription = if (sortOption == SortOption.NAME) s.sortByName else s.sortBySdk
                                },
                        ) {
                            Icon(sortOption.icon(), contentDescription = s.sortBy)
                        }
                        DropdownMenu(expanded = showSortMenu, onDismissRequest = {
                            showSortMenu = false
                        }, shape = RoundedCornerShape(12.dp), containerColor = MaterialTheme.colorScheme.surface) {
                            Text(
                                s.sortBy,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                            SortOption.entries.forEach { option ->
                                val label = if (option == SortOption.NAME) s.sortByName else s.sortBySdk
                                DropdownMenuItem(
                                    text = { Text(label, fontWeight = FontWeight.Normal) },
                                    trailingIcon = {
                                        if (sortOption == option) {
                                            Icon(MaterialSymbols.Filled.Check, contentDescription = null)
                                        } else {
                                            Spacer(Modifier.size(24.dp))
                                        }
                                    },
                                    modifier = Modifier.semantics { selected = sortOption == option },
                                    onClick = {
                                        onSortOptionChange(option)
                                        showSortMenu = false
                                    },
                                )
                            }
                        }
                    }
                }
            }
        }

        when (uiState) {
            is MainUiState.Loading -> {
                LoadingBody(isFirstSync, syncProgress, s)
            }

            is MainUiState.Error -> {
                ErrorBody(
                    message = uiState.message,
                    retryLabel = s.retry,
                    errorLabel = s.error,
                    title = s.somethingWentWrong,
                    onRetry = onRetry,
                )
            }

            is MainUiState.Success -> {
                if (uiState.filteredApps.isEmpty()) {
                    EmptyBody(
                        title = s.noAppsFound,
                        subtitle = s.noAppsSubtitle,
                        action =
                            when {
                                searchQuery.isNotBlank() -> {
                                    { FilledTonalButton(onClick = { onSearchQueryChange("") }) { Text(s.clear) } }
                                }

                                appFilter != AppFilter.ALL_APPS && uiState.apps.isNotEmpty() -> {
                                    { FilledTonalButton(onClick = { onAppFilterChange(AppFilter.ALL_APPS) }) { Text(s.allApps) } }
                                }

                                else -> {
                                    null
                                }
                            },
                    )
                } else {
                    val groupedByName: List<Pair<String, List<AppVersion>>> =
                        remember(uiState.filteredApps, sortOption, searchQuery) {
                            if (sortOption == SortOption.NAME && searchQuery.isBlank()) {
                                uiState.filteredApps
                                    .groupBy { app ->
                                        app.title
                                            .firstOrNull()
                                            ?.uppercaseChar()
                                            ?.let { char -> if (char.isLetter()) char.toString() else "#" }
                                            ?: "#"
                                    }.entries
                                    .sortedBy { entry -> entry.key }
                                    .map { entry -> entry.key to entry.value }
                            } else {
                                emptyList()
                            }
                        }
                    val groupedBySdk: List<Pair<String, List<AppVersion>>> =
                        remember(uiState.filteredApps, sortOption, searchQuery) {
                            if (sortOption == SortOption.SDK && searchQuery.isBlank()) {
                                uiState.filteredApps
                                    .groupBy { app -> "SDK ${app.sdkVersion}" }
                                    .entries
                                    .sortedByDescending { entry -> entry.key.removePrefix("SDK ").toIntOrNull() ?: 0 }
                                    .map { entry -> entry.key to entry.value }
                            } else {
                                emptyList()
                            }
                        }
                    val groups: List<Pair<String, List<AppVersion>>> =
                        if (groupedByName.isNotEmpty()) groupedByName else groupedBySdk
                    val showFastScroller = groups.size > FAST_SCROLLER_SECTION_THRESHOLD
                    Box(modifier = Modifier.fillMaxSize()) {
                        Row(modifier = Modifier.fillMaxSize()) {
                            LazyColumn(
                                state = listState,
                                modifier = Modifier.weight(1f).fillMaxHeight(),
                                contentPadding = PaddingValues(bottom = 16.dp),
                            ) {
                                if (groups.isNotEmpty()) {
                                    groups.forEach { (header, apps) ->
                                        item(key = "header_$header") {
                                            AppSectionHeader(
                                                header = header,
                                                isSdkSection = groupedBySdk.isNotEmpty(),
                                            )
                                        }
                                        itemsIndexed(apps, key = { _, app -> "${header}_${app.packageName}" }) { index, app ->
                                            MainAppCard(
                                                appVersion = app,
                                                searchQuery = searchQuery,
                                                isSelected = app.packageName == selectedPackageName,
                                                position = expressiveListItemPosition(index, apps.lastIndex),
                                                endPadding = if (showFastScroller) 0.dp else 16.dp,
                                                onClick = {
                                                    focusManager.clearFocus()
                                                    onAppClick(app.packageName)
                                                },
                                            )
                                        }
                                    }
                                } else {
                                    itemsIndexed(uiState.filteredApps, key = { _, app -> app.packageName }) { index, app ->
                                        MainAppCard(
                                            appVersion = app,
                                            searchQuery = searchQuery,
                                            isSelected = app.packageName == selectedPackageName,
                                            position = expressiveListItemPosition(index, uiState.filteredApps.lastIndex),
                                            endPadding = if (showFastScroller) 0.dp else 16.dp,
                                            onClick = {
                                                focusManager.clearFocus()
                                                onAppClick(app.packageName)
                                            },
                                        )
                                    }
                                }
                            }

                            if (showFastScroller) {
                                FastScroller(
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                    apps = uiState.filteredApps,
                                    listState = listState,
                                    appFilter = appFilter,
                                    sortOption = sortOption,
                                    scrollOffsetDp = 80,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppSectionHeader(
    header: String,
    isSdkSection: Boolean,
) {
    Text(
        text = header,
        style =
            if (isSdkSection) {
                MaterialTheme.typography.titleMedium
            } else {
                MaterialTheme.typography.titleSmall
            },
        fontWeight = FontWeight.Bold,
        color = MaterialTheme.colorScheme.primary,
        modifier =
            Modifier
                .fillMaxWidth()
                .padding(
                    start = 32.dp,
                    end = 16.dp,
                    top = if (isSdkSection) 24.dp else 16.dp,
                    bottom = if (isSdkSection) 8.dp else 4.dp,
                ),
    )
}

@Composable
private fun LoadingBody(
    isFirstSync: Boolean,
    syncProgress: Float,
    strings: com.bernaferrari.sdkmonitor.ui.platform.SdkStrings,
) {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (isFirstSync && syncProgress in 0f..1f) {
            StatusLoading(title = strings.settingUpYourApps, body = strings.syncing, progress = syncProgress)
        } else {
            StatusLoading(title = strings.loadingApps)
        }
    }
}

@Composable
private fun ErrorBody(
    message: String,
    retryLabel: String,
    errorLabel: String,
    title: String,
    onRetry: () -> Unit,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        StatusMessage(
            icon = MaterialSymbols.Filled.Error,
            title = title,
            body = message,
            tone = StatusTone.Error,
            action = {
                FilledTonalButton(onClick = onRetry) {
                    Icon(MaterialSymbols.Filled.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(retryLabel)
                }
            },
        )
    }
}

@Composable
private fun EmptyBody(
    title: String,
    subtitle: String,
    action: (@Composable () -> Unit)? = null,
) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        StatusMessage(icon = MaterialSymbols.Filled.SearchOff, title = title, body = subtitle, action = action)
    }
}
