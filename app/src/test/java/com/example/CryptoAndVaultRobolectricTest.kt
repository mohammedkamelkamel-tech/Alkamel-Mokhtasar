package com.example

import android.content.Context
import android.util.Base64
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.OfflineSiteRepository
import com.example.security.AndroidKeystoreCryptoManager
import com.example.security.CryptoException
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class CryptoAndVaultRobolectricTest {

    private lateinit var database: AppDatabase
    private lateinit var cryptoManager: AndroidKeystoreCryptoManager
    private lateinit var repository: OfflineSiteRepository

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val testKey: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        cryptoManager = AndroidKeystoreCryptoManager(secretKeyProvider = { testKey })
        repository = OfflineSiteRepository(
            savedSiteDao = database.savedSiteDao(),
            cryptoManager = cryptoManager,
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `app name matches AlKamel Mokhtasar`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("الكامل-مختصر", context.getString(R.string.app_name))
    }

    @Test
    fun `cryptoManager encrypts with unique IV and decrypts UTF-8 Arabic text`() {
        val secret = "كلمة_مرور_قوية!@#2026"
        val encryptedA = cryptoManager.encrypt(secret)
        val encryptedB = cryptoManager.encrypt(secret)

        assertNotEquals(secret, encryptedA)
        assertNotEquals("Each AES-GCM encryption must produce a unique IV", encryptedA, encryptedB)
        assertEquals(secret, cryptoManager.decrypt(encryptedA))
        assertEquals(secret, cryptoManager.decrypt(encryptedB))
        assertEquals("", cryptoManager.encrypt(""))
        assertEquals("", cryptoManager.decrypt(""))
        assertTrue(cryptoManager.verifyEngine())
    }

    @Test
    fun `cryptoManager rejects tampered ciphertext`() {
        val encrypted = cryptoManager.encrypt("super-secret-password")
        val raw = Base64.decode(encrypted, Base64.NO_WRAP)
        raw[raw.lastIndex] = (raw[raw.lastIndex].toInt() xor 0xFF).toByte()
        val tampered = Base64.encodeToString(raw, Base64.NO_WRAP)

        try {
            cryptoManager.decrypt(tampered)
            fail("Expected CryptoException for tampered GCM payload")
        } catch (_: CryptoException) {
            // Expected authentication tag failure
        }
    }

    @Test
    fun `database starts empty with zero mock data`() = runTest {
        assertEquals(0, repository.observeSiteCount().first())
        assertTrue(repository.observeAllSites().first().isEmpty())
    }

    @Test
    fun `repository encrypts credentials in Room and supports full CRUD and safe search`() = runTest {
        val id = repository.addSite(
            name = "البوابة الحكومية",
            url = "https://portal.example.gov",
            username = "ahmed.kamel",
            password = "P@ssw0rd!Strong",
            category = "خدمات",
            notes = "حساب المعاملات 100%",
        )
        assertTrue(id > 0L)

        // Verify stored Room record is strictly encrypted
        val rawEntity = database.savedSiteDao().getSiteById(id)!!
        assertNotEquals("ahmed.kamel", rawEntity.encryptedUsername)
        assertNotEquals("P@ssw0rd!Strong", rawEntity.encryptedPassword)
        assertFalse(rawEntity.encryptedPassword.contains("P@ssw0rd"))

        // Verify transparent decryption via repository
        val loaded = repository.getSiteById(id)!!
        assertEquals("البوابة الحكومية", loaded.name)
        assertEquals("ahmed.kamel", loaded.username)
        assertEquals("P@ssw0rd!Strong", loaded.password)
        assertFalse(loaded.toString().contains("P@ssw0rd!Strong"))

        // Verify search escapes SQL LIKE wildcard characters
        val percentSearch = repository.searchSites("100%").first()
        assertEquals(1, percentSearch.size)
        val wildcardOnlySearch = repository.searchSites("%_nonexistent_%").first()
        assertTrue(wildcardOnlySearch.isEmpty())

        // Verify update re-encrypts updated password
        val updated = repository.updateSite(loaded.copy(password = "NewS3cure#Pass"))
        assertTrue(updated)
        assertEquals("NewS3cure#Pass", repository.getSiteById(id)?.password)

        // Verify delete
        assertTrue(repository.deleteSiteById(id))
        assertNull(repository.getSiteById(id))
        assertEquals(0, repository.observeSiteCount().first())
    }

    @Test(expected = IllegalArgumentException::class)
    fun `repository rejects unsafe javascript URL scheme`() = runTest {
        repository.addSite(
            name = "Unsafe",
            url = "javascript:alert(1)",
            username = "u",
            password = "p",
            category = "عام",
        )
    }
}
