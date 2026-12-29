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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface BackupFeedback {
    data class ExportSuccess(val exportedCount: Int) : BackupFeedback
    data class ImportSuccess(
        val importedCount: Int,
        val skippedDuplicates: Int,
        val mode: RestoreMode,
    ) : BackupFeedback

    data class Failure(val reason: BackupErrorReason) : BackupFeedback
}

data class SettingsUiState(
    val useCustomTabs: Boolean = false,
    val totalSiteCount: Int = 0,
    val isProcessingBackup: Boolean = false,
    val feedback: BackupFeedback? = null,
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val siteRepository: SiteRepository,
    private val backupManager: BackupManager,
) : ViewModel() {

    private val isProcessingFlow = MutableStateFlow(false)
    private val feedbackFlow = MutableStateFlow<BackupFeedback?>(null)

    val uiState: StateFlow<SettingsUiState> = combine(
        settingsRepository.settings,
        siteRepository.observeSiteCount(),
        isProcessingFlow,
        feedbackFlow,
    ) { appSettings, count, processing, feedback ->
        SettingsUiState(
            useCustomTabs = appSettings.useCustomTabs,
            totalSiteCount = count,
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
                feedbackFlow.value = BackupFeedback.ExportSuccess(result.exportedSitesCount)
            } catch (e: BackupException) {
                feedbackFlow.value = BackupFeedback.Failure(e.reason)
            } catch (_: Exception) {
                feedbackFlow.value = BackupFeedback.Failure(BackupErrorReason.IO_ERROR)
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
                feedbackFlow.value = BackupFeedback.ImportSuccess(
                    importedCount = result.importedCount,
                    skippedDuplicates = result.skippedDuplicatesCount,
                    mode = result.mode,
                )
                succeeded = true
            } catch (e: BackupException) {
                feedbackFlow.value = BackupFeedback.Failure(e.reason)
            } catch (_: Exception) {
                feedbackFlow.value = BackupFeedback.Failure(BackupErrorReason.CORRUPTED_FILE)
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
            ) as T
        }
    }
}
