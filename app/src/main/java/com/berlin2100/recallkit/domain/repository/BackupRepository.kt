package com.berlin2100.recallkit.domain.repository

import com.berlin2100.recallkit.domain.model.BackupExportTarget
import com.berlin2100.recallkit.domain.model.BackupImportSource
import com.berlin2100.recallkit.domain.model.BackupResult
import com.berlin2100.recallkit.domain.model.RestoreApplyResult
import com.berlin2100.recallkit.domain.model.RestorePreparationResult

/**
 * Offline full-data backup and restore boundary. Restore is split into
 * validation/staging and explicit confirmation so existing data is never
 * replaced without user consent.
 */
interface BackupRepository {
    suspend fun createBackup(target: BackupExportTarget): BackupResult

    suspend fun prepareRestore(source: BackupImportSource): RestorePreparationResult

    suspend fun applyRestore(preparedRestoreId: String): RestoreApplyResult

    suspend fun cancelRestore(preparedRestoreId: String)
}
