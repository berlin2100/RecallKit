package com.berlin2100.recallkit.domain

import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.AppThemeOption
import com.berlin2100.recallkit.domain.model.BackupError
import com.berlin2100.recallkit.domain.model.BackupExportTarget
import com.berlin2100.recallkit.domain.model.BackupImportSource
import com.berlin2100.recallkit.domain.model.BackupResult
import com.berlin2100.recallkit.domain.model.PreparedRestore
import com.berlin2100.recallkit.domain.model.RestoreApplyResult
import com.berlin2100.recallkit.domain.model.RestoreError
import com.berlin2100.recallkit.domain.model.RestorePreparationResult
import com.berlin2100.recallkit.domain.usecase.ApplyRestoreUseCase
import com.berlin2100.recallkit.domain.usecase.CancelRestoreUseCase
import com.berlin2100.recallkit.domain.usecase.CreateBackupUseCase
import com.berlin2100.recallkit.domain.usecase.GetSettingsUseCase
import com.berlin2100.recallkit.domain.usecase.PrepareRestoreUseCase
import com.berlin2100.recallkit.domain.usecase.SetLanguageUseCase
import com.berlin2100.recallkit.domain.usecase.SetThemeUseCase
import com.berlin2100.recallkit.testing.BackupFixtures
import com.berlin2100.recallkit.testing.FakeBackupRepository
import com.berlin2100.recallkit.testing.FakeSettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class SettingsAndBackupUseCasesTest {

    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var backupRepository: FakeBackupRepository

    @Before
    fun setUp() {
        settingsRepository = FakeSettingsRepository(
            AppSettings(AppLanguage.ENGLISH, AppThemeOption.SYSTEM),
        )
        backupRepository = FakeBackupRepository()
    }

    @Test
    fun getSettingsEmitsRepositoryFlow() = runBlocking {
        val useCase = GetSettingsUseCase(settingsRepository)
        settingsRepository.settingsFlow.value =
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK)

        assertEquals(
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK),
            useCase().first(),
        )
    }

    @Test
    fun setLanguageAndThemeDelegateToRepository() = runBlocking {
        SetLanguageUseCase(settingsRepository)(AppLanguage.PERSIAN)
        SetThemeUseCase(settingsRepository)(AppThemeOption.DARK)

        assertEquals(listOf(AppLanguage.PERSIAN), settingsRepository.languageUpdates)
        assertEquals(listOf(AppThemeOption.DARK), settingsRepository.themeUpdates)
        assertEquals(
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK),
            settingsRepository.getSettings(),
        )
    }

    @Test
    fun createBackupDelegatesTargetAndReturnsResult() = runBlocking {
        val summary = BackupFixtures.sampleSummary()
        val success = BackupResult.Success(summary, 123L)
        backupRepository.createResult = success
        val target = BackupExportTarget("backup.rkbak") { null }

        val result = CreateBackupUseCase(backupRepository)(target)

        assertSame(success, result)
        assertEquals(listOf(target), backupRepository.createTargets)
    }

    @Test
    fun prepareRestoreDelegatesSourceAndReturnsResult() = runBlocking {
        val prepared = PreparedRestore("id-1", BackupFixtures.sampleSummary())
        val ready = RestorePreparationResult.Ready(prepared)
        backupRepository.prepareResult = ready
        val source = BackupImportSource("backup.rkbak") { null }

        val result = PrepareRestoreUseCase(backupRepository)(source)

        assertSame(ready, result)
        assertEquals(listOf(source), backupRepository.importSources)
    }

    @Test
    fun applyRestoreDelegatesPreparedId() = runBlocking {
        val success = RestoreApplyResult.Success(BackupFixtures.sampleSummary())
        backupRepository.applyResult = success

        val result = ApplyRestoreUseCase(backupRepository)("prepared-id")

        assertSame(success, result)
        assertEquals(listOf("prepared-id"), backupRepository.applyIds)
    }

    @Test
    fun cancelRestoreDelegatesPreparedId() = runBlocking {
        CancelRestoreUseCase(backupRepository)("prepared-id")

        assertEquals(listOf("prepared-id"), backupRepository.cancelIds)
    }

    @Test
    fun backupFailuresAreReturnedUnchanged() = runBlocking {
        backupRepository.createResult = BackupResult.Failure(BackupError.MISSING_PDF)
        backupRepository.prepareResult = RestorePreparationResult.Rejected(RestoreError.INVALID_FORMAT)
        backupRepository.applyResult = RestoreApplyResult.Failure(RestoreError.NOT_PREPARED)

        assertEquals(
            BackupResult.Failure(BackupError.MISSING_PDF),
            CreateBackupUseCase(backupRepository)(BackupExportTarget("a.rkbak") { null }),
        )
        assertEquals(
            RestorePreparationResult.Rejected(RestoreError.INVALID_FORMAT),
            PrepareRestoreUseCase(backupRepository)(BackupImportSource("a.rkbak") { null }),
        )
        assertTrue(
            ApplyRestoreUseCase(backupRepository)("id") is RestoreApplyResult.Failure,
        )
    }
}
