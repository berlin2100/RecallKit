package com.berlin2100.recallkit.data.settings

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.AppThemeOption
import com.berlin2100.recallkit.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

/**
 * DataStore Preferences implementation of [SettingsRepository]. Unknown stored
 * codes fall back safely to defaults so a partially written or legacy value can
 * never crash the UI.
 */
class DataStoreSettingsRepository(
    private val dataStore: DataStore<Preferences>,
    private val defaultLanguage: AppLanguage = AppLanguage.ENGLISH,
) : SettingsRepository {

    override fun observeSettings(): Flow<AppSettings> =
        dataStore.data
            .catch { error ->
                if (error is IOException) emit(emptyPreferences()) else throw error
            }
            .map { preferences -> preferences.toAppSettings() }

    override suspend fun getSettings(): AppSettings = observeSettings().first()

    override suspend fun setLanguage(language: AppLanguage) {
        dataStore.edit { preferences ->
            preferences[KEY_LANGUAGE] = language.code
        }
    }

    override suspend fun setTheme(theme: AppThemeOption) {
        dataStore.edit { preferences ->
            preferences[KEY_THEME] = theme.code
        }
    }

    override suspend fun replaceSettings(settings: AppSettings) {
        dataStore.edit { preferences ->
            preferences[KEY_LANGUAGE] = settings.language.code
            preferences[KEY_THEME] = settings.theme.code
        }
    }

    private fun Preferences.toAppSettings(): AppSettings =
        AppSettings(
            language = AppLanguage.fromCode(this[KEY_LANGUAGE]) ?: defaultLanguage,
            theme = AppThemeOption.fromCode(this[KEY_THEME]) ?: AppThemeOption.SYSTEM,
        )

    private companion object {
        val KEY_LANGUAGE = stringPreferencesKey("language")
        val KEY_THEME = stringPreferencesKey("theme")
    }
}
