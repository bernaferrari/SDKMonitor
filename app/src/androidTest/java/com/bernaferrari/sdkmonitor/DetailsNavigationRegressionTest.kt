package com.bernaferrari.sdkmonitor

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import org.junit.Rule
import org.junit.Test

class DetailsNavigationRegressionTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun missingPackageErrorOffersBackToAppList() {
        val resources = compose.activity.resources
        val missingPackage = "com.example.sdkmonitor.missing"
        MainActivity.appDetailsPendingIntent(compose.activity, missingPackage).send()

        val notFound = resources.getString(R.string.app_not_found)
        compose.waitUntil(15_000) {
            compose.onAllNodesWithText(notFound).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithText(notFound).assertExists()

        compose.onNodeWithContentDescription(resources.getString(R.string.back)).performClick()

        compose.waitUntil(15_000) {
            compose.onAllNodesWithText(notFound).fetchSemanticsNodes().isEmpty()
        }
        compose.onNodeWithText(notFound).assertDoesNotExist()
    }
}
