package com.example.security

import android.annotation.SuppressLint
import android.content.Context
import android.provider.Settings
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Provides a stable, permissionless device identifier formatted as `AK-XXXX-XXXX-XXXX-XXXX`
 * used to cryptographically bind one-time recovery tokens to this specific installation/device.
 */
interface DeviceIdProvider {
    suspend fun getDeviceId(): String
}

class AndroidDeviceIdProvider(
    private val context: Context,
    private val dataStore: DataStore<Preferences>,
    private val cryptoManager: CryptoManager,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val androidIdReader: () -> String? = { readSystemAndroidId(context) },
) : DeviceIdProvider {

    private val mutex = Mutex()

    @Volatile
    private var cachedDeviceId: String? = null

    override suspend fun getDeviceId(): String {
        cachedDeviceId?.let { return it }
        return mutex.withLock {
            cachedDeviceId?.let { return@withLock it }
            val resolved = withContext(ioDispatcher) {
                val rawAndroidId = runCatching { androidIdReader() }.getOrNull()?.trim().orEmpty()
                if (rawAndroidId.isNotEmpty() && !rawAndroidId.equals(KNOWN_EMULATOR_BUG_ID, ignoreCase = true)) {
                    formatHashedDeviceId(rawAndroidId)
                } else {
                    getOrCreatePersistedFallbackId()
                }
            }
            cachedDeviceId = resolved
            resolved
        }
    }

    private suspend fun getOrCreatePersistedFallbackId(): String {
        val prefs = dataStore.data.first()
        val encryptedExisting = prefs[KEY_FALLBACK_DEVICE_ID]
        if (!encryptedExisting.isNullOrBlank()) {
            val decrypted = runCatching { cryptoManager.decrypt(encryptedExisting) }.getOrNull()
            if (!decrypted.isNullOrBlank()) {
                return normalizeDeviceId(decrypted)
            }
        }

        val randomBytes = ByteArray(16).also { secureRandom.nextBytes(it) }
        val seedHex = randomBytes.joinToString(separator = "") { "%02X".format(it) }
        val fallbackId = formatHashedDeviceId("FALLBACK:$seedHex")
        val encrypted = cryptoManager.encrypt(fallbackId)
        dataStore.edit { mutablePrefs ->
            mutablePrefs[KEY_FALLBACK_DEVICE_ID] = encrypted
        }
        return fallbackId
    }

    companion object {
        private const val DEVICE_ID_DOMAIN = "ALKAMEL-MOKHTASAR-DEVICE-V1"
        private const val KNOWN_EMULATOR_BUG_ID = "9774d56d682e549c"
        private val secureRandom = SecureRandom()
        private val KEY_FALLBACK_DEVICE_ID = stringPreferencesKey("device_id_fallback_encrypted")

        @SuppressLint("HardwareIds")
        private fun readSystemAndroidId(context: Context): String? {
            return Settings.Secure.getString(
                context.applicationContext.contentResolver,
                Settings.Secure.ANDROID_ID,
            )
        }

        fun formatHashedDeviceId(rawSeed: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest("$DEVICE_ID_DOMAIN:$rawSeed".toByteArray(StandardCharsets.UTF_8))
            val hex16 = buildString(16) {
                for (i in 0 until 8) {
                    append("%02X".format(digest[i]))
                }
            }
            return "AK-${hex16.substring(0, 4)}-${hex16.substring(4, 8)}-${hex16.substring(8, 12)}-${hex16.substring(12, 16)}"
        }

        fun normalizeDeviceId(raw: String): String {
            return raw.trim().uppercase().replace(" ", "")
        }
    }
}
