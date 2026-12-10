package org.yangdai.kori.data.di

import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module
import org.yangdai.kori.data.dataStore
import org.yangdai.kori.data.getDatabaseBuilder
import org.yangdai.kori.data.local.getRoomDatabase
import org.yangdai.kori.data.sync.AndroidSyncPlatformSupport
import org.yangdai.kori.data.sync.AndroidWebDavTransport
import org.yangdai.kori.data.sync.SyncPlatformSupport
import org.yangdai.kori.data.sync.WebDavTransport

actual fun platformModule(): Module = module {
    single { getRoomDatabase(getDatabaseBuilder(androidContext())) }
    single { androidContext().dataStore }
    single<WebDavTransport> { AndroidWebDavTransport(androidContext().applicationContext) }
    single<SyncPlatformSupport> { AndroidSyncPlatformSupport(androidContext().applicationContext) }
}
