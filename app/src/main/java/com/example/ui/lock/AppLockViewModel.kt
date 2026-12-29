package com.example.ui.lock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.security.AppLockConfig
import com.example.security.AppLockRepository
import com.example.security.LockScope
import com.example.security.RecoveryMethod
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class LockError {
    EMPTY,
    WRONG_PASSWORD,
    COOLDOWN,
}

data class AppLockUiState(
    val isInitialized: Boolean = false,
    val config: AppLockConfig = AppLockConfig(),
    val isAppLocked: Boolean = false,
    val isVerifying: Boolean = false,
    val error: LockError? = null,
    val cooldownSecondsRemaining: Int = 0,
    val failedAttempts: Int = 0,
)

class AppLockViewModel(
    private val appLockRepository: AppLockRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(AppLockUiState())
    val uiState: StateFlow<AppLockUiState> = _uiState.asStateFlow()

    private var cooldownJob: Job? = null
    private var initialLockApplied = false

    init {
        viewModelScope.launch {
            appLockRepository.lockConfig.collect { config ->
                _uiState.update { current ->
                    val shouldLockInitially = if (!initialLockApplied) {
                        initialLockApplied = true
                        config.isEnabled && config.lockScope == LockScope.ON_APP_LAUNCH
                    } else {
                        if (!config.isEnabled || config.lockScope == LockScope.CREDENTIALS_ONLY) {
                            false
                        } else {
                            current.isAppLocked
                        }
                    }
                    current.copy(
                        isInitialized = true,
                        config = config,
                        isAppLocked = shouldLockInitially,
                    )
                }
            }
        }
    }

    fun clearError() {
        _uiState.update { it.copy(error = null) }
    }

    fun lockAppNow() {
        if (_uiState.value.config.isEnabled) {
            _uiState.update {
                it.copy(
                    isAppLocked = true,
                    error = null,
                )
            }
        }
    }

    fun unlockWithPassword(
        password: String,
        unlockAppSession: Boolean = true,
        onSuccess: () -> Unit = {},
    ) {
        val current = _uiState.value
        if (current.isVerifying) return
        if (current.cooldownSecondsRemaining > 0) {
            _uiState.update { it.copy(error = LockError.COOLDOWN) }
            return
        }
        if (password.isEmpty()) {
            _uiState.update { it.copy(error = LockError.EMPTY) }
            return
        }

        val chars = password.toCharArray()
        viewModelScope.launch {
            _uiState.update { it.copy(isVerifying = true, error = null) }
            val verified = try {
                appLockRepository.verifyPassword(chars)
            } finally {
                chars.fill('\u0000')
            }

            if (verified) {
                resetFailuresAndUnlock(unlockAppSession)
                onSuccess()
            } else {
                val nextFailures = _uiState.value.failedAttempts + 1
                if (nextFailures >= MAX_FAILED_ATTEMPTS) {
                    _uiState.update {
                        it.copy(
                            isVerifying = false,
                            failedAttempts = nextFailures,
                            error = LockError.COOLDOWN,
                        )
                    }
                    startCooldown()
                } else {
                    _uiState.update {
                        it.copy(
                            isVerifying = false,
                            failedAttempts = nextFailures,
                            error = LockError.WRONG_PASSWORD,
                        )
                    }
                }
            }
        }
    }

    fun onBiometricSuccess(
        unlockAppSession: Boolean = true,
        onSuccess: () -> Unit = {},
    ) {
        resetFailuresAndUnlock(unlockAppSession)
        onSuccess()
    }

    suspend fun verifyRecoverySecret(secret: String): Boolean {
        val method = _uiState.value.config.recoveryMethod
        val chars = secret.toCharArray()
        return try {
            when (method) {
                RecoveryMethod.SECURITY_QUESTION -> appLockRepository.verifyRecoveryAnswer(chars)
                RecoveryMethod.RECOVERY_CODE -> appLockRepository.verifyRecoveryCode(chars)
                RecoveryMethod.NONE -> false
            }
        } finally {
            chars.fill('\u0000')
        }
    }

    suspend fun resetPasswordViaRecovery(
        recoverySecret: String,
        newPassword: String,
        unlockAppSession: Boolean = true,
    ): Boolean {
        val method = _uiState.value.config.recoveryMethod
        val secretChars = recoverySecret.toCharArray()
        val passwordChars = newPassword.toCharArray()
        return try {
            val resetOk = when (method) {
                RecoveryMethod.SECURITY_QUESTION ->
                    appLockRepository.resetPasswordWithRecoveryAnswer(secretChars, passwordChars)

                RecoveryMethod.RECOVERY_CODE ->
                    appLockRepository.resetPasswordWithRecoveryCode(secretChars, passwordChars)

                RecoveryMethod.NONE -> false
            }
            if (resetOk) {
                resetFailuresAndUnlock(unlockAppSession)
            }
            resetOk
        } finally {
            secretChars.fill('\u0000')
            passwordChars.fill('\u0000')
        }
    }

    private fun resetFailuresAndUnlock(unlockAppSession: Boolean) {
        cooldownJob?.cancel()
        _uiState.update { current ->
            current.copy(
                isAppLocked = if (unlockAppSession) false else current.isAppLocked,
                isVerifying = false,
                error = null,
                failedAttempts = 0,
                cooldownSecondsRemaining = 0,
            )
        }
    }

    private fun startCooldown() {
        cooldownJob?.cancel()
        cooldownJob = viewModelScope.launch {
            for (remaining in COOLDOWN_SECONDS downTo 1) {
                _uiState.update { it.copy(cooldownSecondsRemaining = remaining) }
                delay(1_000L)
            }
            _uiState.update {
                it.copy(
                    cooldownSecondsRemaining = 0,
                    failedAttempts = 0,
                    error = null,
                )
            }
        }
    }

    private companion object {
        const val MAX_FAILED_ATTEMPTS = 5
        const val COOLDOWN_SECONDS = 30
    }

    class Factory(
        private val appLockRepository: AppLockRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(AppLockViewModel::class.java)) {
                "Unknown ViewModel class: ${modelClass.name}"
            }
            return AppLockViewModel(appLockRepository = appLockRepository) as T
        }
    }
}
