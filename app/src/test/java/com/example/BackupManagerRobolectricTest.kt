package com.example

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.backup.BackupErrorReason
import com.example.backup.BackupException
import com.example.backup.BackupManager
import com.example.data.local.AppDatabase
import com.example.data.preferences.AppSettings
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.OfflineSiteRepository
import com.example.data.repository.RestoreMode
import com.example.security.AndroidKeystoreCryptoManager
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupManagerRobolectricTest {

    private lateinit var database: AppDatabase
    private lateinit var repository: OfflineSiteRepository
    private lateinit var fakeSettings: InMemorySettingsRepository
    private lateinit var backupManager: BackupManager

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val testKey: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cryptoManager = AndroidKeystoreCryptoManager(secretKeyProvider = { testKey })
        repository = OfflineSiteRepository(
            savedSiteDao = database.savedSiteDao(),
            cryptoManager = cryptoManager,
        )
        fakeSettings = InMemorySettingsRepository()
        backupManager = BackupManager(
            siteRepository = repository,
            settingsRepository = fakeSettings,
            pbkdf2Iterations = 10_000, // Fast valid minimum for unit tests
        )
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun `export encrypts credentials and settings into authenticated JSON envelope`() = runTest {
        fakeSettings.setUseCustomTabs(true)
        repository.addSite(
            name = "خادم المنزل",
            url = "192.168.1.1",
            username = "admin_home",
            password = "UltraSecretPassword!99",
            category = "خوادم وشبكات",
            notes = "الراوتر الرئيسي",
        )

        val exported = backupManager.createEncryptedBackupJson("StrongPass#2026".toCharArray())
        assertEquals(1, exported.exportedSitesCount)
        assertFalse(exported.encryptedJson.contains("admin_home"))
        assertFalse(exported.encryptedJson.contains("UltraSecretPassword!99"))
        assertFalse(exported.encryptedJson.contains("خادم المنزل"))

        val envelope = JSONObject(exported.encryptedJson)
        assertEquals("alkamel-mokhtasar-backup", envelope.getString("format"))
        assertEquals(1, envelope.getInt("version"))
    }

    @Test
    fun `import rejects wrong password and corrupted files with clear reasons`() = runTest {
        repository.addSite(
            name = "بوابة العمل",
            url = "https://work.example.com",
            username = "user1",
            password = "MyPassword123",
            category = "عمل",
        )
        val exported = backupManager.createEncryptedBackupJson("CorrectPass123".toCharArray())

        // Wrong password
        try {
            backupManager.restoreFromEncryptedJson(
                encryptedJson = exported.encryptedJson,
                password = "WrongPassword!".toCharArray(),
                mode = RestoreMode.MERGE,
            )
            fail("Expected WRONG_PASSWORD BackupException")
        } catch (e: BackupException) {
            assertEquals(BackupErrorReason.WRONG_PASSWORD, e.reason)
        }

        // Corrupted JSON
        try {
            backupManager.restoreFromEncryptedJson(
                encryptedJson = "{not valid json",
                password = "CorrectPass123".toCharArray(),
                mode = RestoreMode.MERGE,
            )
            fail("Expected CORRUPTED_FILE BackupException")
        } catch (e: BackupException) {
            assertEquals(BackupErrorReason.CORRUPTED_FILE, e.reason)
        }

        // Tampered envelope AAD (changed iterations)
        val tampered = JSONObject(exported.encryptedJson).apply {
            put("iterations", 10_001)
        }.toString()
        try {
            backupManager.restoreFromEncryptedJson(
                encryptedJson = tampered,
                password = "CorrectPass123".toCharArray(),
                mode = RestoreMode.MERGE,
            )
            fail("Expected GCM AAD verification failure")
        } catch (e: BackupException) {
            assertEquals(BackupErrorReason.WRONG_PASSWORD, e.reason)
        }
    }

    @Test
    fun `import supports MERGE without duplicates and REPLACE_ALL atomically`() = runTest {
        fakeSettings.setUseCustomTabs(true)
        repository.addSite(
            name = "الموقع الأول",
            url = "https://first.example.com",
            username = "first_user",
            password = "FirstPassword!",
            category = "عمل",
        )
        val exported = backupManager.createEncryptedBackupJson("BackupKey#2026".toCharArray())

        // Modify current local state: add a second site & disable custom tabs
        fakeSettings.setUseCustomTabs(false)
        repository.addSite(
            name = "الموقع الثاني",
            url = "https://second.example.com",
            username = "second_user",
            password = "SecondPassword!",
            category = "شخصي",
        )

        // MERGE should skip duplicate "الموقع الأول" and keep "الموقع الثاني"
        val mergeResult = backupManager.restoreFromEncryptedJson(
            encryptedJson = exported.encryptedJson,
            password = "BackupKey#2026".toCharArray(),
            mode = RestoreMode.MERGE,
        )
        assertEquals(0, mergeResult.importedCount)
        assertEquals(1, mergeResult.skippedDuplicatesCount)
        assertEquals(2, repository.observeSiteCount().first())
        assertTrue(fakeSettings.getCurrentSettings().useCustomTabs)

        // REPLACE_ALL should replace all sites with only the 1 site from backup
        val replaceResult = backupManager.restoreFromEncryptedJson(
            encryptedJson = exported.encryptedJson,
            password = "BackupKey#2026".toCharArray(),
            mode = RestoreMode.REPLACE_ALL,
        )
        assertEquals(1, replaceResult.importedCount)
        val remaining = repository.observeAllSites().first()
        assertEquals(1, remaining.size)
        assertEquals("الموقع الأول", remaining.first().name)
        assertEquals("FirstPassword!", remaining.first().password)
    }

    private class InMemorySettingsRepository : SettingsRepository {
        private val flow = MutableStateFlow(AppSettings())
        override val settings: Flow<AppSettings> = flow
        override suspend fun getCurrentSettings(): AppSettings = flow.value
        override suspend fun setUseCustomTabs(enabled: Boolean) {
            flow.value = flow.value.copy(useCustomTabs = enabled)
        }

        override suspend fun updateSettings(newSettings: AppSettings) {
            flow.value = newSettings
        }
    }
}
