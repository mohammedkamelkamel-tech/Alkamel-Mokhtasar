package com.example.security

import android.content.Context
import android.os.Build
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

private val Context.alKamelLockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "alkamel_mokhtasar_lock"
)

enum class LockScope {
    ON_APP_LAUNCH,
    CREDENTIALS_ONLY,
}

enum class RecoveryMethod {
    NONE,
    SECURITY_QUESTION,
    RECOVERY_CODE,
}

data class AppLockConfig(
    val isEnabled: Boolean = false,
    val lockScope: LockScope = LockScope.ON_APP_LAUNCH,
    val biometricEnabled: Boolean = false,
    val recoveryMethod: RecoveryMethod = RecoveryMethod.NONE,
    val securityQuestion: String = "",
)

interface AppLockRepository {
    val lockConfig: Flow<AppLockConfig>
    suspend fun getCurrentConfig(): AppLockConfig

    fun generateRecoveryCode(): String

    suspend fun enableLockWithQuestion(
        password: CharArray,
        lockScope: LockScope,
        biometricEnabled: Boolean,
        question: String,
        answer: CharArray,
    )

    suspend fun enableLockWithRecoveryCode(
        password: CharArray,
        lockScope: LockScope,
        biometricEnabled: Boolean,
        recoveryCode: CharArray,
    )

    suspend fun verifyPassword(password: CharArray): Boolean

    suspend fun changePassword(
        currentPassword: CharArray,
        newPassword: CharArray,
    ): Boolean

    suspend fun disableLock(currentPassword: CharArray): Boolean

    suspend fun setLockScope(scope: LockScope)

    suspend fun setBiometricEnabled(enabled: Boolean)

    suspend fun verifyRecoveryAnswer(answer: CharArray): Boolean

    suspend fun verifyRecoveryCode(recoveryCode: CharArray): Boolean

    suspend fun resetPasswordWithRecoveryAnswer(
        answer: CharArray,
        newPassword: CharArray,
    ): Boolean

    suspend fun resetPasswordWithRecoveryCode(
        recoveryCode: CharArray,
        newPassword: CharArray,
    ): Boolean
}

/**
 * Offline-first local app lock & recovery repository.
 * Secrets (password/PIN, security answer, recovery code) are never stored in plaintext:
 * they are derived with PBKDF2 + random 16-byte salt, wrapped with AES-256-GCM via [CryptoManager],
 * and compared using constant-time [MessageDigest.isEqual].
 */
