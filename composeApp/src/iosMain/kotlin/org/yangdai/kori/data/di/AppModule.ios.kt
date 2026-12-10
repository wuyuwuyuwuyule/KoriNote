package org.yangdai.kori.data.di

import org.koin.core.module.Module
import org.koin.dsl.module
import org.yangdai.kori.data.createDataStore
import org.yangdai.kori.data.getDatabaseBuilder
import org.yangdai.kori.data.local.getRoomDatabase
import org.yangdai.kori.data.sync.CloudSyncTransportRegistry
import org.yangdai.kori.data.sync.OneDriveOAuthLauncher
import org.yangdai.kori.data.sync.StubCloudSyncTransportRegistry
import org.yangdai.kori.data.sync.StubOneDriveOAuthLauncher
import org.yangdai.kori.data.sync.StubSyncPlatformSupport
import org.yangdai.kori.data.sync.SyncPlatformSupport

actual fun platformModule(): Module = module {
    single { getRoomDatabase(getDatabaseBuilder()) }
    single { createDataStore() }
    single<OneDriveOAuthLauncher> { StubOneDriveOAuthLauncher() }
    single<CloudSyncTransportRegistry> { StubCloudSyncTransportRegistry() }
    single<SyncPlatformSupport> { StubSyncPlatformSupport() }
}
