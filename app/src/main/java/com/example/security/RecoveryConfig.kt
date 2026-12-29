package com.example.security

/**
 * Public, non-secret owner configuration for offline WhatsApp one-time password recovery.
 *
 * SECURITY MODEL:
 * - Only the ECDSA P-256 Public Key is embedded in the Android APK.
 * - The corresponding Private Signing Key MUST NEVER be placed in this repository or APK;
 *   it stays strictly with the app owner and is used to issue device-bound recovery tokens.
 */
object RecoveryConfig {

    /**
     * App owner's WhatsApp phone number in international format WITHOUT +, spaces, or leading zeros.
     * If left blank, WhatsApp opens with the pre-filled recovery request.
     */
    const val OWNER_WHATSAPP_NUMBER: String = ""

    /** Base64-encoded X.509 SPKI ECDSA P-256 Public Key. */
    const val OWNER_RECOVERY_PUBLIC_KEY_SPKI_BASE64: String =
        "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEp5ztYMappKKpbZcXo5ZG8LTwJFcDhfzYW75yQJz5FKGnhpKe8vV+ne7JB5T5X2ktoa7/m6Z1Xta74NROGQCOhg=="

    internal const val TOKEN_PREFIX: String = "AK1"
    internal const val CANONICAL_DOMAIN: String = "ALKAMEL-RECOVERY-V1"
}
