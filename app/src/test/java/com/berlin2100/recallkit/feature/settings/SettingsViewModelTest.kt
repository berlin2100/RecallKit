package com.berlin2100.recallkit.feature.settings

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
import com.berlin2100.recallkit.testing.MainDispatcherRule
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private lateinit var settingsRepository: FakeSettingsRepository
    private lateinit var backupRepository: FakeBackupRepository

    @Before
    fun setUp() {
        settingsRepository = FakeSettingsRepository(
            AppSettings(AppLanguage.ENGLISH, AppThemeOption.SYSTEM),
        )
        backupRepository = FakeBackupRepository()
    }

    private fun createViewModel(appVersion: String = "0.5.0"): SettingsViewModel =
        SettingsViewModel(
            getSettingsUseCase = GetSettingsUseCase(settingsRepository),
            setLanguageUseCase = SetLanguageUseCase(settingsRepository),
            setThemeUseCase = SetThemeUseCase(settingsRepository),
            createBackupUseCase = CreateBackupUseCase(backupRepository),
            prepareRestoreUseCase = PrepareRestoreUseCase(backupRepository),
            applyRestoreUseCase = ApplyRestoreUseCase(backupRepository),
            cancelRestoreUseCase = CancelRestoreUseCase(backupRepository),
            appVersion = appVersion,
        )

    private fun TestScope.startCollecting(viewModel: SettingsViewModel) {
        backgroundScope.launch { viewModel.uiState.collect { } }
    }

    private fun target() = BackupExportTarget("backup.rkbak") { null }

    private fun source() = BackupImportSource("backup.rkbak") { null }

    private fun prepared(id: String = "11111111-1111-1111-1111-111111111111") =
        PreparedRestore(id = id, summary = BackupFixtures.sampleSummary())

    @Test
    fun startsLoadingWithAppVersionThenShowsPersistedSettings() = runTest(mainDispatcherRule.dispatcher) {
        settingsRepository.settingsFlow.value =
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.DARK)
        val viewModel = createViewModel()
        assertEquals("0.5.0", viewModel.uiState.value.appVersion)
        assertTrue(viewModel.uiState.value.isLoading)

        startCollecting(viewModel)
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.isLoading)
        assertFalse(state.loadFailed)
        assertEquals("0.5.0", state.appVersion)
        assertEquals(AppLanguage.PERSIAN, state.settings.language)
        assertEquals(AppThemeOption.DARK, state.settings.theme)
    }

    @Test
    fun loadFailureShowsRetryStateAndRetryRecovers() = runTest(mainDispatcherRule.dispatcher) {
        settingsRepository.observeFailure = IllegalStateException("datastore failed")
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        assertTrue(viewModel.uiState.value.loadFailed)
        assertFalse(viewModel.uiState.value.isLoading)
        assertFalse(viewModel.uiState.value.canEditSettings)
        assertFalse(viewModel.uiState.value.canStartBackupOrRestore)

        settingsRepository.observeFailure = null
        settingsRepository.settingsFlow.value =
            AppSettings(AppLanguage.PERSIAN, AppThemeOption.LIGHT)
        viewModel.onRetry()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertFalse(state.loadFailed)
        assertEquals(AppLanguage.PERSIAN, state.settings.language)
        assertEquals(AppThemeOption.LIGHT, state.settings.theme)
        assertTrue(state.canEditSettings)
    }

    @Test
    fun selectingLanguageAndThemePersistsThroughUseCases() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onLanguageSelected(AppLanguage.PERSIAN)
        advanceUntilIdle()
        assertEquals(listOf(AppLanguage.PERSIAN), settingsRepository.languageUpdates)
        assertEquals(AppLanguage.PERSIAN, viewModel.uiState.value.settings.language)
        assertNull(viewModel.uiState.value.notice)

        viewModel.onThemeSelected(AppThemeOption.DARK)
        advanceUntilIdle()
        assertEquals(listOf(AppThemeOption.DARK), settingsRepository.themeUpdates)
        assertEquals(AppThemeOption.DARK, viewModel.uiState.value.settings.theme)
        assertNull(viewModel.uiState.value.notice)
    }

    @Test
    fun settingsUpdateFailureShowsNoticeAndCanBeDismissed() = runTest(mainDispatcherRule.dispatcher) {
        settingsRepository.setFailure = IllegalStateException("write failed")
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onLanguageSelected(AppLanguage.PERSIAN)
        advanceUntilIdle()

        assertEquals(
            SettingsNotice.SettingsUpdateFailed,
            viewModel.uiState.value.notice,
        )
        assertEquals(AppLanguage.ENGLISH, viewModel.uiState.value.settings.language)
        assertTrue(settingsRepository.languageUpdates.isEmpty())
        assertFalse(viewModel.uiState.value.isBusy)

        viewModel.onNoticeDismissed()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.notice)
    }

    @Test
    fun themeUpdateFailureShowsNotice() = runTest(mainDispatcherRule.dispatcher) {
        settingsRepository.setFailure = IllegalStateException("write failed")
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onThemeSelected(AppThemeOption.DARK)
        advanceUntilIdle()

        assertEquals(
            SettingsNotice.SettingsUpdateFailed,
            viewModel.uiState.value.notice,
        )
        assertEquals(AppThemeOption.SYSTEM, viewModel.uiState.value.settings.theme)
        assertTrue(settingsRepository.themeUpdates.isEmpty())
    }

    @Test
    fun backupShowsBusyStateBlocksConcurrentRequestsAndShowsSuccess() =
        runTest(mainDispatcherRule.dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val summary = BackupFixtures.sampleSummary()
            backupRepository.createGate = gate
            backupRepository.createResult = BackupResult.Success(summary, 2048L)
            val viewModel = createViewModel()
            startCollecting(viewModel)
            advanceUntilIdle()
            val backupTarget = target()

            viewModel.onBackupRequested(backupTarget)
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isBusy)
            assertEquals(SettingsOperation.EXPORTING, viewModel.uiState.value.operation)
            assertFalse(viewModel.uiState.value.canEditSettings)
            assertFalse(viewModel.uiState.value.canStartBackupOrRestore)

            viewModel.onBackupRequested(target())
            viewModel.onLanguageSelected(AppLanguage.PERSIAN)
            viewModel.onBackupPickerFailed()
            advanceUntilIdle()
            assertEquals(1, backupRepository.createTargets.size)
            assertTrue(settingsRepository.languageUpdates.isEmpty())
            assertNull(viewModel.uiState.value.notice)

            gate.complete(Unit)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isBusy)
            assertEquals(SettingsOperation.IDLE, state.operation)
            assertEquals(
                SettingsNotice.BackupSucceeded(summary, 2048L),
                state.notice,
            )

            viewModel.onNoticeDismissed()
            advanceUntilIdle()
            assertNull(viewModel.uiState.value.notice)
        }

    @Test
    fun backupFailureShowsSpecificErrorNotice() = runTest(mainDispatcherRule.dispatcher) {
        backupRepository.createResult = BackupResult.Failure(BackupError.MISSING_PDF)
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onBackupRequested(target())
        advanceUntilIdle()

        assertEquals(
            SettingsNotice.BackupFailed(BackupError.MISSING_PDF),
            viewModel.uiState.value.notice,
        )
        assertEquals(SettingsOperation.IDLE, viewModel.uiState.value.operation)
    }

    @Test
    fun backupExceptionMapsToWriteFailedNotice() = runTest(mainDispatcherRule.dispatcher) {
        backupRepository.createFailure = IllegalStateException("unexpected")
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onBackupRequested(target())
        advanceUntilIdle()

        assertEquals(
            SettingsNotice.BackupFailed(BackupError.WRITE_FAILED),
            viewModel.uiState.value.notice,
        )
    }

    @Test
    fun backupPickerFailureShowsUnreadableTargetNotice() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onBackupPickerFailed()
        advanceUntilIdle()

        assertEquals(
            SettingsNotice.BackupFailed(BackupError.UNREADABLE_TARGET),
            viewModel.uiState.value.notice,
        )
        assertTrue(backupRepository.createTargets.isEmpty())
    }

    @Test
    fun preparedRestoreWaitsForConfirmationWithoutApplyingOrEditing() =
        runTest(mainDispatcherRule.dispatcher) {
            val restore = prepared()
            backupRepository.prepareResult = RestorePreparationResult.Ready(restore)
            backupRepository.applyResult = RestoreApplyResult.Success(restore.summary)
            val viewModel = createViewModel()
            startCollecting(viewModel)
            advanceUntilIdle()
            val restoreSource = source()

            viewModel.onRestoreRequested(restoreSource)
            advanceUntilIdle()

            val pendingState = viewModel.uiState.value
            assertEquals(restore, pendingState.pendingRestore)
            assertFalse(pendingState.isBusy)
            assertFalse(pendingState.canEditSettings)
            assertFalse(pendingState.canStartBackupOrRestore)
            assertNull(pendingState.notice)
            assertEquals(listOf(restoreSource), backupRepository.importSources)
            assertTrue(backupRepository.applyIds.isEmpty())

            // All editing and new backup requests are blocked while awaiting confirmation.
            viewModel.onLanguageSelected(AppLanguage.PERSIAN)
            viewModel.onThemeSelected(AppThemeOption.DARK)
            viewModel.onBackupRequested(target())
            viewModel.onRestoreRequested(source())
            advanceUntilIdle()
            assertTrue(settingsRepository.languageUpdates.isEmpty())
            assertTrue(settingsRepository.themeUpdates.isEmpty())
            assertTrue(backupRepository.createTargets.isEmpty())
            assertEquals(1, backupRepository.importSources.size)
            assertTrue(backupRepository.applyIds.isEmpty())
        }

    @Test
    fun restorePreparationRejectionShowsNoticeAndNoPendingRestore() =
        runTest(mainDispatcherRule.dispatcher) {
            backupRepository.prepareResult =
                RestorePreparationResult.Rejected(RestoreError.CORRUPTED_ARCHIVE)
            val viewModel = createViewModel()
            startCollecting(viewModel)
            advanceUntilIdle()

            viewModel.onRestoreRequested(source())
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertNull(state.pendingRestore)
            assertFalse(state.isBusy)
            assertEquals(
                SettingsNotice.RestoreRejected(RestoreError.CORRUPTED_ARCHIVE),
                state.notice,
            )
            assertTrue(backupRepository.applyIds.isEmpty())
        }

    @Test
    fun restorePreparationExceptionMapsToUnreadableSource() =
        runTest(mainDispatcherRule.dispatcher) {
            backupRepository.prepareFailure = IllegalStateException("unexpected")
            val viewModel = createViewModel()
            startCollecting(viewModel)
            advanceUntilIdle()

            viewModel.onRestoreRequested(source())
            advanceUntilIdle()

            assertEquals(
                SettingsNotice.RestoreRejected(RestoreError.UNREADABLE_SOURCE),
                viewModel.uiState.value.notice,
            )
            assertNull(viewModel.uiState.value.pendingRestore)
        }

    @Test
    fun restorePreparationShowsBusyStateAndBlocksConcurrentRequests() =
        runTest(mainDispatcherRule.dispatcher) {
            val gate = CompletableDeferred<Unit>()
            backupRepository.prepareGate = gate
            backupRepository.prepareResult =
                RestorePreparationResult.Rejected(RestoreError.INVALID_FORMAT)
            val viewModel = createViewModel()
            startCollecting(viewModel)
            advanceUntilIdle()

            viewModel.onRestoreRequested(source())
            advanceUntilIdle()

            assertTrue(viewModel.uiState.value.isBusy)
            assertEquals(
                SettingsOperation.PREPARING_RESTORE,
                viewModel.uiState.value.operation,
            )
            assertFalse(viewModel.uiState.value.canEditSettings)
            assertFalse(viewModel.uiState.value.canStartBackupOrRestore)

            viewModel.onRestoreRequested(source())
            viewModel.onRestorePickerFailed()
            viewModel.onConfirmRestore()
            viewModel.onCancelRestore()
            viewModel.onBackupRequested(target())
            advanceUntilIdle()
            assertEquals(1, backupRepository.importSources.size)
            assertTrue(backupRepository.createTargets.isEmpty())
            assertTrue(backupRepository.applyIds.isEmpty())
            assertTrue(backupRepository.cancelIds.isEmpty())
            assertNull(viewModel.uiState.value.notice)

            gate.complete(Unit)
            advanceUntilIdle()

            assertEquals(
                SettingsNotice.RestoreRejected(RestoreError.INVALID_FORMAT),
                viewModel.uiState.value.notice,
            )
            assertEquals(SettingsOperation.IDLE, viewModel.uiState.value.operation)
        }

    @Test
    fun restorePickerFailureShowsUnreadableNotice() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onRestorePickerFailed()
        advanceUntilIdle()

        assertEquals(
            SettingsNotice.RestoreRejected(RestoreError.UNREADABLE_SOURCE),
            viewModel.uiState.value.notice,
        )
        assertTrue(backupRepository.importSources.isEmpty())
    }

    @Test
    fun confirmingRestoreAppliesPreparedIdShowsBusyThenSuccess() =
        runTest(mainDispatcherRule.dispatcher) {
            val restore = prepared()
            val applyGate = CompletableDeferred<Unit>()
            backupRepository.prepareResult = RestorePreparationResult.Ready(restore)
            backupRepository.applyGate = applyGate
            backupRepository.applyResult = RestoreApplyResult.Success(restore.summary)
            val viewModel = createViewModel()
            startCollecting(viewModel)
            advanceUntilIdle()

            viewModel.onRestoreRequested(source())
            advanceUntilIdle()
            viewModel.onConfirmRestore()
            advanceUntilIdle()

            val busyState = viewModel.uiState.value
            assertNull(busyState.pendingRestore)
            assertTrue(busyState.isBusy)
            assertEquals(SettingsOperation.RESTORING, busyState.operation)
            assertFalse(busyState.canEditSettings)
            assertFalse(busyState.canStartBackupOrRestore)
            assertEquals(listOf(restore.id), backupRepository.applyIds)

            viewModel.onConfirmRestore()
            viewModel.onLanguageSelected(AppLanguage.PERSIAN)
            viewModel.onBackupRequested(target())
            advanceUntilIdle()
            assertEquals(1, backupRepository.applyIds.size)
            assertTrue(settingsRepository.languageUpdates.isEmpty())
            assertTrue(backupRepository.createTargets.isEmpty())

            applyGate.complete(Unit)
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertFalse(state.isBusy)
            assertEquals(SettingsOperation.IDLE, state.operation)
            assertEquals(SettingsNotice.RestoreSucceeded(restore.summary), state.notice)
        }

    @Test
    fun confirmingRestoreFailureShowsFailureNotice() = runTest(mainDispatcherRule.dispatcher) {
        val restore = prepared()
        backupRepository.prepareResult = RestorePreparationResult.Ready(restore)
        backupRepository.applyResult =
            RestoreApplyResult.Failure(RestoreError.APPLY_FAILED)
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onRestoreRequested(source())
        advanceUntilIdle()
        viewModel.onConfirmRestore()
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(SettingsNotice.RestoreFailed(RestoreError.APPLY_FAILED), state.notice)
        assertEquals(SettingsOperation.IDLE, state.operation)
        assertNull(state.pendingRestore)
    }

    @Test
    fun confirmingRestoreExceptionMapsToApplyFailed() = runTest(mainDispatcherRule.dispatcher) {
        val restore = prepared()
        backupRepository.prepareResult = RestorePreparationResult.Ready(restore)
        backupRepository.applyFailure = IllegalStateException("unexpected")
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onRestoreRequested(source())
        advanceUntilIdle()
        viewModel.onConfirmRestore()
        advanceUntilIdle()

        assertEquals(
            SettingsNotice.RestoreFailed(RestoreError.APPLY_FAILED),
            viewModel.uiState.value.notice,
        )
    }

    @Test
    fun confirmAndCancelWithoutPendingRestoreDoNothing() = runTest(mainDispatcherRule.dispatcher) {
        val viewModel = createViewModel()
        startCollecting(viewModel)
        advanceUntilIdle()

        viewModel.onConfirmRestore()
        viewModel.onCancelRestore()
        advanceUntilIdle()

        assertTrue(backupRepository.applyIds.isEmpty())
        assertTrue(backupRepository.cancelIds.isEmpty())
        assertNull(viewModel.uiState.value.notice)
        assertEquals(SettingsOperation.IDLE, viewModel.uiState.value.operation)
    }

    @Test
    fun cancellingPendingRestoreClearsDialogAndCleansStaging() =
        runTest(mainDispatcherRule.dispatcher) {
            val restore = prepared()
            backupRepository.prepareResult = RestorePreparationResult.Ready(restore)
            val viewModel = createViewModel()
            startCollecting(viewModel)
            advanceUntilIdle()

            viewModel.onRestoreRequested(source())
            advanceUntilIdle()
            assertEquals(restore, viewModel.uiState.value.pendingRestore)

            viewModel.onCancelRestore()
            advanceUntilIdle()

            val state = viewModel.uiState.value
            assertNull(state.pendingRestore)
            assertFalse(state.isBusy)
            assertTrue(state.canEditSettings)
            assertTrue(state.canStartBackupOrRestore)
            assertNull(state.notice)
            assertEquals(listOf(restore.id), backupRepository.cancelIds)

            viewModel.onConfirmRestore()
            advanceUntilIdle()
            assertTrue(backupRepository.applyIds.isEmpty())
        }

    @Test
    fun cancelCleanupFailureIsIgnoredAndDialogStillCloses() =
        runTest(mainDispatcherRule.dispatcher) {
            val restore = prepared()
            backupRepository.prepareResult = RestorePreparationResult.Ready(restore)
            backupRepository.cancelFailure = IllegalStateException("cleanup failed")
            val viewModel = createViewModel()
            startCollecting(viewModel)
            advanceUntilIdle()

            viewModel.onRestoreRequested(source())
            advanceUntilIdle()
            viewModel.onCancelRestore()
            advanceUntilIdle()

            assertNull(viewModel.uiState.value.pendingRestore)
            assertNull(viewModel.uiState.value.notice)
            assertFalse(viewModel.uiState.value.isBusy)
            assertEquals(listOf(restore.id), backupRepository.cancelIds)
        }
}
