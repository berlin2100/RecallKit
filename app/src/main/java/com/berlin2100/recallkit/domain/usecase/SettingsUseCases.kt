package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow

class GetSettingsUseCase(private val repository: SettingsRepository) {
    operator fun invoke(): Flow<AppSettings> = repository.observeSettings()
}
