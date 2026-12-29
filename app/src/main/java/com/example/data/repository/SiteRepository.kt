package com.example.data.repository

import com.example.data.local.dao.SavedSiteDao
import com.example.data.local.entity.SavedSite
import com.example.data.model.DecryptedSite
import com.example.security.CryptoManager
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

enum class RestoreMode {
    MERGE,
    REPLACE_ALL,
}

data class ImportSitesSummary(
    val importedCount: Int,
    val skippedDuplicatesCount: Int,
)

/**
 * Single source of truth for saved sites.
 * Transparently encrypts usernames and passwords before Room writes and decrypts them on reads.
 */
interface SiteRepository {
    fun observeAllSites(): Flow<List<DecryptedSite>>
    fun observeSiteById(id: Long): Flow<DecryptedSite?>
    fun searchSites(query: String): Flow<List<DecryptedSite>>
    fun observeSitesByCategory(category: String): Flow<List<DecryptedSite>>
    fun observeCategories(): Flow<List<String>>
    fun observeSiteCount(): Flow<Int>

    suspend fun getAllSitesSnapshot(): List<DecryptedSite>

    suspend fun getSiteById(id: Long): DecryptedSite?

    suspend fun addSite(
        name: String,
        url: String,
        username: String,
        password: String,
        category: String,
        notes: String = "",
        createdAt: Long = System.currentTimeMillis(),
    ): Long

    suspend fun updateSite(site: DecryptedSite): Boolean

    suspend fun deleteSite(site: DecryptedSite): Boolean

    suspend fun deleteSiteById(id: Long): Boolean

    suspend fun importSites(
        sites: List<DecryptedSite>,
        mode: RestoreMode,
    ): ImportSitesSummary
}

