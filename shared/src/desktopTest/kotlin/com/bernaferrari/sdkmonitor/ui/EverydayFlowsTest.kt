package com.bernaferrari.sdkmonitor.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.bernaferrari.sdkmonitor.domain.AppDetails
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.AppListLogic
import com.bernaferrari.sdkmonitor.domain.AppVersion
import com.bernaferrari.sdkmonitor.domain.LocalTimeUnit
import com.bernaferrari.sdkmonitor.domain.SettingsPreferences
import com.bernaferrari.sdkmonitor.domain.SortOption
import com.bernaferrari.sdkmonitor.domain.logic.StringNormalize
import com.bernaferrari.sdkmonitor.ui.details.DetailsContent
import com.bernaferrari.sdkmonitor.ui.main.MainContent
import com.bernaferrari.sdkmonitor.ui.settings.AboutContent
import com.bernaferrari.sdkmonitor.ui.settings.SettingsContent
import com.bernaferrari.sdkmonitor.ui.state.DetailsUiState
import com.bernaferrari.sdkmonitor.ui.state.MainUiState
import com.bernaferrari.sdkmonitor.ui.state.SettingsUiState
import org.junit.Rule
import org.junit.Test
import kotlin.test.assertEquals

class EverydayFlowsTest {
    @get:Rule
    val compose = createComposeRule()

    @Test
    fun packageSearchAndEmptyStateClearAreUsable() {
        val apps =
            listOf(
                AppVersion(
                    packageName = "com.acme.inbox",
                    title = "Mail",
                    sdkVersion = 35,
                    lastUpdateTime = "2 days ago",
                    versionName = "1.0",
                    versionCode = 1,
                ),
                AppVersion(
                    packageName = "com.android.system",
                    title = "System services",
                    sdkVersion = 36,
                    lastUpdateTime = "4 days ago",
                    versionName = "2.0",
                    versionCode = 2,
                    isSystemApp = true,
                ),
            )
        compose.setContent {
            MaterialTheme {
                var query by remember { mutableStateOf("") }
                var filter by remember { mutableStateOf(AppFilter.ALL_APPS) }
                val filtered =
                    AppListLogic.applyListPipeline(
                        apps,
                        filter,
                        SortOption.NAME,
                        orderBySdk = false,
                        searchQuery = query,
                        normalize = StringNormalize::normalize,
                    )
                MainContent(
                    uiState = MainUiState.Success(apps = apps, filteredApps = filtered, totalCount = apps.size),
                    searchQuery = query,
                    appFilter = filter,
                    sortOption = SortOption.NAME,
                    onSearchQueryChange = { query = it },
                    onAppFilterChange = { filter = it },
                    onSortOptionChange = {},
                    onAppClick = {},
                    onRetry = {},
                )
            }
        }

        compose.onNodeWithContentDescription("Search apps").performTextInput("inbox")
        compose.onNodeWithText("com.acme.inbox").assertIsDisplayed()
        compose.onNodeWithContentDescription("Search apps").performTextReplacement("missing")
        compose.onNodeWithText("Clear search").performClick()
        compose.onNodeWithText("Mail").assertIsDisplayed()
    }

    @Test
    fun settingsSeparatesSyncScheduleFromNotificationPermission() {
        var saves = 0
        compose.setContent {
            MaterialTheme {
                SettingsContent(
                    uiState =
                        SettingsUiState(
                            isLoading = false,
                            preferences =
                                SettingsPreferences(
                                    backgroundSync = true,
                                    syncInterval = "1",
                                    syncLocalTimeUnit = LocalTimeUnit.DAYS,
                                ),
                            totalApps = 1,
                            monitoredAppCount = 2,
                        ),
                    appVersionLabel = "test",
                    onThemeModeChange = {},
                    onThemePaletteChange = {},
                    onSaveSyncSettings = { _, _, _ -> saves++ },
                    onClearError = {},
                    onNavigateToAbout = {},
                    notificationsEnabled = false,
                    canRequestPermission = false,
                    hasRequestedPermission = true,
                )
            }
        }

        compose.onNodeWithText("Enabled · daily updates").assertIsDisplayed()
        compose.onNodeWithText("2 apps").assertIsDisplayed()
        compose.onNodeWithText("Notifications disabled").assertIsDisplayed()
        compose.onNodeWithText("Enabled · daily updates").performClick()
        compose.onNodeWithText("Enable background sync").performClick()
        compose.onNodeWithText("Cancel").performClick()
        compose.waitForIdle()
        assertEquals(0, saves)
    }

    @Test
    fun versionHistoryIsLazyAndShowsBuildIdentity() {
        val versions =
            (250 downTo 1).map { code ->
                AppVersion(
                    packageName = "com.acme.mail",
                    title = "Mail",
                    sdkVersion = 35,
                    lastUpdateTime = "date",
                    versionName = "same",
                    versionCode = code.toLong(),
                )
            }
        val details =
            AppDetails(
                packageName = "com.acme.mail",
                title = "Mail",
                versionName = "same",
                versionCode = 250,
                targetSdk = 35,
                minSdk = 28,
                size = 1024,
                lastUpdateTime = "date",
            )
        compose.setContent {
            MaterialTheme {
                Box(Modifier.size(320.dp, 360.dp)) {
                    DetailsContent(uiState = DetailsUiState.Success(details, versions))
                }
            }
        }

        compose.onAllNodesWithText("same (1)").assertCountEquals(0)
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(251)
        compose.onNodeWithText("same (1)").assertIsDisplayed()
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(1)
        compose.onNodeWithText("Version history").assertIsDisplayed()
    }

    @Test
    fun aboutExportOnlyAppearsWithARealHandler() {
        val exportHandler = mutableStateOf<(() -> Unit)?>(null)
        val clicks = mutableIntStateOf(0)
        compose.setContent {
            MaterialTheme {
                AboutContent(
                    appName = "SDK Monitor",
                    onExportData = exportHandler.value,
                    contentModifier = Modifier,
                )
            }
        }

        compose.onAllNodesWithText("Export data").assertCountEquals(0)
        compose.runOnIdle { exportHandler.value = { clicks.intValue++ } }
        compose.onNodeWithText("Export data").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, clicks.intValue) }
    }

    @Test
    fun aboutRestoreAppearsOnlyWithHandler() {
        var clicks = 0
        val handler = mutableStateOf<(() -> Unit)?>(null)
        compose.setContent {
            MaterialTheme {
                AboutContent(appName = "SDK Monitor", onRestoreHistory = handler.value)
            }
        }
        compose.onAllNodesWithText("Restore history").assertCountEquals(0)
        compose.runOnIdle { handler.value = { clicks++ } }
        compose.onNodeWithText("Restore history").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, clicks) }
    }
}
