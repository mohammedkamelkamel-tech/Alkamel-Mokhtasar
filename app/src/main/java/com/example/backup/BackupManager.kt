package com.example.backup

import android.content.ContentResolver
import android.net.Uri
import android.os.Build
import android.util.Base64
import com.example.data.model.DecryptedSite
import com.example.data.preferences.AppSettings
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.RestoreMode
import com.example.data.repository.SiteRepository
import com.example.util.SiteActions
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import javax.crypto.AEADBadTagException
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

enum class BackupErrorReason {
    PASSWORD_TOO_SHORT,
    WRONG_PASSWORD,
    CORRUPTED_FILE,
    FILE_TOO_LARGE,
    IO_ERROR,
}

class BackupException(
    val reason: BackupErrorReason,
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

data class BackupExportResult(
    val encryptedJson: String,
    val exportedSitesCount: Int,
)

data class BackupImportResult(
    val importedCount: Int,
    val skippedDuplicatesCount: Int,
    val mode: RestoreMode,
)

/**
 * Password-protected JSON backup/restore engine using PBKDF2 + AES-256-GCM with AAD header binding.
 * Compatible with Android Storage Access Framework (SAF) without requiring storage permissions.
 */
class BackupManager(
    private val siteRepository: SiteRepository,
    private val settingsRepository: SettingsRepository,
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
    private val pbkdf2Iterations: Int = DEFAULT_PBKDF2_ITERATIONS,
) {

    fun suggestedBackupFilename(nowMillis: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.US).format(Date(nowMillis))
        return "alkamel_mokhtasar_backup_$stamp.json"
    }

    suspend fun createEncryptedBackupJson(password: CharArray): BackupExportResult {
        if (password.size < MIN_PASSWORD_LENGTH) {
            throw BackupException(
                BackupErrorReason.PASSWORD_TOO_SHORT,
                "Backup password must be at least $MIN_PASSWORD_LENGTH characters."
            )
        }

        val sites = siteRepository.getAllSitesSnapshot()
        val settings = settingsRepository.getCurrentSettings()

        val encryptedJson = withContext(cryptoDispatcher) {
            encryptPayloadToEnvelope(
                sites = sites,
                settings = settings,
                password = password,
            )
        }
        return BackupExportResult(
            encryptedJson = encryptedJson,
            exportedSitesCount = sites.size,
        )
    }

    suspend fun exportBackupToUri(
        contentResolver: ContentResolver,
        destinationUri: Uri,
        password: CharArray,
    ): BackupExportResult {
        val result = createEncryptedBackupJson(password)
        withContext(ioDispatcher) {
            try {
                val stream = contentResolver.openOutputStream(destinationUri, "wt")
                    ?: contentResolver.openOutputStream(destinationUri)
                    ?: throw BackupException(BackupErrorReason.IO_ERROR, "Unable to open destination URI.")
                stream.use { out ->
                    out.write(result.encryptedJson.toByteArray(Charsets.UTF_8))
                    out.flush()
                }
            } catch (e: BackupException) {
                throw e
            } catch (e: IOException) {
                throw BackupException(BackupErrorReason.IO_ERROR, "Failed to write backup file.", e)
            } catch (e: SecurityException) {
                throw BackupException(BackupErrorReason.IO_ERROR, "Permission denied writing backup URI.", e)
            }
        }
        return result
    }

    suspend fun restoreFromEncryptedJson(
        encryptedJson: String,
        password: CharArray,
        mode: RestoreMode,
    ): BackupImportResult {
        if (password.isEmpty()) {
            throw BackupException(BackupErrorReason.WRONG_PASSWORD, "Password must not be empty.")
        }

        val payload = withContext(cryptoDispatcher) {
            decryptAndParseEnvelope(
                encryptedJson = encryptedJson,
                password = password,
            )
        }

        val summary = siteRepository.importSites(
            sites = payload.sites,
            mode = mode,
        )
        settingsRepository.updateSettings(payload.settings)

        return BackupImportResult(
            importedCount = summary.importedCount,
            skippedDuplicatesCount = summary.skippedDuplicatesCount,
            mode = mode,
        )
    }

    suspend fun importBackupFromUri(
        contentResolver: ContentResolver,
        sourceUri: Uri,
        password: CharArray,
        mode: RestoreMode,
    ): BackupImportResult {
        val encryptedJson = withContext(ioDispatcher) {
            try {
                val stream = contentResolver.openInputStream(sourceUri)
                    ?: throw BackupException(BackupErrorReason.IO_ERROR, "Unable to open backup file.")
                stream.use { input ->
                    val buffer = ByteArray(8192)
                    val output = ByteArrayOutputStream()
                    var totalBytes = 0
                    while (true) {
                        val read = input.read(buffer)
                        if (read == -1) break
                        totalBytes += read
                        if (totalBytes > MAX_BACKUP_FILE_BYTES) {
                            throw BackupException(
                                BackupErrorReason.FILE_TOO_LARGE,
                                "Backup file exceeds maximum allowed size."
                            )
                        }
                        output.write(buffer, 0, read)
                    }
                    output.toString(Charsets.UTF_8.name())
                }
            } catch (e: BackupException) {
                throw e
            } catch (e: IOException) {
                throw BackupException(BackupErrorReason.IO_ERROR, "Failed to read backup file.", e)
            } catch (e: SecurityException) {
                throw BackupException(BackupErrorReason.IO_ERROR, "Permission denied reading backup URI.", e)
            }
        }

        return restoreFromEncryptedJson(
            encryptedJson = encryptedJson,
            password = password,
            mode = mode,
        )
    }

    private fun encryptPayloadToEnvelope(
        sites: List<DecryptedSite>,
        settings: AppSettings,
        password: CharArray,
    ): String {
        val kdfAlgorithm = preferredKdfAlgorithm()
        val salt = ByteArray(SALT_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val iv = ByteArray(IV_LENGTH_BYTES).also { secureRandom.nextBytes(it) }
        val aad = buildEnvelopeAad(BACKUP_FORMAT_ID, BACKUP_VERSION, kdfAlgorithm, pbkdf2Iterations)

        val innerJson = serializeInnerPayload(sites, settings)
        val plainBytes = innerJson.toByteArray(Charsets.UTF_8)
        var derivedKeyBytes: ByteArray? = null

        return try {
            derivedKeyBytes = deriveAesKeyBytes(password, salt, kdfAlgorithm, pbkdf2Iterations)
            val secretKey = SecretKeySpec(derivedKeyBytes, "AES")
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.ENCRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.updateAAD(aad)
            val cipherBytes = cipher.doFinal(plainBytes)

            JSONObject().apply {
                put(KEY_FORMAT, BACKUP_FORMAT_ID)
                put(KEY_VERSION, BACKUP_VERSION)
                put(KEY_KDF, kdfAlgorithm)
                put(KEY_ITERATIONS, pbkdf2Iterations)
                put(KEY_SALT, Base64.encodeToString(salt, Base64.NO_WRAP))
                put(KEY_IV, Base64.encodeToString(iv, Base64.NO_WRAP))
                put(KEY_PAYLOAD, Base64.encodeToString(cipherBytes, Base64.NO_WRAP))
            }.toString(2)
        } catch (e: GeneralSecurityException) {
            throw BackupException(BackupErrorReason.IO_ERROR, "Failed to encrypt backup.", e)
        } finally {
            plainBytes.fill(0)
            derivedKeyBytes?.fill(0)
        }
    }

    private fun decryptAndParseEnvelope(
        encryptedJson: String,
        password: CharArray,
    ): ParsedBackupPayload {
        val envelope = try {
            JSONObject(encryptedJson)
        } catch (e: JSONException) {
            throw BackupException(BackupErrorReason.CORRUPTED_FILE, "Invalid JSON format.", e)
        }

        val format = envelope.optString(KEY_FORMAT, "")
        val version = envelope.optInt(KEY_VERSION, -1)
        val kdfAlgorithm = envelope.optString(KEY_KDF, "")
        val iterations = envelope.optInt(KEY_ITERATIONS, -1)
        val saltB64 = envelope.optString(KEY_SALT, "")
        val ivB64 = envelope.optString(KEY_IV, "")
        val payloadB64 = envelope.optString(KEY_PAYLOAD, "")

        if (format != BACKUP_FORMAT_ID ||
            version != BACKUP_VERSION ||
            kdfAlgorithm !in SUPPORTED_KDF_ALGORITHMS ||
            iterations !in MIN_PBKDF2_ITERATIONS..MAX_PBKDF2_ITERATIONS ||
            saltB64.isEmpty() ||
            ivB64.isEmpty() ||
            payloadB64.isEmpty()
        ) {
            throw BackupException(
                BackupErrorReason.CORRUPTED_FILE,
                "Backup envelope metadata is invalid or unsupported."
            )
        }

        val salt: ByteArray
        val iv: ByteArray
        val cipherBytes: ByteArray
        try {
            salt = Base64.decode(saltB64, Base64.NO_WRAP)
            iv = Base64.decode(ivB64, Base64.NO_WRAP)
            cipherBytes = Base64.decode(payloadB64, Base64.NO_WRAP)
        } catch (e: IllegalArgumentException) {
            throw BackupException(BackupErrorReason.CORRUPTED_FILE, "Invalid Base64 fields.", e)
        }

        if (salt.size != SALT_LENGTH_BYTES ||
            iv.size != IV_LENGTH_BYTES ||
            cipherBytes.size < GCM_TAG_LENGTH_BYTES
        ) {
            throw BackupException(BackupErrorReason.CORRUPTED_FILE, "Malformed cryptographic fields.")
        }

        val aad = buildEnvelopeAad(format, version, kdfAlgorithm, iterations)
        var derivedKeyBytes: ByteArray? = null
        var decryptedBytes: ByteArray? = null

        val plainJsonText = try {
            derivedKeyBytes = deriveAesKeyBytes(password, salt, kdfAlgorithm, iterations)
            val secretKey = SecretKeySpec(derivedKeyBytes, "AES")
            val cipher = Cipher.getInstance(CIPHER_TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, secretKey, GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv))
            cipher.updateAAD(aad)
            decryptedBytes = cipher.doFinal(cipherBytes)
            String(decryptedBytes, Charsets.UTF_8)
        } catch (e: AEADBadTagException) {
            throw BackupException(
                BackupErrorReason.WRONG_PASSWORD,
                "Incorrect password or tampered backup ciphertext.",
                e
            )
        } catch (e: GeneralSecurityException) {
            throw BackupException(
                BackupErrorReason.WRONG_PASSWORD,
                "Failed to decrypt backup payload.",
                e
            )
        } finally {
            derivedKeyBytes?.fill(0)
            decryptedBytes?.fill(0)
        }

        return parseInnerPayload(plainJsonText)
    }

    private fun serializeInnerPayload(
        sites: List<DecryptedSite>,
        settings: AppSettings,
    ): String {
        val sitesArray = JSONArray()
        for (site in sites) {
            sitesArray.put(
                JSONObject().apply {
                    put("name", site.name)
                    put("url", site.url)
                    put("username", site.username)
                    put("password", site.password)
                    put("category", site.category)
                    put("notes", site.notes)
                    put("createdAt", site.createdAt)
                }
            )
        }

        val settingsJson = JSONObject().apply {
            put("useCustomTabs", settings.useCustomTabs)
        }

        return JSONObject().apply {
            put("exportedAt", System.currentTimeMillis())
            put("settings", settingsJson)
            put("sites", sitesArray)
        }.toString()
    }

    private fun parseInnerPayload(plainJsonText: String): ParsedBackupPayload {
        try {
            val root = JSONObject(plainJsonText)
            val sitesArray = root.optJSONArray("sites")
                ?: throw BackupException(BackupErrorReason.CORRUPTED_FILE, "Missing sites array.")

            val parsedSites = mutableListOf<DecryptedSite>()
            for (i in 0 until sitesArray.length()) {
                val obj = sitesArray.optJSONObject(i)
                    ?: throw BackupException(BackupErrorReason.CORRUPTED_FILE, "Invalid site entry at $i.")
                val name = obj.optString("name", "").trim()
                val url = obj.optString("url", "").trim()
                if (name.isEmpty() || SiteActions.normalizeSiteUrl(url) == null) {
                    throw BackupException(
                        BackupErrorReason.CORRUPTED_FILE,
                        "Site entry at index $i has invalid name or URL."
                    )
                }
                parsedSites.add(
                    DecryptedSite(
                        id = 0L,
                        name = name,
                        url = url,
                        username = obj.optString("username", ""),
                        password = obj.optString("password", ""),
                        category = obj.optString("category", "").trim(),
                        notes = obj.optString("notes", "").trim(),
                        createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                    )
                )
            }

            val settingsObj = root.optJSONObject("settings")
            val parsedSettings = AppSettings(
                useCustomTabs = settingsObj?.optBoolean("useCustomTabs", false) ?: false,
            )

            return ParsedBackupPayload(
                sites = parsedSites,
                settings = parsedSettings,
            )
        } catch (e: BackupException) {
            throw e
        } catch (e: JSONException) {
            throw BackupException(BackupErrorReason.CORRUPTED_FILE, "Corrupted inner JSON payload.", e)
        }
    }

    private fun deriveAesKeyBytes(
        password: CharArray,
        salt: ByteArray,
        kdfAlgorithm: String,
        iterations: Int,
    ): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, AES_KEY_SIZE_BITS)
        return try {
            val factory = SecretKeyFactory.getInstance(kdfAlgorithm)
            factory.generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun preferredKdfAlgorithm(): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            KDF_PBKDF2_SHA256
        } else {
            KDF_PBKDF2_SHA1
        }
    }

    private fun buildEnvelopeAad(
        format: String,
        version: Int,
        kdf: String,
        iterations: Int,
    ): ByteArray = "$format|$version|$kdf|$iterations".toByteArray(Charsets.UTF_8)

    private data class ParsedBackupPayload(
        val sites: List<DecryptedSite>,
        val settings: AppSettings,
    )

    companion object {
        const val MIN_PASSWORD_LENGTH = 6
        const val BACKUP_MIME_TYPE = "application/json"
        private const val BACKUP_FORMAT_ID = "alkamel-mokhtasar-backup"
        private const val BACKUP_VERSION = 1
        private const val CIPHER_TRANSFORMATION = "AES/GCM/NoPadding"
        private const val KDF_PBKDF2_SHA256 = "PBKDF2WithHmacSHA256"
        private const val KDF_PBKDF2_SHA1 = "PBKDF2WithHmacSHA1"
        private val SUPPORTED_KDF_ALGORITHMS = setOf(KDF_PBKDF2_SHA256, KDF_PBKDF2_SHA1)
        private const val DEFAULT_PBKDF2_ITERATIONS = 210_000
        private const val MIN_PBKDF2_ITERATIONS = 10_000
        private const val MAX_PBKDF2_ITERATIONS = 1_000_000
        private const val AES_KEY_SIZE_BITS = 256
        private const val SALT_LENGTH_BYTES = 16
        private const val IV_LENGTH_BYTES = 12
        private const val GCM_TAG_LENGTH_BITS = 128
        private const val GCM_TAG_LENGTH_BYTES = GCM_TAG_LENGTH_BITS / 8
        private const val MAX_BACKUP_FILE_BYTES = 10 * 1024 * 1024 // 10 MB

        private const val KEY_FORMAT = "format"
        private const val KEY_VERSION = "version"
        private const val KEY_KDF = "kdf"
        private const val KEY_ITERATIONS = "iterations"
        private const val KEY_SALT = "salt"
        private const val KEY_IV = "iv"
        private const val KEY_PAYLOAD = "payload"

        private val secureRandom = SecureRandom()
    }
}
