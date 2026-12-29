package com.example.di

import android.content.Context
import com.example.backup.BackupManager
import com.example.data.local.AppDatabase
import com.example.data.preferences.DataStoreSettingsRepository
import com.example.data.preferences.SettingsRepository
import com.example.data.repository.OfflineSiteRepository
import com.example.data.repository.SiteRepository
import com.example.security.AndroidKeystoreCryptoManager
import com.example.security.AppLockRepository
import com.example.security.CryptoManager
import com.example.security.DataStoreAppLockRepository

/**
 * Manual dependency injection container for the offline-first architecture.
 */
interface AppContainer {
    val cryptoManager: CryptoManager
    val database: AppDatabase
    val siteRepository: SiteRepository
    val settingsRepository: SettingsRepository
    val backupManager: BackupManager
    val appLockRepository: AppLockRepository
}

class DefaultAppContainer(context: Context) : AppContainer {
    private val appContext = context.applicationContext

    override val cryptoManager: CryptoManager by lazy {
        AndroidKeystoreCryptoManager()
    }

    override val database: AppDatabase by lazy {
        AppDatabase.getInstance(appContext)
    }

    override val siteRepository: SiteRepository by lazy {
        OfflineSiteRepository(
            savedSiteDao = database.savedSiteDao(),
            cryptoManager = cryptoManager,
        )
    }

    override val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(appContext)
    }

    override val backupManager: BackupManager by lazy {
        BackupManager(
            siteRepository = siteRepository,
            settingsRepository = settingsRepository,
        )
    }

    override val appLockRepository: AppLockRepository by lazy {
        DataStoreAppLockRepository(
            context = appContext,
            cryptoManager = cryptoManager,
        )
    }
}
