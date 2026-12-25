package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppThemeOption
import com.berlin2100.recallkit.domain.repository.SettingsRepository

class SetLanguageUseCase(private val repository: SettingsRepository) {
    suspend operator fun invoke(language: AppLanguage) = repository.setLanguage(language)
}

class SetThemeUseCase(private val repository: SettingsRepository) {
    suspend operator fun invoke(theme: AppThemeOption) = repository.setTheme(theme)
}
