package com.example

import android.content.Context
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.OfflineSiteRepository
import com.example.security.AndroidKeystoreCryptoManager
import com.example.security.DataStoreAppLockRepository
import com.example.security.LockScope
import com.example.security.RecoveryMethod
import java.io.File
import java.util.UUID
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppLockRobolectricTest {

    private lateinit var database: AppDatabase
    private lateinit var siteRepository: OfflineSiteRepository
    private lateinit var lockRepository: DataStoreAppLockRepository
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var tempFile: File

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val testKey: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        val cryptoManager = AndroidKeystoreCryptoManager(secretKeyProvider = { testKey })
        siteRepository = OfflineSiteRepository(
            savedSiteDao = database.savedSiteDao(),
            cryptoManager = cryptoManager,
        )

        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        tempFile = File(context.cacheDir, "test_lock_${UUID.randomUUID()}.preferences_pb")
        val testDataStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { tempFile },
        )
        lockRepository = DataStoreAppLockRepository(
            dataStore = testDataStore,
            cryptoManager = cryptoManager,
            hashIterations = 10_000,
        )
    }

    @After
    fun tearDown() {
        database.close()
        dataStoreScope.cancel()
        tempFile.delete()
    }

    @Test
    fun `enable lock with security question and recover password without losing Room sites`() = runTest {
        siteRepository.addSite(
            name = "حساب مهم",
            url = "https://secure.example.com",
            username = "kamel",
            password = "VaultSecret#1",
            category = "شخصي",
        )

        lockRepository.enableLockWithQuestion(
            password = "1234".toCharArray(),
            lockScope = LockScope.ON_APP_LAUNCH,
            biometricEnabled = true,
            question = "ما اسم مدينتك المفضلة؟",
            answer = "  الرياض  ".toCharArray(),
        )

        val config = lockRepository.getCurrentConfig()
        assertTrue(config.isEnabled)
        assertEquals(LockScope.ON_APP_LAUNCH, config.lockScope)
        assertTrue(config.biometricEnabled)
        assertEquals(RecoveryMethod.SECURITY_QUESTION, config.recoveryMethod)
        assertEquals("ما اسم مدينتك المفضلة؟", config.securityQuestion)

        assertTrue(lockRepository.verifyPassword("1234".toCharArray()))
        assertFalse(lockRepository.verifyPassword("9999".toCharArray()))

        // Wrong recovery answer fails
        assertFalse(lockRepository.verifyRecoveryAnswer("جدة".toCharArray()))
        assertFalse(
            lockRepository.resetPasswordWithRecoveryAnswer(
                answer = "جدة".toCharArray(),
                newPassword = "5678".toCharArray(),
            )
        )

        // Correct answer resets password cleanly without losing vault data
        assertTrue(lockRepository.verifyRecoveryAnswer("الرياض".toCharArray()))
        assertTrue(
            lockRepository.resetPasswordWithRecoveryAnswer(
                answer = "الرياض".toCharArray(),
                newPassword = "5678".toCharArray(),
            )
        )
        assertFalse(lockRepository.verifyPassword("1234".toCharArray()))
        assertTrue(lockRepository.verifyPassword("5678".toCharArray()))

        // Verify Room data is completely intact
        val savedSites = siteRepository.observeAllSites().first()
        assertEquals(1, savedSites.size)
        assertEquals("VaultSecret#1", savedSites.first().password)
    }

    @Test
    fun `enable lock with recovery code, switch lock scope, change password, and disable`() = runTest {
        val code = lockRepository.generateRecoveryCode()
        assertTrue(Regex("^[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}-[A-Z2-9]{4}$").matches(code))

        lockRepository.enableLockWithRecoveryCode(
            password = "MyPin#2026".toCharArray(),
            lockScope = LockScope.CREDENTIALS_ONLY,
            biometricEnabled = false,
            recoveryCode = code.toCharArray(),
        )

        assertEquals(LockScope.CREDENTIALS_ONLY, lockRepository.getCurrentConfig().lockScope)
        assertEquals(RecoveryMethod.RECOVERY_CODE, lockRepository.getCurrentConfig().recoveryMethod)

        // Recovery code works case-insensitively and without hyphens
        val compactLower = code.replace("-", "").lowercase()
        assertTrue(lockRepository.verifyRecoveryCode(compactLower.toCharArray()))
        assertTrue(
            lockRepository.resetPasswordWithRecoveryCode(
                recoveryCode = compactLower.toCharArray(),
                newPassword = "ResetPass99".toCharArray(),
            )
        )
        assertTrue(lockRepository.verifyPassword("ResetPass99".toCharArray()))

        // Change password
        assertFalse(lockRepository.changePassword("Wrong".toCharArray(), "NewPass88".toCharArray()))
        assertTrue(lockRepository.changePassword("ResetPass99".toCharArray(), "NewPass88".toCharArray()))
        assertTrue(lockRepository.verifyPassword("NewPass88".toCharArray()))

        // Switch scope
        lockRepository.setLockScope(LockScope.ON_APP_LAUNCH)
        assertEquals(LockScope.ON_APP_LAUNCH, lockRepository.getCurrentConfig().lockScope)

        // Disable lock requires valid current password
        assertFalse(lockRepository.disableLock("Wrong".toCharArray()))
        assertTrue(lockRepository.disableLock("NewPass88".toCharArray()))
        assertFalse(lockRepository.getCurrentConfig().isEnabled)
    }
}
