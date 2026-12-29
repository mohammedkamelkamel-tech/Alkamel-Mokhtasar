package com.example

import android.content.Context
import android.util.Base64
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.repository.OfflineSiteRepository
import com.example.security.AndroidDeviceIdProvider
import com.example.security.AndroidKeystoreCryptoManager
import com.example.security.DataStoreAppLockRepository
import com.example.security.LockScope
import com.example.security.RecoveryTokenError
import com.example.security.RecoveryTokenVerifier
import com.example.security.TokenVerificationResult
import com.example.util.SiteActions
import java.io.File
import java.nio.charset.StandardCharsets
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.spec.ECGenParameterSpec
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

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var cryptoManager: AndroidKeystoreCryptoManager
    private lateinit var siteRepository: OfflineSiteRepository
    private lateinit var testDataStore: DataStore<Preferences>
    private lateinit var dataStoreScope: CoroutineScope
    private lateinit var tempFile: File
    private lateinit var ownerKeyPair: KeyPair

    private var fakeClockEpochSec: Long = 1_800_000_000L

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

        val testKey: SecretKey = KeyGenerator.getInstance("AES").apply { init(256) }.generateKey()
        cryptoManager = AndroidKeystoreCryptoManager(secretKeyProvider = { testKey })
        siteRepository = OfflineSiteRepository(
            savedSiteDao = database.savedSiteDao(),
            cryptoManager = cryptoManager,
        )

        dataStoreScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        tempFile = File(context.cacheDir, "test_lock_${UUID.randomUUID()}.preferences_pb")
        testDataStore = PreferenceDataStoreFactory.create(
            scope = dataStoreScope,
            produceFile = { tempFile },
        )

        ownerKeyPair = KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
    }

    @After
    fun tearDown() {
        database.close()
        dataStoreScope.cancel()
        tempFile.delete()
    }

    private fun createLockRepository(
        androidId: String? = "abcdef1234567890",
        publicKeyBase64: String? = Base64.encodeToString(ownerKeyPair.public.encoded, Base64.NO_WRAP),
    ): DataStoreAppLockRepository {
        val deviceIdProvider = AndroidDeviceIdProvider(
            context = context,
            dataStore = testDataStore,
            cryptoManager = cryptoManager,
            androidIdReader = { androidId },
        )
        val verifier = RecoveryTokenVerifier(
            publicKeySpkiBase64 = publicKeyBase64.orEmpty(),
            clockEpochSec = { fakeClockEpochSec },
        )
        return DataStoreAppLockRepository(
            dataStore = testDataStore,
            cryptoManager = cryptoManager,
            deviceIdProvider = deviceIdProvider,
            tokenVerifier = verifier,
            hashIterations = 10_000,
        )
    }

    private fun signOwnerRecoveryToken(
        deviceId: String,
        nonceHex: String,
        expiresEpochSec: Long,
        keyPair: KeyPair = ownerKeyPair,
    ): String {
        val canonical = RecoveryTokenVerifier.buildCanonicalPayload(
            deviceId = deviceId,
            nonceHex = nonceHex,
            expiresEpochSec = expiresEpochSec,
        )
        val signer = Signature.getInstance(RecoveryTokenVerifier.SIGNATURE_ALGORITHM).apply {
            initSign(keyPair.private)
            update(canonical.toByteArray(StandardCharsets.UTF_8))
        }
        val derSig = signer.sign()
        val sigB64Url = Base64.encodeToString(
            derSig,
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING,
        )
        val expiresB36 = expiresEpochSec.toString(36).uppercase()
        return "AK1.${nonceHex.uppercase()}.$expiresB36.$sigB64Url"
    }

    @Test
    fun `device id is stable, formatted properly, and falls back securely when ANDROID_ID is null`() = runTest {
        val repoWithAndroidId = createLockRepository(androidId = "device-hardware-seed-42")
        val id1 = repoWithAndroidId.getDeviceId()
        val id2 = repoWithAndroidId.getDeviceId()
        assertEquals(id1, id2)
        assertTrue(Regex("^AK-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$").matches(id1))

        val repoFallback1 = createLockRepository(androidId = null)
        val fallback1 = repoFallback1.getDeviceId()
        val repoFallback2 = createLockRepository(androidId = null)
        val fallback2 = repoFallback2.getDeviceId()
        assertEquals(fallback1, fallback2)
        assertTrue(Regex("^AK-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}-[0-9A-F]{4}$").matches(fallback1))
    }

    @Test
    fun `one-time recovery token resets password without losing Room sites and permanently blocks replay`() = runTest {
        val lockRepository = createLockRepository()
        val deviceId = lockRepository.getDeviceId()

        siteRepository.addSite(
            name = "حساب مهم",
            url = "https://secure.example.com",
            username = "kamel",
            password = "VaultSecret#1",
            category = "شخصي",
        )

        lockRepository.enableLock(
            password = "1234".toCharArray(),
            lockScope = LockScope.ON_APP_LAUNCH,
            biometricEnabled = true,
        )
        assertTrue(lockRepository.verifyPassword("1234".toCharArray()))

        val token = signOwnerRecoveryToken(
            deviceId = deviceId,
            nonceHex = "A1B2C3D4E5F60718",
            expiresEpochSec = fakeClockEpochSec + 3_600L,
        )

        // Token with whitespace/newlines from WhatsApp copy-paste still verifies cleanly
        val verifyRes = lockRepository.verifyOneTimeRecoveryToken("  $token \n ")
        assertTrue(verifyRes is TokenVerificationResult.Valid)

        // Reset password using one-time token
        val resetRes = lockRepository.resetPasswordWithOneTimeToken(
            token = token,
            newPassword = "5678".toCharArray(),
        )
        assertTrue(resetRes is TokenVerificationResult.Valid)
        assertFalse(lockRepository.verifyPassword("1234".toCharArray()))
        assertTrue(lockRepository.verifyPassword("5678".toCharArray()))

        // Replay attempt MUST fail permanently with ALREADY_USED
        val replayVerify = lockRepository.verifyOneTimeRecoveryToken(token)
        assertEquals(TokenVerificationResult.Invalid(RecoveryTokenError.ALREADY_USED), replayVerify)

        val replayReset = lockRepository.resetPasswordWithOneTimeToken(
            token = token,
            newPassword = "9999".toCharArray(),
        )
        assertEquals(TokenVerificationResult.Invalid(RecoveryTokenError.ALREADY_USED), replayReset)
        assertTrue(lockRepository.verifyPassword("5678".toCharArray()))

        // Even after disabling & re-enabling lock, the consumed token remains permanently blocked
        assertTrue(lockRepository.disableLock("5678".toCharArray()))
        lockRepository.enableLock("4321".toCharArray(), LockScope.ON_APP_LAUNCH, false)
        assertEquals(
            TokenVerificationResult.Invalid(RecoveryTokenError.ALREADY_USED),
            lockRepository.verifyOneTimeRecoveryToken(token),
        )

        // Verify Room encrypted vault data stayed 100% intact
        val savedSites = siteRepository.observeAllSites().first()
        assertEquals(1, savedSites.size)
        assertEquals("VaultSecret#1", savedSites.first().password)
    }

    @Test
    fun `rejects tokens for wrong device, expired tokens, tampered tokens, and unconfigured public key`() = runTest {
        val lockRepository = createLockRepository(androidId = "device-A")
        val deviceAId = lockRepository.getDeviceId()
        val deviceBId = AndroidDeviceIdProvider.formatHashedDeviceId("device-B")

        // 1. Token signed for Device B must fail on Device A
        val wrongDeviceToken = signOwnerRecoveryToken(
            deviceId = deviceBId,
            nonceHex = "1122334455667788",
            expiresEpochSec = fakeClockEpochSec + 3_600L,
        )
        assertEquals(
            TokenVerificationResult.Invalid(RecoveryTokenError.INVALID_SIGNATURE),
            lockRepository.verifyOneTimeRecoveryToken(wrongDeviceToken),
        )

        // 2. Expired token must return EXPIRED
        val expiredToken = signOwnerRecoveryToken(
            deviceId = deviceAId,
            nonceHex = "99AABBCCDDEEFF00",
            expiresEpochSec = fakeClockEpochSec - 10L,
        )
        assertEquals(
            TokenVerificationResult.Invalid(RecoveryTokenError.EXPIRED),
            lockRepository.verifyOneTimeRecoveryToken(expiredToken),
        )

        // 3. Malformed token must return MALFORMED_TOKEN
        assertEquals(
            TokenVerificationResult.Invalid(RecoveryTokenError.MALFORMED_TOKEN),
            lockRepository.verifyOneTimeRecoveryToken("INVALID-TOKEN"),
        )

        // 4. Tampered expiry inside a valid token must fail signature check
        val validToken = signOwnerRecoveryToken(
            deviceId = deviceAId,
            nonceHex = "0011223344556677",
            expiresEpochSec = fakeClockEpochSec + 600L,
        )
        val tamperedParts = validToken.split('.').toMutableList()
        tamperedParts[2] = (fakeClockEpochSec + 99_999L).toString(36).uppercase()
        assertEquals(
            TokenVerificationResult.Invalid(RecoveryTokenError.INVALID_SIGNATURE),
            lockRepository.verifyOneTimeRecoveryToken(tamperedParts.joinToString(".")),
        )

        // 5. Unconfigured public key returns NOT_CONFIGURED
        val unconfiguredRepo = createLockRepository(publicKeyBase64 = "")
        assertEquals(
            TokenVerificationResult.Invalid(RecoveryTokenError.NOT_CONFIGURED),
            unconfiguredRepo.verifyOneTimeRecoveryToken(validToken),
        )
    }

    @Test
    fun `lock scope switch, password change, and WhatsApp recovery URI builder work properly`() = runTest {
        val lockRepository = createLockRepository()
        lockRepository.enableLock(
            password = "MyPin#2026".toCharArray(),
            lockScope = LockScope.CREDENTIALS_ONLY,
            biometricEnabled = false,
        )
        assertEquals(LockScope.CREDENTIALS_ONLY, lockRepository.getCurrentConfig().lockScope)

        assertFalse(lockRepository.changePassword("Wrong".toCharArray(), "NewPass88".toCharArray()))
        assertTrue(lockRepository.changePassword("MyPin#2026".toCharArray(), "NewPass88".toCharArray()))
        assertTrue(lockRepository.verifyPassword("NewPass88".toCharArray()))

        lockRepository.setLockScope(LockScope.ON_APP_LAUNCH)
        assertEquals(LockScope.ON_APP_LAUNCH, lockRepository.getCurrentConfig().lockScope)

        val uriWithPhone = SiteActions.buildWhatsAppRecoveryUri("+966 50-123-4567", "الكامل-مختصر AK-1111")
        assertEquals("https", uriWithPhone.scheme)
        assertEquals("wa.me", uriWithPhone.host)
        assertEquals("/966501234567", uriWithPhone.path)
        assertTrue(uriWithPhone.getQueryParameter("text").orEmpty().contains("AK-1111"))

        val uriNoPhone = SiteActions.buildWhatsAppRecoveryUri("", "الكامل-مختصر AK-2222")
        assertEquals("https://wa.me/", "https://${uriNoPhone.host}${uriNoPhone.path}")
        assertTrue(uriNoPhone.getQueryParameter("text").orEmpty().contains("AK-2222"))
    }

    @Test
    fun `token generated by python openssl owner tool verifies natively in Android RecoveryTokenVerifier`() {
        // Ephemeral test-only public key & token produced by `tools/recovery_token_tool.py` (private key discarded)
        val opensslPublicKeySpki =
            "MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEeApi2T2niEhuzveQsvCdiimgeQHIMaPmiRDjCEMtbFxtoJPhDun3mJxoMLXIqZ5pAuizz7YmN9aqItcxDwXmFw=="
        val opensslToken =
            "AK1.685BC1E3CA9BCF56.TQU9ER.MEQCIGvmN9JmlfBxcur_l_PxQ8Kad0X7w1i5gBupdPkrAERHAiBv_QTa9J0xfa3UPYZER-fS-bGi_Yj14ZgP00pQw5ohzA"

        val verifier = RecoveryTokenVerifier(
            publicKeySpkiBase64 = opensslPublicKeySpki,
            clockEpochSec = { 1_798_550_000L }, // Before TQU9ER (2026-12-30T03:23:15Z)
        )

        val validResult = verifier.verify(
            rawToken = opensslToken,
            deviceId = "AK-1A2B-3C4D-5E6F-7A8B",
            usedNonces = emptySet(),
            usedTokenHashes = emptySet(),
        )
        assertTrue(validResult is TokenVerificationResult.Valid)
        assertEquals("685BC1E3CA9BCF56", (validResult as TokenVerificationResult.Valid).nonce)

        // Same OpenSSL token MUST fail on any different Device ID
        val wrongDeviceResult = verifier.verify(
            rawToken = opensslToken,
            deviceId = "AK-FFFF-FFFF-FFFF-FFFF",
            usedNonces = emptySet(),
            usedTokenHashes = emptySet(),
        )
        assertEquals(
            TokenVerificationResult.Invalid(RecoveryTokenError.INVALID_SIGNATURE),
            wrongDeviceResult,
        )
    }
}
