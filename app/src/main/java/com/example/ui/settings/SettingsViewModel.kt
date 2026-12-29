package com.example.ui.settings

import android.content.ContentResolver
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.backup.BackupErrorReason
import com.example.backup.BackupException
import com.example.backup.BackupManager
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.RestoreMode
import com.example.data.repository.SiteRepository
import com.example.security.AppLockConfig
import com.example.security.AppLockRepository
import com.example.security.LockScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface SettingsFeedback {
    data class ExportSuccess(val exportedCount: Int) : SettingsFeedback
    data class ImportSuccess(
        val importedCount: Int,
        val skippedDuplicates: Int,
        val mode: RestoreMode,
    ) : SettingsFeedback

    data class BackupFailure(val reason: BackupErrorReason) : SettingsFeedback
    data object LockEnabled : SettingsFeedback
    data object LockDisabled : SettingsFeedback
    data object PasswordChanged : SettingsFeedback
}

data class SettingsUiState(
    val useCustomTabs: Boolean = false,
    val totalSiteCount: Int = 0,
    val lockConfig: AppLockConfig = AppLockConfig(),
    val isProcessingBackup: Boolean = false,
    val feedback: SettingsFeedback? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val siteRepository: SiteRepository,
    private val backupManager: BackupManager,
    private val appLockRepository: AppLockRepository,
) : ViewModel() {

    private val isProcessingFlow = MutableStateFlow(false)
    private val feedbackFlow = MutableStateFlow<SettingsFeedback?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        siteRepository.observeSiteCount(),
        appLockRepository.lockConfig,
        isProcessingFlow,
        feedbackFlow,
    ) { appSettings, count, lockConfig, processing, feedback ->
        SettingsUiState(
            useCustomTabs = appSettings.useCustomTabs,
            totalSiteCount = count,
            lockConfig = lockConfig,
            isProcessingBackup = processing,
            feedback = feedback,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SettingsUiState(),
    )

    fun setUseCustomTabs(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setUseCustomTabs(enabled)
        }
    }

    fun generateRecoveryCode(): String = appLockRepository.generateRecoveryCode()

    fun setLockScope(scope: LockScope) {
        viewModelScope.launch {
            appLockRepository.setLockScope(scope)
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        viewModelScope.launch {
            appLockRepository.setBiometricEnabled(enabled)
        }
    }

    fun enableLockWithQuestion(
        password: String,
        scope: LockScope,
        biometricEnabled: Boolean,
        question: String,
        answer: String,
    ) {
        val passwordChars = password.toCharArray()
        val answerChars = answer.toCharArray()
        viewModelScope.launch {
            try {
                appLockRepository.enableLockWithQuestion(
                    password = passwordChars,
                    lockScope = scope,
                    biometricEnabled = biometricEnabled,
                    question = question,
                    answer = answerChars,
                )
                feedbackFlow.value = SettingsFeedback.LockEnabled
            } finally {
                passwordChars.fill('\u0000')
                answerChars.fill('\u0000')
            }
        }
    }

    fun enableLockWithRecoveryCode(
        password: String,
        scope: LockScope,
        biometricEnabled: Boolean,
        recoveryCode: String,
    ) {
        val passwordChars = password.toCharArray()
        val codeChars = recoveryCode.toCharArray()
        viewModelScope.launch {
            try {
                appLockRepository.enableLockWithRecoveryCode(
                    password = passwordChars,
                    lockScope = scope,
                    biometricEnabled = biometricEnabled,
                    recoveryCode = codeChars,
                )
                feedbackFlow.value = SettingsFeedback.LockEnabled
            } finally {
                passwordChars.fill('\u0000')
                codeChars.fill('\u0000')
            }
        }
    }

    fun changeLockPassword(
        currentPassword: String,
        newPassword: String,
        onResult: (Boolean) -> Unit,
    ) {
        val currentChars = currentPassword.toCharArray()
        val newChars = newPassword.toCharArray()
        viewModelScope.launch {
            val changed = try {
                appLockRepository.changePassword(currentChars, newChars)
            } finally {
                currentChars.fill('\u0000')
                newChars.fill('\u0000')
            }
            if (changed) {
                feedbackFlow.value = SettingsFeedback.PasswordChanged
            }
            onResult(changed)
        }
    }

    fun disableLock(
        currentPassword: String,
        onResult: (Boolean) -> Unit,
    ) {
        val currentChars = currentPassword.toCharArray()
        viewModelScope.launch {
            val disabled = try {
                appLockRepository.disableLock(currentChars)
            } finally {
                currentChars.fill('\u0000')
            }
            if (disabled) {
                feedbackFlow.value = SettingsFeedback.LockDisabled
            }
            onResult(disabled)
        }
    }

    fun suggestedBackupFilename(): String = backupManager.suggestedBackupFilename()

    fun clearFeedback() {
        feedbackFlow.value = null
    }

    fun exportBackup(
        contentResolver: ContentResolver,
        destinationUri: Uri,
        password: String,
    ) {
        if (isProcessingFlow.value) return
        val passwordChars = password.toCharArray()
        viewModelScope.launch {
            isProcessingFlow.value = true
            feedbackFlow.value = null
            try {
                val result = backupManager.exportBackupToUri(
                    contentResolver = contentResolver,
                    destinationUri = destinationUri,
                    password = passwordChars,
                )
                feedbackFlow.value = SettingsFeedback.ExportSuccess(result.exportedSitesCount)
            } catch (e: BackupException) {
                feedbackFlow.value = SettingsFeedback.BackupFailure(e.reason)
            } catch (_: Exception) {
                feedbackFlow.value = SettingsFeedback.BackupFailure(BackupErrorReason.IO_ERROR)
            } finally {
                passwordChars.fill('\u0000')
                isProcessingFlow.value = false
            }
        }
    }

    fun importBackup(
        contentResolver: ContentResolver,
        sourceUri: Uri,
        password: String,
        mode: RestoreMode,
        onCompleted: (Boolean) -> Unit = {},
    ) {
        if (isProcessingFlow.value) return
        val passwordChars = password.toCharArray()
        viewModelScope.launch {
            isProcessingFlow.value = true
            feedbackFlow.value = null
            var succeeded = false
            try {
                val result = backupManager.importBackupFromUri(
                    contentResolver = contentResolver,
                    sourceUri = sourceUri,
                    password = passwordChars,
                    mode = mode,
                )
                feedbackFlow.value = SettingsFeedback.ImportSuccess(
                    importedCount = result.importedCount,
                    skippedDuplicates = result.skippedDuplicatesCount,
                    mode = result.mode,
                )
                succeeded = true
            } catch (e: BackupException) {
                feedbackFlow.value = SettingsFeedback.BackupFailure(e.reason)
            } catch (_: Exception) {
                feedbackFlow.value = SettingsFeedback.BackupFailure(BackupErrorReason.CORRUPTED_FILE)
            } finally {
                passwordChars.fill('\u0000')
                isProcessingFlow.value = false
                onCompleted(succeeded)
            }
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val siteRepository: SiteRepository,
        private val backupManager: BackupManager,
        private val appLockRepository: AppLockRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(SettingsViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return SettingsViewModel(
                settingsRepository = settingsRepository,
                siteRepository = siteRepository,
                backupManager = backupManager,
                appLockRepository = appLockRepository,
            ) as T
        }
    }
}
