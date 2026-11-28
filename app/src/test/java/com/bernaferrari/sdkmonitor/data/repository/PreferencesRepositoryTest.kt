package com.bernaferrari.sdkmonitor.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.bernaferrari.sdkmonitor.domain.AppFilter
import com.bernaferrari.sdkmonitor.domain.logic.SyncInterval
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PreferencesRepositoryTest {
    @Test
    fun unknownFilterFallsBackAndSyncSettingsAreWrittenTogether() =
        runBlocking {
            val store = TestDataStore(preferencesOf(stringPreferencesKey("app_filter") to "OLD_FILTER"))
            val repository = PreferencesRepositoryImpl(store)
            val initial = repository.getUserPreferences().first()
            assertEquals(AppFilter.USER_APPS, initial.appFilter)
            assertFalse(initial.backgroundSync)
            assertEquals(SyncInterval.DEFAULT, initial.syncInterval)

            repository.updateSyncSettings(true, "2h")

            assertEquals(1, store.writes)
            val saved = repository.getUserPreferences().first()
            assertTrue(saved.backgroundSync)
            assertEquals("2h", saved.syncInterval)
        }

    private class TestDataStore(
        initial: Preferences,
    ) : DataStore<Preferences> {
        override val data = MutableStateFlow(initial)
        var writes = 0
            private set

        override suspend fun updateData(transform: suspend (Preferences) -> Preferences): Preferences {
            val updated = transform(data.value)
            writes++
            data.value = updated
            return updated
        }
    }
}
