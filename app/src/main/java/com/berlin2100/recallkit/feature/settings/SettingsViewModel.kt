package com.berlin2100.recallkit.feature.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppSettings
import com.berlin2100.recallkit.domain.model.AppThemeOption
import com.berlin2100.recallkit.domain.model.BackupError
import com.berlin2100.recallkit.domain.model.BackupExportTarget
import com.berlin2100.recallkit.domain.model.BackupImportSource
import com.berlin2100.recallkit.domain.model.BackupResult
import com.berlin2100.recallkit.domain.model.BackupSummary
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface SettingsNotice {
    data class BackupSucceeded(
        val summary: BackupSummary,
        val sizeBytes: Long,
    ) : SettingsNotice

    data class BackupFailed(val error: BackupError) : SettingsNotice

    data class RestoreRejected(val error: RestoreError) : SettingsNotice

    data class RestoreSucceeded(val summary: BackupSummary) : SettingsNotice

    data class RestoreFailed(val error: RestoreError) : SettingsNotice

    data object SettingsUpdateFailed : SettingsNotice
}

enum class SettingsOperation {
    IDLE,
    EXPORTING,
    PREPARING_RESTORE,
    RESTORING,
}

data class SettingsUiState(
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
    val settings: AppSettings = AppSettings(),
    val appVersion: String = "",
    val operation: SettingsOperation = SettingsOperation.IDLE,
    val pendingRestore: PreparedRestore? = null,
    val notice: SettingsNotice? = null,
) {
    val isBusy: Boolean
        get() = operation != SettingsOperation.IDLE

    val canEditSettings: Boolean
        get() = !isLoading && !loadFailed && !isBusy && pendingRestore == null

    val canStartBackupOrRestore: Boolean
        get() = !isLoading && !loadFailed && !isBusy && pendingRestore == null
}

