package com.berlin2100.recallkit.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.AppThemeOption
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.io.IOException

class DataStoreSettingsRepositoryTest {

    private class FakePreferencesDataStore(
        initial: Preferences = emptyPreferences(),
    ) : DataStore<Preferences> {
        private val state = MutableStateFlow(initial)

        var readFailure: Throwable? = null
        var updateFailure: Throwable? = null
        var updateCalls = 0

        override val data: Flow<Preferences> = flow {
            readFailure?.let { throw it }
            state.collect { value -> emit(value) }
        }

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences {
            updateFailure?.let { throw it }
            updateCalls += 1
            val updated = transform(state.value)
            state.value = updated
            return updated
        }

        fun peek(): Preferences = state.value
    }

    private val languageKey = stringPreferencesKey("language")
    private val themeKey = stringPreferencesKey("theme")

    @Test
    fun defaultsToEnglishAndSystemOnEmptyStore() = runBlocking {
        val repository = DataStoreSettingsRepository(FakePreferencesDataStore())

        val settings = repository.getSettings()

        assertEquals(AppSettings(AppLanguage.ENGLISH, AppThemeOption.SYSTEM), settings)
    }

    @Test
    fun defaultsToPersianWhenDefaultLanguageIsPersian() = runBlocking {
        val repository = DataStoreSettingsRepository(
            dataStore = FakePreferencesDataStore(),
            defaultLanguage = AppLanguage.PERSIAN,
        )

        val settings = repository.getSettings()

        assertEquals(AppLanguage.PERSIAN, settings.language)
        assertEquals(AppThemeOption.SYSTEM, settings.theme)
    }

    @Test
    fun setLanguageAndThemePersistAndEmitUpdates() = runBlocking {
        val dataStore = FakePreferencesDataStore()
        val repository = DataStoreSettingsRepository(dataStore)

        repository.setLanguage(AppLanguage.PERSIAN)
        repository.setTheme(AppThemeOption.DARK)

        assertEquals(
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK),
            repository.getSettings(),
        )
        assertEquals("fa", dataStore.peek()[languageKey])
        assertEquals("dark", dataStore.peek()[themeKey])
        assertEquals(2, dataStore.updateCalls)
        assertEquals(
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK),
            repository.observeSettings().first(),
        )
    }

    @Test
    fun replaceSettingsWritesBothPreferencesInOneUpdate() = runBlocking {
        val dataStore = FakePreferencesDataStore(
            preferencesOf(
                languageKey to "en",
                themeKey to "light",
            ),
        )
        val repository = DataStoreSettingsRepository(dataStore)

        repository.replaceSettings(AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK))

        assertEquals(1, dataStore.updateCalls)
        assertEquals("fa", dataStore.peek()[languageKey])
        assertEquals("dark", dataStore.peek()[themeKey])
        assertEquals(
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK),
            repository.getSettings(),
        )
    }

    @Test
    fun unknownStoredCodesFallBackSafelyToDefaults() = runBlocking {
        val dataStore = FakePreferencesDataStore(
            preferencesOf(
                languageKey to "xx",
                themeKey to "neon",
            ),
        )
        val repository = DataStoreSettingsRepository(
            dataStore = dataStore,
            defaultLanguage = AppLanguage.PERSIAN,
        )

        val settings = repository.getSettings()

        assertEquals(AppSettings(AppLanguage.PERSIAN, AppThemeOption.SYSTEM), settings)
    }

    @Test
    fun validStoredPreferencesAreReadCaseInsensitively() = runBlocking {
        val dataStore = FakePreferencesDataStore(
            preferencesOf(
                languageKey to "FA",
                themeKey to "Light",
            ),
        )
        val repository = DataStoreSettingsRepository(dataStore)

        val settings = repository.getSettings()

        assertEquals(AppSettings(AppLanguage.PERSIAN, AppThemeOption.LIGHT), settings)
    }

    @Test
    fun observedSettingsReactToExternalUpdates() = runBlocking {
        val dataStore = FakePreferencesDataStore()
        val repository = DataStoreSettingsRepository(dataStore)
        assertEquals(AppSettings(), repository.getSettings())

        repository.setTheme(AppThemeOption.DARK)

        assertEquals(AppThemeOption.DARK, repository.observeSettings().first().theme)
        repository.setLanguage(AppLanguage.PERSIAN)
        assertEquals(
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK),
            repository.observeSettings().first(),
        )
    }

    @Test
    fun ioReadFailureFallsBackToEmptyPreferences() = runBlocking {
        val dataStore = FakePreferencesDataStore()
        dataStore.readFailure = IOException("unreadable")

        val repository = DataStoreSettingsRepository(
            dataStore = dataStore,
            defaultLanguage = AppLanguage.PERSIAN,
        )

        assertEquals(
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.SYSTEM),
            repository.getSettings(),
        )
    }

    @Test
    fun nonIoReadFailureIsNotSwallowed() = runBlocking {
        val dataStore = FakePreferencesDataStore()
        dataStore.readFailure = IllegalStateException("unexpected")
        val repository = DataStoreSettingsRepository(dataStore)

        try {
            repository.getSettings()
            fail("Expected IllegalStateException")
        } catch (error: IllegalStateException) {
            assertTrue(error.message == "unexpected")
        }
    }

    @Test
    fun writeFailurePropagatesToCaller() = runBlocking {
        val dataStore = FakePreferencesDataStore()
        dataStore.updateFailure = IOException("disk full")
        val repository = DataStoreSettingsRepository(dataStore)

        val results = listOf<suspend () -> Unit>(
            { repository.setLanguage(AppLanguage.PERSIAN) },
            { repository.setTheme(AppThemeOption.DARK) },
            { repository.replaceSettings(AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK)) },
        )
        results.forEach { action ->
            try {
                action()
                fail("Expected IOException")
            } catch (error: IOException) {
                assertEquals("disk full", error.message)
            }
        }
        assertEquals(AppSettings(), repository.getSettings())
    }
}