class OfflineSiteRepository(
    private val savedSiteDao: SavedSiteDao,
    private val cryptoManager: CryptoManager,
    private val cryptoDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : SiteRepository {

    override fun observeAllSites(): Flow<List<DecryptedSite>> {
        return savedSiteDao.getAllSites()
            .map { entities -> entities.map { it.toDecryptedSite() } }
            .flowOn(cryptoDispatcher)
    }

    override fun observeSiteById(id: Long): Flow<DecryptedSite?> {
        return savedSiteDao.observeSiteById(id)
            .map { entity -> entity?.toDecryptedSite() }
            .flowOn(cryptoDispatcher)
    }

    override fun searchSites(query: String): Flow<List<DecryptedSite>> {
        val trimmed = query.trim()
        if (trimmed.isEmpty()) {
            return observeAllSites()
        }
        val escaped = escapeLikeQuery(trimmed)
        return savedSiteDao.searchSites(escaped)
            .map { entities -> entities.map { it.toDecryptedSite() } }
            .flowOn(cryptoDispatcher)
    }

    override fun observeSitesByCategory(category: String): Flow<List<DecryptedSite>> {
        return savedSiteDao.getSitesByCategory(category.trim())
            .map { entities -> entities.map { it.toDecryptedSite() } }
            .flowOn(cryptoDispatcher)
    }

    override fun observeCategories(): Flow<List<String>> = savedSiteDao.getAllCategories()

    override fun observeSiteCount(): Flow<Int> = savedSiteDao.getSiteCount()

    override suspend fun getAllSitesSnapshot(): List<DecryptedSite> = withContext(cryptoDispatcher) {
        savedSiteDao.getAllSitesSnapshot().map { it.toDecryptedSite() }
    }

    override suspend fun getSiteById(id: Long): DecryptedSite? = withContext(cryptoDispatcher) {
        savedSiteDao.getSiteById(id)?.toDecryptedSite()
    }

    override suspend fun addSite(
        name: String,
        url: String,
        username: String,
        password: String,
        category: String,
        notes: String,
        createdAt: Long,
    ): Long = withContext(cryptoDispatcher) {
        val cleanName = name.trim()
        val cleanUrl = validateAndNormalizeUrl(url)
        require(cleanName.isNotEmpty()) { "Site name must not be blank." }

        val entity = SavedSite(
            name = cleanName,
            url = cleanUrl,
            encryptedUsername = cryptoManager.encrypt(username),
            encryptedPassword = cryptoManager.encrypt(password),
            category = category.trim(),
            notes = notes.trim(),
            createdAt = createdAt,
        )
        savedSiteDao.insertSite(entity)
    }

    override suspend fun updateSite(site: DecryptedSite): Boolean = withContext(cryptoDispatcher) {
        require(site.id > 0L) { "Cannot update a site without a valid ID." }
        val cleanName = site.name.trim()
        val cleanUrl = validateAndNormalizeUrl(site.url)
        require(cleanName.isNotEmpty()) { "Site name must not be blank." }

        val entity = SavedSite(
            id = site.id,
            name = cleanName,
            url = cleanUrl,
            encryptedUsername = cryptoManager.encrypt(site.username),
            encryptedPassword = cryptoManager.encrypt(site.password),
            category = site.category.trim(),
            notes = site.notes.trim(),
            createdAt = site.createdAt,
        )
        savedSiteDao.updateSite(entity) > 0
    }

    override suspend fun deleteSite(site: DecryptedSite): Boolean {
        return deleteSiteById(site.id)
    }

    override suspend fun deleteSiteById(id: Long): Boolean {
        if (id <= 0L) return false
        return savedSiteDao.deleteSiteById(id) > 0
    }

    override suspend fun importSites(
        sites: List<DecryptedSite>,
        mode: RestoreMode,
    ): ImportSitesSummary = withContext(cryptoDispatcher) {
        when (mode) {
            RestoreMode.REPLACE_ALL -> {
                val encryptedEntities = sites.map { it.toEncryptedEntityForInsert() }
                savedSiteDao.replaceAllSites(encryptedEntities)
                ImportSitesSummary(
                    importedCount = encryptedEntities.size,
                    skippedDuplicatesCount = 0,
                )
            }

            RestoreMode.MERGE -> {
                val existingFingerprints = savedSiteDao.getAllSitesSnapshot()
                    .map { it.toDecryptedSite().dedupKey() }
                    .toMutableSet()

                val toInsert = mutableListOf<SavedSite>()
                var skipped = 0

                for (site in sites) {
                    val key = site.dedupKey()
                    if (existingFingerprints.add(key)) {
                        toInsert.add(site.toEncryptedEntityForInsert())
                    } else {
                        skipped++
                    }
                }

                if (toInsert.isNotEmpty()) {
                    savedSiteDao.insertSites(toInsert)
                }

                ImportSitesSummary(
                    importedCount = toInsert.size,
                    skippedDuplicatesCount = skipped,
                )
            }
        }
    }

    private fun DecryptedSite.toEncryptedEntityForInsert(): SavedSite {
        val cleanName = name.trim()
        val cleanUrl = validateAndNormalizeUrl(url)
        require(cleanName.isNotEmpty()) { "Site name must not be blank." }

        return SavedSite(
            id = 0L,
            name = cleanName,
            url = cleanUrl,
            encryptedUsername = cryptoManager.encrypt(username),
            encryptedPassword = cryptoManager.encrypt(password),
            category = category.trim(),
            notes = notes.trim(),
            createdAt = if (createdAt > 0L) createdAt else System.currentTimeMillis(),
        )
    }

    private fun DecryptedSite.dedupKey(): Triple<String, String, String> {
        return Triple(
            name.trim().lowercase(),
            url.trim().lowercase(),
            username.trim(),
        )
    }

    private fun SavedSite.toDecryptedSite(): DecryptedSite {
        return DecryptedSite(
            id = id,
            name = name,
            url = url,
            username = cryptoManager.decrypt(encryptedUsername),
            password = cryptoManager.decrypt(encryptedPassword),
            category = category,
            notes = notes,
            createdAt = createdAt,
        )
    }

    private fun validateAndNormalizeUrl(rawUrl: String): String {
        val trimmed = rawUrl.trim()
        require(trimmed.isNotEmpty()) { "Site URL must not be blank." }
        val lower = trimmed.lowercase()
        require(
            !lower.startsWith("javascript:") &&
                !lower.startsWith("data:") &&
                !lower.startsWith("vbscript:")
        ) {
            "Unsafe URL scheme is not permitted."
        }
        return trimmed
    }

    private fun escapeLikeQuery(raw: String): String {
        return raw
            .replace("\\", "\\\\")
            .replace("%", "\\%")
            .replace("_", "\\_")
    }
}
