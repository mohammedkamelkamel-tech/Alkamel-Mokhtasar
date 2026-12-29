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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

private val Context.alKamelLockDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "alkamel_mokhtasar_lock"
)

enum class LockScope {
    ON_APP_LAUNCH,
    CREDENTIALS_ONLY,
}

data class AppLockConfig(
    val isEnabled: Boolean = false,
    val lockScope: LockScope = LockScope.ON_APP_LAUNCH,
    val biometricEnabled: Boolean = false,
)

interface AppLockRepository {
    val lockConfig: Flow<AppLockConfig>
    suspend fun getCurrentConfig(): AppLockConfig

    suspend fun getDeviceId(): String

    suspend fun enableLock(
        password: CharArray,
        lockScope: LockScope,
        biometricEnabled: Boolean,
    )

    suspend fun verifyPassword(password: CharArray): Boolean

    suspend fun changePassword(
        currentPassword: CharArray,
        newPassword: CharArray,
    ): Boolean

    suspend fun disableLock(currentPassword: CharArray): Boolean

    suspend fun setLockScope(scope: LockScope)

    suspend fun setBiometricEnabled(enabled: Boolean)

    suspend fun verifyOneTimeRecoveryToken(token: String): TokenVerificationResult

    suspend fun resetPasswordWithOneTimeToken(
        token: String,
        newPassword: CharArray,
    ): TokenVerificationResult
}

/**
 * Offline-first local app lock & one-time device-bound recovery repository.
 *
 * - Passwords/PINs are derived with PBKDF2 + 16-byte random salt, wrapped with AES-256-GCM via
 *   [CryptoManager], and compared in constant time via [MessageDigest.isEqual].
 * - One-time recovery tokens are verified asymmetrically via [RecoveryTokenVerifier] against
 *   the device's stable [DeviceIdProvider] ID, and consumed nonces + SHA-256 token hashes are
 *   stored inside an AES-256-GCM encrypted ledger to permanently block replay attacks.
 */