/**
 * Coordinates persisted preferences and the staged offline backup/restore
 * workflow. Restore never applies data until [onConfirmRestore] is invoked
 * from the explicit confirmation dialog.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SettingsViewModel(
    private val getSettingsUseCase: GetSettingsUseCase,
    private val setLanguageUseCase: SetLanguageUseCase,
    private val setThemeUseCase: SetThemeUseCase,
    private val createBackupUseCase: CreateBackupUseCase,
    private val prepareRestoreUseCase: PrepareRestoreUseCase,
    private val applyRestoreUseCase: ApplyRestoreUseCase,
    private val cancelRestoreUseCase: CancelRestoreUseCase,
    private val appVersion: String,
) : ViewModel() {

    private data class ScreenState(
        val operation: SettingsOperation = SettingsOperation.IDLE,
        val pendingRestore: PreparedRestore? = null,
        val notice: SettingsNotice? = null,
    )

    private sealed interface SettingsLoad {
        data object Loading : SettingsLoad
        data class Success(val settings: AppSettings) : SettingsLoad
        data object Error : SettingsLoad
    }

    private val retryTrigger = MutableStateFlow(0)
    private val screenState = MutableStateFlow(ScreenState())

    private val settingsLoad: Flow<SettingsLoad> = retryTrigger.flatMapLatest {
        getSettingsUseCase()
            .map<AppSettings, SettingsLoad> { SettingsLoad.Success(it) }
            .onStart { emit(SettingsLoad.Loading) }
            .catch { error ->
                if (error is CancellationException) throw error
                emit(SettingsLoad.Error)
            }
    }

    val uiState: StateFlow<SettingsUiState> = combine(settingsLoad, screenState) { load, screen ->
        when (load) {
            SettingsLoad.Loading -> SettingsUiState(
                isLoading = true,
                appVersion = appVersion,
                operation = screen.operation,
                pendingRestore = screen.pendingRestore,
                notice = screen.notice,
            )

            SettingsLoad.Error -> SettingsUiState(
                isLoading = false,
                loadFailed = true,
                appVersion = appVersion,
                operation = screen.operation,
                pendingRestore = screen.pendingRestore,
                notice = screen.notice,
            )

            is SettingsLoad.Success -> SettingsUiState(
                isLoading = false,
                settings = load.settings,
                appVersion = appVersion,
                operation = screen.operation,
                pendingRestore = screen.pendingRestore,
                notice = screen.notice,
            )
        }
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SettingsUiState(appVersion = appVersion),
    )

    fun onRetry() {
        retryTrigger.update { it + 1 }
    }

    fun onLanguageSelected(language: AppLanguage) {
        if (screenState.value.operation != SettingsOperation.IDLE ||
            screenState.value.pendingRestore != null
        ) {
            return
        }
        viewModelScope.launch {
            try {
                setLanguageUseCase(language)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                screenState.update {
                    it.copy(notice = SettingsNotice.SettingsUpdateFailed)
                }
            }
        }
    }

    fun onThemeSelected(theme: AppThemeOption) {
        if (screenState.value.operation != SettingsOperation.IDLE ||
            screenState.value.pendingRestore != null
        ) {
            return
        }
        viewModelScope.launch {
            try {
                setThemeUseCase(theme)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                screenState.update {
                    it.copy(notice = SettingsNotice.SettingsUpdateFailed)
                }
            }
        }
    }

    fun onBackupRequested(target: BackupExportTarget) {
        if (screenState.value.operation != SettingsOperation.IDLE ||
            screenState.value.pendingRestore != null
        ) {
            return
        }
        screenState.update {
            it.copy(operation = SettingsOperation.EXPORTING, notice = null)
        }
        viewModelScope.launch {
            val result = try {
                createBackupUseCase(target)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                BackupResult.Failure(BackupError.WRITE_FAILED)
            }
            val notice = when (result) {
                is BackupResult.Success ->
                    SettingsNotice.BackupSucceeded(result.summary, result.sizeBytes)
                is BackupResult.Failure -> SettingsNotice.BackupFailed(result.error)
            }
            screenState.update {
                it.copy(operation = SettingsOperation.IDLE, notice = notice)
            }
        }
    }

    fun onBackupPickerFailed() {
        if (screenState.value.operation != SettingsOperation.IDLE) return
        screenState.update {
            it.copy(notice = SettingsNotice.BackupFailed(BackupError.UNREADABLE_TARGET))
        }
    }

    fun onRestoreRequested(source: BackupImportSource) {
        if (screenState.value.operation != SettingsOperation.IDLE ||
            screenState.value.pendingRestore != null
        ) {
            return
        }
        screenState.update {
            it.copy(operation = SettingsOperation.PREPARING_RESTORE, notice = null)
        }
        viewModelScope.launch {
            val result = try {
                prepareRestoreUseCase(source)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RestorePreparationResult.Rejected(RestoreError.UNREADABLE_SOURCE)
            }
            when (result) {
                is RestorePreparationResult.Ready -> screenState.update {
                    it.copy(
                        operation = SettingsOperation.IDLE,
                        pendingRestore = result.prepared,
                        notice = null,
                    )
                }

                is RestorePreparationResult.Rejected -> screenState.update {
                    it.copy(
                        operation = SettingsOperation.IDLE,
                        notice = SettingsNotice.RestoreRejected(result.error),
                    )
                }
            }
        }
    }

    fun onRestorePickerFailed() {
        if (screenState.value.operation != SettingsOperation.IDLE) return
        screenState.update {
            it.copy(notice = SettingsNotice.RestoreRejected(RestoreError.UNREADABLE_SOURCE))
        }
    }

    fun onConfirmRestore() {
        val prepared = screenState.value.pendingRestore ?: return
        if (screenState.value.operation != SettingsOperation.IDLE) return
        screenState.update {
            it.copy(
                pendingRestore = null,
                operation = SettingsOperation.RESTORING,
                notice = null,
            )
        }
        viewModelScope.launch {
            val result = try {
                applyRestoreUseCase(prepared.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                RestoreApplyResult.Failure(RestoreError.APPLY_FAILED)
            }
            val notice = when (result) {
                is RestoreApplyResult.Success -> SettingsNotice.RestoreSucceeded(result.summary)
                is RestoreApplyResult.Failure -> SettingsNotice.RestoreFailed(result.error)
            }
            screenState.update {
                it.copy(operation = SettingsOperation.IDLE, notice = notice)
            }
        }
    }

    fun onCancelRestore() {
        val prepared = screenState.value.pendingRestore ?: return
        if (screenState.value.operation != SettingsOperation.IDLE) return
        screenState.update { it.copy(pendingRestore = null) }
        viewModelScope.launch {
            try {
                cancelRestoreUseCase(prepared.id)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // Staging cleanup is best-effort and never touches user data.
            }
        }
    }

    fun onNoticeDismissed() {
        screenState.update { it.copy(notice = null) }
    }
}
