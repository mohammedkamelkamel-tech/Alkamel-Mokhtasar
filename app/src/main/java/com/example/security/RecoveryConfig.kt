package com.example.security

/**
 * Public, non-secret owner configuration for offline WhatsApp one-time password recovery.
 *
 * SECURITY MODEL:
 * - Only the ECDSA P-256 **Public Key** is embedded in the Android APK.
 * - The corresponding **Private Signing Key** MUST NEVER be placed in this repository or APK;
 *   it stays strictly on the app owner's computer and is used by `tools/recovery_token_tool.py`
 *   to issue single-use, device-bound recovery tokens over WhatsApp.
 */
object RecoveryConfig {

    /**
     * App owner's WhatsApp phone number in international format WITHOUT `+`, spaces, or leading zeros
     * (for example: "966501234567" or "201012345678").
     *
     * If left blank, WhatsApp opens with the pre-filled Arabic recovery request so the user can
     * pick the owner's contact directly.
     */
    const val OWNER_WHATSAPP_NUMBER: String = ""

    /**
     * Base64-encoded X.509 SPKI ECDSA P-256 (prime256v1 / secp256r1) **Public Key**.
     *
     * Generate your own keypair on your machine by running:
     *   `python3 tools/recovery_token_tool.py init-keys`
     * Then paste the printed `OWNER_RECOVERY_PUBLIC_KEY_SPKI_BASE64` value below before building
     * your Release APK.
     */
    const val OWNER_RECOVERY_PUBLIC_KEY_SPKI_BASE64: String = ""

    internal const val TOKEN_PREFIX: String = "AK1"
    internal const val CANONICAL_DOMAIN: String = "ALKAMEL-RECOVERY-V1"
}
