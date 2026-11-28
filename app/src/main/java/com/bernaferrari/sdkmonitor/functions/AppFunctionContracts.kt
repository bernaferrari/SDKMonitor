package com.bernaferrari.sdkmonitor.functions

import androidx.appfunctions.AppFunctionSerializable

/** SDK levels for an installed Android app. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AppTargetSdk(
    val packageName: String,
    val appName: String,
    val targetSdk: Int,
    val androidVersion: String,
    val minSdk: Int,
)

/** Installed apps that matched the request. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class AppTargetSdkSummary(
    val apps: List<AppTargetSdk>,
)

/** The exact app name, partial name, or package name to look up. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class LookupAppParams(
    val query: String,
)

/** Text to match against installed app names and package names, with an optional result limit. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SearchAppsParams(
    val query: String,
    val limit: Int = 10,
)

/** An exclusive Android API threshold and an optional result limit. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class ListAppsBelowTargetSdkParams(
    val targetSdk: Int,
    val limit: Int = 20,
)

/** An optional limit on how many SDK changes to return. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class RecentSdkChangesParams(
    val limit: Int = 10,
)

/** One app’s recorded target SDK change and its update time in epoch milliseconds. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SdkChange(
    val packageName: String,
    val appName: String,
    val oldTargetSdk: Int?,
    val newTargetSdk: Int,
    val timestamp: Long,
)

/** Recorded target SDK changes, newest first. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class RecentSdkChangesResult(
    val changes: List<SdkChange>,
)

/** The number of tracked installed apps that target one Android API level. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SdkDistributionEntry(
    val targetSdk: Int,
    val androidVersion: String,
    val appCount: Int,
)

/** The number of tracked installed apps and their counts by target SDK. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class SdkDistribution(
    val totalApps: Int,
    val entries: List<SdkDistributionEntry>,
)

/** The exact Android package name whose details the user wants to open. */
@AppFunctionSerializable(isDescribedByKDoc = true)
data class OpenAppDetailsParams(
    val packageName: String,
)
