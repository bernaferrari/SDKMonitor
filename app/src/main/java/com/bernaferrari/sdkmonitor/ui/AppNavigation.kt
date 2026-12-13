@file:OptIn(ExperimentalMaterial3AdaptiveApi::class)

package com.bernaferrari.sdkmonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.layout.AnimatedPane
import androidx.compose.material3.adaptive.layout.ListDetailPaneScaffoldRole
import androidx.compose.material3.adaptive.layout.PaneAdaptedValue
import androidx.compose.material3.adaptive.layout.ThreePaneScaffoldValue
import androidx.compose.material3.adaptive.navigation.NavigableListDetailPaneScaffold
import androidx.compose.material3.adaptive.navigation.rememberListDetailPaneScaffoldNavigator
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.bernaferrari.sdkmonitor.R
import com.bernaferrari.sdkmonitor.ui.details.DetailsScreen
import com.bernaferrari.sdkmonitor.ui.icons.MaterialSymbols
import com.bernaferrari.sdkmonitor.ui.logs.LogsScreen
import com.bernaferrari.sdkmonitor.ui.main.MainScreen
import com.bernaferrari.sdkmonitor.ui.main.MainViewModel
import com.bernaferrari.sdkmonitor.ui.settings.AboutScreen
import com.bernaferrari.sdkmonitor.ui.settings.SettingsScreen
import kotlinx.coroutines.launch
import org.koin.compose.viewmodel.koinViewModel

@Composable
fun AppNavigation(
    modifier: Modifier = Modifier,
    pendingPackageName: String?,
    onPackageOpened: (String) -> Unit,
) {
    var currentTab by rememberSaveable { mutableStateOf(BottomNavItem.Main) }
    val tabState = rememberSaveableStateHolder()
    val mainViewModel: MainViewModel = koinViewModel()
    LifecycleEventEffect(Lifecycle.Event.ON_START) { mainViewModel.loadApps() }

    LaunchedEffect(pendingPackageName) {
        if (pendingPackageName != null) currentTab = BottomNavItem.Main
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            BottomNavItem.entries.forEach { item ->
                val isSelected = item == currentTab
                item(
                    icon = {
                        // Filled when selected, outlined otherwise, as M3 navigation asks.
                        Icon(
                            imageVector = if (isSelected) item.icon else item.outlinedIcon,
                            contentDescription = null,
                        )
                    },
                    label = { Text(stringResource(item.label)) },
                    selected = isSelected,
                    onClick = { currentTab = item },
                )
            }
        },
        modifier = modifier,
    ) {
        tabState.SaveableStateProvider(currentTab.name) {
            when (currentTab) {
                BottomNavItem.Main -> {
                    MainScreenWithListDetail(
                        pendingPackageName = pendingPackageName,
                        onPackageOpened = onPackageOpened,
                    )
                }

                BottomNavItem.Logs -> {
                    LogsScreenWithListDetail()
                }

                BottomNavItem.Settings -> {
                    SettingsScreenWithListDetail()
                }
            }
        }
    }
}

