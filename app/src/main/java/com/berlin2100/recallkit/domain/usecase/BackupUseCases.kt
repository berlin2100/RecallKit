package com.berlin2100.recallkit.domain.usecase

import com.berlin2100.recallkit.domain.model.BackupExportTarget
import com.berlin2100.recallkit.domain.model.BackupImportSource
import com.berlin2100.recallkit.domain.model.BackupResult
import com.berlin2100.recallkit.domain.model.RestoreApplyResult
import com.berlin2100.recallkit.domain.model.RestorePreparationResult
import com.berlin2100.recallkit.domain.repository.BackupRepository

class CreateBackupUseCase(private val repository: BackupRepository) {
    suspend operator fun invoke(target: BackupExportTarget): BackupResult =
        repository.createBackup(target)
}

class PrepareRestoreUseCase(private val repository: BackupRepository) {
    suspend operator fun invoke(source: BackupImportSource): RestorePreparationResult =
        repository.prepareRestore(source)
}

class ApplyRestoreUseCase(private val repository: BackupRepository) {
    suspend operator fun invoke(preparedRestoreId: String): RestoreApplyResult =
        repository.applyRestore(preparedRestoreId)
}

class CancelRestoreUseCase(private val repository: BackupRepository) {
    suspend operator fun invoke(preparedRestoreId: String) =
        repository.cancelRestore(preparedRestoreId)
}
