package com.berlin2100.recallkit.feature.settings

import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.berlin2100.recallkit.R
import com.berlin2100.recallkit.core.ui.components.ErrorState
import com.berlin2100.recallkit.core.ui.components.GradientActionButton
import com.berlin2100.recallkit.core.ui.components.GradientIconBadge
import com.berlin2100.recallkit.core.ui.components.LoadingState
import com.berlin2100.recallkit.core.ui.components.RecallCard
import com.berlin2100.recallkit.core.ui.components.RecallGlyphs
import com.berlin2100.recallkit.core.ui.components.RecallTopAppBar
import com.berlin2100.recallkit.core.ui.components.TonalActionButton
import com.berlin2100.recallkit.core.ui.components.recallScreenBackground
import com.berlin2100.recallkit.core.ui.theme.RecallTheme
import com.berlin2100.recallkit.domain.model.AppLanguage
import com.berlin2100.recallkit.domain.model.AppThemeOption
import com.berlin2100.recallkit.domain.model.BackupError
import com.berlin2100.recallkit.domain.model.BackupExportTarget
import com.berlin2100.recallkit.domain.model.BackupImportSource
import com.berlin2100.recallkit.domain.model.RestoreError
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val BACKUP_MIME_TYPE = "application/octet-stream"

@Composable
fun SettingsScreen(
    uiState: SettingsUiState,
    onBackClick: () -> Unit,
    onRetry: () -> Unit,
    onLanguageSelected: (AppLanguage) -> Unit,
    onThemeSelected: (AppThemeOption) -> Unit,
    onBackupRequested: (BackupExportTarget) -> Unit,
    onRestoreRequested: (BackupImportSource) -> Unit,
    onConfirmRestore: () -> Unit,
    onCancelRestore: () -> Unit,
    onNoticeDismissed: () -> Unit,
    onBackupPickerFailed: () -> Unit,
    onRestorePickerFailed: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val resolver = LocalContext.current.contentResolver
    val backupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(BACKUP_MIME_TYPE),
    ) { uri ->
        if (uri != null) {
            onBackupRequested(
                BackupExportTarget(
                    displayName = null,
                    openOutputStream = {
                        runCatching { resolver.openOutputStream(uri, "wt") }.getOrNull()
                    },
                ),
            )
        }
    }
    val restoreLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            onRestoreRequested(
                BackupImportSource(
                    displayName = null,
                    openInputStream = {
                        runCatching { resolver.openInputStream(uri) }.getOrNull()
                    },
                ),
            )
        }
    }
    val launchBackup: () -> Unit = {
        if (uiState.canStartBackupOrRestore) {
            val suggestedName = "recallkit-backup-${
                SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date())
            }.rkbak"
            val launched = runCatching { backupLauncher.launch(suggestedName) }.isSuccess
            if (!launched) onBackupPickerFailed()
        }
    }
    val launchRestore: () -> Unit = {
        if (uiState.canStartBackupOrRestore) {
            val launched = runCatching { restoreLauncher.launch(arrayOf("*/*")) }.isSuccess
            if (!launched) onRestorePickerFailed()
        }
    }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .recallScreenBackground(),
        containerColor = Color.Transparent,
        topBar = {
            RecallTopAppBar(
                title = stringResource(R.string.settings_title),
                onBackClick = onBackClick,
            )
        },
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .consumeWindowInsets(innerPadding),
        ) {
            when {
                uiState.isLoading -> {
                    LoadingState(
                        message = stringResource(R.string.settings_loading),
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                uiState.loadFailed -> {
                    ErrorState(
                        message = stringResource(R.string.settings_error_load),
                        retryLabel = stringResource(R.string.retry),
                        onRetry = onRetry,
                        modifier = Modifier.align(Alignment.Center),
                    )
                }

                else -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(
                            start = 16.dp,
                            top = 8.dp,
                            end = 16.dp,
                            bottom = 28.dp,
                        ),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        if (uiState.operation != SettingsOperation.IDLE) {
                            item(key = "busy") {
                                BusyStatusCard(operation = uiState.operation)
                            }
                        }
                        if (uiState.notice != null) {
                            item(key = "notice") {
                                NoticeStatusCard(
                                    notice = uiState.notice,
                                    onDismiss = onNoticeDismissed,
                                )
                            }
                        }

                        item(key = "language") {
                            PreferenceCard(
                                title = stringResource(R.string.settings_language_title),
                                description = stringResource(R.string.settings_language_description),
                                glyph = RecallGlyphs.LANGUAGE,
                                containerColor = RecallTheme.colors.purpleContainer,
                                contentColor = RecallTheme.colors.onPurpleContainer,
                            ) {
                                OptionRow(
                                    label = stringResource(R.string.settings_language_english),
                                    selected = uiState.settings.language == AppLanguage.ENGLISH,
                                    enabled = uiState.canEditSettings,
                                    onClick = { onLanguageSelected(AppLanguage.ENGLISH) },
                                )
                                OptionRow(
                                    label = stringResource(R.string.settings_language_persian),
                                    selected = uiState.settings.language == AppLanguage.PERSIAN,
                                    enabled = uiState.canEditSettings,
                                    onClick = { onLanguageSelected(AppLanguage.PERSIAN) },
                                )
                            }
                        }

                        item(key = "theme") {
                            PreferenceCard(
                                title = stringResource(R.string.settings_theme_title),
                                description = stringResource(R.string.settings_theme_description),
                                glyph = RecallGlyphs.THEME,
                                containerColor = RecallTheme.colors.blueContainer,
                                contentColor = RecallTheme.colors.onBlueContainer,
                            ) {
                                OptionRow(
                                    label = stringResource(R.string.settings_theme_system),
                                    selected = uiState.settings.theme == AppThemeOption.SYSTEM,
                                    enabled = uiState.canEditSettings,
                                    onClick = { onThemeSelected(AppThemeOption.SYSTEM) },
                                )
                                OptionRow(
                                    label = stringResource(R.string.settings_theme_light),
                                    selected = uiState.settings.theme == AppThemeOption.LIGHT,
                                    enabled = uiState.canEditSettings,
                                    onClick = { onThemeSelected(AppThemeOption.LIGHT) },
                                )
                                OptionRow(
                                    label = stringResource(R.string.settings_theme_dark),
                                    selected = uiState.settings.theme == AppThemeOption.DARK,
                                    enabled = uiState.canEditSettings,
                                    onClick = { onThemeSelected(AppThemeOption.DARK) },
                                )
                            }
                        }

                        item(key = "backup-restore-header") {
                            Text(
                                text = stringResource(R.string.settings_backup_section_title),
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }

                        item(key = "backup") {
                            PreferenceCard(
                                title = stringResource(R.string.settings_backup_title),
                                description = stringResource(R.string.settings_backup_description),
                                glyph = RecallGlyphs.SAVE,
                                containerColor = RecallTheme.colors.tealContainer,
                                contentColor = RecallTheme.colors.onTealContainer,
                            ) {
                                GradientActionButton(
                                    text = stringResource(
                                        if (uiState.operation == SettingsOperation.EXPORTING) {
                                            R.string.settings_backup_working
                                        } else {
                                            R.string.settings_backup_button
                                        },
                                    ),
                                    onClick = launchBackup,
                                    enabled = uiState.canStartBackupOrRestore,
                                    loading = uiState.operation == SettingsOperation.EXPORTING,
                                    leadingGlyph = RecallGlyphs.SAVE,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        item(key = "restore") {
                            PreferenceCard(
                                title = stringResource(R.string.settings_restore_title),
                                description = stringResource(R.string.settings_restore_description),
                                glyph = RecallGlyphs.RESTORE,
                                containerColor = RecallTheme.colors.purpleContainer,
                                contentColor = RecallTheme.colors.onPurpleContainer,
                            ) {
                                TonalActionButton(
                                    text = stringResource(
                                        if (uiState.operation == SettingsOperation.PREPARING_RESTORE) {
                                            R.string.settings_restore_validating
                                        } else {
                                            R.string.settings_restore_button
                                        },
                                    ),
                                    onClick = launchRestore,
                                    enabled = uiState.canStartBackupOrRestore,
                                    leadingGlyph = RecallGlyphs.RESTORE,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }

                        item(key = "about") {
                            PreferenceCard(
                                title = stringResource(R.string.settings_about_title),
                                description = null,
                                glyph = RecallGlyphs.INFO,
                                containerColor = RecallTheme.colors.blueContainer,
                                contentColor = RecallTheme.colors.onBlueContainer,
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.app_name),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text(
                                        text = stringResource(
                                            R.string.settings_version_label,
                                            uiState.appVersion,
                                        ),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }

                        item(key = "offline-note") {
                            Text(
                                text = stringResource(R.string.settings_offline_note),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 8.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    uiState.pendingRestore?.let { prepared ->
        RestoreConfirmationDialog(
            preparedRestore = prepared,
            onConfirm = onConfirmRestore,
            onDismiss = onCancelRestore,
        )
    }
}

@Composable
private fun PreferenceCard(
    title: String,
    description: String?,
    glyph: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = glyph,
                    containerColor = containerColor,
                    contentColor = contentColor,
                    size = 42.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (description != null) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            content()
        }
    }
}

@Composable
private fun OptionRow(
    label: String,
    selected: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(MaterialTheme.shapes.medium)
            .selectable(
                selected = selected,
                enabled = enabled,
                role = Role.RadioButton,
                onClick = onClick,
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) {
                MaterialTheme.colorScheme.onSurface
            } else {
                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f)
            },
        )
    }
}

@Composable
private fun BusyStatusCard(
    operation: SettingsOperation,
    modifier: Modifier = Modifier,
) {
    val message = when (operation) {
        SettingsOperation.EXPORTING -> stringResource(R.string.settings_backup_working)
        SettingsOperation.PREPARING_RESTORE -> stringResource(R.string.settings_restore_validating)
        SettingsOperation.RESTORING -> stringResource(R.string.settings_restore_working)
        SettingsOperation.IDLE -> return
    }
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            CircularProgressIndicator(
                modifier = Modifier.size(28.dp),
                strokeWidth = 3.dp,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun NoticeStatusCard(
    notice: SettingsNotice,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val isSuccess = notice is SettingsNotice.BackupSucceeded ||
        notice is SettingsNotice.RestoreSucceeded
    val title = when (notice) {
        is SettingsNotice.BackupSucceeded -> stringResource(R.string.settings_backup_success_title)
        is SettingsNotice.BackupFailed -> stringResource(R.string.settings_backup_failed_title)
        is SettingsNotice.RestoreRejected -> stringResource(R.string.settings_restore_rejected_title)
        is SettingsNotice.RestoreSucceeded -> stringResource(R.string.settings_restore_success_title)
        is SettingsNotice.RestoreFailed -> stringResource(R.string.settings_restore_failed_title)
        SettingsNotice.SettingsUpdateFailed -> stringResource(R.string.settings_setting_failed_title)
    }
    val message = when (notice) {
        is SettingsNotice.BackupSucceeded -> stringResource(
            R.string.settings_backup_success_message,
            Formatter.formatShortFileSize(context, notice.sizeBytes),
            notice.summary.deckCount,
            notice.summary.flashcardCount,
            notice.summary.documentCount,
            notice.summary.quizAttemptCount,
        )

        is SettingsNotice.BackupFailed -> stringResource(notice.error.messageRes())
        is SettingsNotice.RestoreRejected -> stringResource(notice.error.messageRes())
        is SettingsNotice.RestoreSucceeded -> stringResource(
            R.string.settings_restore_success_message,
            notice.summary.deckCount,
            notice.summary.flashcardCount,
            notice.summary.reviewEventCount,
            notice.summary.documentCount,
            notice.summary.quizAttemptCount,
        )

        is SettingsNotice.RestoreFailed -> stringResource(notice.error.messageRes())
        SettingsNotice.SettingsUpdateFailed -> stringResource(R.string.settings_update_failed)
    }
    val colors = RecallTheme.colors
    RecallCard(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GradientIconBadge(
                    glyph = if (isSuccess) RecallGlyphs.CHECK else RecallGlyphs.ERROR,
                    containerColor = if (isSuccess) {
                        colors.tealContainer
                    } else {
                        MaterialTheme.colorScheme.errorContainer
                    },
                    contentColor = if (isSuccess) {
                        colors.onTealContainer
                    } else {
                        MaterialTheme.colorScheme.onErrorContainer
                    },
                    size = 40.dp,
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            HorizontalDivider(color = colors.cardBorder.copy(alpha = 0.5f))
            Spacer(modifier = Modifier.size(2.dp))
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.align(Alignment.End),
            ) {
                Text(text = stringResource(R.string.settings_status_dismiss))
            }
        }
    }
}

@StringRes
private fun BackupError.messageRes(): Int = when (this) {
    BackupError.UNREADABLE_TARGET -> R.string.settings_error_backup_unreadable_target
    BackupError.DATABASE_FAILURE -> R.string.settings_error_backup_database
    BackupError.MISSING_PDF -> R.string.settings_error_backup_missing_pdf
    BackupError.CORRUPTED_PDF -> R.string.settings_error_backup_corrupted_pdf
    BackupError.METADATA_INVALID -> R.string.settings_error_backup_metadata
    BackupError.WRITE_FAILED -> R.string.settings_error_backup_write_failed
}

@StringRes
private fun RestoreError.messageRes(): Int = when (this) {
    RestoreError.UNREADABLE_SOURCE -> R.string.settings_error_restore_unreadable
    RestoreError.INVALID_FORMAT -> R.string.settings_error_restore_invalid_format
    RestoreError.UNSUPPORTED_VERSION -> R.string.settings_error_restore_unsupported_version
    RestoreError.CORRUPTED_ARCHIVE -> R.string.settings_error_restore_corrupted
    RestoreError.INVALID_CONTENT -> R.string.settings_error_restore_invalid_content
    RestoreError.PATH_TRAVERSAL -> R.string.settings_error_restore_path_traversal
    RestoreError.MISSING_PDF -> R.string.settings_error_restore_missing_pdf
    RestoreError.PDF_HASH_MISMATCH -> R.string.settings_error_restore_pdf_mismatch
    RestoreError.INVALID_PDF -> R.string.settings_error_restore_invalid_pdf
    RestoreError.STORAGE_FAILURE -> R.string.settings_error_restore_storage
    RestoreError.NOT_PREPARED -> R.string.settings_error_restore_not_prepared
    RestoreError.APPLY_FAILED -> R.string.settings_error_restore_apply_failed
}