@Composable
private fun MainScreenWithListDetail(
    modifier: Modifier = Modifier,
    pendingPackageName: String?,
    onPackageOpened: (String) -> Unit,
) {
    val listDetailNavigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()
    val twoPanes = listDetailNavigator.scaffoldValue.areListAndDetailPanesExpanded

    LaunchedEffect(pendingPackageName) {
        if (pendingPackageName != null) {
            val destination = listDetailNavigator.currentDestination
            if (destination?.contentKey != pendingPackageName || destination.pane != ListDetailPaneScaffoldRole.Detail) {
                listDetailNavigator.navigateTo(ListDetailPaneScaffoldRole.Detail, pendingPackageName)
            }
            onPackageOpened(pendingPackageName)
        }
    }

    NavigableListDetailPaneScaffold(
        navigator = listDetailNavigator,
        listPane = {
            AnimatedPane {
                MainScreen(
                    onNavigateToAppDetails = { packageName ->
                        scope.launch {
                            listDetailNavigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                packageName,
                            )
                        }
                    },
                    selectedPackageName = listDetailNavigator.currentDestination?.contentKey,
                )
            }
        },
        detailPane = {
            AnimatedPane {
                listDetailNavigator.currentDestination?.contentKey?.let { packageName ->
                    DetailsScreen(
                        packageName = packageName,
                        onNavigateBack = {
                            scope.launch {
                                listDetailNavigator.navigateBack()
                            }
                        },
                        isDualPane = twoPanes,
                    )
                } ?: EmptyDetailState()
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun LogsScreenWithListDetail(modifier: Modifier = Modifier) {
    val listDetailNavigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()
    val twoPanes = listDetailNavigator.scaffoldValue.areListAndDetailPanesExpanded

    NavigableListDetailPaneScaffold(
        navigator = listDetailNavigator,
        listPane = {
            AnimatedPane {
                LogsScreen(
                    onNavigateToAppDetails = { packageName ->
                        scope.launch {
                            listDetailNavigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                packageName,
                            )
                        }
                    },
                    selectedPackageName = listDetailNavigator.currentDestination?.contentKey,
                )
            }
        },
        detailPane = {
            AnimatedPane {
                listDetailNavigator.currentDestination?.contentKey?.let { packageName ->
                    DetailsScreen(
                        packageName = packageName,
                        onNavigateBack = {
                            scope.launch {
                                listDetailNavigator.navigateBack()
                            }
                        },
                        isDualPane = twoPanes,
                    )
                } ?: EmptyDetailState()
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun SettingsScreenWithListDetail(modifier: Modifier = Modifier) {
    val listDetailNavigator = rememberListDetailPaneScaffoldNavigator<String>()
    val scope = rememberCoroutineScope()
    // Side by side, About fills the detail pane until something else is opened, so it is never blank.
    val selected = listDetailNavigator.currentDestination?.contentKey
    val twoPanes = listDetailNavigator.scaffoldValue.areListAndDetailPanesExpanded
    val showsAbout = selected == "about" || (selected == null && twoPanes)

    NavigableListDetailPaneScaffold(
        navigator = listDetailNavigator,
        listPane = {
            AnimatedPane {
                SettingsScreen(
                    isAboutSelected = showsAbout,
                    onNavigateToAbout = {
                        scope.launch {
                            listDetailNavigator.navigateTo(
                                ListDetailPaneScaffoldRole.Detail,
                                "about",
                            )
                        }
                    },
                )
            }
        },
        detailPane = {
            AnimatedPane {
                when (listDetailNavigator.currentDestination?.contentKey) {
                    "about" -> {
                        AboutScreen(
                            onNavigateBack = {
                                scope.launch {
                                    listDetailNavigator.navigateBack()
                                }
                            },
                            isDualPane = twoPanes,
                        )
                    }

                    else -> {
                        AboutScreen(isDualPane = twoPanes)
                    }
                }
            }
        },
        modifier = modifier,
    )
}

@Composable
private fun EmptyDetailState() {
    Column(
        modifier =
            Modifier
                .fillMaxSize()
                .padding(48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = RoundedCornerShape(8.dp),
        ) {
            Text(
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                text = stringResource(R.string.select_app_to_get_started),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center,
            )
        }
    }
}

private val ThreePaneScaffoldValue.areListAndDetailPanesExpanded: Boolean
    get() =
        this[ListDetailPaneScaffoldRole.Detail] == PaneAdaptedValue.Expanded &&
            this[ListDetailPaneScaffoldRole.List] == PaneAdaptedValue.Expanded

private enum class BottomNavItem(
    val icon: ImageVector,
    val outlinedIcon: ImageVector,
    val label: Int,
) {
    Main(MaterialSymbols.Filled.Apps, MaterialSymbols.Outlined.Apps, R.string.main_title),
    Logs(MaterialSymbols.Filled.History, MaterialSymbols.Outlined.History, R.string.logs_title),
    Settings(MaterialSymbols.Filled.Settings, MaterialSymbols.Outlined.Settings, R.string.settings_title),
}