class DataStoreAppLockRepository(
    private val dataStore: DataStore<Preferences>,
    private val cryptoManager: CryptoManager,
    private val deviceIdProvider: DeviceIdProvider,
    private val tokenVerifier: RecoveryTokenVerifier = RecoveryTokenVerifier(),
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val hashIterations: Int = DEFAULT_HASH_ITERATIONS,
) : AppLockRepository {

    private val recoveryMutex = Mutex()

    constructor(
        context: Context,
        cryptoManager: CryptoManager,
        tokenVerifier: RecoveryTokenVerifier = RecoveryTokenVerifier(),
    ) : this(
        dataStore = context.applicationContext.alKamelLockDataStore,
        cryptoManager = cryptoManager,
        deviceIdProvider = AndroidDeviceIdProvider(
            context = context.applicationContext,
            dataStore = context.applicationContext.alKamelLockDataStore,
            cryptoManager = cryptoManager,
        ),
        tokenVerifier = tokenVerifier,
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

    override suspend fun getDeviceId(): String = deviceIdProvider.getDeviceId()

    override suspend fun enableLock(
        password: CharArray,
        lockScope: LockScope,
        biometricEnabled: Boolean,
    ) {
        withContext(cryptoDispatcher) {
            require(password.size >= MIN_PASSWORD_LENGTH) { "Password too short." }
            val encryptedPasswordHash = cryptoManager.encrypt(hashSecret(password))
            dataStore.edit { prefs ->
                prefs[KEY_ENABLED] = true
                prefs[KEY_SCOPE] = lockScope.name
                prefs[KEY_BIOMETRIC] = biometricEnabled
                prefs[KEY_PASSWORD_HASH] = encryptedPasswordHash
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
            // Intentionally keep KEY_USED_RECOVERY_LEDGER & fallback device ID so consumed tokens
            // can never be replayed even after disabling and re-enabling the lock.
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

    override suspend fun verifyOneTimeRecoveryToken(token: String): TokenVerificationResult {
        return withContext(cryptoDispatcher) {
            val deviceId = deviceIdProvider.getDeviceId()
            val prefs = dataStore.data.first()
            val ledger = readUsedTokenLedger(prefs)
                ?: return@withContext TokenVerificationResult.Invalid(RecoveryTokenError.ALREADY_USED)
            tokenVerifier.verify(
                rawToken = token,
                deviceId = deviceId,
                usedNonces = ledger.nonces,
                usedTokenHashes = ledger.hashes,
            )
        }
    }

    override suspend fun resetPasswordWithOneTimeToken(
        token: String,
        newPassword: CharArray,
    ): TokenVerificationResult {
        return recoveryMutex.withLock {
            withContext(cryptoDispatcher) {
                require(newPassword.size >= MIN_PASSWORD_LENGTH) { "Password too short." }
                val deviceId = deviceIdProvider.getDeviceId()
                val prefs = dataStore.data.first()
                val ledger = readUsedTokenLedger(prefs)
                    ?: return@withContext TokenVerificationResult.Invalid(RecoveryTokenError.ALREADY_USED)

                val result = tokenVerifier.verify(
                    rawToken = token,
                    deviceId = deviceId,
                    usedNonces = ledger.nonces,
                    usedTokenHashes = ledger.hashes,
                )
                if (result !is TokenVerificationResult.Valid) {
                    return@withContext result
                }

                val updatedNonces = ledger.nonces + result.nonce
                val updatedHashes = ledger.hashes + result.tokenSha256
                val encryptedLedger = encryptUsedTokenLedger(
                    UsedTokenLedger(nonces = updatedNonces, hashes = updatedHashes)
                )
                val newEncryptedPasswordHash = cryptoManager.encrypt(hashSecret(newPassword))

                dataStore.edit { mutablePrefs ->
                    mutablePrefs[KEY_USED_RECOVERY_LEDGER] = encryptedLedger
                    mutablePrefs[KEY_PASSWORD_HASH] = newEncryptedPasswordHash
                }
                result
            }
        }
    }

    private data class UsedTokenLedger(
        val nonces: Set<String> = emptySet(),
        val hashes: Set<String> = emptySet(),
    )

    /**
     * Reads and authenticates the encrypted ledger of consumed recovery nonces and token hashes.
     * Returns null if an existing ledger was tampered with or failed GCM decryption (fail-closed).
     */
    private fun readUsedTokenLedger(prefs: Preferences): UsedTokenLedger? {
        val encrypted = prefs[KEY_USED_RECOVERY_LEDGER] ?: return UsedTokenLedger()
        val jsonText = runCatching { cryptoManager.decrypt(encrypted) }.getOrNull() ?: return null
        return runCatching {
            val root = JSONObject(jsonText)
            val noncesArray = root.optJSONArray("nonces") ?: JSONArray()
            val hashesArray = root.optJSONArray("hashes") ?: JSONArray()
            val nonces = LinkedHashSet<String>(noncesArray.length())
            for (i in 0 until noncesArray.length()) {
                nonces.add(noncesArray.getString(i))
            }
            val hashes = LinkedHashSet<String>(hashesArray.length())
            for (i in 0 until hashesArray.length()) {
                hashes.add(hashesArray.getString(i))
            }
            UsedTokenLedger(nonces = nonces, hashes = hashes)
        }.getOrNull()
    }

    private fun encryptUsedTokenLedger(ledger: UsedTokenLedger): String {
        val root = JSONObject().apply {
            put("nonces", JSONArray(ledger.nonces.toList()))
            put("hashes", JSONArray(ledger.hashes.toList()))
        }
        return cryptoManager.encrypt(root.toString())
    }

    private fun Preferences.toAppLockConfig(): AppLockConfig {
        val enabled = this[KEY_ENABLED] ?: false
        val scope = runCatching {
            LockScope.valueOf(this[KEY_SCOPE] ?: LockScope.ON_APP_LAUNCH.name)
        }.getOrDefault(LockScope.ON_APP_LAUNCH)
        val biometric = this[KEY_BIOMETRIC] ?: false
        return AppLockConfig(
            isEnabled = enabled,
            lockScope = scope,
            biometricEnabled = biometric,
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
        private val secureRandom = SecureRandom()

        private val KEY_ENABLED = booleanPreferencesKey("lock_enabled")
        private val KEY_SCOPE = stringPreferencesKey("lock_scope")
        private val KEY_BIOMETRIC = booleanPreferencesKey("lock_biometric")
        private val KEY_PASSWORD_HASH = stringPreferencesKey("lock_password_hash")
        private val KEY_USED_RECOVERY_LEDGER = stringPreferencesKey("lock_used_recovery_ledger")
    }
}
