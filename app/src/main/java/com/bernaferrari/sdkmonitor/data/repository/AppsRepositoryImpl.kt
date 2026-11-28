package com.bernaferrari.sdkmonitor.data.repository

import android.content.Context
import com.bernaferrari.sdkmonitor.data.source.local.AppDatabase
import com.bernaferrari.sdkmonitor.domain.repository.AppsRepository
import com.bernaferrari.sdkmonitor.extensions.convertTimestampToDate
import org.koin.core.annotation.Single

/**
 * Android [AppsRepository] — thin shell over shared [RoomAppsRepository] (commonMain Room 3)
 * with locale-aware timestamp formatting.
 */
@Single(binds = [AppsRepository::class])
class AppsRepositoryImpl(
    database: AppDatabase,
    context: Context,
) : AppsRepository by RoomAppsRepository(
        database = database,
        formatTimestamp = { ts -> ts.convertTimestampToDate(context) },
    )
