package com.example.data.model

/**
 * Decrypted in-memory domain representation of a saved site.
 * Credentials are redacted in [toString] to prevent accidental leakage to logs or crash dumps.
 */
data class DecryptedSite(
    val id: Long = 0L,
    val name: String,
    val url: String,
    val username: String,
    val password: String,
    val category: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis(),
) {
    override fun toString(): String {
        return "DecryptedSite(id=$id, name='$name', url='$url', username='***', password='***', category='$category', createdAt=$createdAt)"
    }
}
