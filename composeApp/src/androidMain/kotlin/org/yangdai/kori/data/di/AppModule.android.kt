package org.yangdai.kori.data.di

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module
import org.yangdai.kori.data.dataStore
import org.yangdai.kori.data.getDatabaseBuilder
import org.yangdai.kori.data.local.getRoomDatabase
import org.yangdai.kori.data.sync.AndroidCloudSyncTransportRegistry
import org.yangdai.kori.data.sync.AndroidGitHubTransport
import org.yangdai.kori.data.sync.AndroidOneDriveOAuthLauncher
import org.yangdai.kori.data.sync.AndroidOneDriveTransport
import org.yangdai.kori.data.sync.AndroidSyncPlatformSupport
import org.yangdai.kori.data.sync.AndroidWebDavTransport
import org.yangdai.kori.data.sync.CloudSyncTransportRegistry
import org.yangdai.kori.data.sync.OneDriveOAuthLauncher
import org.yangdai.kori.data.sync.SyncPlatformSupport

actual fun platformModule(): Module = module {
    single { getRoomDatabase(getDatabaseBuilder(androidContext())) }
    single { androidContext().dataStore }
    single<OneDriveOAuthLauncher> { AndroidOneDriveOAuthLauncher(androidContext().applicationContext) }
    single { AndroidWebDavTransport(androidContext().applicationContext) }
    single { AndroidGitHubTransport(androidContext().applicationContext) }
    single { AndroidOneDriveTransport(androidContext().applicationContext, get()) }
    single<CloudSyncTransportRegistry> { AndroidCloudSyncTransportRegistry(get(), get(), get()) }
    single<SyncPlatformSupport> { AndroidSyncPlatformSupport(androidContext().applicationContext) }
}