class DataStoreAppLockRepository(
    private val dataStore: DataStore<Preferences>,
    private val cryptoManager: CryptoManager,
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val hashIterations: Int = DEFAULT_HASH_ITERATIONS,
) : AppLockRepository {

    constructor(
        context: Context,
        cryptoManager: CryptoManager,
    ) : this(
        dataStore = context.applicationContext.alKamelLockDataStore,
        cryptoManager = cryptoManager,
    )

    override val lockConfig: Flow<AppLockConfig> = dataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toAppLockConfig() }

    override suspend fun getCurrentConfig(): AppLockConfig = lockConfig.first()

    override fun generateRecoveryCode(): String {
        val raw = CharArray(RECOVERY_CODE_LENGTH) {
            RECOVERY_ALPHABET[secureRandom.nextInt(RECOVERY_ALPHABET.size)]
        }
        return buildString(RECOVERY_CODE_LENGTH + 3) {
            for (i in raw.indices) {
                if (i > 0 && i % 4 == 0) append('-')
                append(raw[i])
            }
        }
    }

    override suspend fun enableLockWithQuestion(
        password: CharArray,
        lockScope: LockScope,
        biometricEnabled: Boolean,
        question: String,
        answer: CharArray,
    ) {
        withContext(cryptoDispatcher) {
            val cleanQuestion = question.trim()
            val normalizedAnswer = normalizeAnswer(answer)
            try {
                require(password.size >= MIN_PASSWORD_LENGTH) { "Password too short." }
                require(cleanQuestion.isNotEmpty() && normalizedAnswer.isNotEmpty()) {
                    "Security question and answer must not be blank."
                }

                val encryptedPasswordHash = cryptoManager.encrypt(hashSecret(password))
                val encryptedAnswerHash = cryptoManager.encrypt(hashSecret(normalizedAnswer))
                val encryptedQuestion = cryptoManager.encrypt(cleanQuestion)

                dataStore.edit { prefs ->
                    prefs[KEY_ENABLED] = true
                    prefs[KEY_SCOPE] = lockScope.name
                    prefs[KEY_BIOMETRIC] = biometricEnabled
                    prefs[KEY_PASSWORD_HASH] = encryptedPasswordHash
                    prefs[KEY_RECOVERY_METHOD] = RecoveryMethod.SECURITY_QUESTION.name
                    prefs[KEY_RECOVERY_QUESTION] = encryptedQuestion
                    prefs[KEY_RECOVERY_HASH] = encryptedAnswerHash
                }
            } finally {
                normalizedAnswer.fill('\u0000')
            }
        }
    }

    override suspend fun enableLockWithRecoveryCode(
        password: CharArray,
        lockScope: LockScope,
        biometricEnabled: Boolean,
        recoveryCode: CharArray,
    ) {
        withContext(cryptoDispatcher) {
            val normalizedCode = normalizeRecoveryCode(recoveryCode)
            try {
                require(password.size >= MIN_PASSWORD_LENGTH) { "Password too short." }
                require(normalizedCode.size >= 8) { "Recovery code is invalid." }

                val encryptedPasswordHash = cryptoManager.encrypt(hashSecret(password))
                val encryptedCodeHash = cryptoManager.encrypt(hashSecret(normalizedCode))

                dataStore.edit { prefs ->
                    prefs[KEY_ENABLED] = true
                    prefs[KEY_SCOPE] = lockScope.name
                    prefs[KEY_BIOMETRIC] = biometricEnabled
                    prefs[KEY_PASSWORD_HASH] = encryptedPasswordHash
                    prefs[KEY_RECOVERY_METHOD] = RecoveryMethod.RECOVERY_CODE.name
                    prefs.remove(KEY_RECOVERY_QUESTION)
                    prefs[KEY_RECOVERY_HASH] = encryptedCodeHash
                }
            } finally {
                normalizedCode.fill('\u0000')
            }
        }
    }

    override suspend fun verifyPassword(password: CharArray): Boolean = withContext(cryptoDispatcher) {
        val prefs = dataStore.data.first()
        if (prefs[KEY_ENABLED] != true) return@withContext true
        val storedEncrypted = prefs[KEY_PASSWORD_HASH] ?: return@withContext false
        val storedHash = runCatching { cryptoManager.decrypt(storedEncrypted) }.getOrNull()
            ?: return@withContext false
        verifySecretHash(password, storedHash)
    }

    override suspend fun changePassword(
        currentPassword: CharArray,
        newPassword: CharArray,
    ): Boolean = withContext(cryptoDispatcher) {
        if (newPassword.size < MIN_PASSWORD_LENGTH) return@withContext false
        if (!verifyPassword(currentPassword)) return@withContext false

        val newEncryptedHash = cryptoManager.encrypt(hashSecret(newPassword))
        dataStore.edit { prefs ->
            prefs[KEY_PASSWORD_HASH] = newEncryptedHash
        }
        true
    }

    override suspend fun disableLock(currentPassword: CharArray): Boolean = withContext(cryptoDispatcher) {
        if (!verifyPassword(currentPassword)) return@withContext false
        dataStore.edit { prefs ->
            prefs[KEY_ENABLED] = false
            prefs[KEY_BIOMETRIC] = false
            prefs.remove(KEY_PASSWORD_HASH)
            prefs.remove(KEY_RECOVERY_METHOD)
            prefs.remove(KEY_RECOVERY_QUESTION)
            prefs.remove(KEY_RECOVERY_HASH)
        }
        true
    }

    override suspend fun setLockScope(scope: LockScope) {
        dataStore.edit { prefs ->
            prefs[KEY_SCOPE] = scope.name
        }
    }

    override suspend fun setBiometricEnabled(enabled: Boolean) {
        dataStore.edit { prefs ->
            prefs[KEY_BIOMETRIC] = enabled
        }
    }

    override suspend fun verifyRecoveryAnswer(answer: CharArray): Boolean = withContext(cryptoDispatcher) {
        val prefs = dataStore.data.first()
        if (prefs[KEY_RECOVERY_METHOD] != RecoveryMethod.SECURITY_QUESTION.name) {
            return@withContext false
        }
        val storedEncrypted = prefs[KEY_RECOVERY_HASH] ?: return@withContext false
        val storedHash = runCatching { cryptoManager.decrypt(storedEncrypted) }.getOrNull()
            ?: return@withContext false

        val normalized = normalizeAnswer(answer)
        try {
            if (normalized.isEmpty()) return@withContext false
            verifySecretHash(normalized, storedHash)
        } finally {
            normalized.fill('\u0000')
        }
    }

    override suspend fun verifyRecoveryCode(recoveryCode: CharArray): Boolean = withContext(cryptoDispatcher) {
        val prefs = dataStore.data.first()
        if (prefs[KEY_RECOVERY_METHOD] != RecoveryMethod.RECOVERY_CODE.name) {
            return@withContext false
        }
        val storedEncrypted = prefs[KEY_RECOVERY_HASH] ?: return@withContext false
        val storedHash = runCatching { cryptoManager.decrypt(storedEncrypted) }.getOrNull()
            ?: return@withContext false

        val normalized = normalizeRecoveryCode(recoveryCode)
        try {
            if (normalized.isEmpty()) return@withContext false
            verifySecretHash(normalized, storedHash)
        } finally {
            normalized.fill('\u0000')
        }
    }

    override suspend fun resetPasswordWithRecoveryAnswer(
        answer: CharArray,
        newPassword: CharArray,
    ): Boolean = withContext(cryptoDispatcher) {
        if (newPassword.size < MIN_PASSWORD_LENGTH) return@withContext false
        if (!verifyRecoveryAnswer(answer)) return@withContext false
        val newEncryptedHash = cryptoManager.encrypt(hashSecret(newPassword))
        dataStore.edit { prefs ->
            prefs[KEY_PASSWORD_HASH] = newEncryptedHash
        }
        true
    }

    override suspend fun resetPasswordWithRecoveryCode(
        recoveryCode: CharArray,
        newPassword: CharArray,
    ): Boolean = withContext(cryptoDispatcher) {
        if (newPassword.size < MIN_PASSWORD_LENGTH) return@withContext false
        if (!verifyRecoveryCode(recoveryCode)) return@withContext false
        val newEncryptedHash = cryptoManager.encrypt(hashSecret(newPassword))
        dataStore.edit { prefs ->
            prefs[KEY_PASSWORD_HASH] = newEncryptedHash
        }
        true
    }

    private fun Preferences.toAppLockConfig(): AppLockConfig {
        val enabled = this[KEY_ENABLED] ?: false
        val scope = runCatching {
            LockScope.valueOf(this[KEY_SCOPE] ?: LockScope.ON_APP_LAUNCH.name)
        }.getOrDefault(LockScope.ON_APP_LAUNCH)
        val biometric = this[KEY_BIOMETRIC] ?: false
        val recovery = runCatching {
            RecoveryMethod.valueOf(this[KEY_RECOVERY_METHOD] ?: RecoveryMethod.NONE.name)
        }.getOrDefault(RecoveryMethod.NONE)
        val encryptedQuestion = this[KEY_RECOVERY_QUESTION].orEmpty()
        val decryptedQuestion = if (encryptedQuestion.isNotEmpty()) {
            runCatching { cryptoManager.decrypt(encryptedQuestion) }.getOrDefault("")
        } else {
            ""
        }
        return AppLockConfig(
            isEnabled = enabled,
            lockScope = scope,
            biometricEnabled = biometric,
            recoveryMethod = recovery,
            securityQuestion = decryptedQuestion,
        )
    }

    private fun hashSecret(secret: CharArray): String {
        val algorithm = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            KDF_SHA256
        } else {
            KDF_SHA1
        }
        val salt = ByteArray(SALT_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val derived = deriveHashBytes(secret, salt, algorithm, hashIterations)
        return try {
            val saltB64 = Base64.encodeToString(salt, Base64.NO_WRAP)
            val hashB64 = Base64.encodeToString(derived, Base64.NO_WRAP)
            "$algorithm:$hashIterations:$saltB64:$hashB64"
        } finally {
            derived.fill(0)
        }
    }

    private fun verifySecretHash(candidate: CharArray, storedRecord: String): Boolean {
        val parts = storedRecord.split(':')
        if (parts.size != 4) return false
        val algorithm = parts[0]
        if (algorithm != KDF_SHA256 && algorithm != KDF_SHA1) return false
        val iterations = parts[1].toIntOrNull() ?: return false
        if (iterations !in MIN_HASH_ITERATIONS..MAX_HASH_ITERATIONS) return false

        val salt = runCatching { Base64.decode(parts[2], Base64.NO_WRAP) }.getOrNull() ?: return false
        val expected = runCatching { Base64.decode(parts[3], Base64.NO_WRAP) }.getOrNull() ?: return false
        if (salt.size != SALT_LENGTH_BYTES || expected.size != HASH_LENGTH_BYTES) return false

        val actual = deriveHashBytes(candidate, salt, algorithm, iterations)
        return try {
            MessageDigest.isEqual(expected, actual)
        } finally {
            actual.fill(0)
            expected.fill(0)
        }
    }

    private fun deriveHashBytes(
        secret: CharArray,
        salt: ByteArray,
        algorithm: String,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(secret, salt, iterations, HASH_LENGTH_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(algorithm)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun normalizeAnswer(raw: CharArray): CharArray {
        return String(raw).trim().lowercase().toCharArray()
    }

    private fun normalizeRecoveryCode(raw: CharArray): CharArray {
        return String(raw)
            .trim()
            .uppercase()
            .replace("-", "")
            .replace(" ", "")
            .toCharArray()
    }

    companion object {
        const val MIN_PASSWORD_LENGTH = 4
        private const val KDF_SHA256 = "PBKDF2WithHmacSHA256"
        private const val KDF_SHA1 = "PBKDF2WithHmacSHA1"
        private const val DEFAULT_HASH_ITERATIONS = 120_000
        private const val MIN_HASH_ITERATIONS = 10_000
        private const val MAX_HASH_ITERATIONS = 1_000_000
        private const val SALT_LENGTH_BYTES = 16
        private const val HASH_LENGTH_BITS = 256
        private const val HASH_LENGTH_BYTES = HASH_LENGTH_BITS / 8
        private const val RECOVERY_CODE_LENGTH = 16
        private val RECOVERY_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789".toCharArray()
        private val secureRandom = SecureRandom()

        private val KEY_ENABLED = booleanPreferencesKey("lock_enabled")
        private val KEY_SCOPE = stringPreferencesKey("lock_scope")
        private val KEY_BIOMETRIC = booleanPreferencesKey("lock_biometric")
        private val KEY_PASSWORD_HASH = stringPreferencesKey("lock_password_hash")
        private val KEY_RECOVERY_METHOD = stringPreferencesKey("lock_recovery_method")
        private val KEY_RECOVERY_QUESTION = stringPreferencesKey("lock_recovery_question")
        private val KEY_RECOVERY_HASH = stringPreferencesKey("lock_recovery_hash")
    }
}
