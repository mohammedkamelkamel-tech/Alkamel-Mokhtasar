package com.example.security

import android.util.Base64
import java.nio.charset.StandardCharsets
import java.security.KeyFactory
import java.security.MessageDigest
import java.security.PublicKey
import java.security.Signature
import java.security.spec.X509EncodedKeySpec

enum class RecoveryTokenError {
    NOT_CONFIGURED,
    MALFORMED_TOKEN,
    INVALID_SIGNATURE,
    ALREADY_USED,
    EXPIRED,
}

sealed interface TokenVerificationResult {
    data class Valid(
        val nonce: String,
        val tokenSha256: String,
        val expiresAtEpochSec: Long,
    ) : TokenVerificationResult

    data class Invalid(
        val error: RecoveryTokenError,
    ) : TokenVerificationResult
}

/**
 * Verifies offline, single-use, device-bound recovery tokens issued by the app owner.
 *
 * Token format:
 *   `AK1.<nonceHex>.<expiresEpochSecBase36>.<ecdsaDerSignatureBase64Url>`
 *
 * Canonical signed payload (UTF-8):
 *   `ALKAMEL-RECOVERY-V1|<NORMALIZED_DEVICE_ID>|<NONCE_HEX_UPPER>|<EXPIRES_EPOCH_SEC>`
 *
 * Uses asymmetric ECDSA P-256 (`SHA256withECDSA`), natively supported across Android API 24–37+
 * and standard OpenSSL CLI with zero external dependencies.
 */
class RecoveryTokenVerifier(
    private val publicKeySpkiBase64: String = RecoveryConfig.OWNER_RECOVERY_PUBLIC_KEY_SPKI_BASE64,
    private val publicKeyOverride: PublicKey? = null,
    private val clockEpochSec: () -> Long = { System.currentTimeMillis() / 1_000L },
) {

    fun isConfigured(): Boolean = resolvePublicKey() != null

    fun verify(
        rawToken: String,
        deviceId: String,
        usedNonces: Set<String>,
        usedTokenHashes: Set<String>,
    ): TokenVerificationResult {
        val publicKey = resolvePublicKey()
            ?: return TokenVerificationResult.Invalid(RecoveryTokenError.NOT_CONFIGURED)

        val compactToken = rawToken.filterNot { it.isWhitespace() }
        val parts = compactToken.split('.')
        if (parts.size != 4) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.MALFORMED_TOKEN)
        }

        val prefix = parts[0].uppercase()
        val nonceHex = parts[1].uppercase()
        val expiresBase36 = parts[2].uppercase()
        val signatureB64Url = parts[3]

        if (prefix != RecoveryConfig.TOKEN_PREFIX) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.MALFORMED_TOKEN)
        }
        if (!NONCE_REGEX.matches(nonceHex)) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.MALFORMED_TOKEN)
        }
        val expiresEpochSec = expiresBase36.lowercase().toLongOrNull(36)
        if (expiresEpochSec == null || expiresEpochSec <= 0L) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.MALFORMED_TOKEN)
        }
        if (signatureB64Url.isEmpty() || signatureB64Url.length > MAX_SIG_B64_LENGTH) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.MALFORMED_TOKEN)
        }

        val signatureBytes = runCatching {
            Base64.decode(signatureB64Url, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
        }.getOrNull() ?: return TokenVerificationResult.Invalid(RecoveryTokenError.MALFORMED_TOKEN)

        if (signatureBytes.isEmpty() || signatureBytes.size > MAX_DER_SIG_BYTES) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.MALFORMED_TOKEN)
        }

        val normalizedDeviceId = AndroidDeviceIdProvider.normalizeDeviceId(deviceId)
        val canonicalPayload = buildCanonicalPayload(
            deviceId = normalizedDeviceId,
            nonceHex = nonceHex,
            expiresEpochSec = expiresEpochSec,
        )

        val signatureValid = runCatching {
            val verifier = Signature.getInstance(SIGNATURE_ALGORITHM)
            verifier.initVerify(publicKey)
            verifier.update(canonicalPayload.toByteArray(StandardCharsets.UTF_8))
            verifier.verify(signatureBytes)
        }.getOrDefault(false)

        if (!signatureValid) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.INVALID_SIGNATURE)
        }

        val normalizedToken = "$prefix.$nonceHex.$expiresBase36.$signatureB64Url"
        val tokenHash = sha256Hex(normalizedToken)

        if (nonceHex in usedNonces || tokenHash in usedTokenHashes) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.ALREADY_USED)
        }

        val nowEpochSec = clockEpochSec()
        if (nowEpochSec > expiresEpochSec) {
            return TokenVerificationResult.Invalid(RecoveryTokenError.EXPIRED)
        }

        return TokenVerificationResult.Valid(
            nonce = nonceHex,
            tokenSha256 = tokenHash,
            expiresAtEpochSec = expiresEpochSec,
        )
    }

    private fun resolvePublicKey(): PublicKey? {
        publicKeyOverride?.let { return it }
        val cleaned = publicKeySpkiBase64
            .replace("-----BEGIN PUBLIC KEY-----", "")
            .replace("-----END PUBLIC KEY-----", "")
            .filterNot { it.isWhitespace() }
        if (cleaned.isEmpty()) return null

        return runCatching {
            val encoded = Base64.decode(cleaned, Base64.DEFAULT)
            val keySpec = X509EncodedKeySpec(encoded)
            KeyFactory.getInstance("EC").generatePublic(keySpec)
        }.getOrNull()
    }

    companion object {
        const val SIGNATURE_ALGORITHM = "SHA256withECDSA"
        private val NONCE_REGEX = Regex("^[0-9A-F]{16,32}$")
        private const val MAX_SIG_B64_LENGTH = 180
        private const val MAX_DER_SIG_BYTES = 128

        fun buildCanonicalPayload(
            deviceId: String,
            nonceHex: String,
            expiresEpochSec: Long,
        ): String {
            return "${RecoveryConfig.CANONICAL_DOMAIN}|${deviceId.trim().uppercase()}|${nonceHex.trim().uppercase()}|$expiresEpochSec"
        }

        fun sha256Hex(value: String): String {
            val digest = MessageDigest.getInstance("SHA-256")
                .digest(value.toByteArray(StandardCharsets.UTF_8))
            return digest.joinToString(separator = "") { "%02x".format(it) }
        }
    }
}
