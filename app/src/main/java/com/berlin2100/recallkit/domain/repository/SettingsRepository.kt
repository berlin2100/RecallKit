package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.AppThemeOption
import kotlinx.coroutines.flow.Flow

/** Persists user-visible language and theme preferences offline. */
interface SettingsRepository {
    /** Emits the current settings and every later update. */
    fun observeSettings(): Flow<AppSettings>

    /** Loads a one-shot snapshot for backup creation. */
    suspend fun getSettings(): AppSettings

    suspend fun setLanguage(language: AppLanguage)

    suspend fun setTheme(theme: AppThemeOption)

    /** Replaces both preferences atomically (used by validated backup restore). */
    suspend fun replaceSettings(settings: AppSettings)
}
